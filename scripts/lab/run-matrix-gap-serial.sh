#!/usr/bin/env bash
# Serial lab matrix: regenerate deliverable compares, then fill performance gaps.
#
# Phases (default order):
#   1. preflight          — Java / jar / YAML / optional 7-DB health
#   2. regen-128-30m      — report.json → report.md/html + 7-DB compare
#   3. regen-32-2h        — same for sysbench 32×2h
#   4. tpcc-a2-gap        — TPC-C wh10 1h · CockroachDB + Yugabyte only → A2 compare
#   5. sysbench-32-1h     — 7-DB sysbench 32×1h + compare
#   6. sysbench-64-1h     — 7-DB sysbench 64×1h + compare
#   7. is80s20-gap        — is80s20 128×2h · KW/OB/CRDB/YB → 7-DB compare
#   8. a3                 — formal A3 (wh50 + wh100 · PG/MySQL/TiDB)
#
# Wall clock (order of magnitude, exclude schema load):
#   regen ~10–30m · tpcc-a2-gap ~3–6h · 32-1h ~8h · 64-1h ~8h ·
#   is80s20-gap ~10–14h · a3 ~8–14h  →  often multi-day; use --from / --only.
#
# Usage:
#   ./scripts/lab/run-matrix-gap-serial.sh --dry-run
#   ./scripts/lab/run-matrix-gap-serial.sh --regen-only
#   ./scripts/lab/run-matrix-gap-serial.sh --skip-regen --from tpcc-a2-gap
#   ./scripts/lab/run-matrix-gap-serial.sh --only regen-128-30m,regen-32-2h
#   ./scripts/lab/run-matrix-gap-serial.sh --only sysbench-32-1h,sysbench-64-1h
#   ./scripts/lab/run-matrix-gap-serial.sh --schedule 19:00
#   ./scripts/lab/run-matrix-gap-serial.sh --no-health --no-ui
#
# Env:
#   HAB_SSH_PORT / HABENCH_UI_URL / CONTINUE_ON_ERROR / START_UI
#   SKIP_HEALTH=1  RESULTS_DIR=...  (default: target/run/habenchmark-results)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"

RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
RESULTS_DIR="${RESULTS_DIR:-${RUN_DIR}/habenchmark-results}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"

HA_REPORT="$("${ROOT}/scripts/resolve-ha-report.sh" generate_ha_report.py)"
COMPARE_SCRIPT="$("${ROOT}/scripts/resolve-ha-report.sh" generate_compare_report.py)"
HEALTH_SCRIPT="${ROOT}/scripts/lab/check-7db-lab.sh"

DRY_RUN=0
NO_UI=0
DO_HEALTH=1
FAIL_FAST=0
SCHEDULE_AT=""
FROM_PHASE=""
ONLY_PHASES=""
SKIP_REGEN=0
REGEN_ONLY=0

PHASES_DEFAULT=(
  preflight
  regen-128-30m
  regen-32-2h
  tpcc-a2-gap
  sysbench-32-1h
  sysbench-64-1h
  is80s20-gap
  a3
)

usage() {
  sed -n '2,/^set -euo pipefail$/p' "$0" | sed '$d' | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --dry-run) DRY_RUN=1; shift ;;
    --no-ui) NO_UI=1; START_UI=0; shift ;;
    --no-health) DO_HEALTH=0; shift ;;
    --fail-fast) FAIL_FAST=1; CONTINUE_ON_ERROR=0; shift ;;
    --skip-regen) SKIP_REGEN=1; shift ;;
    --regen-only) REGEN_ONLY=1; shift ;;
    --from)
      FROM_PHASE="${2:-}"
      [[ -n "${FROM_PHASE}" ]] || { echo "ERROR: --from needs phase" >&2; exit 2; }
      shift 2
      ;;
    --only)
      ONLY_PHASES="${2:-}"
      [[ -n "${ONLY_PHASES}" ]] || { echo "ERROR: --only needs phase list" >&2; exit 2; }
      shift 2
      ;;
    --schedule)
      SCHEDULE_AT="${2:-}"
      [[ -n "${SCHEDULE_AT}" ]] || { echo "ERROR: --schedule needs HH:MM" >&2; exit 2; }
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
  local hhmm="$1" now target delay self
  self="$(cd "$(dirname "$0")" && pwd)/$(basename "$0")"
  now="$(date +%s)"
  if ! target="$(date -d "today ${hhmm}" +%s 2>/dev/null)"; then
    echo "ERROR: invalid --schedule '${hhmm}'" >&2
    exit 2
  fi
  if (( target <= now )); then
    target="$(date -d "tomorrow ${hhmm}" +%s)"
    log "time ${hhmm} already passed; schedule tomorrow"
  fi
  delay=$((target - now))
  mkdir -p "${ROOT}/generated/batch"
  local sched_log="${ROOT}/generated/batch/schedule-matrix-gap-$(date +%Y%m%d-%H%M%S).log"
  local args=()
  [[ "${DRY_RUN}" -eq 1 ]] && args+=(--dry-run)
  [[ "${NO_UI}" -eq 1 ]] && args+=(--no-ui)
  [[ "${DO_HEALTH}" -eq 0 ]] && args+=(--no-health)
  [[ "${FAIL_FAST}" -eq 1 ]] && args+=(--fail-fast)
  [[ "${SKIP_REGEN}" -eq 1 ]] && args+=(--skip-regen)
  [[ "${REGEN_ONLY}" -eq 1 ]] && args+=(--regen-only)
  [[ -n "${FROM_PHASE}" ]] && args+=(--from "${FROM_PHASE}")
  [[ -n "${ONLY_PHASES}" ]] && args+=(--only "${ONLY_PHASES}")
  log "scheduling in ${delay}s → $(date -d "@${target}" '+%F %T') log=${sched_log}"
  nohup bash -c "
    sleep ${delay}
    exec '${self}' ${args[*]@Q} >>'${sched_log}' 2>&1
  " >/dev/null 2>&1 &
  echo "pid=$!"
  echo "log=${sched_log}"
  exit 0
}

if [[ -n "${SCHEDULE_AT}" ]]; then
  schedule_and_exit "${SCHEDULE_AT}"
fi

BATCH_ID="$(date +%Y%m%d-%H%M%S)"
BATCH_DIR="${ROOT}/generated/batch/matrix-gap-serial-${BATCH_ID}"
mkdir -p "${BATCH_DIR}" "${REPORTS_DIR}"
MASTER_LOG="${BATCH_DIR}/master.log"
RESULTS_TSV="${BATCH_DIR}/phases.tsv"
: >"${RESULTS_TSV}"
exec > >(tee -a "${MASTER_LOG}") 2>&1

warn_if_sandboxed() {
  if [[ -r /proc/1/ns/net && -r /proc/self/ns/net ]]; then
    local host_ns self_ns
    host_ns="$(readlink /proc/1/ns/net 2>/dev/null || true)"
    self_ns="$(readlink /proc/self/ns/net 2>/dev/null || true)"
    if [[ -n "${host_ns}" && -n "${self_ns}" && "${host_ns}" != "${self_ns}" ]]; then
      log "WARN: not in host netns (Cursor sandbox?). Prefer a system terminal."
    fi
  fi
}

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
    log "WARN: missing runUIServer.sh; continue without UI"
    return 0
  fi
  log "starting UI..."
  nohup "${RUN_DIR}/runUIServer.sh" >"${BATCH_DIR}/ui.log" 2>&1 &
  echo $! >"${BATCH_DIR}/ui.pid"
  local i
  for i in $(seq 1 60); do
    if ui_alive; then
      log "UI ready"
      return 0
    fi
    sleep 2
  done
  log "WARN: UI not ready within 120s"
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

find_report_dir_after() {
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

# Newest habenchmark-results dump whose basename starts with experiment name.
latest_result_json() {
  local name="$1" d newest="" json
  shopt -s nullglob
  for d in "${RESULTS_DIR}/${name}" "${RESULTS_DIR}/${name}_"* "${RESULTS_DIR}/${name}-"*; do
    [[ -d "$d" ]] || continue
    json="${d}/report.json"
    [[ -f "${json}" ]] || continue
    newest="${json}"
  done
  shopt -u nullglob
  [[ -n "${newest}" ]] && { printf '%s\n' "${newest}"; return 0; }
  return 1
}

yaml_for_name() {
  local name="$1"
  case "${name}" in
    sysbench-*)
      printf '%s\n' "${ROOT}/generated/compare/sysbench-stress/${name}.yaml"
      ;;
    tpcc-*)
      printf '%s\n' "${ROOT}/generated/compare/tpcc/${name}.yaml"
      ;;
    *)
      return 1
      ;;
  esac
}

build_compare_from_tsv() {
  local suite_tag="$1" tsv="$2"
  local out labels=() inputs=()
  local label name status _rc report
  while IFS='|' read -r label name status _rc report; do
    [[ "${status}" == "OK" || "${status}" == "DRY" ]] || continue
    [[ -n "${report}" ]] || continue
    if [[ "${DRY_RUN}" -eq 0 && ! -f "${report}/report.md" ]]; then
      continue
    fi
    labels+=("${label}")
    inputs+=("${report}")
  done <"${tsv}"

  if [[ "${#inputs[@]}" -lt 2 ]]; then
    log "WARN: ${suite_tag}: fewer than 2 OK reports; skip compare"
    return 1
  fi
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would compare ${#inputs[@]} → compare-${suite_tag}-*"
    return 0
  fi

  out="${REPORTS_DIR}/compare-${suite_tag}-$(date +%Y%m%d-%H%M%S)"
  local IFS_SAVE="${IFS}" inputs_csv labels_csv
  IFS=','; inputs_csv="${inputs[*]}"; labels_csv="${labels[*]}"; IFS="${IFS_SAVE}"
  log "compare ${suite_tag} (${#inputs[@]} dbs) → ${out}"
  python3 "${COMPARE_SCRIPT}" \
    --inputs "${inputs_csv}" \
    --labels "${labels_csv}" \
    --overlay \
    -o "${out}"
  echo "${out}" >"${BATCH_DIR}/compare-${suite_tag}.txt"
  printf '%s\t%s\n' "${suite_tag}" "${out}" >>"${BATCH_DIR}/compares.tsv"
  log "compare.md:   ${out}/compare.md"
  log "compare.html: ${out}/compare.html"
}

regen_one() {
  local label="$1" name="$2"
  local json yaml out_dir eid hm_src
  if ! json="$(latest_result_json "${name}")"; then
    log "SKIP regen ${label}: no report.json under ${RESULTS_DIR} for ${name}"
    echo "${label}|${name}|SKIP_NO_JSON|rc=0|" >>"${PHASE_TSV}"
    return 0
  fi
  yaml="$(yaml_for_name "${name}")"
  if [[ ! -f "${yaml}" ]]; then
    log "FAIL regen ${label}: missing yaml ${yaml}"
    echo "${label}|${name}|MISSING_YAML|rc=1|" >>"${PHASE_TSV}"
    return 1
  fi

  eid="$(python3 -c 'import json,sys; print(json.load(open(sys.argv[1])).get("experiment_id") or "")' "${json}")"
  if [[ -z "${eid}" ]]; then
    eid="${name}-regen-$(date +%Y%m%d%H%M%S)"
  fi
  out_dir="${REPORTS_DIR}/${eid}"

  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN regen ${label}: ${json} → ${out_dir}/report.md"
    echo "${label}|${name}|DRY|rc=0|${out_dir}" >>"${PHASE_TSV}"
    return 0
  fi

  mkdir -p "${out_dir}"
  # Reuse leftover host_metrics from a prior sibling report dir (same experiment name).
  hm_src=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${name}-"*; do
    if [[ -d "${d}/host_metrics" ]]; then
      hm_src="${d}/host_metrics"
    fi
  done
  shopt -u nullglob
  if [[ -n "${hm_src}" && ! -d "${out_dir}/host_metrics" ]]; then
    cp -a "${hm_src}" "${out_dir}/host_metrics" 2>/dev/null || true
  fi

  log "regen ${label}: json=${json}"
  log "regen ${label}: out=${out_dir}"
  local ui_args=()
  if ui_alive; then
    ui_args+=(--ui-url "${UI_URL}")
  fi
  set +e
  python3 "${HA_REPORT}" \
    --from-json "${json}" \
    --experiment-yaml "${yaml}" \
    "${ui_args[@]}" \
    -o "${out_dir}/report.md"
  local rc=$?
  set -e
  if [[ ${rc} -ne 0 || ! -f "${out_dir}/report.md" ]]; then
    log "FAIL regen ${label} rc=${rc}"
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"${PHASE_TSV}"
    return 1
  fi
  # Keep a copy of the source json for audit.
  cp -f "${json}" "${out_dir}/report.json" 2>/dev/null || true
  echo "${label}|${name}|OK|rc=0|${out_dir}" >>"${PHASE_TSV}"
  log "OK regen ${label}"
  return 0
}

require_runtime() {
  if [[ ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
    log "ERROR: missing ${RUN_DIR}/runExperiment.sh"
    log "HINT: on this host run:  cd ${ROOT} && ./scripts/check-java.sh && JAVA_HOME=\$(./scripts/check-java.sh --print | xargs dirname | xargs dirname) mvn -DskipTests package"
    log "HINT: or set RUN_DIR=/path/to/target/run if runtime lives elsewhere"
    return 1
  fi
  if [[ ! -f "${RUN_DIR}/../habench.jar" && ! -f "${RUN_DIR}/../HABenchmarkSQL.jar" ]]; then
    log "ERROR: missing habench jar next to ${RUN_DIR} (../habench.jar or ../HABenchmarkSQL.jar)"
    log "HINT: mvn -DskipTests package  (needs Java 11+)"
    return 1
  fi
  return 0
}

run_experiment_one() {
  local label="$1" name="$2"
  local yaml marker report rc=0
  yaml="$(yaml_for_name "${name}")"
  [[ -f "${yaml}" ]] || { log "FAIL ${label}: missing ${yaml}"; return 1; }
  require_runtime || return 1
  marker="${BATCH_DIR}/.marker-${name}"
  log "==== BEGIN ${label} (${name}) ===="
  touch "${marker}"
  sleep 1
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: runExperiment ${yaml}"
    echo "${label}|${name}|DRY|rc=0|" >>"${PHASE_TSV}"
    return 0
  fi
  set +e
  ( cd "${RUN_DIR}" && ./runExperiment.sh "${yaml}" )
  rc=$?
  set -e
  if [[ ${rc} -ne 0 ]]; then
    log "FAIL ${label} exit=${rc}"
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"${PHASE_TSV}"
    return "${rc}"
  fi
  if report="$(find_report_dir_after "${name}" "${marker}")"; then
    log "report: ${report}"
    echo "${label}|${name}|OK|rc=0|${report}" >>"${PHASE_TSV}"
    return 0
  fi
  log "WARN ${label}: no report.md under ${REPORTS_DIR}/${name}-*"
  echo "${label}|${name}|OK_NO_REPORT|rc=0|" >>"${PHASE_TSV}"
  return 1
}

collect_suite_reports() {
  # Append latest report.md dirs for labels|names into PHASE_TSV (status OK/MISSING).
  local entry label name report
  for entry in "$@"; do
    IFS='|' read -r label name <<<"${entry}"
    # Already recorded in this phase (OK / DRY / FAIL)?
    if grep -qE "^${label}\|${name}\|(OK|DRY|FAIL|OK_NO_REPORT)\|" "${PHASE_TSV}" 2>/dev/null; then
      continue
    fi
    if report="$(latest_report_dir "${name}")"; then
      log "reuse existing ${label}: ${report}"
      echo "${label}|${name}|OK|rc=0|${report}" >>"${PHASE_TSV}"
    else
      log "MISSING ${label} (${name})"
      echo "${label}|${name}|MISSING|rc=0|" >>"${PHASE_TSV}"
    fi
  done
}

run_job_list() {
  # Args: suite_tag then label|name entries (full compare set)...
  local suite_tag="$1"
  shift
  local all_jobs=("$@")
  local run_jobs=()
  local regen_peers=()
  local entry label name fails=0 rc

  PHASE_TSV="${BATCH_DIR}/phase-${suite_tag}.tsv"
  : >"${PHASE_TSV}"

  case "${suite_tag}" in
    tpcc-a2-gap)
      run_jobs=(
        "CockroachDB|tpcc-cockroachdb-wh10-stress-1h"
        "Yugabyte|tpcc-yugabyte-wh10-stress-1h"
      )
      regen_peers=(
        "PostgreSQL|tpcc-postgresql-wh10-stress-1h"
        "MySQL|tpcc-mysql-wh10-stress-1h"
        "TiDB|tpcc-tidb-wh10-stress-1h"
        "KaiwuDB|tpcc-kaiwudb-wh10-stress-1h"
        "OceanBase|tpcc-oceanbase-wh10-stress-1h"
      )
      ;;
    is80s20-gap)
      run_jobs=(
        "KaiwuDB|sysbench-kaiwudb-stress-is80s20-128-2h"
        "OceanBase|sysbench-oceanbase-stress-is80s20-128-2h"
        "CockroachDB|sysbench-cockroachdb-stress-is80s20-128-2h"
        "Yugabyte|sysbench-yugabyte-stress-is80s20-128-2h"
      )
      regen_peers=(
        "PostgreSQL|sysbench-postgresql-stress-is80s20-128-2h"
        "MySQL|sysbench-mysql-stress-is80s20-128-2h"
        "TiDB|sysbench-tidb-stress-is80s20-128-2h"
      )
      ;;
    *)
      run_jobs=("${all_jobs[@]}")
      ;;
  esac

  # Offline-regen peers that already have report.json so compare can include them.
  if [[ "${#regen_peers[@]}" -gt 0 ]]; then
    log "regen peer reports for ${suite_tag} (${#regen_peers[@]} dbs)..."
    ensure_ui || true
    for entry in "${regen_peers[@]}"; do
      IFS='|' read -r label name <<<"${entry}"
      if latest_report_dir "${name}" >/dev/null 2>&1; then
        log "peer ${label}: report.md already present, skip regen"
        report="$(latest_report_dir "${name}")"
        echo "${label}|${name}|OK|rc=0|${report}" >>"${PHASE_TSV}"
        continue
      fi
      set +e
      regen_one "${label}" "${name}"
      set -e
    done
  fi

  ensure_ui
  for entry in "${run_jobs[@]}"; do
    IFS='|' read -r label name <<<"${entry}"
    set +e
    run_experiment_one "${label}" "${name}"
    rc=$?
    set -e
    if [[ ${rc} -ne 0 ]]; then
      fails=$((fails + 1))
      if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
        log "fail-fast after ${label}"
        break
      fi
    fi
  done

  # Pull any remaining peers into the compare set.
  collect_suite_reports "${all_jobs[@]}"
  build_compare_from_tsv "${suite_tag}" "${PHASE_TSV}" || true
  return "${fails}"
}

phase_preflight() {
  log "==== phase preflight ===="
  require_runtime || return 1
  if [[ ! -f "${HA_REPORT}" || ! -f "${COMPARE_SCRIPT}" ]]; then
    log "ERROR: ha-report scripts missing"
    return 1
  fi
  if [[ -x "${ROOT}/scripts/sync-ha-report.sh" ]]; then
    bash "${ROOT}/scripts/sync-ha-report.sh" || true
  fi
  if [[ "${DO_HEALTH}" -eq 1 && -x "${HEALTH_SCRIPT}" ]]; then
    if [[ "${DRY_RUN}" -eq 1 ]]; then
      log "DRY-RUN: would run check-7db-lab.sh --process --cluster"
    else
      log "running 7-DB health check..."
      bash "${HEALTH_SCRIPT}" --process --cluster || {
        log "ERROR: lab DB health failed"
        return 1
      }
    fi
  else
    log "skip health check"
  fi
  # Validate YAMLs used later
  local need=(
    sysbench-postgresql-stress-128-30m
    sysbench-postgresql-stress-32-2h
    sysbench-postgresql-stress-32-1h
    sysbench-postgresql-stress-64-1h
    sysbench-kaiwudb-stress-is80s20-128-2h
    tpcc-cockroachdb-wh10-stress-1h
    tpcc-yugabyte-wh10-stress-1h
    tpcc-postgresql-wh50-stress-1h
    tpcc-postgresql-wh100-stress-1h
  )
  local n y
  for n in "${need[@]}"; do
    y="$(yaml_for_name "${n}")"
    [[ -f "${y}" ]] || { log "ERROR: missing ${y}"; return 1; }
  done
  log "preflight OK"
  return 0
}

phase_regen_suite() {
  local suite_tag="$1"
  shift
  local jobs=("$@")
  local entry label name fails=0 rc
  PHASE_TSV="${BATCH_DIR}/phase-${suite_tag}.tsv"
  : >"${PHASE_TSV}"
  log "==== phase ${suite_tag} (regen from ${RESULTS_DIR}) ===="
  # Best-effort UI for live metrics charts.
  ensure_ui || true
  for entry in "${jobs[@]}"; do
    IFS='|' read -r label name <<<"${entry}"
    set +e
    regen_one "${label}" "${name}"
    rc=$?
    set -e
    if [[ ${rc} -ne 0 ]]; then
      fails=$((fails + 1))
      if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
        break
      fi
    fi
  done
  build_compare_from_tsv "${suite_tag}" "${PHASE_TSV}" || true
  return "${fails}"
}

phase_delegate_7db() {
  # Call an existing 7db runner (full suite).
  local suite_tag="$1" script="$2"
  shift 2
  local extra=("$@")
  log "==== phase ${suite_tag} via $(basename "${script}") ===="
  if [[ ! -x "${script}" ]]; then
    log "ERROR: missing ${script}"
    return 1
  fi
  local args=()
  [[ "${DRY_RUN}" -eq 1 ]] && args+=(--dry-run)
  [[ "${START_UI}" != "1" ]] && args+=(--no-ui)
  [[ "${CONTINUE_ON_ERROR}" != "1" ]] && args+=(--fail-fast)
  args+=("${extra[@]}")
  export COMPARE_SCRIPT
  set +e
  bash "${script}" "${args[@]}"
  local rc=$?
  set -e
  return "${rc}"
}

phase_a3() {
  log "==== phase a3 (formal wh50+wh100) ===="
  local script="${ROOT}/scripts/lab/run-a-suite.sh"
  local args=(--suite a3)
  [[ "${DRY_RUN}" -eq 1 ]] && args+=(--dry-run)
  [[ "${START_UI}" != "1" ]] && args+=(--no-ui)
  [[ "${CONTINUE_ON_ERROR}" != "1" ]] && args+=(--fail-fast)
  set +e
  bash "${script}" "${args[@]}"
  local rc=$?
  set -e
  return "${rc}"
}

SYS_7=(
  "PostgreSQL|sysbench-postgresql-stress-PLACEHOLDER"
  "MySQL|sysbench-mysql-stress-PLACEHOLDER"
  "TiDB|sysbench-tidb-stress-PLACEHOLDER"
  "KaiwuDB|sysbench-kaiwudb-stress-PLACEHOLDER"
  "OceanBase|sysbench-oceanbase-stress-PLACEHOLDER"
  "CockroachDB|sysbench-cockroachdb-stress-PLACEHOLDER"
  "Yugabyte|sysbench-yugabyte-stress-PLACEHOLDER"
)

expand_sys_jobs() {
  local suffix="$1" entry label _old name
  for entry in "${SYS_7[@]}"; do
    IFS='|' read -r label _old <<<"${entry}"
    case "${label}" in
      PostgreSQL) name="sysbench-postgresql-stress-${suffix}" ;;
      MySQL) name="sysbench-mysql-stress-${suffix}" ;;
      TiDB) name="sysbench-tidb-stress-${suffix}" ;;
      KaiwuDB) name="sysbench-kaiwudb-stress-${suffix}" ;;
      OceanBase) name="sysbench-oceanbase-stress-${suffix}" ;;
      CockroachDB) name="sysbench-cockroachdb-stress-${suffix}" ;;
      Yugabyte) name="sysbench-yugabyte-stress-${suffix}" ;;
      *) log "ERROR: unknown label ${label}"; return 1 ;;
    esac
    printf '%s|%s\n' "${label}" "${name}"
  done
}

TPCC_A2_ALL=(
  "PostgreSQL|tpcc-postgresql-wh10-stress-1h"
  "MySQL|tpcc-mysql-wh10-stress-1h"
  "TiDB|tpcc-tidb-wh10-stress-1h"
  "KaiwuDB|tpcc-kaiwudb-wh10-stress-1h"
  "OceanBase|tpcc-oceanbase-wh10-stress-1h"
  "CockroachDB|tpcc-cockroachdb-wh10-stress-1h"
  "Yugabyte|tpcc-yugabyte-wh10-stress-1h"
)

IS80_ALL=(
  "PostgreSQL|sysbench-postgresql-stress-is80s20-128-2h"
  "MySQL|sysbench-mysql-stress-is80s20-128-2h"
  "TiDB|sysbench-tidb-stress-is80s20-128-2h"
  "KaiwuDB|sysbench-kaiwudb-stress-is80s20-128-2h"
  "OceanBase|sysbench-oceanbase-stress-is80s20-128-2h"
  "CockroachDB|sysbench-cockroachdb-stress-is80s20-128-2h"
  "Yugabyte|sysbench-yugabyte-stress-is80s20-128-2h"
)

select_phases() {
  local p phases=() started=0
  if [[ -n "${ONLY_PHASES}" ]]; then
    IFS=',' read -r -a phases <<<"${ONLY_PHASES}"
    printf '%s\n' "${phases[@]}"
    return 0
  fi
  for p in "${PHASES_DEFAULT[@]}"; do
    if [[ "${REGEN_ONLY}" -eq 1 ]]; then
      case "${p}" in
        preflight|regen-128-30m|regen-32-2h) ;;
        *) continue ;;
      esac
    fi
    if [[ "${SKIP_REGEN}" -eq 1 ]]; then
      case "${p}" in
        regen-128-30m|regen-32-2h) continue ;;
      esac
    fi
    if [[ -n "${FROM_PHASE}" ]]; then
      if [[ "${started}" -eq 0 ]]; then
        if [[ "${p}" == "${FROM_PHASE}" ]]; then
          started=1
        else
          continue
        fi
      fi
    fi
    phases+=("${p}")
  done
  printf '%s\n' "${phases[@]}"
}

run_phase() {
  local phase="$1"
  local rc=0
  local mapfile_jobs=()

  case "${phase}" in
    preflight)
      phase_preflight
      rc=$?
      ;;
    regen-128-30m)
      mapfile -t mapfile_jobs < <(expand_sys_jobs "128-30m")
      phase_regen_suite "sysbench-stress-128-30m-7db" "${mapfile_jobs[@]}"
      rc=$?
      ;;
    regen-32-2h)
      mapfile -t mapfile_jobs < <(expand_sys_jobs "32-2h")
      phase_regen_suite "sysbench-stress-32-2h-7db" "${mapfile_jobs[@]}"
      rc=$?
      ;;
    tpcc-a2-gap)
      run_job_list "tpcc-a2-gap" "${TPCC_A2_ALL[@]}"
      rc=$?
      ;;
    sysbench-32-1h)
      phase_delegate_7db "sysbench-32-1h" \
        "${ROOT}/scripts/lab/run-7db-sysbench-stress-1h.sh"
      rc=$?
      ;;
    sysbench-64-1h)
      phase_delegate_7db "sysbench-64-1h" \
        "${ROOT}/scripts/lab/run-7db-sysbench-stress-64-1h.sh"
      rc=$?
      ;;
    is80s20-gap)
      run_job_list "is80s20-gap" "${IS80_ALL[@]}"
      rc=$?
      ;;
    a3)
      phase_a3
      rc=$?
      ;;
    *)
      log "ERROR: unknown phase '${phase}'"
      rc=2
      ;;
  esac

  if [[ ${rc} -eq 0 ]]; then
    echo "${phase}|OK|rc=0" >>"${RESULTS_TSV}"
  else
    echo "${phase}|FAIL|rc=${rc}" >>"${RESULTS_TSV}"
  fi
  return "${rc}"
}

main() {
  warn_if_sandboxed
  log "matrix-gap-serial start batch=${BATCH_DIR}"
  log "dry_run=${DRY_RUN} skip_regen=${SKIP_REGEN} regen_only=${REGEN_ONLY} from=${FROM_PHASE:--} only=${ONLY_PHASES:--}"
  log "results_dir=${RESULTS_DIR}"
  log "ha_report=${HA_REPORT}"
  log "compare=${COMPARE_SCRIPT}"

  local phases=() phase fails=0 rc
  mapfile -t phases < <(select_phases)
  if [[ "${#phases[@]}" -eq 0 ]]; then
    log "ERROR: no phases selected"
    exit 2
  fi
  log "phases: ${phases[*]}"

  for phase in "${phases[@]}"; do
    log "######## PHASE ${phase} ########"
    set +e
    run_phase "${phase}"
    rc=$?
    set -e
    if [[ ${rc} -ne 0 ]]; then
      fails=$((fails + 1))
      log "phase ${phase} FAILED rc=${rc}"
      if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
        log "fail-fast: stop"
        break
      fi
    else
      log "phase ${phase} OK"
    fi
  done

  {
    echo "batch_dir=${BATCH_DIR}"
    echo "failures=${fails}"
    echo "phases_tsv=${RESULTS_TSV}"
    [[ -f "${BATCH_DIR}/compares.tsv" ]] && echo "--- compares ---" && cat "${BATCH_DIR}/compares.tsv"
  } >"${BATCH_DIR}/SUMMARY.txt"

  log "======== DONE fails=${fails} ========"
  log "summary: ${BATCH_DIR}/SUMMARY.txt"
  log "master:  ${MASTER_LOG}"
  if [[ -f "${BATCH_DIR}/compares.tsv" ]]; then
    log "compares:"
    cat "${BATCH_DIR}/compares.tsv"
  fi
  [[ "${fails}" -eq 0 ]]
}

main
