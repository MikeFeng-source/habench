#!/usr/bin/env bash
# Matrix A6 formal runner (sysbench 64×8h stability · 7 DBs). See scripts/lab/run-a-suite.sh
# Plan: scripts/lab/A6-PLAN.md
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-a-suite.sh" --suite a6 "$@"
