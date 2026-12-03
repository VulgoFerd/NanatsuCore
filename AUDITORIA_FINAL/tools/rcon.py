#!/usr/bin/env python3
"""Cliente RCON minimo (protocolo Source) para o servidor de teste local.

Uso:
    python rcon.py "forge tps"
"""
import socket
import struct
import sys


class Rcon:
    def __init__(self, host="127.0.0.1", port=25575, password="loadtest", timeout=10):
        self.sock = socket.create_connection((host, port), timeout)
        self.req_id = 0
        self._send(3, password)
        typ, body = self._recv()
        if typ == -1:
            raise RuntimeError("rcon: senha recusada")

    def _send(self, typ, body):
        self.req_id += 1
        payload = struct.pack("<ii", self.req_id, typ) + body.encode("utf-8") + b"\x00\x00"
        self.sock.sendall(struct.pack("<i", len(payload)) + payload)

    def _recvn(self, n):
        buf = b""
        while len(buf) < n:
            chunk = self.sock.recv(n - len(buf))
            if not chunk:
                raise RuntimeError("rcon: conexao encerrada")
            buf += chunk
        return buf

    def _recv(self):
        length = struct.unpack("<i", self._recvn(4))[0]
        data = self._recvn(length)
        _rid, typ = struct.unpack("<ii", data[:8])
        return typ, data[8:-2].decode("utf-8", "replace")

    def cmd(self, command):
        self._send(2, command)
        return self._recv()[1]

    def close(self):
        try:
            self.sock.close()
        except OSError:
            pass


def main():
    r = Rcon()
    print(r.cmd(" ".join(sys.argv[1:])))
    r.close()


if __name__ == "__main__":
    main()
