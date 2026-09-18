#!/usr/bin/env bash
# Matrix full smoke: cgroup + ~1min runExperiment per DB + report/compare pipeline.
#
# Uses generated/compare/a-mock/*-mock-1m.yaml (prepareSchema=false, wh=1 / sysbench tiny).
# NOT for formal matrix numbers — validates toolchain before run-a-matrix-all.sh.
#
# Coverage (default):
#   TPC-C  × 7 DB  (~1 min each, A2 mock profiles)
#   Sysbench × 7 DB (~1 min each, A5 mock profiles)
#
# Usage:
#   ./scripts/lab/run-a-matrix-smoke.sh                 # tpcc + sysbench (14 jobs, ~20–30 min)
#   ./scripts/lab/run-a-matrix-smoke.sh --tpcc-only     # 7 TPC-C only
#   ./scripts/lab/run-a-matrix-smoke.sh --sysbench-only
#   ./scripts/lab/run-a-matrix-smoke.sh --no-cgroup
#   ./scripts/lab/run-a-matrix-smoke.sh --dry-run
#   ./scripts/lab/run-a-matrix-smoke.sh --fail-fast
#
# Prereq: mvn -DskipTests package; ./scripts/lab/run-a-matrix-all.sh --install-only (once)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
export HAB_SSH_USER="${HAB_SSH_USER:-root}"
export HABENCH_MOCK_SMOKE=1
export HABENCH_REPORT_COLLECT_HOST_METRICS="${HABENCH_REPORT_COLLECT_HOST_METRICS:-0}"
export HABENCH_REPORT_COLLECT_HW="${HABENCH_REPORT_COLLECT_HW:-0}"
MOCK="${ROOT}/scripts/lab/run-a-suite-mock.sh"
SYNC="${ROOT}/scripts/sync-ha-report.sh"
RESOLVE="${ROOT}/scripts/resolve-ha-report.sh"
APPLY_CG="${ROOT}/scripts/lab/run-a-matrix-all.sh"

TPCC=1
SYSBENCH=1
NO_CGROUP=0
DRY_RUN=0
FAIL_FAST=0
EXTRA=()

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      sed -n '2,22p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    --tpcc-only) SYSBENCH=0; shift ;;
    --sysbench-only) TPCC=0; shift ;;
    --no-cgroup) NO_CGROUP=1; shift ;;
    --dry-run) DRY_RUN=1; EXTRA+=(--dry-run); shift ;;
    --fail-fast) FAIL_FAST=1; EXTRA+=(--fail-fast); shift ;;
    --no-ui) EXTRA+=(--no-ui); shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

preflight_toolchain() {
  log "toolchain preflight"
  if ! jver="$(bash "${ROOT}/scripts/check-java.sh" --print 2>/dev/null)"; then
    bash "${ROOT}/scripts/check-java.sh" >&2 || exit 1
  fi
  log "java OK: ${jver}"
  if [[ ! -x "${ROOT}/target/run/runExperiment.sh" ]]; then
    echo "ERROR: missing target/run/runExperiment.sh — run: mvn -DskipTests package" >&2
    exit 1
  fi
  local canonical="${ROOT}/scripts/ha-report/generate_ha_report.py"
  if [[ ! -f "${canonical}" ]]; then
    echo "ERROR: missing ${canonical} — git pull latest" >&2
    exit 1
  fi
  if ! python3 "${canonical}" --help 2>&1 | grep -q 'from-json'; then
    echo "ERROR: ${canonical} too old (missing --from-json)" >&2
    exit 1
  fi
  if ! "${SYNC}" --check >/dev/null 2>&1; then
    log "report .cursor copies missing or drifted; auto-sync from scripts/ha-report/"
    "${SYNC}"
  else
    log "report scripts aligned (scripts/ha-report + .cursor)"
  fi
  local gen cmp
  gen="$("${RESOLVE}" generate_ha_report.py)"
  cmp="$("${RESOLVE}" generate_compare_report.py)"
  log "report: ${gen}"
  log "compare: ${cmp}"
  if grep -q 'scripts/ha-report/generate_ha_report.py' "${ROOT}/target/run/runExperiment.sh"; then
    log "OK runExperiment.sh pins scripts/ha-report"
  else
    log "WARN runExperiment.sh may not pin scripts/ha-report — git pull + ./scripts/sync-run-scripts.sh"
  fi
  if ! python3 -c "import matplotlib" 2>/dev/null; then
    log "WARN python3-matplotlib missing — reports OK but no report_tps.png (apt install python3-matplotlib)"
  fi
}

apply_cgroup_smoke() {
  if [[ "${NO_CGROUP}" -eq 1 ]]; then
    log "cgroup skipped (--no-cgroup)"
    return 0
  fi
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would apply cgroup medium-8c32g for 7 DBs"
    return 0
  fi
  log "cgroup apply medium-8c32g (smoke uses A2/A5 DB set)"
  bash "${APPLY_CG}" --apply-cgroup --suite a2
}

run_mock_suite() {
  local suite="$1"
  log "======== mock load suite ${suite} (~1min/DB) ========"
  set +e
  bash "${MOCK}" --mode load --suite "${suite}" --no-ui "${EXTRA[@]}"
  local rc=$?
  set -e
  return "${rc}"
}

main() {
  mkdir -p "${ROOT}/generated/batch"
  LOG="${ROOT}/generated/batch/a-matrix-smoke-$(date +%Y%m%d-%H%M%S).log"
  exec > >(tee -a "${LOG}") 2>&1
  log "matrix smoke log=${LOG}"

  preflight_toolchain
  apply_cgroup_smoke

  local fails=0 rc=0
  if [[ "${TPCC}" -eq 1 ]]; then
    rc=0
    run_mock_suite a2 || rc=$?
    if [[ "${rc}" -ne 0 ]]; then
      fails=$((fails + 1))
      [[ "${FAIL_FAST}" -eq 1 ]] && { log "fail-fast after a2"; exit 1; }
    fi
  fi
  if [[ "${SYSBENCH}" -eq 1 ]]; then
    rc=0
    run_mock_suite a5 || rc=$?
    if [[ "${rc}" -ne 0 ]]; then
      fails=$((fails + 1))
    fi
  fi

  log "matrix smoke complete fails=${fails} log=${LOG}"
  if [[ "${fails}" -gt 0 ]]; then
    log "inspect: grep -E 'ERROR|FAIL|REPORT-CHECK' ${LOG}"
    exit 1
  fi
  log "OK — ready for: ./scripts/lab/run-a-matrix-all.sh --no-ui"
}

main
