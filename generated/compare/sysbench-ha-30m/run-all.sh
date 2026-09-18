#!/usr/bin/env bash
# Sequential HA sysbench 30m suite — uses standard HA flow (install → kill preflight → run).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/ha-node/run-ha-experiment.sh" \
  --db all \
  --suite-dir "$ROOT/generated/compare/sysbench-ha-30m" \
  "$@"
