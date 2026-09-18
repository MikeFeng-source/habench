#!/usr/bin/env bash
# Yugabyte HA smoke (sysbench insert-only, ~3m, fault_type=node-process)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
YAML="$ROOT/generated/compare/sysbench-ha-smoke/sysbench-yugabyte-ha-smoke-3m.yaml"
exec bash "$ROOT/scripts/ha-node/run-ha-experiment.sh" \
  --db yugabyte \
  --host 10.110.105.75 \
  --yaml "$YAML" \
  "$@"
