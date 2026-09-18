#!/usr/bin/env bash
# Ensure Yugabyte YSQL is Ready on all lab nodes (shm + psql), recovering broken nodes.
#
# Kill/recover of one node often leaves siblings as:
#   yb-tserver ALIVE + :5433 listening but YSQL Not Ready / no /dev/shm/yb_shm-*
#   → CREATE INDEX / DDL hangs until JDBC socketTimeout.
#
# Usage:
#   ./scripts/ha-node/ensure-yugabyte-cluster.sh
#   HOSTS=10.110.105.75,10.110.105.76 SSH_PORT=2233 ./scripts/ha-node/ensure-yugabyte-cluster.sh
#
set -euo pipefail

SSH_USER="${SSH_USER:-root}"
SSH_PORT="${SSH_PORT:-2233}"
REMOTE_DIR="${HAB_REMOTE_DIR:-/data/fyx/habench}"
YB_HOME="${HAB_YB_HOME:-/data/fyx/yugabyte/yugabyte-2026.1.0.0}"
YB_PASSWORD="${YB_PASSWORD:-yugabyte}"
CONNECT_TIMEOUT="${CONNECT_TIMEOUT:-4}"
MAX_ROUNDS="${YB_ENSURE_ROUNDS:-3}"

IFS=',' read -r -a HOSTS <<<"${HOSTS:-10.110.105.75,10.110.105.76,10.110.105.77}"

ssh_h() {
  local host="$1"
  shift
  ssh -o BatchMode=yes -o ConnectTimeout=8 -p "$SSH_PORT" "${SSH_USER}@${host}" "$@"
}

node_base() {
  local host="$1"
  local last
  last="${host##*.}"
  echo "/data/fyx/ssd/yugabyte/node${last}"
}

ysql_status() {
  local host="$1"
  local base
  base="$(node_base "$host")"
  ssh_h "$host" "sudo -u fengyouxu -H bash -lc '${YB_HOME}/bin/yugabyted status --base_dir=${base}'" 2>/dev/null \
    | grep 'YSQL Status' | head -1 || echo "YSQL Status: UNKNOWN"
}

psql_ok() {
  local host="$1"
  PGPASSWORD="$YB_PASSWORD" PGCONNECT_TIMEOUT="$CONNECT_TIMEOUT" \
    psql "host=${host} port=5433 user=yugabyte dbname=yugabyte sslmode=disable" \
    -c 'SELECT 1' >/dev/null 2>&1
}

shm_ok() {
  local host="$1"
  local n
  n="$(ssh_h "$host" 'ls /dev/shm/yb_shm-* 2>/dev/null | wc -l' || echo 0)"
  [[ "${n// /}" -gt 0 ]]
}

node_healthy() {
  local host="$1"
  local st
  st="$(ysql_status "$host")"
  [[ "$st" == *"Ready"* ]] || return 1
  shm_ok "$host" || return 1
  psql_ok "$host" || return 1
  return 0
}

recover_node() {
  local host="$1"
  echo "  → recover $host (YSQL unhealthy)"
  ssh_h "$host" "bash ${REMOTE_DIR}/yugabyte-recover.sh" || return 1
}

echo "ensure-yugabyte-cluster hosts=${HOSTS[*]} ssh=${SSH_USER}*:${SSH_PORT}"

round=1
while (( round <= MAX_ROUNDS )); do
  bad=()
  for h in "${HOSTS[@]}"; do
    h="$(echo "$h" | tr -d '[:space:]')"
    [[ -z "$h" ]] && continue
    if node_healthy "$h"; then
      echo "  OK  $h (YSQL Ready + shm + psql)"
    else
      echo "  BAD $h ($(ysql_status "$h" | tr -d '|'); shm=$(ssh_h "$h" 'ls /dev/shm/yb_shm-* 2>/dev/null | wc -l' || echo 0); psql=$(psql_ok "$h" && echo OK || echo FAIL))"
      bad+=("$h")
    fi
  done

  if [[ "${#bad[@]}" -eq 0 ]]; then
    echo "ensure-yugabyte-cluster: all ${#HOSTS[@]} node(s) Ready"
    exit 0
  fi

  echo "ensure-yugabyte-cluster: round ${round}/${MAX_ROUNDS} recovering ${#bad[@]} node(s)"
  for h in "${bad[@]}"; do
    recover_node "$h" || echo "  WARN: recover failed on $h" >&2
  done
  sleep 5
  round=$((round + 1))
done

echo "ensure-yugabyte-cluster: FAILED — still unhealthy after ${MAX_ROUNDS} round(s)" >&2
for h in "${HOSTS[@]}"; do
  h="$(echo "$h" | tr -d '[:space:]')"
  [[ -z "$h" ]] && continue
  node_healthy "$h" || echo "  still BAD: $h" >&2
done
exit 1
