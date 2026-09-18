#!/usr/bin/env bash
# TiDB-only TPC-C WH10 / 1h stress retest — continues the 7-DB suite profile.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-tpcc-tidb-wh10-stress-1h.sh" "$@"
