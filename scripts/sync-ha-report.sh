#!/usr/bin/env bash
# Keep lab + Cursor skill report scripts in sync (canonical: scripts/ha-report/).
#
# Usage:
#   ./scripts/sync-ha-report.sh           # copy scripts/ha-report → .cursor/skills/...
#   ./scripts/sync-ha-report.sh --check   # exit 1 if .cursor copy differs or lacks --from-json
#   ./scripts/sync-ha-report.sh --check-canonical  # only verify scripts/ha-report/ (no .cursor)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="${ROOT}/scripts/ha-report"
DST="${ROOT}/.cursor/skills/habench-ha-report/scripts"
CHECK=0
CHECK_CANONICAL=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --check) CHECK=1; shift ;;
    --check-canonical) CHECK_CANONICAL=1; shift ;;
    -h|--help)
      sed -n '3,8p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

if [[ ! -d "${SRC}" ]]; then
  echo "ERROR: missing ${SRC}" >&2
  exit 1
fi

check_canonical() {
  local fails=0 f
  for f in generate_ha_report.py generate_compare_report.py evidence_export.py export_evidence.py; do
    if [[ ! -f "${SRC}/${f}" ]]; then
      echo "FAIL missing canonical ${SRC}/${f}"
      fails=$((fails + 1))
    fi
  done
  if ! python3 "${SRC}/generate_ha_report.py" --help 2>&1 | grep -q 'from-json'; then
    echo "FAIL ${SRC}/generate_ha_report.py missing --from-json"
    fails=$((fails + 1))
  fi
  return "${fails}"
}

if [[ "${CHECK_CANONICAL}" -eq 1 ]]; then
  if check_canonical; then
    echo "sync-ha-report: OK (canonical scripts/ha-report/)"
    exit 0
  fi
  exit 1
fi

if [[ "${CHECK}" -eq 1 ]]; then
  fails=0
  cf=0
  check_canonical || cf=$?
  fails=$((fails + cf))
  for f in generate_ha_report.py generate_compare_report.py evidence_export.py export_evidence.py; do
    if [[ ! -f "${SRC}/${f}" ]]; then
      continue
    fi
    if [[ ! -f "${DST}/${f}" ]]; then
      echo "FAIL missing ${DST}/${f} (run ./scripts/sync-ha-report.sh)"
      fails=$((fails + 1))
      continue
    fi
    if ! cmp -s "${SRC}/${f}" "${DST}/${f}"; then
      echo "FAIL drift ${f} (run ./scripts/sync-ha-report.sh)"
      fails=$((fails + 1))
    fi
  done
  if [[ "${fails}" -gt 0 ]]; then
    exit 1
  fi
  echo "sync-ha-report: OK (canonical + .cursor copies aligned)"
  exit 0
fi

mkdir -p "${DST}"
cp -a "${SRC}/"*.py "${DST}/"
chmod +x "${DST}/generate_ha_report.py" "${DST}/generate_compare_report.py" 2>/dev/null || true
echo "sync-ha-report: copied ${SRC}/*.py → ${DST}/"
