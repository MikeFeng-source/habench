#!/usr/bin/env bash
# TiDB start (cgroup entry): cluster via tiup or per-node systemd units.
#
# Usage:
#   tidb-start.sh cluster          # tiup cluster start fyx-tidb (on control node)
#   tidb-start.sh node             # systemctl pd/tikv/tidb on this node (default)
#
# Env: HAB_TIDB_CLUSTER (default fyx-tidb), HAB_TIDB_UNIT prefixes from node.env
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

MODE="${1:-node}"
CLUSTER="${HAB_TIDB_CLUSTER:-fyx-tidb}"
TIDB_UNIT="${HAB_TIDB_UNIT:-tidb-4000}"
TIKV_UNIT="${HAB_TIKV_UNIT:-tikv-20160}"
PD_UNIT="${HAB_PD_UNIT:-pd-2379}"

case "$MODE" in
  cluster)
    runuser -u "${HAB_TIDB_USER:-fengyouxu}" -- bash -lc "
      export PATH=\${HOME}/.tiup/bin:\$PATH
      tiup cluster start ${CLUSTER}
    "
    sleep 3
    lab_start_db_reattach tidb
    ;;
  node)
    systemctl start --no-block "$PD_UNIT" 2>/dev/null || systemctl start "$PD_UNIT" || true
    systemctl start --no-block "$TIKV_UNIT" 2>/dev/null || systemctl start "$TIKV_UNIT" || true
    systemctl start --no-block "$TIDB_UNIT" 2>/dev/null || systemctl start "$TIDB_UNIT" || true
    lab_start_db_reattach tidb
    ;;
  *)
    echo "usage: $0 {node|cluster}" >&2
    exit 2
    ;;
esac
