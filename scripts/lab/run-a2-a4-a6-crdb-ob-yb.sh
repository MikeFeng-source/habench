#!/usr/bin/env bash
# Retest: A2 CRDB (TPC-C wh10) → A4 CRDB/OceanBase/Yugabyte (wh100) → A6 CRDB (sysbench 64·8h).
# Assumes CRDB default isolation set to READ COMMITTED on the lab cluster.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "${ROOT}"

BATCH_ID="${BATCH_ID:-$(date +%Y%m%d-%H%M%S)}"
BATCH="${ROOT}/generated/batch/a2-a4-a6-crdb-ob-yb-${BATCH_ID}"
LOG="${BATCH}/suite.log"
RUN_DIR="${ROOT}/target/run"
REPORTS="${ROOT}/generated/reports"

mkdir -p "${BATCH}"
stamp() { date "+%Y-%m-%d %H:%M:%S %z"; }
log() { printf "[%s] %s\n" "$(stamp)" "$*" | tee -a "${LOG}"; }

export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
export HABENCH_UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
export CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
trap "" PIPE
set +o pipefail

JOBS=(
  "A2-CockroachDB|tpcc-cockroachdb-wh10-stress-1h|generated/compare/tpcc/tpcc-cockroachdb-wh10-stress-1h.yaml"
  "A4-CockroachDB|tpcc-cockroachdb-wh100-stress-1h|generated/compare/tpcc/tpcc-cockroachdb-wh100-stress-1h.yaml"
  "A4-OceanBase|tpcc-oceanbase-wh100-stress-1h|generated/compare/tpcc/tpcc-oceanbase-wh100-stress-1h.yaml"
  "A4-Yugabyte|tpcc-yugabyte-wh100-stress-1h|generated/compare/tpcc/tpcc-yugabyte-wh100-stress-1h.yaml"
  "A6-CockroachDB|sysbench-cockroachdb-stress-64-8h|generated/compare/sysbench-stress/sysbench-cockroachdb-stress-64-8h.yaml"
)

fails=0
: >"${BATCH}/results.tsv"
log "A2→A4(CRDB/OB/YB)→A6 start batch=${BATCH}"

for entry in "${JOBS[@]}"; do
  IFS="|" read -r label name yaml <<<"${entry}"
  yaml_abs="${ROOT}/${yaml}"
  marker="${BATCH}/.marker-${name}"
  touch "${marker}"
  sleep 1
  log "==== BEGIN ${label} (${name}) ===="
  log "yaml=${yaml_abs}"
  if [[ ! -f "${yaml_abs}" ]]; then
    log "ERROR: missing ${yaml_abs}"
    echo "${label}|${name}|FAIL|rc=2|" >>"${BATCH}/results.tsv"
    fails=$((fails + 1))
    continue
  fi
  set +e
  ( cd "${RUN_DIR}" && ./runExperiment.sh "${yaml_abs}" ) >>"${LOG}" 2>&1
  rc=$?
  set -e
  if [[ ${rc} -ne 0 ]]; then
    log "ERROR: ${label} exit=${rc}"
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"${BATCH}/results.tsv"
    fails=$((fails + 1))
    log "continue after ${label} (fails=${fails})"
    continue
  fi
  report="$(find "${REPORTS}" -maxdepth 1 -type d -name "${name}-*" -newer "${marker}" 2>/dev/null | sort | tail -1 || true)"
  [[ -z "${report}" ]] && report="$(ls -dt "${REPORTS}/${name}-"* 2>/dev/null | head -1 || true)"
  if [[ -n "${report}" && -f "${report}/report.md" ]]; then
    log "report: ${report}"
    echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH}/results.tsv"
  else
    log "WARN: no report for ${label}"
    echo "${label}|${name}|OK_NO_REPORT|rc=0|" >>"${BATCH}/results.tsv"
    fails=$((fails + 1))
  fi
  log "==== END ${label} ===="
done

{
  echo "suite=a2-a4-a6-crdb-ob-yb"
  echo "batch_dir=${BATCH}"
  echo "failures=${fails}"
} >"${BATCH}/SUMMARY.txt"
log "done fails=${fails} summary=${BATCH}/SUMMARY.txt"
exit "${fails}"
