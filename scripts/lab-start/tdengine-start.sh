#!/usr/bin/env bash
# TDengine start (cgroup entry).
#
# Usage: tdengine-start.sh [all|taosd]
#   all   — taosd + taosadapter (+ keeper/explorer on .75 if units exist)
#   taosd — taosd only (default)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

MODE="${1:-taosd}"

start_unit() {
  local u="$1"
  if systemctl list-unit-files "$u.service" &>/dev/null; then
    systemctl start "$u" 2>/dev/null || true
  fi
}

case "$MODE" in
  taosd)
    lab_start_db_start tdengine -- systemctl start taosd
    ;;
  all)
    lab_start_db_start tdengine -- bash -c '
      systemctl start taosd || true
      systemctl start taosadapter || true
      systemctl start taoskeeper || true
      systemctl start taos-explorer || true
    '
    ;;
  *)
    echo "usage: $0 {taosd|all}" >&2
    exit 2
    ;;
esac

lab_start_db_reattach tdengine
