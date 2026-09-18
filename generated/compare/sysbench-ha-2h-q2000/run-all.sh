#!/usr/bin/env bash
# Sequential HA sysbench 2h @2000tps × 5 DBs.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/ha-node/run-ha-experiment.sh" \
  --db all \
  --suite-dir "$ROOT/generated/compare/sysbench-ha-2h-q2000" \
  "$@"
