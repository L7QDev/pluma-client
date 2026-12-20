"""Unit tests for Microsoft OAuth 2.0 + PKCE, XBL/XSTS, Minecraft ownership checks, and Windows DPAPI."""
import base64
import hashlib
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import msa_auth


class MsaAuthSecurityTests(unittest.TestCase):
    def test_auth_host_allowlist_blocks_external_and_http_hosts(self):
        for bad in [
            'http://login.microsoftonline.com/consumers/oauth2/v2.0/token',
            'https://evil.example/login',
            'https://login.microsoftonline.com.evil.example/token',
            'https://api.minecraftservices.com:8443/minecraft/profile',
            'https://user:pass@api.minecraftservices.com/minecraft/profile',
        ]:
            with self.subTest(url=bad), self.assertRaises(msa_auth.MsaAuthError):
                msa_auth.check_auth_url(bad)
        self.assertEqual(
            msa_auth.check_auth_url(msa_auth.MC_ENTITLEMENTS_URL),
            msa_auth.MC_ENTITLEMENTS_URL,
        )

    def test_pkce_s256_challenge_matches_rfc7636(self):
        verifier, challenge = msa_auth.generate_pkce_pair()
        self.assertGreaterEqual(len(verifier), 43)
        expected = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode('ascii')).digest()).rstrip(b'=').decode('ascii')
        self.assertEqual(challenge, expected)
        self.assertNotIn('=', challenge)

    def test_client_id_uuid_validation(self):
        self.assertEqual(msa_auth.validate_client_id(''), '')
        cid = '12345678-1234-4321-abcd-1234567890ab'
        self.assertEqual(msa_auth.validate_client_id(cid.upper()), cid)
        with self.assertRaises(msa_auth.MsaAuthError):
            msa_auth.validate_client_id('not-a-valid-uuid')

    def test_xsts_error_codes_produce_actionable_messages(self):
        body = json.dumps({'XErr': 2148916233}).encode('utf-8')
        with patch('msa_auth._auth_request', return_value=(401, body)):
            with self.assertRaises(msa_auth.MsaAuthError) as ctx:
                msa_auth.authorize_xsts('fake-xbl-token')
        self.assertIn('perfil Xbox Live', str(ctx.exception))

        child_body = json.dumps({'XErr': 2148916238}).encode('utf-8')
        with patch('msa_auth._auth_request', return_value=(401, child_body)):
            with self.assertRaises(msa_auth.MsaAuthError) as ctx:
                msa_auth.authorize_xsts('fake-xbl-token')
        self.assertIn('infantil', str(ctx.exception))

    def test_minecraft_403_raises_app_registration_not_approved(self):
        with patch('msa_auth._auth_request', return_value=(403, b'{"error":"Invalid app registration"}')):
            with self.assertRaises(msa_auth.AppRegistrationNotApprovedError):
                msa_auth.login_minecraft_with_xbox('uhs123', 'xsts_tok')

    def test_ownership_enforcement_blocks_accounts_without_java_entitlement(self):
        empty_ent = json.dumps({'items': []}).encode('utf-8')
        with patch('msa_auth._auth_request', return_value=(200, empty_ent)):
            with self.assertRaises(msa_auth.MinecraftOwnershipError):
                msa_auth.verify_minecraft_ownership_and_profile('mc-token-value')

    def test_full_chain_succeeds_for_licensed_account(self):
        def fake_req(url, **kwargs):
            if url == msa_auth.XBL_AUTH_URL:
                return 200, json.dumps({'Token': 'xbl_tok', 'DisplayClaims': {'xui': [{'uhs': 'uhs_abc'}]}}).encode()
            if url == msa_auth.XSTS_AUTH_URL:
                return 200, json.dumps({'Token': 'xsts_tok', 'DisplayClaims': {'xui': [{'uhs': 'uhs_abc', 'xid': '2535400001'}]}}).encode()
            if url == msa_auth.MC_LOGIN_XBOX_URL:
                body = json.loads(kwargs['body'].decode())
                assert body['identityToken'] == 'XBL3.0 x=uhs_abc;xsts_tok'
                return 200, json.dumps({'access_token': 'eyJhbGciOiJSUzI1NiJ9.mock_mc_jwt_token', 'expires_in': 86400}).encode()
            if url == msa_auth.MC_ENTITLEMENTS_URL:
                return 200, json.dumps({'items': [{'name': 'product_minecraft'}, {'name': 'game_minecraft'}]}).encode()
            if url == msa_auth.MC_PROFILE_URL:
                return 200, json.dumps({
                    'id': '0123456789abcdef0123456789abcdef',
                    'name': 'LicensedPlayer',
                    'skins': [{'state': 'ACTIVE', 'url': 'https://textures.minecraft.net/texture/sample'}],
                }).encode()
            raise AssertionError('Unexpected URL: ' + url)

        with patch('msa_auth._auth_request', side_effect=fake_req):
            session = msa_auth.complete_minecraft_chain({
                'msa_access_token': 'msa_tok',
                'msa_refresh_token': 'msa_ref',
                'msa_expires_at': 9999999999.0,
            })
        self.assertEqual(session['username'], 'LicensedPlayer')
        self.assertEqual(session['uuid'], '0123456789abcdef0123456789abcdef')
        self.assertEqual(session['xuid'], '2535400001')
        self.assertIn('product_minecraft', session['entitlements'])

    @unittest.skipUnless(os.name == 'nt', 'Windows DPAPI test')
    def test_dpapi_encrypted_session_store_and_signout(self):
        plaintext = b'{"mc_access_token":"secret_token_never_plaintext"}'
        cipher = msa_auth.dpapi_protect(plaintext)
        self.assertNotIn(b'secret_token_never_plaintext', cipher)
        self.assertEqual(msa_auth.dpapi_unprotect(cipher), plaintext)

        with tempfile.TemporaryDirectory() as folder:
            store = msa_auth.MsaSessionStore(Path(folder))
            self.assertFalse(store.public_account_info()['authenticated'])
            with self.assertRaises(msa_auth.MsaAuthError):
                store.require_valid_session()

            sample_session = {
                'username': 'LicensedPlayer',
                'uuid': '0123456789abcdef0123456789abcdef',
                'xuid': '2535400001',
                'skin_url': '',
                'entitlements': ['product_minecraft'],
                'mc_access_token': 'eyJhbGciOiJSUzI1NiJ9.mock_mc_jwt_token',
                'mc_expires_at': 9999999999.0,
                'msa_refresh_token': 'refresh_tok',
                'msa_expires_at': 9999999999.0,
            }
            store._persist_session(sample_session)
            raw_disk = (Path(folder) / 'auth-session.dpapi').read_bytes()
            self.assertNotIn(b'mock_mc_jwt_token', raw_disk)

            reloaded = msa_auth.MsaSessionStore(Path(folder))
            self.assertTrue(reloaded.public_account_info()['authenticated'])
            self.assertEqual(reloaded.public_account_info()['username'], 'LicensedPlayer')
            reloaded.sign_out()
            self.assertFalse((Path(folder) / 'auth-session.dpapi').exists())
            self.assertFalse(reloaded.public_account_info()['authenticated'])

    def test_redact_command_scrubs_access_token(self):
        cmd = ['java', '--username', 'Player', '--accessToken', 'secret_jwt_123', '--xuid', '99999']
        safe = msa_auth.redact_command_for_log(cmd)
        self.assertNotIn('secret_jwt_123', safe)
        self.assertNotIn('99999', safe)
        self.assertIn('<REDACTED>', safe)

    def test_interactive_login_uses_localhost_callback_redirect_uri(self):
        import urllib.parse
        import urllib.request

        with tempfile.TemporaryDirectory() as folder:
            store = msa_auth.MsaSessionStore(Path(folder))
            store.save_client_id('12345678-1234-4321-abcd-1234567890ab')

            captured = {}

            def fake_browser(url):
                captured['auth_url'] = url
                parsed = urllib.parse.urlsplit(url)
                params = urllib.parse.parse_qs(parsed.query)
                redir = params['redirect_uri'][0]
                captured['redirect_uri'] = redir
                state = params['state'][0]
                urllib.request.urlopen(f'{redir}?code=auth_code_xyz&state={state}', timeout=5).read()
                return True

            fake_session = {
                'username': 'LicensedPlayer',
                'uuid': '0123456789abcdef0123456789abcdef',
                'xuid': '2535400001',
                'skin_url': '',
                'entitlements': ['product_minecraft'],
                'mc_access_token': 'eyJhbGciOiJSUzI1NiJ9.mock_mc_jwt_token',
                'mc_expires_at': 9999999999.0,
                'msa_refresh_token': 'refresh_tok',
                'msa_expires_at': 9999999999.0,
            }
            with patch('msa_auth.webbrowser.open', side_effect=fake_browser), \
                 patch('msa_auth.exchange_authorization_code', return_value={'msa_access_token': 'm', 'msa_refresh_token': 'r', 'msa_expires_at': 9999999999.0}) as exch, \
                 patch('msa_auth.complete_minecraft_chain', return_value=fake_session):
                acct = store.sign_in_interactive(timeout_seconds=10)

            self.assertRegex(captured['redirect_uri'], r'^http://localhost:\d+/callback$')
            self.assertEqual(exch.call_args[0][2], captured['redirect_uri'])
            self.assertTrue(acct['authenticated'])
            self.assertEqual(acct['username'], 'LicensedPlayer')


if __name__ == '__main__':
    unittest.main()
