"""Pluma Client 1.8.9 — Standalone Branded Windows Setup Installer."""
from __future__ import annotations

import argparse
import ctypes
import os
from pathlib import Path, PurePosixPath
import shutil
import subprocess
import sys
import threading
import zipfile

APP_NAME = 'Pluma Client'
APP_VERSION = '1.0.0'
PUBLISHER = 'Pluma Client'
UNINSTALL_REG_KEY = r'Software\Microsoft\Windows\CurrentVersion\Uninstall\PlumaClient'

BUNDLE_DIR = Path(sys._MEIPASS) if getattr(sys, 'frozen', False) and hasattr(sys, '_MEIPASS') else Path(__file__).resolve().parent
PAYLOAD_ZIP = BUNDLE_DIR / 'payload.zip'
LOGO_PNG = BUNDLE_DIR / 'logo-compacta.png'
ICON_ICO = BUNDLE_DIR / 'pluma-client.ico'


def default_install_dir() -> Path:
    local = os.environ.get('LOCALAPPDATA') or str(Path.home() / 'AppData' / 'Local')
    return Path(local) / 'Pluma Client'


def _ps_escape(s: str) -> str:
    return s.replace("'", "''")


def create_shortcut(lnk_path: Path, target_exe: Path, work_dir: Path, icon_path: Path, description: str) -> None:
    lnk_path.parent.mkdir(parents=True, exist_ok=True)
    ps = (
        "$ws = New-Object -ComObject WScript.Shell; "
        f"$sc = $ws.CreateShortcut('{_ps_escape(str(lnk_path))}'); "
        f"$sc.TargetPath = '{_ps_escape(str(target_exe))}'; "
        f"$sc.WorkingDirectory = '{_ps_escape(str(work_dir))}'; "
        f"$sc.IconLocation = '{_ps_escape(str(icon_path))},0'; "
        f"$sc.Description = '{_ps_escape(description)}'; "
        "$sc.Save()"
    )
    subprocess.run(
        ['powershell', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-WindowStyle', 'Hidden', '-Command', ps],
        capture_output=True,
        creationflags=getattr(subprocess, 'CREATE_NO_WINDOW', 0),
        timeout=20,
    )


def write_uninstaller(install_dir: Path) -> Path:
    desktop = Path(os.environ.get('USERPROFILE', str(Path.home()))) / 'Desktop' / 'Pluma Client.lnk'
    start_menu_dir = Path(os.environ.get('APPDATA', str(Path.home() / 'AppData' / 'Roaming'))) / 'Microsoft' / 'Windows' / 'Start Menu' / 'Programs' / 'Pluma Client'
    ps_path = install_dir / 'Uninstall-Pluma.ps1'
    cmd_path = install_dir / 'Uninstall-Pluma.cmd'

    ps_script = f"""$ErrorActionPreference = 'SilentlyContinue'
Add-Type -AssemblyName System.Windows.Forms
$res = [System.Windows.Forms.MessageBox]::Show(
    "Deseja remover o Pluma Client e seus atalhos deste computador?",
    "Desinstalar Pluma Client",
    [System.Windows.Forms.MessageBoxButtons]::YesNo,
    [System.Windows.Forms.MessageBoxIcon]::Question
)
if ($res -ne [System.Windows.Forms.DialogResult]::Yes) {{ exit 0 }}

Stop-Process -Name 'Pluma' -Force -ErrorAction SilentlyContinue
Start-Sleep -Milliseconds 400

Remove-Item -LiteralPath '{_ps_escape(str(desktop))}' -Force -ErrorAction SilentlyContinue
Remove-Item -LiteralPath '{_ps_escape(str(start_menu_dir))}' -Recurse -Force -ErrorAction SilentlyContinue
Remove-Item -Path 'HKCU:\\{UNINSTALL_REG_KEY}' -Recurse -Force -ErrorAction SilentlyContinue

$dir = '{_ps_escape(str(install_dir))}'
Start-Process cmd.exe -WindowStyle Hidden -ArgumentList "/c ping 127.0.0.1 -n 3 >nul & rmdir /s /q `"$dir`""
[System.Windows.Forms.MessageBox]::Show("Pluma Client foi desinstalado.", "Pluma Client", 0, 64) | Out-Null
"""
    ps_path.write_text(ps_script, encoding='utf-8')
    cmd_path.write_text(
        '@echo off\r\n'
        'powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "%~dp0Uninstall-Pluma.ps1"\r\n',
        encoding='utf-8',
    )
    return cmd_path


def register_uninstall_entry(install_dir: Path, uninstall_cmd: Path, icon_path: Path, estimated_kb: int) -> None:
    if os.name != 'nt':
        return
    import winreg
    with winreg.CreateKey(winreg.HKEY_CURRENT_USER, UNINSTALL_REG_KEY) as key:
        winreg.SetValueEx(key, 'DisplayName', 0, winreg.REG_SZ, APP_NAME)
        winreg.SetValueEx(key, 'DisplayVersion', 0, winreg.REG_SZ, APP_VERSION)
        winreg.SetValueEx(key, 'Publisher', 0, winreg.REG_SZ, PUBLISHER)
        winreg.SetValueEx(key, 'InstallLocation', 0, winreg.REG_SZ, str(install_dir))
        winreg.SetValueEx(key, 'DisplayIcon', 0, winreg.REG_SZ, str(icon_path))
        winreg.SetValueEx(key, 'UninstallString', 0, winreg.REG_SZ, f'"{uninstall_cmd}"')
        winreg.SetValueEx(key, 'NoModify', 0, winreg.REG_DWORD, 1)
        winreg.SetValueEx(key, 'NoRepair', 0, winreg.REG_DWORD, 1)
        winreg.SetValueEx(key, 'EstimatedSize', 0, winreg.REG_DWORD, max(1024, int(estimated_kb)))


def perform_install(
    install_dir: Path,
    make_desktop: bool,
    make_start_menu: bool,
    register_windows: bool,
    progress_cb=lambda pct, msg: None,
) -> Path:
    if not PAYLOAD_ZIP.is_file():
        raise FileNotFoundError(f'Payload do instalador não encontrado: {PAYLOAD_ZIP}')

    progress_cb(4, 'Preparando diretório de instalação…')
    install_dir = install_dir.resolve()
    install_dir.mkdir(parents=True, exist_ok=True)

    # Terminate running Pluma.exe if updating an existing installation
    if os.name == 'nt':
        subprocess.run(['taskkill', '/F', '/IM', 'Pluma.exe'],
                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
                       creationflags=getattr(subprocess, 'CREATE_NO_WINDOW', 0))

    total_bytes = 0
    with zipfile.ZipFile(PAYLOAD_ZIP, 'r') as zf:
        entries = [i for i in zf.infolist() if not i.is_dir()]
        total_files = max(1, len(entries))
        for idx, info in enumerate(entries, 1):
            rel = info.filename.replace('\\', '/')
            if not rel or rel.startswith('/') or '..' in PurePosixPath(rel).parts:
                continue
            dest = (install_dir / rel).resolve()
            if not str(dest).startswith(str(install_dir)):
                continue
            dest.parent.mkdir(parents=True, exist_ok=True)
            pct = 8 + int((idx / total_files) * 74)
            progress_cb(pct, f'Instalando {Path(rel).name}…')
            with zf.open(info) as src, dest.open('wb') as dst:
                shutil.copyfileobj(src, dst, 262144)
            total_bytes += info.file_size

    exe_path = install_dir / 'Pluma.exe'
    icon_path = install_dir / 'pluma-client.ico'
    if not icon_path.is_file() and ICON_ICO.is_file():
        shutil.copyfile(ICON_ICO, icon_path)

    progress_cb(86, 'Configurando desinstalador…')
    uninstall_cmd = write_uninstaller(install_dir)
    if register_windows:
        register_uninstall_entry(install_dir, uninstall_cmd, icon_path, total_bytes // 1024)

    if make_desktop:
        progress_cb(91, 'Criando atalho na Área de Trabalho…')
        desktop_lnk = Path(os.environ.get('USERPROFILE', str(Path.home()))) / 'Desktop' / 'Pluma Client.lnk'
        create_shortcut(desktop_lnk, exe_path, install_dir, icon_path, 'Pluma Client 1.8.9')

    if make_start_menu:
        progress_cb(96, 'Criando atalhos no Menu Iniciar…')
        sm_dir = Path(os.environ.get('APPDATA', str(Path.home() / 'AppData' / 'Roaming'))) / 'Microsoft' / 'Windows' / 'Start Menu' / 'Programs' / 'Pluma Client'
        create_shortcut(sm_dir / 'Pluma Client.lnk', exe_path, install_dir, icon_path, 'Pluma Client 1.8.9')
        create_shortcut(sm_dir / 'Desinstalar Pluma Client.lnk', uninstall_cmd, install_dir, icon_path, 'Remover Pluma Client')

    progress_cb(100, 'Instalação concluída com sucesso!')
    return exe_path


def launch_installed(exe_path: Path) -> None:
    clean_env = {
        k: v for k, v in os.environ.items()
        if not k.startswith('_MEI') and not k.startswith('_PYI_') and k != 'PYINSTALLER_RESET_ENVIRONMENT'
    }
    flags = getattr(subprocess, 'DETACHED_PROCESS', 0) | getattr(subprocess, 'CREATE_NEW_PROCESS_GROUP', 0)
    subprocess.Popen([str(exe_path)], cwd=str(exe_path.parent), env=clean_env, close_fds=True, creationflags=flags)


def run_gui() -> int:
    import tkinter as tk
    from tkinter import filedialog, messagebox
    from PIL import Image, ImageTk

    if os.name == 'nt':
        try:
            ctypes.windll.shcore.SetProcessDpiAwareness(1)
        except Exception:
            pass

    BG = '#0A0E0C'
    PANEL = '#101612'
    BORDER = '#223129'
    ACCENT = '#22FF7A'
    ACCENT_HOV = '#4BFF92'
    TEXT = '#F3FAF6'
    DIM = '#899E92'

    root = tk.Tk()
    root.title(f'Instalador — {APP_NAME} v{APP_VERSION}')
    root.configure(bg=BG)
    root.resizable(False, False)

    w, h = 560, 475
    sw, sh = root.winfo_screenwidth(), root.winfo_screenheight()
    root.geometry(f'{w}x{h}+{(sw - w) // 2}+{(sh - h) // 2}')

    if ICON_ICO.is_file():
        try:
            root.iconbitmap(str(ICON_ICO))
        except Exception:
            pass

    root.update_idletasks()
    if os.name == 'nt':
        try:
            hwnd = ctypes.windll.user32.GetParent(root.winfo_id())
            dark = ctypes.c_int(1)
            ctypes.windll.dwmapi.DwmSetWindowAttribute(hwnd, 20, ctypes.byref(dark), ctypes.sizeof(dark))
        except Exception:
            pass

    # Header
    hdr = tk.Frame(root, bg=BG, pady=18, padx=26)
    hdr.pack(fill='x')
    logo_ref = None
    if LOGO_PNG.is_file():
        im = Image.open(LOGO_PNG).convert('RGBA')
        im.thumbnail((210, 68), Image.Resampling.LANCZOS)
        logo_ref = ImageTk.PhotoImage(im)
        tk.Label(hdr, image=logo_ref, bg=BG).pack(anchor='w')
    else:
        tk.Label(hdr, text=APP_NAME, fg=ACCENT, bg=BG, font=('Segoe UI', 20, 'bold')).pack(anchor='w')
    tk.Label(hdr, text='For Minecraft: Java Edition 1.8.9 • Login Oficial Microsoft OAuth 2.0 + PKCE',
             fg=DIM, bg=BG, font=('Segoe UI', 9)).pack(anchor='w', pady=(6, 0))
    tk.Label(hdr, text='NOT AN OFFICIAL MINECRAFT PRODUCT. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.',
             fg='#6A8074', bg=BG, font=('Segoe UI', 7, 'bold')).pack(anchor='w', pady=(4, 0))

    # Main card
    card = tk.Frame(root, bg=PANEL, highlightbackground=BORDER, highlightthickness=1, padx=20, pady=18)
    card.pack(fill='both', expand=True, padx=26, pady=(0, 14))

    tk.Label(card, text='Pasta de instalação', fg=TEXT, bg=PANEL, font=('Segoe UI', 10, 'bold')).pack(anchor='w')
    dir_var = tk.StringVar(value=str(default_install_dir()))
    row = tk.Frame(card, bg=PANEL)
    row.pack(fill='x', pady=(6, 12))
    entry = tk.Entry(row, textvariable=dir_var, bg='#0D1310', fg=TEXT, insertbackground=ACCENT,
                     relief='flat', highlightbackground=BORDER, highlightthickness=1, font=('Segoe UI', 9))
    entry.pack(side='left', fill='x', expand=True, ipady=6, padx=(0, 8))

    def pick_dir():
        chosen = filedialog.askdirectory(initialdir=dir_var.get(), title='Escolher pasta do Pluma Client')
        if chosen:
            p = Path(chosen)
            if p.name.lower() != 'pluma client':
                p = p / 'Pluma Client'
            dir_var.set(str(p))

    browse_btn = tk.Button(row, text='Alterar…', command=pick_dir, bg='#16201B', fg=TEXT,
                           activebackground='#1E2C25', activeforeground='#FFFFFF',
                           relief='flat', padx=12, pady=5, font=('Segoe UI', 9), cursor='hand2')
    browse_btn.pack(side='right')

    desktop_var = tk.BooleanVar(value=True)
    start_var = tk.BooleanVar(value=True)
    launch_var = tk.BooleanVar(value=True)

    for text_lbl, var in (
        ('Criar atalho na Área de Trabalho', desktop_var),
        ('Criar atalho no Menu Iniciar', start_var),
        ('Abrir Pluma Client ao concluir', launch_var),
    ):
        tk.Checkbutton(
            card, text=text_lbl, variable=var, bg=PANEL, fg=TEXT, selectcolor='#0D1310',
            activebackground=PANEL, activeforeground=TEXT, font=('Segoe UI', 9), anchor='w'
        ).pack(fill='x', pady=2)

    # Progress bar canvas
    status_var = tk.StringVar(value='Pronto para instalar. Exige conta Microsoft com licença oficial de Minecraft: Java Edition.')
    tk.Label(card, textvariable=status_var, fg=DIM, bg=PANEL, font=('Segoe UI', 8), anchor='w').pack(fill='x', pady=(14, 5))

    p_canvas = tk.Canvas(card, height=10, bg='#16211C', highlightthickness=0)
    p_canvas.pack(fill='x')
    p_fill = p_canvas.create_rectangle(0, 0, 0, 10, fill=ACCENT, width=0)

    def set_progress(pct: int, msg: str):
        def _upd():
            status_var.set(msg)
            cw = max(1, p_canvas.winfo_width())
            p_canvas.coords(p_fill, 0, 0, int(cw * max(0, min(100, pct)) / 100.0), 10)
        root.after(0, _upd)

    # Footer actions
    foot = tk.Frame(root, bg=BG, padx=26, pady=12)
    foot.pack(fill='x')
    state = {'busy': False, 'done_exe': None}

    def on_install():
        if state['done_exe'] is not None:
            if launch_var.get():
                launch_installed(state['done_exe'])
            root.destroy()
            return
        if state['busy']:
            return
        target = Path(dir_var.get().strip())
        if not str(target):
            messagebox.showerror(APP_NAME, 'Selecione uma pasta válida para instalação.')
            return
        state['busy'] = True
        install_btn.config(state='disabled', text='INSTALANDO…', bg='#1A6D42', fg='#D8FFE8')
        browse_btn.config(state='disabled')
        entry.config(state='disabled')

        def worker():
            try:
                exe = perform_install(
                    target,
                    make_desktop=desktop_var.get(),
                    make_start_menu=start_var.get(),
                    register_windows=True,
                    progress_cb=set_progress,
                )
                state['done_exe'] = exe
                def _done():
                    install_btn.config(state='normal', text='CONCLUIR', bg=ACCENT, fg='#04130A')
                    cancel_btn.config(state='disabled')
                    if launch_var.get():
                        launch_installed(exe)
                        root.after(400, root.destroy)
                root.after(0, _done)
            except Exception as exc:
                def _err():
                    state['busy'] = False
                    install_btn.config(state='normal', text='INSTALAR PLUMA CLIENT', bg=ACCENT, fg='#04130A')
                    browse_btn.config(state='normal')
                    entry.config(state='normal')
                    status_var.set(f'Erro: {exc}')
                    messagebox.showerror(f'Erro — {APP_NAME}', str(exc))
                root.after(0, _err)

        threading.Thread(target=worker, daemon=True).start()

    cancel_btn = tk.Button(foot, text='Cancelar', command=root.destroy, bg='#151E19', fg=TEXT,
                           activebackground='#1F2D26', activeforeground='#FFFFFF',
                           relief='flat', padx=18, pady=9, font=('Segoe UI', 9, 'bold'), cursor='hand2')
    cancel_btn.pack(side='left')

    install_btn = tk.Button(foot, text='INSTALAR PLUMA CLIENT', command=on_install, bg=ACCENT, fg='#04130A',
                            activebackground=ACCENT_HOV, activeforeground='#04130A',
                            relief='flat', padx=24, pady=9, font=('Segoe UI', 10, 'bold'), cursor='hand2')
    install_btn.pack(side='right')

    root.mainloop()
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description='Pluma Client 1.8.9 Windows Setup Installer')
    parser.add_argument('--silent', action='store_true', help='Install without GUI')
    parser.add_argument('--dir', default='', help='Custom installation directory')
    parser.add_argument('--no-shortcuts', action='store_true', help='Skip Desktop and Start Menu shortcuts')
    parser.add_argument('--no-register', action='store_true', help='Skip Windows Uninstall registry key')
    parser.add_argument('--no-launch', action='store_true', help='Do not launch Pluma Client after silent install')
    args = parser.parse_args()

    if args.silent:
        target = Path(args.dir) if args.dir else default_install_dir()
        exe = perform_install(
            target,
            make_desktop=not args.no_shortcuts,
            make_start_menu=not args.no_shortcuts,
            register_windows=not args.no_register,
            progress_cb=lambda p, m: print(f'[{p:3d}%] {m}'),
        )
        if not args.no_launch:
            launch_installed(exe)
        return 0

    return run_gui()


if __name__ == '__main__':
    raise SystemExit(main())
