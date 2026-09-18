#!/usr/bin/env bash
# TPC-C stress 1h batch suites for matrix A3 / A4.
#
# Suites:
#   a3-wh50   — PostgreSQL / MySQL / TiDB · wh=50 · 1h  (A3)
#   a3-wh100  — PostgreSQL / MySQL / TiDB · wh=100 · 1h (A3)
#   a4-wh100  — PostgreSQL / TiDB / OceanBase · wh=100 · 1h (A4)
#   wh50      — a3-wh50 + OceanBase
#   wh100     — a3-wh100 + OceanBase
#
# Usage:
#   ./scripts/lab/run-tpcc-stress-1h-suite.sh --suite a3-wh50
#   ./scripts/lab/run-tpcc-stress-1h-suite.sh --suite a4-wh100 --dry-run
#   ./scripts/lab/run-tpcc-stress-1h-suite.sh --suite a3-wh100 --compare-only
#
# Resource tip (optional, on DB hosts):
#   HAB_CGROUP_PROFILE=medium-8c32g   # A3 default tip
#   HAB_CGROUP_PROFILE=large-16c64g   # A4 tip
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
PROFILE_DIR="${PROFILE_DIR:-${ROOT}/generated/compare/tpcc}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
COMPARE_SCRIPT="${COMPARE_SCRIPT:-${ROOT}/.cursor/skills/habench-ha-report/scripts/generate_compare_report.py}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
SUITE="${SUITE:-a3-wh50}"
DRY_RUN=0
NO_COMPARE=0
COMPARE_ONLY=0

usage() {
  sed -n '2,20p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --suite)
      SUITE="${2:-}"
      [[ -n "${SUITE}" ]] || { echo "ERROR: --suite needs name" >&2; exit 2; }
      shift 2
      ;;
    --dry-run) DRY_RUN=1; shift ;;
    --no-ui) START_UI=0; shift ;;
    --no-compare) NO_COMPARE=1; shift ;;
    --compare-only) COMPARE_ONLY=1; shift ;;
    --fail-fast) CONTINUE_ON_ERROR=0; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

case "${SUITE}" in
  a3-wh50)
    JOBS=(
      "PostgreSQL|tpcc-postgresql-wh50-stress-1h"
      "MySQL|tpcc-mysql-wh50-stress-1h"
      "TiDB|tpcc-tidb-wh50-stress-1h"
    )
    ;;
  a3-wh100)
    JOBS=(
      "PostgreSQL|tpcc-postgresql-wh100-stress-1h"
      "MySQL|tpcc-mysql-wh100-stress-1h"
      "TiDB|tpcc-tidb-wh100-stress-1h"
    )
    ;;
  a4-wh100)
    JOBS=(
      "PostgreSQL|tpcc-postgresql-wh100-stress-1h"
      "TiDB|tpcc-tidb-wh100-stress-1h"
      "OceanBase|tpcc-oceanbase-wh100-stress-1h"
    )
    ;;
  wh50)
    JOBS=(
      "PostgreSQL|tpcc-postgresql-wh50-stress-1h"
      "MySQL|tpcc-mysql-wh50-stress-1h"
      "TiDB|tpcc-tidb-wh50-stress-1h"
      "OceanBase|tpcc-oceanbase-wh50-stress-1h"
    )
    ;;
  wh100)
    JOBS=(
      "PostgreSQL|tpcc-postgresql-wh100-stress-1h"
      "MySQL|tpcc-mysql-wh100-stress-1h"
      "TiDB|tpcc-tidb-wh100-stress-1h"
      "OceanBase|tpcc-oceanbase-wh100-stress-1h"
    )
    ;;
  *)
    echo "ERROR: unknown suite '${SUITE}' (a3-wh50|a3-wh100|a4-wh100|wh50|wh100)" >&2
    exit 2
    ;;
esac

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

BATCH_ID="$(date +%Y%m%d-%H%M%S)"
BATCH_DIR="${ROOT}/generated/batch/tpcc-${SUITE}-${BATCH_ID}"
mkdir -p "${BATCH_DIR}"
LOG_FILE="${BATCH_DIR}/batch.log"
REPORT_LIST="${BATCH_DIR}/report-dirs.txt"
: >"${REPORT_LIST}"

exec > >(tee -a "${LOG_FILE}") 2>&1

log "batch start id=${BATCH_ID} suite=${SUITE} compare_only=${COMPARE_ONLY}"
log "profiles=${PROFILE_DIR}"

ui_alive() {
  curl -sf "${UI_URL}/api/experiments/status" 2>/dev/null \
    | grep -q '"standalone_ui"[[:space:]]*:[[:space:]]*true'
}

ensure_ui() {
  if [[ "${START_UI}" != "1" ]]; then
    log "UI auto-start disabled"
    return 0
  fi
  if ui_alive; then
    log "UI already up at ${UI_URL}"
    return 0
  fi
  if [[ ! -x "${RUN_DIR}/runUIServer.sh" ]]; then
    log "WARN: missing ${RUN_DIR}/runUIServer.sh; continue without UI"
    return 0
  fi
  log "starting UI server..."
  nohup "${RUN_DIR}/runUIServer.sh" >"${BATCH_DIR}/ui.log" 2>&1 &
  echo $! >"${BATCH_DIR}/ui.pid"
  local i
  for i in $(seq 1 60); do
    if ui_alive; then
      log "UI ready (pid=$(cat "${BATCH_DIR}/ui.pid"))"
      return 0
    fi
    sleep 2
  done
  log "WARN: UI did not become ready within 120s"
}

latest_report_dir() {
  local name="$1" d newest=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${name}-"*; do
    [[ -d "$d" && -f "$d/report.md" ]] || continue
    newest="$d"
  done
  shopt -u nullglob
  [[ -n "${newest}" ]] && { printf '%s\n' "${newest}"; return 0; }
  return 1
}

find_report_dir() {
  local name="$1" marker="$2" d newest=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${name}-"*; do
    [[ -d "$d" && -f "$d/report.md" ]] || continue
    if [[ -n "${marker}" && "$d" -ot "${marker}" ]]; then
      continue
    fi
    newest="$d"
  done
  shopt -u nullglob
  [[ -n "${newest}" ]] && { printf '%s\n' "${newest}"; return 0; }
  return 1
}

preflight() {
  if [[ "${COMPARE_ONLY}" -ne 1 ]]; then
    if [[ ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
      echo "ERROR: missing ${RUN_DIR}/runExperiment.sh — run: mvn -DskipTests package" >&2
      exit 1
    fi
  fi
  if [[ ! -f "${COMPARE_SCRIPT}" ]]; then
    echo "ERROR: missing compare script: ${COMPARE_SCRIPT}" >&2
    exit 1
  fi
  local entry label name yaml
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name <<<"${entry}"
    yaml="${PROFILE_DIR}/${name}.yaml"
    if [[ ! -f "${yaml}" ]]; then
      echo "ERROR: missing profile ${yaml}" >&2
      exit 1
    fi
  done
}

run_one() {
  local label="$1" name="$2"
  local yaml="${PROFILE_DIR}/${name}.yaml"
  local marker="${BATCH_DIR}/.marker-${name}"
  local rc=0 report=""

  log "==== BEGIN ${label} (${name}) ===="
  touch "${marker}"
  sleep 1

  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would run ${yaml}"
    return 0
  fi

  set +e
  ( cd "${RUN_DIR}" && ./runExperiment.sh "${yaml}" )
  rc=$?
  set -e

  if [[ "${rc}" -ne 0 ]]; then
    log "ERROR: ${label} experiment exit=${rc}"
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"${BATCH_DIR}/results.tsv"
    return "${rc}"
  fi

  if report="$(find_report_dir "${name}" "${marker}")"; then
    log "report: ${report}"
    echo "${report}" >>"${REPORT_LIST}"
    echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
  else
    log "WARN: ${label} finished but report.md not found"
    echo "${label}|${name}|OK_NO_REPORT|rc=0|" >>"${BATCH_DIR}/results.tsv"
    return 1
  fi
  log "==== END ${label} ===="
  return 0
}

collect_existing_reports() {
  : >"${BATCH_DIR}/results.tsv"
  : >"${REPORT_LIST}"
  local entry label name report missing=0
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name <<<"${entry}"
    if report="$(latest_report_dir "${name}")"; then
      log "found ${label}: ${report}"
      echo "${report}" >>"${REPORT_LIST}"
      echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
    else
      log "MISSING report for ${label} (${name}-*)"
      echo "${label}|${name}|MISSING|rc=0|" >>"${BATCH_DIR}/results.tsv"
      missing=$((missing + 1))
    fi
  done
  return "${missing}"
}

build_compare() {
  if [[ "${NO_COMPARE}" -eq 1 || "${DRY_RUN}" -eq 1 ]]; then
    log "skip compare"
    return 0
  fi
  if [[ ! -s "${REPORT_LIST}" ]]; then
    log "ERROR: no report dirs; skip compare"
    return 1
  fi

  local labels=() inputs=()
  local label name status _rc report
  while IFS='|' read -r label name status _rc report; do
    [[ "${status}" == "OK" && -n "${report}" ]] || continue
    labels+=("${label}")
    inputs+=("${report}")
  done <"${BATCH_DIR}/results.tsv"

  if [[ "${#inputs[@]}" -lt 2 ]]; then
    log "WARN: fewer than 2 OK reports; skip compare"
    return 1
  fi

  local out="${REPORTS_DIR}/compare-tpcc-${SUITE}-$(date +%Y%m%d-%H%M%S)"
  local IFS_SAVE="${IFS}" inputs_csv labels_csv
  IFS=','; inputs_csv="${inputs[*]}"; labels_csv="${labels[*]}"; IFS="${IFS_SAVE}"

  log "generating compare (${#inputs[@]} dbs) -> ${out}"
  python3 "${COMPARE_SCRIPT}" \
    --inputs "${inputs_csv}" \
    --labels "${labels_csv}" \
    --overlay \
    -o "${out}"

  echo "${out}" >"${BATCH_DIR}/compare-out.txt"
  log "compare.html: ${out}/compare.html"
}

main() {
  preflight
  if [[ "${COMPARE_ONLY}" -eq 1 ]]; then
    local miss=0
    set +e
    collect_existing_reports
    miss=$?
    set -e
    build_compare || true
    log "compare-only done missing=${miss}"
    [[ "${miss}" -eq 0 ]] || exit 1
    exit 0
  fi

  ensure_ui
  local failed=0 entry label name
  : >"${BATCH_DIR}/results.tsv"
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name <<<"${entry}"
    if ! run_one "${label}" "${name}"; then
      failed=$((failed + 1))
      if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
        log "fail-fast: aborting after ${label}"
        break
      fi
    fi
  done

  build_compare || true
  log "batch done failures=${failed} log=${LOG_FILE}"
  if [[ -f "${BATCH_DIR}/compare-out.txt" ]]; then
    log "COMPARE_OUT=$(cat "${BATCH_DIR}/compare-out.txt")"
  fi
  [[ "${failed}" -eq 0 ]] || exit 1
}

main
