#!/usr/bin/env bash
# Re-run TiDB TPC-C 10-warehouse / 1h stress (no HA), same profile as the 7-DB suite.
#
# Usage:
#   ./scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh
#   ./scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh --force-reload   # drop+reload schema/indexes then run
#   ./scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh --drop-only      # kill load + drop tables, exit
#   ./scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh --dry-run
#   ./scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh --no-ui
#   nohup ./scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh --force-reload \
#     >generated/batch/tidb-retest.log 2>&1 &
#
# Profile:
#   generated/compare/tpcc/tpcc-tidb-wh10-stress-1h.yaml
#   generated/compare/tpcc/props.tidb.wh10.stress  (warehouses=10, sutThreads=40)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
PROFILE_DIR="${PROFILE_DIR:-${ROOT}/generated/compare/tpcc}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
NAME="tpcc-tidb-wh10-stress-1h"
LABEL="TiDB"
YAML="${PROFILE_DIR}/${NAME}.yaml"
PROPS="${PROFILE_DIR}/props.tidb.wh10.stress"
DRY_RUN=0
FORCE_RELOAD=0
DROP_ONLY=0
TIDB_HOST="${TIDB_HOST:-10.110.105.75}"
TIDB_PORT="${TIDB_PORT:-4000}"
TIDB_USER="${TIDB_USER:-root}"
TIDB_PASS="${TIDB_PASS:-}"
TIDB_DB="${TIDB_DB:-test}"

usage() {
  sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --dry-run) DRY_RUN=1; shift ;;
    --no-ui) START_UI=0; shift ;;
    --force-reload|--recreate) FORCE_RELOAD=1; shift ;;
    --drop-only) DROP_ONLY=1; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

BATCH_ID="$(date +%Y%m%d-%H%M%S)"
BATCH_DIR="${ROOT}/generated/batch/tpcc-tidb-retest-${BATCH_ID}"
mkdir -p "${BATCH_DIR}"
LOG_FILE="${BATCH_DIR}/retest.log"
exec > >(tee -a "${LOG_FILE}") 2>&1

log "TiDB TPC-C retest start id=${BATCH_ID}"
log "yaml=${YAML}"
log "force_reload=${FORCE_RELOAD} drop_only=${DROP_ONLY}"
log "ui=${UI_URL} start_ui=${START_UI}"
log "log=${LOG_FILE}"

if [[ ! -f "${YAML}" ]]; then
  echo "ERROR: missing profile ${YAML}" >&2
  exit 1
fi
if [[ ! -f "${PROPS}" ]]; then
  echo "ERROR: missing props ${PROPS}" >&2
  exit 1
fi
if [[ ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
  echo "ERROR: missing ${RUN_DIR}/runExperiment.sh — run: mvn -DskipTests package" >&2
  exit 1
fi
if [[ ! -f "${RUN_DIR}/../habench.jar" ]]; then
  echo "ERROR: missing habench.jar — run: mvn -DskipTests package" >&2
  exit 1
fi

mysql_tidb() {
  local pass_args=()
  if [[ -n "${TIDB_PASS}" ]]; then
    pass_args=(-p"${TIDB_PASS}")
  fi
  mysql -h "${TIDB_HOST}" -P "${TIDB_PORT}" -u"${TIDB_USER}" "${pass_args[@]}" \
    --connect-timeout=5 "${TIDB_DB}" "$@"
}

kill_tidb_experiment() {
  log "stopping any running TiDB TPC-C experiment..."
  local pids
  pids="$(pgrep -f "Habench --experiment .*${NAME}" 2>/dev/null || true)"
  if [[ -n "${pids}" ]]; then
    log "kill experiment java: ${pids}"
    # shellcheck disable=SC2086
    kill ${pids} 2>/dev/null || true
    sleep 2
    # shellcheck disable=SC2086
    kill -9 ${pids} 2>/dev/null || true
  fi
  pids="$(pgrep -f "runExperiment.sh .*${NAME}" 2>/dev/null || true)"
  if [[ -n "${pids}" ]]; then
    log "kill runExperiment: ${pids}"
    # shellcheck disable=SC2086
    kill ${pids} 2>/dev/null || true
  fi
  # Older retest wrappers (keep UI servers)
  pids="$(pgrep -f "scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh" 2>/dev/null || true)"
  local self="$$"
  local p
  for p in ${pids}; do
    if [[ "${p}" != "${self}" && "${p}" != "$PPID" ]]; then
      # skip our process tree roots carefully: only kill older batches
      if [[ "${p}" -lt "${self}" ]]; then
        log "kill older retest script pid=${p}"
        kill "${p}" 2>/dev/null || true
      fi
    fi
  done
  sleep 2
}

drop_tidb_tpcc() {
  log "dropping TiDB TPC-C tables on ${TIDB_HOST}:${TIDB_PORT}/${TIDB_DB}..."
  mysql_tidb -e "
DROP TABLE IF EXISTS bmsql_config;
DROP TABLE IF EXISTS bmsql_new_order;
DROP TABLE IF EXISTS bmsql_order_line;
DROP TABLE IF EXISTS bmsql_oorder;
DROP TABLE IF EXISTS bmsql_history;
DROP TABLE IF EXISTS bmsql_customer;
DROP TABLE IF EXISTS bmsql_stock;
DROP TABLE IF EXISTS bmsql_item;
DROP TABLE IF EXISTS bmsql_district;
DROP TABLE IF EXISTS bmsql_warehouse;
"
  local left
  left="$(mysql_tidb -N -e "SHOW TABLES LIKE 'bmsql_%';" 2>/dev/null || true)"
  if [[ -n "${left}" ]]; then
    echo "ERROR: tables still present after drop:" >&2
    echo "${left}" >&2
    exit 1
  fi
  log "TiDB TPC-C tables dropped"
}

write_force_yaml() {
  local out="$1"
  # Force recreateSchema=true regardless of base YAML value
  if command -v python3 >/dev/null 2>&1; then
    python3 - "${YAML}" "${out}" <<'PY'
import sys
from pathlib import Path
src, dst = Path(sys.argv[1]), Path(sys.argv[2])
text = src.read_text(encoding="utf-8")
if "recreateSchema:" in text:
    import re
    text = re.sub(r"(recreateSchema:\s*)(true|false)", r"\1true", text, count=1)
else:
    text = text.replace(
        "prepareSchema: true",
        "prepareSchema: true\n    recreateSchema: true",
        1,
    )
dst.write_text(text, encoding="utf-8")
PY
  else
    sed 's/recreateSchema:[[:space:]]*false/recreateSchema: true/' "${YAML}" >"${out}"
    if ! grep -q 'recreateSchema:' "${out}"; then
      sed 's/prepareSchema: true/prepareSchema: true\n    recreateSchema: true/' \
        "${YAML}" >"${out}"
    fi
  fi
  log "wrote force yaml: ${out}"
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
  local marker="$1"
  local d newest=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${NAME}-"*; do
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

if [[ "${FORCE_RELOAD}" -eq 1 || "${DROP_ONLY}" -eq 1 ]]; then
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would kill experiment + drop TiDB TPC-C tables"
  else
    kill_tidb_experiment
    drop_tidb_tpcc
  fi
fi

if [[ "${DROP_ONLY}" -eq 1 ]]; then
  log "drop-only done"
  exit 0
fi

ensure_ui

RUN_YAML="${YAML}"
if [[ "${FORCE_RELOAD}" -eq 1 ]]; then
  RUN_YAML="${BATCH_DIR}/${NAME}-recreate.yaml"
  write_force_yaml "${RUN_YAML}"
fi

MARKER="${BATCH_DIR}/.marker-${NAME}"
touch "${MARKER}"
sleep 1

log "==== BEGIN ${LABEL} (${NAME}) ===="
if [[ "${DRY_RUN}" -eq 1 ]]; then
  log "DRY-RUN: would run ${RUN_YAML}"
  exit 0
fi

set +e
(
  cd "${RUN_DIR}"
  ./runExperiment.sh "${RUN_YAML}"
)
rc=$?
set -e

if [[ "${rc}" -ne 0 ]]; then
  log "ERROR: ${LABEL} experiment exit=${rc}"
  echo "${LABEL}|${NAME}|FAIL|rc=${rc}|" >"${BATCH_DIR}/results.tsv"
  exit "${rc}"
fi

REPORT=""
if REPORT="$(find_report_dir "${MARKER}")"; then
  log "report: ${REPORT}"
  echo "${REPORT}" >"${BATCH_DIR}/report-dir.txt"
  echo "${LABEL}|${NAME}|OK|rc=0|${REPORT}" >"${BATCH_DIR}/results.tsv"
else
  log "WARN: finished but report.md not found under ${REPORTS_DIR}/${NAME}-*"
  echo "${LABEL}|${NAME}|OK_NO_REPORT|rc=0|" >"${BATCH_DIR}/results.tsv"
  exit 1
fi

log "==== END ${LABEL} ===="
log "done. report=${REPORT}"
log "open: ${REPORT}/report.html"
exit 0
