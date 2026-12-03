#!/usr/bin/env python3
"""Amostrador de uma etapa do teste de carga do BigTP.

Amostra a cada 15 s: TPS/MSPT por dimensao (`forge tps`), jogadores online (`list`),
RSS do processo do servidor. Gera carga a cada 30 s: ganho de TP (`jrmctp`) e
`spreadplayers` (teleporte + carga de chunks) em cada jogador.

Ao final, resume a janela no CSV e calcula GC/heap a partir do trecho novo do
log de GC (`-Xloggc`).

Uso:
    python loadtest_stage.py --tag stage1 --minutes 10 --players "VulgoFerd,Auditor2"
"""
import argparse
import csv
import ctypes
import ctypes.wintypes as wt
import datetime
import io
import os
import re
import subprocess
import sys
import time

from rcon import Rcon

SERVER_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..",
                          "AUDITORIA_DBC", "BigTP_Test_Server")
GC_LOG = os.path.normpath(os.path.join(SERVER_DIR, "logs", "gc-loadtest.log"))

TICK_RE = re.compile(
    r"Dim\s+(-?\d+)\s*(?:\(([^)]+)\))?\s*:\s*Mean tick time:\s*([\d.,]+)\s*ms\.\s*Mean TPS:\s*([\d.,]+)")
OVERALL_RE = re.compile(r"Overall\s*:\s*Mean tick time:\s*([\d.,]+)\s*ms\.\s*Mean TPS:\s*([\d.,]+)")


def _num(txt):
    """Converte '16,576' (locale pt-BR do servidor) ou '16.576' em float."""
    txt = txt.strip()
    if "," in txt and "." in txt:
        txt = txt.replace(".", "").replace(",", ".")
    else:
        txt = txt.replace(",", ".")
    return float(txt)


class PROCESS_MEMORY_COUNTERS(ctypes.Structure):
    _fields_ = [
        ("cb", wt.DWORD),
        ("PageFaultCount", wt.DWORD),
        ("PeakWorkingSetSize", ctypes.c_size_t),
        ("WorkingSetSize", ctypes.c_size_t),
        ("QuotaPeakPagedPoolUsage", ctypes.c_size_t),
        ("QuotaPagedPoolUsage", ctypes.c_size_t),
        ("QuotaPeakNonPagedPoolUsage", ctypes.c_size_t),
        ("QuotaNonPagedPoolUsage", ctypes.c_size_t),
        ("PagefileUsage", ctypes.c_size_t),
        ("PeakPagefileUsage", ctypes.c_size_t),
    ]


PROCESS_QUERY_INFORMATION = 0x0400
PROCESS_VM_READ = 0x0010


def server_pid():
    """PID do java do servidor: cmdline contem forge-1.7.10; maior working set."""
    out = subprocess.run(
        ["wmic", "process", "where", "name='java.exe'", "get",
         "ProcessId,WorkingSetSize,CommandLine", "/format:csv"],
        capture_output=True, text=True, timeout=90).stdout
    best = None
    for row in csv.reader(io.StringIO(out)):
        if len(row) < 4 or "forge-1.7.10" not in ",".join(row):
            continue
        try:
            ws, pid = int(row[-1]), int(row[-2])
        except ValueError:
            continue
        if best is None or ws > best[0]:
            best = (ws, pid)
    return best[1] if best else None


def rss_mb(pid):
    if not pid:
        return None
    k32 = ctypes.windll.kernel32
    handle = k32.OpenProcess(PROCESS_QUERY_INFORMATION | PROCESS_VM_READ, False, pid)
    if not handle:
        return None
    try:
        counters = PROCESS_MEMORY_COUNTERS()
        counters.cb = ctypes.sizeof(counters)
        if not ctypes.windll.psapi.GetProcessMemoryInfo(
                handle, ctypes.byref(counters), counters.cb):
            return None
        return round(counters.WorkingSetSize / 1048576.0, 1)
    finally:
        k32.CloseHandle(handle)


def parse_tps(body):
    dims = {}
    for dim, name, mspt, tps in TICK_RE.findall(body):
        dims[int(dim)] = {"name": (name or "dim %s" % dim).strip(),
                          "mspt": _num(mspt), "tps": _num(tps)}
    m = OVERALL_RE.search(body)
    if m:
        dims["overall"] = {"name": "Overall", "mspt": _num(m.group(1)), "tps": _num(m.group(2))}
    return dims


ONLINE_RE = re.compile(r"There are (\d+)/\d+ players online")


def players_online(body):
    m = ONLINE_RE.search(body)
    return int(m.group(1)) if m else None


def gc_window(start_offset):
    """Conta YGC/FGC/pausas no trecho do log de GC a partir de start_offset."""
    stats = {"young": 0, "full": 0, "pauses": 0, "pause_total_s": 0.0,
             "pause_max_s": 0.0, "heap_after_max_mb": 0.0, "bytes": 0}
    try:
        with io.open(GC_LOG, "rb") as f:
            f.seek(start_offset)
            data = f.read()
    except (OSError, ValueError):
        return stats
    text = data.decode("utf-8", "replace")
    stats["bytes"] = len(data)
    for line in text.splitlines():
        if "[Full GC" in line:
            stats["full"] += 1
        elif re.search(r":\s*\[GC ", line):
            stats["young"] += 1
        m = re.search(r"Total time for which application threads were stopped:\s*([\d.]+)", line)
        if m:
            paused = float(m.group(1))
            stats["pauses"] += 1
            stats["pause_total_s"] += paused
            stats["pause_max_s"] = max(stats["pause_max_s"], paused)
        for heap in re.findall(r"->\s*(\d+)K\((\d+)K\)", line):
            stats["heap_after_max_mb"] = max(stats["heap_after_max_mb"], int(heap[0]) / 1024.0)
    return stats


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tag", required=True)
    ap.add_argument("--minutes", type=float, required=True)
    ap.add_argument("--players", required=True)
    ap.add_argument("--interval", type=float, default=15.0)
    ap.add_argument("--out", default=None)
    args = ap.parse_args()

    names = [p.strip() for p in args.players.split(",") if p.strip()]
    out = args.out or os.path.normpath(os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "..", "..", "BIGTP_REBUILD", "logs",
        "loadtest-%s.csv" % args.tag))
    os.makedirs(os.path.dirname(out), exist_ok=True)

    start_offset = os.path.getsize(GC_LOG) if os.path.exists(GC_LOG) else 0
    pid = server_pid()
    rc = Rcon()
    rows = []
    t_start = time.time()
    t_end = t_start + args.minutes * 60
    next_load = 0.0
    idx = 0
    print("etapa=%s pid=%s duracao=%.0fmin jogadores=%s" % (args.tag, pid, args.minutes, names), flush=True)

    while time.time() < t_end:
        now = time.time()
        elapsed = now - t_start
        tps_body = rc.cmd("forge tps")
        dims = parse_tps(tps_body)
        online = players_online(rc.cmd("list"))
        mem = rss_mb(pid)
        over = dims.get(0, {})
        worst_mspt = max([d["mspt"] for d in dims.values()], default=None)
        worst_tps = min([d["tps"] for d in dims.values()], default=None)
        row = {
            "hora": datetime.datetime.now().strftime("%Y-%m-%dT%H:%M:%S"),
            "t_rel_s": round(elapsed, 1),
            "online": online,
            "overworld_mspt": over.get("mspt"),
            "overworld_tps": over.get("tps"),
            "worst_mspt": worst_mspt,
            "worst_tps": worst_tps,
            "rss_mb": mem,
            "dims": ";".join("%s:%s/%s" % (k, v["mspt"], v["tps"])
                              for k, v in sorted(dims.items(), key=lambda kv: str(kv[0]))),
        }
        rows.append(row)
        print("[%6.1fs] online=%s ow=%.2fms/%.2ftps rss=%sMB dims=%s" % (
            elapsed, online, over.get("mspt", -1), over.get("tps", -1), mem, row["dims"]), flush=True)

        if elapsed >= next_load:
            for p in names:
                rc.cmd("jrmctp 1000000 %s" % p)
            idx += 1
            next_load = elapsed + 30.0

        sleep = args.interval - (time.time() - now)
        if sleep > 0:
            time.sleep(sleep)

    gc = gc_window(start_offset)

    def stat(key):
        vals = [r[key] for r in rows if r[key] is not None]
        return (round(min(vals), 3), round(sum(vals) / len(vals), 3), round(max(vals), 3)) if vals else None

    summary = {
        "tag": args.tag,
        "amostras": len(rows),
        "duracao_min": round((time.time() - t_start) / 60.0, 1),
        "online_min_max": (min([r["online"] for r in rows if r["online"] is not None], default=None),
                           max([r["online"] for r in rows if r["online"] is not None], default=None)),
        "overworld_mspt_min_avg_max": stat("overworld_mspt"),
        "overworld_tps_min_avg_max": stat("overworld_tps"),
        "worst_mspt_max": stat("worst_mspt")[2] if stat("worst_mspt") else None,
        "worst_tps_min": stat("worst_tps")[0] if stat("worst_tps") else None,
        "rss_mb_min_avg_max": stat("rss_mb"),
        "gc": gc,
        "load_ciclos": idx,
    }
    print("RESUMO " + repr(summary), flush=True)

    with io.open(out, "w", encoding="utf-8", newline="") as f:
        w = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        w.writeheader()
        w.writerows(rows)
    print("CSV %s (%d linhas)" % (out, len(rows)), flush=True)
    rc.close()


if __name__ == "__main__":
    sys.exit(main())
