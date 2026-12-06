"""Resumo do estado de rollback de um mundo (somente leitura).

Uso:
    python BIGTP_REBUILD/tools/rollback_status.py --world <servidor>
"""
import argparse
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_journal as jn


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True)
    parser.add_argument("--json", action="store_true", help="saida em JSON")
    args = parser.parse_args()
    st = jn.status_world(args.world)
    if args.json:
        print(json.dumps(st, indent=2, sort_keys=True))
        return 0
    print("Mundo: %s" % st["world"])
    print("Backup: %s" % st["backup_root"])
    print("Ledger: %s" % ("sim" if st["ledger_exists"] else "nao"))
    print("Lock: %s" % ("presente" if st["lock_exists"] else "ausente"))
    print("Journals: %d (pendentes: %d)" % (st["journals_total"], st["journals_pending"]))
    print("Contagens: %s" % st["counts"])
    if st["suspect_files"]:
        print("SUSPECT: %s" % ", ".join(st["suspect_files"]))
    for f in st["files"]:
        print("  %-40s %s%s%s" % (f["name"], f["state"],
              " [prepared]" if f["prepared"] else "",
              " [restored]" if f["restored"] else ""))
    return 0


if __name__ == "__main__":
    sys.exit(main())
