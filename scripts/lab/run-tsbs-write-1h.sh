#!/usr/bin/env bash
# Matrix B1 / P1: TSBS write stress 1h — KaiwuDB + TDengine + IoTDB formal compare.
#
# Usage:
#   ./scripts/lab/run-tsbs-write-1h.sh
#   ./scripts/lab/run-tsbs-write-1h.sh --dry-run
#   ./scripts/lab/run-tsbs-write-1h.sh --compare-only
#   ./scripts/lab/run-tsbs-write-1h.sh --db iotdb
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
PROFILE_DIR="${PROFILE_DIR:-${ROOT}/generated/compare/tsbs-write}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
COMPARE_SCRIPT="${COMPARE_SCRIPT:-${ROOT}/.cursor/skills/habench-ha-report/scripts/generate_compare_report.py}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
SUITE="tsbs-write-1h"
DRY_RUN=0
NO_COMPARE=0
COMPARE_ONLY=0
ONLY_DB=""

JOBS_ALL=(
  "KaiwuDB|tsbs-kaiwudb-write-1h"
  "TDengine|tsbs-tdengine-write-1h"
  "IoTDB|tsbs-iotdb-write-1h"
)

usage() {
  sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --dry-run) DRY_RUN=1; shift ;;
    --no-ui) START_UI=0; shift ;;
    --no-compare) NO_COMPARE=1; shift ;;
    --compare-only) COMPARE_ONLY=1; shift ;;
    --fail-fast) CONTINUE_ON_ERROR=0; shift ;;
    --db)
      ONLY_DB="${2:-}"
      shift 2
      ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

JOBS=()
for entry in "${JOBS_ALL[@]}"; do
  IFS='|' read -r label name <<<"${entry}"
  if [[ -n "${ONLY_DB}" ]]; then
    case "${ONLY_DB,,}" in
      kaiwudb|kwdb|kaiwu)
        [[ "$name" == *kaiwudb* ]] || continue
        ;;
      tdengine|td|taos)
        [[ "$name" == *tdengine* ]] || continue
        ;;
      iotdb|iot)
        [[ "$name" == *iotdb* ]] || continue
        ;;
      *)
        echo "ERROR: --db expects kaiwudb|tdengine|iotdb" >&2
        exit 2
        ;;
    esac
  fi
  JOBS+=("${entry}")
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

BATCH_ID="$(date +%Y%m%d-%H%M%S)"
BATCH_DIR="${ROOT}/generated/batch/${SUITE}-${BATCH_ID}"
mkdir -p "${BATCH_DIR}"
LOG_FILE="${BATCH_DIR}/batch.log"
REPORT_LIST="${BATCH_DIR}/report-dirs.txt"
: >"${REPORT_LIST}"
exec > >(tee -a "${LOG_FILE}") 2>&1

log "batch start suite=${SUITE} jobs=${#JOBS[@]}"

ui_alive() {
  curl -sf "${UI_URL}/api/experiments/status" 2>/dev/null \
    | grep -q '"standalone_ui"[[:space:]]*:[[:space:]]*true'
}

ensure_ui() {
  [[ "${START_UI}" == "1" ]] || return 0
  ui_alive && { log "UI up"; return 0; }
  [[ -x "${RUN_DIR}/runUIServer.sh" ]] || return 0
  nohup "${RUN_DIR}/runUIServer.sh" >"${BATCH_DIR}/ui.log" 2>&1 &
  echo $! >"${BATCH_DIR}/ui.pid"
  for _ in $(seq 1 60); do
    ui_alive && { log "UI ready"; return 0; }
    sleep 2
  done
  log "WARN: UI not ready"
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
    [[ -n "${marker}" && "$d" -ot "${marker}" ]] && continue
    newest="$d"
  done
  shopt -u nullglob
  [[ -n "${newest}" ]] && { printf '%s\n' "${newest}"; return 0; }
  return 1
}

preflight() {
  if [[ "${COMPARE_ONLY}" -ne 1 && ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
    echo "ERROR: missing ${RUN_DIR}/runExperiment.sh — mvn -DskipTests package" >&2
    exit 1
  fi
  local entry label name
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name <<<"${entry}"
    [[ -f "${PROFILE_DIR}/${name}.yaml" ]] || {
      echo "ERROR: missing ${PROFILE_DIR}/${name}.yaml" >&2
      exit 1
    }
  done
}

run_one() {
  local label="$1" name="$2"
  local yaml="${PROFILE_DIR}/${name}.yaml"
  local marker="${BATCH_DIR}/.marker-${name}" rc=0 report=""
  log "==== BEGIN ${label} (${name}) ===="
  touch "${marker}"; sleep 1
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: ${yaml}"
    return 0
  fi
  set +e
  ( cd "${RUN_DIR}" && ./runExperiment.sh "${yaml}" )
  rc=$?
  set -e
  if [[ "${rc}" -ne 0 ]]; then
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"${BATCH_DIR}/results.tsv"
    return "${rc}"
  fi
  if report="$(find_report_dir "${name}" "${marker}")"; then
    echo "${report}" >>"${REPORT_LIST}"
    echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
  else
    echo "${label}|${name}|OK_NO_REPORT|rc=0|" >>"${BATCH_DIR}/results.tsv"
    return 1
  fi
}

collect_existing_reports() {
  : >"${BATCH_DIR}/results.tsv"
  : >"${REPORT_LIST}"
  local missing=0 entry label name report
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name <<<"${entry}"
    if report="$(latest_report_dir "${name}")"; then
      echo "${report}" >>"${REPORT_LIST}"
      echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
    else
      echo "${label}|${name}|MISSING|rc=0|" >>"${BATCH_DIR}/results.tsv"
      missing=$((missing + 1))
    fi
  done
  return "${missing}"
}

build_compare() {
  [[ "${NO_COMPARE}" -eq 1 || "${DRY_RUN}" -eq 1 ]] && return 0
  [[ -s "${REPORT_LIST}" ]] || return 1
  local labels=() inputs=() label name status _rc report
  while IFS='|' read -r label name status _rc report; do
    [[ "${status}" == "OK" && -n "${report}" ]] || continue
    labels+=("${label}"); inputs+=("${report}")
  done <"${BATCH_DIR}/results.tsv"
  [[ "${#inputs[@]}" -ge 2 ]] || { log "WARN: need ≥2 reports for compare"; return 1; }
  local out="${REPORTS_DIR}/compare-${SUITE}-$(date +%Y%m%d-%H%M%S)"
  local IFS_SAVE="${IFS}" inputs_csv labels_csv
  IFS=','; inputs_csv="${inputs[*]}"; labels_csv="${labels[*]}"; IFS="${IFS_SAVE}"
  python3 "${COMPARE_SCRIPT}" --inputs "${inputs_csv}" --labels "${labels_csv}" --overlay -o "${out}"
  echo "${out}" >"${BATCH_DIR}/compare-out.txt"
  log "compare: ${out}/compare.html"
}

preflight
: >"${BATCH_DIR}/results.tsv"
if [[ "${COMPARE_ONLY}" -eq 1 ]]; then
  collect_existing_reports || true
  build_compare || true
  exit 0
fi
ensure_ui
failed=0
for entry in "${JOBS[@]}"; do
  IFS='|' read -r label name <<<"${entry}"
  if ! run_one "${label}" "${name}"; then
    failed=$((failed + 1))
    [[ "${CONTINUE_ON_ERROR}" == "1" ]] || break
  fi
done
build_compare || true
log "batch done failures=${failed} log=${LOG_FILE}"
[[ "${failed}" -eq 0 ]] || exit 1
