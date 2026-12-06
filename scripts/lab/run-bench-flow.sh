#!/usr/bin/env bash
# End-to-end formal bench flow for one matrix suite.
# Aligns docs/database-bench.excalidraw (steps 2–5) + single-run-automation-flow.
#
# Steps:
#   0 Lab lock
#   2 Preflight (check-bench-preflight --base)
#   3/4 Resource apply+verify (via run-a-matrix-all)
#   5 Suite run with report gate + complete gate
#     (each job stops other databases, then starts the one under test)
#   9 Cgroup rollback + unlock
#
# Usage:
#   ./scripts/lab/run-bench-flow.sh --suite a2
#   ./scripts/lab/run-bench-flow.sh --suite a4 --fail-fast
#   ./scripts/lab/run-bench-flow.sh --suite a2 --dry-run
#   ./scripts/lab/run-bench-flow.sh --suite a2 --skip-preflight   # not recommended
#   ./scripts/lab/run-bench-flow.sh --suite a2 --no-isolate       # leave other DBs running
#
# Smoke (step 4 only) is still: ./scripts/lab/run-a-matrix-smoke.sh
# Publish (step 6) remains manual: pnpm reports:check-upload …
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
MATRIX="${ROOT}/scripts/lab/run-a-matrix-all.sh"

SUITE=""
DRY_RUN=0
SKIP_PREFLIGHT=0
EXTRA=()

usage() {
  sed -n '2,21p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --suite)
      SUITE="${2:-}"
      [[ -n "${SUITE}" ]] || { echo "ERROR: --suite needs a1|a2|…" >&2; exit 2; }
      shift 2
      ;;
    --dry-run) DRY_RUN=1; EXTRA+=(--dry-run); shift ;;
    --fail-fast) EXTRA+=(--fail-fast); shift ;;
    --no-ui) EXTRA+=(--no-ui); shift ;;
    --no-isolate) EXTRA+=(--no-isolate); shift ;;
    --skip-preflight) SKIP_PREFLIGHT=1; shift ;;
    --resume)
      # pass through to suite via env for matrix → suite
      export HAB_SUITE_RESUME="${2:-}"
      shift 2
      ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

[[ -n "${SUITE}" ]] || { echo "ERROR: --suite required" >&2; usage; }

args=(--suite "${SUITE}" --formal --cgroup-rollback)
# --formal already includes preflight; allow skip by not using --formal pieces
if [[ "${SKIP_PREFLIGHT}" -eq 1 ]]; then
  args=(--suite "${SUITE}" --lab-lock --cgroup-rollback --require-report-gate --require-complete)
fi
args+=("${EXTRA[@]}")
[[ "${DRY_RUN}" -eq 1 ]] && args+=(--dry-run)

echo "[run-bench-flow] suite=${SUITE} formal path → ${MATRIX} ${args[*]}"
exec bash "${MATRIX}" "${args[@]}"
