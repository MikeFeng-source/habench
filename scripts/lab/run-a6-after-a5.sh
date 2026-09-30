#!/usr/bin/env bash
# Wait until the current A5 (or a4→a5 serial) finishes, then start A6 (7×8h sysbench).
#
# Typical use on lab while A5 is already running:
#   nohup ./scripts/lab/run-a6-after-a5.sh >> generated/batch/a6-after-a5-nohup.log 2>&1 &
#
# Options:
#   --now          skip wait; start A6 immediately (dangerous if A5 still running)
#   --dry-run      pass --dry-run to A6
#   --no-ui / --fail-fast
#
# Env: HAB_SSH_PORT / CONTINUE_ON_ERROR / START_UI (same as run-a-suite)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
START_UI="${START_UI:-1}"
POLL_SEC="${POLL_SEC:-60}"
START_NOW=0
SUITE_EXTRA=()

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      sed -n '2,/^set -euo pipefail$/p' "$0" | sed '$d' | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    --now) START_NOW=1; shift ;;
    --dry-run) SUITE_EXTRA+=(--dry-run); shift ;;
    --no-ui) START_UI=0; SUITE_EXTRA+=(--no-ui); shift ;;
    --fail-fast) CONTINUE_ON_ERROR=0; SUITE_EXTRA+=(--fail-fast); shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

a5_still_running() {
  pgrep -f 'run-a-suite\.sh --suite a5' >/dev/null 2>&1 && return 0
  pgrep -f 'run-a4-a5-serial\.sh' >/dev/null 2>&1 && return 0
  pgrep -f 'sysbench-.*-stress-64-1h' >/dev/null 2>&1 && return 0
  return 1
}

mkdir -p "${ROOT}/generated/batch"
LOG="${ROOT}/generated/batch/a6-after-a5-$(date +%Y%m%d-%H%M%S).log"
# shellcheck disable=SC2094
exec > >(tee -a "${LOG}") 2>&1

log "A6-after-A5 watcher start log=${LOG} poll=${POLL_SEC}s now=${START_NOW}"

if [[ "${START_NOW}" -ne 1 ]]; then
  while a5_still_running; do
    log "waiting for A5 / a4-a5-serial to finish..."
    sleep "${POLL_SEC}"
  done
  log "A5 path clear; starting A6"
else
  log "WARN: --now: starting A6 without waiting"
fi

export CONTINUE_ON_ERROR START_UI HAB_SSH_PORT
set +e
bash "${ROOT}/scripts/lab/run-a-suite.sh" --suite a6 "${SUITE_EXTRA[@]}"
rc=$?
set -e
log "A6 finished rc=${rc}"
exit "${rc}"
