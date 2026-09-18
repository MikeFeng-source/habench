#!/usr/bin/env bash
# OceanBase start (cgroup entry).
#
# Usage:
#   oceanbase-start.sh cluster    # obd cluster start (default cluster my_ob_cluster)
#   oceanbase-start.sh observer   # habench-start-observer.sh on this node
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

MODE="${1:-observer}"
CLUSTER="${HAB_OB_CLUSTER:-my_ob_cluster}"
OBD_USER="${HAB_OB_USER:-fengyouxu}"
START_SH="${HAB_OB_START:-/data/fyx/oceanbase/habench-start-observer.sh}"

case "$MODE" in
  cluster)
    runuser -u "$OBD_USER" -- bash -lc "
      export PATH=\${HOME}/.oceanbase-all-in-one/obd/usr/bin:\$PATH
      obd cluster start ${CLUSTER}
    "
    sleep 5
    lab_start_db_reattach oceanbase
    ;;
  observer)
    if [[ ! -x "$START_SH" && ! -f "$START_SH" ]]; then
      echo "missing observer start: $START_SH" >&2
      exit 1
    fi
    lab_start_db_start oceanbase -- bash "$START_SH"
    lab_start_db_reattach oceanbase
    ;;
  *)
    echo "usage: $0 {observer|cluster}" >&2
    exit 2
    ;;
esac
