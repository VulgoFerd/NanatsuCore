"""Devolve o excesso de TP guardado pelo rollback_prepare.py.

Rode este script **depois** de reinstalar os tres JARs do BigTP e **antes** de
qualquer jogador entrar: a primeira leitura do BigTP migra o espelho para a
autoridade, e o excesso precisa estar somado antes disso.

Regra: autoridade = (autoridade atual, se existir, senao o espelho) + excesso
gravado no ledger. E idempotente: a entrada do ledger e marcada como restaurada e
nunca e aplicada duas vezes.

Uso:
    python BIGTP_REBUILD/tools/rollback_restore.py --world AUDITORIA_DBC/ROLLBACK_TEST_Server [--dry-run]
"""

import argparse
import datetime
import json
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_nbt as nbt
from rollback_prepare import BACKUP_DIRNAME, LEDGER_NAME, backup_root, playerdata_dir


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True, help="diretorio do servidor ou do mundo")
    parser.add_argument("--dry-run", action="store_true", help="mostra o que faria, sem gravar")
    args = parser.parse_args()

    data_dir = playerdata_dir(args.world)
    backup_dir = backup_root(args.world)
    ledger_path = os.path.join(backup_dir, LEDGER_NAME)
    if not os.path.isfile(ledger_path):
        raise SystemExit("ledger nao encontrado em %s (rode rollback_prepare.py antes)" % ledger_path)
    with open(ledger_path, "r", encoding="utf-8") as f:
        ledger = json.load(f)

    restored = 0
    for name, entry in sorted(ledger.get("files", {}).items()):
        path = os.path.join(data_dir, name)
        if not os.path.isfile(path):
            print("skip  %-40s playerdata ausente" % name)
            continue
        if entry.get("restored"):
            print("keep  %-40s ja restaurado em %s" % (name, entry.get("restored_at")))
            continue

        excess = int(entry.get("excess") or 0)
        root_name, root_node = nbt.load(path)
        persisted = nbt.player_persisted(root_node)
        if persisted is None:
            print("skip  %-40s sem ForgeData/PlayerPersisted" % name)
            continue

        authority, mirror = nbt.read_tp(persisted)
        current = authority if authority is not None else (mirror or 0)
        if excess == 0:
            print("keep  %-40s sem excesso (saldo %d)" % (name, current))
            entry["restored"] = True
            entry["restored_at"] = datetime.datetime.now().isoformat(timespec="seconds")
            continue

        new_balance = current + excess
        if new_balance > nbt.LONG_MAX:
            new_balance = nbt.LONG_MAX
        persisted["jrmcTpL"] = (nbt.TAG_LONG, new_balance)
        persisted["jrmcTpint"] = (nbt.TAG_INT, min(new_balance, nbt.INT_MAX))
        if not args.dry_run:
            nbt.save(path, root_name, root_node)
            entry["restored"] = True
            entry["restored_at"] = datetime.datetime.now().isoformat(timespec="seconds")
            entry["balance_after"] = new_balance
            with open(ledger_path, "w", encoding="utf-8") as f:
                json.dump(ledger, f, indent=2, sort_keys=True)
                f.write("\n")
        restored += 1
        print("restore %-38s %d + %d = %d" % (name, current, excess, new_balance))

    print("\n%d arquivo(s) restaurado(s)" % restored)
    if args.dry_run:
        print("(dry-run: nada foi gravado)")


if __name__ == "__main__":
    main()
