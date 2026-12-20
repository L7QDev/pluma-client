"""Native Windows system tray icon (Shell_NotifyIconW) using pure ctypes — zero extra dependencies."""
from __future__ import annotations

import ctypes
from ctypes import wintypes
import os
from pathlib import Path
import threading

if os.name == 'nt':
    user32 = ctypes.windll.user32
    shell32 = ctypes.windll.shell32
    kernel32 = ctypes.windll.kernel32

    WM_USER = 0x0400
    WM_TRAYICON = WM_USER + 20
    WM_COMMAND = 0x0111
    WM_DESTROY = 0x0002
    WM_CLOSE = 0x0010
    WM_LBUTTONUP = 0x0202
    WM_LBUTTONDBLCLK = 0x0203
    WM_RBUTTONUP = 0x0205

    NIM_ADD = 0x00000000
    NIM_DELETE = 0x00000002
    NIF_MESSAGE = 0x00000001
    NIF_ICON = 0x00000002
    NIF_TIP = 0x00000004

    MF_STRING = 0x00000000
    TPM_RIGHTBUTTON = 0x0002
    TPM_NONOTIFY = 0x0080
    TPM_RETURNCMD = 0x0100

    ID_CMD_OPEN = 1001
    ID_CMD_EXIT = 1002

    WNDPROC = ctypes.WINFUNCTYPE(ctypes.c_ssize_t, wintypes.HWND, wintypes.UINT, wintypes.WPARAM, wintypes.LPARAM)

    class WNDCLASSW(ctypes.Structure):
        _fields_ = [
            ('style', wintypes.UINT),
            ('lpfnWndProc', WNDPROC),
            ('cbClsExtra', ctypes.c_int),
            ('cbWndExtra', ctypes.c_int),
            ('hInstance', wintypes.HINSTANCE),
            ('hIcon', wintypes.HICON),
            ('hCursor', wintypes.HANDLE),
            ('hbrBackground', wintypes.HBRUSH),
            ('lpszMenuName', wintypes.LPCWSTR),
            ('lpszClassName', wintypes.LPCWSTR),
        ]

    class NOTIFYICONDATAW(ctypes.Structure):
        _fields_ = [
            ('cbSize', wintypes.DWORD),
            ('hWnd', wintypes.HWND),
            ('uID', wintypes.UINT),
            ('uFlags', wintypes.UINT),
            ('uCallbackMessage', wintypes.UINT),
            ('hIcon', wintypes.HICON),
            ('szTip', wintypes.WCHAR * 128),
            ('dwState', wintypes.DWORD),
            ('dwStateMask', wintypes.DWORD),
            ('szInfo', wintypes.WCHAR * 256),
            ('uVersion', wintypes.UINT),
            ('szInfoTitle', wintypes.WCHAR * 64),
            ('dwInfoFlags', wintypes.DWORD),
        ]

    class POINT(ctypes.Structure):
        _fields_ = [('x', ctypes.c_long), ('y', ctypes.c_long)]

    user32.DefWindowProcW.argtypes = [wintypes.HWND, wintypes.UINT, wintypes.WPARAM, wintypes.LPARAM]
    user32.DefWindowProcW.restype = ctypes.c_ssize_t


class WinTrayIcon:
    """Runs a hidden message-only Win32 window owning a system tray icon on a daemon thread."""

    def __init__(self, icon_path: Path | None, tooltip: str, on_restore, on_exit) -> None:
        self._icon_path = icon_path
        self._tooltip = tooltip[:120]
        self._on_restore = on_restore
        self._on_exit = on_exit
        self._hwnd = 0
        self._hicon = 0
        self._thread: threading.Thread | None = None
        self._wndproc_ref = None
        self._active = False
        self._lock = threading.Lock()

    def show(self) -> None:
        if os.name != 'nt':
            return
        with self._lock:
            if self._active:
                return
            self._active = True
            self._thread = threading.Thread(target=self._run, name='ClaraTrayThread', daemon=True)
            self._thread.start()

    def hide(self) -> None:
        if os.name != 'nt':
            return
        with self._lock:
            hwnd = self._hwnd
            self._active = False
        if hwnd:
            try:
                user32.PostMessageW(hwnd, WM_CLOSE, 0, 0)
            except Exception:
                pass

    def _run(self) -> None:
        hinst = kernel32.GetModuleHandleW(None)
        cls_name = f'ClaraClientTray_{os.getpid()}_{id(self)}'

        def wndproc(hwnd, msg, wparam, lparam):
            if msg == WM_TRAYICON:
                ev = lparam & 0xFFFF
                if ev in (WM_LBUTTONUP, WM_LBUTTONDBLCLK):
                    self.hide()
                    try:
                        self._on_restore()
                    except Exception:
                        pass
                    return 0
                if ev == WM_RBUTTONUP:
                    self._show_context_menu(hwnd)
                    return 0
            elif msg == WM_CLOSE:
                self._remove_nid(hwnd)
                user32.DestroyWindow(hwnd)
                return 0
            elif msg == WM_DESTROY:
                user32.PostQuitMessage(0)
                return 0
            return user32.DefWindowProcW(hwnd, msg, wparam, lparam)

        self._wndproc_ref = WNDPROC(wndproc)
        wc = WNDCLASSW()
        wc.lpfnWndProc = self._wndproc_ref
        wc.hInstance = hinst
        wc.lpszClassName = cls_name
        user32.RegisterClassW(ctypes.byref(wc))

        hwnd = user32.CreateWindowExW(0, cls_name, 'ClaraTray', 0, 0, 0, 0, 0, 0, 0, hinst, None)
        if not hwnd:
            with self._lock:
                self._active = False
            return
        with self._lock:
            self._hwnd = hwnd

        hicon = 0
        if self._icon_path and self._icon_path.is_file():
            hicon = user32.LoadImageW(None, str(self._icon_path), 1, 16, 16, 0x0010)
        if not hicon:
            hicon = user32.LoadIconW(0, 32512)  # IDI_APPLICATION
        self._hicon = hicon

        nid = NOTIFYICONDATAW()
        nid.cbSize = ctypes.sizeof(NOTIFYICONDATAW)
        nid.hWnd = hwnd
        nid.uID = 1
        nid.uFlags = NIF_MESSAGE | NIF_ICON | NIF_TIP
        nid.uCallbackMessage = WM_TRAYICON
        nid.hIcon = hicon
        nid.szTip = self._tooltip
        shell32.Shell_NotifyIconW(NIM_ADD, ctypes.byref(nid))

        msg = wintypes.MSG()
        while user32.GetMessageW(ctypes.byref(msg), 0, 0, 0) > 0:
            user32.TranslateMessage(ctypes.byref(msg))
            user32.DispatchMessageW(ctypes.byref(msg))

        self._remove_nid(hwnd)
        with self._lock:
            self._hwnd = 0
            self._active = False
        try:
            user32.UnregisterClassW(cls_name, hinst)
        except Exception:
            pass

    def _remove_nid(self, hwnd: int) -> None:
        try:
            nid = NOTIFYICONDATAW()
            nid.cbSize = ctypes.sizeof(NOTIFYICONDATAW)
            nid.hWnd = hwnd
            nid.uID = 1
            shell32.Shell_NotifyIconW(NIM_DELETE, ctypes.byref(nid))
        except Exception:
            pass

    def _show_context_menu(self, hwnd: int) -> None:
        menu = user32.CreatePopupMenu()
        if not menu:
            return
        try:
            user32.AppendMenuW(menu, MF_STRING, ID_CMD_OPEN, 'Abrir Pluma Client')
            user32.AppendMenuW(menu, MF_STRING, ID_CMD_EXIT, 'Sair')
            pt = POINT()
            user32.GetCursorPos(ctypes.byref(pt))
            user32.SetForegroundWindow(hwnd)
            cmd = user32.TrackPopupMenu(menu, TPM_RIGHTBUTTON | TPM_NONOTIFY | TPM_RETURNCMD, pt.x, pt.y, 0, hwnd, None)
            if cmd == ID_CMD_OPEN:
                self.hide()
                self._on_restore()
            elif cmd == ID_CMD_EXIT:
                self.hide()
                self._on_exit()
        finally:
            user32.DestroyMenu(menu)
