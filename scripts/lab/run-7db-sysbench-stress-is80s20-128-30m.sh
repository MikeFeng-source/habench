#!/usr/bin/env bash
# Sequentially run 7-DB 128-thread / 30m sysbench stress (insert 80% + point-select 20%) profiles, then build a compare report.
# Profiles enable report.collectHw + collectHostMetrics (SSH root@:2233).
#
# Usage:
#   ./scripts/lab/run-7db-sysbench-stress-is80s20-128-30m.sh
#   ./scripts/lab/run-7db-sysbench-stress-is80s20-128-30m.sh --dry-run
#   ./scripts/lab/run-7db-sysbench-stress-is80s20-128-30m.sh --no-ui
#   ./scripts/lab/run-7db-sysbench-stress-is80s20-128-30m.sh --compare-only   # 只汇总已有单库报告
#   ./scripts/lab/run-7db-sysbench-stress-is80s20-128-30m.sh --fail-fast      # 任一库失败则中止（默认会继续跑完）
#   START_UI=0 ./scripts/lab/run-7db-sysbench-stress-is80s20-128-30m.sh
#
# 默认：某个库失败会记录后继续下一个；全部跑完再出对比报告（成功库）。
# 默认 mixed 见: ./scripts/lab/run-7db-sysbench-stress-128-30m.sh
#
# Schedule for 19:00 today (example):
#   ./scripts/lab/run-7db-sysbench-stress-is80s20-128-30m.sh --schedule 19:00
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=lib/bench-flow-common.sh
. "${ROOT}/scripts/lab/lib/bench-flow-common.sh"
export HAB_FLOW_ROOT="${ROOT}"
PROFILE_DIR="${PROFILE_DIR:-${ROOT}/generated/compare/sysbench-stress}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
COMPARE_SCRIPT="${COMPARE_SCRIPT:-${ROOT}/.cursor/skills/habench-ha-report/scripts/generate_compare_report.py}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
# Default: keep going when one DB fails (override with --fail-fast or CONTINUE_ON_ERROR=0).
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
SUITE="is80s20-128-30m"
DRY_RUN=0
SCHEDULE_AT=""
NO_COMPARE=0
COMPARE_ONLY=0

# label|yaml-basename (without .yaml)
JOBS=(
  "PostgreSQL|sysbench-postgresql-stress-is80s20-128-30m"
  "MySQL|sysbench-mysql-stress-is80s20-128-30m"
  "TiDB|sysbench-tidb-stress-is80s20-128-30m"
  "KaiwuDB|sysbench-kaiwudb-stress-is80s20-128-30m"
  "OceanBase|sysbench-oceanbase-stress-is80s20-128-30m"
  "CockroachDB|sysbench-cockroachdb-stress-is80s20-128-30m"
  "Yugabyte|sysbench-yugabyte-stress-is80s20-128-30m"
)

usage() {
  sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'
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
    --continue-on-error) CONTINUE_ON_ERROR=1; shift ;;
    --schedule)
      SCHEDULE_AT="${2:-}"
      if [[ -z "${SCHEDULE_AT}" ]]; then
        echo "ERROR: --schedule needs HH:MM (e.g. 19:00)" >&2
        exit 2
      fi
      shift 2
      ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

schedule_and_exit() {
  local hhmm="$1"
  local now target delay
  local self
  self="$(cd "$(dirname "$0")" && pwd)/$(basename "$0")"
  now="$(date +%s)"
  if ! target="$(date -d "today ${hhmm}" +%s 2>/dev/null)"; then
    echo "ERROR: invalid --schedule time '${hhmm}' (use HH:MM)" >&2
    exit 2
  fi
  if (( target <= now )); then
    target="$(date -d "tomorrow ${hhmm}" +%s)"
    log "time ${hhmm} already passed today; scheduling for tomorrow"
  fi
  delay=$((target - now))
  mkdir -p "${ROOT}/generated/batch"
  local sched_log="${ROOT}/generated/batch/schedule-is80s20-128-30m-$(date +%Y%m%d-%H%M%S).log"
  log "scheduling run in ${delay}s (at $(date -d "@${target}" '+%F %T'))"
  log "schedule log: ${sched_log}"
  if [[ -f "${ROOT}/generated/batch/schedule-is80s20-128-30m.pid" ]]; then
    local old
    old="$(cat "${ROOT}/generated/batch/schedule-is80s20-128-30m.pid" 2>/dev/null || true)"
    if [[ -n "${old}" ]] && kill -0 "${old}" 2>/dev/null; then
      log "stopping previous schedule pid=${old}"
      kill "${old}" 2>/dev/null || true
    fi
  fi
  nohup bash -c "
    sleep ${delay}
    exec '${self}' >>'${sched_log}' 2>&1
  " >/dev/null 2>&1 &
  echo $! >"${ROOT}/generated/batch/schedule-is80s20-128-30m.pid"
  echo "pid=$!"
  echo "log=${sched_log}"
  exit 0
}

if [[ -n "${SCHEDULE_AT}" ]]; then
  schedule_and_exit "${SCHEDULE_AT}"
fi

BATCH_ID="$(date +%Y%m%d-%H%M%S)"
BATCH_DIR="${ROOT}/generated/batch/sysbench-stress-${SUITE}-${BATCH_ID}"
mkdir -p "${BATCH_DIR}"
LOG_FILE="${BATCH_DIR}/batch.log"
REPORT_LIST="${BATCH_DIR}/report-dirs.txt"
: >"${REPORT_LIST}"

exec > >(tee -a "${LOG_FILE}") 2>&1

log "batch start id=${BATCH_ID} suite=${SUITE} compare_only=${COMPARE_ONLY}"
log "root=${ROOT}"
log "profiles=${PROFILE_DIR}"
log "ui=${UI_URL} start_ui=${START_UI}"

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
  log "WARN: UI did not become ready within 120s; continue without live ingest"
}

# Latest report dir for experiment name prefix (lexicographic ≈ timestamp suffix).
latest_report_dir() {
  local name="$1"
  local d newest=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${name}-"*; do
    [[ -d "$d" && -f "$d/report.md" ]] || continue
    newest="$d"
  done
  shopt -u nullglob
  if [[ -n "${newest}" ]]; then
    printf '%s\n' "${newest}"
    return 0
  fi
  return 1
}

find_report_dir() {
  local name="$1"
  local marker="$2"
  local d newest=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${name}-"*; do
    [[ -d "$d" && -f "$d/report.md" ]] || continue
    if [[ -n "${marker}" && "$d" -ot "${marker}" ]]; then
      continue
    fi
    newest="$d"
  done
  shopt -u nullglob
  if [[ -n "${newest}" ]]; then
    printf '%s\n' "${newest}"
    return 0
  fi
  return 1
}

preflight() {
  if [[ "${COMPARE_ONLY}" -eq 1 ]]; then
    if [[ ! -f "${COMPARE_SCRIPT}" ]]; then
      echo "ERROR: missing compare script: ${COMPARE_SCRIPT}" >&2
      exit 1
    fi
    return 0
  fi
  if [[ ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
    echo "ERROR: missing ${RUN_DIR}/runExperiment.sh — run: mvn -DskipTests package" >&2
    exit 1
  fi
  if [[ ! -f "${RUN_DIR}/../habench.jar" ]]; then
    echo "ERROR: missing habench.jar — run: mvn -DskipTests package" >&2
    exit 1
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
  local label="$1"
  local name="$2"
  local yaml="${PROFILE_DIR}/${name}.yaml"
  local marker="${BATCH_DIR}/.marker-${name}"
  local rc=0
  local report=""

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
    log "==== END ${label} (dry-run) ===="
    return 0
  fi

  set +e
  (
    cd "${RUN_DIR}"
    ./runExperiment.sh "${yaml}"
  )
  rc=$?
  set -e

  if [[ "${rc}" -ne 0 ]]; then
    log "ERROR: ${label} experiment exit=${rc}"
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"${BATCH_DIR}/results.tsv"
    log "==== END ${label} (FAIL) ===="
    return "${rc}"
  fi

  if report="$(find_report_dir "${name}" "${marker}")"; then
    log "report: ${report}"
    echo "${report}" >>"${REPORT_LIST}"
    echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
  else
    log "WARN: ${label} finished but report.md not found under ${REPORTS_DIR}/${name}-*"
    echo "${label}|${name}|OK_NO_REPORT|rc=0|" >>"${BATCH_DIR}/results.tsv"
    log "==== END ${label} (OK_NO_REPORT) ===="
    return 1
  fi
  log "==== END ${label} (OK) ===="
  return 0
}

collect_existing_reports() {
  : >"${BATCH_DIR}/results.tsv"
  : >"${REPORT_LIST}"
  local entry label name report
  local missing=0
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
    log "ERROR: no report dirs collected; skip compare"
    return 1
  fi

  local labels=()
  local inputs=()
  local label name status _rc report
  while IFS='|' read -r label name status _rc report; do
    [[ "${status}" == "OK" && -n "${report}" ]] || continue
    labels+=("${label}")
    inputs+=("${report}")
  done <"${BATCH_DIR}/results.tsv"

  if [[ "${#inputs[@]}" -lt 2 ]]; then
    log "WARN: fewer than 2 OK reports with paths; skip compare"
    return 1
  fi

  local out="${REPORTS_DIR}/compare-sysbench-stress-${SUITE}-7db-$(date +%Y%m%d-%H%M%S)"
  local IFS_SAVE="${IFS}"
  local inputs_csv labels_csv
  IFS=','; inputs_csv="${inputs[*]}"; labels_csv="${labels[*]}"; IFS="${IFS_SAVE}"

  log "generating compare (${#inputs[@]} dbs) -> ${out}"
  python3 "${COMPARE_SCRIPT}" \
    --inputs "${inputs_csv}" \
    --labels "${labels_csv}" \
    --overlay \
    -o "${out}"

  echo "${out}" >"${BATCH_DIR}/compare-out.txt"
  log "compare.html: ${out}/compare.html"
  log "compare.md:   ${out}/compare.md"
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
    log "compare-only done missing=${miss} log=${LOG_FILE}"
    if [[ -f "${BATCH_DIR}/compare-out.txt" ]]; then
      log "COMPARE_OUT=$(cat "${BATCH_DIR}/compare-out.txt")"
    fi
    if [[ "${miss}" -gt 0 ]]; then
      exit 1
    fi
    exit 0
  fi

  ensure_ui

  local failed=0
  local ok_count=0
  local entry label name
  local total="${#JOBS[@]}"
  : >"${BATCH_DIR}/results.tsv"
  log "continue_on_error=${CONTINUE_ON_ERROR} (1=某库失败后继续跑完剩余库)"
  local idx=0
  for entry in "${JOBS[@]}"; do
    idx=$((idx + 1))
    IFS='|' read -r label name <<<"${entry}"
    log "---- job ${idx}/${total}: ${label} ----"
    # Isolate failures: never let set -e abort the batch loop.
    local job_rc=0
    set +e
    run_one "${label}" "${name}"
    # IMPORTANT: assign $? before any other builtin (a bare `local x=$?` loses the rc).
    job_rc=$?
    set -e
    if [[ "${job_rc}" -eq 0 ]]; then
      ok_count=$((ok_count + 1))
    else
      failed=$((failed + 1))
      log "ERROR: ${label} failed (rc=${job_rc}); failures so far=${failed}"
      if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
        log "fail-fast: aborting after ${label} (${idx}/${total})"
        break
      fi
      log "continue-on-error: skip ${label}, proceed to next DB (${idx}/${total} done)"
    fi
  done

  build_compare || true

  log "batch done ok=${ok_count} failures=${failed} total=${total} log=${LOG_FILE}"
  if [[ -f "${BATCH_DIR}/compare-out.txt" ]]; then
    log "COMPARE_OUT=$(cat "${BATCH_DIR}/compare-out.txt")"
  fi
  if [[ -f "${BATCH_DIR}/results.tsv" ]]; then
    log "results.tsv:"
    sed 's/^/  /' "${BATCH_DIR}/results.tsv" || true
  fi
  if [[ "${failed}" -gt 0 ]]; then
    exit 1
  fi
}

main
