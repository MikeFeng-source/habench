#!/usr/bin/env bash
# Phase 3 evidence debt: A2 (TPC-C wh10 · 7 DB) → A3 (wh50+wh100 · PG/MySQL/TiDB) → A5 (sysbench 64·1h · 7 DB).
# Does NOT start A4/A6/A8. Intended for lab 75 after A4 gate or when operator overrides.
#
# Usage (on lab):
#   ./scripts/lab/run-phase3-evidence.sh
#   ./scripts/lab/run-phase3-evidence.sh --from a3
#   ./scripts/lab/run-phase3-evidence.sh --from a5
#   ./scripts/lab/run-phase3-evidence.sh --dry-run
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
export CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
export HAB_CGROUP_PROFILE="${HAB_CGROUP_PROFILE:-medium-8c32g}"
# Driver heap: A4 CRDB OOM'd at default 4g during long stress; bump for A2/A5 CRDB.
export HABENCH_JAVA_OPTS="${HABENCH_JAVA_OPTS:--Xms1g -Xmx8g}"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
export PATH="${JAVA_HOME}/bin:${PATH}"
export START_UI="${START_UI:-1}"

STAMP="$(date +%Y%m%d-%H%M%S)"
LOG_DIR="${ROOT}/generated/batch"
mkdir -p "$LOG_DIR"
MASTER_LOG="$LOG_DIR/phase3-evidence-$STAMP.log"
FROM="a2"
DRY_RUN=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    --from)
      FROM="${2:-}"
      [[ -n "$FROM" ]] || { echo "ERROR: --from needs a2|a3|a5" >&2; exit 2; }
      shift 2
      ;;
    --dry-run) DRY_RUN=1; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*" | tee -a "$MASTER_LOG"; }

echo "$MASTER_LOG" >"$LOG_DIR/phase3-evidence.latest-log"
echo "$$" >"$LOG_DIR/phase3-evidence.pid"
log "phase3-evidence start from=$FROM dry_run=$DRY_RUN cgroup=$HAB_CGROUP_PROFILE java_opts=$HABENCH_JAVA_OPTS"
log "master_log=$MASTER_LOG"

run_suite() {
  local name="$1"
  log "==== BEGIN suite $name ===="
  if [[ "$DRY_RUN" -eq 1 ]]; then
    log "DRY: would run ./scripts/lab/run-${name}.sh"
    return 0
  fi
  set +e
  bash "$ROOT/scripts/lab/run-${name}.sh" 2>&1 | tee -a "$MASTER_LOG"
  local rc=${PIPESTATUS[0]}
  set -e
  log "==== END suite $name rc=$rc ===="
  return "$rc"
}

case "$FROM" in
  a2)
    run_suite a2 || log "WARN: a2 failed (CONTINUE); proceeding"
    run_suite a3 || log "WARN: a3 failed (CONTINUE); proceeding"
    run_suite a5 || log "WARN: a5 failed"
    ;;
  a3)
    run_suite a3 || log "WARN: a3 failed (CONTINUE); proceeding"
    run_suite a5 || log "WARN: a5 failed"
    ;;
  a5)
    run_suite a5 || log "WARN: a5 failed"
    ;;
  *)
    echo "ERROR: --from must be a2|a3|a5 (got $FROM)" >&2
    exit 2
    ;;
esac

log "phase3-evidence done"
echo "done" >"$LOG_DIR/phase3-evidence.done"
exit 0
