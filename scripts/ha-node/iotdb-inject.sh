#!/usr/bin/env bash
# fault_type: node-process — kill IoTDB DataNode (SQL :6667) on this host.
#
# Required node.env.iotdb: HAB_IOTDB_HOME (optional HAB_SQL_PORT)
# Optional: HAB_INJECT_WAIT_SEC (default 45)
# Optional: HAB_INJECT_CONFIGNODE=1 to also kill ConfigNode
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"

SQL_PORT="${HAB_SQL_PORT:-6667}"

# Java main class match (blade --process is unreliable for JVM).
pkill -9 -f 'org.apache.iotdb.db.service.DataNode' || true
if [[ "${HAB_INJECT_CONFIGNODE:-0}" == "1" ]]; then
  pkill -9 -f 'org.apache.iotdb.confignode.service.ConfigNode' || true
fi

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-45}"); do
  alive=0
  pgrep -f 'org.apache.iotdb.db.service.DataNode' >/dev/null 2>&1 && alive=1
  if hab_port_listening "$SQL_PORT"; then
    alive=1
  fi
  if [[ "$alive" -eq 0 ]]; then
    echo "inject_ok: IoTDB DataNode down (port ${SQL_PORT})"
    exit 0
  fi
  sleep 1
done

echo "inject_failed: IoTDB DataNode still running" >&2
pgrep -af 'org.apache.iotdb.db.service.DataNode' >&2 || true
exit 1
