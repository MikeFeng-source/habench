#!/usr/bin/env bash
# Serial formal A4 → A5 → A6 on lab (7 DBs each where applicable).
#
# A4 — TPC-C wh100 · 1h · 7 DBs
# A5 — sysbench stress 64 threads · 1h · 7 DBs
# A6 — sysbench stress 64 threads · 8h stability · 7 DBs
#
# Wall clock (order of magnitude, exclude first-time schema load):
#   A4 ~8–20h · A5 ~8–12h · A6 ~2.5–3.5d
#
# Usage:
#   ./scripts/lab/run-a4-a5-serial.sh
#   ./scripts/lab/run-a4-a5-serial.sh --with-a6          # A4→A5→A6
#   ./scripts/lab/run-a4-a5-serial.sh --from a5
#   ./scripts/lab/run-a4-a5-serial.sh --from a6
#   ./scripts/lab/run-a4-a5-serial.sh --only a4
#   ./scripts/lab/run-a4-a5-serial.sh --dry-run
#   CONTINUE_ON_ERROR=0 ./scripts/lab/run-a4-a5-serial.sh   # fail-fast
#
# If A5 is already running, chain A6 with: ./scripts/lab/run-a6-after-a5.sh
#
# Env:
#   HAB_SSH_PORT / HABENCH_UI_URL / CONTINUE_ON_ERROR / START_UI
#   HAB_CGROUP_PROFILE  tip: A4=large-16c64g  A5/A6=medium-8c32g
#   (optional full matrix+cgroup: ./scripts/lab/run-a-matrix-all.sh --from a4)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
START_UI="${START_UI:-1}"
DRY_RUN=0
FROM_SUITE=""
ONLY_SUITE=""
WITH_A6=0

SUITE_EXTRA=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      sed -n '2,/^set -euo pipefail$/p' "$0" | sed '$d' | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    --dry-run) DRY_RUN=1; SUITE_EXTRA+=(--dry-run); shift ;;
    --no-ui) START_UI=0; SUITE_EXTRA+=(--no-ui); shift ;;
    --fail-fast) CONTINUE_ON_ERROR=0; SUITE_EXTRA+=(--fail-fast); shift ;;
    --with-a6) WITH_A6=1; shift ;;
    --from)
      FROM_SUITE="${2:-}"
      [[ -n "${FROM_SUITE}" ]] || { echo "ERROR: --from needs a4|a5|a6" >&2; exit 2; }
      shift 2
      ;;
    --only)
      ONLY_SUITE="${2:-}"
      [[ -n "${ONLY_SUITE}" ]] || { echo "ERROR: --only needs a4|a5|a6" >&2; exit 2; }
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

suites=()
if [[ -n "${ONLY_SUITE}" ]]; then
  case "${ONLY_SUITE}" in
    a4|a5|a6) suites=("${ONLY_SUITE}") ;;
    *) echo "ERROR: --only must be a4|a5|a6" >&2; exit 2 ;;
  esac
elif [[ -n "${FROM_SUITE}" ]]; then
  case "${FROM_SUITE}" in
    a4) suites=(a4 a5); [[ "${WITH_A6}" -eq 1 ]] && suites+=(a6) ;;
    a5) suites=(a5); [[ "${WITH_A6}" -eq 1 ]] && suites+=(a6) ;;
    a6) suites=(a6); WITH_A6=1 ;;
    *) echo "ERROR: --from must be a4|a5|a6" >&2; exit 2 ;;
  esac
else
  suites=(a4 a5)
  [[ "${WITH_A6}" -eq 1 ]] && suites+=(a6)
fi

mkdir -p "${ROOT}/generated/batch"
MASTER_LOG="${ROOT}/generated/batch/a4-a5-serial-$(date +%Y%m%d-%H%M%S).log"
RESULTS_TSV="${ROOT}/generated/batch/a4-a5-serial-latest.tsv"
: >"${RESULTS_TSV}"

exec > >(tee -a "${MASTER_LOG}") 2>&1

log "serial start suites=${suites[*]} dry_run=${DRY_RUN} continue_on_error=${CONTINUE_ON_ERROR} with_a6=${WITH_A6}"
log "master_log=${MASTER_LOG}"

export CONTINUE_ON_ERROR START_UI HAB_SSH_PORT
total_fails=0
for s in "${suites[@]}"; do
  log "==== suite ${s} ===="
  case "${s}" in
    a4) log "tip: HAB_CGROUP_PROFILE=large-16c64g (optional)" ;;
    a5|a6) log "tip: HAB_CGROUP_PROFILE=medium-8c32g (optional)" ;;
  esac
  set +e
  bash "${ROOT}/scripts/lab/run-a-suite.sh" --suite "${s}" "${SUITE_EXTRA[@]}"
  rc=$?
  set -e
  if [[ ${rc} -eq 0 ]]; then
    echo "${s}|OK|rc=0" >>"${RESULTS_TSV}"
    log "suite ${s} OK"
  else
    echo "${s}|FAIL|rc=${rc}" >>"${RESULTS_TSV}"
    log "suite ${s} FAIL rc=${rc}"
    total_fails=$((total_fails + rc))
    if [[ "${CONTINUE_ON_ERROR}" != "1" ]]; then
      log "fail-fast: stop after ${s}"
      break
    fi
  fi
done

log "serial done total_fails=${total_fails} results=${RESULTS_TSV}"
exit "${total_fails}"
