#!/usr/bin/env bash
# Shared helpers for formal bench flow (database-bench + single-run automation).
# Source from lab runners: . "${ROOT}/scripts/lab/lib/bench-flow-common.sh"
#
# Provides:
#   - Lab lock / unlock (exclusive 75/76/77 runs)
#   - Bench preflight wrapper
#   - L2-lite report gate
#   - Suite completeness helpers
#
# Env:
#   HAB_LAB_LOCK_FILE   default /tmp/habench-lab.lock
#   HAB_LAB_LOCK_HOLDER optional label written into lock file

hab_flow_stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
hab_flow_log() { printf '[%s] %s\n' "$(hab_flow_stamp)" "$*"; }

HAB_LAB_LOCK_FILE="${HAB_LAB_LOCK_FILE:-/tmp/habench-lab.lock}"

hab_lab_lock_acquire() {
  local holder="${1:-habench-$$}"
  local fd=9
  eval "exec ${fd}>\"${HAB_LAB_LOCK_FILE}\""
  if ! flock -n "${fd}"; then
    local other
    other="$(head -1 "${HAB_LAB_LOCK_FILE}" 2>/dev/null || echo unknown)"
    hab_flow_log "ERROR: lab lock busy (${HAB_LAB_LOCK_FILE}); holder=${other}"
    return 1
  fi
  printf '%s\npid=%s\nhost=%s\nstarted=%s\n' \
    "${holder}" "$$" "$(hostname 2>/dev/null || echo ?)" "$(hab_flow_stamp)" \
    >"${HAB_LAB_LOCK_FILE}"
  hab_flow_log "lab lock acquired: ${HAB_LAB_LOCK_FILE} (${holder})"
  # Keep fd open for duration of process; unlock on EXIT via trap in caller.
  export HAB_LAB_LOCK_FD="${fd}"
  return 0
}

hab_lab_lock_release() {
  local fd="${HAB_LAB_LOCK_FD:-}"
  if [[ -n "${fd}" ]]; then
    eval "exec ${fd}>&-" || true
    unset HAB_LAB_LOCK_FD
  fi
  # Best-effort remove empty/stale content (flock released when fd closed).
  hab_flow_log "lab lock released: ${HAB_LAB_LOCK_FILE}"
}

# Run check-bench-preflight.sh. Args passed through.
# Usage: hab_bench_preflight [--base] [--profile NAME] ...
hab_bench_preflight() {
  local root="${HAB_FLOW_ROOT:-}"
  local script
  if [[ -z "${root}" ]]; then
    root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
  fi
  script="${root}/scripts/lab/check-bench-preflight.sh"
  if [[ ! -x "${script}" ]]; then
    hab_flow_log "ERROR: missing ${script}"
    return 1
  fi
  hab_flow_log "preflight: ${script} $*"
  bash "${script}" "$@"
}

# L2-lite gate for a single report directory. Returns 0 if pass.
# Checks: report.md, tps_series.json non-empty, datadir_size.json present (soft unless STRICT).
hab_report_l2_lite() {
  local report="$1"
  local name="${2:-}"
  local strict="${3:-${HAB_REQUIRE_REPORT_GATE:-0}}"
  local missing=()
  local soft=()

  [[ -d "${report}" ]] || {
    hab_flow_log "REPORT GATE FAIL ${name}: missing dir ${report}"
    return 1
  }
  [[ -f "${report}/report.md" ]] || missing+=("report.md")
  if [[ ! -f "${report}/tps_series.json" ]]; then
    missing+=("tps_series.json")
  else
    # non-empty series; when tps_stats.json exists, extrema must match (rel_tol 0.5%)
    python3 - "${report}/tps_series.json" "${report}/tps_stats.json" <<'PY' 2>/dev/null
import json, sys
from pathlib import Path

series_path = Path(sys.argv[1])
stats_path = Path(sys.argv[2]) if len(sys.argv) > 2 else None
with series_path.open() as f:
    d = json.load(f)
points = []
if isinstance(d, list):
    points = d
elif isinstance(d, dict):
    for k in ("series", "points", "data", "samples"):
        v = d.get(k)
        if isinstance(v, list) and v:
            points = v
            break
    if not points:
        for v in d.values():
            if isinstance(v, list) and v:
                points = v
                break
if not points:
    sys.exit(1)

vals = []
for row in points:
    try:
        if isinstance(row, (list, tuple)) and len(row) >= 2:
            v = float(row[1])
        elif isinstance(row, dict):
            v = float(row.get("tps") or row.get("v"))
        else:
            continue
        if v > 0:
            vals.append(v)
    except (TypeError, ValueError):
        continue
if not vals:
    sys.exit(0)

# Formal honesty: a non-empty positive series requires aligned tps_stats.
if stats_path is None or not stats_path.is_file():
    sys.exit(6)

try:
    stats = json.loads(stats_path.read_text(encoding="utf-8"))
except (OSError, json.JSONDecodeError):
    sys.exit(2)

rel_tol = 0.005
exp = {
    "min": float(min(vals)),
    "max": float(max(vals)),
    "avg": float(sum(vals) / len(vals)),
}
for key in ("min", "max", "avg"):
    if stats.get(key) is None:
        sys.exit(3)
    got = float(stats[key])
    want = exp[key]
    if abs(got - want) / max(abs(want), 1e-9) > rel_tol:
        sys.exit(4)
n = stats.get("n")
if n is not None and int(float(n)) <= 1 and len(points) > 10:
    sys.exit(5)
sys.exit(0)
PY
    local tps_rc=$?
    if [[ "${tps_rc}" -eq 1 ]]; then
      missing+=("tps_series.json(empty)")
    elif [[ "${tps_rc}" -eq 2 ]]; then
      missing+=("tps_stats.json(unreadable)")
    elif [[ "${tps_rc}" -eq 3 ]]; then
      missing+=("tps_stats.min/max/avg(missing)")
    elif [[ "${tps_rc}" -eq 4 ]]; then
      missing+=("tps_stats≠series")
    elif [[ "${tps_rc}" -eq 5 ]]; then
      missing+=("tps_stats.n_stub")
    elif [[ "${tps_rc}" -eq 6 ]]; then
      missing+=("tps_stats.json(missing-with-series)")
    elif [[ "${tps_rc}" -ne 0 ]]; then
      missing+=("tps_series/stats(check-failed)")
    fi
  fi

  if [[ ! -f "${report}/datadir_size.json" ]]; then
    soft+=("datadir_size.json")
  else
    if ! python3 - "${report}/datadir_size.json" <<'PY' 2>/dev/null
import json,sys
d=json.load(open(sys.argv[1]))
paths=d.get("data_paths") or d.get("paths") or []
if isinstance(paths,str): paths=[paths]
sys.exit(0 if paths else 1)
PY
    then
      soft+=("datadir_size.data_paths")
    fi
  fi

  if [[ ! -d "${report}/host_metrics" ]] && ! compgen -G "${report}/host_metrics/*/metrics.csv" >/dev/null 2>&1; then
    soft+=("host_metrics")
  fi

  if [[ "${#missing[@]}" -gt 0 ]]; then
    hab_flow_log "REPORT GATE FAIL ${name}: missing ${missing[*]}"
    return 1
  fi
  if [[ "${#soft[@]}" -gt 0 ]]; then
    if [[ "${strict}" == "1" || "${strict}" == "true" ]]; then
      hab_flow_log "REPORT GATE FAIL ${name}: soft→strict ${soft[*]}"
      return 1
    fi
    hab_flow_log "REPORT GATE WARN ${name}: ${soft[*]}"
  else
    hab_flow_log "REPORT GATE OK ${name}"
  fi
  return 0
}

# Count expected vs OK rows in results.tsv. Echoes: expected ok fail other
hab_suite_results_stats() {
  local tsv="$1"
  local expected="$2"
  local ok=0 fail=0 other=0
  [[ -f "${tsv}" ]] || {
    echo "0 0 0"
    return 0
  }
  while IFS='|' read -r _l _n status _rest; do
    case "${status}" in
      OK) ok=$((ok + 1)) ;;
      FAIL|OK_NO_REPORT|MISSING) fail=$((fail + 1)) ;;
      DRY) other=$((other + 1)) ;;
      *) other=$((other + 1)) ;;
    esac
  done <"${tsv}"
  echo "${expected} ${ok} ${fail} ${other}"
}

# Map an experiment yaml basename to the lab database id.
hab_job_db_id() {
  local name="$1"
  case "$name" in
    *postgresql*) printf '%s\n' postgresql ;;
    *influx*) printf '%s\n' influxdb ;;
    *mysql*) printf '%s\n' mysql ;;
    *tidb*) printf '%s\n' tidb ;;
    *kaiwudb*) printf '%s\n' kaiwudb ;;
    *oceanbase*) printf '%s\n' oceanbase ;;
    *cockroach*) printf '%s\n' cockroachdb ;;
    *yugabyte*) printf '%s\n' yugabyte ;;
    *tdengine*) printf '%s\n' tdengine ;;
    *iotdb*) printf '%s\n' iotdb ;;
    *) printf '\n' ;;
  esac
}

# Stop other lab databases and start this round's database.
# dry=1 prints the plan and does not SSH.
hab_isolate_round() {
  local name="$1"
  local dry="${2:-0}"
  case "${HAB_ISOLATE_DB:-1}" in
    0|false|FALSE|no|NO) return 0 ;;
  esac
  local root="${HAB_FLOW_ROOT:-}"
  if [[ -z "${root}" ]]; then
    root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
  fi
  local db
  db="$(hab_job_db_id "${name}")"
  if [[ -z "${db}" ]]; then
    hab_flow_log "ERROR: cannot map ${name} to a database id for isolation"
    return 2
  fi
  hab_flow_log "isolate round db=${db}"
  if [[ "${dry}" == "1" ]]; then
    bash "${root}/scripts/lab/isolate-round-db.sh" --db "${db}" --dry-run
  else
    bash "${root}/scripts/lab/isolate-round-db.sh" --db "${db}"
  fi
}

# One suite → cgroup profile table. Per node, not summed across 75/76/77.
# A1–A6 are exported by run-a-matrix-all.sh. A7 / a7s34 are exported by run-a-suite.sh
# when HAB_CGROUP_PROFILE is unset.
hab_suite_cgroup_profile() {
  case "$1" in
    a1) printf '%s' "small-4c16g" ;;
    a2|a3|a5|a6|a7|a7s34) printf '%s' "medium-8c32g" ;;
    a4) printf '%s' "large-16c64g" ;;
    *)
      echo "ERROR: unknown suite '$1'" >&2
      return 2
      ;;
  esac
}

hab_suite_is_complete() {
  local tsv="$1"
  local expected="$2"
  local stats e ok fail other
  stats="$(hab_suite_results_stats "${tsv}" "${expected}")"
  read -r e ok fail other <<<"${stats}"
  [[ "${ok}" -eq "${expected}" && "${fail}" -eq 0 ]]
}
