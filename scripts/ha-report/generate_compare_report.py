#!/usr/bin/env python3
"""Aggregate multiple single-experiment habench reports into a compare table + HTML.

Reads previously generated report directories (report.md + optional tps_series.json / *.png).
Does not re-run load or re-fetch live experiments (thin aggregator).

Examples:
  python3 generate_compare_report.py \\
    --inputs generated/reports/sysbench-mysql-...,generated/reports/sysbench-postgresql-... \\
    -o generated/reports/compare-sysbench-stress/

  python3 generate_compare_report.py \\
    --inputs path/a,path/b --labels MySQL,PostgreSQL --overlay \\
    -o generated/reports/compare-out/
"""

from __future__ import annotations

import argparse
import base64
import html
import json
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

TZ_LOCAL = timezone(timedelta(hours=8))

try:
    from evidence_export import (
        load_json_file,
        parse_run_id_datetime,
        rebuild_evidence_from_report_dir,
    )
except ImportError:
    _ev_dir = Path(__file__).resolve().parent
    if str(_ev_dir) not in sys.path:
        sys.path.insert(0, str(_ev_dir))
    from evidence_export import (
        load_json_file,
        parse_run_id_datetime,
        rebuild_evidence_from_report_dir,
    )


def resolve_report_test_time(dir_path: Path, text: str, exp_id: str) -> str:
    """Prefer report.md 测试时间 / evidence, else run_id timestamp."""
    meta = md_meta(text, "测试时间")
    if meta and meta not in ("—", "-", "N/A"):
        return meta.split("~", 1)[0].strip()
    ev = load_json_file(dir_path / "evidence.json") or {}
    for key in ("test_time_display", "test_started_at"):
        val = str(ev.get(key) or "").strip()
        if val and val not in ("—", "-", "N/A"):
            return val.split("~", 1)[0].strip()
    dt = parse_run_id_datetime(exp_id) or parse_run_id_datetime(dir_path.name)
    if dt is not None:
        return dt.strftime("%Y-%m-%d %H:%M:%S %z")
    return "—"


def parse_inputs(raw: str) -> List[Path]:
    parts = [p.strip() for p in (raw or "").split(",") if p.strip()]
    if not parts:
        raise SystemExit("--inputs requires at least one report directory")
    out: List[Path] = []
    for p in parts:
        path = Path(p).expanduser().resolve()
        if not path.is_dir():
            raise SystemExit(f"not a directory: {path}")
        out.append(path)
    return out


def parse_labels(raw: Optional[str], n: int, dirs: List[Path]) -> List[str]:
    if raw:
        labels = [x.strip() for x in raw.split(",")]
        if len(labels) != n:
            raise SystemExit(f"--labels count ({len(labels)}) must match --inputs ({n})")
        return labels
    return [d.name for d in dirs]


def md_cell(text: str, key: str) -> Optional[str]:
    # | key | value |
    pat = re.compile(
        r"^\|\s*" + re.escape(key) + r"\s*\|\s*(.*?)\s*\|\s*$",
        re.MULTILINE,
    )
    m = pat.search(text)
    return m.group(1).strip() if m else None


def md_meta(text: str, label: str) -> Optional[str]:
    # - **实验 ID**：`foo`  or - **结论**：**通过**
    pat = re.compile(
        r"^\-\s*\*\*" + re.escape(label) + r"\*\*[：:]\s*(.+?)\s*$",
        re.MULTILINE,
    )
    m = pat.search(text)
    if not m:
        return None
    v = m.group(1).strip()
    v = re.sub(r"^\*\*(.+)\*\*$", r"\1", v)
    v = re.sub(r"^`(.+)`$", r"\1", v)
    return v


def parse_window_tps(cell: Optional[str]) -> Dict[str, Optional[float]]:
    """Parse 'avg=372.3 min=322.9 max=399.9 (n=171)'."""
    out: Dict[str, Optional[float]] = {"avg": None, "min": None, "max": None, "n": None}
    if not cell:
        return out
    for k in ("avg", "min", "max", "n"):
        m = re.search(rf"{k}=([0-9.]+)", cell)
        if m:
            out[k] = float(m.group(1))
    return out


def to_float(raw: Optional[str]) -> Optional[float]:
    if raw is None or raw in ("—", "-", ""):
        return None
    if isinstance(raw, (int, float)):
        return float(raw)
    m = re.search(r"([0-9]+(?:\.[0-9]+)?)", str(raw).replace(",", ""))
    return float(m.group(1)) if m else None


def normalize_init_duration(cell: str) -> str:
    """Correct mislabeled skip-prepare PREPARING times copied from older single reports.

    Older generators labeled YAML prepareSchema=true as 「含建表/灌数」 even when
    runtime skipped because schema already existed (PREPARING = ms–seconds).
    """
    text = (cell or "").strip()
    if not text or text == "—" or "含建表/灌数" not in text:
        return text if text else "—"
    if "跳过灌数" in text:
        return text
    m = re.match(
        r"^([0-9]+(?:\.[0-9]+)?)\s*(ms|s|min|h)\b",
        text,
        re.IGNORECASE,
    )
    if not m:
        return text
    val = float(m.group(1))
    unit = m.group(2).lower()
    if unit == "ms":
        ms = val
    elif unit == "s":
        ms = val * 1000.0
    elif unit == "min":
        ms = val * 60_000.0
    else:
        ms = val * 3_600_000.0
    # Real TPC-C warehouse load is minutes+; sub-5s 「含建表/灌数」 is almost always a skip.
    if ms < 5_000:
        base = text.split("（", 1)[0].strip()
        return f"{base}（跳过灌数，仅检查已有 schema）"
    return text


def load_driver_sql(dir_path: Path, text: str) -> Dict[str, Any]:
    """Load SQL ops/latency stats from driver_sql.json or report.md tables."""
    out: Dict[str, Any] = {
        "ops_avg": None,
        "ops_max": None,
        "select_avg": None,
        "insert_avg": None,
        "update_avg": None,
        "delete_avg": None,
        "lat_max_avg": None,
        "lat_max_peak": None,
        "has_sql": False,
    }
    jpath = dir_path / "driver_sql.json"
    if jpath.is_file():
        try:
            raw = json.loads(jpath.read_text(encoding="utf-8"))
            stats = raw.get("stats") if isinstance(raw, dict) else None
            if isinstance(stats, dict):
                def avg_max(key: str) -> Tuple[Optional[float], Optional[float]]:
                    st = stats.get(key) or {}
                    if not isinstance(st, dict):
                        return None, None
                    a = st.get("avg")
                    m = st.get("max")
                    return (
                        float(a) if a is not None else None,
                        float(m) if m is not None else None,
                    )

                out["ops_avg"], out["ops_max"] = avg_max("ops_total")
                out["select_avg"], _ = avg_max("select")
                out["insert_avg"], _ = avg_max("insert")
                out["update_avg"], _ = avg_max("update")
                out["delete_avg"], _ = avg_max("delete")
                out["lat_max_avg"], out["lat_max_peak"] = avg_max("latency_max")
                out["has_sql"] = any(
                    out[k] is not None
                    for k in (
                        "ops_avg",
                        "select_avg",
                        "insert_avg",
                        "update_avg",
                        "delete_avg",
                        "lat_max_avg",
                    )
                )
                if out["has_sql"]:
                    return out
        except (OSError, TypeError, ValueError, json.JSONDecodeError) as e:
            print(f"warn: bad driver_sql.json in {dir_path}: {e}", file=sys.stderr)

    # Fallback: parse markdown tables (平均 | 峰值 | 最低)
    def md_avg_peak(key: str) -> Tuple[Optional[float], Optional[float]]:
        pat = re.compile(
            r"^\|\s*" + re.escape(key) + r"\s*\|\s*([^\|]+)\|\s*([^\|]+)\|",
            re.MULTILINE,
        )
        m = pat.search(text)
        if not m:
            return None, None
        return to_float(m.group(1)), to_float(m.group(2))

    out["ops_avg"], out["ops_max"] = md_avg_peak("SQL ops / s（合计）")
    out["select_avg"], _ = md_avg_peak("SELECT ops / s")
    out["insert_avg"], _ = md_avg_peak("INSERT ops / s")
    out["update_avg"], _ = md_avg_peak("UPDATE ops / s")
    out["delete_avg"], _ = md_avg_peak("DELETE ops / s")
    out["lat_max_avg"], out["lat_max_peak"] = md_avg_peak("客户端延迟 SQL Max (ms)")
    out["has_sql"] = any(
        out[k] is not None
        for k in (
            "ops_avg",
            "select_avg",
            "insert_avg",
            "update_avg",
            "delete_avg",
            "lat_max_avg",
        )
    )
    return out


def human_bytes(n: Any) -> str:
    try:
        v = float(n)
    except (TypeError, ValueError):
        return "—"
    sign = "-" if v < 0 else ""
    v = abs(v)
    units = ["B", "KB", "MB", "GB", "TB"]
    i = 0
    while v >= 1024 and i < len(units) - 1:
        v /= 1024.0
        i += 1
    if i == 0:
        return f"{sign}{int(v)} {units[i]}"
    return f"{sign}{v:.2f} {units[i]}"


def load_datadir(dir_path: Path) -> Dict[str, Any]:
    """Load directory growth / write-IO from datadir_size.json."""
    out: Dict[str, Any] = {
        "before": None,
        "after": None,
        "growth": None,
        "write_io": None,
        "ratio": None,
        "pure_insert": False,
        "nodes": 0,
        "data_paths": [],
        "path_invalid": False,
        "path_inflated": False,
        "path_inflated_reason": "",
        "note": "",
    }
    path = dir_path / "datadir_size.json"
    if not path.is_file():
        return out
    try:
        raw = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as e:
        print(f"warn: bad datadir_size.json in {dir_path}: {e}", file=sys.stderr)
        return out
    if not isinstance(raw, dict):
        return out
    for key, src in (
        ("before", "cluster_bytes_before"),
        ("after", "cluster_bytes_after"),
        ("growth", "growth_bytes"),
        ("write_io", "disk_write_bytes_total"),
    ):
        try:
            if raw.get(src) is not None:
                out[key] = float(raw.get(src))
        except (TypeError, ValueError):
            pass
    try:
        if raw.get("compression_ratio") is not None:
            out["ratio"] = float(raw.get("compression_ratio"))
    except (TypeError, ValueError):
        pass
    out["pure_insert"] = bool(raw.get("pure_insert"))
    nodes = raw.get("nodes") or []
    out["nodes"] = len(nodes) if isinstance(nodes, list) else 0
    paths = raw.get("data_paths") or []
    if isinstance(paths, list):
        out["data_paths"] = [str(p) for p in paths if p]
    note = raw.get("note")
    if isinstance(note, str):
        out["note"] = note
    # Missing / wrong hint path → du returns 0 while disk write IO still accumulates.
    before = out.get("before")
    after = out.get("after")
    write_io = out.get("write_io") or 0.0
    if (
        out["data_paths"]
        and before is not None
        and after is not None
        and float(before) == 0.0
        and float(after) == 0.0
        and float(write_io) > 0.0
    ):
        out["path_invalid"] = True
    # Whole OceanBase tree includes preallocated logs/clog (hundreds of GB / node).
    if any(
        p.rstrip("/") == "/data/fyx/ssd/oceanbase" for p in (out.get("data_paths") or [])
    ):
        out["path_inflated"] = True
        out["path_inflated_reason"] = "含 logs/clog 预分配；应用 sstable+slog"
    return out


OCEANBASE_CLOG_NOTE_MD = (
    "### OceanBase clog 说明\n"
    "\n"
    "`clog` 是 redo/提交日志（类似 WAL），部署时 **预分配** 可达数百 GB/节点，"
    "不是业务数据。本批 ※ 为整树 `du`（含 clog），体积虚高；正式对比只看 "
    "`data/sstable` + `data/slog`。\n"
)

OCEANBASE_CLOG_NOTE_HTML = (
    "<h3>OceanBase clog 说明</h3>"
    "<p class=\"meta\"><code>clog</code> 是 redo/提交日志（类似 WAL），部署时 "
    "<strong>预分配</strong> 可达数百 GB/节点，不是业务数据。"
    "本批 ※ 为整树 <code>du</code>（含 clog），体积虚高；正式对比只看 "
    "<code>data/sstable</code> + <code>data/slog</code>。</p>"
)


def oceanbase_paths_include_clog(paths: List[Any]) -> bool:
    """True if measured paths cover OB whole tree or redo/clog."""
    for p in paths or []:
        s = str(p).rstrip("/")
        if s == "/data/fyx/ssd/oceanbase":
            return True
        if "/oceanbase/logs" in s or s.endswith("/clog") or "/clog/" in s:
            return True
    return False


def format_datadir_cells(dd: Dict[str, Any]) -> List[str]:
    """Format before/after/growth/write_io/ratio cells for compare tables."""
    if dd.get("path_invalid"):
        hint = ", ".join(dd.get("data_paths") or []) or "（无路径）"
        miss = f"路径无效（{hint}）"
        return [
            miss,
            miss,
            "—",
            human_bytes(dd.get("write_io")),
            "—",
        ]
    ratio = dd.get("ratio")
    if dd.get("pure_insert") and ratio is not None:
        ratio_s = f"{float(ratio):.3f}"
    elif dd.get("growth") is not None:
        ratio_s = "不适用（非纯 insert）"
    else:
        ratio_s = "—"
    suffix = ""
    if dd.get("path_inflated"):
        suffix = " ※"
    return [
        human_bytes(dd.get("before")) + suffix,
        human_bytes(dd.get("after")) + suffix,
        human_bytes(dd.get("growth")),
        human_bytes(dd.get("write_io")),
        ratio_s,
    ]


def load_host_resource(dir_path: Path, text: str) -> Dict[str, Any]:
    """Aggregate host CPU/mem/disk IO from host_metrics/*/metrics.csv (+ HW table)."""
    out: Dict[str, Any] = {
        "cpu_avg": None,
        "cpu_max": None,
        "mem_avg": None,
        "mem_max": None,
        "disk_r_avg": None,
        "disk_r_max": None,
        "disk_w_avg": None,
        "disk_w_max": None,
        "hosts": 0,
        "hw_rows": [],
        "has_metrics": False,
        "limit_relative": False,
        "disk_devices": [],
        "disk_io_unreliable": False,
        "disk_io_note": "",
    }
    # Hardware rows from report.md section table
    hw_block = re.search(
        r"##\s+\d+\.\s*数据库节点硬件配置\s*\n+(.*?)\n##\s+\d+\.",
        text,
        re.DOTALL,
    )
    if hw_block:
        for line in hw_block.group(1).splitlines():
            if not line.startswith("|"):
                continue
            cols = [c.strip() for c in line.strip("|").split("|")]
            if len(cols) < 4:
                continue
            if cols[0] in ("主机", "---") or set(cols[0]) <= {"-", " "}:
                continue
            if cols[0].startswith("---"):
                continue
            out["hw_rows"].append(
                {
                    "host": cols[0],
                    "cpu": cols[1],
                    "mem": cols[2],
                    "disk": cols[3][:80] + ("…" if len(cols[3]) > 80 else ""),
                }
            )

    root = dir_path / "host_metrics"
    if not root.is_dir():
        return out

    import csv as csvmod

    cpu_all: List[float] = []
    mem_all: List[float] = []
    r_all: List[float] = []
    w_all: List[float] = []
    host_n = 0
    disk_devs: List[str] = []
    path_missing = False
    wrong_os_disk = False
    bad_mapper_name = False
    for host_dir in sorted(p for p in root.iterdir() if p.is_dir()):
        summary_path = host_dir / "summary.json"
        data_paths: List[str] = []
        disk_dev = ""
        if summary_path.is_file():
            try:
                summary = json.loads(summary_path.read_text(encoding="utf-8"))
            except (OSError, json.JSONDecodeError):
                summary = {}
            if isinstance(summary, dict):
                disk_dev = str(summary.get("disk_device") or "")
                if disk_dev:
                    disk_devs.append(disk_dev)
                raw_paths = summary.get("data_paths") or []
                if isinstance(raw_paths, list):
                    data_paths = [str(p) for p in raw_paths if p]
                before = summary.get("bytes_before")
                # bytes_before may be int or {path: n, _total: n}
                total_before = 0
                if isinstance(before, dict):
                    try:
                        total_before = int(before.get("_total") or 0)
                    except (TypeError, ValueError):
                        total_before = 0
                elif before is not None:
                    try:
                        total_before = int(before)
                    except (TypeError, ValueError):
                        total_before = 0
                if data_paths and total_before == 0:
                    # Likely nonexistent hint path (du → 0); device often fell back to OS disk.
                    path_missing = True
                if disk_dev in ("sda",) and any("/data/fyx/ssd" in p for p in data_paths):
                    # Lab DB data lives on /data/fyx/ssd (sdc or dm-*), not OS sda.
                    wrong_os_disk = True
                if disk_dev.startswith("ubuntu--vg") or (
                    disk_dev.startswith("ubuntu") and "vg" in disk_dev
                ):
                    # Mapper alias is not a /proc/diskstats name (need dm-N).
                    bad_mapper_name = True

        csv_path = host_dir / "metrics.csv"
        if not csv_path.is_file():
            continue
        host_n += 1
        try:
            with csv_path.open(encoding="utf-8") as f:
                reader = csvmod.DictReader(f)
                for row in reader:
                    try:
                        cpu_raw = row.get("cg_cpu_util")
                        if cpu_raw is None or str(cpu_raw).strip() == "":
                            cpu_raw = row.get("cpu_util")
                        else:
                            out["limit_relative"] = True
                        mem_raw = row.get("cg_mem_pct")
                        if mem_raw is None or str(mem_raw).strip() == "":
                            mem_raw = row.get("mem_used_pct")
                        else:
                            out["limit_relative"] = True
                        cpu_all.append(float(cpu_raw or 0))
                        mem_all.append(float(mem_raw or 0))
                        r_all.append(float(row.get("disk_read_bps") or 0))
                        w_all.append(float(row.get("disk_write_bps") or 0))
                    except ValueError:
                        continue
        except OSError as e:
            print(f"warn: read {csv_path}: {e}", file=sys.stderr)
    out["hosts"] = host_n
    out["disk_devices"] = sorted(set(disk_devs))
    if cpu_all:
        out["cpu_avg"] = sum(cpu_all) / len(cpu_all)
        out["cpu_max"] = max(cpu_all)
        out["has_metrics"] = True
    if mem_all:
        out["mem_avg"] = sum(mem_all) / len(mem_all)
        out["mem_max"] = max(mem_all)
    if r_all:
        out["disk_r_avg"] = sum(r_all) / len(r_all)
        out["disk_r_max"] = max(r_all)
    if w_all:
        out["disk_w_avg"] = sum(w_all) / len(w_all)
        out["disk_w_max"] = max(w_all)

    reasons: List[str] = []
    if path_missing and wrong_os_disk:
        reasons.append("data_paths 不存在 → 误采系统盘 sda")
    elif wrong_os_disk:
        reasons.append("数据在 /data/fyx/ssd 但采集盘为 sda")
    elif path_missing:
        reasons.append("data_paths 不存在，磁盘设备可能回退错误")
    if bad_mapper_name:
        reasons.append("disk_device 为 LVM 别名，非 diskstats 名（应为 dm-N）")
    if reasons:
        out["disk_io_unreliable"] = True
        out["disk_io_note"] = "；".join(reasons)
    return out


def format_host_disk_cell(hr: Dict[str, Any], which: str) -> str:
    """Format disk read/write cell; mark unreliable samples."""
    if hr.get("disk_io_unreliable"):
        note = hr.get("disk_io_note") or "采错盘"
        return f"不可靠（{note}）"
    avg_k = "disk_r_avg" if which == "r" else "disk_w_avg"
    max_k = "disk_r_max" if which == "r" else "disk_w_max"
    if hr.get(avg_k) is None:
        return "—"
    return f"{human_bytes(hr.get(avg_k))}/s · peak {human_bytes(hr.get(max_k))}/s"


def load_evidence(dir_path: Path) -> Optional[dict]:
    ev = load_json_file(dir_path / "evidence.json")
    if ev and ev.get("run_id"):
        return ev
    return rebuild_evidence_from_report_dir(dir_path)


def merge_evidence_into_report(report: Dict[str, Any], evidence: Optional[dict]) -> None:
    if not evidence:
        return
    report["run_id"] = evidence.get("run_id") or report.get("experiment_id")
    report["source_ref"] = evidence.get("source_ref") or ""
    report["benchmark_scenario"] = evidence.get("benchmark_scenario") or report.get("scenario")
    report["scenario"] = report["benchmark_scenario"]
    perf = evidence.get("performance") or {}
    ha = evidence.get("ha") or {}
    hw = evidence.get("hardware") or {}
    if perf.get("tps_success_avg") is not None:
        report["tps_avg"] = perf.get("tps_success_avg")
        report["tps_success_locked"] = True
        report["primary_tps"] = perf.get("tps_success_avg")
    elif perf.get("tps_avg") is not None and not report.get("tps_success_locked"):
        report["tps_avg"] = perf.get("tps_avg")
        report["primary_tps"] = perf.get("tps_avg")
    if perf.get("tps_success_max") is not None:
        report["tps_max"] = perf.get("tps_success_max")
        report["tps_success_locked"] = True
    elif perf.get("tps_max") is not None and not report.get("tps_success_locked"):
        report["tps_max"] = perf.get("tps_max")
    if perf.get("tpmc_success_avg") is not None:
        report["tpmc_avg"] = perf.get("tpmc_success_avg")
    if perf.get("tpmc_overall") is not None:
        report["tpmc_overall"] = perf.get("tpmc_overall")
    sl = perf.get("statement_latency") or {}
    if sl.get("top_statements"):
        report["statements"] = {
            "count": sl.get("statement_count") or 0,
            "top": sl.get("top_statements"),
            "shown": len(sl.get("top_statements") or []),
        }
    if sl.get("sql_lat_max_avg_ms") is not None:
        sql = dict(report.get("sql") or {})
        sql["lat_max_avg"] = sl.get("sql_lat_max_avg_ms")
        sql["lat_max_peak"] = sl.get("sql_lat_max_peak_ms")
        report["sql"] = sql
    report["ha"] = ha
    report["rto_ms"] = ha.get("rto_ms")
    report["rto"] = (
        f"{int(ha['rto_ms'])} ms" if ha.get("rto_ms") is not None else report.get("rto")
    )
    report["rpo_data_rows"] = ha.get("rpo_data_rows")
    report["ha_verify_passed"] = ha.get("verify_passed")
    report["fault_type"] = ha.get("fault_type") or ""
    report["hardware_export"] = hw
    if hw.get("database_version"):
        report["db_version"] = hw.get("database_version")


def load_statements(dir_path: Path) -> List[dict]:
    """Load normalized JDBC statement rows from statements.json sidecar."""
    for name in ("statements.json", "driver_statements.json"):
        path = dir_path / name
        if not path.is_file():
            continue
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError) as e:
            print(f"warn: bad {name} in {dir_path}: {e}", file=sys.stderr)
            continue
        if isinstance(data, list):
            return [r for r in data if isinstance(r, dict)]
        if isinstance(data, dict):
            rows = data.get("rows") or data.get("statements") or []
            return [r for r in rows if isinstance(r, dict)]
    return []


def statement_summary(rows: List[dict], top_n: int = 30) -> Dict[str, Any]:
    """Summarize JDBC statement rows; default top_n matches single-db ha report."""
    if not rows:
        return {"count": 0, "top": [], "shown": 0}
    top = sorted(rows, key=lambda r: float(r.get("serviceLatMs") or 0), reverse=True)[:top_n]
    slim = []
    for r in top:
        q = str(r.get("query") or r.get("id") or "")
        if len(q) > 120:
            q = q[:117] + "..."
        slim.append(
            {
                "type": str(r.get("statementType") or "—"),
                "count": int(float(r.get("count") or 0)),
                "failed": int(float(r.get("failedCount") or 0)),
                "lat_ms": float(r.get("serviceLatMs") or 0),
                "rows_mean": float(r.get("rowsMean") or 0),
                "query": q,
            }
        )
    return {"count": len(rows), "top": slim, "shown": len(slim)}


def load_report(dir_path: Path, label: str) -> Dict[str, Any]:
    md_path = dir_path / "report.md"
    if not md_path.is_file():
        # polished fallback
        for cand in sorted(dir_path.glob("*.md")):
            md_path = cand
            break
    if not md_path.is_file():
        raise SystemExit(f"no report.md under {dir_path}")

    text = md_path.read_text(encoding="utf-8", errors="replace")
    title_m = re.match(r"^#\s+(.+)$", text, re.MULTILINE)
    title = title_m.group(1).strip() if title_m else label

    db_name = md_cell(text, "数据库名称") or "—"
    steady = to_float(md_cell(text, "稳态 TPS（RTO 基线）") or md_cell(text, "稳态 TPS"))
    avg_tps = to_float(
        md_cell(text, "平均 TPS（窗口）")
        or md_cell(text, "平均 TPS（窗口 · 驱动计数，含失败）")
        or md_cell(text, "平均 rows/s（窗口 · TSBS 行吞吐）")
        or md_cell(text, "参考采样 rows/s")
        or md_cell(text, "参考采样 TPS")
    )
    peak_tps = to_float(
        md_cell(text, "峰值 TPS（窗口 max）")
        or md_cell(text, "峰值 TPS（窗口 max · 含失败）")
        or md_cell(text, "峰值 rows/s（窗口 max）")
    )
    tps_success_avg = to_float(
        md_cell(text, "**平均 TPS（窗口 · 仅成功）**")
        or md_cell(text, "平均 TPS（窗口 · 仅成功）")
    )
    tps_success_max = to_float(md_cell(text, "峰值 TPS（窗口 · 仅成功）"))
    avg_tpmc = to_float(
        md_cell(text, "平均 tpmC / NOPM（窗口）")
        or md_cell(text, "平均 tpmC（窗口）")
        or md_cell(text, "平均 NOPM（窗口）")
    )
    tpmc_success_avg = to_float(
        md_cell(text, "**平均 tpmC（窗口 · 仅成功 New-Order）**")
        or md_cell(text, "平均 tpmC（窗口 · 仅成功 New-Order）")
    )
    tpmc_overall = to_float(
        md_cell(text, "全程 Overall tpmC（Monkey 测量窗）")
        or md_cell(text, "全程 Overall tpmC")
    )
    driver_failed = md_cell(text, "失败事务数（全程驱动）")
    driver_err_rate = md_cell(text, "失败率（全程驱动）")
    peak_tpmc = to_float(
        md_cell(text, "峰值 tpmC / NOPM（窗口 max）")
        or md_cell(text, "峰值 tpmC（窗口 max）")
        or md_cell(text, "峰值 NOPM（窗口 max）")
    )
    tpmc_success_max = to_float(md_cell(text, "峰值 tpmC（窗口 · 仅成功）"))
    snap_tpmc = to_float(
        md_cell(text, "驱动末次 tpmC（快照）")
        or md_cell(text, "驱动末次 tpmC / NOPM（快照）")
        or md_cell(text, "驱动末次 NOPM（快照）")
        or md_cell(text, "全程 Overall tpmC")
    )
    tpcc_succ_path = dir_path / "tpcc_success_stats.json"
    if tpcc_succ_path.is_file():
        try:
            ts_doc = json.loads(tpcc_succ_path.read_text(encoding="utf-8"))
            if tps_success_avg is None and ts_doc.get("success_tps_avg") is not None:
                tps_success_avg = float(ts_doc["success_tps_avg"])
            if tps_success_max is None and ts_doc.get("success_tps_max") is not None:
                tps_success_max = float(ts_doc["success_tps_max"])
            if tpmc_success_avg is None and ts_doc.get("success_tpmc_avg") is not None:
                tpmc_success_avg = float(ts_doc["success_tpmc_avg"])
            if tpmc_success_max is None and ts_doc.get("success_tpmc_max") is not None:
                tpmc_success_max = float(ts_doc["success_tpmc_max"])
            if tpmc_overall is None:
                raw_ov = ts_doc.get("success_tpmc_overall") or ts_doc.get("success_tpmc_avg")
                tpmc_overall = to_float(raw_ov) if isinstance(raw_ov, str) else (
                    float(raw_ov) if raw_ov is not None else None
                )
            if not driver_failed:
                de = ts_doc.get("driver_total_errors")
                if de is not None:
                    driver_failed = str(int(de))
            if not driver_err_rate and ts_doc.get("driver_error_rate_pct") is not None:
                driver_err_rate = f"{float(ts_doc['driver_error_rate_pct']):.2f}%"
        except (TypeError, ValueError, json.JSONDecodeError, OSError) as e:
            print(f"warn: bad tpcc_success_stats.json in {dir_path}: {e}", file=sys.stderr)
    if tps_success_avg is not None:
        avg_tps = tps_success_avg
        if tps_success_max is not None:
            peak_tps = tps_success_max
    if tpmc_success_avg is not None:
        avg_tpmc = tpmc_success_avg
        if tpmc_success_max is not None:
            peak_tpmc = tpmc_success_max
    elif str(text).find("仅成功 New-Order") >= 0 or (dir_path / "tpcc_success_stats.json").is_file():
        # TPC-C success-only report without tpmC: do not rank on dispatch nopm.
        avg_tpmc = None
        peak_tpmc = None
    if tpmc_overall is not None:
        snap_tpmc = tpmc_overall
    window = parse_window_tps(md_cell(text, "窗口 TPS 时序"))
    if avg_tps is None:
        avg_tps = window.get("avg")
    if peak_tps is None:
        peak_tps = window.get("max")

    rto = md_cell(text, "业务 RTO（最差）") or "—"
    phase = md_meta(text, "阶段") or "—"
    conclusion = md_meta(text, "结论") or "—"
    exp_id = (md_meta(text, "实验 ID") or dir_path.name).strip("`")
    test_time = resolve_report_test_time(dir_path, text, exp_id)
    template = md_meta(text, "报告模板") or ""
    err_rate = md_cell(text, "错误率") or md_cell(text, "Error rate")
    p99 = md_cell(text, "P99 延迟") or md_cell(text, "p99") or md_cell(text, "P99")
    scenario = md_cell(text, "压测场景") or md_cell(text, "驱动 / 场景") or md_meta(text, "驱动") or "—"
    test_kind = md_cell(text, "测试类型") or template or "—"
    init_dur = normalize_init_duration(
        md_cell(text, "PREPARING 阶段耗时")
        or md_cell(text, "初始化时长（PREPARING）")
        or "—"
    )
    init_vol = md_cell(text, "初始化数据量") or "—"
    threads = md_cell(text, "发压线程数（连接数）") or md_cell(text, "发压并发") or "—"
    endpoints = md_cell(text, "连接地址（主机:端口）") or "—"
    jdbc_n = md_cell(text, "JDBC 端点数") or "—"
    mix = md_cell(text, "负载混合") or "—"

    series_path = dir_path / "tps_series.json"
    series: List[Tuple[float, float]] = []
    if series_path.is_file():
        try:
            raw = json.loads(series_path.read_text(encoding="utf-8"))
            for p in raw:
                if isinstance(p, (list, tuple)) and len(p) >= 2:
                    series.append((float(p[0]), float(p[1])))
                elif isinstance(p, dict):
                    series.append((float(p.get("ts") or p.get("t")), float(p.get("tps") or p.get("v"))))
        except (TypeError, ValueError, json.JSONDecodeError) as e:
            print(f"warn: bad tps_series.json in {dir_path}: {e}", file=sys.stderr)

    # Series/stats beat forged Markdown cells — but never overwrite TPC-C「仅成功」.
    # Raw tps_series is often the driver window (may include failures).
    success_locked = tps_success_avg is not None
    series_vals = [v for _, v in series if v is not None and float(v) > 0]
    stats_doc = None
    stats_path = dir_path / "tps_stats.json"
    if stats_path.is_file():
        try:
            stats_doc = json.loads(stats_path.read_text(encoding="utf-8"))
        except (OSError, json.JSONDecodeError, TypeError, ValueError) as e:
            print(f"warn: bad tps_stats.json in {dir_path}: {e}", file=sys.stderr)
            stats_doc = None
    series_avg = series_peak = series_min = None
    series_n = None
    if series_vals:
        series_avg = float(sum(series_vals) / len(series_vals))
        series_peak = float(max(series_vals))
        series_min = float(min(series_vals))
        series_n = len(series)
    if success_locked:
        # Keep success avg/peak; series extrema stay secondary for charts/debug.
        if series_min is None and isinstance(stats_doc, dict) and stats_doc.get("min") is not None:
            series_min = float(stats_doc["min"])
        if series_n is None and isinstance(stats_doc, dict) and stats_doc.get("n") is not None:
            series_n = int(float(stats_doc["n"]))
    elif series_vals:
        avg_tps = series_avg
        peak_tps = series_peak
    elif isinstance(stats_doc, dict) and stats_doc.get("avg") is not None \
            and stats_doc.get("max") is not None and stats_doc.get("min") is not None:
        avg_tps = float(stats_doc["avg"])
        peak_tps = float(stats_doc["max"])
        series_min = float(stats_doc["min"])
        series_n = int(float(stats_doc["n"])) if stats_doc.get("n") is not None else None
    else:
        series_min = window.get("min")
        series_n = window.get("n")

    primary_tps = avg_tps if avg_tps is not None else steady

    png = None
    for name in ("tps.png", "report_tps.png"):
        cand = dir_path / name
        if cand.is_file():
            png = cand
            break

    sql = load_driver_sql(dir_path, text)
    stmt_rows = load_statements(dir_path)
    stmts = statement_summary(stmt_rows)
    datadir = load_datadir(dir_path)
    host_res = load_host_resource(dir_path, text)

    report = {
        "label": label,
        "dir": dir_path,
        "md_path": md_path,
        "title": title,
        "db_name": db_name,
        "experiment_id": exp_id,
        "test_time": test_time,
        "phase": phase,
        "conclusion": conclusion,
        "steady_tps": steady,
        "tps_avg": avg_tps if avg_tps is not None else window.get("avg"),
        "tps_min": series_min,
        "tps_max": peak_tps if peak_tps is not None else window.get("max"),
        "primary_tps": primary_tps,
        "tps_success_locked": success_locked,
        "tps_series_avg": series_avg,
        "tps_series_max": series_peak,
        "tps_n": series_n,
        "tpmc_avg": avg_tpmc,
        "tpmc_max": peak_tpmc,
        "tpmc_snap": snap_tpmc,
        "tpmc_overall": tpmc_overall,
        "driver_failed": driver_failed or "—",
        "driver_error_rate": driver_err_rate or "—",
        "rto": rto,
        "template": template,
        "error_rate": err_rate or "—",
        "p99": p99 or "—",
        "scenario": scenario,
        "test_kind": test_kind,
        "init_duration": init_dur,
        "init_volume": re.sub(r"\*\*", "", init_vol),
        "threads": threads,
        "endpoints": endpoints,
        "jdbc_endpoint_count": jdbc_n,
        "mix": mix,
        "series": series,
        "png": png,
        "html": (dir_path / "report.html") if (dir_path / "report.html").is_file() else None,
        "sql": sql,
        "statements": stmts,
        "statement_rows": stmt_rows,
        "datadir": datadir,
        "host_res": host_res,
    }
    merge_evidence_into_report(report, load_evidence(dir_path))
    return report


def fmt_num(v: Optional[float], digits: int = 1) -> str:
    if v is None:
        return "—"
    return f"{v:.{digits}f}"


def md_table(headers: List[str], rows: List[List[str]]) -> str:
    line = "| " + " | ".join(headers) + " |"
    sep = "| " + " | ".join("---" for _ in headers) + " |"
    body = "\n".join("| " + " | ".join(c for c in row) + " |" for row in rows)
    return "\n".join([line, sep, body])


def smooth_tps(ys: List[float], window: int) -> List[float]:
    """Centered moving-average smoother (odd window). Preserves length."""
    n = len(ys)
    if n == 0:
        return []
    w = int(window)
    if w < 3 or n < 3:
        return list(ys)
    if w % 2 == 0:
        w += 1
    w = min(w, n if n % 2 == 1 else n - 1)
    if w < 3:
        return list(ys)
    half = w // 2
    # prefix sums for O(n) window means; edges use shrinking windows
    pref = [0.0]
    for v in ys:
        pref.append(pref[-1] + float(v))
    out: List[float] = []
    for i in range(n):
        lo = max(0, i - half)
        hi = min(n, i + half + 1)
        out.append((pref[hi] - pref[lo]) / (hi - lo))
    return out


def overlay_smooth_window(n_points: int, duration_min: float) -> int:
    """Pick MA window: ~3 minutes of samples, clamped; odd."""
    if n_points < 5:
        return 1
    # assume roughly uniform sampling over duration_min
    if duration_min > 0 and n_points > 1:
        samples_per_min = (n_points - 1) / duration_min
        w = int(round(samples_per_min * 3.0))  # ~3 minutes
    else:
        w = max(9, n_points // 10)
    w = max(9, min(w, 121, n_points if n_points % 2 == 1 else n_points - 1))
    if w % 2 == 0:
        w += 1
    return w


def plot_overlay(
    out_png: Path,
    reports: List[Dict[str, Any]],
    *,
    smooth: bool = True,
    smooth_window: Optional[int] = None,
    show_raw: bool = False,
) -> bool:
    usable = [r for r in reports if r.get("series")]
    if len(usable) < 1:
        return False
    try:
        import matplotlib

        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        try:
            cmap = plt.colormaps["tab10"]
        except (AttributeError, KeyError):
            from matplotlib import cm

            cmap = cm.get_cmap("tab10")
    except ImportError:
        print("warn: matplotlib missing; skip overlay chart", file=sys.stderr)
        return False

    fig, ax = plt.subplots(figsize=(12, 5.0), dpi=130)
    for idx, r in enumerate(usable):
        series = r["series"]
        t0 = series[0][0]
        xs = [(t - t0) / 60_000.0 for t, _ in series]
        ys_raw = [float(v) for _, v in series]
        color = cmap(idx % 10)
        if smooth and len(ys_raw) >= 5:
            dur = xs[-1] - xs[0] if len(xs) > 1 else 0.0
            win = smooth_window or overlay_smooth_window(len(ys_raw), dur)
            ys = smooth_tps(ys_raw, win)
            if show_raw:
                ax.plot(xs, ys_raw, color=color, linewidth=0.5, alpha=0.12, zorder=1)
            ax.plot(
                xs,
                ys,
                color=color,
                linewidth=2.4,
                label=r["label"],
                zorder=2 + idx,
            )
        else:
            ax.plot(xs, ys_raw, color=color, linewidth=1.6, label=r["label"])
    ax.set_xlabel("minutes since series start (per-run aligned)")
    ax.set_ylabel("TPS")
    title = "TPS overlay (relative time"
    if smooth:
        title += ", smoothed ~3 min MA"
    title += ")"
    ax.set_title(title)
    ax.grid(True, alpha=0.3)
    ax.legend(loc="best", fontsize=9, framealpha=0.9)
    fig.tight_layout()
    fig.savefig(out_png)
    plt.close(fig)
    return True


def build_markdown(reports: List[Dict[str, Any]], overlay_rel: Optional[str]) -> str:
    now = datetime.now(TZ_LOCAL).strftime("%Y-%m-%d %H:%M:%S %z")
    test_times = [
        str(r.get("test_time") or "—")
        for r in reports
        if r.get("test_time") and r.get("test_time") != "—"
    ]
    batch_range = "—"
    if test_times:
        batch_range = (
            test_times[0]
            if len(set(test_times)) == 1
            else f"{min(test_times)} ~ {max(test_times)}"
        )
    scenes = sorted(
        {
            str(r.get("benchmark_scenario") or r.get("scenario") or "—")
            for r in reports
        }
    )
    kinds = sorted({str(r.get("test_kind") or "—")[:40] for r in reports})
    is_tsbs_batch = any("TSBS" in s.upper() or "时序" in s for s in scenes)
    peak_hdr = "峰值 rows/s（TSBS）" if is_tsbs_batch else "峰值 TPS（仅成功）"
    avg_hdr = "平均 rows/s（TSBS）" if is_tsbs_batch else "平均 TPS（仅成功）"
    primary_metric_note = (
        "主指标为 **TSBS 行吞吐 rows/s**（数据行/秒），**不是** OLTP 事务 TPS；"
        "SQL ops 因批量写常远小于 rows/s，勿与 Sysbench/TPC-C TPS 横比。"
        if is_tsbs_batch
        else "仅成功 TPS / tpmC（若有）+ 失败数/失败率；HA 批次另看 RTO/RPO/校验"
    )
    rate_note = (
        "- **峰值 / 平均 rows/s**：TSBS 行吞吐（load mean rows/s 等）；**不是** OLTP 事务 TPS。"
        if is_tsbs_batch
        else "- **峰值 / 平均 TPS**：压力报告取窗口 max/avg；稳态/HA 报告若无窗口则回退到 RTO 基线。"
    )
    sql_note = (
        "- **SQL ops / 延迟**：JDBC 语句速率；TSBS 批量写时常 **SQL ops ≪ rows/s**，二者不可等价。"
        if is_tsbs_batch
        else "- **SQL ops / 延迟**：来自单库 `driver_sql.json`（或报告内发压端 SQL 指标表）；mixed OLTP 时常 SQL ops > TPS。"
    )
    headers = [
        "库 / 标签",
        "数据库",
        "测试时间",
        "压测场景",
        "类型",
        "并发",
        "端点",
        "初始化时长",
        "初始化数据量",
        peak_hdr,
        avg_hdr,
        "平均 tpmC（仅成功）",
        "Overall tpmC",
        "失败数（驱动）",
        "失败率（驱动）",
        "平均 SQL ops/s",
        "峰值 SQL ops/s",
        "SELECT/INSERT/UPDATE/DELETE avg",
        "语句延迟 Max avg/peak ms",
        "语句条数",
        "RTO",
        "RPO(行)",
        "校验",
        "故障类型",
        "结论",
        "单库报告",
    ]
    rows: List[List[str]] = []
    for r in reports:
        link = "—"
        if r.get("html"):
            try:
                link = f"[report.html]({Path(r['html']).resolve()})"
            except OSError:
                link = "—"
        sql = r.get("sql") or {}
        stmts = r.get("statements") or {}
        dml = "/".join(
            [
                fmt_num(sql.get("select_avg")),
                fmt_num(sql.get("insert_avg")),
                fmt_num(sql.get("update_avg")),
                fmt_num(sql.get("delete_avg")),
            ]
        )
        lat = f"{fmt_num(sql.get('lat_max_avg'))}/{fmt_num(sql.get('lat_max_peak'))}"
        tpmc_peak = r.get("tpmc_max")
        tpmc_avg = r.get("tpmc_avg") if r.get("tpmc_avg") is not None else r.get("tpmc_snap")
        ha = r.get("ha") or {}
        rto_cell = r.get("rto") or "—"
        if ha.get("rto_ms") is not None:
            rto_cell = f"{int(ha['rto_ms'])} ms"
        rpo_cell = "—"
        if ha.get("rpo_data_rows") is not None:
            rpo_cell = str(int(float(ha.get("rpo_data_rows") or 0)))
        verify_cell = "—"
        vp = ha.get("verify_passed")
        if vp is True:
            verify_cell = "PASS"
        elif vp is False:
            verify_cell = "FAIL"
        fault_cell = str(ha.get("fault_type") or "—") if ha.get("enabled") else "—"
        # Soft-rewrite legacy OLTP TPS wording in stored conclusions for TSBS batches.
        conclusion = str(r.get("conclusion") or "—")
        if is_tsbs_batch:
            conclusion = (
                conclusion.replace("峰值 TPS", "峰值 rows/s")
                .replace("平均 TPS", "平均 rows/s")
                .replace("TPS ", "rows/s ")
            )
        rows.append(
            [
                r["label"],
                r["db_name"],
                str(r.get("test_time") or "—"),
                str(r.get("benchmark_scenario") or r.get("scenario") or "—"),
                str(r.get("test_kind") or "—")[:28],
                str(r.get("threads") or "—"),
                str(r.get("endpoints") or r.get("jdbc_endpoint_count") or "—"),
                str(r.get("init_duration") or "—"),
                str(r.get("init_volume") or "—")[:40],
                fmt_num(r.get("tps_max")),
                fmt_num(r.get("tps_avg") if r.get("tps_avg") is not None else r.get("primary_tps")),
                fmt_num(tpmc_avg),
                fmt_num(r.get("tpmc_overall") if r.get("tpmc_overall") is not None else r.get("tpmc_snap")),
                str(r.get("driver_failed") or "—"),
                str(r.get("driver_error_rate") or "—"),
                fmt_num(sql.get("ops_avg")),
                fmt_num(sql.get("ops_max")),
                dml,
                lat,
                str(stmts.get("count") or 0) if stmts else "0",
                rto_cell,
                rpo_cell,
                verify_cell,
                fault_cell,
                conclusion,
                link,
            ]
        )

    parts = [
        "# 跨库性能对比报告",
        "",
        f"- **生成时间**：{now}",
        f"- **样本数**：{len(reports)}",
        f"- **测试时间（样本）**：{batch_range}",
        "",
        "## 测试场景说明",
        "",
        (
            "本对照汇总 **同场景多库 TSBS 时序负载** 结果。"
            if is_tsbs_batch
            else "本对照汇总 **同场景多库** 实验结果，用于横向对比吞吐/失败率（或 HA 指标）。"
        )
        + "各库「测试时间」可能略有先后（串行跑库），以表内时刻为准。",
        "",
        md_table(
            ["项", "值"],
            [
                ["对照样本数", str(len(reports))],
                ["场景标签（去重）", "；".join(scenes) if scenes else "—"],
                ["测试类型（去重）", "；".join(kinds) if kinds else "—"],
                ["测试时间（样本）", batch_range],
                ["主要看什么", primary_metric_note],
            ],
        ),
        "",
        "> 打开同目录 [`compare.html`](compare.html) 查看（含可选叠加图与单库图）。",
        "",
        "## 对比表",
        "",
        md_table(headers, rows),
        "",
        "## 说明",
        "",
        "- **测试时间**：各库实验实际开始时刻（timeline / run_id），用于区分同场景不同批次；不是报告生成时间。",
        rate_note,
        "- **峰值 / 平均 tpmC**：TPC-C 的 New-Order/分钟（≡ NOPM）；无 TPC-C 数据时为 —。",
        sql_note,
        "- **语句条数**：来自单库 `statements.json`（发压端 JDBC 归一化语句）；无 sidecar 时为 0。",
        "- **初始化**：PREPARING 墙钟时长。若标注「跳过灌数」表示库中已有 schema，本次未重新灌数（短耗时是检查开销，不是装数时间）。「含建表/灌数」才是真实装数。",
        "",
    ]
    if overlay_rel:
        overlay_title = "行吞吐叠加图（相对时间对齐）" if is_tsbs_batch else "TPS 叠加图（相对时间对齐）"
        parts.extend(
            [
                f"## {overlay_title}",
                "",
                f"![{overlay_title}](./{overlay_rel})",
                "",
                "粗线为约 3 分钟中心滑动均值（默认）；可用 `--overlay-smooth-window N` 调整，"
                "`--overlay-raw` 关闭平滑。",
                "",
            ]
        )

    # Host resource + datadir compare
    parts.extend(["## 主机资源使用对比（压测窗口）", ""])
    host_rows: List[List[str]] = []
    bad_disk_labels: List[str] = []
    for r in reports:
        hr = r.get("host_res") or {}
        host_rows.append(
            [
                r["label"],
                str(hr.get("hosts") or 0),
                f"{fmt_num(hr.get('cpu_avg'))} / {fmt_num(hr.get('cpu_max'))}",
                f"{fmt_num(hr.get('mem_avg'))} / {fmt_num(hr.get('mem_max'))}",
                format_host_disk_cell(hr, "r"),
                format_host_disk_cell(hr, "w"),
            ]
        )
        if hr.get("disk_io_unreliable"):
            bad_disk_labels.append(
                f"{r['label']}（{hr.get('disk_io_note') or '采错盘'}）"
            )
    parts.append(
        md_table(
            [
                "库 / 标签",
                "采集主机数",
                "CPU avg/max %",
                "内存 avg/max %",
                "磁盘读",
                "磁盘写",
            ],
            host_rows,
        )
    )
    parts.append("")
    parts.append(
        "CPU/内存/磁盘 IO 来自各单库 `host_metrics/*/metrics.csv`（跨主机样本合并后的 avg/max）。"
        "含 `cg_cpu_util` / `cg_mem_pct` 时，CPU 与内存的 100% 分别是该节点 cgroup `cpu.max` 与 `memory.max`；"
        "没有这两列时仍是整机 `/proc`。"
    )
    if bad_disk_labels:
        parts.append(
            "以下库 **磁盘读写不可靠**（data_paths 错误导致采到系统盘，或 LVM 别名未映射到 "
            f"`dm-N`）：{'; '.join(bad_disk_labels)}。"
            "CPU/内存仍可参考；磁盘 IO 需修正 `data_paths_hint` 后重跑。"
        )
    parts.append("")

    parts.extend(["## 数据目录占用对比", ""])
    dir_rows: List[List[str]] = []
    invalid_labels: List[str] = []
    for r in reports:
        dd = r.get("datadir") or {}
        cells = format_datadir_cells(dd)
        dir_rows.append([r["label"], *cells])
        if dd.get("path_invalid"):
            invalid_labels.append(str(r["label"]))
    parts.append(
        md_table(
            [
                "库 / 标签",
                "初始目录",
                "结束目录",
                "目录增长",
                "写入 IO（累计）",
                "压缩比",
            ],
            dir_rows,
        )
    )
    parts.append("")
    parts.append(
        "目录占用来自 `datadir_size.json`；mixed OLTP 不计算压缩比。"
        "写入 IO 为压测窗口磁盘写字节累计（有主机指标时）。"
    )
    if invalid_labels:
        parts.append(
            "以下库目录字节为 0 但写入 IO > 0，判定为 **data_paths_hint 路径不存在/错误**"
            f"（本批：{', '.join(invalid_labels)}）；"
            "历史 before/after 无法回补，需修正 `config/db-capabilities.yaml` 后重跑采集。"
        )
    show_ob_clog = any(
        (r.get("datadir") or {}).get("path_inflated")
        or oceanbase_paths_include_clog((r.get("datadir") or {}).get("data_paths") or [])
        or "oceanbase" in str(r.get("label") or "").lower()
        for r in reports
    )
    if show_ob_clog:
        parts.append("")
        parts.append(OCEANBASE_CLOG_NOTE_MD.rstrip())
    parts.append("")

    # Optional hardware inventory (dedupe by host across reports is noisy; show per-DB first host row summary)
    any_hw = any((r.get("host_res") or {}).get("hw_rows") for r in reports)
    if any_hw:
        parts.extend(["## 节点硬件配置（摘自各库报告）", ""])
        for r in reports:
            rows_hw = (r.get("host_res") or {}).get("hw_rows") or []
            parts.append(f"### {r['label']}")
            parts.append("")
            if not rows_hw:
                parts.append("无硬件表。")
                parts.append("")
                continue
            parts.append(
                md_table(
                    ["主机", "CPU", "内存", "磁盘（摘要）"],
                    [[h["host"], h["cpu"], h["mem"], h["disk"]] for h in rows_hw],
                )
            )
            parts.append("")

    # Per-DB statements (same cap as single-db ha report: top 30 by latency)
    any_stmt = any((r.get("statements") or {}).get("top") for r in reports)
    parts.extend(["## 语句统计（各库 Top by 平均延迟）", ""])
    if not any_stmt:
        parts.extend(
            [
                "各输入目录均无 `statements.json`（或为空）。"
                "请确认实验结束时 UI 已保留 `/api/driver/statements`，"
                "且单库 `generate_ha_report.py` 写出了 sidecar。",
                "",
            ]
        )
    else:
        for r in reports:
            stmts = r.get("statements") or {}
            top = stmts.get("top") or []
            total = int(stmts.get("count") or 0)
            shown = int(stmts.get("shown") or len(top))
            parts.append(f"### {r['label']}（共 {total} 条）")
            parts.append("")
            if not top:
                parts.append("无语句快照。")
                parts.append("")
                continue
            srows = []
            for t in top:
                q = (t.get("query") or "").replace("|", "\\|")
                srows.append(
                    [
                        t.get("type") or "—",
                        str(t.get("count") or 0),
                        str(t.get("failed") or 0),
                        fmt_num(t.get("lat_ms")),
                        fmt_num(t.get("rows_mean")),
                        f"`{q}`",
                    ]
                )
            parts.append(
                md_table(
                    ["类型", "成功次数", "失败", "平均延迟 ms", "平均行数", "SQL"],
                    srows,
                )
            )
            parts.append("")
            parts.append(f"共 {total} 条归一化语句；上表展示延迟最高的 {shown} 条。")
            parts.append("")

    parts.extend(["## 单库报告索引", ""])
    for i, r in enumerate(reports, 1):
        parts.append(f"{i}. **{r['label']}** — `{r['experiment_id']}` — {r['md_path']}")
    parts.append("")
    return "\n".join(parts)


def img_data_uri(path: Optional[Path]) -> Optional[str]:
    if not path or not path.is_file():
        return None
    b64 = base64.b64encode(path.read_bytes()).decode("ascii")
    return f"data:image/png;base64,{b64}"


def build_html(
    reports: List[Dict[str, Any]],
    overlay_png: Optional[Path],
    md_body: str,
) -> str:
    rows_html = []
    for r in reports:
        href = html.escape(str(r["html"])) if r.get("html") else "#"
        sql = r.get("sql") or {}
        stmts = r.get("statements") or {}
        dml = "/".join(
            [
                fmt_num(sql.get("select_avg")),
                fmt_num(sql.get("insert_avg")),
                fmt_num(sql.get("update_avg")),
                fmt_num(sql.get("delete_avg")),
            ]
        )
        lat = f"{fmt_num(sql.get('lat_max_avg'))}/{fmt_num(sql.get('lat_max_peak'))}"
        tpmc_peak = r.get("tpmc_max")
        tpmc_avg = r.get("tpmc_avg") if r.get("tpmc_avg") is not None else r.get("tpmc_snap")
        ha = r.get("ha") or {}
        rto_cell = r.get("rto") or "—"
        if ha.get("rto_ms") is not None:
            rto_cell = f"{int(ha['rto_ms'])} ms"
        rpo_cell = "—"
        if ha.get("rpo_data_rows") is not None:
            rpo_cell = str(int(float(ha.get("rpo_data_rows") or 0)))
        verify_cell = "—"
        vp = ha.get("verify_passed")
        if vp is True:
            verify_cell = "PASS"
        elif vp is False:
            verify_cell = "FAIL"
        fault_cell = str(ha.get("fault_type") or "—") if ha.get("enabled") else "—"
        rows_html.append(
            "<tr>"
            f"<td>{html.escape(r['label'])}</td>"
            f"<td>{html.escape(str(r['db_name']))}</td>"
            f"<td>{html.escape(str(r.get('benchmark_scenario') or r.get('scenario') or '—'))}</td>"
            f"<td>{html.escape(str(r.get('test_kind') or '—')[:40])}</td>"
            f"<td>{html.escape(str(r.get('threads') or '—'))}</td>"
            f"<td>{html.escape(str(r.get('endpoints') or '—'))}</td>"
            f"<td>{html.escape(str(r.get('init_duration') or '—'))}</td>"
            f"<td>{html.escape(str(r.get('init_volume') or '—')[:48])}</td>"
            f"<td>{html.escape(fmt_num(r.get('tps_max')))}</td>"
            f"<td>{html.escape(fmt_num(r.get('tps_avg') if r.get('tps_avg') is not None else r.get('primary_tps')))}</td>"
            f"<td>{html.escape(fmt_num(tpmc_avg))}</td>"
            f"<td>{html.escape(fmt_num(r.get('tpmc_overall') if r.get('tpmc_overall') is not None else r.get('tpmc_snap')))}</td>"
            f"<td>{html.escape(str(r.get('driver_failed') or '—'))}</td>"
            f"<td>{html.escape(str(r.get('driver_error_rate') or '—'))}</td>"
            f"<td>{html.escape(fmt_num(sql.get('ops_avg')))}</td>"
            f"<td>{html.escape(fmt_num(sql.get('ops_max')))}</td>"
            f"<td>{html.escape(dml)}</td>"
            f"<td>{html.escape(lat)}</td>"
            f"<td>{html.escape(str(stmts.get('count') or 0))}</td>"
            f"<td>{html.escape(str(rto_cell))}</td>"
            f"<td>{html.escape(str(rpo_cell))}</td>"
            f"<td>{html.escape(str(verify_cell))}</td>"
            f"<td>{html.escape(str(fault_cell))}</td>"
            f"<td>{html.escape(str(r['conclusion']))}</td>"
            f"<td><a href=\"{href}\">report.html</a></td>"
            "</tr>"
        )

    overlay_block = ""
    uri = img_data_uri(overlay_png)
    if uri:
        overlay_block = (
            "<h2>TPS 叠加图（相对时间对齐）</h2>"
            f'<img src="{uri}" alt="TPS overlay" style="max-width:100%;height:auto;" />'
            "<p class=\"meta\">约 3 分钟中心滑动均值；可用 --overlay-smooth-window / --overlay-raw 调整。</p>"
        )

    per_run = []
    for r in reports:
        u = img_data_uri(r.get("png"))
        if not u:
            continue
        per_run.append(
            f"<h3>{html.escape(r['label'])}</h3>"
            f'<img src="{u}" alt="TPS {html.escape(r["label"])}" '
            'style="max-width:100%;height:auto;" />'
        )
    per_block = ""
    if per_run:
        per_block = "<h2>各库 TPS 图</h2>\n" + "\n".join(per_run)

    stmt_blocks = []
    for r in reports:
        stmts = r.get("statements") or {}
        top = stmts.get("top") or []
        total = int(stmts.get("count") or 0)
        shown = int(stmts.get("shown") or len(top))
        stmt_blocks.append(f"<h3>{html.escape(r['label'])}（共 {total} 条）</h3>")
        if not top:
            stmt_blocks.append("<p>无语句快照。</p>")
            continue
        trs = []
        for t in top:
            trs.append(
                "<tr>"
                f"<td>{html.escape(str(t.get('type') or '—'))}</td>"
                f"<td>{html.escape(str(t.get('count') or 0))}</td>"
                f"<td>{html.escape(str(t.get('failed') or 0))}</td>"
                f"<td>{html.escape(fmt_num(t.get('lat_ms')))}</td>"
                f"<td>{html.escape(fmt_num(t.get('rows_mean')))}</td>"
                f"<td><code>{html.escape(str(t.get('query') or ''))}</code></td>"
                "</tr>"
            )
        stmt_blocks.append(
            "<table><thead><tr>"
            "<th>类型</th><th>成功次数</th><th>失败</th>"
            "<th>平均延迟 ms</th><th>平均行数</th><th>SQL</th>"
            "</tr></thead><tbody>"
            + "".join(trs)
            + "</tbody></table>"
        )
        stmt_blocks.append(
            f"<p class=\"meta\">共 {total} 条归一化语句；上表展示延迟最高的 {shown} 条。</p>"
        )
    stmt_section = "<h2>语句统计（各库 Top by 平均延迟）</h2>\n" + "\n".join(stmt_blocks)

    host_trs = []
    bad_disk_html: List[str] = []
    for r in reports:
        hr = r.get("host_res") or {}
        disk_r = format_host_disk_cell(hr, "r")
        disk_w = format_host_disk_cell(hr, "w")
        host_trs.append(
            "<tr>"
            f"<td>{html.escape(r['label'])}</td>"
            f"<td>{html.escape(str(hr.get('hosts') or 0))}</td>"
            f"<td>{html.escape(fmt_num(hr.get('cpu_avg')))} / {html.escape(fmt_num(hr.get('cpu_max')))}</td>"
            f"<td>{html.escape(fmt_num(hr.get('mem_avg')))} / {html.escape(fmt_num(hr.get('mem_max')))}</td>"
            f"<td>{html.escape(disk_r)}</td>"
            f"<td>{html.escape(disk_w)}</td>"
            "</tr>"
        )
        if hr.get("disk_io_unreliable"):
            bad_disk_html.append(
                f"{html.escape(str(r['label']))}（{html.escape(str(hr.get('disk_io_note') or '采错盘'))}）"
            )
    host_meta = (
        "<p class=\"meta\">来自各单库 host_metrics/*/metrics.csv（跨主机样本合并）。"
        "含 cg_cpu_util / cg_mem_pct 时，CPU 与内存的 100% 分别是该节点 cgroup cpu.max 与 memory.max。</p>"
    )
    if bad_disk_html:
        host_meta += (
            "<p class=\"meta\"><strong>磁盘读写不可靠</strong>："
            + "；".join(bad_disk_html)
            + "。CPU/内存仍可参考；需修正 data_paths_hint 后重跑。</p>"
        )
    host_section = (
        "<h2>主机资源使用对比（压测窗口）</h2>"
        "<table><thead><tr>"
        "<th>库 / 标签</th><th>采集主机数</th><th>CPU avg/max %</th>"
        "<th>内存 avg/max %</th><th>磁盘读</th><th>磁盘写</th>"
        "</tr></thead><tbody>"
        + "".join(host_trs)
        + "</tbody></table>"
        + host_meta
    )

    dir_trs = []
    invalid_labels_html: List[str] = []
    for r in reports:
        dd = r.get("datadir") or {}
        cells = format_datadir_cells(dd)
        dir_trs.append(
            "<tr>"
            f"<td>{html.escape(r['label'])}</td>"
            + "".join(f"<td>{html.escape(c)}</td>" for c in cells)
            + "</tr>"
        )
        if dd.get("path_invalid"):
            invalid_labels_html.append(html.escape(str(r["label"])))
    dir_meta = (
        "<p class=\"meta\">来自 datadir_size.json；mixed OLTP 不计算压缩比。"
        "写入 IO 为压测窗口磁盘写字节累计。</p>"
    )
    if invalid_labels_html:
        dir_meta += (
            "<p class=\"meta\">目录为 0 且写入 IO &gt; 0 → data_paths_hint 无效"
            f"（{', '.join(invalid_labels_html)}）；需修正 capabilities 后重跑。</p>"
        )
    show_ob_clog = any(
        (r.get("datadir") or {}).get("path_inflated")
        or oceanbase_paths_include_clog((r.get("datadir") or {}).get("data_paths") or [])
        or "oceanbase" in str(r.get("label") or "").lower()
        for r in reports
    )
    if show_ob_clog:
        dir_meta += OCEANBASE_CLOG_NOTE_HTML
    dir_section = (
        "<h2>数据目录占用对比</h2>"
        "<table><thead><tr>"
        "<th>库 / 标签</th><th>初始目录</th><th>结束目录</th>"
        "<th>目录增长</th><th>写入 IO（累计）</th><th>压缩比</th>"
        "</tr></thead><tbody>"
        + "".join(dir_trs)
        + "</tbody></table>"
        + dir_meta
    )

    hw_blocks = []
    for r in reports:
        rows_hw = (r.get("host_res") or {}).get("hw_rows") or []
        hw_blocks.append(f"<h3>{html.escape(r['label'])}</h3>")
        if not rows_hw:
            hw_blocks.append("<p>无硬件表。</p>")
            continue
        trs = []
        for h in rows_hw:
            trs.append(
                "<tr>"
                f"<td>{html.escape(h['host'])}</td>"
                f"<td>{html.escape(h['cpu'])}</td>"
                f"<td>{html.escape(h['mem'])}</td>"
                f"<td>{html.escape(h['disk'])}</td>"
                "</tr>"
            )
        hw_blocks.append(
            "<table><thead><tr><th>主机</th><th>CPU</th><th>内存</th><th>磁盘（摘要）</th>"
            "</tr></thead><tbody>"
            + "".join(trs)
            + "</tbody></table>"
        )
    hw_section = ""
    if any((r.get("host_res") or {}).get("hw_rows") for r in reports):
        hw_section = "<h2>节点硬件配置（摘自各库报告）</h2>\n" + "\n".join(hw_blocks)

    now = datetime.now(TZ_LOCAL).strftime("%Y-%m-%d %H:%M:%S %z")
    _ = md_body  # kept for API compat / future markdown embed
    return f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
  <meta charset="UTF-8" />
  <title>跨库性能对比报告</title>
  <style>
    body {{ font-family: system-ui, sans-serif; margin: 24px; color: #202124; }}
    table {{ border-collapse: collapse; width: 100%; margin: 16px 0; }}
    th, td {{ border: 1px solid #dadce0; padding: 8px 10px; text-align: left; font-size: 13px; }}
    th {{ background: #f8f9fa; }}
    code {{ font-size: 12px; word-break: break-all; }}
    .meta {{ color: #5f6368; font-size: 13px; }}
  </style>
</head>
<body>
  <h1>跨库性能对比报告</h1>
  <p class="meta">生成时间：{html.escape(now)} · 样本数：{len(reports)} · 测试时间见对比表</p>
  <h2>对比表</h2>
  <table>
    <thead>
      <tr>
        <th>库 / 标签</th><th>数据库</th><th>压测场景</th><th>类型</th>
        <th>并发</th><th>端点</th><th>初始化时长</th><th>初始化数据量</th>
        <th>峰值 TPS（仅成功）</th><th>平均 TPS（仅成功）</th>
        <th>平均 tpmC（仅成功）</th><th>Overall tpmC</th>
        <th>失败数（驱动）</th><th>失败率（驱动）</th>
        <th>平均 SQL ops/s</th><th>峰值 SQL ops/s</th>
        <th>SELECT/INSERT/UPDATE/DELETE avg</th>
        <th>语句延迟 Max avg/peak ms</th><th>语句条数</th>
        <th>RTO</th><th>RPO(行)</th><th>校验</th><th>故障类型</th>
        <th>结论</th><th>单库报告</th>
      </tr>
    </thead>
    <tbody>
      {"".join(rows_html)}
    </tbody>
  </table>
  {overlay_block}
  {per_block}
  {host_section}
  {dir_section}
  {hw_section}
  {stmt_section}
  <h2>说明</h2>
  <ul>
    <li>压力报告以峰值/平均 TPS 为主；TPC-C 另含峰值/平均 tpmC（≡ NOPM）；稳态/HA 报告另含 RTO/RPO。</li>
    <li>SQL ops / 延迟来自单库 <code>driver_sql.json</code>（发压端 Monitor 指标）。</li>
    <li>主机资源 / 目录占用来自 <code>host_metrics/</code> 与 <code>datadir_size.json</code>。</li>
    <li>语句统计来自单库 <code>statements.json</code>；无 sidecar 时「语句条数」为 0。</li>
    <li>对比 JSON：<code>compare.json</code>（含 run_id / source_ref / ha / 语句延迟）；批量证据：<code>evidence_bundle.json</code>。</li>
    <li>单库导出：<code>evidence.json</code>（由 generate_ha_report.py 或 export_evidence.py 生成）。</li>
  </ul>
</body>
</html>
"""


def rewrite_md_links(md: str, reports: List[Dict[str, Any]], out_dir: Path) -> str:
    """Replace absolute report links with paths relative to out_dir when possible."""
    for r in reports:
        if not r.get("html"):
            continue
        try:
            rel = Path(r["html"]).resolve().relative_to(out_dir.resolve())
            abs_s = str(Path(r["html"]).resolve())
            md = md.replace(f"]({abs_s})", f"]({rel.as_posix()})")
        except ValueError:
            # different roots — keep absolute
            pass
    return md


def main(argv: Optional[List[str]] = None) -> int:
    ap = argparse.ArgumentParser(description="Compare multiple habench single-experiment reports")
    ap.add_argument(
        "--inputs",
        required=True,
        help="Comma-separated report directories (each with report.md)",
    )
    ap.add_argument("--labels", default=None, help="Comma-separated labels matching --inputs")
    ap.add_argument("-o", "--out", required=True, help="Output directory for compare.md / compare.html")
    ap.add_argument(
        "--overlay",
        action="store_true",
        help="Try to plot TPS overlay from tps_series.json in each input dir",
    )
    ap.add_argument(
        "--overlay-smooth-window",
        type=int,
        default=None,
        help="Moving-average window (odd samples) for overlay; default ~1 minute of points",
    )
    ap.add_argument(
        "--overlay-raw",
        action="store_true",
        help="Plot raw TPS only (disable smoothing)",
    )
    ap.add_argument("--title", default=None, help="Optional title override (unused; reserved)")
    args = ap.parse_args(argv)

    dirs = parse_inputs(args.inputs)
    labels = parse_labels(args.labels, len(dirs), dirs)
    reports = [load_report(d, lab) for d, lab in zip(dirs, labels)]

    out_dir = Path(args.out).expanduser().resolve()
    out_dir.mkdir(parents=True, exist_ok=True)

    overlay_png: Optional[Path] = None
    overlay_rel: Optional[str] = None
    if args.overlay:
        overlay_png = out_dir / "tps_overlay.png"
        if plot_overlay(
            overlay_png,
            reports,
            smooth=not args.overlay_raw,
            smooth_window=args.overlay_smooth_window,
        ):
            overlay_rel = "tps_overlay.png"
        else:
            overlay_png = None
            print(
                "note: no overlay (need tps_series.json in inputs); per-run PNGs still embedded in HTML",
                file=sys.stderr,
            )

    md = build_markdown(reports, overlay_rel)
    md = rewrite_md_links(md, reports, out_dir)
    (out_dir / "compare.md").write_text(md, encoding="utf-8")
    html_doc = build_html(reports, overlay_png, md)
    (out_dir / "compare.html").write_text(html_doc, encoding="utf-8")

    summary = {
        "schema_version": 1,
        "generated_at": datetime.now(TZ_LOCAL).isoformat(),
        "rows": [
            {
                "label": r["label"],
                "run_id": r.get("run_id") or r["experiment_id"],
                "source_ref": r.get("source_ref") or "",
                "benchmark_scenario": r.get("benchmark_scenario") or r.get("scenario"),
                "db_name": r["db_name"],
                "db_version": r.get("db_version") or "",
                "experiment_id": r["experiment_id"],
                "test_time": r.get("test_time") or "—",
                "steady_tps": r["steady_tps"],
                "tps_avg": r["tps_avg"],
                "tps_max": r["tps_max"],
                "tps_min": r["tps_min"],
                "tpmc_avg": r.get("tpmc_avg"),
                "tpmc_max": r.get("tpmc_max"),
                "sql_ops_avg": (r.get("sql") or {}).get("ops_avg"),
                "sql_ops_max": (r.get("sql") or {}).get("ops_max"),
                "sql_select_avg": (r.get("sql") or {}).get("select_avg"),
                "sql_insert_avg": (r.get("sql") or {}).get("insert_avg"),
                "sql_update_avg": (r.get("sql") or {}).get("update_avg"),
                "sql_delete_avg": (r.get("sql") or {}).get("delete_avg"),
                "sql_lat_max_avg_ms": (r.get("sql") or {}).get("lat_max_avg"),
                "sql_lat_max_peak_ms": (r.get("sql") or {}).get("lat_max_peak"),
                "statement_count": (r.get("statements") or {}).get("count") or 0,
                "statement_top": (r.get("statements") or {}).get("top") or [],
                "ha": r.get("ha") or {},
                "hardware": r.get("hardware_export") or {},
                "conclusion": r["conclusion"],
                "report_dir": str(r["dir"]),
            }
            for r in reports
        ],
    }
    (out_dir / "compare.json").write_text(
        json.dumps(summary, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    bundle = []
    for r in reports:
        ev = load_evidence(Path(r["dir"]))
        if ev:
            bundle.append(ev)
    if bundle:
        (out_dir / "evidence_bundle.json").write_text(
            json.dumps(bundle, ensure_ascii=False, indent=2) + "\n",
            encoding="utf-8",
        )

    print(f"wrote {out_dir / 'compare.html'}")
    print(f"wrote {out_dir / 'compare.md'}")
    print(f"wrote {out_dir / 'compare.json'}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
