#!/usr/bin/env bash
# C1 high-load sysbench HA 2h: q2000 / q3000 / q5000.
# Usage:
#   ./scripts/lab/run-sysbench-ha-2h-high.sh [--tps 2000|3000|5000|all] [--db DB|all] [--dry-run] ...
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TPS=all
DB=all
EXTRA=()
while [[ $# -gt 0 ]]; do
  case "$1" in
    --tps) TPS="${2:?}"; shift 2 ;;
    --db) DB="${2:?}"; shift 2 ;;
    -h|--help)
      sed -n '2,5p' "$0"
      exit 0
      ;;
    *) EXTRA+=("$1"); shift ;;
  esac
done

case "$TPS" in
  2000|3000|5000) RATES=("$TPS") ;;
  all) RATES=(2000 3000 5000) ;;
  *) echo "invalid --tps: $TPS (want 2000|3000|5000|all)" >&2; exit 2 ;;
esac

for rate in "${RATES[@]}"; do
  suite="$ROOT/generated/compare/sysbench-ha-2h-q${rate}"
  echo "======== C1 sysbench HA 2h q${rate} ========"
  if [[ "$DB" == "all" ]]; then
    bash "$suite/run-all.sh" "${EXTRA[@]}"
  else
    bash "$suite/run-one.sh" "$DB" "${EXTRA[@]}"
  fi
done
