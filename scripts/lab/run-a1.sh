#!/usr/bin/env bash
# Matrix A1 formal runner (reports + compare). See scripts/lab/run-a-suite.sh
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
exec bash "$ROOT/scripts/lab/run-a-suite.sh" --suite a1 "$@"
