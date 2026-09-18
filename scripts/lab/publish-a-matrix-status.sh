#!/usr/bin/env bash
# Build matrix-A status + compare reports for dbench.cn publishing.
#
# Usage:
#   ./scripts/lab/publish-a-matrix-status.sh                    # local historical reports
#   ./scripts/lab/publish-a-matrix-status.sh --formal-aug17   # use Aug17 batch results.tsv paths (server75)
#   ./scripts/lab/publish-a-matrix-status.sh --dry-run
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
COMPARE="${ROOT}/scripts/ha-report/generate_compare_report.py"
EXPORT="${ROOT}/scripts/ha-report/export_evidence.py"
PUBLISH_DIR="${ROOT}/generated/reports/a-matrix-publish-$(date +%Y%m%d)"
FORMAL_AUG17=0
DRY_RUN=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --formal-aug17) FORMAL_AUG17=1; shift ;;
    --dry-run) DRY_RUN=1; shift ;;
    -h|--help)
      sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *) echo "Unknown: $1" >&2; exit 2 ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

read_results_dirs() {
  local batch="$1"
  local rd=""
  [[ -f "${batch}/results.tsv" ]] || return 1
  while IFS='|' read -r _label _name status _rc report; do
    [[ "${status}" == "OK" && -n "${report}" ]] || continue
    rd="${report#${ROOT}/}"
    rd="${rd#/data/fyx/benchmark/}"
    if [[ -d "${ROOT}/${rd}" && -f "${ROOT}/${rd}/report.md" ]]; then
      printf '%s\n' "${ROOT}/${rd}"
    else
      log "WARN: missing report.md ${report}"
    fi
  done <"${batch}/results.tsv"
}

build_compare() {
  local name="$1"
  shift
  local -a dirs=("$@")
  [[ "${#dirs[@]}" -ge 1 ]] || { log "skip ${name}: no report dirs"; return 0; }
  local out="${PUBLISH_DIR}/${name}"
  local inputs labels
  inputs=$(IFS=,; echo "${dirs[*]}")
  labels=$(printf '%s,' "${dirs[@]##*/}" | sed 's/tpcc-\([^-]*\)-wh10.*/\1/I;s/,$//;s/,/,/g')
  # human labels from dirname
  labels=""
  local d base lab
  for d in "${dirs[@]}"; do
    base=$(basename "$d")
    case "$base" in
      tpcc-postgresql-*) lab=PostgreSQL ;;
      tpcc-mysql-*) lab=MySQL ;;
      tpcc-tidb-*) lab=TiDB ;;
      tpcc-kaiwudb-*) lab=KaiwuDB ;;
      tpcc-oceanbase-*) lab=OceanBase ;;
      tpcc-cockroachdb-*) lab=CockroachDB ;;
      tpcc-yugabyte-*) lab=Yugabyte ;;
      *) lab="$base" ;;
    esac
    labels="${labels:+$labels,}${lab}"
  done
  log "compare ${name}: ${#dirs[@]} inputs -> ${out}"
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: python3 ${COMPARE} --inputs ${inputs} --labels ${labels} --overlay -o ${out}"
    return 0
  fi
  python3 "${COMPARE}" --inputs "${inputs}" --labels "${labels}" --overlay -o "${out}"
  python3 "${EXPORT}" --compare "${out}" -o "${out}/evidence_bundle.json" --force || true
}

main() {
  mkdir -p "${PUBLISH_DIR}"
  log "publish dir=${PUBLISH_DIR}"

  local -a a1_dirs=() a2_dirs=()

  if [[ "${FORMAL_AUG17}" -eq 1 ]]; then
    mapfile -t a1_dirs < <(read_results_dirs "${ROOT}/generated/batch/a-a1-20260817-015738")
    mapfile -t a2_dirs < <(read_results_dirs "${ROOT}/generated/batch/a-a2-20260817-035743")
  else
    a1_dirs=(
      "${ROOT}/generated/reports/tpcc-postgresql-wh10-stress-1h-20260813182333"
      "${ROOT}/generated/reports/tpcc-mysql-wh10-stress-1h-20260813192331"
    )
    a2_dirs=(
      "${ROOT}/generated/reports/tpcc-postgresql-wh10-stress-1h-20260813182333"
      "${ROOT}/generated/reports/tpcc-mysql-wh10-stress-1h-20260813192331"
      "${ROOT}/generated/reports/tpcc-tidb-wh10-stress-1h-20260813202330"
      "${ROOT}/generated/reports/tpcc-kaiwudb-wh10-stress-1h-20260814083901"
      "${ROOT}/generated/reports/tpcc-oceanbase-wh10-stress-1h-20260814143156"
    )
  fi

  build_compare "compare-a-a1" "${a1_dirs[@]}"
  build_compare "compare-a-a2-partial" "${a2_dirs[@]}"

  if [[ -f "${ROOT}/generated/reports/a-matrix-publish-20260818/status.md" ]]; then
    cp -a "${ROOT}/generated/reports/a-matrix-publish-20260818/status.md" "${PUBLISH_DIR}/" 2>/dev/null || true
  fi

  log "done publish_dir=${PUBLISH_DIR}"
  log "open ${PUBLISH_DIR}/compare-a-a2-partial/compare.html"
}

main
