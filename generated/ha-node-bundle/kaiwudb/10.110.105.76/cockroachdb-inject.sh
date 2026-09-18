#!/usr/bin/env bash
# fault_type: node-process — kill cockroach on this host via pkill -x (exact name).
# Prefer pkill over ChaosBlade: blade --process cockroach can match cmdline
# "cockroachdb-inject.sh" and kill the inject SSH session (exit 255).
#
# Optional node.env: HAB_SQL_PORT, HAB_INJECT_WAIT_SEC (default 45)
#
set -euo pipefail
# shellcheck source=_common.sh
. "$(cd "$(dirname "$0")" && pwd)/_common.sh"
hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"

pkill -9 -x cockroach || true

for _ in $(seq 1 "${HAB_INJECT_WAIT_SEC:-45}"); do
  alive=0
  pgrep -x cockroach >/dev/null 2>&1 && alive=1
  if [[ -n "${HAB_SQL_PORT:-}" ]]; then
    hab_port_listening "$HAB_SQL_PORT" && alive=1
  fi
  if [[ "$alive" -eq 0 ]]; then
    echo "inject_ok: cockroach down"
    exit 0
  fi
  sleep 1
done

echo "inject_failed: cockroach still running" >&2
pgrep -a cockroach >&2 || true
exit 1
