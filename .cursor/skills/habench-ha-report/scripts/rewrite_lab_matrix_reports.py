#!/usr/bin/env python3
"""Offline rewrite of lab-matrix archive reports (metadata + TSBS semantics).

Skips:
  - A7 InfluxDB (temporarily unused)
  - A4 OceanBase / CockroachDB / Yugabyte (not complete; do not touch)

Usage (from habench root):
  python3 scripts/ha-report/rewrite_lab_matrix_reports.py
"""

from __future__ import annotations

import json
import re
import subprocess
import sys
from datetime import datetime, timezone, timedelta
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

ROOT = Path(__file__).resolve().parents[2]
ARCHIVE = ROOT / "generated" / "lab-matrix-archive"
REPORTS = ARCHIVE / "reports-latest"
COMPARES = ARCHIVE / "compares"
GEN = ROOT / "scripts" / "ha-report" / "generate_ha_report.py"
CMP = ROOT / "scripts" / "ha-report" / "generate_compare_report.py"
TZ = timezone(timedelta(hours=8))

sys.path.insert(0, str(Path(__file__).resolve().parent))
from db_client_meta import normalize_product_name  # noqa: E402

# suite -> (label, run_id) in desired compare order
TARGETS: Dict[str, List[Tuple[str, str]]] = {
    "a3": [
        ("PostgreSQL-wh50", "tpcc-postgresql-wh50-stress-1h-20260922003204"),
        ("MySQL-wh50", "tpcc-mysql-wh50-stress-1h-20260922015005"),
        ("TiDB-wh50", "tpcc-tidb-wh50-stress-1h-20260922060936"),
        ("PostgreSQL-wh100", "tpcc-postgresql-wh100-stress-1h-20260923021353"),
        ("MySQL-wh100", "tpcc-mysql-wh100-stress-1h-20260923065732"),
        ("TiDB-wh100", "tpcc-tidb-wh100-stress-1h-20260923081253"),
    ],
    "a5": [
        ("PostgreSQL", "sysbench-postgresql-stress-64-1h-20260924074138"),
        ("MySQL", "sysbench-mysql-stress-64-1h-20260924085503"),
        ("TiDB", "sysbench-tidb-stress-64-1h-20260924100915"),
        ("KaiwuDB", "sysbench-kaiwudb-stress-64-1h-20260924112251"),
        ("OceanBase", "sysbench-oceanbase-stress-64-1h-20260924123653"),
        ("CockroachDB", "sysbench-cockroachdb-stress-64-1h-20260924135011"),
        ("Yugabyte", "sysbench-yugabyte-stress-64-1h-20260924150531"),
    ],
    "a6": [
        ("PostgreSQL", "sysbench-postgresql-stress-64-8h-20260924162004"),
        ("MySQL", "sysbench-mysql-stress-64-8h-20260925003621"),
        ("TiDB", "sysbench-tidb-stress-64-8h-20260925085251"),
        ("KaiwuDB", "sysbench-kaiwudb-stress-64-8h-20260925170937"),
        ("OceanBase", "sysbench-oceanbase-stress-64-8h-20260926012647"),
        ("CockroachDB", "sysbench-cockroachdb-stress-64-8h-20260926094303"),
        ("Yugabyte", "sysbench-yugabyte-stress-64-8h-20260926180038"),
    ],
    # A7 without InfluxDB
    "a7": [
        ("KaiwuDB-s1-w", "tsbs-kaiwudb-scenario-1-write-20260928065947"),
        ("KaiwuDB-s1-r", "tsbs-kaiwudb-scenario-1-read-20260928085819"),
        ("KaiwuDB-s2-w", "tsbs-kaiwudb-scenario-2-write-20260928091954"),
        ("KaiwuDB-s2-r", "tsbs-kaiwudb-scenario-2-read-20260928094240"),
        ("TDengine-s1-w", "tsbs-tdengine-scenario-1-write-20260928100536"),
        ("TDengine-s1-r", "tsbs-tdengine-scenario-1-read-20260928102712"),
        ("TDengine-s2-w", "tsbs-tdengine-scenario-2-write-20260928104844"),
        ("TDengine-s2-r", "tsbs-tdengine-scenario-2-read-20260928111203"),
        ("IoTDB-s1-w", "tsbs-iotdb-scenario-1-write-20260929000831"),
        ("IoTDB-s1-r", "tsbs-iotdb-scenario-1-read-20260929003012"),
        ("IoTDB-s2-w", "tsbs-iotdb-scenario-2-write-20260929005143"),
        ("IoTDB-s2-r", "tsbs-iotdb-scenario-2-read-20260929011530"),
    ],
}


def md_meta(text: str, label: str) -> Optional[str]:
    m = re.search(
        r"^\-\s*\*\*" + re.escape(label) + r"\*\*[：:]\s*(.+?)\s*$",
        text,
        re.M,
    )
    return m.group(1).strip().strip("`") if m else None


def md_cell(text: str, label: str) -> Optional[str]:
    m = re.search(rf"\|\s*{re.escape(label)}\s*\|\s*([^|]+)\|", text)
    return m.group(1).strip() if m else None


def parse_run_id_ts(run_id: str) -> Optional[datetime]:
    m = re.search(r"(\d{14})$", run_id)
    if not m:
        return None
    return datetime.strptime(m.group(1), "%Y%m%d%H%M%S").replace(tzinfo=TZ)


def infer_product(run_id: str, evidence: dict) -> str:
    hw = evidence.get("hardware") or {}
    name = str(hw.get("database_name") or "").strip()
    if name and name not in ("—", "-", "N/A"):
        return normalize_product_name(name) or name
    # from run id
    low = run_id.lower()
    for key, prod in [
        ("postgresql", "PostgreSQL"),
        ("mysql", "MySQL"),
        ("tidb", "TiDB"),
        ("kaiwudb", "KaiwuDB"),
        ("oceanbase", "OceanBase"),
        ("cockroach", "CockroachDB"),
        ("yugabyte", "YugabyteDB"),
        ("tdengine", "TDengine"),
        ("iotdb", "IoTDB"),
        ("influx", "InfluxDB"),
    ]:
        if key in low:
            return prod
    return normalize_product_name(evidence.get("experiment_name") or "") or "—"


def resolve_yaml(source_ref: str, run_id: str, driver: str) -> Optional[Path]:
    cands: List[Path] = []
    if source_ref:
        p = Path(source_ref)
        if not p.is_absolute():
            cands.append(ROOT / p)
        cands.append(p)
        # basename under archive yaml-snapshot
        cands.append(ARCHIVE / "yaml-snapshot" / p.name)
        # mirror layout
        if "sysbench" in source_ref:
            cands.append(ARCHIVE / "yaml-snapshot" / "sysbench-stress" / p.name)
        if "tpcc" in source_ref:
            cands.append(ARCHIVE / "yaml-snapshot" / "tpcc" / p.name)
        if "tsbs" in source_ref:
            cands.append(ARCHIVE / "yaml-snapshot" / "tsbs-scenarios" / p.name)
    # guess from run_id stem
    stem = re.sub(r"-\d{14}$", "", run_id)
    if driver == "sysbench":
        cands.append(ARCHIVE / "yaml-snapshot" / "sysbench-stress" / f"{stem}.yaml")
        cands.append(ROOT / "generated" / "compare" / "sysbench-stress" / f"{stem}.yaml")
        # 64-8h naming
        cands.append(ARCHIVE / "yaml-snapshot" / "sysbench-stress" / f"{stem}.yaml")
    if driver == "tpcc":
        cands.append(ARCHIVE / "yaml-snapshot" / "tpcc" / f"{stem}.yaml")
        cands.append(ROOT / "generated" / "compare" / "tpcc" / f"{stem}.yaml")
        # wh50 may only live under generated/compare
        cands.append(ROOT / "generated" / "compare" / "tpcc" / f"{stem}.yaml")
    if driver == "tsbs":
        cands.append(ARCHIVE / "yaml-snapshot" / "tsbs-scenarios" / f"{stem}.yaml")
        cands.append(ROOT / "generated" / "compare" / "tsbs-scenarios" / f"{stem}.yaml")
    # also search by basename under generated/compare
    if stem:
        for sub in ("sysbench-stress", "tpcc", "tsbs-scenarios"):
            cands.append(ROOT / "generated" / "compare" / sub / f"{stem}.yaml")
    for c in cands:
        if c.is_file():
            return c.resolve()
    return None


def load_yaml(path: Path) -> dict:
    try:
        import yaml  # type: ignore
    except ImportError:
        return {}
    try:
        doc = yaml.safe_load(path.read_text(encoding="utf-8")) or {}
    except OSError:
        return {}
    return doc.get("experiment") or doc if isinstance(doc, dict) else {}


def build_current(report_dir: Path) -> Tuple[dict, Optional[Path]]:
    ev = json.loads((report_dir / "evidence.json").read_text(encoding="utf-8"))
    # Preserve original performance once (first rewrite) for subsequent regenerations.
    snap_path = report_dir / "orig_performance.json"
    if not snap_path.is_file():
        perf0 = ev.get("performance") or {}
        if perf0.get("tps_avg") is not None or perf0.get("steady_tps"):
            snap_path.write_text(
                json.dumps(perf0, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
            )
    else:
        try:
            perf0 = json.loads(snap_path.read_text(encoding="utf-8"))
            # restore into working evidence view for tps_stats write below
            if isinstance(perf0, dict):
                ev.setdefault("performance", {})
                for k, v in perf0.items():
                    if ev["performance"].get(k) is None and v is not None:
                        ev["performance"][k] = v
        except (OSError, json.JSONDecodeError):
            pass
    md = (report_dir / "report.md").read_text(encoding="utf-8", errors="replace")
    run_id = str(ev.get("run_id") or report_dir.name)
    driver = str(ev.get("driver_type") or "").lower()
    name = str(ev.get("experiment_name") or re.sub(r"-\d{14}$", "", run_id))
    source_ref = str(ev.get("source_ref") or "")
    yaml_path = resolve_yaml(source_ref, run_id, driver)
    yexp = load_yaml(yaml_path) if yaml_path else {}

    product = infer_product(run_id, ev)
    perf = ev.get("performance") or {}
    ha = ev.get("ha") or {}
    hw = ev.get("hardware") or {}

    # connections from yaml
    conns = yexp.get("connections") or []
    env = {
        "connection_strategy": yexp.get("connectionStrategy")
        or yexp.get("connection_strategy")
        or "failover",
        "connections": conns,
        "chaos": (yexp.get("chaos") or {}),
    }
    # workload
    driver_block = (yexp.get("driver") or {})
    props = driver_block.get("propertiesFile") or ""
    sb = driver_block.get("sysbench") or {}
    ts = driver_block.get("tsbs") or {}
    phases = yexp.get("phases") or {}
    gov = yexp.get("governor") or {"enabled": False}

    workload: Dict[str, Any] = {"driver_type": driver}
    if driver == "sysbench":
        workload.update(
            {
                "threads": sb.get("threads"),
                "tables": sb.get("tables"),
                "table_size": sb.get("tableSize") or sb.get("table_size"),
                "table_prefix": sb.get("tablePrefix") or "sbtest",
                "recreate_schema": sb.get("recreateSchema"),
                "mix": sb.get("mix") or {},
                "mix_summary": "mixed OLTP",
            }
        )
    elif driver == "tpcc":
        workload.update(
            {
                "properties_file": props,
                "prepare_schema": True,
                "warehouses": None,
            }
        )
        m = re.search(r"wh[=_]?(\d+)", run_id, re.I) or re.search(r"wh(\d+)", name, re.I)
        if m:
            workload["warehouses"] = int(m.group(1))
        # also from scenario
        sc = str(ev.get("benchmark_scenario") or "")
        m2 = re.search(r"wh\s*=\s*(\d+)", sc, re.I)
        if m2:
            workload["warehouses"] = int(m2.group(1))
    elif driver == "tsbs":
        workload.update(
            {
                "workers": ts.get("workers") or 10,
                "tsbs_target": ts.get("target") or "",
                "use_case": ts.get("useCase") or ts.get("use_case") or "cpu-only",
                "run_queries": bool(ts.get("runQueries") or "read" in run_id),
            }
        )

    workload["phases"] = {
        "load_duration_sec": phases.get("loadDurationSec") or 0,
        "warming_up_sec": phases.get("warmingUpSec") or phases.get("warming_up_sec") or 0,
        "steady_sec": phases.get("steadySec") or phases.get("steady_sec") or 0,
    }

    # timeline from run_id + phase durations
    start = parse_run_id_ts(run_id)
    timeline = []
    if start:
        warm = int(workload["phases"].get("warming_up_sec") or 0)
        run = int(workload["phases"].get("steady_sec") or 0)
        t0 = int(start.timestamp() * 1000)
        timeline = [
            {"phase": "CREATED", "ts": t0, "message": "offline rewrite"},
            {"phase": "STEADY", "ts": t0 + warm * 1000, "message": "steady"},
            {
                "phase": "COMPLETED",
                "ts": t0 + (warm + max(run, 1)) * 1000,
                "message": "completed",
            },
        ]

    # Prefer existing tps from evidence
    steady = perf.get("steady_tps") or perf.get("tps_avg") or 0
    exp = {
        "experiment_id": run_id,
        "name": name,
        "driver_type": driver,
        "phase": str(ev.get("phase") or "COMPLETED"),
        "test_kind": str(ev.get("test_kind") or "stress"),
        "steady_tps": steady,
        "chaos_enabled": bool(ha.get("enabled")),
        "insert_ha_verify": bool(ha.get("insert_ha_verify")),
        "environment": env,
        "governor": {
            "enabled": bool(gov.get("enabled")),
            "targetTps": gov.get("targetTps") or gov.get("target_tps") or 0,
        },
        "workload": workload,
        "timeline": timeline,
        "report": {
            "steady_tps": steady,
            "verify_passed": ha.get("verify_passed"),
            "rto_ms": ha.get("rto_ms"),
            "rpo_data_rows": ha.get("rpo_data_rows"),
        },
        "source_yaml_path": str(yaml_path) if yaml_path else source_ref,
        "_rewrite_product": product,
        "_rewrite_db_version": hw.get("database_version") or "",
    }

    # Write tps_stats sidecar from evidence for offline regen charts/tables
    if perf.get("tps_avg") is not None:
        stats = {
            "avg": perf.get("tps_avg"),
            "max": perf.get("tps_max"),
            "min": perf.get("tps_min"),
            "n": 1,
        }
        (report_dir / "tps_stats.json").write_text(
            json.dumps(stats, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
        )

    # statements from evidence statement_latency top if no statements.json
    if not (report_dir / "statements.json").is_file():
        top = ((perf.get("statement_latency") or {}).get("top_statements")) or []
        if top:
            (report_dir / "statements.json").write_text(
                json.dumps({"rows": top}, ensure_ascii=False, indent=2) + "\n",
                encoding="utf-8",
            )

    return exp, yaml_path


def rewrite_one(run_id: str) -> Path:
    report_dir = REPORTS / run_id
    if not report_dir.is_dir():
        raise FileNotFoundError(report_dir)
    if not (report_dir / "evidence.json").is_file():
        raise FileNotFoundError(report_dir / "evidence.json")

    exp, yaml_path = build_current(report_dir)
    cur_path = report_dir / "current.json"
    cur_path.write_text(json.dumps(exp, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    # meta hint for lab version / product when SSH missing
    meta = {
        "database": {
            "name": exp.get("_rewrite_product") or "",
            "version": exp.get("_rewrite_db_version") or "",
            "version_source": "lab_matrix" if not exp.get("_rewrite_db_version") else "evidence",
        }
    }
    meta_path = report_dir / "_rewrite_meta.yaml"
    try:
        import yaml  # type: ignore

        meta_path.write_text(yaml.safe_dump(meta, allow_unicode=True), encoding="utf-8")
    except Exception:
        meta_path.write_text(json.dumps(meta, ensure_ascii=False), encoding="utf-8")

    cmd = [
        sys.executable,
        str(GEN),
        "--from-json",
        str(cur_path),
        "--ui-url",
        "http://127.0.0.1:8080",
        "--meta",
        str(meta_path),
        "-o",
        str(report_dir / "report.md"),
        "--no-chart",
    ]
    if yaml_path:
        cmd.extend(["--experiment-yaml", str(yaml_path)])

    print("REWRITE", run_id, flush=True)
    r = subprocess.run(cmd, cwd=str(ROOT), capture_output=True, text=True)
    if r.returncode != 0:
        print(r.stdout)
        print(r.stderr, file=sys.stderr)
        raise SystemExit(f"generate_ha_report failed for {run_id}: {r.returncode}")
    return report_dir


def rebuild_compare(suite: str, items: List[Tuple[str, str]]) -> None:
    inputs = ",".join(str(REPORTS / rid) for _, rid in items)
    labels = ",".join(lab for lab, _ in items)
    out = COMPARES / suite
    out.mkdir(parents=True, exist_ok=True)
    cmd = [
        sys.executable,
        str(CMP),
        "--inputs",
        inputs,
        "--labels",
        labels,
        "-o",
        str(out),
    ]
    print("COMPARE", suite, flush=True)
    r = subprocess.run(cmd, cwd=str(ROOT), capture_output=True, text=True)
    print(r.stdout)
    if r.returncode != 0:
        print(r.stderr, file=sys.stderr)
        raise SystemExit(f"compare failed for {suite}")


def main() -> None:
    note = ARCHIVE / "REWRITE-NOTES.md"
    lines = [
        f"# Lab matrix report rewrite",
        f"",
        f"- time: {datetime.now(TZ).isoformat()}",
        f"- skipped: A7 InfluxDB; A4 OceanBase / CockroachDB / Yugabyte (incomplete — not rewritten)",
        f"- included: A3, A5, A6, A7 (KaiwuDB/TDengine/IoTDB only)",
        f"",
    ]
    for suite, items in TARGETS.items():
        for lab, rid in items:
            rewrite_one(rid)
            lines.append(f"- rewritten `{suite}` / {lab}: `{rid}`")
        rebuild_compare(suite, items)
        lines.append(f"- compare rebuilt: `compares/{suite}/`")
    note.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("DONE", note)


if __name__ == "__main__":
    main()
