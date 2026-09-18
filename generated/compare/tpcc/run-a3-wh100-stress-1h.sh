#!/usr/bin/env bash
# A3: TPC-C wh100 / 1h — PostgreSQL + MySQL + TiDB
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-tpcc-stress-1h-suite.sh" --suite a3-wh100 "$@"
