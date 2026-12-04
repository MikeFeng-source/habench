"""Wall-clock test window helpers for HA / performance reports."""
from __future__ import annotations

import re
from datetime import datetime, timezone, timedelta
from typing import Any, Dict, Optional

TZ_LOCAL = timezone(timedelta(hours=8))


def num(v: Any, default: float = 0.0) -> float:
    try:
        if v is None:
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


def parse_experiment_id_ts_ms(exp_id: str) -> Optional[float]:
    """Parse trailing YYYYMMDDHHMMSS from experiment_id / run_id."""
    m = re.search(r"(?<!\d)(\d{14})$", str(exp_id or "").strip())
    if not m:
        return None
    try:
        dt = datetime.strptime(m.group(1), "%Y%m%d%H%M%S").replace(tzinfo=TZ_LOCAL)
    except ValueError:
        return None
    return dt.timestamp() * 1000.0


def experiment_test_time(exp: dict) -> Dict[str, Any]:
    """
    Wall-clock test window for distinguishing same-scenario runs at different times.
    Prefer timeline first/last event; fall back to experiment_id timestamp suffix.
    """
    start_ms: Optional[float] = None
    end_ms: Optional[float] = None
    source = ""
    for ev in exp.get("timeline") or []:
        if not isinstance(ev, dict):
            continue
        ts = num(ev.get("ts"))
        if ts <= 0:
            continue
        if start_ms is None or ts < start_ms:
            start_ms = ts
        if end_ms is None or ts > end_ms:
            end_ms = ts
    if start_ms is not None:
        source = "timeline"
        if end_ms is None:
            end_ms = start_ms
    else:
        eid = str(exp.get("experiment_id") or exp.get("name") or "")
        parsed = parse_experiment_id_ts_ms(eid)
        if parsed is not None:
            start_ms = end_ms = parsed
            source = "experiment_id"

    start_s = fmt_ts(start_ms) if start_ms is not None else "—"
    end_s = fmt_ts(end_ms) if end_ms is not None else "—"
    if start_ms is None:
        display = "—"
    elif end_ms is not None and abs(end_ms - start_ms) >= 1000:
        display = f"{start_s} ~ {end_s}"
    else:
        display = start_s
    return {
        "start_ms": int(start_ms) if start_ms is not None else None,
        "end_ms": int(end_ms) if end_ms is not None else None,
        "start": start_s,
        "end": end_s,
        "display": display,
        "source": source,
    }
