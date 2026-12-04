#!/usr/bin/env bash
# A7 follow-on / N10: TSBS scenarios 3–4 write+read · 4 timeseries DBs (16 jobs).
# Plan: scripts/lab/A7-A9-PLAN.md · generated/compare/tsbs-scenarios/README.md
#
#   ./scripts/lab/run-a7-s3s4.sh --dry-run
#   ./scripts/lab/run-a7-s3s4.sh
#   ./scripts/lab/run-a7-s3s4.sh --compare-only
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
if [[ -f "${ROOT}/scripts/lab/generate_tsbs_scenarios.py" ]]; then
  python3 "${ROOT}/scripts/lab/generate_tsbs_scenarios.py" \
    --scenario 3 --scenario 4 >/dev/null || true
fi
exec bash "$ROOT/scripts/lab/run-a-suite.sh" --suite a7s34 "$@"
