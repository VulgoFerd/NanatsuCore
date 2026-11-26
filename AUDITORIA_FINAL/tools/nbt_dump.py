#!/usr/bin/env python3
"""Dump NBT de um arquivo .dat (gzip) e imprime subarvores de interesse.

Uso:
    python nbt_dump.py <arquivo.dat> [prefixo]

Sem prefixo, imprime todas as chaves cujo nome comeca com "jrmc".
Com prefixo (ex.: ForgeData/PlayerPersisted), imprime a subarvore inteira.
Ferramenta de auditoria: somente leitura.
"""
import gzip
import struct
import sys

path = sys.argv[1]
prefix = sys.argv[2] if len(sys.argv) > 2 else None

data = gzip.open(path, "rb").read()
pos = 0


def take(n):
    global pos
    v = data[pos:pos + n]
    pos += n
    return v


def u1():
    return take(1)[0]


def i1():
    return struct.unpack(">b", take(1))[0]


def i2():
    return struct.unpack(">h", take(2))[0]


def i4():
    return struct.unpack(">i", take(4))[0]


def i8():
    return struct.unpack(">q", take(8))[0]


def f4():
    return struct.unpack(">f", take(4))[0]


def f8():
    return struct.unpack(">d", take(8))[0]


def s():
    l = struct.unpack(">H", take(2))[0]
    return take(l).decode("utf-8", "replace")


def payload(t):
    if t == 1:
        return i1()
    if t == 2:
        return i2()
    if t == 3:
        return i4()
    if t == 4:
        return i8()
    if t == 5:
        return f4()
    if t == 6:
        return f8()
    if t == 7:
        l = i4()
        take(l)
        return "byte[%d]" % l
    if t == 8:
        return s()
    if t == 9:
        et = u1()
        l = i4()
        return [payload(et) for _ in range(l)]
    if t == 10:
        out = {}
        while True:
            et = u1()
            if et == 0:
                break
            name = s()
            out[name] = payload(et)
        return out
    if t == 11:
        l = i4()
        return [i4() for _ in range(l)]
    if t == 12:
        l = i4()
        return [i8() for _ in range(l)]
    raise Exception("tipo %d em %d" % (t, pos))


root_t = u1()
root_name = s()
root = payload(root_t)
print("arquivo: %s" % path)
print("root type %d name %r" % (root_t, root_name))


def walk(node, path=""):
    if isinstance(node, dict):
        for k, v in node.items():
            p = path + "/" + k
            if prefix is None:
                if k.lower().startswith("jrmc"):
                    print("%s = %r" % (p, v))
                walk(v, p)
            elif p.startswith(prefix):
                if isinstance(v, (dict, list)):
                    print("%s (composto/lista, %d entradas)" % (p, len(v)))
                    walk(v, p)
                else:
                    print("%s = %r" % (p, v))
    elif isinstance(node, list):
        for i, v in enumerate(node):
            walk(v, path + "[%d]" % i)


walk(root)
