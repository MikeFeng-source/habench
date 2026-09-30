#!/usr/bin/env bash
# Deprecated alias — use run-a2-a4-a6-crdb-ob-yb.sh (includes A4 OceanBase + Yugabyte).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-a2-a4-a6-crdb-ob-yb.sh" "$@"
