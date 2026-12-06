"""Explica uma transacao (journal) em texto legivel (somente leitura).

Uso:
    python BIGTP_REBUILD/tools/rollback_explain.py --world <servidor> --txid <txid>
"""
import argparse
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_journal as jn


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True)
    parser.add_argument("--txid", required=True)
    args = parser.parse_args()
    print(jn.explain_tx(args.world, args.txid))
    return 0


if __name__ == "__main__":
    sys.exit(main())
