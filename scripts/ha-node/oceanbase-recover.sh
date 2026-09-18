#!/usr/bin/env bash
# Start local observer using flags from node.env (no base64 in experiment YAML).
#
# Required node.env:
#   HAB_HOST HAB_SQL_PORT HAB_RPC_PORT HAB_ZONE HAB_CLUSTER HAB_CLUSTER_ID
#   HAB_OB_HOME HAB_OB_USER HAB_ROOTS HAB_OB_OPTS
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"
hab_require HAB_HOST HAB_SQL_PORT HAB_RPC_PORT HAB_ZONE HAB_CLUSTER HAB_CLUSTER_ID \
  HAB_OB_HOME HAB_OB_USER HAB_ROOTS HAB_OB_OPTS

if pgrep -x observer >/dev/null 2>&1; then
  hab_cgroup_reattach oceanbase
  exit 0
fi

BIN="${HAB_OB_HOME}/observer/bin/observer"
if [[ ! -x "$BIN" ]]; then
  echo "recover_failed missing_observer_bin path=$BIN" >&2
  exit 1
fi

# /tmp is often noexec; keep starter under OB home.
START_SH="${HAB_OB_HOME}/habench-start-observer.sh"
LOG="${HAB_OB_HOME}/observer-habench-recover.log"

cat >"$START_SH" <<EOS
#!/bin/bash
cd ${HAB_OB_HOME} || exit 1
export LD_LIBRARY_PATH=${HAB_OB_HOME}/observer/lib\${LD_LIBRARY_PATH:+:\$LD_LIBRARY_PATH}
nohup ./observer/bin/observer \\
  -r '${HAB_ROOTS}' \\
  -p ${HAB_SQL_PORT} -P ${HAB_RPC_PORT} \\
  -z ${HAB_ZONE} -n ${HAB_CLUSTER} -c ${HAB_CLUSTER_ID} \\
  -d ${HAB_OB_HOME}/data \\
  -o '${HAB_OB_OPTS}' \\
  >>${LOG} 2>&1 &
EOS
chown "${HAB_OB_USER}:${HAB_OB_USER}" "$START_SH"
chmod +x "$START_SH"
CG="$(hab_cgroup_dir)" || true
if [[ -n "${CG:-}" && -x "$CG/db-start.sh" ]]; then
  runuser -u "$HAB_OB_USER" -- "$CG/db-start.sh" oceanbase -- "$START_SH"
else
  runuser -u "$HAB_OB_USER" -- "$START_SH"
fi

for _ in $(seq 1 "${HAB_RECOVER_WAIT_SEC:-180}"); do
  ok=1
  pgrep -x observer >/dev/null 2>&1 || ok=0
  hab_port_listening "$HAB_SQL_PORT" || ok=0
  if [[ "$ok" -eq 1 ]]; then
    hab_cgroup_reattach oceanbase
    exit 0
  fi
  sleep 1
done

echo "recover_failed observer host=${HAB_HOST} port=${HAB_SQL_PORT} see $LOG" >&2
pgrep -a observer >&2 || true
exit 1
