#!/usr/bin/env bash
# A4: TPC-C wh100 / 1h — PostgreSQL + TiDB + OceanBase
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-tpcc-stress-1h-suite.sh" --suite a4-wh100 "$@"
