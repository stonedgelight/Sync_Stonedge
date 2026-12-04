"""Arranque automático com a sessão.

Windows: atalho na pasta Arranque (shell:startup), visível e controlável em
Definições > Apps > Arranque. Versões até 0.2.0 usavam a chave Run do registo; essa
entrada é migrada para o atalho.
Linux: ~/.config/autostart/sync_stonedge.desktop.
"""
from __future__ import annotations

import os
import shlex
import sys
from pathlib import Path

from . import APP_NAME

_RUN_KEY = r"Software\Microsoft\Windows\CurrentVersion\Run"


def _command() -> str:
    if getattr(sys, "frozen", False):
        return f'"{sys.executable}"'
    exe = Path(sys.executable)
    if sys.platform == "win32":
        pyw = exe.with_name("pythonw.exe")
        exe = pyw if pyw.exists() else exe
        return f'"{exe}" -m sync_stonedge'
    return f"{shlex.quote(str(exe))} -m sync_stonedge"


def _desktop_file() -> Path:
    base = Path(os.environ.get("XDG_CONFIG_HOME") or Path.home() / ".config")
    return base / "autostart" / "sync_stonedge.desktop"


def _startup_lnk() -> Path:
    base = Path(os.environ.get("APPDATA") or Path.home() / "AppData" / "Roaming")
    return base / "Microsoft" / "Windows" / "Start Menu" / "Programs" / "Startup" / f"{APP_NAME}.lnk"


def _remove_run_key() -> None:
    import winreg

    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, _RUN_KEY, 0, winreg.KEY_SET_VALUE) as k:
            winreg.DeleteValue(k, APP_NAME)
    except OSError:
        pass


def _make_shortcut(lnk: Path) -> None:
    """Cria o atalho com o WScript.Shell através do PowerShell (sem dependências extra)."""
    import subprocess

    if getattr(sys, "frozen", False):
        target, args = sys.executable, ""
    else:
        exe = Path(sys.executable)
        pyw = exe.with_name("pythonw.exe")
        target, args = str(pyw if pyw.exists() else exe), "-m sync_stonedge"
    workdir = str(Path(target).parent if getattr(sys, "frozen", False) else Path(__file__).resolve().parent.parent)
    q = lambda v: "'" + str(v).replace("'", "''") + "'"  # noqa: E731
    ps = (f"$s=(New-Object -ComObject WScript.Shell).CreateShortcut({q(lnk)});"
          f"$s.TargetPath={q(target)};$s.Arguments={q(args)};$s.WorkingDirectory={q(workdir)};"
          f"$s.Description='Notificações do telemóvel no PC';$s.Save()")
    lnk.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run(["powershell", "-NoProfile", "-NonInteractive", "-Command", ps],
                   check=True, timeout=20, creationflags=0x08000000)


def is_enabled() -> bool:
    if sys.platform == "win32":
        return _startup_lnk().exists()
    return _desktop_file().exists()


def set_enabled(enabled: bool) -> None:
    if sys.platform == "win32":
        _remove_run_key()
        lnk = _startup_lnk()
        if enabled:
            _make_shortcut(lnk)
        elif lnk.exists():
            lnk.unlink()
        return

    f = _desktop_file()
    if enabled:
        f.parent.mkdir(parents=True, exist_ok=True)
        cwd = Path(__file__).resolve().parent.parent
        f.write_text(
            "[Desktop Entry]\n"
            "Type=Application\n"
            f"Name={APP_NAME}\n"
            "Comment=Notificações do telemóvel no PC\n"
            f"Exec={_command()}\n"
            f"Path={cwd}\n"
            "X-GNOME-Autostart-enabled=true\n",
            encoding="utf-8",
        )
    elif f.exists():
        f.unlink()


def migrate_legacy() -> None:
    """Converte a entrada antiga da chave Run (≤ 0.2.0) num atalho na pasta Arranque."""
    if sys.platform != "win32":
        return
    import winreg

    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, _RUN_KEY) as k:
            winreg.QueryValueEx(k, APP_NAME)
    except OSError:
        return
    set_enabled(True)
