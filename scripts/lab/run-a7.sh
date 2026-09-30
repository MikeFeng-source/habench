#!/usr/bin/env bash
# Matrix A7 formal runner (TSBS scenarios 1–2 write+read · 4 timeseries DBs).
# Plan: scripts/lab/A7-A9-PLAN.md
#
#   ./scripts/lab/run-a7.sh --dry-run
#   ./scripts/lab/run-a7.sh
#   ./scripts/lab/run-a7.sh --compare-only
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# Refresh YAML if generator present (idempotent).
if [[ -f "${ROOT}/scripts/lab/generate_tsbs_scenarios.py" ]]; then
  python3 "${ROOT}/scripts/lab/generate_tsbs_scenarios.py" \
    --scenario 1 --scenario 2 >/dev/null || true
fi
exec bash "$ROOT/scripts/lab/run-a-suite.sh" --suite a7 "$@"
