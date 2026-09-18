#!/usr/bin/env bash
# Single-DB HA sysbench 2h @500qps — install → kill preflight → runExperiment.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
DB="${1:-}"
case "$DB" in
  kaiwudb|tidb|oceanbase|cockroachdb|yugabyte) ;;
  *)
    echo "usage: $0 <kaiwudb|tidb|oceanbase|cockroachdb|yugabyte> [--skip-preflight]" >&2
    exit 2
    ;;
esac
shift || true
exec bash "$ROOT/scripts/ha-node/run-ha-experiment.sh" \
  --db "$DB" \
  --yaml "$ROOT/generated/compare/sysbench-ha-2h/sysbench-${DB}-ha-2h-q500.yaml" \
  "$@"
