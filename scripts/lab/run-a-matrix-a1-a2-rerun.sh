#!/usr/bin/env bash
# Matrix A1 + A2 full formal rerun (TPC-C wh10 · 1h) with complete report artifacts:
#   - cgroup: A1 small-4c16g, A2 medium-8c32g
#   - UI metrics ingest → TPS/tpmC time-series + report_tps.png / report_tpmc.png
#   - report.collectHw + collectHostMetrics (SSH :2233) → hardware table + host_metrics + host_*.png
#   - per-suite compare with --overlay
#
# Run on the load generator (e.g. server75), in a normal SSH session — not Cursor sandbox.
#
# Usage:
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --preflight-only
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --dry-run
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --install-cgroup   # first time / after lab rebuild
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --suite a1
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --suite a2
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh                  # A1 → A2 serial
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --fail-fast
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --compare-only --suite a2
#   ./scripts/lab/run-a-matrix-a1-a2-rerun.sh --no-cgroup      # not formal matrix caps
#
# Wall clock (order of magnitude): A1 ~4h · A2 ~35–45h (7×1h + prepare).
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
MATRIX_ALL="${ROOT}/scripts/lab/run-a-matrix-all.sh"
ENSURE_YB="${ROOT}/scripts/ha-node/ensure-yugabyte-cluster.sh"
CHECK_JAVA="${ROOT}/scripts/check-java.sh"
RESOLVE_REPORT="${ROOT}/scripts/resolve-ha-report.sh"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"

# --- formal matrix env (child processes inherit) ---
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
export HABENCH_UI_URL="${UI_URL}"
export HABENCH_UI_INGEST="${HABENCH_UI_INGEST:-1}"
export HABENCH_REPORT_COLLECT_HW="${HABENCH_REPORT_COLLECT_HW:-1}"
export HABENCH_REPORT_COLLECT_HOST_METRICS="${HABENCH_REPORT_COLLECT_HOST_METRICS:-1}"
export START_UI="${START_UI:-1}"

SUITE="${SUITE:-both}"
DRY_RUN=0
INSTALL_CGROUP=0
NO_CGROUP=0
FAIL_FAST=0
COMPARE_ONLY=0
PREFLIGHT_ONLY=0
ENSURE_YUGABYTE=1
REGEN_MISSING=1
MATRIX_EXTRA=()

usage() {
  sed -n '2,22p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --suite)
      SUITE="${2:-}"
      [[ -n "${SUITE}" ]] || { echo "ERROR: --suite needs a1|a2|both" >&2; exit 2; }
      shift 2
      ;;
    --dry-run) DRY_RUN=1; MATRIX_EXTRA+=(--dry-run); shift ;;
    --install-cgroup) INSTALL_CGROUP=1; shift ;;
    --no-cgroup) NO_CGROUP=1; MATRIX_EXTRA+=(--no-cgroup); shift ;;
    --fail-fast) FAIL_FAST=1; MATRIX_EXTRA+=(--fail-fast); shift ;;
    --compare-only) COMPARE_ONLY=1; MATRIX_EXTRA+=(--compare-only); shift ;;
    --no-ui) START_UI=0; MATRIX_EXTRA+=(--no-ui); shift ;;
    --skip-yugabyte-check) ENSURE_YUGABYTE=0; shift ;;
    --no-regen) REGEN_MISSING=0; shift ;;
    --preflight-only) PREFLIGHT_ONLY=1; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

resolve_suites() {
  case "${SUITE}" in
    a1) printf '%s\n' a1 ;;
    a2) printf '%s\n' a2 ;;
    both) printf '%s\n' a1 a2 ;;
    *)
      echo "ERROR: --suite must be a1|a2|both (got '${SUITE}')" >&2
      exit 2
      ;;
  esac
}

preflight() {
  local rc=0 jav
  log "preflight: java"
  if [[ -x "${CHECK_JAVA}" ]]; then
    if ! "${CHECK_JAVA}" 2>/dev/null; then
      log "FAIL: Java 11+ required — ./scripts/check-java.sh"
      rc=1
    else
      jav="$("${CHECK_JAVA}" --print 2>/dev/null || true)"
      log "OK java=${jav:-$(command -v java)}"
    fi
  else
    log "WARN: ${CHECK_JAVA} missing; skipping java check"
  fi

  log "preflight: habench.jar"
  if [[ ! -f "${RUN_DIR}/../habench.jar" ]]; then
    log "FAIL: missing ${RUN_DIR}/../habench.jar — run: mvn -Dskip.ui=true -DskipTests package"
    rc=1
  else
    log "OK jar present"
  fi

  log "preflight: runExperiment.sh"
  if [[ ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
    log "FAIL: missing ${RUN_DIR}/runExperiment.sh"
    rc=1
  fi

  log "preflight: python3 + matplotlib (report charts)"
  if ! command -v python3 >/dev/null 2>&1; then
    log "FAIL: python3 not found"
    rc=1
  elif ! python3 -c "import matplotlib" 2>/dev/null; then
    log "FAIL: python3-matplotlib missing — sudo apt install python3-matplotlib"
    rc=1
  else
    log "OK matplotlib"
  fi

  log "preflight: ha-report scripts"
  if ! [[ -f "${ROOT}/scripts/ha-report/generate_ha_report.py" ]]; then
    log "FAIL: missing scripts/ha-report/generate_ha_report.py"
    rc=1
  fi
  if ! [[ -x "${RESOLVE_REPORT}" ]]; then
    log "WARN: ${RESOLVE_REPORT} not executable"
  fi

  log "preflight: lab SSH ${HAB_SSH_PORT} → 10.110.105.75"
  if ssh -o BatchMode=yes -o ConnectTimeout=8 -o StrictHostKeyChecking=accept-new \
    -p "${HAB_SSH_PORT}" "root@10.110.105.75" "true" 2>/dev/null; then
    log "OK ssh 10.110.105.75:${HAB_SSH_PORT}"
  else
    log "FAIL: cannot SSH root@10.110.105.75:${HAB_SSH_PORT}"
    rc=1
  fi

  log "preflight: env HAB_SSH_PORT=${HAB_SSH_PORT} UI_INGEST=${HABENCH_UI_INGEST}"
  log "preflight: collectHw=${HABENCH_REPORT_COLLECT_HW} collectHostMetrics=${HABENCH_REPORT_COLLECT_HOST_METRICS}"

  if [[ "${START_UI}" == "1" && "${COMPARE_ONLY}" -ne 1 ]]; then
    log "preflight: UI will be started by run-a-suite (required for TPS/tpmC charts)"
  elif [[ "${COMPARE_ONLY}" -ne 1 ]]; then
    log "WARN: START_UI=0 — reports will lack time-series charts"
  fi

  return "${rc}"
}

latest_batch_dir() {
  local suite="$1" pat="${ROOT}/generated/batch/a-${suite}-"* d newest=""
  shopt -s nullglob
  for d in ${pat}; do
    [[ -d "$d" ]] || continue
    newest="$d"
  done
  shopt -u nullglob
  [[ -n "${newest}" ]] && printf '%s\n' "${newest}"
}

yaml_for_experiment() {
  local name="$1"
  case "${name}" in
    tpcc-postgresql-wh10-stress-1h) printf '%s\n' "${ROOT}/generated/compare/tpcc/tpcc-postgresql-wh10-stress-1h.yaml" ;;
    tpcc-mysql-wh10-stress-1h) printf '%s\n' "${ROOT}/generated/compare/tpcc/tpcc-mysql-wh10-stress-1h.yaml" ;;
    tpcc-tidb-wh10-stress-1h) printf '%s\n' "${ROOT}/generated/compare/tpcc/tpcc-tidb-wh10-stress-1h.yaml" ;;
    tpcc-kaiwudb-wh10-stress-1h) printf '%s\n' "${ROOT}/generated/compare/tpcc/tpcc-kaiwudb-wh10-stress-1h.yaml" ;;
    tpcc-oceanbase-wh10-stress-1h) printf '%s\n' "${ROOT}/generated/compare/tpcc/tpcc-oceanbase-wh10-stress-1h.yaml" ;;
    tpcc-cockroachdb-wh10-stress-1h) printf '%s\n' "${ROOT}/generated/compare/tpcc/tpcc-cockroachdb-wh10-stress-1h.yaml" ;;
    tpcc-yugabyte-wh10-stress-1h) printf '%s\n' "${ROOT}/generated/compare/tpcc/tpcc-yugabyte-wh10-stress-1h.yaml" ;;
    *) return 1 ;;
  esac
}

report_gate() {
  local report="$1" name="$2"
  local missing=() ok=1
  [[ -f "${report}/report.md" ]] || missing+=("report.md")
  [[ -f "${report}/report.html" ]] || missing+=("report.html")
  if [[ ! -f "${report}/report_tps.png" && ! -f "${report}/tps.png" ]]; then
    missing+=("report_tps.png")
  fi
  if [[ "${name}" == tpcc-* ]]; then
    if [[ ! -f "${report}/report_tpmc.png" && ! -f "${report}/tpmc.png" ]]; then
      missing+=("report_tpmc.png")
    fi
  fi
  if [[ ! -f "${report}/host_metrics/10.110.105.75/metrics.csv" ]]; then
    local n_metrics
    n_metrics="$(find "${report}/host_metrics" -name metrics.csv 2>/dev/null | wc -l)"
    n_metrics="${n_metrics// /}"
    if [[ "${n_metrics:-0}" -lt 1 ]]; then
      missing+=("host_metrics/*/metrics.csv")
    fi
  fi
  if grep -q '?C' "${report}/report.md" 2>/dev/null; then
    missing+=("hw_section(?C)")
  fi
  if [[ "${#missing[@]}" -gt 0 ]]; then
    log "GATE FAIL ${name}: missing ${missing[*]} (${report})"
    ok=0
  else
    log "GATE OK ${name}"
  fi
  return $((1 - ok))
}

regen_report() {
  local report="$1" name="$2" yaml gen rc=0
  yaml="$(yaml_for_experiment "${name}")" || {
    log "regen skip ${name}: unknown yaml mapping"
    return 1
  }
  gen="$(bash "${RESOLVE_REPORT}" generate_ha_report.py)"
  log "regen ${name} from current.json + collect-hw"
  set +e
  python3 "${gen}" \
    --from-json "${report}/current.json" \
    --experiment-yaml "${yaml}" \
    --ui-url "${UI_URL}" \
    --benchmark-log "${RUN_DIR}/benchmark.log" \
    --collect-hw \
    -o "${report}/report.md" \
    >>"${report}/regen.log" 2>&1
  rc=$?
  set -e
  return "${rc}"
}

validate_suite_batch() {
  local suite="$1" batch fails=0 regen_fails=0
  batch="$(latest_batch_dir "${suite}")"
  if [[ -z "${batch}" || ! -f "${batch}/results.tsv" ]]; then
    log "validate ${suite}: no batch results.tsv"
    return 1
  fi
  log "validate ${suite}: batch=${batch}"
  local label name status _rc report
  while IFS='|' read -r label name status _rc report; do
    [[ "${status}" == "OK" && -n "${report}" ]] || continue
    if report_gate "${report}" "${name}"; then
      continue
    fi
    fails=$((fails + 1))
    if [[ "${REGEN_MISSING}" -eq 1 && -f "${report}/current.json" ]]; then
      if regen_report "${report}" "${name}"; then
        report_gate "${report}" "${name}" || regen_fails=$((regen_fails + 1))
      else
        regen_fails=$((regen_fails + 1))
      fi
    fi
  done <"${batch}/results.tsv"
  if [[ -f "${batch}/compare-out.txt" ]]; then
    local cmp
    cmp="$(cat "${batch}/compare-out.txt")"
    if [[ -f "${cmp}/tps_overlay.png" ]]; then
      log "GATE OK compare overlay: ${cmp}/tps_overlay.png"
    else
      log "GATE WARN compare missing tps_overlay.png (${cmp})"
      fails=$((fails + 1))
    fi
  fi
  log "validate ${suite}: gate_fails=${fails} regen_fails=${regen_fails}"
  return "${fails}"
}

run_matrix_suite() {
  local suite="$1" extra=()
  if [[ "${INSTALL_CGROUP}" -eq 1 ]]; then
    extra+=(--install-cgroup)
  fi
  if [[ "${NO_CGROUP}" -eq 1 ]]; then
    extra+=(--no-cgroup)
  fi
  if [[ "${suite}" == "a2" && "${ENSURE_YUGABYTE}" -eq 1 && "${COMPARE_ONLY}" -ne 1 && "${DRY_RUN}" -ne 1 ]]; then
    log "ensure Yugabyte cluster before A2"
    if [[ -x "${ENSURE_YB}" ]]; then
      bash "${ENSURE_YB}" || {
        log "ERROR: ensure-yugabyte-cluster failed — fix cluster or --skip-yugabyte-check"
        return 1
      }
    else
      log "WARN: ${ENSURE_YB} missing; skipping YB check"
    fi
  fi
  log "======== matrix suite ${suite} (cgroup + run-a-suite) ========"
  bash "${MATRIX_ALL}" --suite "${suite}" "${extra[@]}" "${MATRIX_EXTRA[@]}"
}

main() {
  local suites=() s total_fails=0 rc
  mapfile -t suites < <(resolve_suites)

  mkdir -p "${ROOT}/generated/batch"
  MASTER_LOG="${ROOT}/generated/batch/a-matrix-a1-a2-rerun-$(date +%Y%m%d-%H%M%S).log"
  exec > >(tee -a "${MASTER_LOG}") 2>&1
  log "A1/A2 full rerun master_log=${MASTER_LOG}"
  log "suites=${suites[*]} suite_opt=${SUITE} dry_run=${DRY_RUN} compare_only=${COMPARE_ONLY}"

  set +e
  preflight
  rc=$?
  set -e
  if [[ "${rc}" -ne 0 ]]; then
    log "preflight FAILED (rc=${rc})"
    exit 1
  fi
  if [[ "${PREFLIGHT_ONLY}" -eq 1 ]]; then
    log "preflight-only OK"
    exit 0
  fi

  for s in "${suites[@]}"; do
    set +e
    run_matrix_suite "${s}"
    rc=$?
    set -e
    if [[ "${DRY_RUN}" -eq 1 ]]; then
      continue
    fi
    if [[ "${rc}" -ne 0 ]]; then
      total_fails=$((total_fails + rc))
      log "ERROR: suite ${s} run failures rc=${rc}"
      if [[ "${FAIL_FAST}" -eq 1 ]]; then
        break
      fi
    fi
    set +e
    validate_suite_batch "${s}"
    rc=$?
    set -e
    if [[ "${rc}" -ne 0 ]]; then
      total_fails=$((total_fails + rc))
    fi
  done

  log "A1/A2 rerun complete total_fails=${total_fails}"
  [[ "${total_fails}" -eq 0 ]] || exit 1
}

main
