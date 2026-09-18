#!/usr/bin/env bash
# Single-DB HA sysbench 8h @2000tps mixed OLTP stability+HA (verify off)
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
  --yaml "$ROOT/generated/compare/sysbench-ha-8h-q2000/sysbench-${DB}-ha-8h-q2000.yaml" \
  "$@"
