#!/usr/bin/env bash
# fault_type: node-process — kill ALL TiDB-related processes on this host.
# Default: tidb-server + tikv-server (ChaosBlade / pkill). Never SQL-only.
#
# Required node.env:
#   HAB_SQL_PORT HAB_TIKV_PORT
# Optional:
#   HAB_INJECT_TIKV=1 (default) | 0 only for explicit non-taxonomy experiments
#   HAB_INJECT_WAIT_SEC (default 45)
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"
hab_require HAB_SQL_PORT

# node-process default: kill SQL + TiKV. SQL-only is NOT a standard fault type.
INJECT_TIKV="${HAB_INJECT_TIKV:-1}"

hab_kill_proc() {
  local name="$1"
  if command -v blade >/dev/null 2>&1; then
    blade create process kill --process "$name" --signal 9 || true
  else
    pkill -9 -x "$name" || true
  fi
}

hab_kill_proc tidb-server
if [[ "$INJECT_TIKV" == "1" ]]; then
  hab_require HAB_TIKV_PORT
  hab_kill_proc tikv-server
fi

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-45}"); do
  alive=0
  pgrep -x tidb-server >/dev/null 2>&1 && alive=1
  hab_port_listening "$HAB_SQL_PORT" && alive=1
  if [[ "$INJECT_TIKV" == "1" ]]; then
    pgrep -x tikv-server >/dev/null 2>&1 && alive=1
    hab_port_listening "$HAB_TIKV_PORT" && alive=1
  fi
  if [[ "$alive" -eq 0 ]]; then
    exit 0
  fi
  sleep 1
done

echo "inject_failed inject_tikv=${INJECT_TIKV} still_running" >&2
pgrep -a tidb-server >&2 || true
[[ "$INJECT_TIKV" == "1" ]] && pgrep -a tikv-server >&2 || true
exit 1
