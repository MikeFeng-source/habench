#!/usr/bin/env bash
# Point this clone's core.hooksPath at scripts/githooks (commit-msg, …).
# Safe to re-run. Does not rewrite git history.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
HOOKS="${ROOT}/scripts/githooks"

if [[ ! -d "${HOOKS}" ]]; then
  echo "missing ${HOOKS}" >&2
  exit 1
fi

chmod +x "${HOOKS}"/* 2>/dev/null || true
git -C "${ROOT}" config core.hooksPath scripts/githooks
echo "Installed git hooks via core.hooksPath=scripts/githooks"
echo "commit-msg will enforce Conventional Commits for new commits only."
