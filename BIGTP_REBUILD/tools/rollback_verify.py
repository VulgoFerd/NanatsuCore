"""Auditoria somente leitura do estado de rollback de um mundo.

Uso:
    python BIGTP_REBUILD/tools/rollback_verify.py --world <servidor>
Retorna exit code 0 se tudo ok, 1 se houver problemas.
"""
import argparse
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_journal as jn


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True)
    args = parser.parse_args()
    ok, issues = jn.verify_world(args.world)
    if ok:
        print("OK: nenhum problema encontrado em %s" % args.world)
        return 0
    print("PROBLEMAS em %s:" % args.world)
    for i in issues:
        print("  - " + i)
    return 1


if __name__ == "__main__":
    sys.exit(main())
