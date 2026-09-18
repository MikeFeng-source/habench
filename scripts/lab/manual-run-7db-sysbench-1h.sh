#!/usr/bin/env bash
# 手动串行跑 7 库 sysbench 不限速 1h，结束后生成对比报告。
#
# 务必在「系统终端 / SSH」里执行，不要用 Cursor Agent 沙箱代跑
# （沙箱网络进不了 10.110.105.x，会导致全部 preflight 连库失败）。
#
# 用法：
#   cd /home/blackhole/project/go/src/github.com/benchmark
#   ./scripts/lab/manual-run-7db-sysbench-1h.sh
#
# 常用选项：
#   ./scripts/lab/manual-run-7db-sysbench-1h.sh --check-only   # 只做连库预检
#   ./scripts/lab/manual-run-7db-sysbench-1h.sh --dry-run
#   ./scripts/lab/manual-run-7db-sysbench-1h.sh --from MySQL   # 从指定库开始（跳过前面）
#   ./scripts/lab/manual-run-7db-sysbench-1h.sh --only PostgreSQL,KaiwuDB
#   ./scripts/lab/manual-run-7db-sysbench-1h.sh --no-ui
#   ./scripts/lab/manual-run-7db-sysbench-1h.sh --fail-fast
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
PROFILE_DIR="${PROFILE_DIR:-${ROOT}/generated/compare/sysbench-stress}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
COMPARE_SCRIPT="${COMPARE_SCRIPT:-${ROOT}/.cursor/skills/habench-ha-report/scripts/generate_compare_report.py}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
DRY_RUN=0
CHECK_ONLY=0
NO_COMPARE=0
FROM_LABEL=""
ONLY_LABELS=""

# label|yaml-basename|tcp-check host:port[,host:port...]
JOBS=(
  "PostgreSQL|sysbench-postgresql-stress-32-1h|10.110.105.75:5432"
  "MySQL|sysbench-mysql-stress-32-1h|10.110.105.75:3306"
  "TiDB|sysbench-tidb-stress-32-1h|10.110.105.75:4000,10.110.105.76:4000,10.110.105.77:4000"
  "KaiwuDB|sysbench-kaiwudb-stress-32-1h|10.110.105.75:26267,10.110.105.76:26268,10.110.105.77:26269"
  "OceanBase|sysbench-oceanbase-stress-32-1h|10.110.105.75:2881,10.110.105.76:2881,10.110.105.77:2881"
  "CockroachDB|sysbench-cockroachdb-stress-32-1h|10.110.105.75:26367,10.110.105.76:26368,10.110.105.77:26369"
  "Yugabyte|sysbench-yugabyte-stress-32-1h|10.110.105.75:5433,10.110.105.76:5433,10.110.105.77:5433"
)

usage() {
  sed -n '2,20p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --dry-run) DRY_RUN=1; shift ;;
    --check-only) CHECK_ONLY=1; shift ;;
    --no-ui) START_UI=0; shift ;;
    --no-compare) NO_COMPARE=1; shift ;;
    --fail-fast) CONTINUE_ON_ERROR=0; shift ;;
    --from)
      FROM_LABEL="${2:-}"
      [[ -n "${FROM_LABEL}" ]] || { echo "ERROR: --from needs a label" >&2; exit 2; }
      shift 2
      ;;
    --only)
      ONLY_LABELS="${2:-}"
      [[ -n "${ONLY_LABELS}" ]] || { echo "ERROR: --only needs labels" >&2; exit 2; }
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

warn_if_sandboxed() {
  # Cursor agent sandbox uses a private netns; lab 10.110.105.x is unreachable there.
  if [[ -r /proc/1/ns/net && -r /proc/self/ns/net ]]; then
    local host_ns self_ns
    host_ns="$(readlink /proc/1/ns/net 2>/dev/null || true)"
    self_ns="$(readlink /proc/self/ns/net 2>/dev/null || true)"
    if [[ -n "${host_ns}" && -n "${self_ns}" && "${host_ns}" != "${self_ns}" ]]; then
      log "WARN: 当前进程不在宿主机网络命名空间（可能是 Cursor 沙箱）"
      log "WARN: 请到系统终端执行: ${ROOT}/scripts/lab/manual-run-7db-sysbench-1h.sh"
      return 1
    fi
  fi
  return 0
}

tcp_open() {
  local host="$1" port="$2"
  timeout 2 bash -c "echo >/dev/tcp/${host}/${port}" 2>/dev/null
}

label_wanted() {
  local label="$1"
  if [[ -n "${ONLY_LABELS}" ]]; then
    local IFS=','
    local x
    for x in ${ONLY_LABELS}; do
      [[ "${x}" == "${label}" ]] && return 0
    done
    return 1
  fi
  return 0
}

preflight_ports() {
  local entry label name endpoints ep host port bad=0
  log "连库预检（TCP）…"
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name endpoints <<<"${entry}"
    if ! label_wanted "${label}"; then
      continue
    fi
    IFS=',' read -r -a eps <<<"${endpoints}"
    for ep in "${eps[@]}"; do
      host="${ep%%:*}"
      port="${ep##*:}"
      if tcp_open "${host}" "${port}"; then
        log "  OK   ${label} ${host}:${port}"
      else
        log "  FAIL ${label} ${host}:${port}"
        bad=$((bad + 1))
      fi
    done
  done
  if [[ "${bad}" -gt 0 ]]; then
    log "ERROR: ${bad} 个端点不可达，请先恢复数据库/网络后再跑"
    return 1
  fi
  log "预检通过"
  return 0
}

# Selection: --only filters; --from skips until label then runs the rest.
SKIP_UNTIL_DONE=1
if [[ -z "${FROM_LABEL}" ]]; then
  SKIP_UNTIL_DONE=0
fi

should_run() {
  local label="$1"
  if [[ -n "${ONLY_LABELS}" ]]; then
    local IFS=','
    local x
    for x in ${ONLY_LABELS}; do
      [[ "${x}" == "${label}" ]] && return 0
    done
    return 1
  fi
  if [[ "${SKIP_UNTIL_DONE}" -eq 1 ]]; then
    if [[ "${label}" == "${FROM_LABEL}" ]]; then
      SKIP_UNTIL_DONE=0
      return 0
    fi
    return 1
  fi
  return 0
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

preflight_files() {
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
  local entry label name endpoints yaml
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name endpoints <<<"${entry}"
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

  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would run ${yaml}"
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
    return "${rc}"
  fi

  if report="$(find_report_dir "${name}" "${marker}")"; then
    log "report: ${report}"
    echo "${report}" >>"${REPORT_LIST}"
    echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
  else
    log "WARN: ${label} finished but report.md not found under ${REPORTS_DIR}/${name}-*"
    echo "${label}|${name}|OK_NO_REPORT|rc=0|" >>"${BATCH_DIR}/results.tsv"
    return 1
  fi
  log "==== END ${label} ===="
  return 0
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
    log "WARN: fewer than 2 OK reports; skip compare"
    return 1
  fi

  local out="${REPORTS_DIR}/compare-sysbench-stress-32-1h-7db-$(date +%Y%m%d-%H%M%S)"
  local IFS_SAVE="${IFS}"
  local inputs_csv labels_csv
  IFS=','; inputs_csv="${inputs[*]}"; labels_csv="${labels[*]}"; IFS="${IFS_SAVE}"

  log "generating compare -> ${out}"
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
  warn_if_sandboxed || true
  preflight_files

  BATCH_ID="$(date +%Y%m%d-%H%M%S)"
  BATCH_DIR="${ROOT}/generated/batch/manual-sysbench-stress-32-1h-${BATCH_ID}"
  mkdir -p "${BATCH_DIR}"
  LOG_FILE="${BATCH_DIR}/batch.log"
  REPORT_LIST="${BATCH_DIR}/report-dirs.txt"
  : >"${REPORT_LIST}"
  : >"${BATCH_DIR}/results.tsv"

  exec > >(tee -a "${LOG_FILE}") 2>&1

  log "manual batch start id=${BATCH_ID}"
  log "root=${ROOT}"
  log "log=${LOG_FILE}"

  if ! preflight_ports; then
    exit 1
  fi
  if [[ "${CHECK_ONLY}" -eq 1 ]]; then
    log "check-only done"
    exit 0
  fi

  ensure_ui

  local failed=0
  local entry label name endpoints
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label name endpoints <<<"${entry}"
    if ! should_run "${label}"; then
      log "skip ${label}"
      continue
    fi
    if run_one "${label}" "${name}"; then
      :
    else
      failed=$((failed + 1))
      if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
        log "fail-fast: aborting after ${label}"
        break
      fi
      log "continue after failure (${label})"
    fi
  done

  build_compare || true
  log "batch done failures=${failed} log=${LOG_FILE}"
  if [[ -f "${BATCH_DIR}/compare-out.txt" ]]; then
    log "COMPARE_OUT=$(cat "${BATCH_DIR}/compare-out.txt")"
  fi
  if [[ "${failed}" -gt 0 ]]; then
    exit 1
  fi
}

main
