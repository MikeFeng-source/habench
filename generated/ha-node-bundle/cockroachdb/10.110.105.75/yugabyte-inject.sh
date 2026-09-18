#!/usr/bin/env bash
# fault_type: node-process — kill ALL Yugabyte processes on this host.
# Order: yugabyted supervisor first (else it respawns), then master/tserver.
#
# Required node.env: HAB_SQL_PORT
# Optional: HAB_INJECT_WAIT_SEC (default 60)
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"
hab_require HAB_SQL_PORT

hab_kill_proc() {
  local name="$1"
  if command -v blade >/dev/null 2>&1; then
    blade create process kill --process "$name" --signal 9 || true
  else
    pkill -9 -x "$name" || true
  fi
}

# Kill supervisor by reading /proc (avoid pkill -f matching this script).
hab_kill_yugabyted() {
  local pid cmd
  for pid in $(cd /proc && echo [0-9]*); do
    [[ -r "/proc/$pid/cmdline" ]] || continue
    cmd=$(tr '\0' ' ' <"/proc/$pid/cmdline" 2>/dev/null || true)
    case "$cmd" in
      *"/bin/yugabyted start"*|*"bin/yugabyted-ui"*)
        kill -9 "$pid" 2>/dev/null || true
        ;;
    esac
  done
}

ysql_up() {
  # Ignore unrelated local postgres on 127.0.0.1:5433
  ss -lnt 2>/dev/null | grep -E ":${HAB_SQL_PORT}( |$)" | grep -qvE '127\.0\.0\.1|\[::1\]'
}

# Orphan YSQL postmaster often survives SIGKILL of yb-tserver (reparented to init),
# still holding :5433 — siblings then see RF=3 DDL hang / "recovery mode".
hab_kill_orphan_ysql() {
  if [[ -n "${HAB_BASE_DIR:-}" ]]; then
    pkill -9 -f "${HAB_BASE_DIR}/data/pg_data" 2>/dev/null || true
  fi
  if [[ -n "${HAB_ADVERTISE:-}" ]]; then
    fuser -k "${HAB_ADVERTISE}:${HAB_SQL_PORT}/tcp" 2>/dev/null || true
  fi
}

hab_kill_yugabyted
hab_kill_proc yb-tserver
hab_kill_proc yb-master
pkill -9 -x yb-tserver || true
pkill -9 -x yb-master || true
hab_kill_orphan_ysql

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-60}"); do
  if ! ysql_up \
    && ! pgrep -x yb-tserver >/dev/null 2>&1 \
    && ! pgrep -x yb-master >/dev/null 2>&1; then
    # Also ensure supervisor is gone
    if ! pgrep -f '/bin/yugabyted start' >/dev/null 2>&1; then
      echo "inject_ok: yugabyte processes down on :${HAB_SQL_PORT}"
      exit 0
    fi
    hab_kill_yugabyted
  fi
  pkill -9 -x yb-tserver || true
  pkill -9 -x yb-master || true
  hab_kill_orphan_ysql
  sleep 1
done

echo "inject_failed: yugabyte still up on :${HAB_SQL_PORT}" >&2
ss -lntp 2>/dev/null | grep -E ":${HAB_SQL_PORT}" >&2 || true
pgrep -af 'yugabyted|yb-tserver|yb-master' >&2 || true
exit 1
