#!/usr/bin/env bash
# PostgreSQL sysbench stress: 128 threads / 10m + collectHw/collectHostMetrics
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
YAML="$ROOT/generated/compare/sysbench-stress/sysbench-postgresql-stress-128-10m.yaml"
RUN_DIR="${RUN_DIR:-$ROOT/target/run}"
if [[ ! -x "$RUN_DIR/runExperiment.sh" ]]; then
  echo "ERROR: missing $RUN_DIR/runExperiment.sh — run: mvn -DskipTests package" >&2
  exit 1
fi
# Quick gate: max_connections should cover 128 workers
if command -v psql >/dev/null 2>&1; then
  mc="$(PGPASSWORD="${PGPASSWORD:-postgres}" PGCONNECT_TIMEOUT=3 \
    psql "host=10.110.105.75 port=5432 user=postgres dbname=postgres sslmode=disable" \
    -Atc "SHOW max_connections" 2>/dev/null || true)"
  if [[ -n "$mc" && "$mc" -lt 160 ]]; then
    echo "WARN: PostgreSQL max_connections=${mc} < 160; 128-thread stress may hit 'too many clients'" >&2
  else
    echo "note: PostgreSQL max_connections=${mc:-unknown}"
  fi
fi
cd "$RUN_DIR"
exec ./runExperiment.sh "$YAML"
