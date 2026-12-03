#!/usr/bin/env python3
"""Verifica se os caminhos de JAR citados nos relatórios ainda existem.

Regras:
- Ignora listas de mods de crash-reports/ (FML lista nomes, não caminhos) e diretórios de log cru.
- Nome solto (sem diretório) conta como OK se algum JAR com esse nome existe no projeto.
- Caminho com diretório é resolvido relativo à raiz do projeto e relativo ao arquivo citante.
  Se não existir nos dois, mas o nome base existir em outro lugar, é marcado como
  "relativo a outro diretório" (não é JAR inexistente).
- Só entra como INEXISTENTE quando nenhum arquivo com esse nome existe no projeto.

Uso: python BIGTP_REBUILD/tools/check_jar_refs.py [raiz] [--only arquivo.md ...]
Código de saída 1 apenas se houver nome de JAR que não existe em lugar nenhum.
"""

import os
import re
import sys

args = [a for a in sys.argv[1:]]
only = []
if "--only" in args:
    idx = args.index("--only")
    only = [a.replace("\\", "/") for a in args[idx + 1:]]
    args = args[:idx]
root = args[0] if args else os.path.abspath(
    os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))
os.chdir(root)

SKIP_DIRS = {".git", "graphify-out", "asm", "crash-reports", "node_modules"}
REF = re.compile(r"[A-Za-z0-9_+.\-/\\]+\.jar")

jars = {}
for dirpath, dirnames, filenames in os.walk("."):
    dirnames[:] = [d for d in dirnames if d not in {".git", "graphify-out", "node_modules"}]
    for fn in filenames:
        if fn.lower().endswith(".jar"):
            jars.setdefault(fn, []).append(
                os.path.join(dirpath, fn).replace("\\", "/").lstrip("./"))

dead = {}
moved = {}
total = 0

wildcards = 0
for dirpath, dirnames, filenames in os.walk("."):
    dirnames[:] = [d for d in dirnames if d not in SKIP_DIRS]
    for fn in filenames:
        if not fn.endswith((".md", ".txt")):
            continue
        citing = os.path.join(dirpath, fn).replace("\\", "/").lstrip("./")
        if only and citing not in only:
            continue
        citing = os.path.join(dirpath, fn)
        try:
            with open(citing, encoding="utf-8", errors="replace") as fh:
                text = fh.read()
        except OSError:
            continue
        for match in REF.finditer(text):
            ref = match.group(0).replace("\\", "/")
            total += 1
            before = text[match.start() - 1] if match.start() > 0 else ""
            if before == "*" or ref.startswith(("-", "http", "www.")):
                wildcards += 1
                continue
            base = ref.rsplit("/", 1)[-1]
            if "/" not in ref:
                if base not in jars:
                    dead.setdefault(base, set()).add(citing.replace("\\", "/").lstrip("./"))
                continue
            if ref.startswith("/Users/"):
                ref = "C:" + ref
            ok = os.path.exists(ref) or os.path.exists(os.path.join(dirpath, ref))
            if ok:
                continue
            if base in jars:
                moved.setdefault(ref, set()).add(citing.replace("\\", "/").lstrip("./"))
            else:
                dead.setdefault(base, set()).add(citing.replace("\\", "/").lstrip("./"))

print("referencias de JAR citadas: %d (curingas ignorados: %d)" % (total, wildcards))
print("caminhos relativos a outro diretorio (JAR existe em outro lugar): %d" % len(moved))
if dead:
    print("JARs citados que nao existem em lugar nenhum: %d" % len(dead))
    for base in sorted(dead):
        print("  %s" % base)
        for where in sorted(dead[base])[:3]:
            print("      em %s" % where)
    sys.exit(1)
print("OK: nenhuma citacao aponta para JAR que nao existe no projeto.")
sys.exit(0)
