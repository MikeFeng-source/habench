#!/usr/bin/env bash
# fault_type: node-process — kill taosd (+ optional adapter) on this host.
#
# Required node.env.tdengine: (optional HAB_SQL_PORT / HAB_INJECT_ADAPTER)
# Optional: HAB_INJECT_WAIT_SEC (default 45)
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"

if command -v blade >/dev/null 2>&1; then
  blade create process kill --process taosd --signal 9 || true
else
  pkill -9 -x taosd || true
fi

if [[ "${HAB_INJECT_ADAPTER:-0}" == "1" ]]; then
  pkill -9 -x taosadapter || true
fi

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-45}"); do
  alive=0
  pgrep -x taosd >/dev/null 2>&1 && alive=1
  if hab_port_listening "${HAB_NATIVE_PORT:-6030}"; then
    alive=1
  fi
  if [[ "$alive" -eq 0 ]]; then
    echo "inject_ok: taosd down"
    exit 0
  fi
  sleep 1
done

echo "inject_failed: taosd still running" >&2
pgrep -a taosd >&2 || true
exit 1
