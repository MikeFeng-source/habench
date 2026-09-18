#!/usr/bin/env bash
# Regenerate TPC-C single-db reports from current.json + sidecars (success TPS/tpmC).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
PY=scripts/ha-report/generate_ha_report.py

regen_one() {
  local dir="$1"
  local yaml="$2"
  [[ -f "$dir/current.json" ]] || { echo "skip $dir (no current.json)"; return; }
  echo "==> regen $(basename "$dir")"
  python3 "$PY" \
    --from-json "$dir/current.json" \
    --experiment-yaml "$yaml" \
    --ui-url http://127.0.0.1:8080 \
    -o "$dir/report.md"
}

# A2 八库 20260826 正式批（显式路径，避免扫目录）
A2_DIRS=(
  generated/reports/tpcc-postgresql-wh10-stress-1h-20260826043353
  generated/reports/tpcc-mysql-wh10-stress-1h-20260826053332
  generated/reports/tpcc-tidb-wh10-stress-1h-20260826071741
  generated/reports/tpcc-kaiwudb-wh10-stress-1h-20260826081730
  generated/reports/tpcc-oceanbase-wh10-stress-1h-20260826091718
  generated/reports/tpcc-cockroachdb-wh10-stress-1h-20260826101706
  generated/reports/tpcc-yugabyte-wh10-stress-1h-20260826112937
)

for d in "$A2_DIRS"; do
  name="$(basename "$d")"
  db="$(echo "$name" | cut -d- -f2)"
  yaml="generated/compare/tpcc/tpcc-${db}-wh10-stress-1h.yaml"
  regen_one "$d" "$yaml"
done

echo "done."
