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
    # non-empty array or object with points
    if ! python3 - "${report}/tps_series.json" <<'PY' 2>/dev/null
import json,sys
p=sys.argv[1]
with open(p) as f: d=json.load(f)
ok=False
if isinstance(d,list) and len(d)>0: ok=True
elif isinstance(d,dict):
  for k in ("series","points","data","samples"):
    v=d.get(k)
    if isinstance(v,list) and len(v)>0: ok=True
  if not ok and any(isinstance(v,list) and len(v)>0 for v in d.values()):
    ok=True
sys.exit(0 if ok else 1)
PY
    then
      missing+=("tps_series.json(empty)")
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

hab_suite_is_complete() {
  local tsv="$1"
  local expected="$2"
  local stats e ok fail other
  stats="$(hab_suite_results_stats "${tsv}" "${expected}")"
  read -r e ok fail other <<<"${stats}"
  [[ "${ok}" -eq "${expected}" && "${fail}" -eq 0 ]]
}
