#!/usr/bin/env bash
# Verifica JARs duplicados nas pastas mods/ do projeto.
#
# Duplicata quebra o FML 1.7.10 (DuplicateModsFoundException). Três critérios:
#   1) mesmo nome de arquivo (case-insensitive)
#   2) mesmo SHA-256 (cópia byte a byte)
#   3) mesmo mod id em mcmod.info (mesmo mod com nome de arquivo diferente -> também quebra)
#
# Uso: bash BIGTP_REBUILD/tools/check_mods_duplicados.sh [raiz]
# Saída: um bloco por pasta mods/; código de saída 1 se houver duplicata.

set -u

ROOT="${1:-$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)}"
cd "$ROOT" || exit 2

fail=0
dirs=0

for dir in $(find . -maxdepth 4 -type d -name mods \
      -not -path "*/.git/*" -not -path "*mods_backup*" -not -path "*_backup*" \
      -not -path "*/node_modules/*" 2>/dev/null | sort); do
  dirs=$((dirs + 1))
  # O FML 1.7.10 varre a pasta mods/ recursivamente, então subpastas também entram na checagem.
  jars=$(find "$dir" -type f -iname "*.jar" 2>/dev/null | sort)
  if [ -z "$jars" ]; then
    echo "[ok]   $dir: sem JARs"
    continue
  fi

  problems=""

  # 1) nome duplicado (ignora maiúsculas/minúsculas)
  dupnames=$(find "$dir" -type f -iname "*.jar" -printf "%f\n" 2>/dev/null \
             | tr '[:upper:]' '[:lower:]' | sort | uniq -d)
  if [ -n "$dupnames" ]; then
    while IFS= read -r n; do
      [ -z "$n" ] && continue
      problems="${problems}  nome repetido: $(find "$dir" -type f -iname "$n" -printf "%p " 2>/dev/null)\n"
    done <<< "$dupnames"
  fi

  # 2) hash duplicado
  duphashes=$(sha256sum $jars 2>/dev/null | awk '{print $1}' | sort | uniq -d)
  if [ -n "$duphashes" ]; then
    while IFS= read -r h; do
      [ -z "$h" ] && continue
      files=$(sha256sum $jars 2>/dev/null | awk -v h="$h" '$1==h {print $2}' | tr '\n' ' ')
      problems="${problems}  hash repetido ($h): $files\n"
    done <<< "$duphashes"
  fi

  # 3) mod id duplicado (mcmod.info)
  declare -A seen=()
  while IFS= read -r jar; do
    [ -z "$jar" ] && continue
    id=$(unzip -p "$jar" mcmod.info 2>/dev/null \
         | grep -m1 '"modid"' | sed 's/.*"modid"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/')
    [ -z "$id" ] && continue
    if [ -n "${seen[$id]:-}" ]; then
      problems="${problems}  mod id repetido '$id': $(basename "${seen[$id]}") + $(basename "$jar")\n"
    else
      seen[$id]="$jar"
    fi
  done <<< "$jars"
  unset seen

  count=$(printf "%s\n" "$jars" | grep -c .)
  if [ -n "$problems" ]; then
    echo "[FALHA] $dir ($count JARs)"
    printf "%b" "$problems"
    fail=1
  else
    echo "[ok]   $dir ($count JARs, sem duplicata)"
  fi
done

echo "---"
if [ "$fail" -ne 0 ]; then
  echo "DUPLICATAS ENCONTRADAS: remova o JAR repetido antes de subir cliente/servidor."
  exit 1
fi
echo "OK: $dirs pasta(s) mods/ verificada(s), nenhuma duplicata."
