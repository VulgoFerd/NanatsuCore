"""Exporta o diretorio de backup para um caminho externo com manifesto de hashes.

Uso:
    python BIGTP_REBUILD/tools/rollback_export.py --world <servidor> --dest <caminho>
"""
import argparse
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_journal as jn


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True)
    parser.add_argument("--dest", required=True)
    args = parser.parse_args()
    manifest = jn.export_backup(args.world, args.dest)
    print("Exportado para %s (%d arquivos)" % (args.dest, len(manifest["files"])))
    return 0


if __name__ == "__main__":
    sys.exit(main())
