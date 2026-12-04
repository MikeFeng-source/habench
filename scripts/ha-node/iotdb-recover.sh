#!/usr/bin/env bash
# Restart IoTDB DataNode after kill. Prefer daemon mode (-d).
#
# Required node.env.iotdb:
#   HAB_IOTDB_HOME  (install root containing sbin/start-datanode.sh)
# Optional: HAB_SQL_PORT (default 6667), HAB_RECOVER_WAIT_SEC (default 600)
# Optional: HAB_START_CONFIGNODE=1 to also start ConfigNode if down
#
# Lab DataNodes use ~370GB heap; cold start to ClientRPC often 20–90s, but recover
# verify must tolerate slower hosts. Do NOT start a second DataNode if one is already
# booting (pid alive, port not yet bound).
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"
hab_require HAB_IOTDB_HOME

# Default 600s — large-heap cold start + consensus recover can exceed 180s.
WAIT_SEC="${HAB_RECOVER_WAIT_SEC:-600}"
SQL_PORT="${HAB_SQL_PORT:-6667}"
HOME_DIR="${HAB_IOTDB_HOME}"

datanode_pid() {
  pgrep -f 'org.apache.iotdb.db.service.DataNode' 2>/dev/null | head -1 || true
}

already_up() {
  local pid
  pid="$(datanode_pid)"
  [[ -n "$pid" ]] && hab_port_listening "$SQL_PORT"
}

wait_until_up() {
  local label="$1"
  local started
  started="$(date +%s)"
  for _ in $(seq 1 "$WAIT_SEC"); do
    if already_up; then
      local elapsed=$(( $(date +%s) - started ))
      hab_cgroup_reattach iotdb 2>/dev/null || true
      echo "recover_ok: IoTDB DataNode up on :${SQL_PORT} (${label}, ${elapsed}s)"
      return 0
    fi
    sleep 1
  done
  return 1
}

if already_up; then
  hab_cgroup_reattach iotdb 2>/dev/null || true
  echo "recover_ok: IoTDB DataNode already up on :${SQL_PORT}"
  exit 0
fi

# Process alive but RPC not ready yet — wait, do not launch a second JVM.
if [[ -n "$(datanode_pid)" ]]; then
  echo "recover: DataNode pid=$(datanode_pid) starting; waiting up to ${WAIT_SEC}s for :${SQL_PORT}"
  if wait_until_up "existing-boot"; then
    exit 0
  fi
  echo "recover_failed: existing DataNode did not bind :${SQL_PORT} within ${WAIT_SEC}s" >&2
  exit 1
fi

if [[ ! -x "${HOME_DIR}/sbin/start-datanode.sh" ]]; then
  echo "recover_failed: missing ${HOME_DIR}/sbin/start-datanode.sh" >&2
  exit 1
fi

LOG="${HOME_DIR}/logs/habench-datanode-recover.log"
mkdir -p "${HOME_DIR}/logs"

if [[ "${HAB_START_CONFIGNODE:-0}" == "1" ]]; then
  if ! pgrep -f 'org.apache.iotdb.confignode.service.ConfigNode' >/dev/null 2>&1; then
    if [[ -x "${HOME_DIR}/sbin/start-confignode.sh" ]]; then
      setsid bash -c "cd '${HOME_DIR}' && ./sbin/start-confignode.sh -d" \
        >>"${HOME_DIR}/logs/habench-confignode-recover.log" 2>&1 </dev/null &
      sleep 3
    fi
  fi
fi

echo "recover: starting DataNode via ${HOME_DIR}/sbin/start-datanode.sh -d (wait=${WAIT_SEC}s)"
# -d: daemon / background (default start is foreground)
setsid bash -c "cd '${HOME_DIR}' && ./sbin/start-datanode.sh -d" \
  >>"$LOG" 2>&1 </dev/null &

if wait_until_up "fresh-start"; then
  exit 0
fi

echo "recover_failed: IoTDB DataNode not up within ${WAIT_SEC}s; see ${LOG}" >&2
tail -n 80 "$LOG" >&2 || true
pgrep -af 'org.apache.iotdb' >&2 || true
exit 1
