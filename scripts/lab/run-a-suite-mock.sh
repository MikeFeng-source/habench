#!/usr/bin/env bash
# A1–A5 MOCK smoke.
# Default --mode quick: NO schema import / NO runExperiment — connectivity + YAML + report pipeline.
# Optional --mode load: short ~1min runExperiment without reload (prepareSchema=false).
# NOT for formal matrix numbers.
#
# Suites:
#   a1   — TPC-C mock · PostgreSQL / MySQL
#   a2   — TPC-C mock · 7 DBs
#   a3   — TPC-C mock · PostgreSQL / MySQL / TiDB
#   a4   — TPC-C mock · 7 DBs
#   a5   — sysbench mock · 7 DBs
#   all  — a2 + a5 (covers A1–A5 connectivity without TPC-C duplicates)
#   full — a1,a2,a3,a4,a5 sequentially (with intentional overlap)
#
# Usage:
#   ./scripts/lab/run-a-suite-mock.sh --suite all              # quick (default)
#   ./scripts/lab/run-a-suite-mock.sh --suite a1 --dry-run     # quick static only
#   ./scripts/lab/run-a-suite-mock.sh --suite a1 --mode load   # optional short load
#   ./scripts/lab/run-a-suite-mock.sh --suite a5 --no-ui
#   ./scripts/lab/run-a-matrix-smoke.sh --no-ui          # cgroup + 7×TPC-C + 7×sysbench ~1min
#   HAB_CGROUP_PROFILE=small-4c16g ./scripts/lab/run-a-suite-mock.sh --suite a1
#
# Tip: set HAB_CGROUP_PROFILE on DB hosts (via lab-start / db-start) before runs
# to exercise resource limits (A1≈4c16g, A2/A3/A5≈8c32g, A4≈16c64g).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=lib/bench-flow-common.sh
. "${ROOT}/scripts/lab/lib/bench-flow-common.sh"
export HAB_FLOW_ROOT="${ROOT}"
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
export HAB_SSH_USER="${HAB_SSH_USER:-root}"
export HABENCH_MOCK_SMOKE=1
# Mock smoke: skip SSH hw/host-metrics (formal a-suite YAML keeps them on).
export HABENCH_REPORT_COLLECT_HOST_METRICS="${HABENCH_REPORT_COLLECT_HOST_METRICS:-0}"
export HABENCH_REPORT_COLLECT_HW="${HABENCH_REPORT_COLLECT_HW:-0}"
PROFILE_DIR="${PROFILE_DIR:-${ROOT}/generated/compare/a-mock}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
COMPARE_SCRIPT="${COMPARE_SCRIPT:-$("${ROOT}/scripts/resolve-ha-report.sh" generate_compare_report.py)}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
SUITE="${SUITE:-all}"
MODE="${MODE:-quick}"  # quick=no import; load=optional short runExperiment
DRY_RUN=0
NO_COMPARE=0
COMPARE_ONLY=0
CHECK_REPORT=1

usage() {
  sed -n '2,28p' "$0" | sed 's/^# \{0,1\}//'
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
    --mode)
      MODE="${2:-}"
      [[ -n "${MODE}" ]] || { echo "ERROR: --mode needs quick|load" >&2; exit 2; }
      shift 2
      ;;
    --dry-run) DRY_RUN=1; shift ;;
    --no-ui) START_UI=0; shift ;;
    --no-compare) NO_COMPARE=1; shift ;;
    --compare-only) COMPARE_ONLY=1; shift ;;
    --no-report-check) CHECK_REPORT=0; shift ;;
    --fail-fast) CONTINUE_ON_ERROR=0; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

if [[ "${MODE}" == "quick" ]]; then
  extra=()
  [[ "${DRY_RUN}" -eq 1 ]] && extra+=(--no-connect)
  exec python3 "${ROOT}/scripts/lab/a-suite-quick-check.py" --suite "${SUITE}" "${extra[@]}"
fi
if [[ "${MODE}" != "load" ]]; then
  echo "ERROR: unknown --mode '${MODE}' (want quick|load)" >&2
  exit 2
fi

jobs_for_suite() {
  case "$1" in
    a1)
      JOBS=(
        "PostgreSQL|tpcc-postgresql-wh1-mock-1m"
        "MySQL|tpcc-mysql-wh1-mock-1m"
      )
      ;;
    a2)
      JOBS=(
        "Yugabyte|tpcc-yugabyte-wh1-mock-1m"
        "PostgreSQL|tpcc-postgresql-wh1-mock-1m"
        "MySQL|tpcc-mysql-wh1-mock-1m"
        "TiDB|tpcc-tidb-wh1-mock-1m"
        "KaiwuDB|tpcc-kaiwudb-wh1-mock-1m"
        "OceanBase|tpcc-oceanbase-wh1-mock-1m"
        "CockroachDB|tpcc-cockroachdb-wh1-mock-1m"
      )
      ;;
    a3)
      JOBS=(
        "PostgreSQL|tpcc-postgresql-wh1-mock-1m"
        "MySQL|tpcc-mysql-wh1-mock-1m"
        "TiDB|tpcc-tidb-wh1-mock-1m"
      )
      ;;
    a4)
      JOBS=(
        "PostgreSQL|tpcc-postgresql-wh1-mock-1m"
        "MySQL|tpcc-mysql-wh1-mock-1m"
        "TiDB|tpcc-tidb-wh1-mock-1m"
        "KaiwuDB|tpcc-kaiwudb-wh1-mock-1m"
        "OceanBase|tpcc-oceanbase-wh1-mock-1m"
        "CockroachDB|tpcc-cockroachdb-wh1-mock-1m"
        "Yugabyte|tpcc-yugabyte-wh1-mock-1m"
      )
      ;;
    a5)
      # Yugabyte first (DDL sensitive after long batch); KaiwuDB prepare last (heavy catalogs).
      JOBS=(
        "Yugabyte|sysbench-yugabyte-stress-mock-1m"
        "PostgreSQL|sysbench-postgresql-stress-mock-1m"
        "MySQL|sysbench-mysql-stress-mock-1m"
        "TiDB|sysbench-tidb-stress-mock-1m"
        "OceanBase|sysbench-oceanbase-stress-mock-1m"
        "CockroachDB|sysbench-cockroachdb-stress-mock-1m"
        "KaiwuDB|sysbench-kaiwudb-stress-mock-1m"
      )
      ;;
    *)
      echo "ERROR: unknown suite '$1'" >&2
      return 2
      ;;
  esac
}

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

BATCH_ID="$(date +%Y%m%d-%H%M%S)"
BATCH_DIR="${ROOT}/generated/batch/a-mock-${SUITE}-${BATCH_ID}"
mkdir -p "${BATCH_DIR}"
LOG_FILE="${BATCH_DIR}/batch.log"
REPORT_LIST="${BATCH_DIR}/report-dirs.txt"
: >"${REPORT_LIST}"
: >"${BATCH_DIR}/results.tsv"

exec > >(tee -a "${LOG_FILE}") 2>&1

log "A-mock batch start id=${BATCH_ID} suite=${SUITE} dry_run=${DRY_RUN}"
log "profiles=${PROFILE_DIR}"
log "cgroup hint: HAB_CGROUP_PROFILE=${HAB_CGROUP_PROFILE:-<unset>}"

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

check_report_layout() {
  local report="$1" name="$2"
  local missing=()
  local f
  local charts_optional=0
  if ! python3 -c "import matplotlib" 2>/dev/null; then
    charts_optional=1
  fi
  for f in report.md report.html; do
    [[ -f "${report}/${f}" ]] || missing+=("${f}")
  done
  # TPS chart is expected for formal reports; mock should still produce it when load ran.
  if [[ ! -f "${report}/report_tps.png" ]]; then
    if [[ "${charts_optional}" -eq 1 ]]; then
      log "REPORT-CHECK NOTE ${name}: no report_tps.png (apt install python3-matplotlib)"
    else
      missing+=("report_tps.png")
    fi
  fi
  # TPC-C mock should also emit tpmC chart when possible
  if [[ "${name}" == tpcc-* && ! -f "${report}/report_tpmc.png" ]]; then
    if [[ "${charts_optional}" -eq 1 ]]; then
      :
    else
      missing+=("report_tpmc.png(optional)")
    fi
  fi
  if [[ -f "${report}/evidence.json" || -f "${report}/report.json" ]]; then
    :
  else
    missing+=("evidence.json|report.json")
  fi
  if [[ "${#missing[@]}" -gt 0 ]]; then
    log "REPORT-CHECK WARN ${name}: missing ${missing[*]} under ${report}"
    return 1
  fi
  log "REPORT-CHECK OK ${name}: md/html/tps(+json) present"
  return 0
}

preflight_jobs() {
  if [[ "${COMPARE_ONLY}" -ne 1 ]]; then
    if [[ ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
      echo "ERROR: missing ${RUN_DIR}/runExperiment.sh — run: mvn -DskipTests package" >&2
      exit 1
    fi
    if ! bash "${ROOT}/scripts/check-java.sh" >/dev/null 2>&1; then
      bash "${ROOT}/scripts/check-java.sh" >&2 || exit 1
    fi
  fi
  if [[ "${NO_COMPARE}" -ne 1 && ! -f "${COMPARE_SCRIPT}" ]]; then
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

  if ! hab_isolate_round "${name}" "${DRY_RUN}"; then
    log "ERROR: isolate failed for ${name}"
    echo "${label}|${name}|FAIL|rc=1|" >>"${BATCH_DIR}/results.tsv"
    return 1
  fi

  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would run ${yaml}"
    # static checks
    if grep -q 'warehouses=1' "${PROFILE_DIR}/props."*".wh1.stress" 2>/dev/null || true; then
      :
    fi
    if [[ "${name}" == tpcc-* ]]; then
      local props
      props="$(grep -E 'propertiesFile:' "${yaml}" | awk '{print $2}')"
      # resolve relative to RUN_DIR
      if [[ "${props}" == ../* ]]; then
        props="${RUN_DIR}/${props}"
      fi
      if [[ -f "${props}" ]] && grep -q '^warehouses=1$' "${props}"; then
        log "DRY-RUN OK props warehouses=1 (${props})"
      else
        log "DRY-RUN WARN props warehouses check failed (${props})"
      fi
    fi
    if grep -qE 'steadySec: 40|loadDurationSec: 60' "${yaml}"; then
      log "DRY-RUN OK ~1min phases in ${yaml}"
    else
      log "DRY-RUN WARN unexpected phases in ${yaml}"
    fi
    echo "${label}|${name}|DRY|rc=0|" >>"${BATCH_DIR}/results.tsv"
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
    if [[ "${CHECK_REPORT}" -eq 1 ]]; then
      check_report_layout "${report}" "${name}" || true
    fi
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
      if [[ "${CHECK_REPORT}" -eq 1 ]]; then
        check_report_layout "${report}" "${name}" || true
      fi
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
    log "WARN: no report dirs; skip compare"
    return 0
  fi
  if [[ ! -f "${COMPARE_SCRIPT}" ]]; then
    log "WARN: missing compare script; skip"
    return 0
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
    return 0
  fi

  local out="${REPORTS_DIR}/compare-a-mock-${SUITE}-$(date +%Y%m%d-%H%M%S)"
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

run_suite_once() {
  local suite_name="$1"
  jobs_for_suite "${suite_name}"
  log "---- suite ${suite_name}: ${#JOBS[@]} jobs ----"
  preflight_jobs

  local fails=0
  if [[ "${COMPARE_ONLY}" -eq 1 ]]; then
    set +e
    collect_existing_reports
    fails=$?
    set -e
  else
    ensure_ui
    local entry label name rc
    for entry in "${JOBS[@]}"; do
      IFS='|' read -r label name <<<"${entry}"
      set +e
      run_one "${label}" "${name}"
      rc=$?
      set -e
      if [[ "${rc}" -ne 0 ]]; then
        fails=$((fails + 1))
        if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
          log "fail-fast: stopping after ${label}"
          break
        fi
      fi
    done
  fi
  build_compare
  log "suite ${suite_name} done fails=${fails}"
  return "${fails}"
}

main() {
  local total_fails=0 rc
  local suites=()

  case "${SUITE}" in
    all) suites=(a2 a5) ;;
    full) suites=(a1 a2 a3 a4 a5) ;;
    a1|a2|a3|a4|a5) suites=("${SUITE}") ;;
    *)
      echo "ERROR: unknown suite '${SUITE}' (a1|a2|a3|a4|a5|all|full)" >&2
      exit 2
      ;;
  esac

  local s
  for s in "${suites[@]}"; do
    set +e
    run_suite_once "${s}"
    rc=$?
    set -e
    total_fails=$((total_fails + rc))
  done

  log "batch complete suite=${SUITE} total_fails=${total_fails} log=${LOG_FILE}"
  if [[ "${total_fails}" -gt 0 ]]; then
    exit 1
  fi
}

main
