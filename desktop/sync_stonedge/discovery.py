"""Descoberta do telemóvel na rede local.

Ordem de tentativa:
1. último IP conhecido;
2. gateway por omissão (quando o PC está ligado ao hotspot do telemóvel, o gateway É o telemóvel);
3. segundo salto: quando o PC está num repetidor em modo router (NAT), o telemóvel é o gateway
   do repetidor. Um ping com TTL 2 enviado pela placa Wi-Fi é respondido pelo telemóvel;
4. mDNS/DNS-SD (_syncstonedge._tcp), útil quando ambos estão num router Wi-Fi.
"""
from __future__ import annotations

import asyncio
import logging
import re
import subprocess
import sys

log = logging.getLogger(__name__)
SERVICE_TYPE = "_syncstonedge._tcp.local."


def _run(cmd: list[str]) -> str:
    kwargs = {}
    if sys.platform == "win32":
        kwargs["creationflags"] = 0x08000000  # CREATE_NO_WINDOW
    try:
        return subprocess.run(cmd, capture_output=True, text=True, timeout=5, **kwargs).stdout
    except Exception:
        log.debug("Falhou: %s", cmd, exc_info=True)
        return ""


def default_gateways() -> list[str]:
    """Gateways IPv4 por omissão, independentemente do idioma do sistema."""
    gws: list[str] = []
    if sys.platform == "win32":
        out = _run(["route", "print", "-4", "0.0.0.0"])
        for m in re.finditer(r"^\s*0\.0\.0\.0\s+0\.0\.0\.0\s+(\d+\.\d+\.\d+\.\d+)\s", out, re.M):
            gws.append(m.group(1))
    else:
        out = _run(["ip", "-4", "route", "show", "default"])
        gws += re.findall(r"via (\d+\.\d+\.\d+\.\d+)", out)
    seen: set[str] = set()
    return [g for g in gws if not (g in seen or seen.add(g))]


# Endereço privado inexistente: o pacote morre no 2.º salto (o telemóvel) e quem responde identifica-se.
# É rede local, por isso passa o kill switch das VPN com "Allow LAN connections" ligado.
_PROBE = "10.255.255.254"
_IP = re.compile(r"\b(?:\d{1,3}\.){3}\d{1,3}\b")


def local_ip_for(gateway: str) -> str | None:
    """IP local usado para chegar ao gateway (a placa Wi-Fi, não a VPN)."""
    import socket

    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect((gateway, 9))
        return s.getsockname()[0]
    except OSError:
        return None
    finally:
        s.close()


def parse_hop(output: str, exclude: set[str]) -> str | None:
    """Primeiro IP na saída do ping que não seja a origem, o gateway nem o destino."""
    for ip in _IP.findall(output):
        if ip not in exclude and ip != _PROBE and not ip.startswith(("0.", "255.")):
            return ip
    return None


def second_hop(gateway: str, ttl: int = 2) -> str | None:
    """Router a seguir ao gateway (ex.: o telemóvel atrás de um repetidor com NAT)."""
    src = local_ip_for(gateway)
    if not src:
        return None
    if sys.platform == "win32":
        out = _run(["ping", "-n", "1", "-w", "1500", "-i", str(ttl), "-S", src, _PROBE])
    else:
        out = _run(["ping", "-c", "1", "-W", "2", "-t", str(ttl), "-I", src, _PROBE])
    hop = parse_hop(out, {src, gateway})
    if hop:
        log.info("Segundo salto depois de %s: %s", gateway, hop)
    return hop


async def mdns_browse(timeout: float = 3.0) -> list[tuple[str, int]]:
    try:
        from zeroconf import ServiceStateChange
        from zeroconf.asyncio import AsyncServiceBrowser, AsyncServiceInfo, AsyncZeroconf
    except ImportError:
        return []

    names: set[str] = set()

    def handler(zeroconf, service_type, name, state_change):  # noqa: ANN001
        if state_change is ServiceStateChange.Added:
            names.add(name)

    found: list[tuple[str, int]] = []
    azc = AsyncZeroconf()
    try:
        browser = AsyncServiceBrowser(azc.zeroconf, [SERVICE_TYPE], handlers=[handler])
        await asyncio.sleep(timeout)
        for name in names:
            info = AsyncServiceInfo(SERVICE_TYPE, name)
            if await info.async_request(azc.zeroconf, 2000):
                for addr in info.parsed_addresses():
                    if ":" not in addr:
                        found.append((addr, info.port or 0))
        await browser.async_cancel()
    except Exception:
        log.warning("mDNS indisponível", exc_info=True)
    finally:
        await azc.async_close()
    return found
