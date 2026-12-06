"""Prepara um mundo BigTP para rodar com a build stock (rollback).

O que a build stock faz com o TP:
  * le e escreve apenas `jrmcTpint` (TAG_Int), que no BigTP fica saturado em
    2.147.483.647;
  * nunca toca em `jrmcTpL` (TAG_Long), a autoridade do BigTP.

Consequencia: voltar para a build stock nao apaga `jrmcTpL`, mas o saldo acima de
2^31 deixa de existir na pratica (o jogo ve o espelho) e qualquer ganho/gasto feito
durante a janela stock e ignorado quando o BigTP volta, porque ele le a autoridade
antiga. Este script evita essa divergencia:

  * guarda o valor original em `bigtp_rollback_backup/` (copias + ledger.json);
  * zera o excesso acima de 2^31, gravando `jrmcTpint = min(saldo, 2^31-1)`;
  * remove `jrmcTpL` (e `jrmcTplong`, que tem precedencia na migracao) para que o
    BigTP, ao voltar, migre a partir do espelho e preserve o que o jogador fez na
    janela stock.

Depois do rollback, o excesso guardado volta com `rollback_restore.py`, antes de
qualquer jogador entrar.

Uso:
    python BIGTP_REBUILD/tools/rollback_prepare.py --world AUDITORIA_DBC/ROLLBACK_TEST_Server [--dry-run]
"""

import argparse
import json
import os
import shutil
import sys
import datetime

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_nbt as nbt

BACKUP_DIRNAME = "bigtp_rollback_backup"
LEDGER_NAME = "ledger.json"


def playerdata_dir(world_arg):
    if os.path.isdir(os.path.join(world_arg, "playerdata")):
        return os.path.abspath(os.path.join(world_arg, "playerdata"))
    candidate = os.path.join(world_arg, "world", "playerdata")
    if os.path.isdir(candidate):
        return os.path.abspath(candidate)
    raise SystemExit("nao encontrei playerdata/ em %s" % world_arg)


def backup_root(world_arg):
    if os.path.basename(os.path.abspath(world_arg)) == "world":
        return os.path.join(os.path.dirname(os.path.abspath(world_arg)), BACKUP_DIRNAME)
    return os.path.join(os.path.abspath(world_arg), BACKUP_DIRNAME)


def load_ledger(path):
    if os.path.isfile(path):
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    return {"files": {}}


def save_ledger(path, ledger):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(ledger, f, indent=2, sort_keys=True)
        f.write("\n")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--world", required=True, help="diretorio do servidor ou do mundo")
    parser.add_argument("--dry-run", action="store_true", help="mostra o que faria, sem gravar")
    args = parser.parse_args()

    data_dir = playerdata_dir(args.world)
    backup_dir = backup_root(args.world)
    ledger_path = os.path.join(backup_dir, LEDGER_NAME)
    ledger = load_ledger(ledger_path)

    if not args.dry_run:
        os.makedirs(backup_dir, exist_ok=True)

    changed = 0
    for name in sorted(os.listdir(data_dir)):
        if not name.endswith(".dat"):
            continue
        path = os.path.join(data_dir, name)
        root_name, root_node = nbt.load(path)
        persisted = nbt.player_persisted(root_node)
        if persisted is None:
            print("skip  %-40s sem ForgeData/PlayerPersisted" % name)
            continue

        authority, mirror = nbt.read_tp(persisted)
        balance = authority if authority is not None else (mirror or 0)
        excess = max(0, balance - nbt.INT_MAX)
        new_mirror = min(balance, nbt.INT_MAX)
        already = name in ledger["files"]

        if already and not args.dry_run:
            entry = ledger["files"][name]
            if entry.get("prepared") and authority is None and mirror == entry.get("mirror_after"):
                print("keep  %-40s ja preparado (mirror=%d, excesso=%d)"
                      % (name, mirror, entry.get("excess", 0)))
                continue

        if not args.dry_run:
            if not already:
                shutil.copy2(path, os.path.join(backup_dir, name))
            ledger["files"][name] = {
                "authority_before": authority,
                "mirror_before": mirror,
                "mirror_after": new_mirror,
                "excess": excess,
                "prepared": True,
                "prepared_at": datetime.datetime.now().isoformat(timespec="seconds"),
            }

        persisted["jrmcTpint"] = (nbt.TAG_INT, new_mirror)
        persisted.pop("jrmcTpL", None)
        persisted.pop("jrmcTplong", None)
        if not args.dry_run:
            nbt.save(path, root_name, root_node)
            save_ledger(ledger_path, ledger)
        changed += 1
        print("prep  %-40s saldo=%d -> espelho=%d, excesso guardado=%d, autoridade removida"
              % (name, balance, new_mirror, excess))

    print("\n%d arquivo(s) preparado(s) | backup em %s" % (changed, backup_dir))
    if args.dry_run:
        print("(dry-run: nada foi gravado)")


if __name__ == "__main__":
    main()
