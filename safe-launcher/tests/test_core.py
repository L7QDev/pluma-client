"""Security, loader, and EULA compliance unit tests for Pluma Client (AppID Review Edition)."""
import hashlib
import io
import os
from pathlib import Path
import tempfile
import threading
import unittest
from unittest.mock import patch
import zipfile

from core import (
    Launcher,
    OfficialRedirect,
    allowed,
    atomic_json,
    check_url,
    confined,
    download,
    expand_arguments,
    merge_loader,
    parse_server_address,
    process_stamp,
    read_servers_dat,
    add_server_to_servers_dat,
    system_memory_mb,
    validate_client_settings,
    validate_verified_auth_session,
    verify_local_artifact,
    PLUMA_STANDALONE_LOADER,
    PLUMA_FORGE_LOADER,
    PLUMA_OPTIFINE_LOADER,
    OPTIFINE_M5_REL,
    PLUMA_ENGINE_REL,
)


class SecurityTests(unittest.TestCase):
    def test_reject_insecure_external_or_credentialed_downloads(self):
        for url in [
            'http://libraries.minecraft.net/a',
            'https://libraries.minecraft.net.evil.test/a',
            'https://evil.test/a',
            'file:///C:/secret',
            'https://user@libraries.minecraft.net/a',
            'https://libraries.minecraft.net:8443/a',
        ]:
            with self.subTest(url=url), self.assertRaises(ValueError):
                check_url(url)
        self.assertEqual(check_url('https://libraries.minecraft.net/a'), 'https://libraries.minecraft.net/a')

    def test_redirect_cannot_escape_allowlist(self):
        with self.assertRaises(ValueError):
            OfficialRedirect().redirect_request(None, None, 302, '', {}, 'http://libraries.minecraft.net/a')

    def test_reject_archive_escape(self):
        with tempfile.TemporaryDirectory() as folder:
            for path in ['../x', '/x', 'C:/x', 'ok/../../x', 'ok\\..\\x', 'x:stream']:
                with self.subTest(path=path), self.assertRaises(ValueError):
                    confined(Path(folder), path)
            self.assertEqual(confined(Path(folder), 'safe/a.jar'), Path(folder) / 'safe' / 'a.jar')

    def test_bad_hash_cannot_replace_existing_file(self):
        with tempfile.TemporaryDirectory() as folder:
            target = Path(folder) / 'artifact.jar'
            target.write_bytes(b'previous')
            with patch('core.request', return_value=io.BytesIO(b'bad')), self.assertRaises(ValueError):
                download('https://libraries.minecraft.net/a', target, hashlib.sha1(b'new').hexdigest(), 3, threading.Event())
            self.assertEqual(target.read_bytes(), b'previous')
            self.assertEqual(list(Path(folder).glob('*.part')), [])

    def test_valid_download_and_cache_revalidation(self):
        content = b'verified payload'
        with tempfile.TemporaryDirectory() as folder:
            target = Path(folder) / 'artifact.jar'
            with patch('core.request', return_value=io.BytesIO(content)):
                download('https://libraries.minecraft.net/a', target, hashlib.sha1(content).hexdigest(), len(content), threading.Event())
            with patch('core.request', side_effect=AssertionError('Cache should avoid download')):
                download('https://libraries.minecraft.net/a', target, hashlib.sha1(content).hexdigest(), len(content), threading.Event())

    def test_cancellation_leaves_no_partial_file(self):
        cancel = threading.Event()
        cancel.set()
        with tempfile.TemporaryDirectory() as folder, self.assertRaises(InterruptedError):
            download('https://libraries.minecraft.net/a', Path(folder) / 'file', 'a' * 40, 10, cancel)


class ComplianceAndLoaderTests(unittest.TestCase):
    def test_zero_offline_bypass_prepare_client_requires_verified_msa_session(self):
        with tempfile.TemporaryDirectory() as folder:
            launcher = Launcher(Path(folder))
            with self.assertRaises(ValueError):
                launcher.prepare_client(auth_session=None)
            with self.assertRaises(ValueError):
                validate_verified_auth_session({
                    'username': 'PlayerOne',
                    'uuid': 'a' * 32,
                    'mc_access_token': '0',
                    'entitlements': ['product_minecraft'],
                })
            with self.assertRaises(ValueError):
                validate_verified_auth_session({
                    'username': 'PlayerOne',
                    'uuid': 'a' * 32,
                    'mc_access_token': 'eyJhbGciOiJSUzI1NiJ9.valid_length_token_sample',
                    'entitlements': [],
                })
            ok = validate_verified_auth_session({
                'username': 'PlayerOne',
                'uuid': 'a' * 32,
                'mc_access_token': 'eyJhbGciOiJSUzI1NiJ9.valid_length_token_sample',
                'entitlements': ['product_minecraft'],
                'xuid': '2535412345678901',
            })
            self.assertEqual(ok['username'], 'PlayerOne')
            self.assertEqual(ok['uuid'], 'a' * 32)

    def test_standalone_loader_merges_without_optifine_or_forge(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            launcher = Launcher(root)
            engine_jar = root / PLUMA_ENGINE_REL
            engine_jar.parent.mkdir(parents=True, exist_ok=True)
            with zipfile.ZipFile(engine_jar, 'w') as zf:
                zf.writestr('META-INF/MANIFEST.MF', 'Manifest-Version: 1.0\n')
            addon = launcher.resolve_loader_addon(PLUMA_STANDALONE_LOADER)
            self.assertEqual(addon['mainClass'], 'net.minecraft.launchwrapper.Launch')
            self.assertIn('--tweakClass clara.launch.ClaraTweaker', addon['minecraftArguments'])
            self.assertNotIn('OptiFineTweaker', addon['minecraftArguments'])
            self.assertNotIn('FMLTweaker', addon['minecraftArguments'])
            lib_names = [lib['name'] for lib in addon['libraries']]
            self.assertIn('clara:clara-client:0.2.0', lib_names)
            self.assertIn('net.minecraft:launchwrapper:1.12', lib_names)
            self.assertIn('org.ow2.asm:asm-all:5.0.3', lib_names)

    def test_optifine_is_not_bundled_and_requires_user_import_with_sha1(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            launcher = Launcher(root)
            self.assertFalse(launcher.has_optifine_installed())
            with self.assertRaises(ValueError):
                launcher.ensure_optifine_spec()
            sample = root / 'user_optifine.jar'
            fake_bytes = b'user-supplied-optifine'
            sample.write_bytes(fake_bytes)
            with patch('core.OPTIFINE_M5_SHA1', hashlib.sha1(fake_bytes).hexdigest()), patch('core.OPTIFINE_M5_SIZE', len(fake_bytes)):
                launcher.import_user_optifine_jar(sample)
                self.assertTrue(launcher.has_optifine_installed())
                spec = launcher.ensure_optifine_spec()
                self.assertEqual(spec['name'], 'optifine:OptiFine:1.8.9_HD_U_M5')

    def test_forge_replaces_conflicting_libraries_and_keeps_vanilla_client(self):
        base = {
            'libraries': [{'name': 'net.sf.jopt-simple:jopt-simple:4.5'}, {'name': 'org.lwjgl:lwjgl:2'}],
            'downloads': {'client': {'sha1': 'original'}},
            'minecraftArguments': 'base',
            'mainClass': 'vanilla',
        }
        addon = {
            'inheritsFrom': '1.8.9',
            'mainClass': 'net.minecraft.launchwrapper.Launch',
            'minecraftArguments': '--tweakClass net.minecraftforge.fml.common.launcher.FMLTweaker',
            'libraries': [{'name': 'net.sf.jopt-simple:jopt-simple:4.6'}],
        }
        merged = merge_loader(base, addon)
        self.assertEqual([x['name'] for x in merged['libraries']], ['net.sf.jopt-simple:jopt-simple:4.6', 'org.lwjgl:lwjgl:2'])
        self.assertEqual(merged['downloads'], base['downloads'])
        self.assertIn('FMLTweaker', merged['minecraftArguments'])

    def test_forge_rejects_other_base_versions(self):
        with self.assertRaises(ValueError):
            merge_loader({}, {'inheritsFrom': '1.12.2'})

    @unittest.skipUnless(os.name == 'nt', 'Windows process identity')
    def test_active_profile_is_locked_but_stale_pid_identity_is_not(self):
        with tempfile.TemporaryDirectory() as folder:
            launcher = Launcher(Path(folder))
            game = launcher.root / 'runtime' / 'game'
            state = game.parent / 'run-state.json'
            stamp = process_stamp(os.getpid())
            self.assertIsNotNone(stamp)
            atomic_json(state, {'pid': os.getpid(), 'created': stamp})
            with self.assertRaises(ValueError):
                launcher.assert_not_running(game)
            atomic_json(state, {'pid': os.getpid(), 'created': stamp - 1})
            launcher.assert_not_running(game)

    def test_platform_and_ordered_rules(self):
        self.assertFalse(allowed([{'action': 'allow', 'os': {'name': 'osx'}}]))
        self.assertFalse(allowed([{'action': 'allow'}, {'action': 'disallow', 'os': {'name': 'windows'}}]))
        self.assertTrue(allowed([{'action': 'allow', 'os': {'name': 'windows'}}]))

    def test_features_do_not_enable_demo_or_quickplay(self):
        items = [
            {'rules': [{'action': 'allow', 'features': {'is_demo_user': True}}], 'value': '--demo'},
            {'rules': [{'action': 'allow', 'features': {'has_custom_resolution': True}}], 'value': ['--width', '${width}']},
        ]
        self.assertEqual(expand_arguments(items, {'width': '1280'}, {'has_custom_resolution': True}), ['--width', '1280'])

    def test_spaces_remain_one_argument_and_unknown_placeholder_fails(self):
        self.assertEqual(expand_arguments(['${dir}'], {'dir': 'C:\\Two Words'}, {}), ['C:\\Two Words'])
        with self.assertRaises(ValueError):
            expand_arguments(['${unknown}'], {}, {})

    def test_verify_local_artifact_rejects_tampered_bytes(self):
        with tempfile.TemporaryDirectory() as folder:
            artifact = Path(folder) / 'local.jar'
            artifact.write_bytes(b'clean')
            verify_local_artifact(artifact, hashlib.sha1(b'clean').hexdigest(), 5)
            artifact.write_bytes(b'dirty')
            with self.assertRaises(ValueError):
                verify_local_artifact(artifact, hashlib.sha1(b'clean').hexdigest(), 5)

    def test_unified_client_settings_and_system_memory(self):
        total_mb, avail_mb = system_memory_mb()
        self.assertGreaterEqual(total_mb, 1024)
        self.assertGreaterEqual(avail_mb, 512)
        with tempfile.TemporaryDirectory() as folder:
            launcher = Launcher(Path(folder))
            cfg = launcher.load_client_settings()
            self.assertEqual(cfg['loader'], PLUMA_STANDALONE_LOADER)
            self.assertEqual(cfg['version'], '1.8.9')
            self.assertNotIn('username', cfg)
            updated = launcher.save_client_settings({
                **cfg,
                'loader': PLUMA_FORGE_LOADER,
                'memory': 4096,
                'width': 1920,
                'height': 1080,
                'fullscreen': True,
            })
            self.assertEqual(updated['loader'], PLUMA_FORGE_LOADER)
            self.assertEqual(updated['width'], 1920)
            self.assertTrue(updated['fullscreen'])

    def test_server_address_validation_and_nbt_parser(self):
        self.assertEqual(parse_server_address('play.example.net'), ('play.example.net', 25565))
        self.assertEqual(parse_server_address('play.example.net:25566'), ('play.example.net', 25566))
        with self.assertRaises(ValueError):
            parse_server_address('bad host --arg')
        with self.assertRaises(ValueError):
            parse_server_address('host:99999')
        with tempfile.TemporaryDirectory() as folder:
            import struct
            def s(txt):
                raw = txt.encode('utf-8')
                return struct.pack('>H', len(raw)) + raw
            nbt = (
                b'\x0a' + s('')
                + b'\x09' + s('servers') + b'\x0a' + struct.pack('>i', 1)
                + b'\x08' + s('name') + s('Example')
                + b'\x08' + s('ip') + s('play.example.net')
                + b'\x00\x00'
            )
            p = Path(folder) / 'servers.dat'
            p.write_bytes(nbt)
            self.assertEqual(read_servers_dat(p), [{'name': 'Example', 'ip': 'play.example.net'}])
            updated = add_server_to_servers_dat(p, 'Second', 'mc.example.org')
            self.assertEqual(updated[0], {'name': 'Second', 'ip': 'mc.example.org'})
            self.assertEqual(len(read_servers_dat(p)), 2)

    def test_launch_action_defaults_to_close_and_validates_modes(self):
        self.assertEqual(validate_client_settings({})['launch_action'], 'close')
        self.assertEqual(validate_client_settings({'launch_action': 'tray'})['launch_action'], 'tray')
        self.assertEqual(validate_client_settings({'launch_action': 'keep'})['launch_action'], 'keep')
        self.assertEqual(validate_client_settings({'launch_action': 'invalid'})['launch_action'], 'close')

    def test_discord_client_id_validation(self):
        self.assertEqual(validate_client_settings({})['discord_client_id'], '')
        self.assertEqual(
            validate_client_settings({'discord_client_id': '123456789012345678'})['discord_client_id'],
            '123456789012345678',
        )
        with self.assertRaises(ValueError):
            validate_client_settings({'discord_client_id': 'not-a-snowflake'})
        with self.assertRaises(ValueError):
            validate_client_settings({'discord_client_id': '12345'})


if __name__ == '__main__':
    unittest.main()
