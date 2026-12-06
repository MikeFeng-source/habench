#!/usr/bin/env python3
"""Fetch habench Console experiment APIs and write a Markdown HA test report."""

from __future__ import annotations

import argparse
import base64
import html
import json
import re
import shutil
import subprocess
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone, timedelta
from pathlib import Path
from typing import Any, Dict, List, Optional, Sequence, Tuple
from urllib.parse import urlparse

try:
    import yaml  # type: ignore
except ImportError:  # pragma: no cover
    yaml = None

try:
    from evidence_export import (
        benchmark_scenario_label,
        build_evidence,
        resolve_experiment_test_window,
        write_evidence_file,
    )
    from db_client_meta import (
        apply_lab_version_fallback,
        build_client_meta,
        client_meta_report_rows,
        find_repo_root,
        normalize_product_name,
    )
except ImportError:  # pragma: no cover
    _ev_dir = Path(__file__).resolve().parent
    if str(_ev_dir) not in sys.path:
        sys.path.insert(0, str(_ev_dir))
    from evidence_export import (
        benchmark_scenario_label,
        build_evidence,
        resolve_experiment_test_window,
        write_evidence_file,
    )
    from db_client_meta import (
        apply_lab_version_fallback,
        build_client_meta,
        client_meta_report_rows,
        find_repo_root,
        normalize_product_name,
    )

TZ_LOCAL = timezone(timedelta(hours=8))

PHASE_LABELS = {
    "CREATED": "已创建",
    "PREPARING": "准备中",
    "WARMING_UP": "预热",
    "STEADY": "稳态基线",
    "FAULT_INJECTING": "故障注入",
    "DEGRADED": "业务跌落",
    "RECOVERING": "恢复中",
    "STEADY_POST": "恢复后稳态",
    "VERIFYING": "一致性验证（RPO 会计）",
    "COMPLETED": "已完成",
    "FAILED": "失败",
}


def normalize_base(ui_url: str) -> str:
    raw = (ui_url or "").strip()
    if not raw:
        raise SystemExit("empty --ui-url")
    if "#" in raw:
        raw = raw.split("#", 1)[0]
    raw = raw.rstrip("/")
    parsed = urlparse(raw if "://" in raw else "http://" + raw)
    if not parsed.scheme or not parsed.netloc:
        raise SystemExit(f"invalid UI url: {ui_url}")
    return f"{parsed.scheme}://{parsed.netloc}"


def http_get_json(url: str, token: Optional[str] = None, timeout: float = 30.0) -> Any:
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
        headers["X-Habench-Token"] = token
    req = urllib.request.Request(url, headers=headers, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        body = e.read().decode("utf-8", errors="replace")
        raise SystemExit(f"GET {url} failed: HTTP {e.code}: {body[:300]}") from e
    except urllib.error.URLError as e:
        raise SystemExit(f"GET {url} failed: {e}") from e


def http_post_json(url: str, body: dict, token: Optional[str] = None, timeout: float = 60.0) -> Any:
    data = json.dumps(body).encode("utf-8")
    headers = {"Accept": "application/json", "Content-Type": "application/json;charset=UTF-8"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
        headers["X-Habench-Token"] = token
    req = urllib.request.Request(url, data=data, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        body_txt = e.read().decode("utf-8", errors="replace")
        raise SystemExit(f"POST {url} failed: HTTP {e.code}: {body_txt[:300]}") from e
    except urllib.error.URLError as e:
        raise SystemExit(f"POST {url} failed: {e}") from e


def num(v: Any, default: float = 0.0) -> float:
    if isinstance(v, (int, float)):
        return float(v)
    return default


def default_ssh_port() -> int:
    import os

    raw = os.environ.get("HAB_SSH_PORT", "").strip()
    if raw.isdigit():
        return int(raw)
    return 2233


def resolve_ssh_port(chaos_env: dict) -> int:
    """Prefer explicit YAML port; treat legacy JVM default 22 as lab 2233."""
    lab = default_ssh_port()
    raw = (chaos_env or {}).get("ssh_port")
    if raw is None or raw == "":
        return lab
    p = int(num(raw, lab))
    if p == 22 and lab != 22:
        return lab
    return p if p > 0 else lab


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


def fmt_duration_ms(ms: Any) -> str:
    try:
        v = float(ms)
    except (TypeError, ValueError):
        return "—"
    if v < 0:
        return "—"
    if v < 1000:
        return f"{v:.0f} ms"
    if v < 60_000:
        return f"{v / 1000:.1f} s"
    return f"{v / 60_000:.2f} min"


def phase_label(phase: Optional[str]) -> str:
    if not phase:
        return "—"
    return PHASE_LABELS.get(phase, phase)


def is_ha_report(exp: dict) -> bool:
    """True when chaos fault injection is enabled (steady + HA)."""
    if not exp.get("chaos_enabled"):
        return False
    chaos = exp.get("chaos") or {}
    mode = str(chaos.get("mode") or "").lower()
    return mode not in ("", "noop", "none", "false")


def driver_type_of(exp: dict, workload: Optional[dict] = None) -> str:
    w = workload if workload is not None else (exp.get("workload") or {})
    return str(exp.get("driver_type") or w.get("driver_type") or "").lower()


def is_tsbs_report(exp: dict, workload: Optional[dict] = None) -> bool:
    return driver_type_of(exp, workload) == "tsbs"


def throughput_metric_vocab(exp: dict, workload: Optional[dict] = None) -> Dict[str, str]:
    """Display vocabulary for the primary rate series (OLTP TPS vs TSBS rows/s)."""
    if is_tsbs_report(exp, workload):
        return {
            "unit": "rows/s",
            "avg_label": "平均 rows/s（窗口 · TSBS 行吞吐）",
            "peak_label": "峰值 rows/s（窗口 max）",
            "min_label": "最低 rows/s（窗口 min）",
            "none_label": "窗口 rows/s",
            "chart_ylabel": "rows/s",
            "chart_title_prefix": "TSBS rows/s",
            "chart_caption": "行吞吐时序（rows/s）",
            "window_cell": "窗口 rows/s 时序",
            "snap_label": "驱动末次 rows/s（快照）",
            "conclusion_peak": "峰值 rows/s",
            "conclusion_avg": "平均 rows/s",
            "compare_peak": "峰值 rows/s（TSBS）",
            "compare_avg": "平均 rows/s（TSBS）",
            "semantics_note": (
                "主指标为 **TSBS 行吞吐（rows/s）**：写入/加载的数据行每秒，"
                "**不是** Sysbench/TPC-C 的事务 TPS。"
                "批量写入时 JDBC「SQL ops/s」常远小于 rows/s（一条 SQL 可带多行），二者不可直接等价。"
                "不宜与 OLTP 报告的 TPS 横比。"
            ),
        }
    return {
        "unit": "TPS",
        "avg_label": "平均 TPS（窗口 · 驱动计数，含失败）",
        "peak_label": "峰值 TPS（窗口 max · 含失败）",
        "min_label": "最低 TPS（窗口 min · 含失败）",
        "none_label": "窗口 TPS",
        "chart_ylabel": "TPS",
        "chart_title_prefix": "TPS",
        "chart_caption": "TPS 时序",
        "window_cell": "窗口 TPS 时序",
        "snap_label": "驱动末次 TPS（快照）",
        "conclusion_peak": "峰值 TPS",
        "conclusion_avg": "平均 TPS",
        "compare_peak": "峰值 TPS（仅成功）",
        "compare_avg": "平均 TPS（仅成功）",
        "semantics_note": "",
    }


def tps_conclusion_metrics(
    exp: dict,
    *,
    stress: bool,
    tps_stats: Optional[Dict[str, float]] = None,
    tpcc_success: Optional[Dict[str, Any]] = None,
) -> List[str]:
    """Build throughput fragments for the report conclusion line."""
    report = exp.get("report") or {}
    vocab = throughput_metric_vocab(exp)
    parts: List[str] = []
    avg = None
    peak = None
    if tpcc_success and num(tpcc_success.get("success_tps_avg")) > 0:
        avg = num(tpcc_success.get("success_tps_avg"))
        # Never substitute avg for a missing peak — that produced "峰值=平均" on site.
        peak_raw = num(tpcc_success.get("success_tps_max"))
        peak = peak_raw if peak_raw > 0 else None
    elif tps_stats:
        avg = tps_stats.get("avg")
        peak = tps_stats.get("max")
    if stress:
        if peak is not None and peak > 0:
            parts.append(f"{vocab['conclusion_peak']} {peak:.1f}")
        if avg is not None and avg > 0:
            parts.append(f"{vocab['conclusion_avg']} {avg:.1f}")
    else:
        if avg is not None and avg > 0:
            parts.append(f"{vocab['conclusion_avg']} {avg:.1f}")
        else:
            baseline = num(exp.get("steady_tps", report.get("steady_tps")))
            if baseline > 0:
                prefix = "稳态 rows/s" if is_tsbs_report(exp) else "稳态 TPS"
                parts.append(f"{prefix} {baseline:.1f}")
    if not parts:
        baseline = num(exp.get("steady_tps", report.get("steady_tps")))
        if baseline > 0:
            parts.append(f"{vocab['unit']} {baseline:.1f}")
    return parts


def rto_conclusion_metric(exp: dict) -> Optional[str]:
    report = exp.get("report") or {}
    rto_ms = num(report.get("rto_ms"), -1)
    if rto_ms < 0:
        cycles = report.get("cycle_rto_ms") or []
        if cycles:
            try:
                rto_ms = max(float(x) for x in cycles if x is not None)
            except (TypeError, ValueError):
                rto_ms = -1
    if rto_ms >= 0:
        return f"业务 RTO {fmt_duration_ms(rto_ms)}"
    return None


def pass_verdict_with_metrics(
    exp: dict,
    *,
    stress: bool,
    tps_stats: Optional[Dict[str, float]] = None,
    tpcc_success: Optional[Dict[str, Any]] = None,
) -> str:
    """
    Conclusion headline for successful runs:
    - stress: 通过（峰值/平均 TPS）
    - steady: 通过（平均/稳态 TPS）
    - steady+HA: 通过（TPS + 业务 RTO）
    """
    parts = tps_conclusion_metrics(
        exp, stress=stress, tps_stats=tps_stats, tpcc_success=tpcc_success
    )
    if tpcc_success:
        tpmc = num(tpcc_success.get("success_tpmc_avg")) or num(
            tpcc_success.get("success_tpmc_overall")
        )
        if tpmc > 0:
            parts.append(f"tpmC {tpmc:.0f}")
        err_pct = num(tpcc_success.get("driver_error_rate_pct"))
        if err_pct >= 5.0:
            parts.append(f"失败率 {err_pct:.1f}%")
    if not stress and is_ha_report(exp):
        rto = rto_conclusion_metric(exp)
        if rto:
            parts.append(rto)
    if parts:
        return "通过（" + "，".join(parts) + "）"
    return "通过"


def report_template_label(exp: dict) -> str:
    if is_tsbs_report(exp):
        return "时序负载（TSBS · rows/s）"
    if is_stress_report(exp):
        return "压力测试（stress）"
    if is_ha_report(exp):
        return "稳态测试+高可用（steady/HA）"
    return "稳态测试（steady）"


def conclusion(
    exp: dict,
    *,
    stress: bool = False,
    tps_stats: Optional[Dict[str, float]] = None,
    tpcc_success: Optional[Dict[str, Any]] = None,
) -> Tuple[str, str]:
    phase = str(exp.get("phase") or "")
    report = exp.get("report") or {}
    verify = exp.get("verify") or {}
    passed = verify.get("passed")
    if passed is None:
        passed = report.get("verify_passed")
    tsbs = is_tsbs_report(exp)

    if stress or tsbs:
        if phase == "FAILED":
            reason = exp.get("failure_reason") or verify.get("message") or report.get("verify_message") or ""
            return "失败", reason.strip() or ("TSBS 负载异常结束。" if tsbs else "压力测试异常结束。")
        if phase not in ("COMPLETED", "INTERRUPTED", ""):
            return "进行中", f"当前阶段：{phase_label(phase)}"
        verdict = pass_verdict_with_metrics(
            exp, stress=True, tps_stats=tps_stats, tpcc_success=tpcc_success
        )
        verify_cfg = exp.get("verify") if isinstance(exp.get("verify"), dict) else {}
        has_verify_payload = bool(verify_cfg.get("diffs") or verify_cfg.get("insert_audits"))
        if "enabled" in verify_cfg:
            verify_on = bool(verify_cfg.get("enabled"))
        else:
            verify_on = has_verify_payload
        if passed is False and (verify_on or has_verify_payload):
            return (
                verdict + "（校验未通过）",
                ("TSBS 吞吐如下，但一致性/快照校验失败：" if tsbs else "压力吞吐如下，但一致性/快照校验失败：")
                + str(verify.get("message") or report.get("verify_message") or ""),
            )
        if tsbs:
            detail = (
                "主指标为 **TSBS 行吞吐（rows/s）**，不是 OLTP 事务 TPS；"
                "批量写时 SQL ops 常 ≪ rows/s。结论须写明 rows/s，勿与 Sysbench/TPC-C TPS 横比。"
            )
            if not verify_on:
                detail += "本实验未启用一致性校验。"
            else:
                detail += "一致性/快照校验已启用，仅作参考。"
            return verdict, detail
        if verify_on:
            detail = (
                "不限速满速发压；结论须写明 TPS。"
                "一致性/快照校验已启用，仅作参考。"
            )
        else:
            detail = "不限速满速发压；结论须写明 TPS。本实验未启用一致性校验。"
        return verdict, detail

    if phase == "COMPLETED" and passed is not False:
        verdict = pass_verdict_with_metrics(
            exp, stress=False, tps_stats=tps_stats, tpcc_success=tpcc_success
        )
        if is_ha_report(exp):
            detail = "稳态限速发压 + 节点故障注入；结论须写明 TPS 与业务 RTO。"
        else:
            detail = "稳态限速发压；结论须写明 TPS。"
        if passed is True:
            detail += " 一致性校验通过。"
        return verdict, detail
    if phase == "FAILED" or passed is False:
        reason = exp.get("failure_reason") or verify.get("message") or report.get("verify_message") or ""
        return "失败", reason.strip() or "实验失败或一致性校验未通过。"
    return "进行中", f"当前阶段：{phase_label(phase)}"


def phase_label_report(phase: Optional[str], stress: bool = False) -> str:
    if not phase:
        return "—"
    if stress:
        if phase == "STEADY":
            return "发压运行"
        if phase == "STEADY_POST":
            return "发压收尾"
        if phase == "VERIFYING":
            return "收尾校验"
    return PHASE_LABELS.get(phase, phase)


def filter_timeline_for_stress(timeline: List[dict], stress: bool, exp: dict) -> List[dict]:
    """Drop noop/synthetic HA phases from stress reports."""
    if not stress or not timeline:
        return timeline or []
    chaos = exp.get("chaos") or {}
    mode = str(chaos.get("mode") or "").lower()
    # Real HA inject should keep full timeline
    if exp.get("chaos_enabled") and mode not in ("", "noop", "none", "false"):
        return timeline
    skip = {
        "FAULT_INJECTING",
        "DEGRADED",
        "RECOVERING",
        "STEADY_POST",
        "VERIFYING",
    }
    out = []
    for ev in timeline:
        ph = str(ev.get("phase") or "")
        if ph in skip:
            continue
        msg = str(ev.get("message") or "").lower()
        if (
            "noop" in msg
            or "chaos inject" in msg
            or "fault injected" in msg
            or "steady tps baseline" in msg
            or "post-recovery" in msg
        ):
            continue
        out.append(ev)
    return out


def md_table(headers: List[str], rows: List[List[str]]) -> str:
    line = "| " + " | ".join(headers) + " |"
    sep = "| " + " | ".join("---" for _ in headers) + " |"
    body = "\n".join("| " + " | ".join(c for c in row) + " |" for row in rows)
    return "\n".join([line, sep, body]) if rows else "\n".join(
        [line, sep, "| " + " | ".join("—" for _ in headers) + " |"]
    )


def load_yaml(path: Path) -> dict:
    if not path.is_file():
        raise SystemExit(f"file not found: {path}")
    text = path.read_text(encoding="utf-8")
    if yaml is None:
        raise SystemExit("PyYAML required to parse --experiment-yaml / --meta (pip install pyyaml)")
    data = yaml.safe_load(text) or {}
    if not isinstance(data, dict):
        raise SystemExit(f"YAML root must be a mapping: {path}")
    return data


def parse_jdbc_hosts(url: str) -> List[Tuple[str, int]]:
    """Extract host:port list from jdbc URLs (postgresql / mysql / TAOS-WS)."""
    raw = url or ""
    m = re.search(r"jdbc:(?:postgresql|mysql)://([^/?]+)", raw, re.I)
    if not m:
        m = re.search(r"jdbc:TAOS-WS://([^/?]+)", raw, re.I)
    if not m:
        return []
    out: List[Tuple[str, int]] = []
    for part in m.group(1).split(","):
        part = part.strip()
        if not part:
            continue
        if ":" in part:
            h, p = part.rsplit(":", 1)
            try:
                out.append((h, int(p)))
            except ValueError:
                out.append((h, 0))
        else:
            out.append((part, 0))
    return out


def infer_db_product(jdbc_url: str, meta: dict) -> Tuple[str, str]:
    name = str((meta.get("database") or {}).get("name") or "").strip()
    version = str((meta.get("database") or {}).get("version") or "").strip()
    if name and version:
        return name, version
    url = (jdbc_url or "").lower()
    exp_name = str(meta.get("experiment_name") or meta.get("name") or "").lower()
    if not name:
        # Port / keyword order matters: Cockroach lab :2636x and default :26257
        # before Kaiwu :2626x; do not treat bare "defaultdb" as Kaiwu (CRDB uses it too).
        if (
            "cockroach" in url
            or "cockroach" in exp_name
            or ":26257" in url
            or re.search(r":2636\d\b", url)
        ):
            name = "CockroachDB"
        elif "kaiwu" in url or "kaiwu" in exp_name or re.search(r":2626\d\b", url):
            name = "KaiwuDB"
        elif (
            "yugabyte" in url
            or "yugabyte" in exp_name
            or ":5433" in url
            or "-yb-" in url
        ):
            name = "YugabyteDB"
        elif "tdengine" in url or "taos" in url or "taos-rs" in url:
            name = "TDengine"
        elif "iotdb" in url or "iotdb" in exp_name:
            name = "IoTDB"
        elif (
            "influx" in url
            or "influx" in exp_name
            or url.startswith("http://")
            or url.startswith("https://")
        ) and ("8181" in url or "influx" in exp_name or "influx" in url):
            name = "InfluxDB"
        elif ":2881" in url or "oceanbase" in url or "oceanbase" in exp_name:
            name = "OceanBase"
        elif "mysql" in url and (":4000" in url or "tidb" in url or "tidb" in exp_name):
            name = "TiDB"
        elif "mysql" in url and ":3306" in url:
            name = "MySQL"
        elif "mysql" in url:
            name = "MySQL"
        elif "postgresql" in url or "postgres" in url:
            name = "PostgreSQL"
        elif "defaultdb" in url:
            # Ambiguous PG-wire default DB name — prefer experiment name hint.
            if "cockroach" in exp_name:
                name = "CockroachDB"
            elif "kaiwu" in exp_name:
                name = "KaiwuDB"
            else:
                name = "—"
        else:
            name = "—"
    return name, version or ""


def sanitize_db_version(product: str, version: str) -> str:
    """Reject wire-compat lies; shorten verbose banners; empty when unrecognized."""
    v = (version or "").strip()
    if not v or v in ("—", "-", "NA", "na"):
        return ""
    low = v.lower()
    p = (product or "").strip().lower()
    max_len = 48

    def shorten(s: str) -> str:
        one = " ".join(s.split())
        return one if len(one) <= max_len else ""

    if p in ("cockroachdb", "cockroach"):
        if "cockroach" not in low:
            return ""
        m = re.search(r"CockroachDB[^0-9]*v?(\d+\.\d+\.\d+)", v, re.I)
        return f"v{m.group(1)}" if m else shorten(v)
    if p in ("kaiwudb", "kaiwu", "kwbase"):
        if not ("kaiwu" in low or "kwbase" in low):
            return ""
        return shorten(v)
    if p in ("yugabyte", "yugabytedb", "yb"):
        if not ("yugabyte" in low or "-yb-" in low):
            return ""
        m = re.search(r"YB-([0-9]+(?:\.[0-9]+)*(?:-b[0-9]+)?)", v, re.I)
        return f"YB-{m.group(1)}" if m else ""
    if p == "tidb":
        if "tidb" not in low:
            return ""
        m = re.search(r"TiDB[_-]?v?([0-9]+(?:\.[0-9]+)*)", v, re.I)
        return f"TiDB-v{m.group(1)}" if m else shorten(v)
    if p == "oceanbase":
        if "oceanbase" not in low:
            return ""
        m = re.search(r"OceanBase[^\s]*?(?:_CE)?[_-]?v?([0-9]+(?:\.[0-9]+)*)", v, re.I)
        return f"OceanBase {m.group(1)}" if m else shorten(v)
    if p == "tdengine":
        if not ("tdengine" in low or "taos" in low):
            return ""
        return shorten(v)
    if p == "iotdb":
        if "iotdb" not in low:
            return ""
        return shorten(v)
    if p in ("influxdb", "influx"):
        if "influx" not in low:
            return ""
        return shorten(v)
    # Plain numeric / semver versions (e.g. PostgreSQL 16.4, MySQL 8.0.41).
    if re.fullmatch(r"v?\d+(?:\.\d+)+(?:[-._][A-Za-z0-9]+)*", v):
        return v[:max_len]
    return shorten(v)


def ensure_markers(exp: dict) -> None:
    """Synthesize inject/recover markers from timeline when API markers are absent."""
    if exp.get("markers"):
        return
    markers: List[Dict[str, Any]] = []
    for ev in exp.get("timeline") or []:
        if not isinstance(ev, dict):
            continue
        phase = str(ev.get("phase") or "")
        msg = str(ev.get("message") or "").lower()
        ts = num(ev.get("ts"))
        if ts <= 0:
            continue
        if phase == "FAULT_INJECTING" and (
            "fault injected" in msg or "chaosblade" in msg or "inject" in msg
        ):
            markers.append({"ts": ts, "label": "故障注入", "kind": "inject"})
        elif phase == "RECOVERING" and "node restart duration=" in msg:
            markers.append({"ts": ts, "label": "节点拉起完成", "kind": "node_restart"})
        elif phase == "RECOVERING" and (
            "failover rto=" in msg or "业务" in msg or "recovered" in msg
        ):
            markers.append({"ts": ts, "label": "业务恢复", "kind": "recover"})
    if not markers:
        if num(exp.get("fault_inject_ts")) > 0:
            markers.append(
                {"ts": num(exp.get("fault_inject_ts")), "label": "故障注入", "kind": "inject"}
            )
        if num(exp.get("fault_recover_ts")) > 0:
            markers.append(
                {"ts": num(exp.get("fault_recover_ts")), "label": "业务恢复", "kind": "recover"}
            )
    exp["markers"] = markers


def parse_cycle_node_restarts_from_timeline(exp: dict) -> List[int]:
    """Parse 'node restart duration=Nms' from timeline when API field missing (old JAR)."""
    out: List[int] = []
    for ev in exp.get("timeline") or []:
        if not isinstance(ev, dict):
            continue
        msg = str(ev.get("message") or "")
        m = re.search(r"node restart duration=(\d+)ms", msg, re.IGNORECASE)
        if m:
            out.append(int(m.group(1)))
    return out


def has_inject_evidence(exp: dict) -> bool:
    for m in exp.get("markers") or []:
        if str(m.get("kind") or "") == "inject":
            return True
    for ev in exp.get("timeline") or []:
        if not isinstance(ev, dict):
            continue
        msg = str(ev.get("message") or "").lower()
        if "inject" in msg or "chaosblade" in msg or "kill" in msg:
            return True
    return False


def _log_line_ts_ms(line: str) -> Optional[float]:
    m = re.match(r"^(\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}),(\d{3})", line)
    if not m:
        return None
    dt = datetime.strptime(m.group(1), "%Y-%m-%d %H:%M:%S").replace(tzinfo=TZ_LOCAL)
    return dt.timestamp() * 1000.0 + int(m.group(2))


def parse_tps_from_benchmark_log(
    log_path: Path, start_ms: float, end_ms: float
) -> List[Tuple[float, float]]:
    """Parse driver TPS / TSBS row-rate lines from habench benchmark.log (local UTC+8)."""
    if not log_path.is_file() or end_ms <= start_ms:
        return []
    pat_sysbench = re.compile(r"SysbenchLoadDriver TPS=([0-9.]+)")
    pat_tsbs_done = re.compile(
        r"TSBS (?:kaiwudb|tdengine|postgres)?\s*load done:.*?mean ([0-9.]+) rows/s",
        re.IGNORECASE,
    )
    pat_tsbs_load = re.compile(r"TSBS Java load target=")
    pat_steady = re.compile(r"Steady TPS baseline: avg=([0-9.]+)")
    series: List[Tuple[float, float]] = []
    pad = 60_000.0
    lo, hi = start_ms - pad, end_ms + pad
    load_start_ms: Optional[float] = None
    load_done_ms: Optional[float] = None
    load_rate: Optional[float] = None
    with log_path.open("r", encoding="utf-8", errors="replace") as fh:
        for line in fh:
            ts_ms = _log_line_ts_ms(line)
            if ts_ms is None or ts_ms < lo or ts_ms > hi:
                continue
            m = pat_sysbench.search(line)
            if m:
                series.append((ts_ms, float(m.group(1))))
                continue
            if pat_tsbs_load.search(line) and load_start_ms is None:
                load_start_ms = ts_ms
                continue
            m = pat_tsbs_done.search(line)
            if m:
                load_done_ms = ts_ms
                load_rate = float(m.group(1))
                continue
            m = pat_steady.search(line)
            if m and load_rate is None:
                load_rate = float(m.group(1))
    if series:
        series.sort(key=lambda x: x[0])
        return series
    # TSBS write is a finite burst: synthesize a step series from load window + mean rate.
    if load_rate is not None and load_rate > 0:
        t0 = load_start_ms if load_start_ms is not None else start_ms
        t1 = load_done_ms if load_done_ms is not None else min(end_ms, t0 + 120_000.0)
        if t1 <= t0:
            t1 = t0 + 1_000.0
        step = 5_000.0
        t = t0
        while t <= t1:
            series.append((t, load_rate))
            t += step
        # idle tail after load finishes (steady wait / post)
        idle_end = max(end_ms, t1)
        if idle_end > t1 + 1_000.0:
            series.append((t1 + 1_000.0, 0.0))
            series.append((idle_end, 0.0))
        series.sort(key=lambda x: x[0])
    return series


def parse_nopm_from_benchmark_log(
    log_path: Path, start_ms: float, end_ms: float
) -> List[Tuple[float, float]]:
    """Parse Scheduler tpmC/NOPM lines from benchmark.log (tpmC ≡ NOPM)."""
    if not log_path.is_file() or end_ms <= start_ms:
        return []
    # Prefer tpmC= (current); keep NOPM= for historical logs.
    pat = re.compile(
        r"Scheduler,\s*Current TPS=[0-9.]+,\s*(?:tpmC|NOPM)=([0-9.]+)"
    )
    series: List[Tuple[float, float]] = []
    pad = 60_000.0
    lo, hi = start_ms - pad, end_ms + pad
    with log_path.open("r", encoding="utf-8", errors="replace") as fh:
        for line in fh:
            ts_ms = _log_line_ts_ms(line)
            if ts_ms is None or ts_ms < lo or ts_ms > hi:
                continue
            m = pat.search(line)
            if m:
                series.append((ts_ms, float(m.group(1))))
    series.sort(key=lambda x: x[0])
    return series


def parse_overall_tpmc_from_benchmark_log(
    log_path: Path, exp: Optional[dict] = None
) -> Optional[float]:
    """Parse final 'Overall tpmC/NOPM' from Monkey result summary within experiment window."""
    if not log_path.is_file():
        return None
    pat = re.compile(
        r"Overall\s+(?:tpmC|NOPM)\s*:\s*([0-9][0-9,]*(?:\.[0-9]+)?)",
        re.IGNORECASE,
    )
    t_lo: Optional[float] = None
    t_hi: Optional[float] = None
    if exp:
        for ev in exp.get("timeline") or []:
            ts = num(ev.get("ts"))
            if ts <= 0:
                continue
            if t_lo is None or ts < t_lo:
                t_lo = ts
            if t_hi is None or ts > t_hi:
                t_hi = ts
    last: Optional[float] = None
    with log_path.open("r", encoding="utf-8", errors="replace") as fh:
        for line in fh:
            ts_ms = _log_line_ts_ms(line)
            if t_lo is not None and ts_ms is not None and ts_ms < t_lo - 60_000:
                continue
            if t_hi is not None and ts_ms is not None and ts_ms > t_hi + 180_000:
                continue
            m = pat.search(line)
            if m:
                val = float(m.group(1).replace(",", ""))
                # Reject bogus parses (e.g. DELIVERY_BG limit 85s mistaken as tpmC).
                if val >= 100.0:
                    last = val
    return last


# Match Console TpccPage.tsx P90_LIMITS (seconds).
TPCC_TX_LATENCY_LIMITS_SEC: Dict[str, float] = {
    "NEW_ORDER": 5.0,
    "PAYMENT": 5.0,
    "ORDER_STATUS": 5.0,
    "STOCK_LEVEL": 20.0,
    "DELIVERY": 5.0,
    "DELIVERY_BG": 85.0,
}

_TPCC_RESULT_ROW = re.compile(
    r"result,\s*\|\s*(NEW_ORDER|PAYMENT|ORDER_STATUS|STOCK_LEVEL|DELIVERY_BG|DELIVERY)\s*\|"
    r"\s*([0-9,]+)\s*\|\s*([0-9.]+)\s*\|\s*([0-9.]+)\s*\|\s*([0-9.]+)\s*\|\s*([0-9.]+)\s*\|"
    r"\s*([0-9.]+)\s*\|\s*([0-9,]+)\s*\|",
    re.IGNORECASE,
)


def parse_tpcc_result_summary_from_log(
    log_path: Optional[Path], exp: dict
) -> List[Dict[str, Any]]:
    """Parse end-of-run Monkey ``result, | TYPE | count | mix | mean | max | 90th | rbk | errors``."""
    if not log_path or not Path(log_path).is_file():
        return []
    timeline = exp.get("timeline") or []
    t_lo: Optional[float] = None
    t_hi: Optional[float] = None
    for ev in timeline:
        ts = num(ev.get("ts"))
        if ts <= 0:
            continue
        if t_lo is None or ts < t_lo:
            t_lo = ts
        if t_hi is None or ts > t_hi:
            t_hi = ts
    # Prefer the last complete table that overlaps this experiment window.
    tables: List[List[Dict[str, Any]]] = []
    cur: List[Dict[str, Any]] = []
    cur_ts: Optional[float] = None
    with Path(log_path).open("r", encoding="utf-8", errors="replace") as fh:
        for line in fh:
            ts_ms = _log_line_ts_ms(line)
            m = _TPCC_RESULT_ROW.search(line)
            if not m:
                if cur and ("result, +" in line or "Overall tpmC" in line or "Overall NOPM" in line):
                    tables.append(cur)
                    cur = []
                continue
            if t_lo is not None and ts_ms is not None and ts_ms < t_lo - 60_000:
                continue
            if t_hi is not None and ts_ms is not None and ts_ms > t_hi + 120_000:
                continue
            if cur and cur_ts is not None and ts_ms is not None and abs(ts_ms - cur_ts) > 5_000:
                tables.append(cur)
                cur = []
            cur_ts = ts_ms if ts_ms is not None else cur_ts
            cur.append(
                {
                    "type": m.group(1).upper(),
                    "count": int(m.group(2).replace(",", "")),
                    "mix_pct": float(m.group(3)),
                    "mean_sec": float(m.group(4)),
                    "max_sec": float(m.group(5)),
                    "p90_sec": float(m.group(6)),
                    "rbk_pct": float(m.group(7)),
                    "errors": int(m.group(8).replace(",", "")),
                }
            )
    if cur:
        tables.append(cur)
    return tables[-1] if tables else []


TPCC_MEASUREMENT_TX_TYPES = frozenset(
    {"NEW_ORDER", "PAYMENT", "ORDER_STATUS", "STOCK_LEVEL", "DELIVERY"}
)


def steady_measurement_duration_sec(exp: dict) -> float:
    """Steady/measurement window length in seconds (prefer workload steady_sec)."""
    workload = exp.get("workload") or {}
    phases = workload.get("phases") or {}
    steady = num(phases.get("steady_sec"))
    if steady > 0:
        return float(steady)
    s_start, s_end = experiment_stats_window_ms(exp)
    if s_start is not None and s_end is not None and s_end > s_start:
        return (float(s_end) - float(s_start)) / 1000.0
    return 0.0


def compute_tpcc_success_metrics(
    exp: dict,
    snap: Optional[dict],
    tps_stats: Optional[Dict[str, float]],
    nopm_stats: Optional[Dict[str, float]],
    overall_tpmc: Optional[float],
    result_rows: List[Dict[str, Any]],
) -> Dict[str, Any]:
    """
    Derive success-only TPS/tpmC and failure counts for TPC-C stress reports.
    Measurement-window counts come from Monkey result table (benchmark.log).
    Driver totals come from experiment snapshot / current.json fields.
    """
    out: Dict[str, Any] = {}
    duration = steady_measurement_duration_sec(exp)
    if duration > 0:
        out["measurement_duration_sec"] = duration

    driver_total = int(num(snap.get("total_transactions"))) if snap else 0
    driver_errors = int(num(snap.get("total_errors"))) if snap else 0
    post_success = int(num(exp.get("post_success_count")))
    if driver_total <= 0 and post_success > 0:
        driver_total = post_success
    if driver_errors <= 0 and driver_total > 0 and post_success > 0 and driver_total > post_success:
        driver_errors = driver_total - post_success
    if snap and driver_total > 0:
        out["driver_total_transactions"] = driver_total
        out["driver_total_errors"] = driver_errors
        out["driver_success_transactions"] = max(0, driver_total - driver_errors)
        if driver_total > 0:
            out["driver_error_rate_pct"] = round(100.0 * driver_errors / driver_total, 2)

    post_success = int(num(exp.get("post_success_count")))
    if post_success > 0:
        out["post_success_count"] = post_success
        if duration > 0:
            out["post_success_tps_avg"] = round(post_success / duration, 1)

    meas_tx = 0
    meas_err = 0
    meas_no = 0
    meas_no_err = 0
    for row in result_rows:
        tt = str(row.get("type") or "").upper()
        if tt not in TPCC_MEASUREMENT_TX_TYPES:
            continue
        c = int(row.get("count") or 0)
        e = int(row.get("errors") or 0)
        meas_tx += c
        meas_err += e
        if tt == "NEW_ORDER":
            meas_no = c
            meas_no_err = e
    if result_rows:
        out["measurement_total_transactions"] = meas_tx
        out["measurement_failed_transactions"] = meas_err
        out["measurement_success_transactions"] = max(0, meas_tx - meas_err)
        out["measurement_new_order_success"] = max(0, meas_no - meas_no_err)
        if meas_tx > 0:
            out["measurement_error_rate_pct"] = round(100.0 * meas_err / meas_tx, 2)
        if duration > 0 and meas_tx > 0:
            out["success_tps_avg"] = round((meas_tx - meas_err) / duration, 1)
            out["success_tpmc_avg"] = round((meas_no - meas_no_err) / duration * 60.0, 1)
        elif duration > 0 and post_success > 0:
            out["success_tps_avg"] = round(post_success / duration, 1)

    # Peak/min for success (scale driver window stats when inflated by failures/dispatch).
    if tps_stats and out.get("success_tps_avg"):
        raw_avg = float(tps_stats.get("avg") or 0)
        succ_avg = float(out["success_tps_avg"])
        if raw_avg > 0 and succ_avg > 0 and raw_avg > succ_avg * 1.05:
            ratio = succ_avg / raw_avg
            out["success_tps_max"] = round(float(tps_stats.get("max") or 0) * ratio, 1)
            out["success_tps_min"] = round(float(tps_stats.get("min") or 0) * ratio, 1)
            out["driver_tps_inflated"] = True
        elif raw_avg > 0:
            out["success_tps_max"] = round(float(tps_stats.get("max") or 0), 1)
            out["success_tps_min"] = round(float(tps_stats.get("min") or 0), 1)
    if nopm_stats and out.get("success_tpmc_avg"):
        raw_avg = float(nopm_stats.get("avg") or 0)
        succ_avg = float(out["success_tpmc_avg"])
        if raw_avg > 0 and succ_avg > 0 and raw_avg > succ_avg * 1.05:
            ratio = succ_avg / raw_avg
            out["success_tpmc_max"] = round(float(nopm_stats.get("max") or 0) * ratio, 1)
            out["success_tpmc_min"] = round(float(nopm_stats.get("min") or 0) * ratio, 1)
            out["driver_tpmc_inflated"] = True
        elif raw_avg > 0:
            out["success_tpmc_max"] = round(float(nopm_stats.get("max") or 0), 1)
            out["success_tpmc_min"] = round(float(nopm_stats.get("min") or 0), 1)

    if tps_stats:
        out["driver_window_tps_avg"] = float(tps_stats.get("avg") or 0)
        out["driver_window_tps_max"] = float(tps_stats.get("max") or 0)
    if nopm_stats:
        out["driver_window_tpmc_avg"] = float(nopm_stats.get("avg") or 0)
        out["driver_window_tpmc_max"] = float(nopm_stats.get("max") or 0)

    # Old driver metrics mixed cumulative counters / dispatch rates — clamp to credible success.
    if duration > 0 and post_success > 0:
        post_tps = post_success / duration
        if not out.get("success_tps_avg") or float(out["success_tps_avg"]) > max(800.0, post_tps * 2.5):
            out["success_tps_avg"] = round(post_tps, 1)
            out["success_tps_source"] = "post_success_count"
        # Do not silently clamp peak to ~avg — that forged published "峰值" numbers.
        if out.get("success_tps_max") and float(out["success_tps_max"]) > float(
            out["success_tps_avg"]
        ) * 3:
            print(
                "warn: success_tps_max "
                f"{out['success_tps_max']} > 3× avg {out['success_tps_avg']}; "
                "keeping raw value (no silent clamp)",
                file=sys.stderr,
            )
            out["success_tps_max_outlier"] = True
    if overall_tpmc and overall_tpmc > 0:
        post_tps = float(out.get("post_success_tps_avg") or out.get("success_tps_avg") or 0)
        min_plausible_tpmc = post_tps * 60.0 * 0.25 if post_tps > 0 else 0.0
        plausible = overall_tpmc >= max(100.0, min_plausible_tpmc * 0.5)
        if plausible:
            out["success_tpmc_overall"] = float(overall_tpmc)
        cur_tpmc = float(out.get("success_tpmc_avg") or 0)
        if not plausible:
            out["success_tpmc_overall"] = None
        elif cur_tpmc <= 0 or cur_tpmc > max(15000.0, overall_tpmc * 3.0):
            out["success_tpmc_avg"] = round(overall_tpmc, 1)
            out["success_tpmc_source"] = "overall_tpmc_log"

    # Estimate window tpmC from driver snapshot when log/result table missing.
    if (
        not out.get("success_tpmc_avg")
        and duration > 0
        and post_success > 0
    ):
        counts: Dict[str, int] = {}
        if snap:
            counts = dict(snap.get("tx_count_by_type") or {})
        if not counts and snap:
            counts = dict(snap.get("tx_counts") or {})
        no = int(num(counts.get("NEW_ORDER")))
        driver_total = int(out.get("driver_total_transactions") or num(snap.get("total_transactions")))
        if no > 0 and driver_total > 0:
            success_frac = post_success / driver_total
            no_success = no * success_frac
            est = round(no_success / duration * 60.0, 1)
            if est >= 50.0:
                out["success_tpmc_avg"] = est
                src = str(snap.get("tx_count_source") or "")
                if src == "statements.json":
                    out["success_tpmc_source"] = "estimated_from_statements"
                else:
                    out["success_tpmc_source"] = "estimated_from_post_success"
                err_pct = float(out.get("driver_error_rate_pct") or 0)
                if err_pct >= 20.0:
                    out["success_tpmc_estimate_caveat"] = (
                        "按 NEW_ORDER 占比与全程成功数估算；高失败率时失败可能集中在 "
                        "New-Order，宜以 benchmark.log 中 Monkey Overall tpmC 为准。"
                    )

    return out


def rescale_window_series(
    series: List[Tuple[float, float]],
    stats: Optional[Dict[str, float]],
    target_avg: float,
) -> Tuple[List[Tuple[float, float]], Optional[Dict[str, float]]]:
    """Scale inflated driver sidecar series to success-only average (offline regen)."""
    if not series or not stats or target_avg <= 0:
        return series, stats
    raw_avg = float(stats.get("avg") or 0)
    if raw_avg <= target_avg * 1.05:
        return series, stats
    ratio = target_avg / raw_avg
    scaled = [(t, v * ratio) for t, v in series]
    new_stats = dict(stats)
    new_stats["avg"] = target_avg
    new_stats["min"] = float(stats.get("min") or 0) * ratio
    new_stats["max"] = float(stats.get("max") or 0) * ratio
    return scaled, new_stats


def parse_overall_tpmc_from_report_md(report_dir: Path) -> Optional[float]:
    """Fallback only; reject stale bogus values (e.g. 85 from bad log parse)."""
    md = report_dir / "report.md"
    if not md.is_file():
        return None
    try:
        text = md.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return None
    m = re.search(
        r"全程 Overall tpmC(?:（[^）]*）)?\s*\|\s*([0-9.]+)",
        text,
    )
    if m:
        val = float(m.group(1))
        if val >= 100.0:
            return val
    return None


def infer_tpcc_tx_counts_from_statements(sidecar_dir: Optional[Path]) -> Dict[str, int]:
    """
    Offline fallback: derive NEW_ORDER txn count from JDBC statement sidecar.
    INSERT INTO bmsql_new_order is 1:1 with completed New-Order transactions.
    """
    if not sidecar_dir:
        return {}
    path = sidecar_dir / "statements.json"
    if not path.is_file():
        return {}
    try:
        doc = json.loads(path.read_text(encoding="utf-8"))
        rows = doc.get("rows") or []
    except (OSError, json.JSONDecodeError):
        return {}
    counts: Dict[str, int] = {}
    for row in rows:
        q = str(row.get("query") or row.get("id") or "").upper()
        c = int(num(row.get("count")))
        if c <= 0:
            continue
        if "INSERT INTO BMSQL_NEW_ORDER" in q:
            counts["NEW_ORDER"] = max(counts.get("NEW_ORDER", 0), c)
    return counts


def merge_tpcc_tx_counts_from_sidecar(snap: dict, sidecar_dir: Optional[Path]) -> None:
    """Fill snap.tx_count_by_type from offline tpcc_tx_latency.json for tpmC estimates."""
    if not sidecar_dir:
        return
    if snap.get("tx_count_by_type"):
        return
    path = sidecar_dir / "tpcc_tx_latency.json"
    if path.is_file():
        try:
            doc = json.loads(path.read_text(encoding="utf-8"))
            rows = doc.get("rows") or []
        except (OSError, json.JSONDecodeError):
            rows = []
        counts: Dict[str, int] = {}
        for row in rows:
            tt = str(row.get("type") or "").upper()
            if not tt or tt == "DELIVERY_BG":
                continue
            counts[tt] = int(num(row.get("count")))
        if counts:
            snap["tx_count_by_type"] = counts
            return
    stmt_counts = infer_tpcc_tx_counts_from_statements(sidecar_dir)
    if stmt_counts:
        snap["tx_count_by_type"] = stmt_counts
        snap["tx_count_source"] = "statements.json"


def parse_driver_totals_from_report_md(report_dir: Path) -> Tuple[int, int]:
    """Read prior report.md driver Total Ops / errors when offline snapshot is missing."""
    md = report_dir / "report.md"
    if not md.is_file():
        return 0, 0
    total = 0
    errors = 0
    try:
        text = md.read_text(encoding="utf-8", errors="replace")
    except OSError:
        return 0, 0
    m_ops = re.search(r"驱动 Total Ops\s*\|\s*([0-9,]+)", text)
    m_err = re.search(r"驱动 Total errors\s*\|\s*([0-9,]+)", text)
    if m_ops:
        total = int(m_ops.group(1).replace(",", ""))
    if m_err:
        errors = int(m_err.group(1).replace(",", ""))
    return total, errors


def load_tpcc_tx_latency_sidecar(path: Optional[Path]) -> List[Dict[str, Any]]:
    if not path or not path.is_file():
        return []
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return []
    if isinstance(data, list):
        return [r for r in data if isinstance(r, dict)]
    if isinstance(data, dict):
        rows = data.get("rows") or data.get("transactions") or []
        return [r for r in rows if isinstance(r, dict)]
    return []


def build_tpcc_tx_latency_rows(
    snap: Optional[dict],
    result_rows: List[Dict[str, Any]],
    sidecar_rows: Optional[List[Dict[str, Any]]] = None,
) -> List[Dict[str, Any]]:
    """Merge Console EWMA snapshot + Monkey result summary (counts / errors)."""
    by_type: Dict[str, Dict[str, Any]] = {}
    order = list(TPCC_TX_LATENCY_LIMITS_SEC.keys())

    def ensure(tt: str) -> Dict[str, Any]:
        key = tt.upper()
        if key not in by_type:
            by_type[key] = {
                "type": key,
                "count": 0,
                "errors": 0,
                "mix_pct": None,
                "ewma_sec": None,
                "mean_sec": None,
                "max_sec": None,
                "limit_sec": TPCC_TX_LATENCY_LIMITS_SEC.get(key),
            }
        return by_type[key]

    for r in sidecar_rows or []:
        tt = str(r.get("type") or "").upper()
        if not tt:
            continue
        row = ensure(tt)
        for k in ("count", "errors", "mix_pct", "ewma_sec", "mean_sec", "max_sec", "limit_sec"):
            if r.get(k) is not None:
                row[k] = r.get(k)

    for r in result_rows:
        tt = str(r.get("type") or "").upper()
        if not tt:
            continue
        row = ensure(tt)
        row["count"] = int(r.get("count") or 0)
        row["errors"] = int(r.get("errors") or 0)
        row["mix_pct"] = r.get("mix_pct")
        row["mean_sec"] = r.get("mean_sec")
        row["max_sec"] = r.get("max_sec")

    if snap:
        ewma = snap.get("ewma_latency_sec") or {}
        counts = snap.get("tx_count_by_type") or {}
        if isinstance(ewma, dict):
            for tt, v in ewma.items():
                row = ensure(str(tt))
                row["ewma_sec"] = float(v) if v is not None else row.get("ewma_sec")
        if isinstance(counts, dict):
            for tt, v in counts.items():
                row = ensure(str(tt))
                # Prefer Monkey end-of-run counts when present; else snapshot.
                if not result_rows:
                    row["count"] = int(num(v))
                if snap.get("total_errors") is not None and not result_rows:
                    pass

    out: List[Dict[str, Any]] = []
    seen = set()
    for tt in order:
        if tt in by_type:
            out.append(by_type[tt])
            seen.add(tt)
    for tt, row in by_type.items():
        if tt not in seen:
            out.append(row)
    for row in out:
        ewma = row.get("ewma_sec")
        lim = row.get("limit_sec")
        count = int(row.get("count") or 0)
        errors = int(row.get("errors") or 0)
        if ewma is None:
            # Offline fallback: use mean latency for breach hint (not EWMA).
            ewma = row.get("mean_sec")
            row["ewma_fallback"] = "mean"
        else:
            row["ewma_fallback"] = None
        if count > 0 and errors >= count:
            row["status"] = "FAIL"
        elif lim is None or ewma is None or float(ewma) == 0:
            row["status"] = "—"
        else:
            row["status"] = "OK" if float(ewma) <= float(lim) else "BREACH"
    return out


def merge_env_from_yaml(exp: dict, yaml_doc: dict) -> dict:
    """Augment/override exp['environment'] from experiment YAML (for historical runs)."""
    env = dict(exp.get("environment") or {})
    root = yaml_doc.get("experiment") if isinstance(yaml_doc.get("experiment"), dict) else yaml_doc
    env["connection_strategy"] = root.get("connectionStrategy") or env.get("connection_strategy")
    conns = []
    for c in root.get("connections") or []:
        if not isinstance(c, dict):
            continue
        conns.append(
            {
                "name": c.get("name"),
                "url": c.get("url"),
                "driver": c.get("driver"),
                "user": c.get("user"),
                "role": c.get("role"),
            }
        )
    if conns:
        env["connections"] = conns
    chaos = root.get("chaos") or {}
    chaos_env = dict(env.get("chaos") or {})
    chaos_env["ssh_user"] = chaos.get("sshUser") or chaos_env.get("ssh_user")
    yaml_port = chaos.get("sshPort")
    if yaml_port:
        chaos_env["ssh_port"] = yaml_port
    elif not chaos_env.get("ssh_port") or int(num(chaos_env.get("ssh_port"), 22)) == 22:
        chaos_env["ssh_port"] = default_ssh_port()
    chaos_env["ssh_identity_file"] = chaos.get("sshIdentityFile") or chaos_env.get("ssh_identity_file")
    chaos_env["cycle_interval_sec"] = chaos.get("cycleIntervalSec") or chaos_env.get("cycle_interval_sec")
    chaos_env["recover_command"] = chaos.get("recoverCommand") or chaos_env.get("recover_command")
    targets = []
    for t in chaos.get("bladeTargets") or []:
        if not isinstance(t, dict):
            continue
        targets.append(
            {
                "target_host": t.get("targetHost"),
                "process_name": t.get("processName"),
                "sql_port": t.get("sqlPort") or 0,
                "recover_command": t.get("recoverCommand"),
            }
        )
    if targets:
        chaos_env["blade_targets"] = targets
    env["chaos"] = chaos_env
    return env


def merge_workload_from_yaml(exp: dict, yaml_doc: dict) -> dict:
    """Fill exp['workload'] / governor / test_kind from YAML when API lacks them."""
    root = yaml_doc.get("experiment") if isinstance(yaml_doc.get("experiment"), dict) else yaml_doc
    driver = root.get("driver") or {}
    dtype = str(driver.get("type") or exp.get("driver_type") or "").lower()
    w = dict(exp.get("workload") or {})
    w["driver_type"] = dtype or w.get("driver_type")
    w["properties_file"] = driver.get("propertiesFile") or w.get("properties_file")
    w["prepare_schema"] = bool(driver.get("prepareSchema", w.get("prepare_schema")))
    if dtype == "sysbench":
        sb = driver.get("sysbench") or {}
        tables = int(sb.get("tables") or w.get("tables") or 0)
        table_size = int(sb.get("tableSize") or w.get("table_size") or 0)
        threads = int(sb.get("threads") or w.get("threads") or 0)
        w["tables"] = tables
        w["table_size"] = table_size
        w["threads"] = threads
        w["recreate_schema"] = bool(sb.get("recreateSchema", w.get("recreate_schema")))
        w["table_prefix"] = sb.get("tablePrefix") or w.get("table_prefix") or "sbtest"
        if tables > 0 and table_size > 0:
            w["init_seed_rows"] = tables * table_size
        mix = sb.get("mix") or {}
        if mix:
            w["mix"] = {
                "point_select": mix.get("pointSelect", 0),
                "simple_range": mix.get("simpleRange", 0),
                "sum_range": mix.get("sumRange", 0),
                "order_range": mix.get("orderRange", 0),
                "distinct_range": mix.get("distinctRange", 0),
                "index_update": mix.get("indexUpdate", 0),
                "non_index_update": mix.get("nonIndexUpdate", 0),
                "delete": mix.get("delete", 0),
                "insert": mix.get("insert", 0),
            }
            ins = int(mix.get("insert") or 0)
            other = sum(
                int(mix.get(k) or 0)
                for k in (
                    "pointSelect",
                    "simpleRange",
                    "sumRange",
                    "orderRange",
                    "distinctRange",
                    "indexUpdate",
                    "nonIndexUpdate",
                    "delete",
                )
            )
            if ins > 0 and other == 0:
                w["mix_summary"] = "insert-only"
            elif ins == 0 and other > 0:
                w["mix_summary"] = "read/update (no insert)"
            else:
                w["mix_summary"] = "mixed OLTP"
    elif dtype == "tsbs":
        ts = driver.get("tsbs") or {}
        w["tsbs_target"] = ts.get("target") or w.get("tsbs_target")
        w["use_case"] = ts.get("useCase") or w.get("use_case")
        w["scale"] = int(ts.get("scale") or w.get("scale") or 0)
        w["workers"] = int(ts.get("workers") or w.get("workers") or 0)
        w["batch_size"] = int(ts.get("batchSize") or w.get("batch_size") or 0)
        w["run_queries"] = bool(ts.get("runQueries", w.get("run_queries")))
        w["timestamp_start"] = ts.get("timestampStart") or w.get("timestamp_start")
        w["timestamp_end"] = ts.get("timestampEnd") or w.get("timestamp_end")
        w["generate_data"] = bool(ts.get("generateData", w.get("generate_data", True)))
    elif dtype == "tpcc":
        # warehouses / sutThreads live in propertiesFile
        w["prepare_schema"] = bool(driver.get("prepareSchema", w.get("prepare_schema")))
        props = driver.get("propertiesFile") or w.get("properties_file") or ""
        wh = parse_warehouses_from_props(props)
        if wh is not None:
            w["warehouses"] = wh
            w["init_seed_warehouses"] = wh
        sut = parse_props_int(props, "sutThreads")
        if sut is not None and sut > 0:
            w["sut_threads"] = int(sut)
            w["threads"] = int(sut)

    phases = root.get("phases") or {}
    if phases:
        w["phases"] = {
            "load_duration_sec": phases.get("loadDurationSec", 0),
            "warming_up_sec": phases.get("warmingUpSec", 0),
            "steady_sec": phases.get("steadySec", 0),
        }
    conns = root.get("connections") or []
    if conns:
        # Count distinct host:port endpoints (multi-host URL expands to N).
        host_n = 0
        for c in conns:
            if not isinstance(c, dict):
                continue
            hosts = parse_jdbc_hosts(str(c.get("url") or ""))
            host_n += len(hosts) if hosts else 1
        w["jdbc_endpoint_count"] = host_n or len(conns)

    gov = root.get("governor") or {}
    if gov and not exp.get("governor"):
        exp["governor"] = {
            "enabled": bool(gov.get("enabled")),
            "targetTps": gov.get("targetTps") or 0,
        }
    if not exp.get("test_kind"):
        g = exp.get("governor") or gov
        enabled = bool(g.get("enabled"))
        target = num(g.get("targetTps") or g.get("target_tps"), 0)
        if enabled and target > 0:
            exp["test_kind"] = "steady"
        elif dtype == "tpcc" and enabled:
            exp["test_kind"] = "steady"
        else:
            exp["test_kind"] = "stress"

    # YAML is source of truth for stress suite flags (API noop may claim verify passed).
    v_yaml = root.get("verify")
    if isinstance(v_yaml, dict) and "enabled" in v_yaml:
        v = dict(exp.get("verify") or {})
        v["enabled"] = bool(v_yaml.get("enabled"))
        exp["verify"] = v
    c_yaml = root.get("chaos")
    if isinstance(c_yaml, dict):
        c = dict(exp.get("chaos") or {})
        if "enabled" in c_yaml:
            c["enabled"] = bool(c_yaml.get("enabled"))
            if not c["enabled"]:
                exp["chaos_enabled"] = False
        if c_yaml.get("mode"):
            c["mode"] = c_yaml.get("mode")
        exp["chaos"] = c

    exp["workload"] = w
    if dtype:
        exp["driver_type"] = dtype
    return w


def parse_warehouses_from_props(props_path: str) -> Optional[int]:
    return parse_props_int(props_path, "warehouses")


def parse_props_int(props_path: str, key: str) -> Optional[int]:
    """Read an integer ``key=`` from a TPC-C properties file (resolve relative paths)."""
    if not props_path or not key:
        return None
    path = Path(props_path)
    candidates = [path]
    if not path.is_file():
        for base in (Path.cwd(), Path.cwd() / "target" / "run", Path(__file__).resolve().parents[4]):
            candidates.append((base / props_path).resolve())
            if props_path.startswith("../"):
                candidates.append((base / props_path).resolve())
    prefix = f"{key}="
    for cand in candidates:
        try:
            if not cand.is_file():
                continue
            for line in cand.read_text(encoding="utf-8", errors="replace").splitlines():
                s = line.strip()
                if s.startswith(prefix):
                    return int(s.split("=", 1)[1].strip())
        except (OSError, ValueError):
            continue
    if key == "warehouses":
        m = re.search(r"\.wh(\d+)\b", props_path)
        if m:
            return int(m.group(1))
    return None


def distribute_counts(total: int, n: int) -> List[int]:
    """Split ``total`` across ``n`` buckets as evenly as possible (remainder to the front)."""
    if n <= 0:
        return []
    if total <= 0:
        return [0] * n
    base, rem = divmod(int(total), int(n))
    return [base + (1 if i < rem else 0) for i in range(n)]


def resolve_driver_concurrency(exp: dict, workload: dict, snap: Optional[dict] = None) -> Tuple[int, str]:
    """Return (concurrency, human label) for 发压并发."""
    dt = str(exp.get("driver_type") or workload.get("driver_type") or "").lower()
    if snap and num(snap.get("sut_threads")) > 0:
        n = int(num(snap.get("sut_threads")))
        return n, f"sutThreads={n}" if dt == "tpcc" else str(n)
    threads = workload.get("threads") or workload.get("workers") or workload.get("sut_threads")
    if threads:
        n = int(threads)
        if dt == "sysbench":
            return n, f"sysbench threads={n}"
        if dt == "tsbs":
            return n, f"tsbs workers={n}"
        if dt == "tpcc":
            return n, f"sutThreads={n}"
        return n, str(n)
    if dt == "tpcc":
        props = str(workload.get("properties_file") or "")
        sut = parse_props_int(props, "sutThreads")
        if sut is not None and sut > 0:
            return int(sut), f"sutThreads={sut}"
    return 0, "—"


def expand_connection_endpoints(env: dict) -> List[Dict[str, Any]]:
    """Expand YAML/API connections into one row per host:port (multi-host JDBC → N nodes)."""
    out: List[Dict[str, Any]] = []
    for c in env.get("connections") or []:
        if not isinstance(c, dict):
            continue
        url = str(c.get("url") or "")
        hosts = parse_jdbc_hosts(url)
        name = str(c.get("name") or "—")
        role = str(c.get("role") or "—")
        user = str(c.get("user") or "—")
        if not hosts:
            out.append(
                {
                    "name": name,
                    "role": role,
                    "user": user,
                    "host_port": "—",
                    "url": url,
                    "multi_host": False,
                }
            )
            continue
        multi = len(hosts) > 1
        for idx, (h, p) in enumerate(hosts, 1):
            hp = f"{h}:{p}" if p else h
            node_name = f"{name}-n{idx}" if multi else name
            out.append(
                {
                    "name": node_name,
                    "role": role if idx == 1 else ("replica" if role == "primary" else role),
                    "user": user,
                    "host_port": hp,
                    "url": url,
                    "multi_host": multi,
                    "cluster_name": name if multi else name,
                }
            )
    return out


def connection_rows(
    env: dict, *, concurrency: int = 0
) -> List[List[str]]:
    """Per-node connection table rows: #, name, role, user, host:port, 连接数."""
    endpoints = expand_connection_endpoints(env)
    counts = distribute_counts(concurrency, len(endpoints)) if endpoints else []
    rows: List[List[str]] = []
    for i, ep in enumerate(endpoints):
        n_conn = counts[i] if i < len(counts) else 0
        # multi-host shared pool: show allocated share with ≈
        if ep.get("multi_host") and concurrency > 0:
            conn_s = f"≈{n_conn}"
        else:
            conn_s = str(n_conn) if concurrency > 0 else "—"
        rows.append(
            [
                str(i + 1),
                str(ep.get("name") or "—"),
                str(ep.get("user") or "—"),
                str(ep.get("host_port") or "—"),
                conn_s,
            ]
        )
    return rows


def preparing_duration_ms(exp: dict) -> Optional[int]:
    """PREPARING start → next non-PREPARING phase (matches UI LoadProgressPanel)."""
    timeline = exp.get("timeline") or []
    if not timeline:
        return None
    prep_idx = -1
    for i, ev in enumerate(timeline):
        if str(ev.get("phase") or "") == "PREPARING":
            prep_idx = i
            break
    if prep_idx < 0:
        return None
    start = num(timeline[prep_idx].get("ts"))
    for i in range(prep_idx + 1, len(timeline)):
        if str(timeline[i].get("phase") or "") != "PREPARING":
            return int(max(0.0, num(timeline[i].get("ts")) - start))
    return None


def parse_prepare_schema_outcome_from_log(
    log_path: Optional[Path], exp: dict
) -> Optional[str]:
    """Return 'loaded' | 'skipped' from benchmark.log around PREPARING, else None."""
    if not log_path:
        return None
    path = Path(log_path)
    if not path.is_file():
        return None
    timeline = exp.get("timeline") or []
    prep_start: Optional[float] = None
    for ev in timeline:
        if str(ev.get("phase") or "") == "PREPARING":
            prep_start = num(ev.get("ts"))
            break
    if prep_start is None or prep_start <= 0:
        return None
    prep_ms = preparing_duration_ms(exp)
    # Skip checks finish in <2s; real TPC-C load spans minutes–hours. Pad generously.
    hi = prep_start + float(prep_ms if prep_ms is not None else 300_000) + 120_000.0
    lo = prep_start - 5_000.0
    exp_id = str(exp.get("experiment_id") or "")
    skip_pat = re.compile(r"skip prepareSchema|schema already present", re.I)
    load_pat = re.compile(
        r"prepareSchema:\s*creating tables|Loading Warehouse\s+\d+", re.I
    )
    saw_skip = False
    saw_load = False
    in_exp = not exp_id  # if no id, accept any line in time window
    passed_window = False
    with path.open("r", encoding="utf-8", errors="replace") as fh:
        for line in fh:
            if exp_id and exp_id in line:
                in_exp = True
            ts_ms = _log_line_ts_ms(line)
            if ts_ms is not None:
                if ts_ms > hi:
                    # Log is chronological: past PREPARING window → stop.
                    if passed_window or saw_skip or saw_load:
                        break
                    continue
                if ts_ms < lo:
                    continue
                passed_window = True
            elif exp_id and not in_exp:
                continue
            if skip_pat.search(line):
                saw_skip = True
            if load_pat.search(line):
                saw_load = True
            if saw_skip or saw_load:
                # First decisive signal in the PREPARING window is enough.
                break
    if saw_skip and not saw_load:
        return "skipped"
    if saw_load:
        return "loaded"
    if saw_skip:
        return "skipped"
    return None


def resolve_prepare_schema_action(
    *,
    prepare_requested: bool,
    recreate: bool,
    prep_ms: Optional[int],
    driver_type: str,
    log_outcome: Optional[str] = None,
) -> Tuple[bool, str]:
    """Whether PREPARING actually built/loaded schema, plus the report flag label.

    YAML ``prepareSchema: true`` only *requests* load; runtime may skip when
    warehouses/data already exist (see TpccSchemaBootstrap). Reports must not
    label a sub-second PREPARING as 「含建表/灌数」.
    """
    if recreate:
        return True, "recreateSchema=true"
    if log_outcome == "skipped":
        return False, "prepareSchema=true（已有数据，本次跳过灌数）"
    if log_outcome == "loaded":
        return True, "prepareSchema=true" if prepare_requested else "已灌数"
    if not prepare_requested:
        return False, "否 / 跳过（已有数据）"
    # Heuristic when log unavailable: tiny PREPARING cannot be a real warehouse load.
    # TPC-C 10-warehouse load is minutes+; sysbench small schemas are still multi-second.
    dt = (driver_type or "").lower()
    threshold_ms = 5_000 if dt == "tpcc" else 2_000
    if prep_ms is not None and prep_ms < threshold_ms:
        return False, "prepareSchema=true（已有数据，本次跳过灌数）"
    return True, "prepareSchema=true"


def format_preparing_duration(
    prep_ms: Optional[int], *, did_prepare_schema: bool
) -> str:
    """Human label for PREPARING wall time.

    ``did_prepare_schema`` must reflect *actual* load (not merely YAML prepareSchema).
    Skipped loads finish in ms–seconds and are *not* data-load time.
    """
    if prep_ms is None:
        return "—"
    base = fmt_duration_ms(prep_ms)
    if did_prepare_schema:
        return f"{base}（含建表/灌数）"
    # Skip load: tiny PREPARING is expected; call it out so reports aren't misread.
    if prep_ms < 5_000:
        return f"{base}（跳过灌数，仅检查已有 schema）"
    return f"{base}（跳过灌数）"


def format_init_data_volume(workload: dict, driver_type: str) -> str:
    dt = (driver_type or workload.get("driver_type") or "").lower()
    if dt == "sysbench":
        tables = int(num(workload.get("tables")))
        size = int(num(workload.get("table_size")))
        rows = int(num(workload.get("init_seed_rows")))
        if rows <= 0 and tables > 0 and size > 0:
            rows = tables * size
        if rows > 0:
            return f"{tables} 表 × {size} 行/表 ≈ **{rows:,}** 行（schema 灌数）"
        return "—"
    if dt == "tpcc":
        wh = workload.get("warehouses") or workload.get("init_seed_warehouses")
        if wh:
            return f"**{int(wh)}** 仓（TPC-C warehouses）"
        return "见 propertiesFile warehouses=（报告未解析到仓数）"
    if dt == "tsbs":
        scale = workload.get("scale")
        start = workload.get("timestamp_start") or "—"
        end = workload.get("timestamp_end") or "—"
        return f"scale={scale} · 时间窗 {start} → {end} · generate_data={workload.get('generate_data')}"
    return "—"


def is_stress_report(exp: dict) -> bool:
    """Pressure / unlimited baseline (not rate-limited steady, not HA-focused)."""
    kind = str(exp.get("test_kind") or "").strip().lower()
    if kind == "stress":
        return True
    if kind == "steady":
        return False
    gov = exp.get("governor") or {}
    enabled = bool(gov.get("enabled"))
    target = num(gov.get("targetTps") or gov.get("target_tps"), 0)
    if enabled and target > 0:
        return False
    # HA with real chaos still uses HA template even if unlimited
    chaos = exp.get("chaos") or {}
    mode = str(chaos.get("mode") or "").lower()
    if exp.get("chaos_enabled") and mode not in ("", "noop", "none", "false"):
        return False
    return not enabled or target <= 0


def format_scenario(exp: dict, workload: dict) -> List[List[str]]:
    dt = str(exp.get("driver_type") or workload.get("driver_type") or "—")
    kind = str(exp.get("test_kind") or "—")
    stress = is_stress_report(exp)
    gov = exp.get("governor") or {}
    target = gov.get("targetTps") or gov.get("target_tps")
    rows: List[List[str]] = [
        ["压测场景", benchmark_scenario_label(exp, workload)],
        [
            "测试类型",
            (
                "时序负载（TSBS；主指标 rows/s，非 OLTP 事务 TPS）"
                if dt.lower() == "tsbs"
                else (
                    "压力测试（不限速，测极限吞吐）"
                    if stress
                    else f"稳态测试（限速）· {kind}"
                )
            ),
        ],
    ]
    if not stress:
        rows.append(["Chaos / HA", "启用" if exp.get("chaos_enabled") else "关闭"])
        rows.append(["Insert HA 对账", "是" if exp.get("insert_ha_verify") else "否"])
    if gov:
        nopm_lim = gov.get("nopmLimitPerWarehouse") or gov.get("nopm_limit_per_warehouse")
        if gov.get("enabled") and num(target) > 0:
            rows.append(["限制 TPS（governor）", str(target)])
        if gov.get("enabled") and num(nopm_lim) > 0:
            rows.append(
                [
                    "NOPM/tpmC 限速（/仓）",
                    f"{nopm_lim}（官方公平使用 12.86 tpmC/W）",
                ]
            )
        if not gov.get("enabled"):
            rows.append(["限速", "关闭（无限流 / 满速发压）"])
        elif num(target) <= 0 and num(nopm_lim) <= 0:
            rows.append(["限速", "关闭（满速发压）"])
    if dt.lower() == "sysbench":
        rows.append(["发压线程数（连接数）", str(workload.get("threads") or "—")])
        rows.append(["表数 / 表前缀", f"{workload.get('tables') or '—'} / {workload.get('table_prefix') or 'sbtest'}"])
        rows.append(["每表初始行数", str(workload.get("table_size") or "—")])
        rows.append(["recreateSchema", "是" if workload.get("recreate_schema") else "否"])
        rows.append(["负载混合", str(workload.get("mix_summary") or "—")])
        mix = workload.get("mix") or {}
        if mix:
            mix_s = ", ".join(f"{k}={v}" for k, v in mix.items() if v not in (None, 0, "0"))
            if mix_s:
                rows.append(["mix 权重", mix_s])
    elif dt.lower() == "tsbs":
        rows.append(["发压 workers", str(workload.get("workers") or "—")])
        rows.append(["TSBS target", str(workload.get("tsbs_target") or "—")])
        rows.append(["useCase", str(workload.get("use_case") or "—")])
        rows.append(["runQueries", "是" if workload.get("run_queries") else "否"])
    elif dt.lower() == "tpcc":
        rows.append(["propertiesFile", str(workload.get("properties_file") or "—")])
        rows.append(["prepareSchema", "是" if workload.get("prepare_schema") else "否"])
        if workload.get("warehouses"):
            rows.append(["warehouses", str(workload.get("warehouses"))])
        conc, conc_label = resolve_driver_concurrency(exp, workload, None)
        if conc > 0:
            rows.append(["发压并发", f"{conc_label}={conc}" if conc_label else str(conc)])
    phases = workload.get("phases") or {}
    if phases:
        rows.append(
            [
                "阶段时长",
                f"load={phases.get('load_duration_sec') or 0}s · "
                f"warmup={phases.get('warming_up_sec') or 0}s · "
                f"run={phases.get('steady_sec') or 0}s",
            ]
        )
    return rows


def scenario_what_is_this(exp: dict, workload: Optional[dict] = None) -> str:
    """One-paragraph explanation of what this experiment is measuring."""
    w = workload or exp.get("workload") or {}
    dt = str(exp.get("driver_type") or w.get("driver_type") or "").lower()
    stress = is_stress_report(exp)
    ha = is_ha_report(exp)
    scene = benchmark_scenario_label(exp, w)
    if dt == "tpcc":
        wh = w.get("warehouses") or "—"
        if stress:
            return (
                f"本报告为 **TPC-C 类订单混合负载压力测试**（场景：{scene}）。"
                f"在 warehouses={wh} 规模下不限速满速发压，主要观察 **仅成功事务吞吐（TPS）与 New-Order tpmC**，"
                "并统计失败事务数/失败率；非 TPC 官方审计成绩。"
            )
        return (
            f"本报告为 **TPC-C 类稳态/HA 实验**（场景：{scene}）。"
            f"在限速或故障注入条件下观察业务连续性（RTO/RPO）与吞吐回升；warehouses={wh}。"
        )
    if dt == "sysbench":
        threads = w.get("threads") or "—"
        tables = w.get("tables") or "—"
        tsize = w.get("table_size") or "—"
        if ha:
            return (
                f"本报告为 **Sysbench OLTP 高可用实验**（场景：{scene}）。"
                f"线程={threads}，表={tables}×{tsize} 行；注入节点故障后测量业务 RTO/RPO、校验与恢复后吞吐。"
            )
        if stress:
            return (
                f"本报告为 **Sysbench OLTP 压力测试**（场景：{scene}）。"
                f"线程={threads}，表={tables}×{tsize} 行；不限速测极限吞吐，"
                "主要观察 **仅成功 TPS** 与发压端 SQL ops/延迟。"
            )
        return (
            f"本报告为 **Sysbench OLTP 稳态测试**（场景：{scene}）。"
            f"线程={threads}；在限速条件下观察稳态吞吐与稳定性。"
        )
    if dt == "tsbs":
        uc = w.get("use_case") or "—"
        rq = "读（query suite）" if w.get("run_queries") else "写（load）"
        return (
            f"本报告为 **TSBS 时序负载测试**（场景：{scene}）。"
            f"useCase={uc}，本轮以 **{rq}** 为主。"
            "主指标是 **行吞吐 rows/s**（数据行/秒），**不是** OLTP 事务 TPS；"
            "批量写入时 SQL ops 常远小于 rows/s，不宜与 Sysbench/TPC-C 横比。"
        )
    kind = "压力测试" if stress else ("高可用实验" if ha else "稳态测试")
    return f"本报告为 **{kind}**（场景：{scene}）。详见下方配置表与性能章节。"


def scenario_overview_rows(
    exp: dict,
    workload: Optional[dict],
    test_window: Optional[dict] = None,
) -> List[List[str]]:
    """Compact 测试场景说明 table (what / when / scale)."""
    w = workload or exp.get("workload") or {}
    stress = is_stress_report(exp)
    ha = is_ha_report(exp)
    tsbs = is_tsbs_report(exp, w)
    gov = exp.get("governor") or {}
    target = num(gov.get("targetTps") or gov.get("target_tps"))
    if tsbs:
        test_type = "时序负载（TSBS；主指标 rows/s，非 OLTP 事务 TPS）"
        primary = "TSBS 行吞吐 rows/s；附 JDBC SQL ops（常因批量写而 ≪ rows/s）"
    elif stress:
        test_type = "压力测试（不限速，测极限吞吐）"
        primary = "仅成功 TPS（及 TPC-C 时的仅成功 tpmC）；附失败数/失败率"
    elif ha:
        test_type = "稳态 + 高可用（故障注入）"
        primary = "业务 RTO / RPO / 校验；恢复后吞吐"
    else:
        test_type = "稳态测试（限速）"
        primary = "限速稳态 TPS / 延迟"
    rate = "关闭（满速）"
    if gov.get("enabled") and target > 0:
        rate = f"开启 · targetTps={int(target) if target == int(target) else target}"
    conc, conc_label = resolve_driver_concurrency(exp, w, None)
    scale_bits: List[str] = []
    if conc > 0:
        scale_bits.append(conc_label if conc_label and conc_label != "—" else f"并发={conc}")
    if w.get("warehouses"):
        scale_bits.append(f"warehouses={w.get('warehouses')}")
    if w.get("tables") or w.get("table_size"):
        scale_bits.append(f"表 {w.get('tables') or '—'}×{w.get('table_size') or '—'} 行")
    phases = w.get("phases") or {}
    if phases:
        scale_bits.append(
            f"warmup={phases.get('warming_up_sec') or 0}s · run={phases.get('steady_sec') or 0}s"
        )
    tw = test_window or {}
    fault = "无"
    if ha:
        chaos = (exp.get("environment") or {}).get("chaos") or exp.get("chaos") or {}
        fault = str(chaos.get("scenario") or chaos.get("mode") or "已启用")
    return [
        ["测试是什么", test_type],
        ["场景标签", benchmark_scenario_label(exp, w)],
        ["主要看什么", primary],
        ["测试时间", str(tw.get("display") or "—")],
        ["限速", rate],
        ["规模 / 时长", " · ".join(scale_bits) if scale_bits else "—"],
        ["故障注入", fault],
        ["报告模板", report_template_label(exp)],
    ]


def ssh_run(host: str, port: int, user: str, identity: str, remote: str, timeout: int = 20) -> str:
    cmd = ["ssh", "-o", "BatchMode=yes", "-o", "StrictHostKeyChecking=no", "-o", f"ConnectTimeout={timeout}"]
    if identity:
        cmd += ["-i", identity]
    if port and int(port) > 0:
        cmd += ["-p", str(int(port))]
    cmd += [f"{user}@{host}", remote]
    try:
        p = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout + 5)
    except Exception as e:
        return f"(ssh failed: {e})"
    out = (p.stdout or "").strip()
    err = (p.stderr or "").strip()
    if p.returncode != 0 and not out:
        return f"(ssh exit {p.returncode}: {err[:200]})"
    return out or err or "—"


def collect_node_hw(host: str, port: int, user: str, identity: str) -> Dict[str, str]:
    remote = (
        "export LANG=C LC_ALL=C; "
        "echo CPU_COUNT=$(nproc 2>/dev/null || echo '?'); "
        "echo MODEL=$(lscpu 2>/dev/null | awk -F: '/Model name/ {gsub(/^[ \\t]+/,\"\",$2); print $2; exit}' || echo '?'); "
        "echo MEM=$(free -h 2>/dev/null | awk '/^Mem:/ {print $2\" total / \"$3\" used\"}' || echo '?'); "
        "echo DISK=$(lsblk -d -o NAME,SIZE,TYPE,ROTA,MODEL 2>/dev/null | "
        "awk 'NR>1 && $3==\"disk\" {printf \"%s %s rota=%s %s; \", $1,$2,$4,$5}' || echo '?'); "
        "echo UNAME=$(uname -srm 2>/dev/null || echo '?')"
    )
    raw = ssh_run(host, port, user, identity, remote)
    info = {"host": host, "raw": raw}
    for line in raw.splitlines():
        if "=" in line:
            k, v = line.split("=", 1)
            info[k.strip().lower()] = v.strip()
    # Prefer readable CPU cell: "96 × Model"
    cc = info.get("cpu_count") or "?"
    model = info.get("model") or ""
    info["cpu"] = f"{cc}C {model}".strip()
    return info


def collect_db_version(
    host: str,
    port: int,
    user: str,
    identity: str,
    kwbase_home: str,
    product_hint: str = "",
) -> str:
    """Probe DB version. product_hint picks probe order — co-located peers must not steal identity
    (e.g. TiDB :4000 must not override OceanBase :2881 / KaiwuDB reports)."""
    hint = (product_hint or "").lower()
    cmds_kw = [
        f"cd {kwbase_home} 2>/dev/null && ./kwbase version 2>/dev/null | head -n 8",
        f"cd {kwbase_home} 2>/dev/null && ./kwbase sql --insecure -e 'SELECT version()' 2>/dev/null | head -n 20",
    ]
    cmds_crdb = [
        "cd /data/fyx/cockroachdb 2>/dev/null && ./cockroach version 2>/dev/null | head -n 8",
        "cd /data/fyx/cockroachdb 2>/dev/null && ./cockroach sql --insecure "
        "--host=127.0.0.1:26367 -e 'SELECT version()' 2>/dev/null | head -n 20",
        "cockroach version 2>/dev/null | head -n 8",
    ]
    cmds_tidb = [
        "mysql -h 127.0.0.1 -P 4000 -uroot --connect-timeout=3 -N -e 'SELECT VERSION()' 2>/dev/null | head -n 1",
        "tidb-server -V 2>/dev/null | head -n 3",
    ]
    import os
    import shlex

    # Password from local config/lab.env (HAB_OB_PASSWORD / OB_PASS) — never hardcode.
    ob_pw = (os.environ.get("HAB_OB_PASSWORD") or os.environ.get("OB_PASS") or "").strip()
    cmds_ob: List[str] = []
    if ob_pw:
        cmds_ob.append(
            "MYSQL_PWD="
            + shlex.quote(ob_pw)
            + " mysql -h 127.0.0.1 -P 2881 -uroot@sys --connect-timeout=3 -N "
            "-e 'SELECT VERSION()' 2>/dev/null | head -n 1"
        )
    cmds_ob.extend(
        [
            "mysql -h 127.0.0.1 -P 2881 -uroot@sys --connect-timeout=3 -N "
            "-e 'SELECT VERSION()' 2>/dev/null | head -n 1",
            "obd cluster display my_ob_cluster 2>/dev/null | head -n 30",
        ]
    )
    cmds_mysql = [
        "mysql -h 127.0.0.1 -P 3306 -uroot -proot --connect-timeout=3 -N -e 'SELECT VERSION()' 2>/dev/null | head -n 1",
        "mysql -h 127.0.0.1 -P 3306 -uroot --connect-timeout=3 -N -e 'SELECT VERSION()' 2>/dev/null | head -n 1",
    ]
    cmds_pg = ["postgres --version 2>/dev/null || psql --version 2>/dev/null || true"]
    if "cockroach" in hint:
        cmds = cmds_crdb + cmds_kw + cmds_pg + cmds_ob + cmds_tidb + cmds_mysql
    elif "kaiwu" in hint or "kwbase" in hint:
        cmds = cmds_kw + cmds_crdb + cmds_ob + cmds_tidb + cmds_mysql + cmds_pg
    elif "oceanbase" in hint:
        cmds = cmds_ob + cmds_mysql + cmds_tidb + cmds_kw + cmds_crdb + cmds_pg
    elif "tidb" in hint:
        cmds = cmds_tidb + cmds_ob + cmds_mysql + cmds_kw + cmds_crdb + cmds_pg
    elif "mysql" in hint:
        cmds = cmds_mysql + cmds_ob + cmds_tidb + cmds_kw + cmds_crdb + cmds_pg
    else:
        # Prefer kwbase when present (lab nodes often also run TiDB on :4000).
        cmds = cmds_kw + cmds_crdb + cmds_ob + cmds_tidb + cmds_mysql + cmds_pg
    for c in cmds:
        out = ssh_run(host, port, user, identity, c)
        if out and not out.startswith("(ssh"):
            text = " ".join(out.split())
            if text and text != "—":
                # Reject peer probes that clearly belong to another product.
                low = text.lower()
                if "oceanbase" in hint and ("tidb" in low or low.startswith("8.0.11-tidb")):
                    continue
                if "tidb" in hint and "oceanbase" in low:
                    continue
                if ("kaiwu" in hint or "kwbase" in hint) and (
                    "tidb" in low or "oceanbase" in low or "cockroach" in low
                ):
                    continue
                if "cockroach" in hint and (
                    "kaiwu" in low or "kwbase" in low or "tidb" in low or "oceanbase" in low
                ):
                    continue
                return text[:300]
    return "—"


# Relative tolerance for tps_stats ↔ series extrema (matches dbench check-public 7c).
TPS_STATS_REL_TOL = 0.005


def series_positive_extrema(
    series: List[Tuple[float, float]],
) -> Optional[Dict[str, float]]:
    """min/max/avg over positive samples; n is total series length (same as stats writer)."""
    if not series:
        return None
    vals = [float(v) for _, v in series if v is not None and float(v) > 0]
    if not vals:
        return None
    return {
        "min": float(min(vals)),
        "max": float(max(vals)),
        "avg": float(sum(vals) / len(vals)),
        "n": float(len(series)),
    }


def assert_stats_match_series(
    stats: Optional[Dict[str, float]],
    series: List[Tuple[float, float]],
    *,
    label: str = "tps",
    rel_tol: float = TPS_STATS_REL_TOL,
) -> None:
    """Fail hard when summary extrema disagree with the authoritative series."""
    if not series or not stats:
        return
    expected = series_positive_extrema(series)
    if expected is None:
        return
    for key in ("min", "max", "avg"):
        if stats.get(key) is None:
            raise SystemExit(
                f"[report-integrity] {label}.{key} missing while series has "
                f"{len(series)} point(s)"
            )
        got = float(stats[key])
        exp = float(expected[key])
        denom = max(abs(exp), 1e-9)
        if abs(got - exp) / denom > rel_tol:
            raise SystemExit(
                f"[report-integrity] {label}.{key}={got} mismatches series "
                f"{key}={exp} (rel_tol={rel_tol})"
            )


def load_honest_tps_stats_dict(saved: dict) -> Optional[Dict[str, float]]:
    """Accept a saved stats object only when avg/min/max are all present (no avg fill-in)."""
    if not isinstance(saved, dict) or saved.get("avg") is None:
        return None
    if saved.get("max") is None or saved.get("min") is None:
        print(
            "warn: refusing tps_stats with missing min/max (will not fill from avg)",
            file=sys.stderr,
        )
        return None
    return {
        "avg": float(saved["avg"]),
        "max": float(saved["max"]),
        "min": float(saved["min"]),
        "n": float(saved["n"]) if saved.get("n") is not None else 0.0,
    }


def copy_experiment_yaml_into_report(
    report_dir: Path, yaml_path: str
) -> Optional[Path]:
    """Bundle the experiment YAML next to report.md so dbench packs keep parameters."""
    if not yaml_path or not str(yaml_path).strip():
        return None
    src = Path(yaml_path).expanduser()
    try:
        src = src.resolve()
    except OSError:
        return None
    if not src.is_file():
        return None
    dest = report_dir / "experiment.yaml"
    try:
        report_dir.mkdir(parents=True, exist_ok=True)
        if dest.resolve() != src:
            shutil.copy2(src, dest)
        return dest
    except OSError as e:
        print(f"warn: could not copy experiment.yaml into report: {e}", file=sys.stderr)
        return None


def _tps_stats_and_markers(
    exp: dict, series: List[Tuple[float, float]]
) -> Tuple[Optional[Dict[str, float]], List[Tuple[float, float]], List[Tuple[float, str]]]:
    if not series:
        return None, [], []
    extrema = series_positive_extrema(series)
    stats = (
        {
            "min": extrema["min"],
            "max": extrema["max"],
            "avg": extrema["avg"],
            "n": extrema["n"],
        }
        if extrema
        else {
            "min": 0.0,
            "max": 0.0,
            "avg": 0.0,
            "n": float(len(series)),
        }
    )
    markers: List[Tuple[float, str]] = []
    for m in exp.get("markers") or []:
        kind = str(m.get("kind") or "")
        if kind in ("inject", "recover", "degraded"):
            markers.append((num(m.get("ts")), str(m.get("label") or kind)))
    return stats, series, markers


def experiment_created_end_ms(exp: dict) -> Tuple[Optional[int], Optional[int]]:
    timeline = exp.get("timeline") or []
    if not timeline:
        return None, None
    start = int(num(timeline[0].get("ts")))
    end = int(num(timeline[-1].get("ts")))
    if end <= start:
        end = start + 60_000
    return start, end


def first_phase_ts_ms(exp: dict, phases: Sequence[str]) -> Optional[int]:
    want = {str(p) for p in phases}
    for ev in exp.get("timeline") or []:
        if str(ev.get("phase") or "") in want:
            return int(num(ev.get("ts")))
    return None


def experiment_query_window_ms(exp: dict) -> Tuple[Optional[int], Optional[int]]:
    """UI/ts query bounds for *this* experiment only.

    Do **not** pad before CREATED: consecutive batch runs share one UI TimeSeriesStore,
    and a -30s lookback previously pulled the previous DB's peak into the next report.
    """
    created, end = experiment_created_end_ms(exp)
    if created is None:
        return None, None
    load = first_phase_ts_ms(exp, ("WARMING_UP", "STEADY"))
    start = load if load is not None else created
    if start < created:
        start = created
    return start, end


def experiment_stats_window_ms(exp: dict) -> Tuple[Optional[int], Optional[int]]:
    """Window used for avg/peak/min throughput (prefer STEADY measurement)."""
    created, end = experiment_created_end_ms(exp)
    if created is None:
        return None, None
    steady = first_phase_ts_ms(exp, ("STEADY",))
    warm = first_phase_ts_ms(exp, ("WARMING_UP", "STEADY"))
    start = steady if steady is not None else (warm if warm is not None else created)
    if start < created:
        start = created
    return start, end


def clip_series(
    series: List[Tuple[float, float]],
    start_ms: Optional[float],
    end_ms: Optional[float],
) -> List[Tuple[float, float]]:
    if not series:
        return []
    if start_ms is None and end_ms is None:
        return list(series)
    lo = float("-inf") if start_ms is None else float(start_ms)
    hi = float("inf") if end_ms is None else float(end_ms)
    return [(t, v) for t, v in series if lo <= float(t) <= hi]


def load_sidecar_xy_series(path: Path) -> List[Tuple[float, float]]:
    """Load [[ts_ms, value], ...] sidecar written by a previous report run."""
    if not path.is_file():
        return []
    try:
        raw = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return []
    out: List[Tuple[float, float]] = []
    if not isinstance(raw, list):
        return []
    for row in raw:
        if isinstance(row, (list, tuple)) and len(row) >= 2:
            out.append((float(row[0]), float(row[1])))
    out.sort(key=lambda x: x[0])
    return out


def fetch_tps_series(
    base: str,
    exp: dict,
    token: Optional[str],
    benchmark_log: str = "",
    sidecar_series: Optional[List[Tuple[float, float]]] = None,
) -> Tuple[Optional[Dict[str, float]], List[Tuple[float, float]], List[Tuple[float, str]]]:
    """Return (stats, [(ts_ms, tps), ...], [(ts_ms, label), ...] markers)."""
    ensure_markers(exp)
    q_start, q_end = experiment_query_window_ms(exp)
    s_start, s_end = experiment_stats_window_ms(exp)
    if q_start is None or q_end is None:
        return None, [], []

    body = {
        "start_nanos": int(q_start) * 1_000_000,
        "end_nanos": int(q_end) * 1_000_000,
        "sample_nanos": 5_000_000_000,
        # Query both driver metrics; coalesce below (sysbench vs tpcc — only one is live).
        "queries": [
            {"name": "bmsql.driver.tps.success"},
            {"name": "bmsql.driver.tps"},
            {"name": "jdbc.driver.tps"},
        ],
    }
    series: List[Tuple[float, float]] = []
    if base:
        try:
            data = http_post_json(f"{base}/api/ts/query", body, token=token)
            series = coalesce_tps_datapoints(data.get("results") or [])
        except SystemExit:
            series = []

    # Offline repair: prefer prior UI sidecar over a shared target/run/benchmark.log
    # (batch runs append into one log; time-window parsing can under-sample older DBs).
    if _series_positive_count(series) == 0 and sidecar_series:
        series = list(sidecar_series)
        print(f"tps: loaded {len(series)} points from sidecar", file=sys.stderr)

    if _series_positive_count(series) == 0 and benchmark_log:
        log_series = parse_tps_from_benchmark_log(
            Path(benchmark_log), float(q_start), float(q_end)
        )
        if log_series:
            series = log_series
            print(f"tps: loaded {len(series)} points from {benchmark_log}", file=sys.stderr)

    series = clip_series(series, s_start, s_end)
    if s_start is not None and q_start is not None and s_start > q_start:
        print(
            f"tps: clipped to STEADY/measurement window "
            f"[{s_start} .. {s_end}] (excluded pre-window bleed)",
            file=sys.stderr,
        )
    return _tps_stats_and_markers(exp, series)


def fetch_nopm_series(
    base: str,
    exp: dict,
    token: Optional[str],
    benchmark_log: str = "",
    sidecar_series: Optional[List[Tuple[float, float]]] = None,
) -> Tuple[Optional[Dict[str, float]], List[Tuple[float, float]]]:
    """Return (stats, [(ts_ms, nopm), ...]). NOPM ≡ tpmC (New-Order per minute)."""
    ensure_markers(exp)
    q_start, q_end = experiment_query_window_ms(exp)
    s_start, s_end = experiment_stats_window_ms(exp)
    if q_start is None or q_end is None:
        return None, []

    body = {
        "start_nanos": int(q_start) * 1_000_000,
        "end_nanos": int(q_end) * 1_000_000,
        "sample_nanos": 5_000_000_000,
        "queries": [
            {"name": "bmsql.driver.nopm.success"},
            {"name": "bmsql.driver.nopm"},
        ],
    }
    series: List[Tuple[float, float]] = []
    if base:
        try:
            data = http_post_json(f"{base}/api/ts/query", body, token=token)
            series = coalesce_tps_datapoints(data.get("results") or [])
        except SystemExit:
            series = []

    if _series_positive_count(series) == 0 and sidecar_series:
        series = list(sidecar_series)
        print(f"nopm/tpmC: loaded {len(series)} points from sidecar", file=sys.stderr)

    if _series_positive_count(series) == 0 and benchmark_log:
        log_series = parse_nopm_from_benchmark_log(
            Path(benchmark_log), float(q_start), float(q_end)
        )
        if log_series:
            series = log_series
            print(f"nopm/tpmC: loaded {len(series)} points from {benchmark_log}", file=sys.stderr)

    series = clip_series(series, s_start, s_end)
    stats, _, _ = _tps_stats_and_markers(exp, series)
    return stats, series


def coalesce_tps_datapoints(results: List[dict]) -> List[Tuple[float, float]]:
    """Merge jdbc.driver.tps + bmsql.driver.tps without zigzagging to zero.

    The UI stores both names; only one is populated for a given driver. Naively
    concatenating datapoints yields duplicate timestamps (real, 0) and a
    sawtooth chart. Prefer the metric with more positive samples; if both have
    signal, take max per timestamp.

    Result rows use {@code query.name} (same as Console UI), not a top-level name.
    """
    by_name: Dict[str, List[Tuple[float, float]]] = {}
    for i, r in enumerate(results):
        q = r.get("query") if isinstance(r.get("query"), dict) else {}
        name = str(q.get("name") or r.get("name") or f"series-{i}")
        pts: List[Tuple[float, float]] = []
        for p in r.get("datapoints") or []:
            ts = num(p.get("timestamp_nanos")) / 1_000_000.0
            pts.append((ts, num(p.get("value"))))
        pts.sort(key=lambda x: x[0])
        if pts:
            by_name[name] = pts
    if not by_name:
        return []

    def positive_count(pts: List[Tuple[float, float]]) -> int:
        return sum(1 for _, v in pts if v > 0)

    ranked = sorted(by_name.items(), key=lambda kv: positive_count(kv[1]), reverse=True)
    best_pts = ranked[0][1]
    if len(ranked) == 1 or positive_count(ranked[1][1]) == 0:
        return best_pts

    # Both metrics have non-zero samples (unusual) — coalesce by max at each ts.
    merged: Dict[float, float] = {}
    for _, pts in by_name.items():
        for ts, v in pts:
            prev = merged.get(ts)
            if prev is None or v > prev:
                merged[ts] = v
    return sorted(merged.items(), key=lambda x: x[0])


def _series_positive_count(series: List[Tuple[float, float]]) -> int:
    return sum(1 for _, v in series if v > 0)


DRIVER_SQL_METRICS = {
    "select": "driver.sql.select.count",
    "insert": "driver.sql.insert.count",
    "update": "driver.sql.update.count",
    "delete": "driver.sql.delete.count",
    "latency_max": "driver.sql.latency.max",
    "bytes_in": "driver.sql.bytesin",
    "bytes_out": "driver.sql.bytesout",
}


def _series_stats(series: List[Tuple[float, float]], *, drop_zero: bool = True) -> Optional[Dict[str, float]]:
    vals = [v for _, v in series if (not drop_zero or v > 0)]
    if not vals and series:
        vals = [v for _, v in series]
    if not vals:
        return None
    return {
        "min": float(min(vals)),
        "max": float(max(vals)),
        "avg": float(sum(vals) / len(vals)),
        "n": float(len(vals)),
    }


def _align_sum_ops(
    by_name: Dict[str, List[Tuple[float, float]]],
) -> List[Tuple[float, float]]:
    """Sum SELECT+INSERT+UPDATE+DELETE rates on ~1s buckets."""
    keys = ("select", "insert", "update", "delete")
    buckets: Dict[int, Dict[str, float]] = {}
    for key in keys:
        for ts, v in by_name.get(key) or []:
            b = int(ts // 1000.0)
            buckets.setdefault(b, {})[key] = float(v)
    out: List[Tuple[float, float]] = []
    for b in sorted(buckets):
        parts = buckets[b]
        out.append((float(b * 1000), sum(parts.get(k, 0.0) for k in keys)))
    return out


def fetch_named_ts_series(
    base: str,
    exp: dict,
    token: Optional[str],
    names: List[str],
) -> Dict[str, List[Tuple[float, float]]]:
    q_start, q_end = experiment_query_window_ms(exp)
    s_start, s_end = experiment_stats_window_ms(exp)
    if not base or q_start is None or q_end is None or not names:
        return {}
    body = {
        "start_nanos": int(q_start) * 1_000_000,
        "end_nanos": int(q_end) * 1_000_000,
        "sample_nanos": 5_000_000_000,
        "queries": [{"name": n} for n in names],
    }
    out: Dict[str, List[Tuple[float, float]]] = {n: [] for n in names}
    try:
        data = http_post_json(f"{base}/api/ts/query", body, token=token)
    except SystemExit:
        return out
    for r in data.get("results") or []:
        name = str((r.get("query") or {}).get("name") or "")
        if name not in out:
            continue
        pts: List[Tuple[float, float]] = []
        for p in r.get("datapoints") or []:
            pts.append((num(p.get("timestamp_nanos")) / 1_000_000.0, num(p.get("value"))))
        pts.sort(key=lambda x: x[0])
        out[name] = clip_series(pts, s_start, s_end)
    return out


def fetch_driver_sql_bundle(
    base: str,
    exp: dict,
    token: Optional[str],
    sidecar: Optional[Path] = None,
) -> Dict[str, Any]:
    """Pull Monitor-page driver SQL rates (ops/s, bytes/s, latency max)."""
    name_to_key = {v: k for k, v in DRIVER_SQL_METRICS.items()}
    raw = fetch_named_ts_series(base, exp, token, list(DRIVER_SQL_METRICS.values()))
    by_key: Dict[str, List[Tuple[float, float]]] = {
        name_to_key[n]: pts for n, pts in raw.items() if n in name_to_key
    }

    # Offline repair from driver_sql.json sidecar (clip to this experiment).
    if not any(by_key.values()) and sidecar and sidecar.is_file():
        try:
            data = json.loads(sidecar.read_text(encoding="utf-8"))
            s_start, s_end = experiment_stats_window_ms(exp)
            series_raw = data.get("series") if isinstance(data, dict) else {}
            if isinstance(series_raw, dict):
                for key, pts in series_raw.items():
                    if not isinstance(pts, list):
                        continue
                    parsed: List[Tuple[float, float]] = []
                    for row in pts:
                        if isinstance(row, (list, tuple)) and len(row) >= 2:
                            parsed.append((float(row[0]), float(row[1])))
                    by_key[str(key)] = clip_series(parsed, s_start, s_end)
                print(
                    f"sql: loaded sidecar series keys={sorted(by_key)}",
                    file=sys.stderr,
                )
        except (OSError, json.JSONDecodeError, TypeError, ValueError) as e:
            print(f"warn: driver_sql sidecar: {e}", file=sys.stderr)

    stats: Dict[str, Dict[str, float]] = {}
    for key, pts in by_key.items():
        st = _series_stats(pts, drop_zero=True)
        if st:
            stats[key] = st
    ops_sum = _align_sum_ops(by_key)
    ops_st = _series_stats(ops_sum, drop_zero=True)
    if ops_st:
        stats["ops_total"] = ops_st
    return {"series": by_key, "stats": stats, "ops_sum_series": ops_sum}


def fetch_driver_statements(
    base: str, token: Optional[str], sidecar: Optional[Path] = None
) -> List[dict]:
    rows: List[dict] = []
    if sidecar and sidecar.is_file():
        try:
            data = json.loads(sidecar.read_text(encoding="utf-8"))
            if isinstance(data, list):
                rows = [r for r in data if isinstance(r, dict)]
            elif isinstance(data, dict):
                rows = [r for r in (data.get("rows") or []) if isinstance(r, dict)]
        except (OSError, json.JSONDecodeError) as e:
            print(f"warn: statements sidecar: {e}", file=sys.stderr)
    if rows:
        return rows
    if not base:
        return []
    try:
        data = http_get_json(f"{base}/api/driver/statements", token=token)
    except SystemExit as e:
        print(f"warn: statements skipped: {e}", file=sys.stderr)
        return []
    return [r for r in (data.get("rows") or []) if isinstance(r, dict)]


def fmt_bytes_rate(v: float) -> str:
    x = abs(float(v))
    if x >= 1_000_000:
        return f"{v / 1_000_000:.2f} MB/s"
    if x >= 1_000:
        return f"{v / 1_000:.1f} KB/s"
    return f"{v:.0f} B/s"


def plot_driver_sql_charts(
    out_dir: Path,
    bundle: Dict[str, Any],
    title: str,
) -> List[Path]:
    """Write sql_ops.png / sql_bytes.png / sql_latency.png; return paths that succeeded."""
    series = bundle.get("series") or {}
    if not any(series.values()):
        return []
    try:
        import matplotlib

        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        from matplotlib.dates import DateFormatter
    except ImportError:
        print("warn: matplotlib not installed; skip SQL charts", file=sys.stderr)
        return []

    written: List[Path] = []

    def _plot(
        path: Path,
        items: List[Tuple[str, List[Tuple[float, float]], str]],
        ylabel: str,
        ttl: str,
        *,
        scale_bytes: bool = False,
    ) -> None:
        fig, ax = plt.subplots(figsize=(11, 3.6), dpi=120)
        any_pts = False
        all_ys: List[float] = []
        plotted: List[Tuple[Any, ...]] = []
        for label, pts, color in items:
            if not pts:
                continue
            any_pts = True
            xs = [datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL) for ts, _ in pts]
            ys = [float(v) for _, v in pts]
            all_ys.extend(ys)
            plotted.append((xs, ys, color, label))
        if not any_pts:
            plt.close(fig)
            return
        y_label = ylabel
        if scale_bytes:
            from matplotlib.ticker import FuncFormatter

            divisor, unit = _auto_bytes_unit(max(all_ys) if all_ys else 0)
            y_label = f"{unit}/s"
            ttl = f"{ttl} ({y_label})"
            for xs, ys, color, label in plotted:
                ax.plot(
                    xs,
                    [v / divisor for v in ys],
                    color=color,
                    linewidth=1.4,
                    label=label,
                )
            ax.yaxis.set_major_formatter(
                FuncFormatter(lambda v, _pos: f"{v:.2f}" if abs(v) < 10 else f"{v:.1f}")
            )
        else:
            for xs, ys, color, label in plotted:
                ax.plot(xs, ys, color=color, linewidth=1.4, label=label)
        ax.set_title(ttl)
        ax.set_ylabel(y_label)
        ax.grid(True, alpha=0.3)
        ax.legend(loc="upper right", fontsize=8)
        ax.xaxis.set_major_formatter(DateFormatter("%H:%M:%S", tz=TZ_LOCAL))
        fig.autofmt_xdate()
        fig.tight_layout()
        fig.savefig(path)
        plt.close(fig)
        written.append(path)

    _plot(
        out_dir / "sql_ops.png",
        [
            ("SELECT", series.get("select") or [], "#1a73e8"),
            ("INSERT", series.get("insert") or [], "#34a853"),
            ("UPDATE", series.get("update") or [], "#f9ab00"),
            ("DELETE", series.get("delete") or [], "#ea4335"),
        ],
        "ops / s",
        f"SQL ops/s — {title}",
    )
    _plot(
        out_dir / "sql_bytes.png",
        [
            ("Bytes In", series.get("bytes_in") or [], "#1a73e8"),
            ("Bytes Out", series.get("bytes_out") or [], "#34a853"),
        ],
        "bytes / s",
        f"SQL Byte Traffic — {title}",
        scale_bytes=True,
    )
    _plot(
        out_dir / "sql_latency.png",
        [
            ("SQL Max", series.get("latency_max") or [], "#1a73e8"),
        ],
        "ms",
        f"Client latency SQL Max — {title}",
    )
    return written


def plot_tps_chart(
    out_png: Path,
    series: List[Tuple[float, float]],
    markers: List[Tuple[float, str]],
    title: str,
    *,
    ylabel: str = "TPS",
    series_label: Optional[str] = None,
) -> bool:
    if not series:
        return False
    try:
        import matplotlib

        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        from matplotlib.dates import DateFormatter
    except ImportError:
        print("warn: matplotlib not installed; skip chart", file=sys.stderr)
        return False

    # Drop long leading/trailing zero fill so the line stays continuous on real load.
    plot_series = trim_tps_edge_zeros(series)
    if not plot_series:
        plot_series = series

    xs = [datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL) for ts, _ in plot_series]
    ys = [v for _, v in plot_series]
    fig, ax = plt.subplots(figsize=(11, 4.2), dpi=120)
    ax.plot(
        xs,
        ys,
        color="#34a853" if ylabel == "TPS" else "#0788ff",
        linewidth=1.6,
        label=series_label or ylabel,
    )
    _, ymax = ax.get_ylim()
    if ymax <= 0:
        ymax = max(ys + [1.0])
    label_map = {
        "故障注入": "inject",
        "业务恢复": "recover",
        "业务跌落": "degraded",
        "注入": "inject",
        "恢复": "recover",
        "跌落": "degraded",
    }
    colors = {
        "inject": "#ea4335",
        "recover": "#f9ab00",
        "degraded": "#f9ab00",
        "node_restart": "#34a853",
    }
    for ts, label in markers:
        if ts <= 0:
            continue
        x = datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL)
        eng = label_map.get(label, label if label.isascii() else "event")
        color = colors.get(eng, "#7eb8ff")
        ax.axvline(x, color=color, linestyle="--", linewidth=1.0, alpha=0.85)
        ax.text(
            x,
            ymax,
            eng,
            rotation=90,
            va="top",
            ha="right",
            fontsize=7,
            color=color,
        )
    ax.set_title(title)
    ax.set_ylabel(ylabel)
    ax.set_xlabel("Time (UTC+8)")
    ax.grid(True, linestyle=":", alpha=0.5)
    ax.legend(loc="upper right")
    ax.xaxis.set_major_formatter(DateFormatter("%H:%M:%S", tz=TZ_LOCAL))
    fig.autofmt_xdate()
    out_png.parent.mkdir(parents=True, exist_ok=True)
    fig.tight_layout()
    fig.savefig(out_png)
    plt.close(fig)
    return True


def load_host_metrics_dir(report_dir: Path) -> List[Dict[str, Any]]:
    """Load per-host metrics.csv under report_dir/host_metrics/<host>/."""
    root = report_dir / "host_metrics"
    if not root.is_dir():
        return []
    out: List[Dict[str, Any]] = []
    for host_dir in sorted(p for p in root.iterdir() if p.is_dir()):
        csv_path = host_dir / "metrics.csv"
        summary_path = host_dir / "summary.json"
        series: Dict[str, List[Tuple[float, float]]] = {
            "cpu_util": [],
            "mem_used_pct": [],
            "mem_used_bytes": [],
            "disk_read_bps": [],
            "disk_write_bps": [],
            "disk_util": [],
            "cg_mem_current": [],
            "cg_mem_max": [],
            "cg_mem_over": [],
            "cg_cpu_util": [],
            "cg_cpu_quota_cores": [],
            "cg_mem_pct": [],
            "host_cpu_util": [],
            "host_mem_used_bytes": [],
            "host_mem_used_pct": [],
        }
        # Empty cells stay missing so an old CSV is not turned into zeros.
        cg_keys = {
            "cg_mem_current",
            "cg_mem_max",
            "cg_mem_over",
            "cg_cpu_util",
            "cg_cpu_quota_cores",
            "cg_mem_pct",
            "host_cpu_util",
            "host_mem_used_bytes",
            "host_mem_used_pct",
        }
        if csv_path.is_file():
            try:
                import csv as csvmod

                with csv_path.open(encoding="utf-8") as f:
                    reader = csvmod.DictReader(f)
                    for row in reader:
                        try:
                            ts = float(row.get("epoch_ms") or 0)
                        except ValueError:
                            continue
                        if ts <= 0:
                            continue
                        for key in series:
                            raw = row.get(key)
                            if key in cg_keys and (raw is None or str(raw).strip() == ""):
                                continue
                            try:
                                series[key].append((ts, float(raw or 0)))
                            except ValueError:
                                pass
            except OSError as e:
                print(f"warn: read {csv_path}: {e}", file=sys.stderr)
        summary: Dict[str, Any] = {}
        if summary_path.is_file():
            try:
                summary = json.loads(summary_path.read_text(encoding="utf-8"))
            except (OSError, json.JSONDecodeError) as e:
                print(f"warn: read {summary_path}: {e}", file=sys.stderr)
        host = str(summary.get("host") or host_dir.name)
        out.append({"host": host, "dir": str(host_dir), "series": series, "summary": summary})
    return out


def load_datadir_size(report_dir: Path) -> Optional[Dict[str, Any]]:
    path = report_dir / "datadir_size.json"
    if not path.is_file():
        return None
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as e:
        print(f"warn: read {path}: {e}", file=sys.stderr)
        return None


def _human_bytes(n: Any) -> str:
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


def oceanbase_paths_include_clog(paths: Any) -> bool:
    """True if measured paths cover OB whole tree or redo/clog."""
    if not isinstance(paths, list):
        return False
    for p in paths:
        s = str(p).rstrip("/")
        if s == "/data/fyx/ssd/oceanbase":
            return True
        if "/oceanbase/logs" in s or s.endswith("/clog") or "/clog/" in s:
            return True
    return False


def _auto_bytes_unit(peak: float) -> Tuple[float, str]:
    """Pick divisor + unit label for byte rates / totals (binary 1024)."""
    try:
        p = abs(float(peak))
    except (TypeError, ValueError):
        p = 0.0
    if p >= 1024**3:
        return float(1024**3), "GB"
    if p >= 1024**2:
        return float(1024**2), "MB"
    if p >= 1024:
        return float(1024), "KB"
    return 1.0, "B"


def integrate_disk_bytes(pts: List[Tuple[float, float]]) -> float:
    """Integrate bps series → total bytes (trapezoid via right-sample × Δt)."""
    if not pts or len(pts) < 2:
        return 0.0
    total = 0.0
    for i in range(1, len(pts)):
        dt = (pts[i][0] - pts[i - 1][0]) / 1000.0
        if dt > 0:
            total += float(pts[i][1]) * dt
    return total


def is_pure_insert_workload(exp: Optional[dict]) -> bool:
    """Compression ratio is only meaningful for insert-only sysbench (or equiv.)."""
    if not exp:
        return False
    w = exp.get("workload") or {}
    summary = str(w.get("mix_summary") or "").strip().lower().replace("_", "-")
    if summary == "insert-only":
        return True
    mix = w.get("mix") or {}
    if not isinstance(mix, dict) or not mix:
        return False
    try:
        ins = int(mix.get("insert") or 0)
        other = sum(int(mix.get(k) or 0) for k in mix if k != "insert")
    except (TypeError, ValueError):
        return False
    return ins > 0 and other == 0


def enrich_datadir_size(
    datadir_size: Optional[Dict[str, Any]],
    host_metrics: List[Dict[str, Any]],
    *,
    compute_compression: bool = False,
) -> Optional[Dict[str, Any]]:
    """
    Fill directory usage (+ optional compression for pure-insert only):
      original_bytes = disk_write_bytes_total (user write IO)
      growth = after - before  (after prepare/drop baseline)
      compression_ratio = original_bytes / growth   (growth > 0, insert-only)
    """
    ds: Dict[str, Any] = dict(datadir_size or {})
    if not ds and not host_metrics:
        return None

    # Prefer per-host summary / metrics.csv integration
    nodes_in = list(ds.get("nodes") or [])
    by_host = {str(n.get("host") or ""): dict(n) for n in nodes_in}
    cluster_write = 0.0
    cluster_read = 0.0
    cluster_before = float(ds.get("cluster_bytes_before") or 0)
    cluster_after = float(ds.get("cluster_bytes_after") or 0)

    if host_metrics:
        cluster_before = 0.0
        cluster_after = 0.0
        nodes_out: List[Dict[str, Any]] = []
        for h in host_metrics:
            host = str(h.get("host") or "—")
            summary = h.get("summary") or {}
            ser = h.get("series") or {}
            before = 0.0
            after = 0.0
            bb = summary.get("bytes_before")
            ba = summary.get("bytes_after")
            if isinstance(bb, dict):
                before = float(bb.get("_total") or 0)
            elif isinstance(bb, (int, float)):
                before = float(bb)
            if isinstance(ba, dict):
                after = float(ba.get("_total") or 0)
            elif isinstance(ba, (int, float)):
                after = float(ba)
            write_b = summary.get("disk_write_bytes_total")
            read_b = summary.get("disk_read_bytes_total")
            if not isinstance(write_b, (int, float)) or float(write_b) <= 0:
                write_b = integrate_disk_bytes(ser.get("disk_write_bps") or [])
            if not isinstance(read_b, (int, float)) or float(read_b) <= 0:
                read_b = integrate_disk_bytes(ser.get("disk_read_bps") or [])
            growth = after - before
            write_b = float(write_b or 0)
            read_b = float(read_b or 0)
            ratio = None
            if compute_compression and write_b > 0 and growth > 0:
                ratio = write_b / growth
            node = {
                "host": host,
                "bytes_before": int(before),
                "bytes_after": int(after),
                "growth_bytes": int(growth),
                "disk_read_bytes_total": int(read_b),
                "disk_write_bytes_total": int(write_b),
                "compression_ratio": ratio,
                "disk_device": summary.get("disk_device")
                or (by_host.get(host) or {}).get("disk_device"),
                "data_paths": summary.get("data_paths")
                or (by_host.get(host) or {}).get("data_paths"),
                "metrics_csv": True,
            }
            nodes_out.append(node)
            cluster_before += before
            cluster_after += after
            cluster_write += write_b
            cluster_read += read_b
            if not ds.get("data_paths") and summary.get("data_paths"):
                ds["data_paths"] = summary.get("data_paths")
        ds["nodes"] = nodes_out
    else:
        cluster_write = float(ds.get("disk_write_bytes_total") or 0)
        cluster_read = float(ds.get("disk_read_bytes_total") or 0)
        # Clear stale ratios on nodes when not computing compression
        if not compute_compression:
            for n in ds.get("nodes") or []:
                if isinstance(n, dict):
                    n["compression_ratio"] = None

    growth = cluster_after - cluster_before
    # logicalDataBytes override when present as original
    original = ds.get("logical_bytes") or ds.get("original_bytes") or cluster_write
    try:
        original_f = float(original or 0)
    except (TypeError, ValueError):
        original_f = float(cluster_write or 0)
    ds["cluster_bytes_before"] = int(cluster_before)
    ds["cluster_bytes_after"] = int(cluster_after)
    ds["growth_bytes"] = int(growth)
    ds["disk_write_bytes_total"] = int(cluster_write)
    ds["disk_read_bytes_total"] = int(cluster_read)
    ds["pure_insert"] = bool(compute_compression)
    if compute_compression:
        ds["original_bytes"] = int(original_f) if original_f > 0 else None
        if original_f > 0 and growth > 0:
            ds["compression_ratio"] = original_f / growth
        else:
            ds["compression_ratio"] = None
        ds["note"] = (
            "compression_ratio = original_bytes / (dir_after - dir_before); "
            "only for pure-insert workloads; "
            "original_bytes = disk write IO during test (or logicalDataBytes)"
        )
    else:
        ds["original_bytes"] = None
        ds["compression_ratio"] = None
        ds["note"] = (
            "non-insert / mixed workload: report directory usage only; "
            "compression_ratio is not computed"
        )
    return ds


def plot_host_metrics_charts(
    report_dir: Path,
    hosts: List[Dict[str, Any]],
    markers: List[Tuple[float, str]],
    title: str,
) -> Dict[str, str]:
    """Write host_cpu.png / host_mem.png / host_disk_io.png; return {key: filename}."""
    if not hosts:
        return {}
    try:
        import matplotlib

        matplotlib.use("Agg")
        import matplotlib.pyplot as plt
        from matplotlib.dates import DateFormatter
    except ImportError:
        print("warn: matplotlib not installed; skip host metrics charts", file=sys.stderr)
        return {}

    colors = ["#1a73e8", "#ea4335", "#34a853", "#f9ab00", "#a142f4", "#00acc1"]
    rels: Dict[str, str] = {}

    def _draw(
        filename: str,
        ylabel: str,
        series_key: str,
        secondary_key: Optional[str] = None,
        secondary_label: Optional[str] = None,
    ) -> None:
        fig, ax = plt.subplots(figsize=(11, 3.8), dpi=120)
        any_pts = False
        for i, h in enumerate(hosts):
            pts = (h.get("series") or {}).get(series_key) or []
            if not pts:
                continue
            any_pts = True
            xs = [datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL) for ts, _ in pts]
            ys = [v for _, v in pts]
            label = str(h.get("host") or f"node{i}")
            if secondary_key:
                label = f"{label} {series_key}"
            ax.plot(xs, ys, color=colors[i % len(colors)], linewidth=1.4, label=label)
            if secondary_key:
                pts2 = (h.get("series") or {}).get(secondary_key) or []
                if pts2:
                    xs2 = [datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL) for ts, _ in pts2]
                    ys2 = [v for _, v in pts2]
                    ax.plot(
                        xs2,
                        ys2,
                        color=colors[i % len(colors)],
                        linewidth=1.2,
                        linestyle="--",
                        label=f"{h.get('host')} {secondary_label or secondary_key}",
                    )
        if not any_pts:
            plt.close(fig)
            return
        for ts, label in markers or []:
            if ts <= 0:
                continue
            x = datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL)
            ax.axvline(x, color="#ea4335", linestyle="--", linewidth=0.9, alpha=0.7)
        ax.set_title(f"{title} — {ylabel}")
        ax.set_ylabel(ylabel)
        ax.set_xlabel("Time (UTC+8)")
        ax.grid(True, linestyle=":", alpha=0.5)
        ax.legend(loc="upper right", fontsize=8)
        ax.xaxis.set_major_formatter(DateFormatter("%H:%M:%S", tz=TZ_LOCAL))
        fig.autofmt_xdate()
        path = report_dir / filename
        fig.tight_layout()
        fig.savefig(path)
        plt.close(fig)
        rels[filename.replace(".png", "").replace("host_", "")] = filename

    has_cg_cpu = any((h.get("series") or {}).get("cg_cpu_util") for h in hosts)
    has_cg_mem_pct = any((h.get("series") or {}).get("cg_mem_pct") for h in hosts)
    if has_cg_cpu:
        _draw("host_cpu.png", "CPU % of cgroup quota", "cg_cpu_util")
    else:
        _draw("host_cpu.png", "CPU %util", "cpu_util")
    if has_cg_mem_pct:
        _draw("host_mem.png", "Memory % of cgroup limit", "cg_mem_pct")
    else:
        _draw("host_mem.png", "Host memory %used", "mem_used_pct")
    _draw("host_cgroup_mem.png", "cgroup memory bytes", "cg_mem_current", "cg_mem_max", "limit")
    # disk: read + write bps — Y-axis auto-scaled to KB/s, MB/s, or GB/s
    fig, ax = plt.subplots(figsize=(11, 3.8), dpi=120)
    any_pts = False
    all_ys: List[float] = []
    plotted: List[Tuple[Any, ...]] = []
    for i, h in enumerate(hosts):
        host = str(h.get("host") or f"node{i}")
        for key, style, suffix in (
            ("disk_read_bps", "-", "read"),
            ("disk_write_bps", "--", "write"),
        ):
            pts = (h.get("series") or {}).get(key) or []
            if not pts:
                continue
            any_pts = True
            xs = [datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL) for ts, _ in pts]
            ys = [float(v) for _, v in pts]
            all_ys.extend(ys)
            plotted.append((xs, ys, colors[i % len(colors)], style, f"{host} {suffix}"))
    if any_pts:
        from matplotlib.ticker import FuncFormatter

        divisor, unit = _auto_bytes_unit(max(all_ys) if all_ys else 0)
        rate_unit = f"{unit}/s"
        for xs, ys, color, style, label in plotted:
            ax.plot(
                xs,
                [v / divisor for v in ys],
                color=color,
                linewidth=1.3,
                linestyle=style,
                label=label,
            )
        for ts, label in markers or []:
            if ts <= 0:
                continue
            x = datetime.fromtimestamp(ts / 1000.0, TZ_LOCAL)
            ax.axvline(x, color="#ea4335", linestyle="--", linewidth=0.9, alpha=0.7)
        ax.set_title(f"{title} — Disk IO ({rate_unit})")
        ax.set_ylabel(rate_unit)
        ax.set_xlabel("Time (UTC+8)")
        ax.yaxis.set_major_formatter(
            FuncFormatter(lambda v, _pos: f"{v:.2f}" if abs(v) < 10 else f"{v:.1f}")
        )
        ax.grid(True, linestyle=":", alpha=0.5)
        ax.legend(loc="upper right", fontsize=8)
        ax.xaxis.set_major_formatter(DateFormatter("%H:%M:%S", tz=TZ_LOCAL))
        fig.autofmt_xdate()
        path = report_dir / "host_disk_io.png"
        fig.tight_layout()
        fig.savefig(path)
        rels["disk_io"] = "host_disk_io.png"
    plt.close(fig)

    # normalize keys used by build_report
    mapped: Dict[str, str] = {}
    if "cpu" in rels or "host_cpu.png" in rels.values():
        mapped["cpu"] = rels.get("cpu") or "host_cpu.png"
    if (report_dir / "host_cpu.png").is_file():
        mapped["cpu"] = "host_cpu.png"
    if (report_dir / "host_mem.png").is_file():
        mapped["mem"] = "host_mem.png"
    if (report_dir / "host_disk_io.png").is_file():
        mapped["disk_io"] = "host_disk_io.png"
    if (report_dir / "host_cgroup_mem.png").is_file():
        mapped["cgroup_mem"] = "host_cgroup_mem.png"
    return mapped


def series_avg_max(pts: List[Tuple[float, float]]) -> Tuple[str, str]:
    if not pts:
        return "—", "—"
    ys = [v for _, v in pts]
    return f"{sum(ys) / len(ys):.1f}", f"{max(ys):.1f}"


def format_cpu_quota(pts: List[Tuple[float, float]]) -> str:
    """cpu.max as a core count. Empty series means no numeric quota."""
    if not pts:
        return "不限制"
    v = float(pts[-1][1])
    if v <= 0:
        return "不限制"
    if abs(v - round(v)) < 0.05:
        return f"{int(round(v))} 核"
    return f"{v:.2f} 核"


def trim_tps_edge_zeros(
    series: List[Tuple[float, float]],
) -> List[Tuple[float, float]]:
    """Keep the active TPS window; strip zero fill before first / after last sample."""
    if not series:
        return []
    lo = 0
    hi = len(series) - 1
    while lo <= hi and series[lo][1] <= 0:
        lo += 1
    while hi >= lo and series[hi][1] <= 0:
        hi -= 1
    if lo > hi:
        return []
    return series[lo : hi + 1]


def extract_start_cmds_from_recover(recover_cmd: str) -> str:
    """Pull the kwbase/postgres start portion from a recover shell one-liner for readability."""
    if not recover_cmd:
        return ""
    m = re.search(r"(\./kwbase start[^;'\"]+)", recover_cmd)
    if m:
        return m.group(1).strip()
    m = re.search(r"(systemctl\s+start[^;'\"]+)", recover_cmd)
    if m:
        return m.group(1).strip()
    return ""


def _md_inline(s: str) -> str:
    s = html.escape(s)
    s = re.sub(r"`([^`]+)`", r"<code>\1</code>", s)
    s = re.sub(r"\*\*([^*]+)\*\*", r"<strong>\1</strong>", s)
    s = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", r'<a href="\2">\1</a>', s)
    return s


def _embed_img_html(asset_dir: Path, src: str, alt: str) -> str:
    """Embed local PNG/JPEG as data URI; leave remote/data URIs alone."""
    raw = (src or "").strip()
    if raw.startswith("data:"):
        return (
            f'<div class="chart"><img src="{html.escape(raw, quote=True)}" '
            f'alt="{html.escape(alt)}" /></div>'
        )
    if raw.startswith("http://") or raw.startswith("https://"):
        return (
            f'<div class="chart"><img src="{html.escape(raw, quote=True)}" '
            f'alt="{html.escape(alt)}" /></div>'
        )
    path = Path(raw)
    if not path.is_absolute():
        path = (asset_dir / raw.lstrip("./")).resolve()
    if not path.is_file():
        return f"<p><em>（缺图：{html.escape(raw)}）</em></p>"
    mime = "image/png"
    if path.suffix.lower() in (".jpg", ".jpeg"):
        mime = "image/jpeg"
    elif path.suffix.lower() == ".webp":
        mime = "image/webp"
    b64 = base64.b64encode(path.read_bytes()).decode("ascii")
    return (
        f'<div class="chart"><img src="data:{mime};base64,{b64}" '
        f'alt="{html.escape(alt)}" /></div>'
    )


def md_to_simple_html(md_text: str, asset_dir: Optional[Path] = None) -> str:
    """Minimal Markdown → HTML (headings, lists, tables, images, paragraphs)."""
    base = asset_dir or Path(".")
    lines = md_text.splitlines()
    out: List[str] = []
    i = 0
    while i < len(lines):
        line = lines[i]
        if not line.strip():
            i += 1
            continue
        img = re.match(r"^!\[([^\]]*)\]\(([^)]+)\)\s*$", line.strip())
        if img:
            out.append(_embed_img_html(base, img.group(2).strip(), img.group(1).strip()))
            i += 1
            continue
        if line.startswith("# "):
            out.append(f"<h1>{_md_inline(line[2:].strip())}</h1>")
            i += 1
            continue
        if line.startswith("## "):
            out.append(f"<h2>{_md_inline(line[3:].strip())}</h2>")
            i += 1
            continue
        if line.startswith("### "):
            out.append(f"<h3>{_md_inline(line[4:].strip())}</h3>")
            i += 1
            continue
        if line.startswith("> "):
            out.append(f"<blockquote>{_md_inline(line[2:].strip())}</blockquote>")
            i += 1
            continue
        if line.startswith("- "):
            items = []
            while i < len(lines) and lines[i].startswith("- "):
                items.append(f"<li>{_md_inline(lines[i][2:].strip())}</li>")
                i += 1
            out.append("<ul>" + "".join(items) + "</ul>")
            continue
        if line.startswith("|") and i + 1 < len(lines) and re.match(r"^\|[\s|:-]+$", lines[i + 1]):
            headers = [c.strip() for c in line.strip("|").split("|")]
            i += 2
            rows = []
            while i < len(lines) and lines[i].startswith("|"):
                cells = [c.strip() for c in lines[i].strip("|").split("|")]
                rows.append(cells)
                i += 1
            th = "".join(f"<th>{_md_inline(h)}</th>" for h in headers)
            trs = []
            for row in rows:
                tds = "".join(f"<td>{_md_inline(c)}</td>" for c in row)
                trs.append(f"<tr>{tds}</tr>")
            out.append(f"<table><thead><tr>{th}</tr></thead><tbody>{''.join(trs)}</tbody></table>")
            continue
        if line.strip() == "---":
            out.append("<hr/>")
            i += 1
            continue
        out.append(f"<p>{_md_inline(line)}</p>")
        i += 1
    return "\n".join(out)


def write_html_report(
    md_path: Path,
    chart_png: Optional[Path],
    title: str,
    extra_charts: Optional[List[Tuple[str, Path]]] = None,
) -> Path:
    """Write report.html with charts embedded inline from Markdown image links."""
    del chart_png, extra_charts  # charts live in MD sections; embedded via asset_dir
    html_path = md_path.parent / "report.html"
    md_text = md_path.read_text(encoding="utf-8")
    body = md_to_simple_html(md_text, asset_dir=md_path.parent)
    doc = f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<title>{html.escape(title)}</title>
<style>
  body {{ font-family: "Segoe UI", "PingFang SC", "Noto Sans SC", sans-serif;
         margin: 24px auto; max-width: 960px; line-height: 1.55; color: #1a1a1a; }}
  .chart {{ margin: 0.75rem 0 1.25rem; }}
  .chart img {{ width: 100%; height: auto; border: 1px solid #ddd; border-radius: 4px; }}
  table {{ border-collapse: collapse; width: 100%; margin: 0.75rem 0; font-size: 13px; }}
  th, td {{ border: 1px solid #ccc; padding: 6px 8px; text-align: left; vertical-align: top; }}
  th {{ background: #f0f0f0; }}
  code {{ background: #f4f4f5; padding: 0 4px; border-radius: 3px; font-size: 0.9em; }}
  blockquote {{ margin: 0.75rem 0; padding: 0.5rem 1rem; background: #fff8e6; border-left: 4px solid #e6a23c; }}
  h1 {{ font-size: 1.35rem; }} h2 {{ font-size: 1.15rem; margin-top: 1.5rem; }}
  h3 {{ font-size: 1.05rem; margin-top: 1.15rem; }}
  a {{ color: #0b57d0; }}
</style>
</head>
<body>
{body}
</body>
</html>
"""
    html_path.write_text(doc, encoding="utf-8")
    return html_path


def _append_tpmc_rows(
    rows: List[List[str]],
    snap: Optional[dict],
    nopm_stats: Optional[Dict[str, float]],
    driver_type: str,
    overall_tpmc: Optional[float] = None,
) -> None:
    """Append tpmC (= NOPM) rows when TPC-C metrics are present."""
    dt = (driver_type or "").lower()
    has_tpcc = dt == "tpcc" or (
        snap is not None and (num(snap.get("nopm")) > 0 or num(snap.get("nopm_per_warehouse")) > 0)
    )
    if not has_tpcc and not nopm_stats and overall_tpmc is None:
        return
    if nopm_stats:
        rows.append(["平均 tpmC（窗口）", f"{nopm_stats['avg']:.1f}"])
        rows.append(["峰值 tpmC（窗口 max）", f"{nopm_stats['max']:.1f}"])
        rows.append(["最低 tpmC（窗口 min）", f"{nopm_stats['min']:.1f}"])
    if overall_tpmc is not None and overall_tpmc > 0:
        rows.append(["全程 Overall tpmC", f"{overall_tpmc:.1f}"])
    if snap:
        if num(snap.get("nopm")) > 0:
            rows.append(["驱动末次 tpmC（快照）", f"{num(snap.get('nopm')):.1f}"])
        if num(snap.get("nopm_per_warehouse")) > 0:
            lim = snap.get("nopm_limit")
            lim_s = f" / 限速 {lim}" if lim is not None else ""
            rows.append(
                [
                    "tpmC per Warehouse（快照）",
                    f"{num(snap.get('nopm_per_warehouse')):.2f}{lim_s}",
                ]
            )


def build_report(
    base: str,
    ui_url: str,
    exp: dict,
    snap: Optional[dict],
    status: Optional[dict],
    tps_stats: Optional[Dict[str, float]],
    meta: dict,
    chart_rel: Optional[str],
    sql_bundle: Optional[Dict[str, Any]] = None,
    statements: Optional[List[dict]] = None,
    sql_chart_rels: Optional[Dict[str, str]] = None,
    nopm_stats: Optional[Dict[str, float]] = None,
    tpmc_chart_rel: Optional[str] = None,
    overall_tpmc: Optional[float] = None,
    benchmark_log: str = "",
    tpcc_tx_latency: Optional[List[Dict[str, Any]]] = None,
    tpcc_success: Optional[Dict[str, Any]] = None,
    host_metrics: Optional[List[Dict[str, Any]]] = None,
    host_chart_rels: Optional[Dict[str, str]] = None,
    datadir_size: Optional[Dict[str, Any]] = None,
) -> str:
    report = exp.get("report") or {}
    verify = exp.get("verify") or {}
    chaos = exp.get("chaos") or {}
    env = exp.get("environment") or {}
    chaos_env = env.get("chaos") or {}
    exp_id = exp.get("experiment_id") or "unknown"
    name = exp.get("name") or exp_id
    phase = str(exp.get("phase") or "")
    now = datetime.now(TZ_LOCAL).strftime("%Y-%m-%d %H:%M:%S %z")

    rto = report.get("rto_ms")
    if rto is None and exp.get("fault_inject_ts") and exp.get("fault_recover_ts"):
        rto = num(exp.get("fault_recover_ts")) - num(exp.get("fault_inject_ts"))

    jdbc_url = ""
    for c in env.get("connections") or []:
        if c.get("url"):
            jdbc_url = str(c.get("url"))
            break
    db_name, db_version = infer_db_product(jdbc_url, meta)
    if meta.get("database", {}).get("version"):
        db_version = str(meta["database"]["version"])
    if meta.get("database", {}).get("name"):
        db_name = str(meta["database"]["name"])
    db_name = normalize_product_name(db_name) or db_name
    db_version = sanitize_db_version(db_name, db_version)
    version_source = str((meta.get("database") or {}).get("version_source") or "")
    if not db_version:
        fb, src = apply_lab_version_fallback(db_name, db_version)
        if fb:
            db_version = sanitize_db_version(db_name, fb) or fb
            version_source = src
            meta.setdefault("database", {})
            meta["database"]["version"] = db_version
            meta["database"]["version_source"] = version_source
    elif not version_source:
        version_source = "collected"
        meta.setdefault("database", {})
        meta["database"]["version_source"] = version_source

    repo_root = find_repo_root(Path(__file__).resolve())
    client_meta = build_client_meta(
        db_name,
        env,
        db_version=db_version,
        version_source=version_source,
        repo_root=repo_root,
    )
    # Keep sanitized / lab-filled version on meta for evidence.
    if client_meta.get("database_version"):
        meta.setdefault("database", {})
        meta["database"]["name"] = client_meta.get("database_name") or db_name
        meta["database"]["version"] = client_meta["database_version"]
        meta["database"]["version_source"] = client_meta.get("database_version_source") or version_source
    meta["_client"] = client_meta
    db_name = client_meta.get("database_name") or db_name
    db_version = client_meta.get("database_version") or db_version

    workload = exp.get("workload") or {}
    stress = is_stress_report(exp)
    tsbs = is_tsbs_report(exp, workload)
    vocab = throughput_metric_vocab(exp, workload)
    if tsbs:
        report_title = f"Habench TSBS 时序负载报告：{name}"
    elif stress:
        report_title = f"Habench 压力性能测试报告：{name}"
    else:
        report_title = f"Habench 稳态/HA 实验报告：{name}"
    verdict, detail = conclusion(
        exp, stress=stress, tps_stats=tps_stats, tpcc_success=tpcc_success
    )
    test_window = resolve_experiment_test_window(exp)
    meta["_test_window"] = test_window
    lines: List[str] = []
    lines.append(f"# {report_title}")
    lines.append("")
    lines.append(f"- **测试时间**：{test_window.get('display') or '—'}")
    lines.append(f"- **生成时间**：{now}")
    lines.append(f"- **UI**：[{base}/#/experiment]({base}/#/experiment)")
    lines.append(f"- **实验 ID**：`{exp_id}`")
    lines.append(f"- **压测场景**：{benchmark_scenario_label(exp, workload)}")
    lines.append(f"- **run_id**：`{exp_id}`")
    src = str(exp.get("source_yaml_path") or "")
    if src:
        lines.append(f"- **source_ref**：`{src}`")
    lines.append(f"- **报告模板**：{report_template_label(exp)}")
    lines.append(f"- **阶段**：{phase_label(phase)} (`{phase}`)")
    lines.append(f"- **结论**：**{verdict}**")
    if detail:
        lines.append(f"- **说明**：{detail}")
    lines.append("")

    # ---- 测试场景说明（what / when；先于图表，便于区分同场景批次）----
    lines.append("## 测试场景说明")
    lines.append("")
    lines.append(scenario_what_is_this(exp, workload))
    lines.append("")
    lines.append(md_table(["项", "值"], scenario_overview_rows(exp, workload, test_window)))
    lines.append("")
    lines.append(
        "> 详细发压参数见下文「2.2 测试场景与发压配置」。"
        "**测试时间**为实验实际起止，不是报告生成时间。"
    )
    lines.append("")

    # ---- Chart ----
    lines.append("## 1. 发压时序图")
    lines.append("")
    if chart_rel:
        lines.append(f"![{vocab['chart_caption']}](./{Path(chart_rel).name})")
        lines.append("")
    else:
        lines.append(
            f"未生成时序图（无 {vocab['unit']} 数据或 matplotlib 不可用）。"
        )
        lines.append("")
    if tpmc_chart_rel:
        lines.append(f"![tpmC 时序](./{Path(tpmc_chart_rel).name})")
        lines.append("")

    # ---- Database ----
    lines.append("## 2. 测试数据库")
    lines.append("")
    lines.append(md_table(["项", "值"], client_meta_report_rows(client_meta)))
    lines.append("")

    concurrency, concurrency_label = resolve_driver_concurrency(exp, workload, snap)
    endpoints = expand_connection_endpoints(env)
    conn_list = connection_rows(env, concurrency=concurrency)
    endpoint_count = len(endpoints) or int(num(workload.get("jdbc_endpoint_count")))
    host_addrs: List[str] = [str(ep.get("host_port") or "") for ep in endpoints if ep.get("host_port") and ep.get("host_port") != "—"]
    # unique preserve order
    seen = set()
    uniq_hosts = []
    for h in host_addrs:
        if h not in seen:
            seen.add(h)
            uniq_hosts.append(h)

    multi_host = any(ep.get("multi_host") for ep in endpoints)
    conn_note = ""
    if multi_host and concurrency > 0:
        conn_note = (
            f"multi-host 负载均衡；发压并发合计 {concurrency}，下表按节点均分（≈）。"
        )
    elif concurrency > 0 and endpoint_count > 1:
        conn_note = f"发压并发合计 {concurrency}，下表按节点均分。"

    lines.append("### 2.1 测试连接")
    lines.append("")
    summary_rows = [
        ["JDBC 节点数", str(endpoint_count or "—")],
        ["连接地址（主机:端口）", ", ".join(uniq_hosts) if uniq_hosts else "—"],
        ["发压并发", concurrency_label],
    ]
    if conn_note:
        summary_rows.append(["连接分配说明", conn_note])
    lines.append(md_table(["项", "值"], summary_rows))
    lines.append("")
    if conn_list:
        lines.append(
            md_table(
                ["#", "名称", "用户", "主机:端口", "连接数"],
                conn_list,
            )
        )
        lines.append("")

    lines.append("### 2.2 测试场景与发压配置")
    lines.append("")
    lines.append(md_table(["项", "值"], format_scenario(exp, workload)))
    lines.append("")

    lines.append("### 2.3 初始化")
    lines.append("")
    prep_ms = preparing_duration_ms(exp)
    driver_type = str(exp.get("driver_type") or workload.get("driver_type") or "")
    init_vol = format_init_data_volume(workload, driver_type)
    recreate = bool(workload.get("recreate_schema") or exp.get("recreate_schema"))
    prepare = bool(
        workload.get("prepare_schema")
        or exp.get("prepare_schema")
        or recreate
    )
    log_outcome = parse_prepare_schema_outcome_from_log(
        Path(benchmark_log) if benchmark_log else None, exp
    )
    did_load, prepare_flag = resolve_prepare_schema_action(
        prepare_requested=prepare and not recreate,
        recreate=recreate,
        prep_ms=prep_ms,
        driver_type=driver_type,
        log_outcome=log_outcome,
    )
    lines.append(
        md_table(
            ["项", "值"],
            [
                [
                    "PREPARING 阶段耗时",
                    format_preparing_duration(prep_ms, did_prepare_schema=did_load),
                ],
                ["初始化数据量", init_vol],
                ["是否建表/灌数", prepare_flag],
            ],
        )
    )
    lines.append("")

    # ---- Start / recover (HA template only) ----
    sec_hw = 3
    if not stress:
        lines.append("## 3. 启动 / 重启命令")
        lines.append("")
        targets = chaos_env.get("blade_targets") or []
        top_recover = chaos_env.get("recover_command") or ""
        if targets:
            for t in targets:
                host = t.get("target_host") or "—"
                recover = t.get("recover_command") or top_recover or "—"
                start = extract_start_cmds_from_recover(str(recover))
                lines.append(f"### 节点 `{host}`")
                lines.append("")
                if start:
                    lines.append("**启动（从 recover 解析）**：")
                    lines.append("")
                    lines.append("```bash")
                    lines.append(start)
                    lines.append("```")
                    lines.append("")
                lines.append("**重启 / recoverCommand**：")
                lines.append("")
                lines.append("```bash")
                lines.append(str(recover))
                lines.append("```")
                lines.append("")
        elif top_recover:
            lines.append("**集群 recoverCommand**：")
            lines.append("")
            lines.append("```bash")
            lines.append(str(top_recover))
            lines.append("```")
            lines.append("")
        else:
            lines.append("未在实验配置 / API `environment.chaos` 中找到 recoverCommand。")
            lines.append("请用 `--experiment-yaml` 传入实验 YAML，或升级 UI/JAR 以发布 `environment` 字段。")
            lines.append("")
        sec_hw = 4

    # ---- Hardware ----
    lines.append(f"## {sec_hw}. 数据库节点硬件配置")
    lines.append("")
    hw_nodes = (meta.get("nodes") or meta.get("hardware") or []) if meta else []
    collected = meta.get("_collected_hw") or []
    if collected:
        rows = []
        for n in collected:
            rows.append(
                [
                    str(n.get("host") or "—"),
                    str(n.get("cpu") or n.get("model") or n.get("cpu_count") or "—"),
                    str(n.get("mem") or "—"),
                    str(n.get("disk") or "—"),
                    str(n.get("uname") or "—"),
                ]
            )
        lines.append(md_table(["主机", "CPU", "内存", "磁盘", "内核"], rows))
        lines.append("")
        lines.append("<details><summary>采集原文</summary>")
        lines.append("")
        for n in collected:
            lines.append(f"**{n.get('host')}**")
            lines.append("")
            lines.append("```")
            lines.append(str(n.get("raw") or ""))
            lines.append("```")
            lines.append("")
        lines.append("</details>")
        lines.append("")
    elif hw_nodes:
        rows = []
        for n in hw_nodes:
            rows.append(
                [
                    str(n.get("host") or n.get("name") or "—"),
                    str(n.get("cpu") or "—"),
                    str(n.get("memory") or n.get("mem") or "—"),
                    str(n.get("disk") or "—"),
                    str(n.get("note") or "—"),
                ]
            )
        lines.append(md_table(["主机", "CPU", "内存", "磁盘", "备注"], rows))
        lines.append("")
    else:
        lines.append("未采集节点硬件信息。")
        lines.append("")

    sec_host = sec_hw + 1
    host_list = host_metrics or []
    hcharts = host_chart_rels or {}
    lines.append(f"## {sec_host}. 主机资源使用（压测过程）")
    lines.append("")
    if host_list:
        if hcharts.get("cpu"):
            lines.append(f"![CPU](./{hcharts['cpu']})")
            lines.append("")
        if hcharts.get("mem"):
            lines.append(f"![Memory](./{hcharts['mem']})")
            lines.append("")
        if hcharts.get("cgroup_mem"):
            lines.append(f"![Cgroup memory](./{hcharts['cgroup_mem']})")
            lines.append("")
        if hcharts.get("disk_io"):
            lines.append(f"![Disk IO](./{hcharts['disk_io']})")
            lines.append("")
        has_limit = any(
            (h.get("series") or {}).get("cg_cpu_util")
            or (h.get("series") or {}).get("cg_mem_pct")
            for h in host_list
        )
        has_cg = any((h.get("series") or {}).get("cg_mem_current") for h in host_list)
        has_host_split = any((h.get("series") or {}).get("host_cpu_util") for h in host_list)
        rows = []
        for h in host_list:
            ser = h.get("series") or {}

            def _rate_cell(key: str) -> str:
                pts = ser.get(key) or []
                if not pts:
                    return "—"
                ys = [v for _, v in pts]
                return (
                    f"{_human_bytes(sum(ys) / len(ys))}/s · "
                    f"peak {_human_bytes(max(ys))}/s"
                )

            if has_limit:
                cpu_pts = ser.get("cg_cpu_util") or []
                if not cpu_pts:
                    cpu_pts = ser.get("host_cpu_util") or ser.get("cpu_util") or []
                cpu_avg, cpu_max = series_avg_max(cpu_pts)
                mem_pts = ser.get("cg_mem_pct") or []
                if not mem_pts:
                    mem_pts = ser.get("host_mem_used_pct") or ser.get("mem_used_pct") or []
                mem_avg, mem_max = series_avg_max(mem_pts)
                row = [
                    str(h.get("host") or "—"),
                    f"{cpu_avg} / {cpu_max}",
                    format_cpu_quota(ser.get("cg_cpu_quota_cores") or []),
                    f"{mem_avg} / {mem_max}",
                ]
                cur = ser.get("cg_mem_current") or []
                cap = ser.get("cg_mem_max") or []
                over = ser.get("cg_mem_over") or []
                if cur:
                    cavg = sum(v for _, v in cur) / len(cur)
                    cpeak = max(v for _, v in cur)
                    row.append(f"{_human_bytes(cavg)} / {_human_bytes(cpeak)}")
                else:
                    row.append("—")
                row.append(_human_bytes(max(v for _, v in cap)) if cap else "不限制")
                over_n = sum(1 for _, v in over if v >= 1)
                row.append(f"{over_n} 个采样超过上限" if over_n else "未超过")
                if has_host_split:
                    hcpu_avg, hcpu_max = series_avg_max(ser.get("host_cpu_util") or [])
                    hmem_avg, hmem_max = series_avg_max(ser.get("host_mem_used_pct") or [])
                    row.extend([f"{hcpu_avg} / {hcpu_max}", f"{hmem_avg} / {hmem_max}"])
            else:
                cpu_avg, cpu_max = series_avg_max(ser.get("cpu_util") or [])
                mem_avg, mem_max = series_avg_max(ser.get("mem_used_pct") or [])
                row = [
                    str(h.get("host") or "—"),
                    f"{cpu_avg} / {cpu_max}",
                    f"{mem_avg} / {mem_max}",
                ]
                if has_cg:
                    cur = ser.get("cg_mem_current") or []
                    cap = ser.get("cg_mem_max") or []
                    over = ser.get("cg_mem_over") or []
                    if not cur and not cap:
                        row.extend(["—", "—", "—"])
                    else:
                        if cur:
                            cavg = sum(v for _, v in cur) / len(cur)
                            cpeak = max(v for _, v in cur)
                            row.append(f"{_human_bytes(cavg)} / {_human_bytes(cpeak)}")
                        else:
                            row.append("—")
                        row.append(_human_bytes(max(v for _, v in cap)) if cap else "不限制")
                        over_n = sum(1 for _, v in over if v >= 1)
                        row.append(f"{over_n} 个采样超过上限" if over_n else "未超过")
            row.extend([_rate_cell("disk_read_bps"), _rate_cell("disk_write_bps")])
            rows.append(row)
        if has_limit:
            headers = [
                "主机",
                "CPU avg/max %",
                "CPU 配额",
                "内存 avg/max %",
                "内存用量 avg/max",
                "内存上限",
                "相对上限",
            ]
            if has_host_split:
                headers.extend(["整机 CPU avg/max %", "整机内存 avg/max %"])
        else:
            headers = ["主机", "CPU avg/max %", "整机内存 avg/max %"]
            if has_cg:
                headers.extend(["cgroup 内存 avg/max", "cgroup 上限", "相对上限"])
        headers.extend(["磁盘读", "磁盘写"])
        lines.append(md_table(headers, rows))
        if has_limit:
            lines.append("")
            lines.append(
                "CPU 的 100% 是该节点 cgroup `cpu.max`（配额打满）。"
                "内存的 100% 是 `memory.max`，用量是本轮数据库叶子的 `memory.current`"
                "（含该组页缓存）。只有 `memory.current` 大于数字上限才记为超过。"
                "整机列仍是 `/proc/stat` 与 `/proc/meminfo`，不作为这两项目的总量。"
            )
        elif has_cg:
            lines.append("")
            lines.append(
                "整机内存是 `/proc/meminfo`（含操作系统）。"
                "cgroup 列是本轮数据库叶子 `memory.current` / `memory.max`；"
                "只有 `memory.current` 大于数字上限时才记为超过。"
            )
        lines.append("")
    else:
        lines.append("无主机资源时序（未开启 `collectHostMetrics` 或取回失败）。")
        lines.append("")

    sec_dir = sec_host + 1
    pure_insert = is_pure_insert_workload(exp)
    # Prefer already-enriched datadir_size from caller; re-enrich with mix gate.
    ds = enrich_datadir_size(
        datadir_size, host_list, compute_compression=pure_insert
    ) or {}
    if pure_insert:
        lines.append(f"## {sec_dir}. 数据目录占用与压缩比")
    else:
        lines.append(f"## {sec_dir}. 数据目录占用")
    lines.append("")
    if ds and (ds.get("nodes") or ds.get("cluster_bytes_before") is not None):
        paths = ds.get("data_paths") or []
        algos = ds.get("algorithms") or []
        if paths:
            lines.append(
                f"- **数据路径**：{', '.join('`'+str(p)+'`' for p in paths)}"
            )
        if algos:
            lines.append(
                f"- **压缩算法（注册表）**：{', '.join(str(a) for a in algos)}"
            )
        before_b = ds.get("cluster_bytes_before")
        after_b = ds.get("cluster_bytes_after")
        growth_b = ds.get("growth_bytes")
        lines.append(
            f"- **初始目录大小**（prepare/drop 之后）：{_human_bytes(before_b)}"
        )
        lines.append(f"- **结束目录大小**：{_human_bytes(after_b)}")
        lines.append(
            f"- **目录增长**（结束 − 初始）：{_human_bytes(growth_b)}"
        )
        if pure_insert:
            original_b = ds.get("original_bytes") or ds.get("disk_write_bytes_total")
            ratio = ds.get("compression_ratio")
            lines.append(
                f"- **原始数据**（压测窗口磁盘写入 IO）：{_human_bytes(original_b)}"
            )
            if ratio is not None:
                try:
                    lines.append(
                        f"- **压缩比**（原始数据 ÷ 目录增长）：**{float(ratio):.3f}**"
                    )
                except (TypeError, ValueError):
                    lines.append(f"- **压缩比**：{ratio}")
            else:
                lines.append(
                    "- **压缩比**：无法计算（需目录增长 > 0 且原始写入 IO > 0）"
                )
        else:
            mix_s = str((exp.get("workload") or {}).get("mix_summary") or "non-insert")
            lines.append(
                f"- **压缩比**：不适用（当前负载为 `{mix_s}`；"
                "非纯 insert 场景不计算压缩比，仅给出目录使用情况）"
            )
        lines.append("")
        node_rows = []
        for n in ds.get("nodes") or []:
            if pure_insert:
                nr = n.get("compression_ratio")
                try:
                    nr_s = f"{float(nr):.3f}" if nr is not None else "—"
                except (TypeError, ValueError):
                    nr_s = "—"
                node_rows.append(
                    [
                        str(n.get("host") or "—"),
                        _human_bytes(n.get("bytes_before")),
                        _human_bytes(n.get("bytes_after")),
                        _human_bytes(n.get("growth_bytes")),
                        _human_bytes(n.get("disk_write_bytes_total")),
                        nr_s,
                        str(n.get("disk_device") or "—"),
                    ]
                )
            else:
                node_rows.append(
                    [
                        str(n.get("host") or "—"),
                        _human_bytes(n.get("bytes_before")),
                        _human_bytes(n.get("bytes_after")),
                        _human_bytes(n.get("growth_bytes")),
                        str(n.get("disk_device") or "—"),
                    ]
                )
        if node_rows:
            if pure_insert:
                headers = [
                    "主机",
                    "初始目录",
                    "结束目录",
                    "目录增长",
                    "写入 IO（原始）",
                    "压缩比",
                    "数据盘",
                ]
            else:
                headers = ["主机", "初始目录", "结束目录", "目录增长", "数据盘"]
            lines.append(md_table(headers, node_rows))
            lines.append("")
        # OceanBase: whole-tree / redo_dir measurement includes preallocated clog.
        if oceanbase_paths_include_clog(paths) or any(
            "/oceanbase" in str(p) for p in paths
        ):
            lines.append(
                "> **OceanBase clog**：redo 预分配日志（非业务数据）；整树 `du` 会虚高。"
                "正式对比只看 `data/sstable` + `data/slog`。"
            )
            lines.append("")
    else:
        lines.append("无目录占用数据（未开启 `collectHostMetrics` 或取回失败）。")
        lines.append("")

    sec_metrics = sec_dir + 1

    # ---- Key metrics: stress / TSBS vs steady/HA templates ----
    if stress or tsbs:
        lines.append(f"## {sec_metrics}. 性能结果")
        lines.append("")
        if vocab.get("semantics_note"):
            lines.append(f"> **指标口径**：{vocab['semantics_note']}")
            lines.append("")
        perf_rows: List[List[str]] = []
        if tps_stats:
            perf_rows.extend(
                [
                    [vocab["avg_label"], f"{tps_stats['avg']:.1f}"],
                    [vocab["peak_label"], f"{tps_stats['max']:.1f}"],
                    [vocab["min_label"], f"{tps_stats['min']:.1f}"],
                    ["采样点数", str(int(tps_stats["n"]))],
                ]
            )
        else:
            perf_rows.append([vocab["none_label"], "无时序数据"])

        if tpcc_success:
            if num(tpcc_success.get("success_tps_avg")) > 0:
                perf_rows.append(
                    ["**平均 TPS（窗口 · 仅成功）**", f"{num(tpcc_success['success_tps_avg']):.1f}"]
                )
            if num(tpcc_success.get("success_tps_max")) > 0:
                perf_rows.append(
                    ["峰值 TPS（窗口 · 仅成功）", f"{num(tpcc_success['success_tps_max']):.1f}"]
                )
            if num(tpcc_success.get("success_tpmc_avg")) > 0:
                perf_rows.append(
                    ["**平均 tpmC（窗口 · 仅成功 New-Order）**",
                     f"{num(tpcc_success['success_tpmc_avg']):.1f}"]
                )
            if num(tpcc_success.get("success_tpmc_overall")) > 0:
                perf_rows.append(
                    ["全程 Overall tpmC（Monkey 测量窗）",
                     f"{num(tpcc_success['success_tpmc_overall']):.1f}"]
                )
            if tpcc_success.get("measurement_failed_transactions") is not None:
                perf_rows.append(
                    ["失败事务数（测量窗口）",
                     str(int(tpcc_success.get("measurement_failed_transactions") or 0))]
                )
            if tpcc_success.get("measurement_error_rate_pct") is not None:
                perf_rows.append(
                    ["失败率（测量窗口）",
                     f"{tpcc_success['measurement_error_rate_pct']:.2f}%"]
                )
            if tpcc_success.get("driver_total_errors") is not None:
                perf_rows.append(
                    ["失败事务数（全程驱动）",
                     str(int(tpcc_success.get("driver_total_errors") or 0))]
                )
            if tpcc_success.get("driver_error_rate_pct") is not None:
                perf_rows.append(
                    ["失败率（全程驱动）",
                     f"{tpcc_success['driver_error_rate_pct']:.2f}%"]
                )
            if tpcc_success.get("post_success_count") is not None:
                perf_rows.append(
                    ["成功事务数（全程 post_success）",
                     str(int(tpcc_success.get("post_success_count") or 0))]
                )

        if not tpcc_success or num(tpcc_success.get("success_tpmc_avg")) <= 0:
            _append_tpmc_rows(
                perf_rows,
                snap,
                nopm_stats,
                str(exp.get("driver_type") or ""),
                overall_tpmc=overall_tpmc,
            )
            if nopm_stats:
                # Rename implicit rows: dispatch/inflated tpmC from scheduler sidecar
                for row in perf_rows:
                    if row[0] == "平均 tpmC（窗口）":
                        row[0] = "平均 tpmC（窗口 · 派发/含失败，参考）"
                    elif row[0] == "峰值 tpmC（窗口 max）":
                        row[0] = "峰值 tpmC（窗口 max · 派发/含失败）"
        if snap:
            if snap.get("total_transactions") is not None and not any(
                r[0].startswith("失败事务数（全程驱动）") for r in perf_rows
            ):
                perf_rows.append(
                    ["驱动 Total Ops", str(int(num(snap.get("total_transactions"))))]
                )
                perf_rows.append(["驱动 Total errors", str(int(num(snap.get("total_errors"))))])
            elif snap.get("total_transactions") is not None:
                perf_rows.append(
                    ["驱动 Total Ops", str(int(num(snap.get("total_transactions"))))]
                )
            if num(snap.get("tps")) > 0:
                perf_rows.append([vocab["snap_label"], f"{num(snap.get('tps')):.1f}"])
        if tpcc_success and (
            tpcc_success.get("driver_tps_inflated") or tpcc_success.get("driver_tpmc_inflated")
        ):
            lines.append(
                "> **指标说明**：窗口「驱动计数」TPS/tpmC 含失败事务或按派发计数，"
                "不可直接用于 TPC-C 横比；**仅成功**行与 Overall tpmC 为正式口径。"
            )
            lines.append("")
        if tpcc_success and tpcc_success.get("success_tpmc_estimate_caveat"):
            lines.append(f"> **tpmC 估算说明**：{tpcc_success['success_tpmc_estimate_caveat']}")
            lines.append("")
        if tpcc_success and tpcc_success.get("success_tpmc_source") == "estimated_from_statements":
            lines.append(
                "> **tpmC 来源说明**：New-Order 计数来自发压端 `statements.json` 中 "
                "`INSERT INTO bmsql_new_order` 成功次数（缺 `tpcc_tx_latency.json` 时的离线回填）。"
            )
            lines.append("")
        # optional: sample baseline field exists but label as reference only if present
        baseline = num(exp.get("steady_tps", report.get("steady_tps")))
        if baseline > 0 and not tps_stats:
            ref = "参考采样 rows/s" if tsbs else "参考采样 TPS"
            perf_rows.append([ref, f"{baseline:.1f}"])
        lines.append(md_table(["指标", "值"], perf_rows))
        lines.append("")
        sec = sec_metrics + 1
    else:
        lines.append(f"## {sec_metrics}. 关键指标")
        lines.append("")

        node_restart = report.get("node_restart_ms")
        if node_restart is None or num(node_restart) < 0:
            parsed_restarts = parse_cycle_node_restarts_from_timeline(exp)
            if parsed_restarts:
                node_restart = max(parsed_restarts)
        cycle_rto = report.get("cycle_rto_ms") or []
        cycle_restart = report.get("cycle_node_restart_ms") or parse_cycle_node_restarts_from_timeline(exp)
        insert_ha = bool(exp.get("insert_ha_verify"))
        rpo_req = int(num(report.get("rpo_requests", verify.get("rpo_requests"))))
        rpo_rows_val = int(num(report.get("rpo_data_rows")))
        accounted = int(num(report.get("accounted_inserts")))
        if accounted <= 0 and verify.get("insert_audits"):
            accounted = sum(int(num(a.get("accounted_inserts"))) for a in verify["insert_audits"])

        lines.append(f"### {sec_metrics}.1 业务 RTO vs 节点重启")
        lines.append("")
        lines.append(
            "- **业务 RTO**：inject → 发压端 TPS 回到稳态带（最差一轮）。"
            "当前实现**不会**在 inject 后主动 soft-reconnect，需等 sticky 连接报错"
            "（可接近 `socketTimeout`），因此可能偏大、偏抖；**RTO=0 不代表没杀过机**"
            "（无 TPS 跌落或发压已挂时会出现）。"
        )
        lines.append(
            "- **节点重启耗时**：`recoverCommand` 开始 → 进程/端口存活检查通过。"
            "与业务 RTO 独立；杀过机但业务 RTO=0 时仍应看此项。"
        )
        lines.append("")
        rto_rows = [
            ["稳态 TPS（RTO 基线）", f"{num(exp.get('steady_tps', report.get('steady_tps'))):.1f}"],
            ["业务 RTO（最差）", fmt_duration_ms(rto)],
            ["节点重启耗时（最差）", fmt_duration_ms(node_restart)],
            ["故障注入时刻", fmt_ts(exp.get("fault_inject_ts"))],
            ["业务恢复时刻", fmt_ts(exp.get("fault_recover_ts"))],
        ]
        if cycle_rto:
            rto_rows.append(
                ["各轮业务 RTO (ms)", ", ".join(str(int(num(x))) for x in cycle_rto)]
            )
        if cycle_restart:
            rto_rows.append(
                ["各轮节点重启 (ms)", ", ".join(str(int(num(x))) for x in cycle_restart)]
            )
        if num(rto) == 0 and has_inject_evidence(exp):
            rto_rows.append(
                [
                    "注意",
                    "业务 RTO=0 但时间线/标记显示有故障注入：请结合节点重启耗时与 TPS 图判断，"
                    "勿解读为「未发生切换」。",
                ]
            )
        lines.append(md_table(["指标", "值"], rto_rows))
        lines.append("")

        lines.append(f"### {sec_metrics}.2 RPO / 对账")
        lines.append("")
        fault_samples = report.get("fault_rpo_samples") or []
        cycle_rpo = report.get("cycle_rpo_missing") or []
        rpo_window = report.get("rpo_window") or ("per-fault" if fault_samples else "full")
        if insert_ha and rpo_window == "per-fault":
            lines.append(
                "Insert/Accounting HA（**per-fault 窗口**）：每轮 inject 前开短窗口（baseline + 记账清零），"
                "节点恢复并 settle 后关窗对账；**RPO（缺失行）** = 各轮 "
                "`max(0, baseline+accounted − post)` 的**最差**；"
                "**accounted inserts** = 各轮短窗口记账之和（非整场发压）。"
                "避免整场数小时相对时间漂移。"
            )
        elif insert_ha:
            lines.append(
                "Insert/Accounting HA（**full 窗口**）：**RPO（缺失行）** = "
                "`max(0, baseline+accounted − post)`；"
                "**行差绝对值** = `|post − (baseline+accounted)|`；"
                "**accounted inserts** = 整场窗口客户端成功记账行数。"
                "（长 HA 易漂移，建议改 `verify.rpoWindow: per-fault`。）"
            )
        else:
            lines.append(
                "Legacy RPO：**请求落差** = `max(0, baselineSuccess − postSuccess)`；"
                "**行差绝对值** = 快照表 `|Δ|` 之和。持续发压且 postSuccess 增大时，请求落差常为 0，"
                "不宜单独当作「数据未丢」的证明。"
            )
        lines.append("")
        rpo_table = [
            ["RPO 窗口策略", str(rpo_window)],
            ["RPO（缺失行 / 请求落差）", str(rpo_req)],
            ["行差绝对值", str(rpo_rows_val)],
        ]
        if insert_ha or accounted > 0:
            rpo_table.append(["Accounted inserts（客户端记账）", str(accounted)])
        if cycle_rpo:
            rpo_table.append(
                ["各轮 RPO 缺失行", ", ".join(str(int(num(x))) for x in cycle_rpo)]
            )
        rpo_table.extend(
            [
                [
                    "一致性校验",
                    (
                        "通过"
                        if verify.get("passed") is True or report.get("verify_passed") is True
                        else (
                            "失败"
                            if verify.get("passed") is False or report.get("verify_passed") is False
                            else "—"
                        )
                    ),
                ],
                ["Insert HA 对账", "是" if insert_ha else "否"],
                ["Chaos", "启用" if exp.get("chaos_enabled") else "关闭"],
            ]
        )
        lines.append(md_table(["指标", "值"], rpo_table))
        lines.append("")
        if fault_samples:
            lines.append("各轮 per-fault 对账明细：")
            lines.append("")
            sample_rows = []
            for s in fault_samples:
                sample_rows.append(
                    [
                        str(int(num(s.get("cycle")))),
                        str(int(num(s.get("baseline_rows")))),
                        str(int(num(s.get("accounted_inserts")))),
                        str(int(num(s.get("post_rows")))),
                        str(int(num(s.get("missing_rows")))),
                        str(int(num(s.get("abs_delta")))),
                    ]
                )
            lines.append(
                md_table(
                    ["轮次", "baseline", "accounted", "post", "missing", "absΔ"],
                    sample_rows,
                )
            )
            lines.append("")

        lines.append(f"### {sec_metrics}.3 发压侧快照")
        lines.append("")
        side_rows: List[List[str]] = []
        if snap:
            side_rows.append(["驱动 Total Ops（快照）", str(int(num(snap.get("total_transactions"))))])
            side_rows.append(["驱动 Total errors（快照）", str(int(num(snap.get("total_errors"))))])
            side_rows.append([vocab["snap_label"], f"{num(snap.get('tps')):.1f}"])
        _append_tpmc_rows(
            side_rows,
            snap,
            nopm_stats,
            str(exp.get("driver_type") or ""),
            overall_tpmc=overall_tpmc,
        )
        if tps_stats:
            side_rows.append(
                [
                    vocab["window_cell"],
                    f"avg={tps_stats['avg']:.1f} min={tps_stats['min']:.1f} max={tps_stats['max']:.1f} (n={int(tps_stats['n'])})",
                ]
            )
        if side_rows:
            lines.append(md_table(["指标", "值"], side_rows))
        else:
            lines.append(f"无驱动快照 / {vocab['unit']} 窗口统计。")
        lines.append("")
        sec = sec_metrics + 1

    # TPC-C: Transaction Latency (seconds, EWMA) — matches Console TpccPage
    if (str(exp.get("driver_type") or "").lower() == "tpcc") and tpcc_tx_latency:
        lines.append(f"## {sec}. Transaction Latency (seconds, EWMA)")
        sec += 1
        lines.append("")
        lines.append(
            "与 Console「TPC-C」页同名表一致：各事务类型的 **实际执行次数 / 错误数**、"
            "EWMA 时延（秒）与 TPC-C 建议上限。"
        )
        lines.append("")
        lat_rows: List[List[str]] = []
        for r in tpcc_tx_latency:
            ewma = r.get("ewma_sec")
            if ewma is None and r.get("mean_sec") is not None:
                ewma_s = f"{float(r['mean_sec']):.3f}（mean）"
            elif ewma is not None:
                ewma_s = f"{float(ewma):.3f}"
            else:
                ewma_s = "—"
            lim = r.get("limit_sec")
            lim_s = f"{float(lim):.0f}s" if lim is not None else "—"
            mix = r.get("mix_pct")
            mix_s = f"{float(mix):.3f}" if mix is not None else "—"
            lat_rows.append(
                [
                    str(r.get("type") or "—"),
                    f"{int(r.get('count') or 0):,}",
                    f"{int(r.get('errors') or 0):,}",
                    mix_s,
                    ewma_s,
                    lim_s,
                    str(r.get("status") or "—"),
                ]
            )
        lines.append(
            md_table(
                ["Type", "Count", "Errors", "Mix %", "EWMA Latency", "TPC-C Limit", "Status"],
                lat_rows,
            )
        )
        lines.append("")

    # ---- Driver SQL metrics (Monitor: ops / byte traffic / latency / statements) ----
    sql_stats = (sql_bundle or {}).get("stats") or {}
    charts = sql_chart_rels or {}
    lines.append(f"## {sec}. 发压端 SQL 指标")
    sec_sql = sec
    sec += 1
    lines.append("")
    lines.append(
        "来源：Console **监控**页发压端统计（`driver.sql.*`），含客户端与网络时延；"
        "与库内 Console 监控互补，不替代服务端指标。"
    )
    lines.append("")
    if not sql_stats:
        lines.append(
            "> **无发压端 SQL 时序**：依赖 Console `/api/ts/query`（`driver.sql.*`）"
            "或同目录 `driver_sql.json` sidecar。"
            "常见原因：① 实验时未启动 UI（`runUIServer.sh`）；"
            "② `HABENCH_UI_INGEST=0` 关闭了推送；"
            "③ 离线 `--from-json` 重生成且无 sidecar。"
            "TPS 可从 `benchmark.log` 回填，但 SQL ops / 流量 / 延迟没有日志回退源。"
        )
        lines.append("")

    def _row(label: str, key: str, fmt=lambda x: f"{x:.1f}") -> List[str]:
        st = sql_stats.get(key)
        if not st:
            return [label, "—", "—", "—"]
        return [label, fmt(st["avg"]), fmt(st["max"]), fmt(st["min"])]

    def _chart(key: str, alt: str) -> None:
        rel = charts.get(key)
        if not rel:
            return
        lines.append(f"![{alt}](./{Path(rel).name})")
        lines.append("")

    lines.append(f"### {sec_sql}.1 SQL ops / s")
    lines.append("")
    if tsbs:
        lines.append(
            "JDBC 成功执行的语句速率（次/秒）。"
            "**与 TSBS rows/s 不同**：批量写时常远小于 rows/s（一条 INSERT 可含多行）；"
            "勿把 SQL ops 当作行吞吐，也勿与 OLTP 事务 TPS 混淆。"
        )
    else:
        lines.append(
            "JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；"
            "mixed OLTP 时常大于 TPS（一事务多语句）。"
        )
    lines.append("")
    if sql_stats:
        lines.append(
            md_table(
                ["指标", "平均", "峰值", "最低"],
                [
                    _row("SQL ops / s（合计）", "ops_total"),
                    _row("SELECT ops / s", "select"),
                    _row("INSERT ops / s", "insert"),
                    _row("UPDATE ops / s", "update"),
                    _row("DELETE ops / s", "delete"),
                ],
            )
        )
        lines.append("")
        _chart("ops", "SQL ops / s")
    else:
        lines.append("（见上方说明）")
        lines.append("")

    lines.append(f"### {sec_sql}.2 SQL Byte Traffic")
    lines.append("")
    lines.append(
        "客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位按峰值自动换算。"
    )
    lines.append("")
    if sql_stats:
        lines.append(
            md_table(
                ["指标", "平均", "峰值", "最低"],
                [
                    _row("Bytes In", "bytes_in", fmt_bytes_rate),
                    _row("Bytes Out", "bytes_out", fmt_bytes_rate),
                ],
            )
        )
        lines.append("")
        _chart("bytes", "SQL Byte Traffic")
    else:
        lines.append("（见上方说明）")
        lines.append("")

    lines.append(f"### {sec_sql}.3 客户端延迟：SQL Max")
    lines.append("")
    lines.append(
        "采样窗口内发压端观测的 SQL 最大时延（ms），含 JDBC 与网络，非数据库服务端 P99。"
    )
    lines.append("")
    if sql_stats:
        lines.append(
            md_table(
                ["指标", "平均", "峰值", "最低"],
                [_row("客户端延迟 SQL Max (ms)", "latency_max")],
            )
        )
        lines.append("")
        _chart("latency", "客户端延迟 SQL Max")
    else:
        lines.append("（见上方说明）")
        lines.append("")

    stmt_rows = statements or []
    lines.append(f"### {sec_sql}.4 语句统计（Top by 平均延迟）")
    lines.append("")
    if stmt_rows:
        # Cap for readability
        top = sorted(
            stmt_rows,
            key=lambda r: num(r.get("serviceLatMs")),
            reverse=True,
        )[:30]
        srows = []
        for r in top:
            q = str(r.get("query") or r.get("id") or "").replace("|", "\\|")
            if len(q) > 120:
                q = q[:117] + "..."
            srows.append(
                [
                    str(r.get("statementType") or "—"),
                    str(int(num(r.get("count")))),
                    str(int(num(r.get("failedCount")))),
                    f"{num(r.get('serviceLatMs')):.1f}",
                    f"{num(r.get('rowsMean')):.1f}",
                    f"`{q}`",
                ]
            )
        lines.append(
            md_table(
                ["类型", "成功次数", "失败", "平均延迟 ms", "平均行数", "SQL"],
                srows,
            )
        )
        lines.append("")
        lines.append(f"共 {len(stmt_rows)} 条归一化语句；上表展示延迟最高的 {len(top)} 条。")
        lines.append("")
    else:
        lines.append(
            "无语句快照。可能原因：实验结束时 `/api/driver/statements` 为空，"
            "或未写出同目录 `statements.json`。"
            "请确认 Console JAR 已包含完成后保留 ingest 语句行的修复，"
            "并在结束后立即生成报告。"
        )
        lines.append("")

    if not stress:
        # ---- Chaos (steady/HA only) ----
        lines.append(f"## {sec}. Chaos")
        sec += 1
        lines.append("")
        if not exp.get("chaos_enabled") and not chaos:
            lines.append("未启用 Chaos。")
        else:
            lines.append(
                md_table(
                    ["项", "值"],
                    [
                        ["模式", str(chaos.get("mode") or "—")],
                        ["场景", str(chaos.get("scenario") or "—")],
                        ["目标主机", str(chaos.get("target_host") or "—")],
                        ["UID", str(chaos.get("uid") or "—")],
                        ["已销毁", "是" if chaos.get("destroyed") else "否"],
                        ["命令", f"`{chaos.get('command') or '—'}`"],
                        ["注入消息", str(chaos.get("inject_message") or "—")],
                        ["周期间隔 (s)", str(chaos_env.get("cycle_interval_sec") or "—")],
                    ],
                )
            )
        lines.append("")

    audits = verify.get("insert_audits") or []
    if not stress and audits:
        lines.append(f"## {sec}. Insert HA 对账")
        sec += 1
        lines.append("")
        lines.append("期望行数 = baseline + accounted_inserts；delta = actual − expected。")
        lines.append("")
        arows = []
        for a in audits:
            arows.append(
                [
                    str(a.get("table")),
                    str(int(num(a.get("baseline_rows")))),
                    str(int(num(a.get("accounted_inserts")))),
                    str(int(num(a.get("expected_rows")))),
                    str(int(num(a.get("post_rows")))),
                    str(int(num(a.get("delta")))),
                ]
            )
        lines.append(
            md_table(
                ["表", "Baseline", "记账 INSERT", "期望", "实际 Post", "Δ"],
                arows,
            )
        )
        msg = verify.get("message") or report.get("verify_message") or ""
        if msg:
            lines.append("")
            lines.append(f"**校验消息**：{msg}")
        lines.append("")
    elif not stress and verify.get("diffs"):
        lines.append(f"## {sec}. 快照 Diff")
        sec += 1
        lines.append("")
        drows = []
        for d in verify.get("diffs") or []:
            drows.append(
                [
                    str(d.get("table")),
                    str(int(num(d.get("baseline_rows")))),
                    str(int(num(d.get("post_rows")))),
                    str(int(num(d.get("delta")))),
                ]
            )
        lines.append(md_table(["表", "Baseline", "Post", "Δ"], drows))
        lines.append("")

    lines.append(f"## {sec}. 实验时间线")
    sec += 1
    lines.append("")
    raw_timeline = list(exp.get("timeline") or [])
    timeline = filter_timeline_for_stress(raw_timeline, stress, exp)
    chaos_mode = str((exp.get("chaos") or {}).get("mode") or "").lower()
    real_fault = bool(exp.get("chaos_enabled")) and chaos_mode not in (
        "",
        "noop",
        "none",
        "false",
    )
    if stress and not real_fault:
        lines.append(
            "压力测试**未注入真实故障**（无 Chaos / `noop` 合成路径）；"
            "下表已过滤 inject/degrade/recover/校验等 HA 合成阶段。"
        )
        lines.append("")
    trows = []
    for ev in timeline:
        trows.append(
            [
                fmt_ts(ev.get("ts")),
                phase_label_report(str(ev.get("phase") or ""), stress=stress),
                str(ev.get("message") or "").replace("|", "\\|"),
            ]
        )
    lines.append(md_table(["时间 (UTC+8)", "阶段", "消息"], trows))
    lines.append("")

    lines.append(f"## {sec}. 附录")
    lines.append("")
    lines.append(f"- 输入 URL：`{ui_url}`")
    lines.append(f"- API 基址：`{base}`")
    lines.append(f"- 报告模板：`{'stress' if stress else 'steady/ha'}`")
    if status:
        build = (status.get("build") or {}) if isinstance(status, dict) else {}
        if build.get("implementation_version"):
            lines.append(f"- UI build：`{build.get('implementation_version')}`")
        if status.get("standalone_ui") is not None:
            lines.append(f"- standalone_ui：`{status.get('standalone_ui')}`")
    lines.append("")
    lines.append("---")
    lines.append("")
    lines.append("*由 habench-ha-report / generate_ha_report.py 自动生成。*")
    lines.append("")
    return "\n".join(lines)


def main(argv: Optional[List[str]] = None) -> int:
    p = argparse.ArgumentParser(description="Generate habench HA experiment Markdown report from UI APIs")
    p.add_argument(
        "--ui-url",
        default="http://127.0.0.1:8080/#/experiment",
        help="Console UI URL (hash ignored).",
    )
    p.add_argument("-o", "--out", default="", help="Output markdown path")
    p.add_argument("--token", default="", help="Optional API bearer token")
    p.add_argument("--no-chart", action="store_true", help="Skip TPS chart PNG")
    p.add_argument("--no-html", action="store_true", help="Skip report.html (browser-viewable with embedded chart)")
    p.add_argument("--experiment-yaml", default="", help="Experiment YAML (recover cmds, JDBC, ssh)")
    p.add_argument(
        "--meta",
        default="",
        help="Optional meta YAML: database.name/version + nodes[].host/cpu/memory/disk",
    )
    p.add_argument(
        "--collect-hw",
        action="store_true",
        help="SSH to blade target hosts and collect CPU/mem/disk (+ try DB version)",
    )
    p.add_argument(
        "--kwbase-home",
        default="/data/fyx/kaiwudb",
        help="Remote kwbase home for version probe (with --collect-hw)",
    )
    p.add_argument("--dump-json", default="", help="Optional path to save raw current JSON")
    p.add_argument(
        "--from-json",
        default="",
        help="Offline: load experiment from report.json / dumped current JSON (UI not required)",
    )
    p.add_argument(
        "--benchmark-log",
        default="",
        help="Offline TPS source: parse SysbenchLoadDriver TPS lines from benchmark.log",
    )
    args = p.parse_args(argv)

    token = args.token or None
    base = ""
    if args.from_json:
        raw_path = Path(args.from_json)
        if not raw_path.is_file():
            raise SystemExit(f"--from-json not found: {raw_path}")
        exp = json.loads(raw_path.read_text(encoding="utf-8"))
        if not isinstance(exp, dict) or not exp.get("experiment_id"):
            raise SystemExit(f"--from-json missing experiment_id: {raw_path}")
        print(f"offline: loaded experiment from {raw_path}", file=sys.stderr)
        # Still allow live metrics/charts when --ui-url is given.
        if args.ui_url:
            try:
                base = normalize_base(args.ui_url)
            except SystemExit:
                base = ""
    else:
        base = normalize_base(args.ui_url)
        exp = http_get_json(f"{base}/api/experiments/current", token=token)
        if not isinstance(exp, dict) or not exp.get("experiment_id"):
            raise SystemExit(
                f"no active/current experiment at {base}/api/experiments/current "
                "(use --from-json for a finished report.json, or start one on the UI)"
            )

    meta: dict = {}
    if args.meta:
        meta = load_yaml(Path(args.meta))

    # Experiment name helps disambiguate PG-wire peers (KaiwuDB vs CockroachDB).
    if isinstance(exp, dict):
        meta.setdefault("experiment_name", str(exp.get("name") or ""))
        meta.setdefault("name", str(exp.get("name") or ""))

    if args.experiment_yaml:
        ydoc = load_yaml(Path(args.experiment_yaml))
        exp["environment"] = merge_env_from_yaml(exp, ydoc)
        merge_workload_from_yaml(exp, ydoc)
        exp["source_yaml_path"] = str(Path(args.experiment_yaml).expanduser().resolve())

    env = exp.get("environment") or {}
    chaos_env = env.get("chaos") or {}
    ssh_user = str(chaos_env.get("ssh_user") or "root")
    ssh_port = resolve_ssh_port(chaos_env)
    ssh_identity = str(chaos_env.get("ssh_identity_file") or "")

    if args.collect_hw:
        collected = []
        versions = []
        targets = chaos_env.get("blade_targets") or []
        hosts = [str(t.get("target_host")) for t in targets if t.get("target_host")]
        if not hosts:
            for c in env.get("connections") or []:
                for h, _port in parse_jdbc_hosts(str(c.get("url") or "")):
                    if h not in hosts:
                        hosts.append(h)
        # Product hint from meta / JDBC before probing (avoids TiDB on co-located :4000).
        jdbc_hint = ""
        for c in env.get("connections") or []:
            if c.get("url"):
                jdbc_hint = str(c["url"])
                break
        hint_name, _ = infer_db_product(jdbc_hint, meta)
        for h in hosts:
            print(f"collect-hw: {ssh_user}@{h}:{ssh_port}", file=sys.stderr)
            info = collect_node_hw(h, ssh_port, ssh_user, ssh_identity)
            ver = collect_db_version(
                h, ssh_port, ssh_user, ssh_identity, args.kwbase_home, product_hint=hint_name
            )
            if ver and ver != "—":
                versions.append(ver)
            collected.append(info)
        meta["_collected_hw"] = collected
        if versions and not (meta.get("database") or {}).get("version"):
            meta.setdefault("database", {})
            # Only keep versions that identify the product; else leave unset → NA later.
            cand = versions[0]
            hint = str((meta.get("database") or {}).get("name") or hint_name or "")
            if sanitize_db_version(hint, cand):
                meta["database"]["version"] = sanitize_db_version(hint, cand)
        # Always prefer JDBC-inferred product name over co-located peer guesses.
        jdbc_hint_name, _ = infer_db_product(jdbc_hint, meta)
        if jdbc_hint_name and jdbc_hint_name not in ("—", "MySQL/TiDB"):
            meta.setdefault("database", {})
            meta["database"]["name"] = jdbc_hint_name
        elif versions and not (meta.get("database") or {}).get("name"):
            meta.setdefault("database", {})
            v0 = versions[0].lower()
            if "cockroach" in v0:
                meta["database"]["name"] = "CockroachDB"
            elif "kaiwu" in v0 or "kwbase" in v0:
                meta["database"]["name"] = "KaiwuDB"
            elif "oceanbase" in v0:
                meta["database"]["name"] = "OceanBase"
            elif "tidb" in v0:
                meta["database"]["name"] = "TiDB"
            else:
                meta["database"]["name"] = hint_name or "—"

    # infer product name from JDBC if still empty
    jdbc_url = ""
    for c in env.get("connections") or []:
        if c.get("url"):
            jdbc_url = str(c["url"])
            break
    dn, dv = infer_db_product(jdbc_url, meta)
    meta.setdefault("database", {})
    meta["database"].setdefault("name", dn)
    cleaned = sanitize_db_version(str(meta["database"].get("name") or dn), str(dv))
    if cleaned:
        meta["database"].setdefault("version", cleaned)
        meta["database"].setdefault("version_source", "collected")
    else:
        meta["database"]["version"] = ""
    # Offline / failed SSH probe: fill lab matrix default versions.
    prod = normalize_product_name(str(meta["database"].get("name") or dn)) or dn
    if prod:
        meta["database"]["name"] = prod
    cur_ver = str(meta["database"].get("version") or "")
    if not cur_ver or cur_ver in ("—", "-"):
        fb, src = apply_lab_version_fallback(prod, cur_ver)
        if fb:
            cleaned_fb = sanitize_db_version(prod, fb) or fb
            meta["database"]["version"] = cleaned_fb
            meta["database"]["version_source"] = src

    # When regenerating from --from-json, prefer that report dir for sidecars.
    sidecar_dir: Optional[Path] = None
    if args.from_json:
        sidecar_dir = Path(args.from_json).expanduser().resolve().parent
    elif args.out:
        sidecar_dir = Path(args.out).expanduser().resolve().parent

    snap: Optional[dict] = None
    status = None
    if base:
        try:
            snap = http_get_json(f"{base}/api/status/snapshot", token=token)
        except SystemExit as e:
            print(f"warn: snapshot skipped: {e}", file=sys.stderr)
        try:
            status = http_get_json(f"{base}/api/experiments/status", token=token)
        except SystemExit as e:
            print(f"warn: status skipped: {e}", file=sys.stderr)
    if snap is None:
        snap = {}
    if sidecar_dir:
        ev_path = sidecar_dir / "evidence.json"
        if ev_path.is_file():
            try:
                ev_doc = json.loads(ev_path.read_text(encoding="utf-8"))
                perf = ev_doc.get("performance") or {}
                if perf.get("failed_transactions_driver") is not None:
                    snap["total_errors"] = int(num(perf["failed_transactions_driver"]))
            except (OSError, json.JSONDecodeError):
                pass
    post_succ = int(num(exp.get("post_success_count")))
    if post_succ > 0:
        if not snap.get("total_transactions"):
            err = int(num(snap.get("total_errors")))
            if err > 0:
                snap["total_transactions"] = post_succ + err
            else:
                snap["total_transactions"] = post_succ
    if sidecar_dir and not snap.get("total_errors"):
        prev_total, prev_err = parse_driver_totals_from_report_md(sidecar_dir)
        if prev_total > 0:
            snap["total_transactions"] = prev_total
        if prev_err > 0:
            snap["total_errors"] = prev_err
    if sidecar_dir:
        merge_tpcc_tx_counts_from_sidecar(snap, sidecar_dir)

    bench_log = args.benchmark_log
    if not bench_log and not args.from_json:
        # common layout after runExperiment.sh (skip when offline --from-json:
        # shared benchmark.log spans many batch runs and is a poor TPS source)
        cand = Path.cwd() / "target" / "run" / "benchmark.log"
        if cand.is_file():
            bench_log = str(cand)
    elif args.from_json and not args.benchmark_log:
        bench_log = ""

    tps_sidecar = load_sidecar_xy_series(sidecar_dir / "tps_series.json") if sidecar_dir else []
    nopm_sidecar = load_sidecar_xy_series(sidecar_dir / "nopm_series.json") if sidecar_dir else []

    tps_stats, series, markers = fetch_tps_series(
        base,
        exp,
        token,
        benchmark_log=bench_log,
        sidecar_series=tps_sidecar or None,
    )
    # Offline rewrite: series is authoritative; never fill missing min/max from avg.
    if sidecar_dir and (not tps_stats or tps_stats.get("avg") is None):
        sidecar_xy = load_sidecar_xy_series(sidecar_dir / "tps_series.json")
        if sidecar_xy:
            tps_stats, series, _m = _tps_stats_and_markers(exp, sidecar_xy)
            if not markers:
                markers = _m
    if sidecar_dir and (not tps_stats or tps_stats.get("avg") is None):
        saved = None
        stats_path = sidecar_dir / "tps_stats.json"
        if stats_path.is_file():
            try:
                saved = json.loads(stats_path.read_text(encoding="utf-8"))
            except (OSError, json.JSONDecodeError):
                saved = None
        honest = load_honest_tps_stats_dict(saved) if saved else None
        if honest is not None:
            tps_stats = honest
    if sidecar_dir and (not tps_stats or tps_stats.get("avg") is None):
        try:
            prev = json.loads((sidecar_dir / "evidence.json").read_text(encoding="utf-8"))
            perf = prev.get("performance") or {}
            honest = load_honest_tps_stats_dict(
                {
                    "avg": perf.get("tps_avg"),
                    "max": perf.get("tps_max"),
                    "min": perf.get("tps_min"),
                    "n": perf.get("tps_n") or perf.get("n"),
                }
            )
            if honest is not None:
                tps_stats = honest
        except (OSError, json.JSONDecodeError, TypeError, ValueError):
            pass
    nopm_stats, nopm_series = fetch_nopm_series(
        base,
        exp,
        token,
        benchmark_log=bench_log,
        sidecar_series=nopm_sidecar or None,
    )
    sql_bundle = fetch_driver_sql_bundle(
        base,
        exp,
        token,
        sidecar=(sidecar_dir / "driver_sql.json") if sidecar_dir else None,
    )

    if args.dump_json:
        Path(args.dump_json).write_text(json.dumps(exp, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # Resolve output paths
    exp_id = str(exp.get("experiment_id"))
    if args.out:
        out = Path(args.out)
        asset_dir = out.parent / (out.stem + "_assets")
    else:
        out = None
        walk = [Path.cwd(), *Path(__file__).resolve().parents]
        for c in walk:
            if (c / "pom.xml").exists() or (c / "generated" / "reports").is_dir():
                asset_dir = c / "generated" / "reports" / exp_id
                asset_dir.mkdir(parents=True, exist_ok=True)
                out = asset_dir / "report.md"
                break
        if out is None:
            asset_dir = Path.cwd() / exp_id
            asset_dir.mkdir(parents=True, exist_ok=True)
            out = asset_dir / "report.md"

    report_dir = out.parent if args.out else asset_dir
    statements = fetch_driver_statements(
        base, token, sidecar=report_dir / "statements.json"
    )
    if statements:
        try:
            (report_dir / "statements.json").write_text(
                json.dumps({"rows": statements}, indent=2, ensure_ascii=False) + "\n",
                encoding="utf-8",
            )
        except OSError as e:
            print(f"warn: could not write statements.json: {e}", file=sys.stderr)
    if sql_bundle.get("stats"):
        try:
            (report_dir / "driver_sql.json").write_text(
                json.dumps(
                    {
                        "stats": sql_bundle.get("stats"),
                        "series": {
                            k: [[t, v] for t, v in (pts or [])]
                            for k, pts in (sql_bundle.get("series") or {}).items()
                        },
                    },
                    ensure_ascii=False,
                )
                + "\n",
                encoding="utf-8",
            )
        except OSError as e:
            print(f"warn: could not write driver_sql.json: {e}", file=sys.stderr)

    chart_rel = None
    chart_png: Optional[Path] = None
    sql_chart_paths: List[Path] = []
    sql_chart_rels: Dict[str, str] = {}
    tpmc_chart_rel = None

    overall_tpmc = None
    if bench_log:
        overall_tpmc = parse_overall_tpmc_from_benchmark_log(Path(bench_log), exp)
    if overall_tpmc is None and sidecar_dir:
        overall_tpmc = parse_overall_tpmc_from_report_md(sidecar_dir)

    tpcc_tx_latency: List[Dict[str, Any]] = []
    tpcc_success: Dict[str, Any] = {}
    if str(exp.get("driver_type") or "").lower() == "tpcc":
        sidecar_tx = load_tpcc_tx_latency_sidecar(report_dir / "tpcc_tx_latency.json")
        result_rows = parse_tpcc_result_summary_from_log(
            Path(bench_log) if bench_log else None, exp
        )
        tpcc_tx_latency = build_tpcc_tx_latency_rows(snap, result_rows, sidecar_tx)
        tpcc_success = compute_tpcc_success_metrics(
            exp, snap, tps_stats, nopm_stats, overall_tpmc, result_rows
        )
        if tpcc_success:
            try:
                (report_dir / "tpcc_success_stats.json").write_text(
                    json.dumps(tpcc_success, ensure_ascii=False, indent=2) + "\n",
                    encoding="utf-8",
                )
            except OSError as e:
                print(f"warn: could not write tpcc_success_stats.json: {e}", file=sys.stderr)
        if tpcc_tx_latency:
            try:
                (report_dir / "tpcc_tx_latency.json").write_text(
                    json.dumps({"rows": tpcc_tx_latency}, indent=2, ensure_ascii=False) + "\n",
                    encoding="utf-8",
                )
            except OSError as e:
                print(f"warn: could not write tpcc_tx_latency.json: {e}", file=sys.stderr)

        succ_tps = num(tpcc_success.get("success_tps_avg"))
        succ_tpmc = num(tpcc_success.get("success_tpmc_avg")) or num(
            tpcc_success.get("success_tpmc_overall")
        )
        if succ_tps > 0:
            series, tps_stats = rescale_window_series(series, tps_stats, succ_tps)
        if succ_tpmc > 0:
            nopm_series, nopm_stats = rescale_window_series(
                nopm_series, nopm_stats, succ_tpmc
            )
        if not args.no_chart and (series or nopm_series):
            tps_png = report_dir / "report_tps.png"
            if series:
                plot_tps_chart(
                    tps_png,
                    series,
                    markers,
                    f"TPS (success only) — {exp.get('name') or exp_id}",
                    series_label="TPS",
                )
                chart_rel = tps_png.name
                chart_png = tps_png
                try:
                    (report_dir / "tps_series.json").write_text(
                        json.dumps([[t, v] for t, v in series], ensure_ascii=False) + "\n",
                        encoding="utf-8",
                    )
                    if tps_stats:
                        (report_dir / "tps_stats.json").write_text(
                            json.dumps(tps_stats, ensure_ascii=False) + "\n",
                            encoding="utf-8",
                        )
                except OSError as e:
                    print(f"warn: write tps sidecars: {e}", file=sys.stderr)
            tpmc_png = report_dir / "report_tpmc.png"
            if nopm_series:
                plot_tps_chart(
                    tpmc_png,
                    nopm_series,
                    markers,
                    f"tpmC (success New-Order) — {exp.get('name') or exp_id}",
                    ylabel="tpmC",
                    series_label="tpmC",
                )
                tpmc_chart_rel = tpmc_png.name
                try:
                    (report_dir / "nopm_series.json").write_text(
                        json.dumps([[t, v] for t, v in nopm_series], ensure_ascii=False) + "\n",
                        encoding="utf-8",
                    )
                    if nopm_stats:
                        (report_dir / "nopm_stats.json").write_text(
                            json.dumps(nopm_stats, ensure_ascii=False) + "\n",
                            encoding="utf-8",
                        )
                except OSError as e:
                    print(f"warn: write nopm sidecars: {e}", file=sys.stderr)
    elif not args.no_chart and series:
        tps_png = report_dir / "report_tps.png"
        _vocab = throughput_metric_vocab(exp)
        ok = plot_tps_chart(
            tps_png,
            series,
            markers,
            f"{_vocab['chart_title_prefix']} — {exp.get('name') or exp_id}",
            ylabel=_vocab["chart_ylabel"],
            series_label=_vocab["unit"],
        )
        if ok:
            chart_rel = tps_png.name
            chart_png = tps_png
        try:
            (report_dir / "tps_series.json").write_text(
                json.dumps([[t, v] for t, v in series], ensure_ascii=False) + "\n",
                encoding="utf-8",
            )
            if tps_stats:
                (report_dir / "tps_stats.json").write_text(
                    json.dumps(tps_stats, ensure_ascii=False) + "\n",
                    encoding="utf-8",
                )
        except OSError as e:
            print(f"warn: write tps sidecars: {e}", file=sys.stderr)
        if nopm_series:
            tpmc_png = report_dir / "report_tpmc.png"
            if plot_tps_chart(
                tpmc_png,
                nopm_series,
                markers,
                f"tpmC — {exp.get('name') or exp_id}",
                ylabel="tpmC",
                series_label="tpmC",
            ):
                tpmc_chart_rel = tpmc_png.name
            try:
                (report_dir / "nopm_series.json").write_text(
                    json.dumps([[t, v] for t, v in nopm_series], ensure_ascii=False) + "\n",
                    encoding="utf-8",
                )
                if nopm_stats:
                    (report_dir / "nopm_stats.json").write_text(
                        json.dumps(nopm_stats, ensure_ascii=False) + "\n",
                        encoding="utf-8",
                    )
            except OSError as e:
                print(f"warn: write nopm sidecars: {e}", file=sys.stderr)

    if not args.no_chart and (sql_bundle.get("series") or {}):
        sql_chart_paths = plot_driver_sql_charts(
            report_dir, sql_bundle, str(exp.get("name") or exp_id)
        )
        for p in sql_chart_paths:
            if p.name == "sql_ops.png":
                sql_chart_rels["ops"] = p.name
            elif p.name == "sql_bytes.png":
                sql_chart_rels["bytes"] = p.name
            elif p.name == "sql_latency.png":
                sql_chart_rels["latency"] = p.name

    # Series is the source of truth for window throughput summaries.
    assert_stats_match_series(tps_stats, series, label="tps")
    assert_stats_match_series(nopm_stats, nopm_series, label="nopm")

    host_metrics = load_host_metrics_dir(report_dir)
    datadir_size = enrich_datadir_size(
        load_datadir_size(report_dir),
        host_metrics,
        compute_compression=is_pure_insert_workload(exp),
    )
    if datadir_size:
        try:
            (report_dir / "datadir_size.json").write_text(
                json.dumps(datadir_size, ensure_ascii=False, indent=2) + "\n",
                encoding="utf-8",
            )
        except OSError as e:
            print(f"warn: write datadir_size.json: {e}", file=sys.stderr)
    host_chart_rels: Dict[str, str] = {}
    if not args.no_chart and host_metrics:
        host_chart_rels = plot_host_metrics_charts(
            report_dir,
            host_metrics,
            markers,
            str(exp.get("name") or exp_id),
        )

    md = build_report(
        base,
        args.ui_url,
        exp,
        snap,
        status,
        tps_stats,
        meta,
        chart_rel,
        sql_bundle=sql_bundle,
        statements=statements,
        sql_chart_rels=sql_chart_rels,
        nopm_stats=nopm_stats,
        tpmc_chart_rel=tpmc_chart_rel,
        overall_tpmc=overall_tpmc,
        benchmark_log=bench_log or "",
        tpcc_tx_latency=tpcc_tx_latency,
        tpcc_success=tpcc_success or None,
        host_metrics=host_metrics,
        host_chart_rels=host_chart_rels,
        datadir_size=datadir_size,
    )
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(md, encoding="utf-8")
    print(str(out.resolve()))

    yaml_src = args.experiment_yaml or str(exp.get("source_yaml_path") or "")
    bundled_yaml = copy_experiment_yaml_into_report(report_dir, yaml_src)
    if bundled_yaml is not None:
        print(str(bundled_yaml.resolve()))

    repo_root = None
    for cand in [Path.cwd(), *Path(__file__).resolve().parents]:
        if (cand / "pom.xml").is_file():
            repo_root = cand
            break
    try:
        evidence = build_evidence(
            exp=exp,
            meta=meta,
            tps_stats=tps_stats,
            nopm_stats=nopm_stats,
            tpcc_success=tpcc_success or None,
            sql_bundle=sql_bundle,
            statements=statements,
            experiment_yaml=yaml_src,
            repo_root=repo_root,
        )
        if bundled_yaml is not None:
            evidence["experiment_yaml_bundled"] = "experiment.yaml"
        write_evidence_file(report_dir / "evidence.json", evidence)
        print(str((report_dir / "evidence.json").resolve()))
        client_doc = meta.get("_client") or {}
        if client_doc:
            (report_dir / "client_meta.json").write_text(
                json.dumps(client_doc, ensure_ascii=False, indent=2) + "\n",
                encoding="utf-8",
            )
    except OSError as e:
        print(f"warn: could not write evidence.json: {e}", file=sys.stderr)

    if not args.no_html:
        html_path = write_html_report(
            out,
            chart_png,
            f"Habench — {exp.get('name') or exp_id}",
        )
        print(str(html_path.resolve()))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
