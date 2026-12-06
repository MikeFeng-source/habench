#!/usr/bin/env bash
# Install repo git hooks (committed under scripts/git-hooks/) into .git/hooks/.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
HOOK_DIR="${ROOT}/.git/hooks"
SRC="${ROOT}/scripts/git-hooks/pre-commit"

[[ -d "${ROOT}/.git" ]] || { echo "ERROR: ${ROOT} is not a git checkout" >&2; exit 2; }
[[ -f "${SRC}" ]] || { echo "ERROR: missing ${SRC}" >&2; exit 2; }

mkdir -p "${HOOK_DIR}"
chmod +x "${SRC}"
# Relative symlink so the hook tracks the committed script.
ln -sfn ../../scripts/git-hooks/pre-commit "${HOOK_DIR}/pre-commit"

echo "installed ${HOOK_DIR}/pre-commit -> ../../scripts/git-hooks/pre-commit"
python3 "${ROOT}/scripts/ci/check_no_secrets.py" --self-test
