"""Leitura e escrita de NBT preservando o tipo de cada tag.

Usado pelas ferramentas de rollback (rollback_prepare/rollback_restore). O ponto
critico e nao perder o tipo: `jrmcTpint` e TAG_Int e `jrmcTpL` e TAG_Long, e trocar
um pelo outro corromperia o playerdata para o JRMCore.

Representacao:
    node = (type_id, payload)
    LIST     -> (TAG_LIST, (elem_type, [payload, ...]))
    COMPOUND -> (TAG_COMPOUND, {name: node})
    BYTE_ARRAY -> (TAG_BYTE_ARRAY, bytes)
    INT_ARRAY  -> (TAG_INT_ARRAY, [int, ...])
"""

import gzip
import os
import struct
import tempfile

TAG_END = 0
TAG_BYTE = 1
TAG_SHORT = 2
TAG_INT = 3
TAG_LONG = 4
TAG_FLOAT = 5
TAG_DOUBLE = 6
TAG_BYTE_ARRAY = 7
TAG_STRING = 8
TAG_LIST = 9
TAG_COMPOUND = 10
TAG_INT_ARRAY = 11

INT_MAX = 2147483647
LONG_MAX = 9223372036854775807


class NbtError(Exception):
    pass


def _read_exact(f, n):
    data = f.read(n)
    if len(data) != n:
        raise NbtError("fim inesperado do arquivo NBT")
    return data


def _read_payload(f, tag_type):
    if tag_type == TAG_BYTE:
        return struct.unpack(">b", _read_exact(f, 1))[0]
    if tag_type == TAG_SHORT:
        return struct.unpack(">h", _read_exact(f, 2))[0]
    if tag_type == TAG_INT:
        return struct.unpack(">i", _read_exact(f, 4))[0]
    if tag_type == TAG_LONG:
        return struct.unpack(">q", _read_exact(f, 8))[0]
    if tag_type == TAG_FLOAT:
        return struct.unpack(">f", _read_exact(f, 4))[0]
    if tag_type == TAG_DOUBLE:
        return struct.unpack(">d", _read_exact(f, 8))[0]
    if tag_type == TAG_BYTE_ARRAY:
        return _read_exact(f, struct.unpack(">i", _read_exact(f, 4))[0])
    if tag_type == TAG_STRING:
        raw = _read_exact(f, struct.unpack(">H", _read_exact(f, 2))[0])
        return raw.decode("utf-8", "replace")
    if tag_type == TAG_LIST:
        elem_type = struct.unpack(">b", _read_exact(f, 1))[0]
        length = struct.unpack(">i", _read_exact(f, 4))[0]
        return elem_type, [_read_payload(f, elem_type) for _ in range(length)]
    if tag_type == TAG_COMPOUND:
        result = {}
        while True:
            child_type = struct.unpack(">b", _read_exact(f, 1))[0]
            if child_type == TAG_END:
                return result
            name_len = struct.unpack(">H", _read_exact(f, 2))[0]
            name = _read_exact(f, name_len).decode("utf-8", "replace")
            result[name] = (child_type, _read_payload(f, child_type))
    if tag_type == TAG_INT_ARRAY:
        length = struct.unpack(">i", _read_exact(f, 4))[0]
        return [struct.unpack(">i", _read_exact(f, 4))[0] for _ in range(length)]
    raise NbtError("tag desconhecida: %r" % (tag_type,))


def _write_payload(f, tag_type, payload):
    if tag_type == TAG_BYTE:
        f.write(struct.pack(">b", payload))
    elif tag_type == TAG_SHORT:
        f.write(struct.pack(">h", payload))
    elif tag_type == TAG_INT:
        f.write(struct.pack(">i", payload))
    elif tag_type == TAG_LONG:
        f.write(struct.pack(">q", payload))
    elif tag_type == TAG_FLOAT:
        f.write(struct.pack(">f", payload))
    elif tag_type == TAG_DOUBLE:
        f.write(struct.pack(">d", payload))
    elif tag_type == TAG_BYTE_ARRAY:
        f.write(struct.pack(">i", len(payload)))
        f.write(payload)
    elif tag_type == TAG_STRING:
        raw = payload.encode("utf-8")
        f.write(struct.pack(">H", len(raw)))
        f.write(raw)
    elif tag_type == TAG_LIST:
        elem_type, items = payload
        f.write(struct.pack(">b", elem_type))
        f.write(struct.pack(">i", len(items)))
        for item in items:
            _write_payload(f, elem_type, item)
    elif tag_type == TAG_COMPOUND:
        for name, (child_type, child_payload) in payload.items():
            f.write(struct.pack(">b", child_type))
            raw = name.encode("utf-8")
            f.write(struct.pack(">H", len(raw)))
            f.write(raw)
            _write_payload(f, child_type, child_payload)
        f.write(struct.pack(">b", TAG_END))
    elif tag_type == TAG_INT_ARRAY:
        f.write(struct.pack(">i", len(payload)))
        for value in payload:
            f.write(struct.pack(">i", value))
    else:
        raise NbtError("tag desconhecida: %r" % (tag_type,))


def load(path):
    """Retorna (root_name, node) de um playerdata .dat gzip."""
    with open(path, "rb") as fh:
        raw = fh.read()
    import io
    gz = gzip.GzipFile(fileobj=io.BytesIO(raw))
    data = gz.read()
    gz.close()
    # parse from bytes
    i = [0]

    def rd(n):
        b = data[i[0]:i[0] + n]
        if len(b) != n:
            raise NbtError("fim inesperado do arquivo NBT")
        i[0] += n
        return b

    def name():
        ln = struct.unpack(">H", rd(2))[0]
        return rd(ln).decode("utf-8", "replace")

    def payload(t):
        if t == TAG_BYTE:
            return struct.unpack(">b", rd(1))[0]
        if t == TAG_SHORT:
            return struct.unpack(">h", rd(2))[0]
        if t == TAG_INT:
            return struct.unpack(">i", rd(4))[0]
        if t == TAG_LONG:
            return struct.unpack(">q", rd(8))[0]
        if t == TAG_FLOAT:
            return struct.unpack(">f", rd(4))[0]
        if t == TAG_DOUBLE:
            return struct.unpack(">d", rd(8))[0]
        if t == TAG_BYTE_ARRAY:
            return rd(struct.unpack(">i", rd(4))[0])
        if t == TAG_STRING:
            return rd(struct.unpack(">H", rd(2))[0]).decode("utf-8", "replace")
        if t == TAG_LIST:
            et = rd(1)[0]
            ln = struct.unpack(">i", rd(4))[0]
            return et, [payload(et) for _ in range(ln)]
        if t == TAG_COMPOUND:
            res = {}
            while True:
                ct = rd(1)[0]
                if ct == TAG_END:
                    return res
                kl = struct.unpack(">H", rd(2))[0]
                k = rd(kl).decode("utf-8", "replace")
                res[k] = (ct, payload(ct))
        if t == TAG_INT_ARRAY:
            ln = struct.unpack(">i", rd(4))[0]
            return [struct.unpack(">i", rd(4))[0] for _ in range(ln)]
        raise NbtError("tag desconhecida: %r" % (t,))

    root_type = rd(1)[0]
    if root_type != TAG_COMPOUND:
        raise NbtError("raiz nao e TAG_Compound: %r" % (root_type,))
    root_name_len = struct.unpack(">H", rd(2))[0]
    root_name = rd(root_name_len).decode("utf-8", "replace")
    root_payload = payload(root_type)
    return root_name, (root_type, root_payload)


def save(path, root_name, root_node):
    """Grava um playerdata .dat gzip (nao-atomico, compatibilidade)."""
    atomic_save(path, root_name, root_node)


def atomic_save(path, root_name, root_node):
    """Grava com arquivo temporario + fsync + os.replace (atomico no mesmo FS)."""
    root_type, root_payload = root_node
    directory = os.path.dirname(os.path.abspath(path)) or "."
    fd, tmp = tempfile.mkstemp(prefix=".nbt.", suffix=".tmp", dir=directory)
    try:
        with os.fdopen(fd, "wb") as raw:
            gz = gzip.GzipFile(filename="", mode="wb", fileobj=raw, mtime=0)
            gz.write(struct.pack(">b", root_type))
            rn = root_name.encode("utf-8")
            gz.write(struct.pack(">H", len(rn)))
            gz.write(rn)
            _write_payload_gz(gz, root_type, root_payload)
            gz.close()
            raw.flush()
            try:
                os.fsync(raw.fileno())
            except (OSError, AttributeError):
                pass
        os.replace(tmp, path)
        # fsync do diretorio
        try:
            dirfd = os.open(directory, os.O_RDONLY)
            try:
                os.fsync(dirfd)
            finally:
                os.close(dirfd)
        except (OSError, AttributeError):
            pass
    except Exception:
        try:
            os.unlink(tmp)
        except OSError:
            pass
        raise


def _write_payload_gz(gz, tag_type, payload):
    # escreve o payload NBT no stream gzip (mesmo formato binario)
    if tag_type == TAG_BYTE:
        gz.write(struct.pack(">b", payload))
    elif tag_type == TAG_SHORT:
        gz.write(struct.pack(">h", payload))
    elif tag_type == TAG_INT:
        gz.write(struct.pack(">i", payload))
    elif tag_type == TAG_LONG:
        gz.write(struct.pack(">q", payload))
    elif tag_type == TAG_FLOAT:
        gz.write(struct.pack(">f", payload))
    elif tag_type == TAG_DOUBLE:
        gz.write(struct.pack(">d", payload))
    elif tag_type == TAG_BYTE_ARRAY:
        gz.write(struct.pack(">i", len(payload)))
        gz.write(payload)
    elif tag_type == TAG_STRING:
        raw = payload.encode("utf-8")
        gz.write(struct.pack(">H", len(raw)))
        gz.write(raw)
    elif tag_type == TAG_LIST:
        elem_type, items = payload
        gz.write(struct.pack(">b", elem_type))
        gz.write(struct.pack(">i", len(items)))
        for item in items:
            _write_payload_gz(gz, elem_type, item)
    elif tag_type == TAG_COMPOUND:
        for name, (child_type, child_payload) in payload.items():
            gz.write(struct.pack(">b", child_type))
            raw = name.encode("utf-8")
            gz.write(struct.pack(">H", len(raw)))
            gz.write(raw)
            _write_payload_gz(gz, child_type, child_payload)
        gz.write(struct.pack(">b", TAG_END))
    elif tag_type == TAG_INT_ARRAY:
        gz.write(struct.pack(">i", len(payload)))
        for value in payload:
            gz.write(struct.pack(">i", value))
    else:
        raise NbtError("tag desconhecida: %r" % (tag_type,))


def player_persisted(root_node):
    """Retorna o dicionario ForgeData.PlayerPersisted, ou None."""
    _, root = root_node
    forge = root.get("ForgeData")
    if not forge or forge[0] != TAG_COMPOUND:
        return None
    persisted = forge[1].get("PlayerPersisted")
    if not persisted or persisted[0] != TAG_COMPOUND:
        return None
    return persisted[1]


def read_tp(persisted):
    """Le (authority, mirror) dos campos de TP, tolerando ausencia e tipo errado."""
    authority = None
    mirror = None
    node = persisted.get("jrmcTpL")
    if node and node[0] == TAG_LONG:
        authority = node[1]
    node = persisted.get("jrmcTpint")
    if node and node[0] == TAG_INT:
        mirror = node[1]
    return authority, mirror
