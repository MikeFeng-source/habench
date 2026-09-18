#!/usr/bin/env bash
# Regenerate A2 wh10 stress reports with success-only TPS/tpmC metrics (offline from current.json).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"

PY=scripts/ha-report/generate_ha_report.py
LOG="${HABENCH_BENCHMARK_LOG:-target/run/benchmark.log}"
[[ -f "$LOG" ]] || LOG=""

declare -A YAML_MAP=(
  [tpcc-postgresql-wh10-stress-1h]=generated/compare/tpcc/tpcc-postgresql-wh10-stress-1h.yaml
  [tpcc-mysql-wh10-stress-1h]=generated/compare/tpcc/tpcc-mysql-wh10-stress-1h.yaml
  [tpcc-tidb-wh10-stress-1h]=generated/compare/tpcc/tpcc-tidb-wh10-stress-1h.yaml
  [tpcc-kaiwudb-wh10-stress-1h]=generated/compare/tpcc/tpcc-kaiwudb-wh10-stress-1h.yaml
  [tpcc-oceanbase-wh10-stress-1h]=generated/compare/tpcc/tpcc-oceanbase-wh10-stress-1h.yaml
  [tpcc-cockroachdb-wh10-stress-1h]=generated/compare/tpcc/tpcc-cockroachdb-wh10-stress-1h.yaml
  [tpcc-yugabyte-wh10-stress-1h]=generated/compare/tpcc/tpcc-yugabyte-wh10-stress-1h.yaml
)

IDS=(
  tpcc-postgresql-wh10-stress-1h-20260826043353
  tpcc-mysql-wh10-stress-1h-20260826053332
  tpcc-tidb-wh10-stress-1h-20260826071741
  tpcc-kaiwudb-wh10-stress-1h-20260826081730
  tpcc-oceanbase-wh10-stress-1h-20260826091718
  tpcc-cockroachdb-wh10-stress-1h-20260826101706
  tpcc-yugabyte-wh10-stress-1h-20260826112937
)

for id in "${IDS[@]}"; do
  dir="generated/reports/${id}"
  name=""
  for key in "${!YAML_MAP[@]}"; do
    if [[ "$id" == "${key}-"* ]]; then
      name="$key"
      break
    fi
  done
  yaml="${YAML_MAP[$name]:-}"
  if [[ ! -f "$dir/current.json" ]]; then
    echo "SKIP $id (no current.json)"
    continue
  fi
  if [[ -z "$yaml" || ! -f "$yaml" ]]; then
    echo "SKIP $id (no yaml for $name)"
    continue
  fi
  echo "=== REGEN $id ==="
  args=(
    python3 "$PY"
    --from-json "$dir/current.json"
    --experiment-yaml "$yaml"
    --ui-url http://127.0.0.1:8080
    -o "$dir/report.md"
  )
  if [[ -n "$LOG" ]]; then
    args+=(--benchmark-log "$LOG")
  fi
  if [[ -d "$dir/host_metrics" ]]; then
    args+=(--collect-hw)
  fi
  "${args[@]}"
done

echo "Done. See generated/reports/tpcc-*-20260826*/tpcc_success_stats.json"
