#!/usr/bin/env bash
# Ensure skill report entrypoints resolve to scripts/ha-report (symlink or identical file).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
canon_ha="${ROOT}/scripts/ha-report/generate_ha_report.py"
canon_cmp="${ROOT}/scripts/ha-report/generate_compare_report.py"
skill_ha="${ROOT}/.cursor/skills/habench-ha-report/scripts/generate_ha_report.py"
skill_cmp="${ROOT}/.cursor/skills/habench-ha-report/scripts/generate_compare_report.py"

fail=0
for pair in "${skill_ha}|${canon_ha}" "${skill_cmp}|${canon_cmp}"; do
  skill="${pair%%|*}"
  canon="${pair##*|}"
  if [[ ! -e "${skill}" ]]; then
    echo "FAIL: missing ${skill}" >&2
    fail=1
    continue
  fi
  if [[ ! -f "${canon}" ]]; then
    echo "FAIL: missing canonical ${canon}" >&2
    fail=1
    continue
  fi
  if [[ -L "${skill}" ]]; then
    target="$(readlink -f "${skill}")"
    want="$(readlink -f "${canon}")"
    if [[ "${target}" != "${want}" ]]; then
      echo "FAIL: ${skill} symlink → ${target}, want ${want}" >&2
      fail=1
    else
      echo "OK symlink ${skill##*/}"
    fi
  elif ! diff -q "${skill}" "${canon}" >/dev/null; then
    echo "FAIL: ${skill} differs from ${canon} (prefer symlink)" >&2
    fail=1
  else
    echo "OK identical copy ${skill##*/} (prefer symlink next time)"
  fi
done
exit "${fail}"
