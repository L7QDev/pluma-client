"""Pluma Client 1.8.9 — EULA-Compliant Desktop Application (WebView2 + Official Microsoft OAuth 2.0 + core.py)."""
from __future__ import annotations

import ctypes
import os
from pathlib import Path
import subprocess
import sys
import time


def _clean_pyi_env() -> dict[str, str]:
    """Strip PyInstaller bootloader env vars so spawned Pluma.exe unpacks cleanly into its own temp dir."""
    return {
        k: v for k, v in os.environ.items()
        if not k.startswith('_MEI') and not k.startswith('_PYI_') and k != 'PYINSTALLER_RESET_ENVIRONMENT'
    }


def _wait_for_pid_and_reopen(mc_pid: int) -> None:
    """Headless kernel waiter: sleeps at 0% CPU until Minecraft exits, then reopens Pluma Client."""
    if os.name == 'nt' and mc_pid > 0:
        kernel32 = ctypes.windll.kernel32
        SYNCHRONIZE = 0x00100000
        INFINITE = 0xFFFFFFFF
        handle = kernel32.OpenProcess(SYNCHRONIZE, False, int(mc_pid))
        if handle:
            try:
                kernel32.WaitForSingleObject(handle, INFINITE)
            finally:
                kernel32.CloseHandle(handle)
    time.sleep(0.45)
    frozen = getattr(sys, 'frozen', False)
    cmd = [sys.executable] if frozen else [sys.executable, str(Path(__file__).resolve())]
    cwd = str(Path(sys.executable).parent if frozen else Path(__file__).resolve().parent)
    flags = getattr(subprocess, 'DETACHED_PROCESS', 0) | getattr(subprocess, 'CREATE_NEW_PROCESS_GROUP', 0)
    try:
        subprocess.Popen(
            cmd, cwd=cwd, env=_clean_pyi_env(), stdin=subprocess.DEVNULL,
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
            close_fds=True, creationflags=flags,
        )
    except Exception:
        pass


if __name__ == '__main__' and len(sys.argv) >= 3 and sys.argv[1] == '--wait-reopen':
    try:
        _wait_for_pid_and_reopen(int(sys.argv[2]))
    except Exception:
        pass
    raise SystemExit(0)

from ctypes import wintypes
import json
import re
import shutil
import threading
import webbrowser
import webview

from tray import WinTrayIcon
from msa_auth import MsaSessionStore, MsaAuthError
from core import (
    Launcher,
    system_memory_mb,
    validate_client_settings,
    read_servers_dat,
    add_server_to_servers_dat,
    measure_server_ping_ms,
    parse_server_address,
    PLUMA_STANDALONE_LOADER,
    PLUMA_FORGE_LOADER,
    PLUMA_OPTIFINE_LOADER,
    SUPPORTED_LOADERS,
    LAUNCH_ACTIONS,
    sanitize_discord_client_id,
    detect_discord_ipc_pipe,
    test_discord_ipc,
)

BASE = Path(sys.executable).parent if getattr(sys, 'frozen', False) else Path(__file__).resolve().parent
BUNDLE_DIR = Path(sys._MEIPASS) if getattr(sys, 'frozen', False) and hasattr(sys, '_MEIPASS') else Path(__file__).resolve().parent
UI_DIR = BUNDLE_DIR / 'ui'
ASSETS_DIR = BUNDLE_DIR / 'assets'

BUILTIN_MODULES = (
    # HUD (23)
    ('fps', 'FPS', 'HUD', 'Exibe a taxa de quadros por segundo em tempo real.'),
    ('cps', 'CPS', 'HUD', 'Contador de cliques por segundo com janela de 1000 ms.'),
    ('toggle_sprint', 'ToggleSprint', 'HUD', 'Corrida e agachamento automáticos sem segurar a tecla.'),
    ('keystrokes', 'Keystrokes', 'HUD', 'Teclas WASD, cliques LMB/RMB e barra de espaço.'),
    ('coords', 'Coordenadas', 'HUD', 'Posição X, Y, Z e direção cardeal atual.'),
    ('ping', 'Ping', 'HUD', 'Latência atual em milissegundos no servidor.'),
    ('server_ip', 'Server IP', 'HUD', 'Endereço do servidor conectado no HUD.'),
    ('armor_status', 'ArmorStatus', 'HUD', 'Durabilidade da armadura e item na mão em tempo real.'),
    ('potion_effects', 'PotionEffects', 'HUD', 'Efeitos de poção ativos, nível romano e tempo restante.'),
    ('direction_hud', 'DirectionHUD', 'HUD', 'Bússola horizontal com pontos cardeais.'),
    ('clock', 'Clock', 'HUD', 'Hora real do sistema diretamente no HUD.'),
    ('memory', 'Memory HUD', 'HUD', 'Uso de memória RAM da JVM em tempo real.'),
    ('stopwatch', 'Stopwatch', 'HUD', 'Cronômetro manual com teclas de iniciar, pausar e zerar.'),
    ('playtime', 'Playtime', 'HUD', 'Tempo decorrido na sessão atual de jogo.'),
    ('day_counter', 'DayCounter', 'HUD', 'Contador de dias passados no mundo atual.'),
    ('momentum', 'Speedometer', 'HUD', 'Velocidade de movimento em blocos por segundo.'),
    ('saturation', 'Saturation', 'HUD', 'Fome e nível real de saturação do personagem.'),
    ('item_counter', 'ItemCounter', 'HUD', 'Conta maçãs douradas, poções, pérolas e flechas.'),
    ('pack_display', 'PackDisplay', 'HUD', 'Mostra o nome do Resource Pack ativo.'),
    ('bossbar', 'Bossbar', 'HUD', 'Aprimora a Bossbar nativa preservando Resource Pack, posição e escala.'),
    ('scoreboard', 'Scoreboard', 'HUD', 'Aprimora o Scoreboard nativo: posição, escala, fundo, sombra e números.'),
    ('chat', 'Chat', 'HUD', 'Personaliza o chat nativo: copiar mensagem com mouse/tecla, transparência, sombra e histórico.'),
    ('tab_list', 'Tab List', 'HUD', 'Mostra cabeça da skin, nick, vida e ping numérico em ms na lista do TAB.'),
    # PvP & Combate (6)
    ('reach_display', 'ReachDisplay', 'PvP', 'Distância exata em blocos do último golpe (apenas telemetria HUD).'),
    ('combo_counter', 'ComboCounter', 'PvP', 'Sequência de acertos consecutivos em combate.'),
    ('custom_crosshair', 'Crosshair', 'PvP', 'Mira vetorial personalizada substituindo a mira padrão.'),
    ('hit_color', 'HitColor', 'PvP', 'Personaliza a cor e opacidade do flash de impacto.'),
    ('old_visuals', '1.7 Visuals', 'PvP', 'Animação clássica 1.7 de block-hit e transição suave ao agachar (Shift).'),
    ('auto_text', 'Text Macro', 'PvP', 'Atalhos configuráveis de mensagens de chat com proteção anti-spam.'),
    # Visual & Câmera (14)
    ('zoom', 'Smooth Zoom', 'Visual', 'Zoom suave na tecla C com ajuste no scroll.'),
    ('freelook', 'Perspective Mod', 'Visual', 'Câmera livre 360° apenas visual (sem alterar pacotes ao servidor).'),
    ('fullbright', 'Fullbright', 'Visual', 'Visibilidade total em cavernas sem custo de FPS.'),
    ('color_saturation', 'Color Saturation', 'Visual', 'Aumenta ou reduz a vivacidade das cores do mundo.'),
    ('time_changer', 'TimeChanger', 'Visual', 'Ajusta o horário visual do céu apenas localmente.'),
    ('weather_changer', 'WeatherChanger', 'Visual', 'Ajusta efeitos visuais de clima apenas localmente.'),
    ('hurt_cam', 'NoHurtCam', 'Visual', 'Reduz ou remove o tremor visual da câmera ao levar dano.'),
    ('fov_modifier', 'FOV Modifier', 'Visual', 'Remove ou suaviza a alteração de FOV dinâmico.'),
    ('block_outline', 'BlockOutline', 'Visual', 'Personaliza cor, espessura e opacidade da borda de blocos.'),
    ('low_fire', 'LowFire', 'Visual', 'Abaixa as chamas na tela para manter a visão limpa.'),
    ('fog_control', 'ClearFog', 'Visual', 'Ajusta a distância visual da neblina.'),
    ('snaplook', 'Snaplook', 'Visual', 'Alterna visão traseira ou frontal enquanto segura a tecla.'),
    ('damage_tint', 'DamageTint', 'Visual', 'Vinheta vermelha nas bordas com vida baixa.'),
    ('nick_hider', 'NickHider', 'Visual', 'Oculta seu apelido na tela local para gravações e streams.'),
    # Performance & Sistema (4)
    ('performance_core', 'Pluma Engine Boost', 'Performance', 'Entity & Particle Culling assíncrono sem perda visual e TCP_NODELAY (sem alterar mecânicas vanilla).'),
    ('unfocused_fps', 'Unfocused FPS', 'Performance', 'Limita o FPS quando a janela está em segundo plano.'),
    ('optifine_boost', 'OptiFine FPS Preset', 'Performance', 'Aplica preset equilibrado no optionsof.txt quando OptiFine estiver presente.'),
    ('discord_rpc', 'Discord RPC', 'Performance', 'Exibe opcionalmente no seu Discord que você está jogando Pluma Client.'),
)
DEFAULT_OFF_MODULES = {
    'ping', 'server_ip', 'armor_status', 'potion_effects', 'direction_hud', 'clock',
    'memory', 'stopwatch', 'playtime', 'day_counter', 'momentum', 'saturation',
    'item_counter', 'pack_display', 'reach_display', 'combo_counter', 'custom_crosshair',
    'hit_color', 'auto_text', 'time_changer', 'weather_changer', 'hurt_cam', 'fov_modifier',
    'block_outline', 'fog_control', 'snaplook', 'damage_tint', 'nick_hider', 'color_saturation', 'optifine_boost',
}


def _to_java_int32(val: int) -> int:
    v = int(val) & 0xFFFFFFFF
    return v - 0x100000000 if v >= 0x80000000 else v


def _find_icon_path() -> Path | None:
    candidates = (
        ASSETS_DIR / 'Clara-Client identidade' / '07-aplicativo' / 'pluma-client.ico',
        ASSETS_DIR / 'pluma.ico',
        BASE / 'assets' / 'Clara-Client identidade' / '07-aplicativo' / 'pluma-client.ico',
        BASE / 'assets' / 'pluma.ico',
    )
    for p in candidates:
        if p.is_file():
            return p
    return None


class _RECT(ctypes.Structure):
    _fields_ = [
        ('left', ctypes.c_long),
        ('top', ctypes.c_long),
        ('right', ctypes.c_long),
        ('bottom', ctypes.c_long),
    ]


def _find_own_hwnd(title: str = 'Pluma Client') -> int:
    if os.name != 'nt':
        return 0
    user32 = ctypes.windll.user32
    my_pid = os.getpid()
    found = [0]
    EnumProc = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)

    def cb(hwnd, _lp):
        wpid = wintypes.DWORD()
        user32.GetWindowThreadProcessId(hwnd, ctypes.byref(wpid))
        if wpid.value == my_pid and user32.IsWindowVisible(hwnd):
            buf = ctypes.create_unicode_buffer(256)
            user32.GetWindowTextW(hwnd, buf, 256)
            if buf.value == title:
                found[0] = hwnd
                return False
        return True

    user32.EnumWindows(EnumProc(cb), 0)
    return found[0]


def _apply_win32_polish(hwnd: int) -> None:
    if os.name != 'nt' or not hwnd:
        return
    try:
        user32 = ctypes.windll.user32
        ico = _find_icon_path()
        if ico is not None:
            LR_LOADFROMFILE = 0x0010
            IMAGE_ICON = 1
            WM_SETICON = 0x0080
            h_big = user32.LoadImageW(None, str(ico), IMAGE_ICON, 48, 48, LR_LOADFROMFILE)
            h_small = user32.LoadImageW(None, str(ico), IMAGE_ICON, 16, 16, LR_LOADFROMFILE)
            if h_big:
                user32.SendMessageW(hwnd, WM_SETICON, 1, h_big)
            if h_small:
                user32.SendMessageW(hwnd, WM_SETICON, 0, h_small)
        dark = ctypes.c_int(1)
        ctypes.windll.dwmapi.DwmSetWindowAttribute(hwnd, 20, ctypes.byref(dark), ctypes.sizeof(dark))
        corner = ctypes.c_int(2)
        ctypes.windll.dwmapi.DwmSetWindowAttribute(hwnd, 33, ctypes.byref(corner), ctypes.sizeof(corner))
    except Exception:
        pass


class PlumaApi:
    def __init__(self) -> None:
        self._backend = Launcher(BASE / 'data')
        self._auth = MsaSessionStore(BASE / 'data', BUNDLE_DIR)
        self._settings = self._backend.load_client_settings()
        self._total_ram_mb, self._avail_ram_mb = system_memory_mb()

        self._window: webview.Window | None = None
        self._hwnd: int = 0
        self._is_fullscreen = False
        self._is_maximized = False
        self._drag_rect: tuple[int, int, int, int] | None = None

        self._lock = threading.Lock()
        self._busy = False
        self._auth_busy = False
        self._progress = 0.0
        self._status = ''
        self._error = ''
        self._auth_notice = ''
        self._game_process = None
        self._pings: dict[str, int | None] = {}
        self._ping_generation = 0
        self._tray = WinTrayIcon(
            icon_path=_find_icon_path(),
            tooltip='Pluma Client — Em segundo plano',
            on_restore=self._restore_from_tray,
            on_exit=self._exit_completely,
        )

    def _attach_window(self, window: webview.Window) -> None:
        self._window = window

    def _on_loaded(self) -> None:
        self._hwnd = _find_own_hwnd('Pluma Client')
        _apply_win32_polish(self._hwnd)
        self._push_window_state()

    def _on_closed(self) -> None:
        self._tray.hide()

    def _ensure_hwnd(self) -> int:
        if not self._hwnd:
            self._hwnd = _find_own_hwnd('Pluma Client')
        return self._hwnd

    def _push_window_state(self) -> None:
        if not self._window:
            return
        payload = json.dumps({'fullscreen': self._is_fullscreen, 'maximized': self._is_maximized})
        try:
            self._window.evaluate_js(f'window.claraSetWindowState && window.claraSetWindowState({payload});')
        except Exception:
            pass

    def _restore_from_tray(self) -> None:
        self._tray.hide()
        hwnd = self._ensure_hwnd()
        if os.name == 'nt' and hwnd:
            try:
                user32 = ctypes.windll.user32
                user32.ShowWindow(hwnd, 9)
                user32.SetForegroundWindow(hwnd)
            except Exception:
                pass
        if self._window:
            try:
                self._window.show()
            except Exception:
                pass

    def _spawn_reopen_waiter(self, mc_pid: int) -> None:
        frozen = getattr(sys, 'frozen', False)
        cmd = [sys.executable, '--wait-reopen', str(int(mc_pid))] if frozen else [
            sys.executable, str(Path(__file__).resolve()), '--wait-reopen', str(int(mc_pid))
        ]
        cwd = str(Path(sys.executable).parent if frozen else Path(__file__).resolve().parent)
        flags = (
            getattr(subprocess, 'CREATE_NO_WINDOW', 0)
            | getattr(subprocess, 'DETACHED_PROCESS', 0)
            | getattr(subprocess, 'CREATE_NEW_PROCESS_GROUP', 0)
        )
        try:
            subprocess.Popen(
                cmd, cwd=cwd, env=_clean_pyi_env(), stdin=subprocess.DEVNULL,
                stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                close_fds=True, creationflags=flags,
            )
        except Exception:
            pass

    def _minimize_to_tray(self) -> None:
        self._tray.show()
        hwnd = self._ensure_hwnd()
        if os.name == 'nt' and hwnd:
            try:
                ctypes.windll.user32.ShowWindow(hwnd, 0)
            except Exception:
                pass
        elif self._window:
            try:
                self._window.hide()
            except Exception:
                pass

    def _exit_completely(self) -> None:
        self._tray.hide()
        if self._window:
            try:
                self._window.destroy()
            except Exception:
                pass

    # ------------------------------------------------------------------
    # Profile & Discord Config Sync
    # ------------------------------------------------------------------
    def _pluma_config_dir(self) -> Path:
        return self._backend.client_game_dir() / 'config' / 'clara'

    def _active_profile_name(self) -> str:
        ptr = self._pluma_config_dir() / 'active_profile.txt'
        if ptr.is_file():
            try:
                raw = re.sub(r'[^A-Za-z0-9_-]', '_', ptr.read_text('utf-8').strip())
                if raw and (self._pluma_config_dir() / 'profiles' / f'{raw}.json').is_file():
                    return raw
            except Exception:
                pass
        return 'default'

    def _profile_json_path(self, name: str | None = None) -> Path:
        prof = re.sub(r'[^A-Za-z0-9_-]', '_', (name or self._active_profile_name()).strip()) or 'default'
        return self._pluma_config_dir() / 'profiles' / f'{prof}.json'

    def _discord_json_path(self) -> Path:
        return self._pluma_config_dir() / 'discord.json'

    def _read_discord_client_id(self) -> str:
        from_settings = str(self._settings.get('discord_client_id') or '').strip()
        if from_settings:
            return from_settings
        p = self._discord_json_path()
        if p.is_file():
            try:
                loaded = json.loads(p.read_text('utf-8'))
                if isinstance(loaded, dict):
                    return str(loaded.get('clientId') or '').strip()
            except Exception:
                pass
        return ''

    def _write_discord_json(self, client_id: str) -> None:
        p = self._discord_json_path()
        p.parent.mkdir(parents=True, exist_ok=True)
        existing_img = 'pluma_logo'
        if p.is_file():
            try:
                old = json.loads(p.read_text('utf-8'))
                if isinstance(old, dict) and str(old.get('largeImageKey') or '').strip():
                    existing_img = str(old['largeImageKey']).strip()
            except Exception:
                pass
        tmp = p.with_suffix('.tmp')
        tmp.write_text(json.dumps({'clientId': client_id, 'largeImageKey': existing_img}, indent=2, ensure_ascii=False), encoding='utf-8')
        os.replace(tmp, p)

    def _read_profile_json(self) -> dict:
        path = self._profile_json_path()
        if path.is_file():
            try:
                return json.loads(path.read_text('utf-8'))
            except Exception:
                pass
        return {
            'format': 'clara-client-v1',
            'profile': 'default',
            'accentColor': _to_java_int32(0xFF22FF7A),
            'modules': {mid: {'enabled': mid not in DEFAULT_OFF_MODULES, 'settings': {}} for mid, _, _, _ in BUILTIN_MODULES},
        }

    def _write_profile_json(self, data: dict) -> None:
        target = self._profile_json_path()
        target.parent.mkdir(parents=True, exist_ok=True)
        tmp = target.with_suffix('.tmp')
        tmp.write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding='utf-8')
        os.replace(tmp, target)

    def _start_ping_sweep(self, ips: list[str]) -> None:
        if not ips:
            return
        with self._lock:
            self._ping_generation += 1
            gen = self._ping_generation

        def worker():
            for ip in ips:
                with self._lock:
                    if gen != self._ping_generation:
                        return
                ms = measure_server_ping_ms(ip, timeout=1.5)
                with self._lock:
                    if gen == self._ping_generation:
                        self._pings[ip] = ms

        threading.Thread(target=worker, daemon=True).start()

    # ------------------------------------------------------------------
    # JS-Exposed API Methods
    # ------------------------------------------------------------------
    def bootstrap(self) -> dict:
        self._settings = self._backend.load_client_settings()
        self._total_ram_mb, self._avail_ram_mb = system_memory_mb()
        profile = self._read_profile_json()
        mods_cfg = profile.get('modules', {})
        modules = [
            {
                'id': mid,
                'name': name,
                'cat': cat,
                'desc': desc,
                'enabled': bool(mods_cfg.get(mid, {}).get('enabled', mid not in DEFAULT_OFF_MODULES)),
            }
            for mid, name, cat, desc in BUILTIN_MODULES
        ]
        accent_raw = int(profile.get('accentColor', 0xFF22FF7A)) & 0xFFFFFFFF
        if (accent_raw & 0xFF000000) == 0:
            accent_raw |= 0xFF000000

        sdat = self._backend.client_game_dir() / 'servers.dat'
        servers = read_servers_dat(sdat)[:8]
        self._start_ping_sweep([s['ip'] for s in servers[:4]])

        try:
            java_path = self._backend.select_java(self._settings, 8)
        except Exception as exc:
            java_path = str(exc)

        with self._lock:
            pings_copy = dict(self._pings)

        acct = self._auth.public_account_info()
        return {
            'account': acct,
            'username': acct['username'] if acct['authenticated'] else '',
            'uuid': acct['uuid'] if acct['authenticated'] else '',
            'loader': self._settings['loader'],
            'optifine_installed': self._backend.has_optifine_installed(),
            'memory': int(self._settings['memory']),
            'width': int(self._settings['width']),
            'height': int(self._settings['height']),
            'fullscreen': bool(self._settings.get('fullscreen', False)),
            'launch_action': str(self._settings.get('launch_action', 'close')),
            'total_ram': self._total_ram_mb,
            'avail_ram': self._avail_ram_mb,
            'java': java_path,
            'game_dir': str(self._backend.client_game_dir()),
            'version': '1.0.0',
            'accent': accent_raw,
            'servers': servers,
            'pings': pings_copy,
            'modules': modules,
            'active_profile': self._active_profile_name(),
            'profiles': self._list_profile_names(),
            'discord_client_id': self._read_discord_client_id(),
            'discord_detected': detect_discord_ipc_pipe() is not None,
        }

    def poll(self) -> dict:
        with self._lock:
            if self._game_process is not None:
                code = self._game_process.poll()
                if code is not None:
                    self._game_process = None
                    self._busy = False
                    self._progress = 0.0
                    if code == 0:
                        self._status = ''
                    else:
                        self._status = f'O jogo encerrou com código {code}.'
                        self._error = f'O jogo encerrou com código {code}. Verifique o log em Configurações.'
            err = self._error
            self._error = ''
            notice = self._auth_notice
            self._auth_notice = ''
            return {
                'busy': self._busy,
                'auth_busy': self._auth_busy,
                'running': self._game_process is not None,
                'progress': self._progress,
                'status': self._status,
                'error': err,
                'auth_notice': notice,
                'pings': dict(self._pings),
            }

    # ------------------------------------------------------------------
    # Official Microsoft OAuth 2.0 + PKCE Authentication API
    # ------------------------------------------------------------------
    def msa_save_client_id(self, client_id: str) -> dict:
        try:
            clean = self._auth.save_client_id(client_id)
            return {'ok': True, 'client_id': clean, 'account': self._auth.public_account_info()}
        except MsaAuthError as exc:
            return {'error': str(exc)}

    def msa_login(self) -> dict:
        with self._lock:
            if self._auth_busy:
                return {'error': 'Já existe uma autenticação Microsoft em andamento no navegador.'}
            self._auth_busy = True
            self._status = 'Iniciando login oficial Microsoft (OAuth 2.0 + PKCE)…'
            self._error = ''

        def on_status(msg: str):
            with self._lock:
                self._status = msg

        def worker():
            try:
                acct = self._auth.sign_in_interactive(timeout_seconds=180, status_cb=on_status)
                with self._lock:
                    self._auth_busy = False
                    self._status = f"Conta verificada: {acct['username']}"
                    self._auth_notice = f"Autenticado como {acct['username']} (licença Minecraft: Java Edition confirmada)."
            except Exception as exc:
                with self._lock:
                    self._auth_busy = False
                    self._status = ''
                    self._error = str(exc)

        threading.Thread(target=worker, daemon=True).start()
        return {'ok': True}

    def msa_logout(self) -> dict:
        self._auth.sign_out()
        with self._lock:
            self._status = ''
        return {'ok': True, 'account': self._auth.public_account_info()}

    # ------------------------------------------------------------------
    # Optional User-Supplied OptiFine Import (Zero Redistribution)
    # ------------------------------------------------------------------
    def import_optifine(self) -> dict:
        if not self._window:
            return {'error': 'Janela indisponível.'}
        try:
            chosen = self._window.create_file_dialog(
                webview.OPEN_DIALOG,
                allow_multiple=False,
                file_types=('OptiFine 1.8.9 HD U M5 (*.jar)',),
            )
            if not chosen:
                return {'cancelled': True}
            self._backend.import_user_optifine_jar(Path(chosen[0]))
            return {'ok': True, 'optifine_installed': True}
        except Exception as exc:
            return {'error': str(exc)}

    def launch(self, server: str | None = None) -> dict:
        acct = self._auth.public_account_info()
        if not acct['authenticated']:
            return {
                'error': 'Faça login com uma conta Microsoft oficial que possua Minecraft: Java Edition antes de iniciar.'
            }
        with self._lock:
            if self._busy or self._game_process is not None:
                return {'error': 'O Pluma Client já está iniciando ou em execução.'}
            self._busy = True
            self._progress = 0.05
            self._status = f'Conectando em {server}…' if server else 'Validando sessão Microsoft e preparando Pluma Client 1.8.9…'
            self._error = ''
        cfg = dict(self._settings)

        def on_progress(msg: str, cur: int, total: int):
            with self._lock:
                self._progress = min(0.95, max(0.05, cur / max(total, 1)))
                self._status = f'{msg} ({cur:,}/{total:,})' if total > 2 else msg

        def worker():
            try:
                session = self._auth.require_valid_session()
                cmd, game = self._backend.prepare_client(
                    cfg,
                    auth_session=session,
                    progress=on_progress,
                    force_verify=False,
                    server=server,
                )
                proc = self._backend.launch(cmd, game)
                with self._lock:
                    self._game_process = proc
                    self._progress = 1.0
                    self._status = f'Conectado a {server}' if server else f'Pluma Client 1.8.9 aberto (PID {proc.pid})'
                action = str(cfg.get('launch_action', 'close')).lower()
                if action == 'close':
                    time.sleep(1.1)
                    if proc.poll() is None:
                        self._spawn_reopen_waiter(proc.pid)
                        self._exit_completely()
                elif action == 'tray':
                    time.sleep(0.7)
                    if proc.poll() is None:
                        self._minimize_to_tray()
                        def _watch_and_restore(p=proc):
                            try:
                                p.wait()
                            except Exception:
                                pass
                            time.sleep(0.35)
                            self._restore_from_tray()
                        threading.Thread(target=_watch_and_restore, daemon=True).start()
            except Exception as exc:
                with self._lock:
                    self._busy = False
                    self._progress = 0.0
                    self._status = ''
                    self._error = str(exc)

        threading.Thread(target=worker, daemon=True).start()
        return {'ok': True}

    def set_loader(self, loader: str) -> dict:
        with self._lock:
            if self._busy or self._game_process is not None:
                return {'error': 'Feche o jogo antes de alterar o loader.'}
        try:
            if loader not in SUPPORTED_LOADERS:
                raise ValueError('Loader inválido.')
            if loader == PLUMA_OPTIFINE_LOADER and not self._backend.has_optifine_installed():
                raise ValueError(
                    'Importe primeiro seu arquivo oficial OptiFine_1.8.9_HD_U_M5.jar na aba Versões (optifine.net).'
                )
            candidate = {**self._settings, 'loader': loader}
            validate_client_settings(candidate)
            self._settings = self._backend.save_client_settings(candidate)
            return {'ok': True}
        except Exception as exc:
            return {'error': str(exc)}

    def save_settings(self, payload: dict) -> dict:
        try:
            la = str(payload.get('launch_action', self._settings.get('launch_action', 'close'))).strip().lower()
            if la not in LAUNCH_ACTIONS:
                la = 'close'
            candidate = {
                **self._settings,
                'memory': int(payload.get('memory', self._settings['memory'])),
                'width': int(payload.get('width', self._settings['width'])),
                'height': int(payload.get('height', self._settings['height'])),
                'fullscreen': bool(payload.get('fullscreen', self._settings.get('fullscreen', False))),
                'launch_action': la,
            }
            validate_client_settings(candidate)
            self._settings = self._backend.save_client_settings(candidate)
            return {'ok': True}
        except Exception as exc:
            return {'error': str(exc)}

    def save_discord(self, client_id: str) -> dict:
        try:
            clean = sanitize_discord_client_id(client_id)
            candidate = {**self._settings, 'discord_client_id': clean}
            validate_client_settings(candidate)
            self._settings = self._backend.save_client_settings(candidate)
            self._write_discord_json(clean)
            return {'ok': True, 'discord_client_id': clean, 'discord_detected': detect_discord_ipc_pipe() is not None}
        except Exception as exc:
            return {'error': str(exc)}

    def test_discord(self, client_id: str) -> dict:
        try:
            return test_discord_ipc(client_id)
        except Exception as exc:
            return {'error': str(exc)}

    def open_logo_folder(self) -> dict:
        try:
            ico = _find_icon_path()
            folder = ico.parent if ico is not None else ASSETS_DIR
            if folder.is_dir():
                os.startfile(folder)
                return {'ok': True}
            return {'error': 'Pasta de ícones não encontrada.'}
        except Exception as exc:
            return {'error': str(exc)}

    def add_server(self, name: str, ip: str) -> dict:
        try:
            clean_ip = str(ip or '').strip()
            parse_server_address(clean_ip)
            add_server_to_servers_dat(self._backend.client_game_dir() / 'servers.dat', str(name or '').strip(), clean_ip)
            return {'ok': True}
        except Exception as exc:
            return {'error': str(exc)}

    def toggle_module(self, mid: str, enabled: bool) -> dict:
        data = self._read_profile_json()
        mods = data.setdefault('modules', {})
        mods.setdefault(mid, {'enabled': bool(enabled), 'settings': {}})['enabled'] = bool(enabled)
        self._write_profile_json(data)
        return {'ok': True}

    def set_accent(self, argb: int) -> dict:
        data = self._read_profile_json()
        data['accentColor'] = _to_java_int32(int(argb) | 0xFF000000)
        self._write_profile_json(data)
        return {'ok': True}

    def _list_profile_names(self) -> list[str]:
        pdir = self._pluma_config_dir() / 'profiles'
        names = ['default']
        if pdir.is_dir():
            for f in sorted(pdir.glob('*.json')):
                if f.name.startswith('.'):
                    continue
                if f.stem and f.stem not in names:
                    names.append(f.stem)
        return names

    def create_profile(self, name: str) -> dict:
        clean = re.sub(r'[^A-Za-z0-9_-]', '_', str(name or '').strip())
        if not clean:
            return {'error': 'Informe um nome válido para o perfil.'}
        data = self._read_profile_json()
        data['profile'] = clean
        target = self._profile_json_path(clean)
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(data, indent=2, ensure_ascii=False), encoding='utf-8')
        (self._pluma_config_dir() / 'active_profile.txt').write_text(clean, encoding='utf-8')
        return {'ok': True, 'active': clean}

    def switch_profile(self, name: str) -> dict:
        clean = re.sub(r'[^A-Za-z0-9_-]', '_', str(name or '').strip()) or 'default'
        if not self._profile_json_path(clean).is_file() and clean != 'default':
            return {'error': 'Perfil não encontrado.'}
        self._pluma_config_dir().mkdir(parents=True, exist_ok=True)
        (self._pluma_config_dir() / 'active_profile.txt').write_text(clean, encoding='utf-8')
        return {'ok': True, 'active': clean}

    def delete_profile(self, name: str) -> dict:
        clean = re.sub(r'[^A-Za-z0-9_-]', '_', str(name or '').strip())
        if not clean or clean.lower() == 'default':
            return {'error': 'O perfil default não pode ser excluído.'}
        target = self._profile_json_path(clean)
        if target.is_file():
            target.unlink()
        if self._active_profile_name() == clean:
            (self._pluma_config_dir() / 'active_profile.txt').write_text('default', encoding='utf-8')
        return {'ok': True}

    def import_profile(self) -> dict:
        if not self._window:
            return {'error': 'Janela indisponível.'}
        try:
            chosen = self._window.create_file_dialog(webview.OPEN_DIALOG, allow_multiple=False, file_types=('Perfil Pluma (*.json)',))
            if not chosen:
                return {'cancelled': True}
            src = Path(chosen[0])
            raw = src.read_text('utf-8')
            parsed = json.loads(raw)
            if not isinstance(parsed, dict) or 'modules' not in parsed:
                return {'error': 'Arquivo JSON não é um perfil Pluma válido.'}
            base = re.sub(r'[^A-Za-z0-9_-]', '_', src.stem) or 'importado'
            if base.lower() == 'default':
                base = 'importado'
            final = base
            n = 2
            while self._profile_json_path(final).is_file():
                final = f'{base}_{n}'
                n += 1
            dest = self._profile_json_path(final)
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_text(raw, encoding='utf-8')
            (self._pluma_config_dir() / 'active_profile.txt').write_text(final, encoding='utf-8')
            return {'ok': True, 'active': final}
        except Exception as exc:
            return {'error': f'Falha ao importar perfil: {exc}'}

    def export_profile(self, name: str | None = None) -> dict:
        if not self._window:
            return {'error': 'Janela indisponível.'}
        try:
            prof = re.sub(r'[^A-Za-z0-9_-]', '_', str(name or self._active_profile_name()).strip()) or 'default'
            src = self._profile_json_path(prof)
            if not src.is_file():
                self._write_profile_json(self._read_profile_json())
            dest = self._window.create_file_dialog(webview.SAVE_DIALOG, save_filename=f'{prof}.json', file_types=('Perfil Pluma (*.json)',))
            if not dest:
                return {'cancelled': True}
            out_path = Path(dest[0] if isinstance(dest, (list, tuple)) else dest)
            if out_path.suffix.lower() != '.json':
                out_path = out_path.with_suffix('.json')
            shutil.copyfile(src, out_path)
            return {'ok': True, 'file': out_path.name}
        except Exception as exc:
            return {'error': f'Falha ao exportar perfil: {exc}'}

    def open_folder(self, sub: str = '') -> dict:
        try:
            path = self._backend.client_game_dir()
            if sub:
                clean = str(sub).strip().strip('/\\')
                if '..' in clean or '/' in clean or '\\' in clean:
                    raise ValueError('Pasta inválida.')
                path = path / clean
            path.mkdir(parents=True, exist_ok=True)
            os.startfile(path)
            return {'ok': True}
        except Exception as exc:
            return {'error': str(exc)}

    def open_url(self, url: str) -> dict:
        s = str(url or '').strip()
        if not s.startswith('https://'):
            return {'error': 'URL inválida.'}
        webbrowser.open(s)
        return {'ok': True}

    def verify(self) -> dict:
        acct = self._auth.public_account_info()
        if not acct['authenticated']:
            return {'error': 'Faça login com sua conta Microsoft oficial antes de baixar ou verificar arquivos do jogo.'}
        with self._lock:
            if self._busy or self._game_process is not None:
                return {'error': 'Aguarde a operação atual terminar.'}
            self._busy = True
            self._progress = 0.05
            self._status = 'Verificando integridade completa…'
        cfg = dict(self._settings)

        def on_progress(msg: str, cur: int, total: int):
            with self._lock:
                self._progress = min(0.98, max(0.05, cur / max(total, 1)))
                self._status = f'{msg} ({cur:,}/{total:,})' if total > 2 else msg

        def worker():
            try:
                session = self._auth.require_valid_session()
                self._backend.prepare_client(cfg, auth_session=session, progress=on_progress, force_verify=True)
                with self._lock:
                    self._busy = False
                    self._progress = 0.0
                    self._status = 'Integridade completa verificada.'
            except Exception as exc:
                with self._lock:
                    self._busy = False
                    self._progress = 0.0
                    self._status = ''
                    self._error = str(exc)

        threading.Thread(target=worker, daemon=True).start()
        return {'ok': True}

    def open_log(self) -> dict:
        log = self._backend.client_game_dir() / 'pluma-game.log'
        if log.is_file():
            os.startfile(log)
            return {'ok': True}
        return {'error': 'Nenhum log registrado ainda.'}

    def status_text(self) -> str:
        acct = self._auth.public_account_info()
        user_lbl = acct['username'] if acct['authenticated'] else 'Não autenticado'
        loader_map = {
            PLUMA_STANDALONE_LOADER: 'Standalone 1.8.9',
            PLUMA_FORGE_LOADER: 'Forge 11.15.1.2318',
            PLUMA_OPTIFINE_LOADER: 'OptiFine HD U M5 (BYO)',
        }
        loader_name = loader_map.get(self._settings['loader'], 'Standalone 1.8.9')
        return f"{user_lbl} • {loader_name} • {self._settings['memory']} MB"

    # ------------------------------------------------------------------
    # Native Frameless Window Controls
    # ------------------------------------------------------------------
    def window_action(self, action: str) -> dict:
        if not self._window:
            return {'ok': False}
        if action == 'close':
            with self._lock:
                if self._busy and self._game_process is None:
                    self._backend.cancel.set()
            self._window.destroy()
            return {'ok': True}

        if action == 'fullscreen':
            self._window.toggle_fullscreen()
            self._is_fullscreen = not self._is_fullscreen
            if self._is_fullscreen:
                self._is_maximized = False
            self._push_window_state()
            return {'ok': True}

        if action == 'maximize':
            if self._is_fullscreen:
                return self.window_action('fullscreen')
            if self._is_maximized:
                self._window.restore()
                self._is_maximized = False
            else:
                self._window.maximize()
                self._is_maximized = True
            self._push_window_state()
            return {'ok': True}

        return {'ok': False}

    def resize_begin(self) -> dict:
        if self._window:
            self._drag_rect = (int(self._window.x), int(self._window.y), int(self._window.width), int(self._window.height))
        return {'ok': True}

    def resize_to(self, edge: str, dx: int, dy: int) -> dict:
        if not self._window or not self._drag_rect or self._is_fullscreen or self._is_maximized:
            return {'ok': False}
        x, y, w, h = self._drag_rect
        min_w, min_h = 960, 600
        nx, ny, nw, nh = x, y, w, h
        if 'e' in edge:
            nw = max(min_w, w + int(dx))
        if 's' in edge:
            nh = max(min_h, h + int(dy))
        if 'w' in edge:
            nw = max(min_w, w - int(dx))
            nx = x + (w - nw)
        if 'n' in edge:
            nh = max(min_h, h - int(dy))
            ny = y + (h - nh)
        if nx != x or ny != y:
            self._window.move(nx, ny)
        self._window.resize(nw, nh)
        return {'ok': True}


def main() -> None:
    if os.name == 'nt':
        try:
            ctypes.windll.shcore.SetProcessDpiAwareness(2)
        except Exception:
            pass

    api = PlumaApi()
    sw, sh = 1600, 900
    if os.name == 'nt':
        try:
            wa = _RECT()
            ctypes.windll.user32.SystemParametersInfoW(0x0030, 0, ctypes.byref(wa), 0)
            sw = max(1024, wa.right - wa.left)
            sh = max(640, wa.bottom - wa.top)
        except Exception:
            pass
    win_w = min(1184, max(960, sw - 80))
    win_h = min(740, max(600, sh - 60))
    if win_w / win_h > 1.65:
        win_w = int(win_h * 1.6)
    elif win_w / win_h < 1.55:
        win_h = int(win_w / 1.6)

    index_path = UI_DIR / 'index.html'
    window = webview.create_window(
        title='Pluma Client',
        url=str(index_path),
        js_api=api,
        width=win_w,
        height=win_h,
        min_size=(960, 600),
        frameless=True,
        easy_drag=False,
        resizable=True,
        background_color='#0a0e0c',
    )
    api._attach_window(window)
    window.events.loaded += api._on_loaded
    window.events.closed += api._on_closed

    storage = BASE / 'data' / 'webview'
    storage.mkdir(parents=True, exist_ok=True)
    webview.start(
        gui='edgechromium',
        http_server=True,
        debug=False,
        private_mode=False,
        storage_path=str(storage),
    )


if __name__ == '__main__':
    main()
