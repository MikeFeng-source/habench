#!/usr/bin/env bash
# Kill local observer (process-kill fault) and wait until process/port are gone.
#
# Required node.env: HAB_SQL_PORT
# Optional: HAB_HOST (for log messages)
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"
hab_require HAB_SQL_PORT

# Prefer ChaosBlade process kill; fall back to pkill.
if command -v blade >/dev/null 2>&1; then
  blade create process kill --process observer --signal 9 || true
else
  pkill -9 -x observer || true
fi

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-60}"); do
  alive=0
  pgrep -x observer >/dev/null 2>&1 && alive=1
  hab_port_listening "$HAB_SQL_PORT" && alive=1
  if [[ "$alive" -eq 0 ]]; then
    exit 0
  fi
  sleep 1
done

echo "inject_failed observer still_running host=${HAB_HOST:-?} port=${HAB_SQL_PORT}" >&2
pgrep -a observer >&2 || true
exit 1
