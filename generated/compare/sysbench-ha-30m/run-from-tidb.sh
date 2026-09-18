#!/usr/bin/env bash
# Resume suite from TiDB onward (same HA flow as run-all).
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/ha-node/run-ha-experiment.sh" \
  --db tidb,oceanbase,cockroachdb,yugabyte \
  --suite-dir "$ROOT/generated/compare/sysbench-ha-30m" \
  "$@"
