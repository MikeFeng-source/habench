#!/usr/bin/env bash
# Run TSBS formal scenarios (1-4) for kaiwudb/tdengine/iotdb/influxdb.
#
# Usage:
#   ./scripts/lab/run-tsbs-scenarios.sh --scenario 1 --db kaiwudb
#   ./scripts/lab/run-tsbs-scenarios.sh --scenario 2 --mode read --db tdengine
#   ./scripts/lab/generate_tsbs_scenarios.py   # refresh YAML under generated/compare/tsbs-scenarios/
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
PROFILE_DIR="${PROFILE_DIR:-${ROOT}/generated/compare/tsbs-scenarios}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
SCENARIO=""
MODE="write"
ONLY_DB=""

usage() {
  sed -n '2,8p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --scenario) SCENARIO="${2:-}"; shift 2 ;;
    --mode) MODE="${2:-}"; shift 2 ;;
    --db) ONLY_DB="${2:-}"; shift 2 ;;
    *) echo "Unknown arg: $1" >&2; exit 2 ;;
  esac
done

[[ -n "${SCENARIO}" ]] || { echo "ERROR: --scenario 1|2|3|4 required" >&2; exit 2; }
[[ "${MODE}" == "write" || "${MODE}" == "read" ]] || { echo "ERROR: --mode write|read" >&2; exit 2; }

if [[ ! -d "${PROFILE_DIR}" || -z "$(ls -A "${PROFILE_DIR}"/*.yaml 2>/dev/null || true)" ]]; then
  python3 "${ROOT}/scripts/lab/generate_tsbs_scenarios.py"
fi

run_one() {
  local db="$1"
  local yaml="${PROFILE_DIR}/tsbs-${db}-scenario-${SCENARIO}-${MODE}.yaml"
  [[ -f "${yaml}" ]] || { echo "ERROR: missing ${yaml}" >&2; exit 1; }
  echo "==== TSBS scenario ${SCENARIO} ${MODE} ${db} ===="
  case "${HAB_ISOLATE_DB:-1}" in
    0|false|FALSE|no|NO) ;;
    *)
      bash "${ROOT}/scripts/lab/isolate-round-db.sh" --db "${db}"
      ;;
  esac
  ( cd "${RUN_DIR}" && ./runExperiment.sh "${yaml}" )
}

DBS=(kaiwudb tdengine iotdb influxdb)
for db in "${DBS[@]}"; do
  if [[ -n "${ONLY_DB}" && "${ONLY_DB,,}" != "${db}" ]]; then
    continue
  fi
  run_one "${db}"
done
