"""Orquestracao de ciclo de vida (downgrade/upgrade) com guardas.

Subcomandos:
  prepare-downgrade  -> roda verify; se ok, prepare (atomico) antes do downgrade
  restore-upgrade    -> roda verify; se ok, restore (atomico) antes do upgrade

Uso:
    python BIGTP_REBUILD/tools/rollback_lifecycle.py prepare-downgrade --world <srv>
    python BIGTP_REBUILD/tools/rollback_lifecycle.py restore-upgrade --world <srv>
"""
import argparse
import os
import subprocess
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import bigtp_journal as jn


def _run(script, world, extra=None):
    cmd = [sys.executable, os.path.join(os.path.dirname(__file__), script),
           "--world", world]
    if extra:
        cmd += extra
    return subprocess.run(cmd)


def cmd_prepare(args):
    ok, issues = jn.verify_world(args.world)
    if not ok:
        print("VERIFY FALHOU; abortando prepare:")
        for i in issues:
            print("  - " + i)
        return 1
    r = _run("rollback_prepare.py", args.world, ["--atomic"] + (["--diff"] if args.diff else []))
    return r.returncode


def cmd_restore(args):
    ok, issues = jn.verify_world(args.world)
    if not ok:
        print("VERIFY FALHOU; abortando restore:")
        for i in issues:
            print("  - " + i)
        return 1
    r = _run("rollback_restore.py", args.world, ["--atomic"] + (["--diff"] if args.diff else []))
    return r.returncode


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="cmd", required=True)
    p1 = sub.add_parser("prepare-downgrade")
    p1.add_argument("--world", required=True)
    p1.add_argument("--diff", action="store_true")
    p1.set_defaults(func=cmd_prepare)
    p2 = sub.add_parser("restore-upgrade")
    p2.add_argument("--world", required=True)
    p2.add_argument("--diff", action="store_true")
    p2.set_defaults(func=cmd_restore)
    args = parser.parse_args()
    sys.exit(args.func(args))


if __name__ == "__main__":
    main()
