#!/usr/bin/env bash
# Restart CockroachDB for HA recover. Must return promptly (do not hang SSH).
#
# Required/optional node.env:
#   HAB_CRDB_START   default /data/fyx/cockroachdb/start.sh
#   HAB_SQL_PORT     optional; if set, wait until this port listens
#   HAB_RECOVER_WAIT_SEC  default 60
#
set -euo pipefail
ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"
hab_load_node_env "$ROOT" "$(basename "$0")"

START="${HAB_CRDB_START:-}"
if [[ -z "$START" ]]; then
  START="$(hab_lab_start_script cockroachdb)" || START="/data/fyx/cockroachdb/start.sh"
fi
WAIT_SEC="${HAB_RECOVER_WAIT_SEC:-60}"

# Already up → success (idempotent; avoids "temp dir still in use" hang/fail).
if pgrep -x cockroach >/dev/null 2>&1; then
  if [[ -n "${HAB_SQL_PORT:-}" ]]; then
    if ss -lntp 2>/dev/null | grep -q ":${HAB_SQL_PORT}"; then
      echo "cockroach already running (port ${HAB_SQL_PORT})"
      exit 0
    fi
  else
    echo "cockroach already running"
    exit 0
  fi
fi

if [[ ! -x "$START" && ! -f "$START" ]]; then
  echo "missing start script: $START" >&2
  exit 1
fi

# Detach: CRDB --background can still keep the parent attached over SSH.
# Run under timeout so ChaosCycleRunner never blocks forever.
timeout "${WAIT_SEC}" bash "$START" >/tmp/hab-crdb-start.log 2>&1 &
start_pid=$!

deadline=$((SECONDS + WAIT_SEC))
while (( SECONDS < deadline )); do
  if pgrep -x cockroach >/dev/null 2>&1; then
    if [[ -z "${HAB_SQL_PORT:-}" ]] || ss -lntp 2>/dev/null | grep -q ":${HAB_SQL_PORT}"; then
      # Reap starter if it already exited; otherwise leave it (timeout will reap).
      wait "$start_pid" 2>/dev/null || true
      hab_cgroup_reattach cockroachdb
      echo "cockroach recover ok"
      exit 0
    fi
  fi
  sleep 1
done

echo "cockroach recover timeout ${WAIT_SEC}s; log:" >&2
tail -50 /tmp/hab-crdb-start.log >&2 || true
pgrep -a cockroach >&2 || true
exit 1
