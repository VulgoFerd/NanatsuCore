#!/usr/bin/env python3
"""Edita chaves de TP em uma COPIA de playerdata, para montar casos de teste.

Uso:
    python nbt_edit.py --in <origem.dat> --out <destino.dat>
                       [--set KEY:long:VALUE] [--set KEY:int:VALUE] [--del KEY]

Nunca escreve sobre --in: recusa se os caminhos forem iguais.
"""
import argparse
import gzip
import os
import struct
import sys


class Node:
    __slots__ = ("type", "value")

    def __init__(self, type_, value):
        self.type = type_
        self.value = value


def read_payload(buf, pos, type_):
    if type_ == 1:
        return Node(1, struct.unpack_from(">b", buf, pos)[0]), pos + 1
    if type_ == 2:
        return Node(2, struct.unpack_from(">h", buf, pos)[0]), pos + 2
    if type_ == 3:
        return Node(3, struct.unpack_from(">i", buf, pos)[0]), pos + 4
    if type_ == 4:
        return Node(4, struct.unpack_from(">q", buf, pos)[0]), pos + 8
    if type_ == 5:
        return Node(5, struct.unpack_from(">f", buf, pos)[0]), pos + 4
    if type_ == 6:
        return Node(6, struct.unpack_from(">d", buf, pos)[0]), pos + 8
    if type_ == 7:
        length = struct.unpack_from(">i", buf, pos)[0]
        pos += 4
        return Node(7, bytes(buf[pos:pos + length])), pos + length
    if type_ == 8:
        length = struct.unpack_from(">H", buf, pos)[0]
        pos += 2
        return Node(8, buf[pos:pos + length].decode("utf-8", "replace")), pos + length
    if type_ == 9:
        element_type = buf[pos]
        length = struct.unpack_from(">i", buf, pos + 1)[0]
        pos += 5
        items = []
        for _ in range(length):
            item, pos = read_payload(buf, pos, element_type)
            items.append(item)
        return Node(9, items), pos
    if type_ == 10:
        compound = {}
        while True:
            child_type = buf[pos]
            pos += 1
            if child_type == 0:
                return Node(10, compound), pos
            name_len = struct.unpack_from(">H", buf, pos)[0]
            pos += 2
            name = buf[pos:pos + name_len].decode("utf-8", "replace")
            pos += name_len
            compound[name], pos = read_payload(buf, pos, child_type)
    if type_ == 11:
        length = struct.unpack_from(">i", buf, pos)[0]
        pos += 4
        values = list(struct.unpack_from(">%di" % length, buf, pos))
        return Node(11, values), pos + 4 * length
    if type_ == 12:
        length = struct.unpack_from(">i", buf, pos)[0]
        pos += 4
        values = list(struct.unpack_from(">%dq" % length, buf, pos))
        return Node(12, values), pos + 8 * length
    raise ValueError("tipo NBT %d" % type_)


def write_payload(out, node):
    if node.type == 1:
        out.write(struct.pack(">b", node.value))
    elif node.type == 2:
        out.write(struct.pack(">h", node.value))
    elif node.type == 3:
        out.write(struct.pack(">i", node.value))
    elif node.type == 4:
        out.write(struct.pack(">q", node.value))
    elif node.type == 5:
        out.write(struct.pack(">f", node.value))
    elif node.type == 6:
        out.write(struct.pack(">d", node.value))
    elif node.type == 7:
        out.write(struct.pack(">i", len(node.value)) + node.value)
    elif node.type == 8:
        raw = node.value.encode("utf-8")
        out.write(struct.pack(">H", len(raw)) + raw)
    elif node.type == 9:
        element_type = node.value[0].type if node.value else 0
        out.write(struct.pack(">bi", element_type, len(node.value)))
        for item in node.value:
            write_payload(out, item)
    elif node.type == 10:
        for name, child in node.value.items():
            out.write(struct.pack(">b", child.type))
            raw = name.encode("utf-8")
            out.write(struct.pack(">H", len(raw)) + raw)
            write_payload(out, child)
        out.write(b"\x00")
    elif node.type == 11:
        out.write(struct.pack(">i", len(node.value)))
        out.write(struct.pack(">%di" % len(node.value), *node.value))
    elif node.type == 12:
        out.write(struct.pack(">i", len(node.value)))
        out.write(struct.pack(">%dq" % len(node.value), *node.value))
    else:
        raise ValueError("tipo NBT %d" % node.type)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--in", dest="src", required=True)
    parser.add_argument("--out", dest="dst", required=True)
    parser.add_argument("--set", action="append", default=[])
    parser.add_argument("--del", dest="delete", action="append", default=[])
    args = parser.parse_args()

    if os.path.abspath(args.src) == os.path.abspath(args.dst):
        sys.exit("recusando sobrescrever a origem")

    with gzip.open(args.src, "rb") as handle:
        buf = handle.read()
    root_type = buf[0]
    name_len = struct.unpack_from(">H", buf, 1)[0]
    root, _ = read_payload(buf, 3 + name_len, root_type)

    persisted = root.value["ForgeData"].value["PlayerPersisted"].value
    for spec in args.set:
        key, kind, raw = spec.split(":", 2)
        if kind == "long":
            persisted[key] = Node(4, int(raw))
        elif kind == "int":
            persisted[key] = Node(3, int(raw))
        elif kind == "short":
            persisted[key] = Node(2, int(raw))
        else:
            sys.exit("tipo desconhecido: " + kind)
    for key in args.delete:
        persisted.pop(key, None)

    with gzip.open(args.dst, "wb") as handle:
        handle.write(struct.pack(">b", root.type))
        handle.write(struct.pack(">H", 0))
        write_payload(handle, root)


if __name__ == "__main__":
    main()
