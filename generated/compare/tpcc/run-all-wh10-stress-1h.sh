#!/usr/bin/env bash
# Sequential 7-DB TPC-C WH10 / 1h stress — continue on failure by default.
set -uo pipefail
ROOT="$(cd "$(dirname "$0")/../../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-7db-tpcc-wh10-stress-1h.sh" "$@"
