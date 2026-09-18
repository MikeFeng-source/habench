#!/usr/bin/env bash
# Resolve ha-report Python scripts (lab server may lack .cursor/).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
name="${1:?script basename, e.g. generate_compare_report.py}"

for dir in \
  "${ROOT}/scripts/ha-report" \
  "${ROOT}/.cursor/skills/habench-ha-report/scripts"; do
  if [[ -f "${dir}/${name}" ]]; then
    printf '%s\n' "${dir}/${name}"
    exit 0
  fi
done

echo "ERROR: ${name} not found under scripts/ha-report or .cursor/skills/" >&2
exit 1
