#!/usr/bin/env bash
# Sequential HA sysbench 8h @2000tps × 5 DBs (~40h+ wall).
# --db all already continues after a single-DB failure.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/ha-node/run-ha-experiment.sh" \
  --db all \
  --suite-dir "$ROOT/generated/compare/sysbench-ha-8h-q2000" \
  "$@"
