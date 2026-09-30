#!/usr/bin/env bash
# A4: TPC-C wh100 / 1h — 7 DBs (PG/MySQL/TiDB/KaiwuDB/OB/CRDB/YB)
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-tpcc-stress-1h-suite.sh" --suite a4-wh100 "$@"
