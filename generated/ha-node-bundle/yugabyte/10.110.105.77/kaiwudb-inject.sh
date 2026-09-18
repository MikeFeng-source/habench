#!/usr/bin/env bash
# fault_type: node-process — kill kwbase on this host (ChaosBlade / pkill).
#
# Required node.env: (none beyond load; optional HAB_SQL_PORT for wait)
# Optional: HAB_INJECT_WAIT_SEC (default 45)
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"

if command -v blade >/dev/null 2>&1; then
  blade create process kill --process kwbase --signal 9 || true
else
  pkill -9 -x kwbase || true
fi

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-45}"); do
  alive=0
  pgrep -x kwbase >/dev/null 2>&1 && alive=1
  if [[ -n "${HAB_SQL_PORT:-}" ]]; then
    hab_port_listening "$HAB_SQL_PORT" && alive=1
  fi
  if [[ "$alive" -eq 0 ]]; then
    echo "inject_ok: kwbase down"
    exit 0
  fi
  sleep 1
done

echo "inject_failed: kwbase still running" >&2
pgrep -a kwbase >&2 || true
exit 1
