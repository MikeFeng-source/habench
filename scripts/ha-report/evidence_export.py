#!/usr/bin/env python3
"""Build canonical habench experiment evidence for dbaMode / compare export.

Writes evidence.json beside report.md with:
  run_id, source_ref, benchmark_scenario, performance (TPS + statement latency),
  hardware, ha (rto/rpo/verify/fault_type).

Used by generate_ha_report.py (auto) and export_evidence.py (CLI).
"""

from __future__ import annotations

import json
import re
from datetime import datetime, timezone, timedelta
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

SCHEMA_VERSION = 1
TZ_LOCAL = timezone(timedelta(hours=8))

try:
    from db_client_meta import build_client_meta, find_repo_root, normalize_product_name
except ImportError:  # pragma: no cover
    import sys

    _here = Path(__file__).resolve().parent
    if str(_here) not in sys.path:
        sys.path.insert(0, str(_here))
    from db_client_meta import build_client_meta, find_repo_root, normalize_product_name

_FAULT_TYPE_RE = re.compile(r"^\s*#\s*fault_type:\s*(\S+)", re.M | re.I)


def num(v: Any, default: float = -1.0) -> float:
    try:
        if v is None or v == "":
            return default
        return float(v)
    except (TypeError, ValueError):
        return default


def fmt_ts(ms: Any) -> str:
    try:
        t = int(float(ms))
    except (TypeError, ValueError):
        return "—"
    if t <= 0:
        return "—"
    if t < 1_000_000_000_000:
        t *= 1000
    dt = datetime.fromtimestamp(t / 1000.0, TZ_LOCAL)
    return dt.strftime("%Y-%m-%d %H:%M:%S %z")


def parse_run_id_datetime(run_id: str) -> Optional[datetime]:
    """Parse trailing YYYYMMDDHHmmss from experiment / run id."""
    m = re.search(r"(?<!\d)(\d{14})$", str(run_id or "").strip())
    if not m:
        return None
    try:
        return datetime.strptime(m.group(1), "%Y%m%d%H%M%S").replace(tzinfo=TZ_LOCAL)
    except ValueError:
        return None


def resolve_experiment_test_window(exp: dict) -> Dict[str, Any]:
    """Wall-clock test window for distinguishing same-scene reruns.

    Priority: timeline (STEADY→COMPLETED preferred) → run_id timestamp.
    Never use report generation time as the test time.
    """
    timeline = exp.get("timeline") or []
    start_ms: Optional[float] = None
    end_ms: Optional[float] = None
    steady_ms: Optional[float] = None
    completed_ms: Optional[float] = None
    for ev in timeline:
        if not isinstance(ev, dict):
            continue
        try:
            ts = float(ev.get("ts") or 0)
        except (TypeError, ValueError):
            continue
        if ts <= 0:
            continue
        if start_ms is None or ts < start_ms:
            start_ms = ts
        if end_ms is None or ts > end_ms:
            end_ms = ts
        phase = str(ev.get("phase") or "").upper()
        if phase == "STEADY" and (steady_ms is None or ts < steady_ms):
            steady_ms = ts
        if phase in ("COMPLETED", "INTERRUPTED") and (
            completed_ms is None or ts > completed_ms
        ):
            completed_ms = ts

    source = ""
    win_start: Optional[float] = None
    win_end: Optional[float] = None
    if steady_ms is not None or completed_ms is not None or start_ms is not None:
        source = "timeline"
        win_start = steady_ms if steady_ms is not None else start_ms
        win_end = completed_ms if completed_ms is not None else end_ms
    if win_start is None:
        rid = str(exp.get("experiment_id") or exp.get("name") or "")
        dt = parse_run_id_datetime(rid)
        if dt is not None:
            source = "run_id"
            win_start = dt.timestamp() * 1000.0
            win_end = win_start

    started = fmt_ts(win_start) if win_start is not None else "—"
    ended = fmt_ts(win_end) if win_end is not None else "—"
    if started == "—" and ended == "—":
        display = "—"
    elif ended in ("—", started):
        display = started
    else:
        display = f"{started} ~ {ended}"

    return {
        "started": started,
        "ended": ended,
        "display": display,
        "source": source or "unknown",
        "started_ms": win_start,
        "ended_ms": win_end,
    }


def repo_relative(path: str, repo_root: Optional[Path] = None) -> str:
    if not path:
        return ""
    p = Path(path).expanduser().resolve()
    if repo_root is None:
        for cand in [Path.cwd(), *Path(__file__).resolve().parents]:
            if (cand / "pom.xml").is_file():
                repo_root = cand
                break
    if repo_root and p.is_file():
        try:
            return str(p.relative_to(repo_root.resolve()))
        except ValueError:
            pass
    return str(p)


def parse_fault_type_from_yaml(path: Optional[str]) -> str:
    if not path:
        return ""
    p = Path(path)
    if not p.is_file():
        return ""
    try:
        text = p.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return ""
    m = _FAULT_TYPE_RE.search(text)
    return m.group(1).strip() if m else ""


def parse_fault_type_from_exp(exp: dict) -> str:
    chaos = exp.get("chaos") or {}
    scenario = str(chaos.get("scenario") or "").strip()
    mode = str(chaos.get("mode") or "").strip().lower()
    if not exp.get("chaos_enabled") or mode in ("", "noop", "none", "false"):
        return ""
    if scenario:
        return scenario
    if mode == "command":
        return "node-process"
    return mode or ""


def benchmark_scenario_label(exp: dict, workload: Optional[dict] = None) -> str:
    """Human-readable 压测场景 (replaces raw driver_type in reports/export)."""
    w = workload or exp.get("workload") or {}
    dt = str(exp.get("driver_type") or w.get("driver_type") or "").lower()
    kind = str(exp.get("test_kind") or "").lower()
    gov = exp.get("governor") or {}
    limited = bool(gov.get("enabled")) and num(gov.get("targetTps") or gov.get("target_tps")) > 0
    ha = bool(exp.get("chaos_enabled"))

    if dt == "sysbench":
        mix = w.get("mix_summary") or ""
        base = "Sysbench OLTP"
        if mix:
            base = f"{base}（{mix}）"
        if ha and not limited:
            return f"{base} · 稳态/HA"
        if ha or limited:
            return f"{base} · 稳态/HA"
        if kind == "stress" or not limited:
            return f"{base} · 压力"
        return f"{base} · 稳态"
    if dt == "tpcc":
        wh = w.get("warehouses") or w.get("init_seed_warehouses")
        suffix = f" · wh={wh}" if wh else ""
        if ha or limited:
            return f"TPC-C · 稳态/HA{suffix}"
        return f"TPC-C · 压力{suffix}"
    if dt == "tsbs":
        uc = w.get("use_case") or "cpu-only"
        if ha:
            return f"TSBS 时序写入（{uc}）· 稳态/HA"
        return f"TSBS 时序写入（{uc}）· 压力"
    if dt:
        return dt
    return "—"


def statement_latency_summary(
    statements: Optional[List[dict]],
    sql_stats: Optional[dict],
) -> Dict[str, Any]:
    rows = statements or []
    top: List[dict] = []
    for r in sorted(rows, key=lambda x: float(x.get("serviceLatMs") or 0), reverse=True)[:15]:
        q = str(r.get("query") or r.get("id") or "")
        if len(q) > 160:
            q = q[:157] + "..."
        top.append(
            {
                "statement_type": str(r.get("statementType") or "—"),
                "count": int(num(r.get("count"), 0)),
                "failed": int(num(r.get("failedCount"), 0)),
                "service_lat_ms": float(num(r.get("serviceLatMs"), 0)),
                "rows_mean": float(num(r.get("rowsMean"), 0)),
                "query": q,
            }
        )
    stats = sql_stats or {}
    return {
        "statement_count": len(rows),
        "top_statements": top,
        "sql_ops_avg": stats.get("ops_avg"),
        "sql_ops_max": stats.get("ops_max"),
        "sql_lat_max_avg_ms": stats.get("lat_max_avg"),
        "sql_lat_max_peak_ms": stats.get("lat_max_peak"),
    }


def extract_ha_block(exp: dict, experiment_yaml: str = "") -> Dict[str, Any]:
    report = exp.get("report") or {}
    verify = exp.get("verify") or {}
    chaos = exp.get("chaos") or {}
    mode = str(chaos.get("mode") or "").lower()
    enabled = bool(exp.get("chaos_enabled")) and mode not in ("", "noop", "none", "false")

    rto_ms = num(report.get("rto_ms"), -1)
    if rto_ms < 0:
        cycles = report.get("cycle_rto_ms") or []
        if cycles:
            rto_ms = max(num(x) for x in cycles if x is not None)

    node_restart_ms = num(report.get("node_restart_ms"), -1)
    if node_restart_ms < 0:
        cycles = report.get("cycle_node_restart_ms") or []
        if cycles:
            node_restart_ms = max(num(x) for x in cycles if x is not None)

    verify_passed = verify.get("passed")
    if verify_passed is None:
        verify_passed = report.get("verify_passed")

    fault_type = parse_fault_type_from_yaml(experiment_yaml) or parse_fault_type_from_exp(exp)

    return {
        "enabled": enabled,
        "fault_type": fault_type or ("" if not enabled else "unknown"),
        "chaos_mode": mode or "",
        "chaos_scenario": str(chaos.get("scenario") or ""),
        "rto_ms": None if rto_ms < 0 else rto_ms,
        "rto_worst_ms": None if rto_ms < 0 else rto_ms,
        "node_restart_ms": None if node_restart_ms < 0 else node_restart_ms,
        "cycle_rto_ms": report.get("cycle_rto_ms") or [],
        "cycle_node_restart_ms": report.get("cycle_node_restart_ms") or [],
        "rpo_requests": num(report.get("rpo_requests"), 0),
        "rpo_data_rows": num(report.get("rpo_data_rows"), 0),
        "rpo_window": report.get("rpo_window") or "",
        "accounted_inserts": num(report.get("accounted_inserts"), 0),
        "verify_passed": verify_passed,
        "verify_message": str(verify.get("message") or report.get("verify_message") or ""),
        "insert_ha_verify": bool(exp.get("insert_ha_verify")),
    }


def extract_hardware_block(meta: dict) -> Dict[str, Any]:
    db = meta.get("database") or {}
    nodes: List[dict] = []
    for n in meta.get("nodes") or []:
        if isinstance(n, dict):
            nodes.append(
                {
                    "host": n.get("host") or "",
                    "cpu": n.get("cpu") or "",
                    "memory": n.get("memory") or n.get("mem") or "",
                    "disk": n.get("disk") or "",
                }
            )
    collected = meta.get("_collected_hw") or []
    for c in collected:
        if isinstance(c, dict) and c.get("host"):
            nodes.append(
                {
                    "host": c.get("host"),
                    "cpu": c.get("cpu") or "",
                    "memory": c.get("memory") or "",
                    "disk": c.get("disk") or "",
                    "kernel": c.get("kernel") or "",
                }
            )
    return {
        "database_name": db.get("name") or "",
        "database_version": db.get("version") or "",
        "database_version_source": db.get("version_source") or "",
        "nodes": nodes,
        "node_count": len(nodes),
    }


def extract_client_block(meta: dict, exp: dict, repo_root: Optional[Path] = None) -> Dict[str, Any]:
    """JDBC / HTTP client metadata for evidence.json."""
    if isinstance(meta.get("_client"), dict) and meta["_client"]:
        return dict(meta["_client"])
    db = meta.get("database") or {}
    product = normalize_product_name(str(db.get("name") or "")) or str(db.get("name") or "")
    return build_client_meta(
        product,
        exp.get("environment") or {},
        db_version=str(db.get("version") or ""),
        version_source=str(db.get("version_source") or ""),
        repo_root=repo_root or find_repo_root(),
    )


def build_evidence(
    exp: dict,
    meta: Optional[dict] = None,
    tps_stats: Optional[dict] = None,
    nopm_stats: Optional[dict] = None,
    tpcc_success: Optional[dict] = None,
    sql_bundle: Optional[dict] = None,
    statements: Optional[List[dict]] = None,
    experiment_yaml: str = "",
    repo_root: Optional[Path] = None,
) -> Dict[str, Any]:
    meta = meta or {}
    workload = exp.get("workload") or {}
    tps_stats = tps_stats or {}
    nopm_stats = nopm_stats or {}
    sql_stats = (sql_bundle or {}).get("stats") or {}

    exp_id = str(exp.get("experiment_id") or exp.get("name") or "")
    name = str(exp.get("name") or exp_id)
    yaml_path = experiment_yaml or str(exp.get("source_yaml_path") or "")
    source_ref = repo_relative(yaml_path, repo_root) if yaml_path else ""
    root = repo_root or find_repo_root()
    client = extract_client_block(meta, exp, repo_root=root)
    # Keep hardware.database_* aligned with client block.
    hw = extract_hardware_block(meta)
    if client.get("database_name") and not hw.get("database_name"):
        hw["database_name"] = client["database_name"]
    if client.get("database_version"):
        hw["database_version"] = client["database_version"]
    if client.get("database_version_source"):
        hw["database_version_source"] = client.get("database_version_source")
    tw = meta.get("_test_window") if isinstance(meta.get("_test_window"), dict) else None
    if not tw or not tw.get("display") or tw.get("display") == "—":
        tw = resolve_experiment_test_window(exp)

    return {
        "schema_version": SCHEMA_VERSION,
        "exported_at": datetime.now(TZ_LOCAL).isoformat(),
        "tool": "habench",
        "run_id": exp_id,
        "source_ref": source_ref,
        "experiment_name": name,
        "benchmark_scenario": benchmark_scenario_label(exp, workload),
        "test_kind": str(exp.get("test_kind") or ""),
        "driver_type": str(exp.get("driver_type") or workload.get("driver_type") or ""),
        "phase": str(exp.get("phase") or ""),
        "test_started_at": tw.get("started") or "—",
        "test_ended_at": tw.get("ended") or "—",
        "test_time_display": tw.get("display") or "—",
        "test_time_source": tw.get("source") or "unknown",
        "scenario": {
            "label": benchmark_scenario_label(exp, workload),
            "test_kind": str(exp.get("test_kind") or ""),
            "driver_type": str(exp.get("driver_type") or workload.get("driver_type") or ""),
            "chaos_enabled": bool(exp.get("chaos_enabled")),
            "primary_metric": (
                "rows_per_sec"
                if str(exp.get("driver_type") or workload.get("driver_type") or "").lower()
                == "tsbs"
                else "tps"
            ),
            "primary_metric_note": (
                "TSBS rows/s (not OLTP transaction TPS); SQL ops often << rows/s under batch writes"
                if str(exp.get("driver_type") or workload.get("driver_type") or "").lower()
                == "tsbs"
                else ""
            ),
        },
        "hardware": hw,
        "client": client,
        "performance": {
            "steady_tps": num(exp.get("steady_tps") or (exp.get("report") or {}).get("steady_tps"), 0),
            "tps_avg": tps_stats.get("avg"),
            "tps_max": tps_stats.get("max"),
            "tps_min": tps_stats.get("min"),
            "tps_success_avg": tpcc_success.get("success_tps_avg") if tpcc_success else None,
            "tps_success_max": tpcc_success.get("success_tps_max") if tpcc_success else None,
            "tpmc_avg": nopm_stats.get("avg"),
            "tpmc_max": nopm_stats.get("max"),
            "tpmc_success_avg": tpcc_success.get("success_tpmc_avg") if tpcc_success else None,
            "tpmc_overall": tpcc_success.get("success_tpmc_overall") if tpcc_success else None,
            "failed_transactions_driver": tpcc_success.get("driver_total_errors") if tpcc_success else None,
            "failed_transactions_measurement": (
                tpcc_success.get("measurement_failed_transactions") if tpcc_success else None
            ),
            "statement_latency": statement_latency_summary(statements, sql_stats),
        },
        "ha": extract_ha_block(exp, experiment_yaml=yaml_path),
    }


def write_evidence_file(path: Path, evidence: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(evidence, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def load_json_file(path: Path) -> Optional[dict]:
    if not path.is_file():
        return None
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
        return data if isinstance(data, dict) else None
    except (OSError, json.JSONDecodeError):
        return None


def load_evidence_from_report_dir(report_dir: Path) -> Optional[dict]:
    for name in ("evidence.json", "current.json", "report.json"):
        data = load_json_file(report_dir / name)
        if data and data.get("run_id"):
            return data
        if data and data.get("experiment_id") and name != "evidence.json":
            # legacy current.json — not yet evidence schema
            return None
    ev = load_json_file(report_dir / "evidence.json")
    return ev


def rebuild_evidence_from_report_dir(report_dir: Path, repo_root: Optional[Path] = None) -> Optional[dict]:
    """Best-effort rebuild when only current.json + sidecars exist."""
    exp = load_json_file(report_dir / "current.json") or load_json_file(report_dir / "report.json")
    if not exp:
        return None
    tps_stats = load_json_file(report_dir / "tps_stats.json") or {}
    nopm_stats = load_json_file(report_dir / "nopm_stats.json") or {}
    sql_bundle = load_json_file(report_dir / "driver_sql.json") or {}
    stmt_file = load_json_file(report_dir / "statements.json") or {}
    statements = stmt_file.get("rows") if isinstance(stmt_file, dict) else stmt_file
    if not isinstance(statements, list):
        statements = []
    yaml_hint = str(exp.get("source_yaml_path") or "")
    meta = {"database": {}}
    return build_evidence(
        exp=exp,
        meta=meta,
        tps_stats=tps_stats if tps_stats else None,
        nopm_stats=nopm_stats if nopm_stats else None,
        sql_bundle={"stats": sql_bundle.get("stats")} if sql_bundle else None,
        statements=statements,
        experiment_yaml=yaml_hint,
        repo_root=repo_root,
    )
