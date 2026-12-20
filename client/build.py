"""Deterministic Java 8 builder and local repository installer for Clara Client 1.8.9."""
from __future__ import annotations

import argparse
import hashlib
import logging
import os
from pathlib import Path
import shutil
import struct
import subprocess
import sys
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent
LAUNCHER_DATA = ROOT.parent / 'safe-launcher' / 'data'
LIBS_ROOT = LAUNCHER_DATA / 'libraries'

COMPILE_DEPS = (
    'net/minecraft/launchwrapper/1.12/launchwrapper-1.12.jar',
    'org/ow2/asm/asm-all/5.0.3/asm-all-5.0.3.jar',
    'org/lwjgl/lwjgl/lwjgl/2.9.4-nightly-20150209/lwjgl-2.9.4-nightly-20150209.jar',
    'org/lwjgl/lwjgl/lwjgl_util/2.9.4-nightly-20150209/lwjgl_util-2.9.4-nightly-20150209.jar',
    'com/google/code/gson/gson/2.2.4/gson-2.2.4.jar',
    'io/netty/netty-all/4.0.23.Final/netty-all-4.0.23.Final.jar',
    'org/apache/logging/log4j/log4j-api/2.0-beta9/log4j-api-2.0-beta9.jar',
)

MANIFEST = (
    'Manifest-Version: 1.0\r\n'
    'Implementation-Title: Pluma Client\r\n'
    'Implementation-Version: 0.2.0\r\n'
    'Premain-Class: clara.launch.PlumaAgent\r\n'
    'TweakClass: clara.launch.ClaraTweaker\r\n'
    'TweakOrder: 1000\r\n'
    '\r\n'
)


def find_javac(explicit: str | None) -> tuple[Path, int]:
    candidates: list[Path] = []
    if explicit:
        candidates.append(Path(explicit))
    java_home = os.environ.get('JAVA_HOME')
    if java_home:
        candidates.append(Path(java_home) / 'bin' / 'javac.exe')
    which = shutil.which('javac')
    if which:
        candidates.append(Path(which))
    if os.name == 'nt':
        for base in (r'C:\Program Files\Eclipse Adoptium', r'C:\Program Files\Java', r'C:\Program Files\Zulu'):
            p = Path(base)
            if p.is_dir():
                candidates.extend(sorted(p.glob('*/bin/javac.exe'), reverse=True))
    for candidate in candidates:
        if not candidate.is_file():
            continue
        res = subprocess.run([str(candidate), '-version'], capture_output=True, text=True, timeout=15)
        text = (res.stdout + res.stderr).strip()
        if res.returncode != 0:
            continue
        tokens = text.replace('javac', '').strip().split('.')
        try:
            major = int(tokens[1]) if tokens[0] == '1' else int(tokens[0].split('-')[0])
        except (IndexError, ValueError):
            continue
        if major >= 8:
            return candidate.resolve(), major
    raise RuntimeError('Nenhum compilador javac (JDK 8+) encontrado.')


def verify_java8_bytecode(classes_dir: Path) -> int:
    count = 0
    for cls in sorted(classes_dir.rglob('*.class')):
        header = cls.read_bytes()[:8]
        if len(header) < 8:
            raise RuntimeError(f'Arquivo .class truncado: {cls}')
        magic, _minor, major = struct.unpack('>IHH', header)
        if magic != 0xCAFEBABE or major > 52:
            raise RuntimeError(f'Bytecode incompatível com Java 8 em {cls.name}: major={major}')
        count += 1
    if count == 0:
        raise RuntimeError('Nenhuma classe foi gerada pela compilação.')
    return count


def build(javac_path: str | None, install_into_launcher: bool, libs_root_override: str | None = None) -> int:
    javac, major = find_javac(javac_path)
    logging.info('Usando compilador: %s (JDK %d)', javac, major)

    deps_root = Path(libs_root_override).resolve() if libs_root_override else LIBS_ROOT
    classpath_entries: list[str] = []
    for rel in COMPILE_DEPS:
        dep = deps_root / Path(rel)
        if not dep.is_file():
            logging.error('Dependência local ausente: %s', dep)
            return 2
        classpath_entries.append(str(dep))

    src_dir = ROOT / 'src' / 'main' / 'java'
    res_dir = ROOT / 'src' / 'main' / 'resources'
    sources = sorted(str(p) for p in src_dir.rglob('*.java'))
    if not sources:
        logging.error('Nenhum arquivo fonte encontrado em %s', src_dir)
        return 2

    build_dir = ROOT / 'build'
    classes_dir = build_dir / 'classes'
    libs_out = build_dir / 'libs'
    if classes_dir.exists():
        shutil.rmtree(classes_dir)
    classes_dir.mkdir(parents=True, exist_ok=True)
    libs_out.mkdir(parents=True, exist_ok=True)

    target_flags = ['-source', '1.8', '-target', '1.8'] if major == 8 else ['--release', '8']
    arg_file = build_dir / 'sources.txt'
    arg_file.write_text('\n'.join('"' + s.replace('\\', '\\\\') + '"' for s in sources), encoding='utf-8')

    cmd = [
        str(javac),
        *target_flags,
        '-encoding', 'UTF-8',
        '-Xlint:deprecation',
        '-cp', os.pathsep.join(classpath_entries),
        '-d', str(classes_dir),
        '@' + str(arg_file),
    ]
    logging.debug('Executando: %s', ' '.join(cmd))
    proc = subprocess.run(cmd, capture_output=True, text=True)
    if proc.returncode != 0:
        sys.stderr.write(proc.stderr or proc.stdout)
        logging.error('Falha de compilação (código %d).', proc.returncode)
        return 2

    class_count = verify_java8_bytecode(classes_dir)
    output_jar = libs_out / 'clara-client.jar'
    fd, tmp_jar = tempfile.mkstemp(dir=libs_out, prefix='.clara-', suffix='.jar')
    os.close(fd)
    try:
        with zipfile.ZipFile(tmp_jar, 'w', compression=zipfile.ZIP_DEFLATED) as zf:
            zf.writestr('META-INF/MANIFEST.MF', MANIFEST)
            for cls in sorted(classes_dir.rglob('*.class')):
                rel = cls.relative_to(classes_dir).as_posix()
                zf.write(cls, rel)
            if res_dir.is_dir():
                for res in sorted(res_dir.rglob('*')):
                    if res.is_file():
                        zf.write(res, res.relative_to(res_dir).as_posix())
        os.replace(tmp_jar, output_jar)
    finally:
        Path(tmp_jar).unlink(missing_ok=True)

    payload = output_jar.read_bytes()
    sha1 = hashlib.sha1(payload).hexdigest()
    logging.info('JAR gerado: %s (%d classes, %d bytes, sha1=%s)', output_jar, class_count, len(payload), sha1)

    if install_into_launcher:
        dest = LIBS_ROOT / 'clara' / 'clara-client' / '0.2.0' / 'clara-client-0.2.0.jar'
        dest.parent.mkdir(parents=True, exist_ok=True)
        fd2, tmp_dest = tempfile.mkstemp(dir=dest.parent, prefix='.install-', suffix='.jar')
        os.close(fd2)
        try:
            Path(tmp_dest).write_bytes(payload)
            os.replace(tmp_dest, dest)
        finally:
            Path(tmp_dest).unlink(missing_ok=True)
        logging.info('Instalado no launcher: %s', dest)

    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description='Compila o Pluma Client 1.8.9 (bytecode Java 8) e instala no launcher.')
    parser.add_argument('--javac', help='Caminho explícito para javac.exe')
    parser.add_argument('--libs-root', help='Diretório opcional contendo bibliotecas Mojang para compilação')
    parser.add_argument('--no-install', action='store_true', help='Apenas gera build/libs/clara-client.jar sem copiar para safe-launcher')
    parser.add_argument('--verbose', '-v', action='store_true', help='Ativa logs detalhados de compilação')
    args = parser.parse_args()
    logging.basicConfig(
        level=logging.DEBUG if args.verbose else logging.INFO,
        format='[%(levelname)s] %(message)s',
    )
    try:
        return build(args.javac, not args.no_install, args.libs_root)
    except Exception as exc:
        logging.error('%s', exc)
        return 1


if __name__ == '__main__':
    raise SystemExit(main())
