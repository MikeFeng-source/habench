#!/usr/bin/env bash
# Restart kwbase using flags from node.env (no lab paths in experiment YAML).
# Must return promptly and fully detach from SSH (no leftover start helper).
#
# Required node.env:
#   HAB_HOST HAB_SQL_PORT HAB_HTTP_PORT HAB_BRPC_PORT
#   HAB_KWBASE_HOME HAB_STORE HAB_LOCALITY HAB_JOIN
# Optional: HAB_RECOVER_WAIT_SEC (default 90)
# Optional: HAB_KW_START — override lab-start script path
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"
hab_require HAB_HOST HAB_SQL_PORT HAB_HTTP_PORT HAB_BRPC_PORT \
  HAB_KWBASE_HOME HAB_STORE HAB_LOCALITY HAB_JOIN

WAIT_SEC="${HAB_RECOVER_WAIT_SEC:-90}"

cd "$HAB_KWBASE_HOME"
if [[ ! -x ./kwbase ]]; then
  echo "recover_failed: missing executable ${HAB_KWBASE_HOME}/kwbase" >&2
  exit 1
fi

already_up() {
  (pidof kwbase >/dev/null 2>&1 || pgrep -x kwbase >/dev/null 2>&1) \
    && hab_port_listening "$HAB_SQL_PORT"
}

if already_up; then
  hab_cgroup_reattach kaiwudb
  echo "recover_ok: kwbase already running on ${HAB_HOST}:${HAB_SQL_PORT}"
  exit 0
fi

LOG="${HAB_KWBASE_HOME}/kwbase-recover-${HAB_SQL_PORT}.log"
START=""
START="$(hab_lab_start_script kaiwudb)" || true

if [[ -n "$START" ]]; then
  export HAB_NODE_ENV="${HAB_NODE_ENV:-$(hab_resolve_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")")}"
  setsid bash "$START" >>"$LOG" 2>&1 </dev/null &
else
  CG="$(hab_cgroup_dir)" || true
  if [[ -n "${CG:-}" && -x "$CG/db-start.sh" ]]; then
    setsid "$CG/db-start.sh" kaiwudb -- ./kwbase start --insecure \
      --listen-addr="${HAB_HOST}:${HAB_SQL_PORT}" \
      --http-addr="${HAB_HOST}:${HAB_HTTP_PORT}" \
      --store="${HAB_STORE}" \
      --join="${HAB_JOIN}" \
      --locality="${HAB_LOCALITY}" \
      --brpc-addr="${HAB_HOST}:${HAB_BRPC_PORT}" \
      --background \
      >>"$LOG" 2>&1 </dev/null &
  else
    setsid ./kwbase start --insecure \
      --listen-addr="${HAB_HOST}:${HAB_SQL_PORT}" \
      --http-addr="${HAB_HOST}:${HAB_HTTP_PORT}" \
      --store="${HAB_STORE}" \
      --join="${HAB_JOIN}" \
      --locality="${HAB_LOCALITY}" \
      --brpc-addr="${HAB_HOST}:${HAB_BRPC_PORT}" \
      --background \
      >>"$LOG" 2>&1 </dev/null &
  fi
fi

for _ in $(seq 1 "$WAIT_SEC"); do
  if already_up; then
    hab_cgroup_reattach kaiwudb
    echo "recover_ok: kwbase up on ${HAB_HOST}:${HAB_SQL_PORT}"
    exit 0
  fi
  sleep 1
done

echo "recover_failed: kwbase not up within ${WAIT_SEC}s; see ${LOG}" >&2
tail -n 80 "$LOG" >&2 || true
pgrep -a kwbase >&2 || true
exit 1
