#!/usr/bin/env bash
# fault_type: node-process — stop taosd (+ optional adapter) on this host.
#
# Lab taosd.service uses Restart=always: ChaosBlade/pkill alone is raced by
# systemd and inject_failed after HAB_INJECT_WAIT_SEC. Always systemctl stop
# first so the unit stays down until recover starts it again.
#
# Required node.env.tdengine: (optional HAB_SQL_PORT / HAB_NATIVE_PORT)
# Optional: HAB_INJECT_WAIT_SEC (default 45)
# Optional: HAB_INJECT_ADAPTER=1 to also stop taosadapter
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"

NATIVE_PORT="${HAB_NATIVE_PORT:-${HAB_SQL_PORT:-6030}}"

# Stop the unit (clears Restart=always respawn) then force-kill leftovers.
systemctl stop --no-block taosd 2>/dev/null || systemctl stop taosd 2>/dev/null || true
if command -v blade >/dev/null 2>&1; then
  blade create process kill --process taosd --signal 9 || true
else
  pkill -9 -x taosd || true
fi
# Ensure unit is fully stopped (blocks briefly) so systemd will not restart.
systemctl stop taosd 2>/dev/null || true

if [[ "${HAB_INJECT_ADAPTER:-0}" == "1" ]]; then
  systemctl stop --no-block taosadapter 2>/dev/null || systemctl stop taosadapter 2>/dev/null || true
  pkill -9 -x taosadapter || true
  systemctl stop taosadapter 2>/dev/null || true
fi

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-45}"); do
  alive=0
  pgrep -x taosd >/dev/null 2>&1 && alive=1
  if hab_port_listening "$NATIVE_PORT"; then
    alive=1
  fi
  if [[ "$alive" -eq 0 ]]; then
    echo "inject_ok: taosd down (port ${NATIVE_PORT})"
    exit 0
  fi
  # systemd may still be stopping — nudge again
  systemctl stop --no-block taosd 2>/dev/null || true
  pkill -9 -x taosd || true
  sleep 1
done

echo "inject_failed: taosd still running" >&2
systemctl status taosd --no-pager >&2 || true
pgrep -a taosd >&2 || true
ss -lntp 2>/dev/null | grep -E ":${NATIVE_PORT}\\b" >&2 || true
exit 1
