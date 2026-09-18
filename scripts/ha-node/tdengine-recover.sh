#!/usr/bin/env bash
# Restart taosd (+ taosadapter) after ChaosBlade / pkill.
# Must return promptly (systemctl --no-block when possible).
#
# Optional node.env.tdengine:
#   HAB_RECOVER_WAIT_SEC (default 120)
#   HAB_NATIVE_PORT (default 6030)
#   HAB_START_ADAPTER (default 1)
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"

WAIT_SEC="${HAB_RECOVER_WAIT_SEC:-120}"
NATIVE_PORT="${HAB_NATIVE_PORT:-6030}"
START_ADAPTER="${HAB_START_ADAPTER:-1}"

already_up() {
  pgrep -x taosd >/dev/null 2>&1 && hab_port_listening "$NATIVE_PORT"
}

if already_up; then
  hab_cgroup_reattach tdengine 2>/dev/null || true
  echo "recover_ok: taosd already up on :${NATIVE_PORT}"
  exit 0
fi

systemctl start --no-block taosd 2>/dev/null || systemctl start taosd || true
if [[ "$START_ADAPTER" == "1" ]]; then
  systemctl start --no-block taosadapter 2>/dev/null || systemctl start taosadapter || true
fi

for _ in $(seq 1 "$WAIT_SEC"); do
  if already_up; then
    hab_cgroup_reattach tdengine 2>/dev/null || true
    echo "recover_ok: taosd up on :${NATIVE_PORT}"
    exit 0
  fi
  sleep 1
done

echo "recover_failed: taosd not up within ${WAIT_SEC}s" >&2
systemctl status taosd --no-pager >&2 || true
pgrep -a taosd >&2 || true
exit 1
