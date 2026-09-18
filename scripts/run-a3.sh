#!/usr/bin/env bash
# Matrix A3 formal runner (reports + compare). See scripts/run-a-suite.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
exec bash "$ROOT/scripts/run-a-suite.sh" --suite a3 "$@"
