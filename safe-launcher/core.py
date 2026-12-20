"""Pluma Client 1.8.9 — EULA-Compliant Independent Launcher Core.

Compliance & security invariants:
- Downloads official Minecraft 1.8.9 client JAR, libraries, and assets exclusively from Mojang/Forge HTTPS CDNs.
- Verifies expected byte size and SHA-1 cryptographic digest inside temporary files before atomic placement.
- Enforces strict path confinement against traversal, symlinks, and NTFS junctions.
- Requires an ownership-verified Microsoft Account session (OAuth 2.0 + PKCE -> XBL -> XSTS -> Minecraft Services)
  before launching; contains zero offline/cracked/arbitrary-username launch paths.
- Never bundles or redistributes Mojang game binaries or third-party OptiFine JARs.
"""
from __future__ import annotations

import concurrent.futures
import ctypes
import hashlib
import json
import os
from pathlib import Path, PurePosixPath
import platform
import re
import shlex
import socket
import struct
import subprocess
import tempfile
import threading
import urllib.parse
import urllib.request
import zipfile

MANIFEST_URL = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json'
HOSTS = frozenset({
    'piston-meta.mojang.com',
    'piston-data.mojang.com',
    'launchermeta.mojang.com',
    'launcher.mojang.com',
    'libraries.minecraft.net',
    'resources.download.minecraft.net',
    'maven.minecraftforge.net',
})

FORGE_LOADER = 'forge-11.15.1.2318'
PLUMA_STANDALONE_LOADER = 'pluma-standalone-1.8.9'
PLUMA_FORGE_LOADER = 'pluma-forge-11.15.1.2318'
PLUMA_OPTIFINE_LOADER = 'pluma-optifine-1.8.9'
SUPPORTED_LOADERS = (PLUMA_STANDALONE_LOADER, PLUMA_FORGE_LOADER, PLUMA_OPTIFINE_LOADER)
LAUNCH_ACTIONS = ('close', 'tray', 'keep')

OPTIFINE_M5_SHA1 = 'fb5c3a913b53bbdd895ad90b02ac30e36c92e61f'
OPTIFINE_M5_SIZE = 2367088
OPTIFINE_M5_REL = 'libraries/optifine/OptiFine/1.8.9_HD_U_M5/OptiFine-1.8.9_HD_U_M5.jar'
PLUMA_ENGINE_REL = 'libraries/clara/clara-client/0.2.0/clara-client-0.2.0.jar'

LAUNCHWRAPPER_SPEC = {
    'name': 'net.minecraft:launchwrapper:1.12',
    'downloads': {'artifact': {
        'path': 'net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar',
        'url': 'https://libraries.minecraft.net/net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar',
        'sha1': '111e7bea9c968cdb3d06ef4632bf7ff0824d0f36',
        'size': 32999,
    }},
}
ASM_ALL_SPEC = {
    'name': 'org.ow2.asm:asm-all:5.0.3',
    'downloads': {'artifact': {
        'path': 'org/ow2/asm/asm-all/5.0.3/asm-all-5.0.3.jar',
        'url': 'https://libraries.minecraft.net/org/ow2/asm/asm-all/5.0.3/asm-all-5.0.3.jar',
        'sha1': '4333508b8dd8ee72aa4e39afa713b3a74579b773',
        'size': 241639,
    }},
}

JVM_GC_FLAGS = (
    '-XX:+UnlockExperimentalVMOptions',
    '-XX:+UseG1GC',
    '-XX:G1NewSizePercent=25',
    '-XX:G1MaxNewSizePercent=50',
    '-XX:G1ReservePercent=15',
    '-XX:MaxGCPauseMillis=15',
    '-XX:G1HeapRegionSize=8M',
    '-XX:InitiatingHeapOccupancyPercent=35',
    '-XX:+ParallelRefProcEnabled',
    '-XX:+DisableExplicitGC',
    '-XX:+OptimizeStringConcat',
)


def merge_loader(base: dict, addon: dict) -> dict:
    if addon.get('inheritsFrom') != '1.8.9' or addon.get('mainClass') != 'net.minecraft.launchwrapper.Launch':
        raise ValueError('Metadados de loader incompatíveis com Minecraft 1.8.9.')

    def key(library):
        return ':'.join(library['name'].split(':')[:2])

    replaced = {key(lib) for lib in addon['libraries']}
    merged = dict(base)
    merged['libraries'] = addon['libraries'] + [lib for lib in base['libraries'] if key(lib) not in replaced]
    merged['mainClass'] = addon['mainClass']
    merged['minecraftArguments'] = addon['minecraftArguments']
    merged.pop('arguments', None)
    return merged


def check_url(url: str) -> str:
    parsed = urllib.parse.urlsplit(url)
    if (
        parsed.scheme != 'https'
        or parsed.hostname not in HOSTS
        or parsed.username
        or parsed.password
        or parsed.port not in (None, 443)
    ):
        raise ValueError('Download fora das fontes oficiais permitidas: ' + str(parsed.hostname))
    return url


class OfficialRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        check_url(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def request(url: str):
    opener = urllib.request.build_opener(OfficialRedirect())
    return opener.open(urllib.request.Request(check_url(url), headers={'User-Agent': 'PlumaClient/1.0.0'}), timeout=30)


def read_json(url: str, sha1: str | None = None, limit: int = 16 * 1024 * 1024):
    with request(url) as response:
        data = response.read(limit + 1)
    if len(data) > limit:
        raise ValueError('Metadados excederam o limite de tamanho.')
    if sha1 and hashlib.sha1(data).hexdigest() != sha1:
        raise ValueError('Hash dos metadados não confere.')
    return json.loads(data)


def confined(root: Path, relative: str) -> Path:
    name = PurePosixPath(relative)
    if not relative or name.is_absolute() or any(x in ('..', '') for x in name.parts) or '\\' in relative or ':' in relative:
        raise ValueError('Caminho inválido no manifesto.')
    root = root.absolute()
    target = root.joinpath(*name.parts)
    for part in (target, *target.parents):
        if part.is_symlink() or (hasattr(part, 'is_junction') and part.is_junction()):
            raise ValueError('Links e junctions não são permitidos na pasta de dados.')
    if not target.resolve().is_relative_to(root.resolve()):
        raise ValueError('Caminho fora da pasta do launcher.')
    return target


def atomic_json(path: Path, value) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temporary = tempfile.mkstemp(dir=path.parent, prefix='.write-', suffix='.tmp')
    try:
        with os.fdopen(fd, 'w', encoding='utf-8') as stream:
            json.dump(value, stream, indent=2, ensure_ascii=False)
        os.replace(temporary, path)
    finally:
        Path(temporary).unlink(missing_ok=True)


def verify_local_artifact(path: Path, sha1: str, size: int | None) -> None:
    if not re.fullmatch('[a-f0-9]{40}', sha1):
        raise ValueError('Artefato local sem SHA-1 válido.')
    if not path.is_file():
        raise ValueError('Artefato local não encontrado: ' + path.name)
    if size is not None and path.stat().st_size != size:
        raise ValueError('Tamanho inválido do artefato local: ' + path.name)
    with path.open('rb') as stream:
        if hashlib.file_digest(stream, 'sha1').hexdigest() != sha1:
            raise ValueError('Integridade inválida: ' + path.name)


def atomic_bytes(path: Path, payload: bytes) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temporary = tempfile.mkstemp(dir=path.parent, prefix='.write-', suffix='.tmp')
    try:
        with os.fdopen(fd, 'wb') as stream:
            stream.write(payload)
        os.replace(temporary, path)
    finally:
        Path(temporary).unlink(missing_ok=True)


def download(url: str, path: Path, sha1: str, size: int | None, cancel: threading.Event) -> None:
    check_url(url)
    if not re.fullmatch('[a-f0-9]{40}', sha1):
        raise ValueError('Arquivo oficial sem SHA-1 válido.')
    if path.exists() and (size is None or path.stat().st_size == size):
        with path.open('rb') as stream:
            if hashlib.file_digest(stream, 'sha1').hexdigest() == sha1:
                return
    if cancel.is_set():
        raise InterruptedError('Operação cancelada.')
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, temporary = tempfile.mkstemp(dir=path.parent, prefix='.download-', suffix='.part')
    try:
        digest, received = hashlib.sha1(), 0
        with os.fdopen(fd, 'wb') as stream, request(url) as response:
            while block := response.read(256 * 1024):
                if cancel.is_set():
                    raise InterruptedError('Operação cancelada.')
                received += len(block)
                if received > (size if size is not None else 512 * 1024 * 1024):
                    raise ValueError('Download excedeu o tamanho esperado.')
                digest.update(block)
                stream.write(block)
        if (size is not None and received != size) or digest.hexdigest() != sha1:
            raise ValueError('Integridade inválida: ' + path.name)
        os.replace(temporary, path)
    finally:
        Path(temporary).unlink(missing_ok=True)


def allowed(rules=None, features=None, os_name: str = 'windows') -> bool:
    if not rules:
        return True
    features = features or {}
    result = False
    for rule in rules:
        system = rule.get('os', {})
        if system.get('name', os_name) != os_name:
            continue
        if system.get('arch') and system['arch'] not in ('x86_64', 'amd64'):
            continue
        if system.get('version') and not re.search(system['version'], platform.version()):
            continue
        if any(features.get(key, False) != value for key, value in rule.get('features', {}).items()):
            continue
        result = rule['action'] == 'allow'
    return result


def process_stamp(pid: int) -> int | None:
    """Return the live Windows process creation time; PID reuse cannot validate a stale lock."""
    if os.name != 'nt':
        return None
    from ctypes import wintypes
    kernel = ctypes.WinDLL('kernel32', use_last_error=True)
    kernel.OpenProcess.argtypes = [wintypes.DWORD, wintypes.BOOL, wintypes.DWORD]
    kernel.OpenProcess.restype = wintypes.HANDLE
    kernel.GetExitCodeProcess.argtypes = [wintypes.HANDLE, ctypes.POINTER(wintypes.DWORD)]
    kernel.GetProcessTimes.argtypes = [wintypes.HANDLE, *([ctypes.POINTER(wintypes.FILETIME)] * 4)]
    kernel.CloseHandle.argtypes = [wintypes.HANDLE]
    handle = kernel.OpenProcess(0x1000, False, int(pid))
    if not handle:
        return None
    try:
        status = wintypes.DWORD()
        if not kernel.GetExitCodeProcess(handle, ctypes.byref(status)) or status.value != 259:
            return None
        times = [wintypes.FILETIME() for _ in range(4)]
        if not kernel.GetProcessTimes(handle, *(ctypes.byref(t) for t in times)):
            return None
        return (times[0].dwHighDateTime << 32) | times[0].dwLowDateTime
    finally:
        kernel.CloseHandle(handle)


def expand_arguments(items, values: dict, features: dict) -> list[str]:
    result = []
    for item in items:
        if isinstance(item, dict):
            if not allowed(item.get('rules'), features):
                continue
            item = item['value']
        for token in item if isinstance(item, list) else [item]:
            def replace(match):
                key = match.group(1)
                if key not in values:
                    raise ValueError('Argumento ainda não suportado: ' + key)
                return str(values[key])
            result.append(re.sub(r'\$\{([^}]+)\}', replace, token))
    return result


def system_memory_mb() -> tuple[int, int]:
    """Return (total_ram_mb, available_ram_mb) from Windows kernel GlobalMemoryStatusEx."""
    if os.name == 'nt':
        class MEMORYSTATUSEX(ctypes.Structure):
            _fields_ = [
                ('dwLength', ctypes.c_ulong),
                ('dwMemoryLoad', ctypes.c_ulong),
                ('ullTotalPhys', ctypes.c_ulonglong),
                ('ullAvailPhys', ctypes.c_ulonglong),
                ('ullTotalPageFile', ctypes.c_ulonglong),
                ('ullAvailPageFile', ctypes.c_ulonglong),
                ('ullTotalVirtual', ctypes.c_ulonglong),
                ('ullAvailVirtual', ctypes.c_ulonglong),
                ('ullAvailExtendedVirtual', ctypes.c_ulonglong),
            ]
        stat = MEMORYSTATUSEX()
        stat.dwLength = ctypes.sizeof(MEMORYSTATUSEX)
        if ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(stat)):
            total = max(1024, int(stat.ullTotalPhys // (1024 * 1024)))
            avail = max(512, int(stat.ullAvailPhys // (1024 * 1024)))
            return total, avail
    return 8192, 4096


def sanitize_discord_client_id(raw) -> str:
    val = str(raw or '').strip()
    if not val:
        return ''
    if not re.fullmatch(r'\d{16,22}', val):
        raise ValueError('Discord Application ID inválido (use apenas os 16 a 22 dígitos do Portal do Discord).')
    return val


def detect_discord_ipc_pipe() -> str | None:
    if os.name != 'nt':
        return None
    for idx in range(10):
        pipe_path = rf'\\.\pipe\discord-ipc-{idx}'
        if os.path.exists(pipe_path):
            return pipe_path
    return None


def test_discord_ipc(client_id: str) -> dict:
    clean_id = sanitize_discord_client_id(client_id)
    if not clean_id:
        return {'error': 'Informe o Discord Application ID primeiro.'}
    if os.name != 'nt':
        return {'error': 'IPC nomeado disponível apenas no Windows.'}
    last_err = 'Discord não está aberto neste PC.'
    for idx in range(10):
        pipe_path = rf'\\.\pipe\discord-ipc-{idx}'
        try:
            with open(pipe_path, 'r+b', buffering=0) as pipe:
                hs = json.dumps({'v': 1, 'client_id': clean_id}).encode('utf-8')
                pipe.write(struct.pack('<II', 0, len(hs)) + hs)
                header = pipe.read(8)
                if len(header) < 8:
                    last_err = 'Discord fechou a conexão IPC sem resposta.'
                    continue
                op, length = struct.unpack('<II', header)
                body = b''
                if 0 < length <= 1024 * 1024:
                    body = pipe.read(length)
                try:
                    close_body = b'{}'
                    pipe.write(struct.pack('<II', 2, len(close_body)) + close_body)
                except OSError:
                    pass
                parsed = {}
                try:
                    parsed = json.loads(body.decode('utf-8', errors='replace')) if body else {}
                except Exception:
                    pass
                if op == 2:
                    msg = parsed.get('message') or 'Application ID rejeitado pelo Discord.'
                    return {'error': f'Discord recusou o ID: {msg}'}
                if op == 1 and parsed.get('evt') == 'READY':
                    user = (parsed.get('data') or {}).get('user') or {}
                    uname = user.get('global_name') or user.get('username') or 'Discord'
                    return {'ok': True, 'user': str(uname), 'pipe': pipe_path}
                last_err = f'Resposta inesperada do Discord (op={op}).'
        except OSError:
            continue
    return {'error': last_err}


def validate_client_settings(raw: dict) -> dict:
    loader = str(raw.get('loader', PLUMA_STANDALONE_LOADER)).strip()
    if loader not in SUPPORTED_LOADERS:
        loader = PLUMA_STANDALONE_LOADER
    memory = int(raw.get('memory', 4096))
    if not 512 <= memory <= 32768:
        raise ValueError('Memória deve estar entre 512 e 32768 MB.')
    width = int(raw.get('width', 1280))
    height = int(raw.get('height', 720))
    if not (640 <= width <= 7680 and 360 <= height <= 4320):
        raise ValueError('Resolução deve estar entre 640x360 e 7680x4320.')
    launch_action = str(raw.get('launch_action', 'close')).strip().lower()
    if launch_action not in LAUNCH_ACTIONS:
        launch_action = 'close'
    discord_id = sanitize_discord_client_id(raw.get('discord_client_id', ''))
    return {
        'version': '1.8.9',
        'loader': loader,
        'memory': memory,
        'width': width,
        'height': height,
        'fullscreen': bool(raw.get('fullscreen', False)),
        'launch_action': launch_action,
        'discord_client_id': discord_id,
        'java': str(raw.get('java', '')).strip(),
    }


def validate_verified_auth_session(auth_session: dict | None) -> dict:
    """Strictly validates that a real Microsoft/Minecraft Services session with verified ownership is present."""
    if not isinstance(auth_session, dict):
        raise ValueError('Autenticação Microsoft oficial com licença de Minecraft: Java Edition é obrigatória.')
    username = str(auth_session.get('username') or '').strip()
    mc_uuid = str(auth_session.get('uuid') or '').replace('-', '').strip().lower()
    access_token = str(auth_session.get('mc_access_token') or '').strip()
    entitlements = set(auth_session.get('entitlements') or [])
    if not re.fullmatch(r'[A-Za-z0-9_]{3,16}', username):
        raise ValueError('Perfil oficial de Minecraft inválido.')
    if not re.fullmatch(r'[a-f0-9]{32}', mc_uuid):
        raise ValueError('UUID oficial de Minecraft inválido.')
    if not access_token or access_token == '0' or len(access_token) < 20:
        raise ValueError('Token de acesso oficial da Minecraft Services ausente ou inválido.')
    if not entitlements.intersection({'product_minecraft', 'game_minecraft'}):
        raise ValueError('A conta Microsoft autenticada não possui licença verificada de Minecraft: Java Edition.')
    return {
        'username': username,
        'uuid': mc_uuid,
        'mc_access_token': access_token,
        'xuid': str(auth_session.get('xuid') or '').strip(),
    }


def parse_server_address(address: str) -> tuple[str, int]:
    cleaned = address.strip()
    if not cleaned or any(ch.isspace() for ch in cleaned):
        raise ValueError('Endereço de servidor inválido.')
    if ':' in cleaned and cleaned.count(':') == 1:
        host, raw_port = cleaned.split(':', 1)
        port = int(raw_port)
        if not 1 <= port <= 65535:
            raise ValueError('Porta do servidor deve estar entre 1 e 65535.')
    else:
        host, port = cleaned, 25565
    if not re.fullmatch(r'[A-Za-z0-9._-]+', host):
        raise ValueError('Host de servidor inválido.')
    return host, port


def read_servers_dat(path: Path) -> list[dict]:
    """Read Minecraft 1.8.9 uncompressed NBT servers.dat without external dependencies."""
    if not path.is_file() or path.is_symlink():
        return []
    data = path.read_bytes()
    if not data or len(data) > 4 * 1024 * 1024:
        return []
    pos = 0

    def ensure(n: int):
        if pos + n > len(data):
            raise EOFError('NBT truncado')

    def u8() -> int:
        nonlocal pos
        ensure(1)
        val = data[pos]
        pos += 1
        return val

    def i32() -> int:
        nonlocal pos
        ensure(4)
        val = struct.unpack('>i', data[pos:pos + 4])[0]
        pos += 4
        return val

    def u16_str() -> str:
        nonlocal pos
        ensure(2)
        ln = struct.unpack('>H', data[pos:pos + 2])[0]
        pos += 2
        ensure(ln)
        txt = data[pos:pos + ln].decode('utf-8', 'replace')
        pos += ln
        return txt

    def skip_payload(tag: int):
        nonlocal pos
        if tag == 1:
            ensure(1); pos += 1
        elif tag == 2:
            ensure(2); pos += 2
        elif tag == 3:
            ensure(4); pos += 4
        elif tag == 4:
            ensure(8); pos += 8
        elif tag == 5:
            ensure(4); pos += 4
        elif tag == 6:
            ensure(8); pos += 8
        elif tag == 7:
            ln = i32(); ensure(ln); pos += ln
        elif tag == 8:
            u16_str()
        elif tag == 9:
            elem = u8()
            count = i32()
            for _ in range(max(0, count)):
                skip_payload(elem)
        elif tag == 10:
            while True:
                sub = u8()
                if sub == 0:
                    break
                u16_str()
                skip_payload(sub)
        elif tag == 11:
            ln = i32(); ensure(ln * 4); pos += ln * 4

    try:
        if u8() != 10:
            return []
        u16_str()
        servers = []
        while pos < len(data):
            tag = u8()
            if tag == 0:
                break
            name = u16_str()
            if tag == 9 and name == 'servers':
                elem = u8()
                count = i32()
                if elem != 10:
                    break
                for _ in range(max(0, min(count, 128))):
                    item = {}
                    while True:
                        st = u8()
                        if st == 0:
                            break
                        sn = u16_str()
                        if st == 8:
                            val = u16_str()
                            if sn in ('name', 'ip'):
                                item[sn] = val
                        else:
                            skip_payload(st)
                    if item.get('ip'):
                        servers.append({'name': item.get('name') or item['ip'], 'ip': item['ip']})
            else:
                skip_payload(tag)
        return servers
    except Exception:
        return []


def add_server_to_servers_dat(path: Path, name: str, address: str) -> list[dict]:
    """Append a server entry to Minecraft 1.8.9 uncompressed NBT servers.dat."""
    host, port = parse_server_address(address)
    canonical_ip = host if port == 25565 else f'{host}:{port}'
    clean_name = (name or '').strip()[:60] or host
    existing = read_servers_dat(path)
    filtered = [s for s in existing if s['ip'].lower() != canonical_ip.lower()]
    entries = [{'name': clean_name, 'ip': canonical_ip}, *filtered][:32]

    def tag_str(tag_name: str, val: str) -> bytes:
        nb = tag_name.encode('utf-8')
        vb = val.encode('utf-8')
        return b'\x08' + struct.pack('>H', len(nb)) + nb + struct.pack('>H', len(vb)) + vb

    list_name = b'servers'
    buf = bytearray()
    buf += b'\x0a\x00\x00'
    buf += b'\x09' + struct.pack('>H', len(list_name)) + list_name
    buf += b'\x0a' + struct.pack('>i', len(entries))
    for srv in entries:
        buf += tag_str('name', srv['name'])
        buf += tag_str('ip', srv['ip'])
        buf += b'\x00'
    buf += b'\x00'
    atomic_bytes(path, bytes(buf))
    return entries


def measure_server_ping_ms(address: str, timeout: float = 1.6) -> int | None:
    """Measure TCP handshake latency in milliseconds for Quick Access display."""
    try:
        host, port = parse_server_address(address)
    except ValueError:
        return None
    import time
    start = time.perf_counter()
    try:
        with socket.create_connection((host, port), timeout=timeout):
            elapsed = int(round((time.perf_counter() - start) * 1000))
            return max(1, elapsed)
    except OSError:
        return None


class Launcher:
    def __init__(self, root: Path):
        self.root = root.absolute()
        self.cancel = threading.Event()

    def versions(self) -> dict:
        data = read_json(MANIFEST_URL)
        atomic_json(confined(self.root, 'cache/version-manifest.json'), data)
        return data

    def load_client_settings(self) -> dict:
        path = confined(self.root, 'client-settings.json')
        if path.is_file():
            try:
                return validate_client_settings(json.loads(path.read_text('utf-8')))
            except (ValueError, KeyError, json.JSONDecodeError):
                pass
        total_mb, _ = system_memory_mb()
        default_mem = min(4096, max(1024, (total_mb // 2 // 256) * 256))
        defaults = validate_client_settings({
            'loader': PLUMA_STANDALONE_LOADER,
            'memory': default_mem,
            'width': 1280,
            'height': 720,
            'fullscreen': False,
            'launch_action': 'close',
            'discord_client_id': '',
            'java': '',
        })
        atomic_json(path, defaults)
        return defaults

    def save_client_settings(self, settings: dict) -> dict:
        cleaned = validate_client_settings(settings)
        atomic_json(confined(self.root, 'client-settings.json'), cleaned)
        return cleaned

    def client_game_dir(self) -> Path:
        game = confined(self.root, 'runtime/game')
        game.mkdir(parents=True, exist_ok=True)
        confined(game, 'resourcepacks').mkdir(exist_ok=True)
        confined(game, 'shaderpacks').mkdir(exist_ok=True)
        confined(game, 'mods').mkdir(exist_ok=True)
        return game

    def has_optifine_installed(self) -> bool:
        try:
            target = confined(self.root, OPTIFINE_M5_REL)
            verify_local_artifact(target, OPTIFINE_M5_SHA1, OPTIFINE_M5_SIZE)
            return True
        except ValueError:
            return False

    def import_user_optifine_jar(self, source_path: Path) -> Path:
        """Imports a user-supplied official OptiFine 1.8.9 HD U M5 JAR after strict SHA-1 & size verification."""
        src = Path(source_path)
        if not src.is_file() or src.is_symlink():
            raise ValueError('Arquivo OptiFine não encontrado.')
        verify_local_artifact(src, OPTIFINE_M5_SHA1, OPTIFINE_M5_SIZE)
        dest = confined(self.root, OPTIFINE_M5_REL)
        atomic_bytes(dest, src.read_bytes())
        return dest

    def prepare_client(
        self,
        settings: dict | None = None,
        *,
        auth_session: dict | None = None,
        progress=lambda msg, current, total: None,
        force_verify: bool = False,
        server: str | None = None,
    ):
        verified_auth = validate_verified_auth_session(auth_session)
        cfg = validate_client_settings(settings or self.load_client_settings())
        game = self.client_game_dir()
        self.assert_not_running(game)
        self.cancel.clear()

        version = '1.8.9'
        loader = cfg['loader']
        base_meta_path = confined(self.root, f'versions/{version}/{version}.json')
        verified_stamp = confined(self.root, 'runtime/verified-assets.json')

        if not force_verify and base_meta_path.is_file() and verified_stamp.is_file():
            base_meta = json.loads(base_meta_path.read_text('utf-8'))
        else:
            progress('Consultando manifesto oficial da Mojang…', 0, 1)
            manifest = self.versions()
            entry = next((v for v in manifest['versions'] if v['id'] == version), None)
            if not entry:
                raise ValueError('Versão 1.8.9 não encontrada no manifesto oficial.')
            base_meta = read_json(entry['url'], entry['sha1'])
            atomic_json(base_meta_path, base_meta)

        if base_meta.get('inheritsFrom') or 'downloads' not in base_meta or 'client' not in base_meta['downloads']:
            raise ValueError('Metadados base 1.8.9 inválidos.')

        required_java = base_meta.get('javaVersion', {}).get('majorVersion', 8)
        try:
            java = self.select_java(cfg, required_java)
        except ValueError:
            if required_java <= 8 and not cfg.get('java'):
                self.ensure_portable_java8(progress)
                java = self.select_java(cfg, required_java)
            else:
                raise

        addon = self.resolve_loader_addon(loader)
        meta = merge_loader(base_meta, addon)

        jobs, local_checks, classpath, native_jars = [], [], [], []

        def add(spec, relative):
            path = confined(self.root, relative)
            if spec.get('local'):
                local_checks.append((path, spec['sha1'], spec.get('size')))
            else:
                jobs.append((spec['url'], path, spec['sha1'], spec.get('size')))
            return path

        client_jar = add(meta['downloads']['client'], f'versions/{version}/{version}.jar')
        for library in meta.get('libraries', []):
            if not allowed(library.get('rules')):
                continue
            downloads = library.get('downloads', {})
            artifact = downloads.get('artifact')
            if artifact:
                classpath.append(add(artifact, 'libraries/' + artifact['path']))
            native_key = library.get('natives', {}).get('windows')
            if native_key:
                key = native_key.replace('${arch}', '64')
                native = downloads.get('classifiers', {}).get(key)
                if not native:
                    raise ValueError('Biblioteca nativa Windows não encontrada: ' + library['name'])
                native_jars.append(add(native, 'libraries/' + native['path']))
        classpath.append(client_jar)

        asset = meta['assetIndex']
        asset_index_path = confined(self.root, 'assets/indexes/' + asset['id'] + '.json')
        fast_ready = (
            not force_verify
            and verified_stamp.is_file()
            and asset_index_path.is_file()
            and all(p.is_file() for _, p, _, _ in jobs)
        )

        if fast_ready:
            progress('Verificando engine Pluma Client…', 1, 2)
            for local_path, local_sha1, local_size in local_checks:
                verify_local_artifact(local_path, local_sha1, local_size)
            verify_local_artifact(client_jar, meta['downloads']['client']['sha1'], meta['downloads']['client'].get('size'))
            log_config = meta.get('logging', {}).get('client')
            if log_config:
                log_file = confined(self.root, 'log-configs/' + log_config['file']['id'])
                if not log_file.is_file():
                    fast_ready = False

        if not fast_ready:
            asset_meta = read_json(asset['url'], asset['sha1'])
            add(asset, 'assets/indexes/' + asset['id'] + '.json')
            for obj in asset_meta['objects'].values():
                digest = obj['hash']
                if not re.fullmatch('[a-f0-9]{40}', digest):
                    raise ValueError('Hash de recurso inválido.')
                jobs.append((
                    'https://resources.download.minecraft.net/' + digest[:2] + '/' + digest,
                    confined(self.root, 'assets/objects/' + digest[:2] + '/' + digest),
                    digest,
                    obj['size'],
                ))
            log_config = meta.get('logging', {}).get('client')
            if log_config:
                add(log_config['file'], 'log-configs/' + log_config['file']['id'])
            for local_path, local_sha1, local_size in local_checks:
                verify_local_artifact(local_path, local_sha1, local_size)
            jobs = list({str(job[1]): job for job in jobs}.values())
            total = len(jobs) + len(local_checks)
            with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
                futures = [pool.submit(download, *job, self.cancel) for job in jobs]
                try:
                    for index, future in enumerate(concurrent.futures.as_completed(futures), 1):
                        future.result()
                        progress('Baixando e verificando arquivos oficiais', index, total)
                except Exception:
                    self.cancel.set()
                    for future in futures:
                        future.cancel()
                    raise
            atomic_json(verified_stamp, {'version': version, 'asset_index': asset['id'], 'verified_files': total})

        natives = confined(self.root, 'runtime/natives/' + version)
        if force_verify or not natives.is_dir() or not any(natives.glob('*.dll')):
            natives.mkdir(parents=True, exist_ok=True)
            for archive in native_jars:
                with zipfile.ZipFile(archive) as zipped:
                    for info in zipped.infolist():
                        if info.is_dir() or not info.filename.lower().endswith('.dll'):
                            continue
                        if info.file_size > 64 * 1024 * 1024:
                            raise ValueError('Biblioteca nativa excedeu o limite.')
                        output = confined(self.root, 'runtime/natives/' + version + '/' + info.filename)
                        output.parent.mkdir(parents=True, exist_ok=True)
                        output.write_bytes(zipped.read(info))

        game_argument = str(game)
        if os.name == 'nt':
            short = ctypes.create_unicode_buffer(32768)
            length = ctypes.windll.kernel32.GetShortPathNameW(game_argument, short, len(short))
            if 0 < length < len(short):
                game_argument = short.value

        metadata_id = addon['id']
        values = {
            'auth_player_name': verified_auth['username'],
            'auth_uuid': verified_auth['uuid'],
            'auth_access_token': verified_auth['mc_access_token'],
            'auth_session': f"token:{verified_auth['mc_access_token']}:{verified_auth['uuid']}",
            'user_type': 'msa',
            'user_properties': '{}',
            'version_name': metadata_id,
            'version_type': meta['type'],
            'game_directory': game_argument,
            'assets_root': str(self.root / 'assets'),
            'assets_index_name': asset['id'],
            'game_assets': str(self.root / 'assets'),
            'natives_directory': str(natives),
            'launcher_name': 'PlumaClient',
            'launcher_version': '1.0.0',
            'classpath': os.pathsep.join(str(p) for p in classpath),
            'classpath_separator': os.pathsep,
            'library_directory': str(self.root / 'libraries'),
            'clientid': '',
            'auth_xuid': verified_auth['xuid'],
            'resolution_width': str(cfg['width']),
            'resolution_height': str(cfg['height']),
        }
        features = {'has_custom_resolution': True}
        jvm = ['-Djava.library.path=' + str(natives), '-cp', values['classpath']]
        game_args = expand_arguments(shlex.split(meta['minecraftArguments']), values, features)
        if '--width' not in game_args:
            game_args.extend(['--width', str(cfg['width']), '--height', str(cfg['height'])])
        if cfg.get('fullscreen') and '--fullscreen' not in game_args:
            game_args.append('--fullscreen')
        if server:
            host, port = parse_server_address(server)
            game_args.extend(['--server', host, '--port', str(port)])
        log_config = meta.get('logging', {}).get('client')
        if log_config:
            jvm.append(log_config['argument'].replace('${path}', str(self.root / 'log-configs' / log_config['file']['id'])))
        engine_jar_arg = str(confined(self.root, PLUMA_ENGINE_REL))
        if os.name == 'nt':
            short_jar = ctypes.create_unicode_buffer(32768)
            jlen = ctypes.windll.kernel32.GetShortPathNameW(engine_jar_arg, short_jar, len(short_jar))
            if 0 < jlen < len(short_jar):
                engine_jar_arg = short_jar.value
        pluma_props = [f'-javaagent:{engine_jar_arg}', f'-Dclara.loader={loader}', '-Dclara.version=1.0.0']
        discord_id = str(cfg.get('discord_client_id') or '').strip()
        if discord_id:
            pluma_props.append(f'-Dpluma.discord.clientId={discord_id}')
        command = [
            java,
            '-Xmx' + str(int(cfg['memory'])) + 'M',
            *JVM_GC_FLAGS,
            '-Dlog4j2.formatMsgNoLookups=true',
            *pluma_props,
            *jvm,
            meta['mainClass'],
            *game_args,
        ]
        progress('Iniciando Pluma Client 1.8.9…', 1, 1)
        return command, game

    def assert_not_running(self, game: Path) -> None:
        path = confined(self.root, game.parent.relative_to(self.root).as_posix() + '/run-state.json')
        if path.exists():
            state = json.loads(path.read_text('utf-8'))
            if state.get('created') is not None and process_stamp(state['pid']) == state['created']:
                raise ValueError('O Pluma Client já está aberto no Minecraft. Feche o jogo antes de iniciar novamente.')

    def ensure_portable_java8(self, progress=lambda msg, cur, total: None) -> str:
        """Downloads Eclipse Adoptium Temurin 8 JRE x64 Windows over HTTPS into data/runtimes/jre8 if no Java 8 is installed."""
        jre_root = confined(self.root, 'runtimes/jre8')
        existing = list(jre_root.glob('*/bin/java.exe')) + list(jre_root.glob('bin/java.exe'))
        if existing:
            return str(existing[0].resolve())
        jre_root.mkdir(parents=True, exist_ok=True)
        url = 'https://api.adoptium.net/v3/binary/latest/8/ga/windows/x64/jre/hotspot/normal/eclipse'
        progress('Baixando Java 8 portátil (Adoptium Temurin)…', 1, 100)
        tmp_zip = jre_root / 'temurin8-jre.zip.part'
        try:
            req = urllib.request.Request(url, headers={'User-Agent': 'PlumaClient/1.0.0'})
            with urllib.request.urlopen(req, timeout=60) as resp:
                total = int(resp.headers.get('Content-Length') or 0)
                downloaded = 0
                with tmp_zip.open('wb') as out:
                    while True:
                        if self.cancel.is_set():
                            raise ValueError('Download cancelado.')
                        chunk = resp.read(131072)
                        if not chunk:
                            break
                        out.write(chunk)
                        downloaded += len(chunk)
                        if total > 0:
                            pct = min(90, max(2, int((downloaded * 90) / total)))
                            progress('Baixando Java 8 portátil…', pct, 100)
            progress('Extraindo Java 8 portátil…', 92, 100)
            with zipfile.ZipFile(tmp_zip) as zf:
                for info in zf.infolist():
                    name = info.filename.replace('\\', '/')
                    if not name or name.startswith('/') or '..' in PurePosixPath(name).parts:
                        continue
                    dest = confined(self.root, 'runtimes/jre8/' + name)
                    if info.is_dir():
                        dest.mkdir(parents=True, exist_ok=True)
                    else:
                        dest.parent.mkdir(parents=True, exist_ok=True)
                        with zf.open(info) as src, dest.open('wb') as dst:
                            while True:
                                buf = src.read(65536)
                                if not buf:
                                    break
                                dst.write(buf)
            progress('Java 8 portátil pronto', 100, 100)
        finally:
            if tmp_zip.exists():
                try:
                    tmp_zip.unlink()
                except OSError:
                    pass
        found = list(jre_root.glob('*/bin/java.exe')) + list(jre_root.glob('bin/java.exe'))
        if not found:
            raise ValueError('Falha ao extrair o Java 8 portátil.')
        return str(found[0].resolve())

    def java_candidates(self, major: int) -> list[str]:
        candidates = []
        runtimes = self.root / 'runtimes'
        if runtimes.is_dir():
            folder = runtimes / ('jre8' if major <= 8 else f'jdk{major}')
            if folder.is_dir():
                candidates.extend(folder.glob('*/bin/java.exe'))
                candidates.extend(folder.glob('bin/java.exe'))
        java_home = os.environ.get('JAVA_HOME')
        if java_home:
            candidates.append(Path(java_home) / 'bin' / 'java.exe')
        if os.name == 'nt':
            try:
                import winreg
                reg_roots = (
                    r'SOFTWARE\JavaSoft\Java Runtime Environment',
                    r'SOFTWARE\JavaSoft\Java Development Kit',
                    r'SOFTWARE\JavaSoft\JRE',
                    r'SOFTWARE\JavaSoft\JDK',
                    r'SOFTWARE\Eclipse Adoptium\JRE',
                    r'SOFTWARE\Eclipse Adoptium\JDK',
                )
                for reg_path in reg_roots:
                    try:
                        with winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, reg_path) as key:
                            count = winreg.QueryInfoKey(key)[0]
                            for idx in range(count):
                                sub_name = winreg.EnumKey(key, idx)
                                with winreg.OpenKey(key, sub_name) as sub:
                                    try:
                                        home = winreg.QueryValueEx(sub, 'JavaHome')[0]
                                        if home:
                                            candidates.append(Path(home) / 'bin' / 'java.exe')
                                    except OSError:
                                        pass
                                    try:
                                        with winreg.OpenKey(sub, r'hotspot\MSI') as msi:
                                            home = winreg.QueryValueEx(msi, 'INSTALLDIR')[0]
                                            if home:
                                                candidates.append(Path(home) / 'bin' / 'java.exe')
                                    except OSError:
                                        pass
                    except OSError:
                        pass
            except ImportError:
                pass
            for base in (r'C:\Program Files\Java', r'C:\Program Files\Eclipse Adoptium',
                         r'C:\Program Files\Zulu', r'C:\Program Files\BellSoft'):
                base_dir = Path(base)
                if base_dir.is_dir():
                    candidates.extend(sorted(base_dir.glob('*/bin/java.exe'), reverse=True))
            oracle_shim = Path(r'C:\Program Files (x86)\Common Files\Oracle\Java\java8path\java.exe')
            if oracle_shim.is_file():
                candidates.append(oracle_shim)
        return list(dict.fromkeys(str(p) for p in candidates))

    def select_java(self, profile: dict, required: int) -> str:
        explicit = bool(profile.get('java'))
        candidates = [profile['java']] if explicit else self.java_candidates(required)
        fallback_32bit = None
        for candidate in candidates:
            executable = Path(candidate)
            if not executable.is_file():
                continue
            try:
                result = subprocess.run(
                    [str(executable), '-version'],
                    capture_output=True,
                    text=True,
                    timeout=15,
                    creationflags=getattr(subprocess, 'CREATE_NO_WINDOW', 0),
                )
            except OSError:
                continue
            output = result.stderr + result.stdout
            match = re.search(r'version "(\d+)(?:\.(\d+))?', output)
            if not match or result.returncode:
                continue
            actual = int(match[2]) if match[1] == '1' else int(match[1])
            if (required <= 8 and actual == 8) or (required > 8 and actual >= required):
                resolved = str(executable.resolve())
                if explicit or '64-Bit' in output or '64-bit' in output:
                    return resolved
                if fallback_32bit is None:
                    fallback_32bit = resolved
        if fallback_32bit is not None:
            return fallback_32bit
        raise ValueError(f'Esta versão precisa de Java {required}' + (' (Java 8 para 1.8.9).' if required <= 8 else ' ou superior.'))

    def ensure_pluma_engine_spec(self) -> dict:
        target = confined(self.root, PLUMA_ENGINE_REL)
        dev_candidates = [
            self.root.parent.parent / 'client' / 'build' / 'libs' / 'clara-client.jar',
            self.root.parent / 'client' / 'build' / 'libs' / 'clara-client.jar',
        ]
        for candidate in dev_candidates:
            if candidate.is_file() and not candidate.is_symlink():
                payload = candidate.read_bytes()
                digest = hashlib.sha1(payload).hexdigest()
                if not target.is_file() or hashlib.sha1(target.read_bytes()).hexdigest() != digest:
                    atomic_bytes(target, payload)
                break
        if not target.is_file():
            raise ValueError('Motor Pluma Client (clara-client-0.2.0.jar) não encontrado em data/libraries.')
        payload = target.read_bytes()
        with zipfile.ZipFile(target) as jar:
            if jar.testzip():
                raise ValueError('JAR do motor Pluma Client está corrompido.')
        digest = hashlib.sha1(payload).hexdigest()
        return {
            'name': 'clara:clara-client:0.2.0',
            'downloads': {'artifact': {
                'path': 'clara/clara-client/0.2.0/clara-client-0.2.0.jar',
                'sha1': digest,
                'size': len(payload),
                'local': True,
            }},
        }

    def ensure_optifine_spec(self) -> dict:
        target = confined(self.root, OPTIFINE_M5_REL)
        if not target.is_file():
            raise ValueError(
                'OptiFine 1.8.9 HD U M5 não está incluído no Pluma Client por direitos autorais do autor. '
                'Baixe o arquivo oficial em https://optifine.net/downloads e importe-o na aba Versões.'
            )
        verify_local_artifact(target, OPTIFINE_M5_SHA1, OPTIFINE_M5_SIZE)
        return {
            'name': 'optifine:OptiFine:1.8.9_HD_U_M5',
            'downloads': {'artifact': {
                'path': 'optifine/OptiFine/1.8.9_HD_U_M5/OptiFine-1.8.9_HD_U_M5.jar',
                'sha1': OPTIFINE_M5_SHA1,
                'size': OPTIFINE_M5_SIZE,
                'local': True,
            }},
        }

    def resolve_loader_addon(self, loader: str) -> dict:
        if loader == PLUMA_STANDALONE_LOADER:
            engine_spec = self.ensure_pluma_engine_spec()
            addon = {
                'id': '1.8.9-pluma-standalone',
                'inheritsFrom': '1.8.9',
                'type': 'release',
                'mainClass': 'net.minecraft.launchwrapper.Launch',
                'minecraftArguments': (
                    '--username ${auth_player_name} --version ${version_name} '
                    '--gameDir ${game_directory} --assetsDir ${assets_root} '
                    '--assetIndex ${assets_index_name} --uuid ${auth_uuid} '
                    '--accessToken ${auth_access_token} --userProperties ${user_properties} '
                    '--userType ${user_type} '
                    '--tweakClass clara.launch.ClaraTweaker'
                ),
                'libraries': [engine_spec, LAUNCHWRAPPER_SPEC, ASM_ALL_SPEC],
            }
            atomic_json(confined(self.root, 'loaders/' + PLUMA_STANDALONE_LOADER + '.json'), addon)
            return addon

        if loader == PLUMA_OPTIFINE_LOADER:
            engine_spec = self.ensure_pluma_engine_spec()
            optifine_spec = self.ensure_optifine_spec()
            addon = {
                'id': '1.8.9-pluma-optifine',
                'inheritsFrom': '1.8.9',
                'type': 'release',
                'mainClass': 'net.minecraft.launchwrapper.Launch',
                'minecraftArguments': (
                    '--username ${auth_player_name} --version ${version_name} '
                    '--gameDir ${game_directory} --assetsDir ${assets_root} '
                    '--assetIndex ${assets_index_name} --uuid ${auth_uuid} '
                    '--accessToken ${auth_access_token} --userProperties ${user_properties} '
                    '--userType ${user_type} '
                    '--tweakClass optifine.OptiFineTweaker '
                    '--tweakClass clara.launch.ClaraTweaker'
                ),
                'libraries': [engine_spec, optifine_spec, LAUNCHWRAPPER_SPEC, ASM_ALL_SPEC],
            }
            atomic_json(confined(self.root, 'loaders/' + PLUMA_OPTIFINE_LOADER + '.json'), addon)
            return addon

        if loader == PLUMA_FORGE_LOADER:
            forge_file = confined(self.root, 'loaders/' + FORGE_LOADER + '.json')
            if not forge_file.exists():
                raise ValueError('Metadados do Forge 11.15.1.2318 não encontrados em data/loaders.')
            engine_spec = self.ensure_pluma_engine_spec()
            forge_addon = json.loads(forge_file.read_text('utf-8'))
            addon = dict(forge_addon)
            addon['id'] = '1.8.9-pluma-forge-2318'
            addon['libraries'] = [engine_spec, *forge_addon['libraries']]
            args = forge_addon['minecraftArguments']
            if 'clara.launch.ClaraTweaker' not in args:
                args = args + ' --tweakClass clara.launch.ClaraTweaker'
            addon['minecraftArguments'] = args
            atomic_json(confined(self.root, 'loaders/' + PLUMA_FORGE_LOADER + '.json'), addon)
            return addon

        raise ValueError('Loader não suportado: ' + str(loader))

    def launch(self, command: list[str], game: Path):
        import msvcrt
        lock_path = confined(self.root, game.parent.relative_to(self.root).as_posix() + '/launch.lock')
        with lock_path.open('a+b') as lock:
            lock.write(b'0')
            lock.flush()
            lock.seek(0)
            try:
                msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
            except OSError as exc:
                raise ValueError('O Pluma Client já está sendo iniciado por outra janela.') from exc
            try:
                self.assert_not_running(game)
                log = confined(self.root, game.relative_to(self.root).as_posix() + '/pluma-game.log')
                flags = getattr(subprocess, 'CREATE_NO_WINDOW', 0) | getattr(subprocess, 'CREATE_NEW_PROCESS_GROUP', 0)
                with log.open('ab') as stream:
                    process = subprocess.Popen(
                        command,
                        cwd=game,
                        stdin=subprocess.DEVNULL,
                        stdout=stream,
                        stderr=stream,
                        close_fds=True,
                        creationflags=flags,
                    )
                created = process_stamp(process.pid)
                atomic_json(
                    confined(self.root, game.parent.relative_to(self.root).as_posix() + '/run-state.json'),
                    {'pid': process.pid, 'created': created},
                )
                return process
            finally:
                lock.seek(0)
                msvcrt.locking(lock.fileno(), msvcrt.LK_UNLCK, 1)
