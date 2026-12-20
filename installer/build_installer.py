"""Builds the clean shareable Pluma Client Windows installer (dist/PlumaClient-Setup-1.0.0.exe)."""
from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
LAUNCHER = ROOT / 'safe-launcher'
INSTALLER_DIR = ROOT / 'installer'
DIST_DIR = ROOT / 'dist'
WORK_DIR = INSTALLER_DIR / 'build'

APP_VERSION = '1.0.0'
SETUP_NAME = f'PlumaClient-Setup-{APP_VERSION}'


def build_payload(payload_zip: Path) -> None:
    pluma_exe = LAUNCHER / 'Pluma.exe'
    engine_jar = LAUNCHER / 'data' / 'libraries' / 'clara' / 'clara-client' / '0.2.0' / 'clara-client-0.2.0.jar'
    forge_meta = LAUNCHER / 'data' / 'loaders' / 'forge-11.15.1.2318.json'
    msa_cfg = LAUNCHER / 'msa_config.json'
    icon_ico = LAUNCHER / 'assets' / 'Clara-Client identidade' / '07-aplicativo' / 'pluma-client.ico'

    # Strictly zero redistribution of Mojang game JARs or OptiFine JARs.
    required = [
        (pluma_exe, 'Pluma.exe'),
        (engine_jar, 'data/libraries/clara/clara-client/0.2.0/clara-client-0.2.0.jar'),
        (forge_meta, 'data/loaders/forge-11.15.1.2318.json'),
        (msa_cfg, 'msa_config.json'),
        (icon_ico, 'pluma-client.ico'),
    ]
    for src, _ in required:
        if not src.is_file():
            raise FileNotFoundError(f'Arquivo obrigatório ausente: {src}')

    payload_zip.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(payload_zip, 'w', compression=zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        for src, arcname in required:
            # Pluma.exe is already compressed inside PyInstaller PKG; storing avoids double-compression slowness
            compress_type = zipfile.ZIP_STORED if src.suffix.lower() == '.exe' else zipfile.ZIP_DEFLATED
            zf.write(src, arcname=arcname, compress_type=compress_type)
            print(f'[PAYLOAD] + {arcname} ({src.stat().st_size:,} bytes)')
    print(f'[PAYLOAD] Built {payload_zip} ({payload_zip.stat().st_size:,} bytes)')


def build_installer() -> Path:
    WORK_DIR.mkdir(parents=True, exist_ok=True)
    DIST_DIR.mkdir(parents=True, exist_ok=True)

    payload_zip = WORK_DIR / 'payload.zip'
    build_payload(payload_zip)

    icon_ico = LAUNCHER / 'assets' / 'Clara-Client identidade' / '07-aplicativo' / 'pluma-client.ico'
    logo_png = LAUNCHER / 'ui' / 'img' / 'logo-compacta.png'
    script = INSTALLER_DIR / 'pluma_installer.py'

    cmd = [
        sys.executable, '-m', 'PyInstaller',
        '--noconfirm',
        '--onefile',
        '--windowed',
        '--name', SETUP_NAME,
        '--icon', str(icon_ico),
        '--distpath', str(DIST_DIR),
        '--workpath', str(WORK_DIR / 'pyi'),
        '--specpath', str(WORK_DIR / 'pyi'),
        '--hidden-import', 'PIL.ImageTk',
        '--exclude-module', 'numpy',
        '--exclude-module', 'matplotlib',
        '--exclude-module', 'scipy',
        '--add-data', f'{payload_zip};.',
        '--add-data', f'{logo_png};.',
        '--add-data', f'{icon_ico};.',
        str(script),
    ]
    print('[BUILD] Running PyInstaller for Setup EXE...')
    res = subprocess.run(cmd)
    if res.returncode != 0:
        raise RuntimeError(f'PyInstaller falhou com código {res.returncode}')

    out_exe = DIST_DIR / f'{SETUP_NAME}.exe'
    sha = hashlib.sha256(out_exe.read_bytes()).hexdigest()
    print(f'[DONE] {out_exe} ({out_exe.stat().st_size:,} bytes, sha256={sha})')
    return out_exe


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description='Build shareable Pluma Client Windows Setup installer')
    parser.parse_args()
    build_installer()
