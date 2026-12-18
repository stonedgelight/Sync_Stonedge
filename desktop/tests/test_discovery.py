from sync_stonedge.discovery import parse_hop

WIN_EN = """
Pinging 10.255.255.254 from 192.168.1.238 with 32 bytes of data:
Reply from 10.49.251.7: TTL expired in transit.

Ping statistics for 10.255.255.254:
    Packets: Sent = 1, Received = 1, Lost = 0 (0% loss),
"""
WIN_PT = """
A enviar 'ping' para 10.255.255.254 a partir de 192.168.1.238 com 32 bytes de dados:
Resposta de 10.49.251.7: TTL expirou em trânsito.
"""
LINUX = """PING 10.255.255.254 (10.255.255.254) from 192.168.1.40 : 56(84) bytes of data.
From 172.31.71.21 icmp_seq=1 Time to live exceeded
"""
TIMEOUT = """
Pinging 10.255.255.254 from 192.168.1.238 with 32 bytes of data:
Request timed out.
"""


def test_parse_hop_windows_and_linux():
    assert parse_hop(WIN_EN, {"192.168.1.238", "192.168.1.1"}) == "10.49.251.7"
    assert parse_hop(WIN_PT, {"192.168.1.238", "192.168.1.1"}) == "10.49.251.7"
    assert parse_hop(LINUX, {"192.168.1.40", "192.168.1.1"}) == "172.31.71.21"


def test_parse_hop_no_answer():
    assert parse_hop(TIMEOUT, {"192.168.1.238", "192.168.1.1"}) is None
    # o próprio gateway a responder (TTL 1) não conta como telemóvel
    assert parse_hop("Reply from 192.168.1.1: TTL expired in transit.", {"192.168.1.238", "192.168.1.1"}) is None
