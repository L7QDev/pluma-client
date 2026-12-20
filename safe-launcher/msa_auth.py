"""Official Microsoft OAuth 2.0 + PKCE -> Xbox Live -> XSTS -> Minecraft Services authentication.

Compliance & security invariants:
- External system browser ONLY (RFC 8252 loopback redirect on http://localhost:<port>/callback); never embeds a login WebView.
- Public client PKCE S256 with state CSRF protection; never uses or embeds a client secret.
- Strict HTTPS allowlist limited exclusively to official Microsoft / Xbox Live / Minecraft Services hosts.
- Mandatory Minecraft: Java Edition ownership verification via /entitlements/mcstore AND /minecraft/profile.
- Local tokens encrypted at rest via Windows DPAPI (CryptProtectData bound to current user); never plaintext.
- Zero offline / cracked / arbitrary-username bypasses.
"""
from __future__ import annotations

import base64
import ctypes
from ctypes import wintypes
import hashlib
import hmac
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
from pathlib import Path
import re
import secrets
import tempfile
import threading
import time
import urllib.error
import urllib.parse
import urllib.request
import webbrowser

AUTH_HOSTS = frozenset({
    'login.microsoftonline.com',
    'user.auth.xboxlive.com',
    'xsts.auth.xboxlive.com',
    'api.minecraftservices.com',
})

MSA_AUTHORIZE_URL = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize'
MSA_TOKEN_URL = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/token'
XBL_AUTH_URL = 'https://user.auth.xboxlive.com/user/authenticate'
XSTS_AUTH_URL = 'https://xsts.auth.xboxlive.com/xsts/authorize'
MC_LOGIN_XBOX_URL = 'https://api.minecraftservices.com/authentication/login_with_xbox'
MC_ENTITLEMENTS_URL = 'https://api.minecraftservices.com/entitlements/mcstore'
MC_PROFILE_URL = 'https://api.minecraftservices.com/minecraft/profile'
MSA_REVOKE_URL = 'https://account.live.com/consent/Manage'

MSA_SCOPES = 'XboxLive.signin offline_access'
DPAPI_ENTROPY = b'PlumaClient-MSA-Session-v1'
UUID_RE = re.compile(r'^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$')

XSTS_ERRORS: dict[int, str] = {
    2148916233: 'Esta conta Microsoft ainda não possui um perfil Xbox Live. Acesse xbox.com ou minecraft.net para criar o perfil Xbox gratuito e tente novamente.',
    2148916235: 'O Xbox Live não está disponível no país ou região configurada nesta conta Microsoft.',
    2148916236: 'Esta conta Microsoft exige verificação de idade na Coreia do Sul antes de autenticar no Xbox Live.',
    2148916237: 'Esta conta Microsoft exige verificação de idade na Coreia do Sul antes de autenticar no Xbox Live.',
    2148916238: 'Esta é uma conta infantil. Um adulto precisa adicioná-la a um grupo Família Microsoft em account.microsoft.com/family.',
}


class MsaAuthError(RuntimeError):
    """Base error for Microsoft / Xbox Live / Minecraft Services authentication."""


class AppRegistrationNotApprovedError(MsaAuthError):
    """Raised when api.minecraftservices.com returns HTTP 403 for an unapproved Azure Entra Client ID."""


class MinecraftOwnershipError(MsaAuthError):
    """Raised when the authenticated Microsoft account does not own Minecraft: Java Edition."""


def check_auth_url(url: str) -> str:
    parsed = urllib.parse.urlsplit(url)
    if (
        parsed.scheme != 'https'
        or parsed.hostname not in AUTH_HOSTS
        or parsed.username
        or parsed.password
        or parsed.port not in (None, 443)
    ):
        raise MsaAuthError('URL de autenticação fora da allowlist oficial Microsoft/Mojang: ' + str(parsed.hostname))
    return url


class _AuthRedirectHandler(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        check_auth_url(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def validate_client_id(raw: str | None) -> str:
    val = str(raw or '').strip()
    if not val:
        return ''
    if not UUID_RE.fullmatch(val):
        raise MsaAuthError('Application (Client) ID inválido. Informe o UUID do Microsoft Entra ID (formato xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx).')
    return val.lower()


def generate_pkce_pair() -> tuple[str, str]:
    """Generate RFC 7636 PKCE (code_verifier, S256 code_challenge)."""
    verifier = secrets.token_urlsafe(64)[:96]
    digest = hashlib.sha256(verifier.encode('ascii')).digest()
    challenge = base64.urlsafe_b64encode(digest).rstrip(b'=').decode('ascii')
    return verifier, challenge


def _auth_request(
    url: str,
    *,
    method: str = 'GET',
    headers: dict[str, str] | None = None,
    body: bytes | None = None,
    timeout: int = 25,
) -> tuple[int, bytes]:
    check_auth_url(url)
    req_headers = {'User-Agent': 'PlumaClient/1.0.0'}
    if headers:
        req_headers.update(headers)
    req = urllib.request.Request(url, data=body, headers=req_headers, method=method)
    opener = urllib.request.build_opener(_AuthRedirectHandler())
    try:
        with opener.open(req, timeout=timeout) as resp:
            return int(resp.status), resp.read(2 * 1024 * 1024)
    except urllib.error.HTTPError as exc:
        err_body = b''
        try:
            err_body = exc.read(512 * 1024)
        except Exception:
            pass
        return int(exc.code), err_body
    except urllib.error.URLError as exc:
        raise MsaAuthError(f'Falha de rede ao contactar {urllib.parse.urlsplit(url).hostname}: {exc.reason}') from exc


def _parse_json_safe(raw: bytes) -> dict:
    try:
        parsed = json.loads(raw.decode('utf-8', errors='replace')) if raw else {}
        return parsed if isinstance(parsed, dict) else {}
    except json.JSONDecodeError:
        return {}


# ---------------------------------------------------------------------------
# Windows DPAPI encryption at rest (CryptProtectData / CryptUnprotectData)
# ---------------------------------------------------------------------------
class _DATA_BLOB(ctypes.Structure):
    _fields_ = [
        ('cbData', wintypes.DWORD),
        ('pbData', ctypes.POINTER(ctypes.c_char)),
    ]


def _make_blob(data: bytes) -> tuple[_DATA_BLOB, ctypes.Array]:
    buf = ctypes.create_string_buffer(data, len(data))
    blob = _DATA_BLOB(len(data), ctypes.cast(buf, ctypes.POINTER(ctypes.c_char)))
    return blob, buf


def dpapi_protect(plaintext: bytes, entropy: bytes = DPAPI_ENTROPY) -> bytes:
    if os.name != 'nt':
        raise MsaAuthError('Criptografia DPAPI requer Windows.')
    crypt32 = ctypes.WinDLL('crypt32', use_last_error=True)
    kernel32 = ctypes.WinDLL('kernel32', use_last_error=True)
    crypt32.CryptProtectData.argtypes = [
        ctypes.POINTER(_DATA_BLOB), wintypes.LPCWSTR, ctypes.POINTER(_DATA_BLOB),
        ctypes.c_void_p, ctypes.c_void_p, wintypes.DWORD, ctypes.POINTER(_DATA_BLOB),
    ]
    crypt32.CryptProtectData.restype = wintypes.BOOL
    kernel32.LocalFree.argtypes = [ctypes.c_void_p]
    kernel32.LocalFree.restype = ctypes.c_void_p

    in_blob, _in_buf = _make_blob(plaintext)
    ent_blob, _ent_buf = _make_blob(entropy)
    out_blob = _DATA_BLOB()
    CRYPTPROTECT_UI_FORBIDDEN = 0x1
    ok = crypt32.CryptProtectData(
        ctypes.byref(in_blob), 'PlumaClientMSA', ctypes.byref(ent_blob),
        None, None, CRYPTPROTECT_UI_FORBIDDEN, ctypes.byref(out_blob),
    )
    if not ok:
        raise MsaAuthError(f'Falha ao criptografar sessão via Windows DPAPI (erro {ctypes.get_last_error()}).')
    try:
        return ctypes.string_at(out_blob.pbData, out_blob.cbData)
    finally:
        if out_blob.pbData:
            kernel32.LocalFree(out_blob.pbData)


def dpapi_unprotect(ciphertext: bytes, entropy: bytes = DPAPI_ENTROPY) -> bytes:
    if os.name != 'nt':
        raise MsaAuthError('Criptografia DPAPI requer Windows.')
    crypt32 = ctypes.WinDLL('crypt32', use_last_error=True)
    kernel32 = ctypes.WinDLL('kernel32', use_last_error=True)
    crypt32.CryptUnprotectData.argtypes = [
        ctypes.POINTER(_DATA_BLOB), ctypes.c_void_p, ctypes.POINTER(_DATA_BLOB),
        ctypes.c_void_p, ctypes.c_void_p, wintypes.DWORD, ctypes.POINTER(_DATA_BLOB),
    ]
    crypt32.CryptUnprotectData.restype = wintypes.BOOL
    kernel32.LocalFree.argtypes = [ctypes.c_void_p]
    kernel32.LocalFree.restype = ctypes.c_void_p

    in_blob, _in_buf = _make_blob(ciphertext)
    ent_blob, _ent_buf = _make_blob(entropy)
    out_blob = _DATA_BLOB()
    CRYPTPROTECT_UI_FORBIDDEN = 0x1
    ok = crypt32.CryptUnprotectData(
        ctypes.byref(in_blob), None, ctypes.byref(ent_blob),
        None, None, CRYPTPROTECT_UI_FORBIDDEN, ctypes.byref(out_blob),
    )
    if not ok:
        raise MsaAuthError(f'Falha ao descriptografar sessão via Windows DPAPI (erro {ctypes.get_last_error()}).')
    try:
        return ctypes.string_at(out_blob.pbData, out_blob.cbData)
    finally:
        if out_blob.pbData:
            kernel32.LocalFree(out_blob.pbData)


# ---------------------------------------------------------------------------
# Official 5-step Microsoft -> XBL -> XSTS -> Minecraft -> Ownership pipeline
# ---------------------------------------------------------------------------
def exchange_authorization_code(client_id: str, code: str, redirect_uri: str, code_verifier: str) -> dict:
    form = urllib.parse.urlencode({
        'client_id': validate_client_id(client_id),
        'grant_type': 'authorization_code',
        'code': code,
        'redirect_uri': redirect_uri,
        'code_verifier': code_verifier,
        'scope': MSA_SCOPES,
    }).encode('utf-8')
    status, raw = _auth_request(
        MSA_TOKEN_URL,
        method='POST',
        headers={'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json'},
        body=form,
    )
    data = _parse_json_safe(raw)
    if status != 200 or not data.get('access_token'):
        err = data.get('error_description') or data.get('error') or f'HTTP {status}'
        raise MsaAuthError(f'Falha ao trocar código OAuth Microsoft: {err}')
    return {
        'msa_access_token': str(data['access_token']),
        'msa_refresh_token': str(data.get('refresh_token') or ''),
        'msa_expires_at': time.time() + int(data.get('expires_in', 3600)),
    }


def refresh_microsoft_token(client_id: str, refresh_token: str) -> dict:
    if not refresh_token:
        raise MsaAuthError('Sessão Microsoft expirada. Faça login novamente.')
    form = urllib.parse.urlencode({
        'client_id': validate_client_id(client_id),
        'grant_type': 'refresh_token',
        'refresh_token': refresh_token,
        'scope': MSA_SCOPES,
    }).encode('utf-8')
    status, raw = _auth_request(
        MSA_TOKEN_URL,
        method='POST',
        headers={'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json'},
        body=form,
    )
    data = _parse_json_safe(raw)
    if status != 200 or not data.get('access_token'):
        err = data.get('error_description') or data.get('error') or f'HTTP {status}'
        raise MsaAuthError(f'Sessão Microsoft expirada ou revogada ({err}). Faça login novamente.')
    return {
        'msa_access_token': str(data['access_token']),
        'msa_refresh_token': str(data.get('refresh_token') or refresh_token),
        'msa_expires_at': time.time() + int(data.get('expires_in', 3600)),
    }


def authenticate_xbox_live(msa_access_token: str) -> tuple[str, str]:
    payload = json.dumps({
        'Properties': {
            'AuthMethod': 'RPS',
            'SiteName': 'user.auth.xboxlive.com',
            'RpsTicket': f'd={msa_access_token}',
        },
        'RelyingParty': 'http://auth.xboxlive.com',
        'TokenType': 'JWT',
    }).encode('utf-8')
    status, raw = _auth_request(
        XBL_AUTH_URL,
        method='POST',
        headers={'Content-Type': 'application/json', 'Accept': 'application/json'},
        body=payload,
    )
    data = _parse_json_safe(raw)
    token = str(data.get('Token') or '')
    xui = (data.get('DisplayClaims') or {}).get('xui') or []
    uhs = str(xui[0].get('uhs') or '') if xui and isinstance(xui[0], dict) else ''
    if status != 200 or not token or not uhs:
        raise MsaAuthError(f'Falha na autenticação Xbox Live (HTTP {status}).')
    return token, uhs


def authorize_xsts(xbl_token: str) -> tuple[str, str, str]:
    payload = json.dumps({
        'Properties': {
            'SandboxId': 'RETAIL',
            'UserTokens': [xbl_token],
        },
        'RelyingParty': 'rp://api.minecraftservices.com/',
        'TokenType': 'JWT',
    }).encode('utf-8')
    status, raw = _auth_request(
        XSTS_AUTH_URL,
        method='POST',
        headers={'Content-Type': 'application/json', 'Accept': 'application/json'},
        body=payload,
    )
    data = _parse_json_safe(raw)
    if status != 200:
        xerr = data.get('XErr')
        if isinstance(xerr, int) and xerr in XSTS_ERRORS:
            raise MsaAuthError(XSTS_ERRORS[xerr])
        msg = data.get('Message') or f'HTTP {status}'
        raise MsaAuthError(f'Autorização XSTS recusada ({msg}, XErr={xerr}).')
    token = str(data.get('Token') or '')
    xui = (data.get('DisplayClaims') or {}).get('xui') or []
    first = xui[0] if xui and isinstance(xui[0], dict) else {}
    uhs = str(first.get('uhs') or '')
    xuid = str(first.get('xid') or '')
    if not token or not uhs:
        raise MsaAuthError('Resposta XSTS incompleta.')
    return token, uhs, xuid


def login_minecraft_with_xbox(uhs: str, xsts_token: str) -> tuple[str, float]:
    payload = json.dumps({
        'identityToken': f'XBL3.0 x={uhs};{xsts_token}',
    }).encode('utf-8')
    status, raw = _auth_request(
        MC_LOGIN_XBOX_URL,
        method='POST',
        headers={'Content-Type': 'application/json', 'Accept': 'application/json'},
        body=payload,
    )
    data = _parse_json_safe(raw)
    if status == 403:
        raise AppRegistrationNotApprovedError(
            'Minecraft Services retornou HTTP 403 (Invalid App Registration). '
            'O Application (Client) ID configurado ainda aguarda aprovação da Mojang em aka.ms/mce-reviewappid.'
        )
    token = str(data.get('access_token') or '')
    if status != 200 or not token:
        err = data.get('errorMessage') or data.get('error') or f'HTTP {status}'
        raise MsaAuthError(f'Falha no login com Minecraft Services: {err}')
    expires_at = time.time() + int(data.get('expires_in', 86400))
    return token, expires_at


def verify_minecraft_ownership_and_profile(mc_access_token: str) -> dict:
    """Strictly verifies both Java Edition entitlement (/entitlements/mcstore) and active profile (/minecraft/profile)."""
    auth_headers = {'Authorization': f'Bearer {mc_access_token}', 'Accept': 'application/json'}

    ent_status, ent_raw = _auth_request(MC_ENTITLEMENTS_URL, method='GET', headers=auth_headers)
    if ent_status != 200:
        raise MinecraftOwnershipError(
            f'Não foi possível confirmar a licença de Minecraft: Java Edition (HTTP {ent_status}).'
        )
    ent_data = _parse_json_safe(ent_raw)
    items = ent_data.get('items') or []
    entitlement_names = {
        str(item.get('name') or '')
        for item in items
        if isinstance(item, dict)
    }
    if not entitlement_names.intersection({'product_minecraft', 'game_minecraft'}):
        raise MinecraftOwnershipError(
            'Esta conta Microsoft não possui uma licença oficial de Minecraft: Java Edition. '
            'O Pluma Client exige uma cópia legítima do jogo para iniciar.'
        )

    prof_status, prof_raw = _auth_request(MC_PROFILE_URL, method='GET', headers=auth_headers)
    if prof_status == 404:
        raise MinecraftOwnershipError(
            'Esta conta Microsoft não possui um perfil de Minecraft: Java Edition criado.'
        )
    prof_data = _parse_json_safe(prof_raw)
    mc_uuid = str(prof_data.get('id') or '').replace('-', '').strip().lower()
    mc_name = str(prof_data.get('name') or '').strip()
    if prof_status != 200 or not re.fullmatch(r'[a-f0-9]{32}', mc_uuid) or not mc_name:
        raise MinecraftOwnershipError('Perfil oficial de Minecraft inválido ou indisponível.')

    skin_url = ''
    for sk in prof_data.get('skins') or []:
        if isinstance(sk, dict) and sk.get('state') == 'ACTIVE' and sk.get('url'):
            skin_url = str(sk['url'])
            break

    return {
        'uuid': mc_uuid,
        'username': mc_name,
        'skin_url': skin_url,
        'entitlements': sorted(entitlement_names),
    }


def complete_minecraft_chain(msa_tokens: dict) -> dict:
    """Executes XBL -> XSTS -> Minecraft Services -> Ownership/Profile verification."""
    xbl_token, xbl_uhs = authenticate_xbox_live(msa_tokens['msa_access_token'])
    xsts_token, xsts_uhs, xuid = authorize_xsts(xbl_token)
    uhs = xsts_uhs or xbl_uhs
    mc_token, mc_expires_at = login_minecraft_with_xbox(uhs, xsts_token)
    profile = verify_minecraft_ownership_and_profile(mc_token)
    return {
        'username': profile['username'],
        'uuid': profile['uuid'],
        'xuid': xuid,
        'skin_url': profile['skin_url'],
        'entitlements': profile['entitlements'],
        'mc_access_token': mc_token,
        'mc_expires_at': mc_expires_at,
        'msa_refresh_token': msa_tokens.get('msa_refresh_token', ''),
        'msa_expires_at': msa_tokens.get('msa_expires_at', 0.0),
        'verified_at': time.time(),
    }


def redact_command_for_log(command: list[str]) -> list[str]:
    """Scrub sensitive tokens before printing or logging any launch command."""
    redacted = list(command)
    for i in range(len(redacted) - 1):
        if redacted[i] in ('--accessToken', '--xuid'):
            redacted[i + 1] = '<REDACTED>'
    return redacted


# ---------------------------------------------------------------------------
# Persistent Session Manager (Windows DPAPI + RFC 8252 Loopback Login)
# ---------------------------------------------------------------------------
_CALLBACK_OK_HTML = """<!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8"><title>Pluma Client — Login Microsoft</title>
<style>body{background:#0a0e0c;color:#f3faf6;font-family:Segoe UI,system-ui,sans-serif;display:grid;place-items:center;height:100vh;margin:0}
.box{background:#101612;border:1px solid #22ff7a;border-radius:12px;padding:28px 34px;max-width:420px;text-align:center}
h1{color:#22ff7a;font-size:20px;margin:0 0 10px}p{color:#b7cac0;font-size:14px;line-height:1.5;margin:0}</style></head>
<body><div class="box"><h1>Autorização concluída</h1>
<p>Retorne ao Pluma Client. Você já pode fechar esta aba do navegador.</p></div></body></html>"""

_CALLBACK_ERR_HTML = """<!doctype html>
<html lang="pt-BR"><head><meta charset="utf-8"><title>Pluma Client — Login Microsoft</title>
<style>body{background:#0a0e0c;color:#f3faf6;font-family:Segoe UI,system-ui,sans-serif;display:grid;place-items:center;height:100vh;margin:0}
.box{background:#101612;border:1px solid #ff5470;border-radius:12px;padding:28px 34px;max-width:420px;text-align:center}
h1{color:#ff6b81;font-size:20px;margin:0 0 10px}p{color:#d5c1c6;font-size:14px;line-height:1.5;margin:0}</style></head>
<body><div class="box"><h1>Autenticação cancelada ou recusada</h1>
<p>Você pode fechar esta aba e tentar novamente no Pluma Client.</p></div></body></html>"""


class MsaSessionStore:
    """Manages Microsoft Entra Client ID and DPAPI-encrypted session persistence."""

    def __init__(self, data_root: Path, bundle_dir: Path | None = None):
        self.data_root = data_root.absolute()
        self.bundle_dir = (bundle_dir or data_root.parent).absolute()
        self.session_file = self.data_root / 'auth-session.dpapi'
        self.client_id_override_file = self.data_root / 'msa-client-id.txt'
        self._lock = threading.Lock()
        self._session: dict | None = None
        self._load_stored_session()

    def get_client_id(self) -> str:
        env_id = os.environ.get('PLUMA_MSA_CLIENT_ID', '').strip()
        if env_id:
            try:
                return validate_client_id(env_id)
            except MsaAuthError:
                pass
        if self.client_id_override_file.is_file():
            try:
                raw = self.client_id_override_file.read_text('utf-8').strip()
                if raw:
                    return validate_client_id(raw)
            except (OSError, MsaAuthError):
                pass
        for base in (self.bundle_dir, self.data_root.parent):
            cfg = base / 'msa_config.json'
            if cfg.is_file():
                try:
                    loaded = json.loads(cfg.read_text('utf-8'))
                    cid = str(loaded.get('client_id') or '').strip()
                    if cid:
                        return validate_client_id(cid)
                except (OSError, json.JSONDecodeError, MsaAuthError):
                    pass
        return ''

    def save_client_id(self, raw_id: str) -> str:
        clean = validate_client_id(raw_id)
        self.data_root.mkdir(parents=True, exist_ok=True)
        if not clean:
            self.client_id_override_file.unlink(missing_ok=True)
            return ''
        fd, tmp = tempfile.mkstemp(dir=self.data_root, prefix='.cid-', suffix='.tmp')
        try:
            with os.fdopen(fd, 'w', encoding='utf-8') as f:
                f.write(clean + '\n')
            os.replace(tmp, self.client_id_override_file)
        finally:
            Path(tmp).unlink(missing_ok=True)
        return clean

    def _load_stored_session(self) -> None:
        if not self.session_file.is_file():
            return
        try:
            cipher = self.session_file.read_bytes()
            plain = dpapi_unprotect(cipher)
            data = json.loads(plain.decode('utf-8'))
            if isinstance(data, dict) and data.get('uuid') and data.get('username') and data.get('mc_access_token'):
                self._session = data
        except Exception:
            self._session = None

    def _persist_session(self, session: dict) -> None:
        self.data_root.mkdir(parents=True, exist_ok=True)
        payload = json.dumps(session, ensure_ascii=False).encode('utf-8')
        cipher = dpapi_protect(payload)
        fd, tmp = tempfile.mkstemp(dir=self.data_root, prefix='.auth-', suffix='.tmp')
        try:
            with os.fdopen(fd, 'wb') as f:
                f.write(cipher)
            os.replace(tmp, self.session_file)
        finally:
            Path(tmp).unlink(missing_ok=True)

    def public_account_info(self) -> dict:
        with self._lock:
            s = self._session
            cid = self.get_client_id()
            if not s:
                return {
                    'authenticated': False,
                    'username': '',
                    'uuid': '',
                    'skin_url': '',
                    'client_id': cid,
                    'client_id_configured': bool(cid),
                    'revoke_url': MSA_REVOKE_URL,
                }
            return {
                'authenticated': True,
                'username': str(s['username']),
                'uuid': str(s['uuid']),
                'skin_url': str(s.get('skin_url') or ''),
                'entitlements': list(s.get('entitlements') or []),
                'expires_at': float(s.get('mc_expires_at') or 0.0),
                'client_id': cid,
                'client_id_configured': bool(cid),
                'revoke_url': MSA_REVOKE_URL,
            }

    def sign_out(self) -> None:
        with self._lock:
            self._session = None
            try:
                self.session_file.unlink(missing_ok=True)
            except OSError:
                pass

    def require_valid_session(self) -> dict:
        """Returns an active, ownership-verified Minecraft session, silently refreshing via MSA refresh_token if needed."""
        with self._lock:
            s = dict(self._session) if self._session else None
        if not s:
            raise MsaAuthError(
                'Autenticação Microsoft obrigatória. Faça login com uma conta Microsoft que possua Minecraft: Java Edition antes de iniciar.'
            )
        if time.time() < float(s.get('mc_expires_at', 0.0)) - 120.0:
            return s
        client_id = self.get_client_id()
        if not client_id:
            raise MsaAuthError('Microsoft Entra Application (Client) ID não configurado.')
        refreshed_msa = refresh_microsoft_token(client_id, str(s.get('msa_refresh_token') or ''))
        fresh = complete_minecraft_chain(refreshed_msa)
        with self._lock:
            self._session = fresh
            self._persist_session(fresh)
        return dict(fresh)

    def sign_in_interactive(self, timeout_seconds: int = 180, status_cb=lambda msg: None) -> dict:
        """Runs RFC 8252 external system browser OAuth 2.0 + PKCE login and verifies Minecraft ownership."""
        client_id = self.get_client_id()
        if not client_id:
            raise MsaAuthError(
                'Configure o Microsoft Entra Application (Client) ID em Configurações → Conta (ou msa_config.json) antes de entrar.'
            )

        verifier, challenge = generate_pkce_pair()
        expected_state = secrets.token_urlsafe(32)
        result: dict[str, str] = {}
        received = threading.Event()

        class _CallbackHandler(BaseHTTPRequestHandler):
            def do_GET(self):
                parsed = urllib.parse.urlsplit(self.path)
                if parsed.path != '/callback':
                    self.send_response(404)
                    self.end_headers()
                    return
                params = urllib.parse.parse_qs(parsed.query)
                if 'code' in params:
                    result['code'] = params['code'][0]
                    result['state'] = (params.get('state') or [''])[0]
                    body = _CALLBACK_OK_HTML.encode('utf-8')
                    self.send_response(200)
                else:
                    result['error'] = (params.get('error_description') or params.get('error') or ['Login cancelado.'])[0]
                    body = _CALLBACK_ERR_HTML.encode('utf-8')
                    self.send_response(400)
                self.send_header('Content-Type', 'text/html; charset=utf-8')
                self.send_header('Content-Length', str(len(body)))
                self.send_header('Cache-Control', 'no-store')
                self.end_headers()
                self.wfile.write(body)
                received.set()

            def log_message(self, format, *args):
                return

        server = HTTPServer(('127.0.0.1', 0), _CallbackHandler)
        port = server.server_address[1]
        redirect_uri = f'http://localhost:{port}/callback'
        srv_thread = threading.Thread(target=server.serve_forever, daemon=True)
        srv_thread.start()

        try:
            query = urllib.parse.urlencode({
                'client_id': client_id,
                'response_type': 'code',
                'redirect_uri': redirect_uri,
                'response_mode': 'query',
                'scope': MSA_SCOPES,
                'state': expected_state,
                'code_challenge': challenge,
                'code_challenge_method': 'S256',
                'prompt': 'select_account',
            })
            auth_url = f'{MSA_AUTHORIZE_URL}?{query}'
            check_auth_url(auth_url)
            status_cb('Abrindo navegador oficial da Microsoft…')
            webbrowser.open(auth_url)
            status_cb('Aguardando autorização no navegador…')
            if not received.wait(timeout=timeout_seconds):
                raise MsaAuthError('Tempo esgotado aguardando o login Microsoft no navegador.')
        finally:
            server.shutdown()
            server.server_close()

        if result.get('error'):
            raise MsaAuthError(f"Login Microsoft cancelado: {result['error']}")
        if not hmac.compare_digest(result.get('state', ''), expected_state):
            raise MsaAuthError('Falha de validação CSRF (state mismatch) no retorno OAuth.')
        code = result.get('code', '')
        if not code:
            raise MsaAuthError('Código de autorização OAuth ausente.')

        status_cb('Trocando código PKCE na Microsoft…')
        msa_tokens = exchange_authorization_code(client_id, code, redirect_uri, verifier)
        status_cb('Autenticando Xbox Live, XSTS e verificando licença Minecraft…')
        session = complete_minecraft_chain(msa_tokens)
        with self._lock:
            self._session = session
            self._persist_session(session)
        return self.public_account_info()
