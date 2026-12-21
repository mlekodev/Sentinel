"""Sends one server-list ping, so a real connection passes Velocity's pipeline and Sentinel's limiter."""

import json
import socket
import sys


def varint(value: int) -> bytes:
    out = bytearray()
    while True:
        byte = value & 0x7F
        value >>= 7
        out.append(byte | (0x80 if value else 0))
        if not value:
            return bytes(out)


def read_varint(sock: socket.socket) -> int:
    result, shift = 0, 0
    while True:
        byte = sock.recv(1)
        if not byte:
            raise ConnectionError("connection closed")
        result |= (byte[0] & 0x7F) << shift
        if not byte[0] & 0x80:
            return result
        shift += 7


def packet(payload: bytes) -> bytes:
    return varint(len(payload)) + payload


host, port = sys.argv[1], int(sys.argv[2])
with socket.create_connection((host, port), timeout=10) as sock:
    address = host.encode()
    handshake = varint(0) + varint(767) + varint(len(address)) + address
    handshake += port.to_bytes(2, "big") + varint(1)
    sock.sendall(packet(handshake) + packet(varint(0)))
    read_varint(sock)  # packet length
    read_varint(sock)  # packet id
    length = read_varint(sock)
    data = b""
    while len(data) < length:
        chunk = sock.recv(length - len(data))
        if not chunk:
            raise ConnectionError("truncated status")
        data += chunk
    status = json.loads(data)
    print("Ping OK:", status["version"]["name"])
