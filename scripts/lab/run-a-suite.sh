#!/usr/bin/env bash
# Matrix A1–A7 formal batch runner (stress / TSBS scenarios; no HA in these suites).
# Each job runs runExperiment.sh → single-DB report.md/html/tps(+tpmc) under generated/reports/,
# then generate_compare_report.py builds compare.md/html.
#
# Suites:
#   a1  — TPC-C wh10 1h · PostgreSQL / MySQL
#   a2  — TPC-C wh10 1h · 7 DBs
#   a3  — TPC-C wh50+wh100 1h · PostgreSQL / MySQL / TiDB
#   a4  — TPC-C wh100 1h · 7 DBs
#   a5  — sysbench stress threads=64 1h · 7 DBs
#   a6  — sysbench stress threads=64 8h stability · 7 DBs
#   a7    — TSBS scenarios 1–2 write+read · IoTDB / KaiwuDB / InfluxDB / TDengine
#   a7s34 — TSBS scenarios 3–4 write+read · same 4 DBs (N10 / A7 follow-on)
#   a8    — HA consistency 1h · distributed TSBS + sysbench insert-HA (no PG/MySQL/Influx)
#   all   — a1 → … → a6 (serial; a7/a7s34/a8 run explicitly via --suite)
#
# Usage:
#   ./scripts/lab/run-a-suite.sh --suite a1 --dry-run
#   ./scripts/lab/run-a-suite.sh --suite a7
#   ./scripts/lab/run-a-suite.sh --suite a7 --compare-only
#   ./scripts/lab/run-a-suite.sh --suite a6 --fail-fast
#   ./scripts/lab/run-a-suite.sh --suite a4 --resume generated/batch/a-a4-20260924-002931
#   ./scripts/lab/run-a-suite.sh --suite a2 --preflight --require-report-gate --require-complete
#
# Resource caps:
#   A1–A6 are applied by run-a-matrix-all.sh / run-bench-flow.sh
#     A1 small-4c16g; A2/A3/A5/A6 medium-8c32g; A4 large-16c64g
#   A7 and a7s34 set HAB_CGROUP_PROFILE=medium-8c32g when it is unset
#
# Round isolation (default on): before each job, stop every other lab database
# and start this job's database so host memory is not shared across products.
#   --no-isolate or HAB_ISOLATE_DB=0 keeps co-resident databases running.
#
# Flow gates (align docs/database-bench.excalidraw + single-run-automation-flow):
#   --preflight              run check-bench-preflight.sh --base before jobs
#   --require-report-gate    L2-lite: tps_series required; soft host/datadir → fail
#   --require-complete       all declared jobs OK or skip compare + exit fail (PARTIAL)
#
# One-click A1–A6 with cgroup apply: ./scripts/lab/run-a-matrix-all.sh
# End-to-end wrapper: ./scripts/lab/run-bench-flow.sh --suite a2
# Mock/connectivity only (no load): ./scripts/lab/run-a-suite-mock.sh
# Plans: scripts/lab/A6-PLAN.md · scripts/lab/A7-A9-PLAN.md
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=lib/lab-env.sh
. "${ROOT}/scripts/lab/lib/lab-env.sh"
hab_load_lab_env
# shellcheck source=lib/bench-flow-common.sh
. "${ROOT}/scripts/lab/lib/bench-flow-common.sh"
export HAB_FLOW_ROOT="${ROOT}"
# Lab SSH listens on 2233; host metrics + collect-hw read HAB_SSH_PORT / chaos.sshPort.
export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
RUN_DIR="${RUN_DIR:-${ROOT}/target/run}"
REPORTS_DIR="${REPORTS_DIR:-${ROOT}/generated/reports}"
COMPARE_SCRIPT="${COMPARE_SCRIPT:-$("${ROOT}/scripts/resolve-ha-report.sh" generate_compare_report.py)}"
UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
START_UI="${START_UI:-1}"
CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
SUITE="${SUITE:-all}"
DRY_RUN=0
NO_COMPARE=0
COMPARE_ONLY=0
RESUME_BATCH=""
DO_PREFLIGHT="${HAB_BENCH_PREFLIGHT:-0}"
REQUIRE_REPORT_GATE="${HAB_REQUIRE_REPORT_GATE:-0}"
REQUIRE_COMPLETE="${HAB_REQUIRE_COMPLETE:-0}"
PREFLIGHT_PROFILE="${HAB_CGROUP_PROFILE:-}"
case "${HAB_ISOLATE_DB:-1}" in
  0|false|FALSE|no|NO) ISOLATE_DB=0 ;;
  *) ISOLATE_DB=1 ;;
esac

usage() {
  sed -n '2,43p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --suite)
      SUITE="${2:-}"
      [[ -n "${SUITE}" ]] || { echo "ERROR: --suite needs name" >&2; exit 2; }
      shift 2
      ;;
    --dry-run) DRY_RUN=1; shift ;;
    --no-ui) START_UI=0; shift ;;
    --no-compare) NO_COMPARE=1; shift ;;
    --compare-only) COMPARE_ONLY=1; shift ;;
    --fail-fast) CONTINUE_ON_ERROR=0; shift ;;
    --preflight) DO_PREFLIGHT=1; shift ;;
    --require-report-gate) REQUIRE_REPORT_GATE=1; shift ;;
    --require-complete) REQUIRE_COMPLETE=1; shift ;;
    --no-isolate) ISOLATE_DB=0; shift ;;
    --resume)
      RESUME_BATCH="${2:-}"
      [[ -n "${RESUME_BATCH}" ]] || { echo "ERROR: --resume needs batch dir" >&2; exit 2; }
      shift 2
      ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

# Normalize: only explicit 0/false enables fail-fast (empty must not fail-fast).
case "${CONTINUE_ON_ERROR}" in
  0|false|FALSE|no|NO) CONTINUE_ON_ERROR=0 ;;
  *) CONTINUE_ON_ERROR=1 ;;
esac

# A7 plan cap. A1–A6 keep whatever the caller exported (matrix / bench-flow).
case "${SUITE}" in
  a7|a7s34)
    if [[ -z "${HAB_CGROUP_PROFILE:-}" ]]; then
      HAB_CGROUP_PROFILE="$(hab_suite_cgroup_profile "${SUITE}")"
      export HAB_CGROUP_PROFILE
    fi
    ;;
esac
PREFLIGHT_PROFILE="${HAB_CGROUP_PROFILE:-}"

# Map an experiment yaml basename to the lab database id used by isolate-round-db.sh.
job_db_id() {
  local name="$1"
  case "$name" in
    *postgresql*) printf '%s\n' postgresql ;;
    *influx*) printf '%s\n' influxdb ;;
    *mysql*) printf '%s\n' mysql ;;
    *tidb*) printf '%s\n' tidb ;;
    *kaiwudb*) printf '%s\n' kaiwudb ;;
    *oceanbase*) printf '%s\n' oceanbase ;;
    *cockroach*) printf '%s\n' cockroachdb ;;
    *yugabyte*) printf '%s\n' yugabyte ;;
    *tdengine*) printf '%s\n' tdengine ;;
    *iotdb*) printf '%s\n' iotdb ;;
    *) printf '\n' ;;
  esac
}

# JOBS entries: label|rel_dir_under_generated/compare|yaml_basename_without_.yaml
load_jobs() {
  case "$1" in
    a1)
      JOBS=(
        "PostgreSQL|tpcc|tpcc-postgresql-wh10-stress-1h"
        "MySQL|tpcc|tpcc-mysql-wh10-stress-1h"
      )
      ;;
    a2)
      JOBS=(
        "PostgreSQL|tpcc|tpcc-postgresql-wh10-stress-1h"
        "MySQL|tpcc|tpcc-mysql-wh10-stress-1h"
        "TiDB|tpcc|tpcc-tidb-wh10-stress-1h"
        "KaiwuDB|tpcc|tpcc-kaiwudb-wh10-stress-1h"
        "OceanBase|tpcc|tpcc-oceanbase-wh10-stress-1h"
        "CockroachDB|tpcc|tpcc-cockroachdb-wh10-stress-1h"
        "Yugabyte|tpcc|tpcc-yugabyte-wh10-stress-1h"
      )
      ;;
    a3)
      JOBS=(
        "PostgreSQL-wh50|tpcc|tpcc-postgresql-wh50-stress-1h"
        "MySQL-wh50|tpcc|tpcc-mysql-wh50-stress-1h"
        "TiDB-wh50|tpcc|tpcc-tidb-wh50-stress-1h"
        "PostgreSQL-wh100|tpcc|tpcc-postgresql-wh100-stress-1h"
        "MySQL-wh100|tpcc|tpcc-mysql-wh100-stress-1h"
        "TiDB-wh100|tpcc|tpcc-tidb-wh100-stress-1h"
      )
      ;;
    a4)
      JOBS=(
        "PostgreSQL|tpcc|tpcc-postgresql-wh100-stress-1h"
        "MySQL|tpcc|tpcc-mysql-wh100-stress-1h"
        "TiDB|tpcc|tpcc-tidb-wh100-stress-1h"
        "KaiwuDB|tpcc|tpcc-kaiwudb-wh100-stress-1h"
        "OceanBase|tpcc|tpcc-oceanbase-wh100-stress-1h"
        "CockroachDB|tpcc|tpcc-cockroachdb-wh100-stress-1h"
        "Yugabyte|tpcc|tpcc-yugabyte-wh100-stress-1h"
      )
      ;;
    a5)
      JOBS=(
        "PostgreSQL|sysbench-stress|sysbench-postgresql-stress-64-1h"
        "MySQL|sysbench-stress|sysbench-mysql-stress-64-1h"
        "TiDB|sysbench-stress|sysbench-tidb-stress-64-1h"
        "KaiwuDB|sysbench-stress|sysbench-kaiwudb-stress-64-1h"
        "OceanBase|sysbench-stress|sysbench-oceanbase-stress-64-1h"
        "CockroachDB|sysbench-stress|sysbench-cockroachdb-stress-64-1h"
        "Yugabyte|sysbench-stress|sysbench-yugabyte-stress-64-1h"
      )
      ;;
    a6)
      JOBS=(
        "PostgreSQL|sysbench-stress|sysbench-postgresql-stress-64-8h"
        "MySQL|sysbench-stress|sysbench-mysql-stress-64-8h"
        "TiDB|sysbench-stress|sysbench-tidb-stress-64-8h"
        "KaiwuDB|sysbench-stress|sysbench-kaiwudb-stress-64-8h"
        "OceanBase|sysbench-stress|sysbench-oceanbase-stress-64-8h"
        "CockroachDB|sysbench-stress|sysbench-cockroachdb-stress-64-8h"
        "Yugabyte|sysbench-stress|sysbench-yugabyte-stress-64-8h"
      )
      ;;
    a7)
      # First formal wave: scenarios 1–2 × write+read × 4 TS DBs (16 jobs).
      # Order: per-DB write then read so local caches/data stay warm.
      JOBS=(
        "KaiwuDB-s1-w|tsbs-scenarios|tsbs-kaiwudb-scenario-1-write"
        "KaiwuDB-s1-r|tsbs-scenarios|tsbs-kaiwudb-scenario-1-read"
        "KaiwuDB-s2-w|tsbs-scenarios|tsbs-kaiwudb-scenario-2-write"
        "KaiwuDB-s2-r|tsbs-scenarios|tsbs-kaiwudb-scenario-2-read"
        "TDengine-s1-w|tsbs-scenarios|tsbs-tdengine-scenario-1-write"
        "TDengine-s1-r|tsbs-scenarios|tsbs-tdengine-scenario-1-read"
        "TDengine-s2-w|tsbs-scenarios|tsbs-tdengine-scenario-2-write"
        "TDengine-s2-r|tsbs-scenarios|tsbs-tdengine-scenario-2-read"
        "IoTDB-s1-w|tsbs-scenarios|tsbs-iotdb-scenario-1-write"
        "IoTDB-s1-r|tsbs-scenarios|tsbs-iotdb-scenario-1-read"
        "IoTDB-s2-w|tsbs-scenarios|tsbs-iotdb-scenario-2-write"
        "IoTDB-s2-r|tsbs-scenarios|tsbs-iotdb-scenario-2-read"
        "InfluxDB-s1-w|tsbs-scenarios|tsbs-influxdb-scenario-1-write"
        "InfluxDB-s1-r|tsbs-scenarios|tsbs-influxdb-scenario-1-read"
        "InfluxDB-s2-w|tsbs-scenarios|tsbs-influxdb-scenario-2-write"
        "InfluxDB-s2-r|tsbs-scenarios|tsbs-influxdb-scenario-2-read"
      )
      ;;
    a7s34)
      # N10 / A7 follow-on: scenarios 3–4 × write+read × 4 TS DBs (16 jobs).
      # Full scale (s3=100k/3h, s4=1M/3min); wall-clock can be very long.
      JOBS=(
        "KaiwuDB-s3-w|tsbs-scenarios|tsbs-kaiwudb-scenario-3-write"
        "KaiwuDB-s3-r|tsbs-scenarios|tsbs-kaiwudb-scenario-3-read"
        "KaiwuDB-s4-w|tsbs-scenarios|tsbs-kaiwudb-scenario-4-write"
        "KaiwuDB-s4-r|tsbs-scenarios|tsbs-kaiwudb-scenario-4-read"
        "TDengine-s3-w|tsbs-scenarios|tsbs-tdengine-scenario-3-write"
        "TDengine-s3-r|tsbs-scenarios|tsbs-tdengine-scenario-3-read"
        "TDengine-s4-w|tsbs-scenarios|tsbs-tdengine-scenario-4-write"
        "TDengine-s4-r|tsbs-scenarios|tsbs-tdengine-scenario-4-read"
        "IoTDB-s3-w|tsbs-scenarios|tsbs-iotdb-scenario-3-write"
        "IoTDB-s3-r|tsbs-scenarios|tsbs-iotdb-scenario-3-read"
        "IoTDB-s4-w|tsbs-scenarios|tsbs-iotdb-scenario-4-write"
        "IoTDB-s4-r|tsbs-scenarios|tsbs-iotdb-scenario-4-read"
        "InfluxDB-s3-w|tsbs-scenarios|tsbs-influxdb-scenario-3-write"
        "InfluxDB-s3-r|tsbs-scenarios|tsbs-influxdb-scenario-3-read"
        "InfluxDB-s4-w|tsbs-scenarios|tsbs-influxdb-scenario-4-write"
        "InfluxDB-s4-r|tsbs-scenarios|tsbs-influxdb-scenario-4-read"
      )
      ;;
    a8)
      # HA consistency 1h: fault + business RTO + insert/TSBS accounting RPO.
      # Order: TSBS (IoTDB/TD/KW) then relational insert-HA (KW + OB/TiDB/CRDB/YB).
      JOBS=(
        "IoTDB-tsbs|a8-ha-1h|tsbs-iotdb-ha-1h"
        "TDengine-tsbs|a8-ha-1h|tsbs-tdengine-ha-1h"
        "KaiwuDB-tsbs|a8-ha-1h|tsbs-kaiwudb-ha-1h"
        "KaiwuDB-sb|a8-ha-1h|sysbench-kaiwudb-ha-1h-q500"
        "OceanBase-sb|a8-ha-1h|sysbench-oceanbase-ha-1h-q500"
        "TiDB-sb|a8-ha-1h|sysbench-tidb-ha-1h-q500"
        "CockroachDB-sb|a8-ha-1h|sysbench-cockroachdb-ha-1h-q500"
        "Yugabyte-sb|a8-ha-1h|sysbench-yugabyte-ha-1h-q500"
      )
      ;;
    *)
      echo "ERROR: unknown suite '$1' (a1|a2|a3|a4|a5|a6|a7|a7s34|a8)" >&2
      return 2
      ;;
  esac
}

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

yaml_path() {
  local rel="$1" name="$2"
  printf '%s\n' "${ROOT}/generated/compare/${rel}/${name}.yaml"
}

ui_alive() {
  curl -sf "${UI_URL}/api/experiments/status" 2>/dev/null \
    | grep -q '"standalone_ui"[[:space:]]*:[[:space:]]*true'
}

ensure_ui() {
  if [[ "${START_UI}" != "1" ]]; then
    log "UI auto-start disabled"
    return 0
  fi
  if ui_alive; then
    log "UI already up at ${UI_URL}"
    return 0
  fi
  if [[ ! -x "${RUN_DIR}/runUIServer.sh" ]]; then
    log "WARN: missing ${RUN_DIR}/runUIServer.sh; continue without UI"
    return 0
  fi
  log "starting UI server..."
  nohup "${RUN_DIR}/runUIServer.sh" >"${BATCH_DIR}/ui.log" 2>&1 &
  echo $! >"${BATCH_DIR}/ui.pid"
  local i
  for i in $(seq 1 60); do
    if ui_alive; then
      log "UI ready (pid=$(cat "${BATCH_DIR}/ui.pid"))"
      return 0
    fi
    sleep 2
  done
  log "WARN: UI did not become ready within 120s"
}

latest_report_dir() {
  local name="$1" d newest=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${name}-"*; do
    [[ -d "$d" && -f "$d/report.md" ]] || continue
    newest="$d"
  done
  shopt -u nullglob
  [[ -n "${newest}" ]] && { printf '%s\n' "${newest}"; return 0; }
  return 1
}

find_report_dir() {
  local name="$1" marker="$2" d newest=""
  shopt -s nullglob
  for d in "${REPORTS_DIR}/${name}-"*; do
    [[ -d "$d" && -f "$d/report.md" ]] || continue
    if [[ -n "${marker}" && "$d" -ot "${marker}" ]]; then
      continue
    fi
    newest="$d"
  done
  shopt -u nullglob
  [[ -n "${newest}" ]] && { printf '%s\n' "${newest}"; return 0; }
  return 1
}

check_report_artifacts() {
  local report="$1" name="$2"
  local missing=()
  local f
  for f in report.md report.html; do
    [[ -f "${report}/${f}" ]] || missing+=("${f}")
  done
  if [[ ! -f "${report}/report_tps.png" && ! -f "${report}/tps.png" ]]; then
    missing+=("report_tps.png|tps.png")
  fi
  if [[ "${name}" == tpcc-* ]]; then
    if [[ ! -f "${report}/report_tpmc.png" && ! -f "${report}/tpmc.png" ]]; then
      missing+=("report_tpmc.png(optional)")
    fi
  fi
  if [[ "${#missing[@]}" -gt 0 ]]; then
    log "REPORT WARN ${name}: missing ${missing[*]} under ${report}"
    return 1
  fi
  log "REPORT OK ${name}: md/html/tps present"
  # Flow L2-lite (optional / formal)
  if [[ "${REQUIRE_REPORT_GATE}" == "1" ]]; then
    hab_report_l2_lite "${report}" "${name}" 1 || return 1
  else
    hab_report_l2_lite "${report}" "${name}" 0 || true
  fi
  return 0
}

preflight_jobs() {
  if [[ "${COMPARE_ONLY}" -ne 1 ]]; then
    if [[ ! -f "${RUN_DIR}/runExperiment.sh" ]]; then
      echo "ERROR: missing ${RUN_DIR}/runExperiment.sh — run: mvn -DskipTests package" >&2
      exit 1
    fi
  fi
  if [[ "${NO_COMPARE}" -ne 1 && ! -f "${COMPARE_SCRIPT}" ]]; then
    echo "ERROR: missing compare script: ${COMPARE_SCRIPT}" >&2
    exit 1
  fi
  local entry label rel name yaml
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label rel name <<<"${entry}"
    yaml="$(yaml_path "${rel}" "${name}")"
    if [[ ! -f "${yaml}" ]]; then
      echo "ERROR: missing profile ${yaml}" >&2
      exit 1
    fi
  done
}

run_one() {
  local label="$1" rel="$2" name="$3"
  local yaml marker rc=0 report=""
  yaml="$(yaml_path "${rel}" "${name}")"
  marker="${BATCH_DIR}/.marker-${name}"

  # Resume: skip labels already OK in prior results.tsv
  if [[ -n "${RESUME_BATCH}" && -f "${RESUME_BATCH}/results.tsv" ]]; then
    if grep -qE "^${label}\|${name}\|OK\|" "${RESUME_BATCH}/results.tsv" 2>/dev/null; then
      local prev
      prev="$(awk -F'|' -v l="${label}" -v n="${name}" '$1==l && $2==n && $3=="OK" {print $5; exit}' "${RESUME_BATCH}/results.tsv")"
      log "==== SKIP ${label} (resume OK) ===="
      if [[ -n "${prev}" && -f "${prev}/report.md" ]]; then
        echo "${prev}" >>"${REPORT_LIST}"
        echo "${label}|${name}|OK|rc=0|${prev}" >>"${BATCH_DIR}/results.tsv"
      else
        echo "${label}|${name}|OK|rc=0|${prev}" >>"${BATCH_DIR}/results.tsv"
      fi
      return 0
    fi
    # Optional: skip prior FAIL so the suite can continue remaining DBs without re-running
    # a known failure (HAB_RESUME_SKIP_FAILED=1).
    if [[ "${HAB_RESUME_SKIP_FAILED:-0}" == "1" ]] \
        && grep -qE "^${label}\|${name}\|FAIL\|" "${RESUME_BATCH}/results.tsv" 2>/dev/null; then
      log "==== SKIP ${label} (resume prior FAIL; HAB_RESUME_SKIP_FAILED=1) ===="
      echo "${label}|${name}|FAIL|rc=1|resume-skipped:${RESUME_BATCH}" >>"${BATCH_DIR}/results.tsv"
      return 0
    fi
  fi

  log "==== BEGIN ${label} (${name}) ===="
  log "yaml=${yaml}"
  touch "${marker}"
  sleep 1

  if [[ "${ISOLATE_DB}" == "1" ]]; then
    local dbid iso_rc=0
    dbid="$(job_db_id "${name}")"
    if [[ -z "${dbid}" ]]; then
      log "ERROR: cannot map ${name} to a database id for isolation"
      echo "${label}|${name}|FAIL|rc=2|" >>"${BATCH_DIR}/results.tsv"
      return 2
    fi
    log "isolate round db=${dbid} (stop other databases)"
    if [[ "${DRY_RUN}" -eq 1 ]]; then
      bash "${ROOT}/scripts/lab/isolate-round-db.sh" --db "${dbid}" --dry-run
    else
      bash "${ROOT}/scripts/lab/isolate-round-db.sh" --db "${dbid}"
    fi
    iso_rc=$?
    if [[ "${iso_rc}" -ne 0 ]]; then
      log "ERROR: isolate ${dbid} failed (rc=${iso_rc})"
      echo "${label}|${name}|FAIL|rc=${iso_rc}|" >>"${BATCH_DIR}/results.tsv"
      return "${iso_rc}"
    fi
  fi

  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would run ${yaml}"
    echo "${label}|${name}|DRY|rc=0|" >>"${BATCH_DIR}/results.tsv"
    return 0
  fi

  # Keep set +e for the whole job: enabling set -e before "return 1" makes the
  # suite shell exit on FAIL (bash set -e + failing function return), aborting
  # CONTINUE_ON_ERROR after the first failed experiment.
  set +e
  ( cd "${RUN_DIR}" && ./runExperiment.sh "${yaml}" )
  rc=$?

  if [[ "${rc}" -ne 0 ]]; then
    log "ERROR: ${label} experiment exit=${rc}"
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"${BATCH_DIR}/results.tsv"
    return "${rc}"
  fi

  if report="$(find_report_dir "${name}" "${marker}")"; then
    log "report: ${report}"
    if ! check_report_artifacts "${report}" "${name}"; then
      if [[ "${REQUIRE_REPORT_GATE}" == "1" ]]; then
        log "ERROR: ${label} report gate failed (not counted as OK)"
        echo "${label}|${name}|FAIL|rc=2|${report}" >>"${BATCH_DIR}/results.tsv"
        return 2
      fi
    fi
    echo "${report}" >>"${REPORT_LIST}"
    echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
  else
    # Offline regen fallback when auto report failed (e.g. JVM spawn helper).
    local rj gen outdir
    rj="$(ls -dt "${RUN_DIR}"/habench-results/"${name}"-_*/report.json 2>/dev/null | head -1 || true)"
    # also match timestamp suffix pattern
    if [[ -z "${rj}" ]]; then
      rj="$(ls -dt "${RUN_DIR}"/habench-results/"${name}"*_*/report.json 2>/dev/null | head -1 || true)"
    fi
    gen="$("${ROOT}/scripts/resolve-ha-report.sh" generate_ha_report.py 2>/dev/null || true)"
    if [[ -n "${rj}" && -f "${rj}" && -n "${gen}" && -f "${gen}" ]]; then
      outdir="${REPORTS_DIR}/${name}-$(date +%Y%m%d%H%M%S)-regen"
      mkdir -p "${outdir}"
      python3 "${gen}" --from-json "${rj}" --experiment-yaml "${yaml}" \
        --collect-hw --kwbase-home /data/fyx/kaiwudb -o "${outdir}/report.md"
      local grc=$?
      if [[ "${grc}" -eq 0 && -f "${outdir}/report.md" ]]; then
        log "report (offline regen): ${outdir}"
        if ! check_report_artifacts "${outdir}" "${name}"; then
          if [[ "${REQUIRE_REPORT_GATE}" == "1" ]]; then
            echo "${label}|${name}|FAIL|rc=2|${outdir}" >>"${BATCH_DIR}/results.tsv"
            return 2
          fi
        fi
        echo "${outdir}" >>"${REPORT_LIST}"
        echo "${label}|${name}|OK|rc=0|${outdir}" >>"${BATCH_DIR}/results.tsv"
        log "==== END ${label} ===="
        return 0
      fi
    fi
    log "WARN: ${label} finished but report.md not found under ${REPORTS_DIR}/${name}-*"
    # Flow: OK_NO_REPORT must never count as success
    echo "${label}|${name}|OK_NO_REPORT|rc=1|" >>"${BATCH_DIR}/results.tsv"
    return 1
  fi
  log "==== END ${label} ===="
  return 0
}

collect_existing_reports() {
  : >"${BATCH_DIR}/results.tsv"
  : >"${REPORT_LIST}"
  local entry label rel name report missing=0
  for entry in "${JOBS[@]}"; do
    IFS='|' read -r label rel name <<<"${entry}"
    if report="$(latest_report_dir "${name}")"; then
      log "found ${label}: ${report}"
      echo "${report}" >>"${REPORT_LIST}"
      echo "${label}|${name}|OK|rc=0|${report}" >>"${BATCH_DIR}/results.tsv"
      check_report_artifacts "${report}" "${name}" || true
    else
      log "MISSING report for ${label} (${name}-*)"
      echo "${label}|${name}|MISSING|rc=0|" >>"${BATCH_DIR}/results.tsv"
      missing=$((missing + 1))
    fi
  done
  return "${missing}"
}

build_compare() {
  local suite_name="$1"
  local expected_jobs="${2:-0}"
  if [[ "${NO_COMPARE}" -eq 1 || "${DRY_RUN}" -eq 1 ]]; then
    log "skip compare"
    return 0
  fi
  if [[ ! -s "${REPORT_LIST}" ]]; then
    log "WARN: no report dirs; skip compare"
    return 0
  fi

  local labels=() inputs=()
  local label name status _rc report
  local ok_count=0
  while IFS='|' read -r label name status _rc report; do
    if [[ "${status}" == "OK" && -n "${report}" ]]; then
      labels+=("${label}")
      inputs+=("${report}")
      ok_count=$((ok_count + 1))
    fi
  done <"${BATCH_DIR}/results.tsv"

  if [[ "${REQUIRE_COMPLETE}" == "1" && "${expected_jobs}" -gt 0 && "${ok_count}" -ne "${expected_jobs}" ]]; then
    log "PARTIAL suite ${suite_name}: ok=${ok_count} expected=${expected_jobs} — skip compare (require-complete)"
    echo "PARTIAL" >"${BATCH_DIR}/suite-status.txt"
    echo "partial=1 ok=${ok_count} expected=${expected_jobs}" >>"${BATCH_DIR}/SUMMARY.txt" || true
    return 2
  fi

  if [[ "${#inputs[@]}" -lt 2 ]]; then
    log "WARN: fewer than 2 OK reports; skip compare (single report still kept)"
    return 0
  fi

  if [[ "${expected_jobs}" -gt 0 && "${ok_count}" -lt "${expected_jobs}" ]]; then
    log "WARN: compare will be incomplete (${ok_count}/${expected_jobs} OK) — read results.tsv before publish"
    echo "PARTIAL" >"${BATCH_DIR}/suite-status.txt"
  else
    echo "COMPLETE" >"${BATCH_DIR}/suite-status.txt"
  fi

  local out="${REPORTS_DIR}/compare-a-${suite_name}-$(date +%Y%m%d-%H%M%S)"
  local IFS_SAVE="${IFS}" inputs_csv labels_csv
  IFS=','; inputs_csv="${inputs[*]}"; labels_csv="${labels[*]}"; IFS="${IFS_SAVE}"

  log "generating compare (${#inputs[@]} dbs) -> ${out}"
  python3 "${COMPARE_SCRIPT}" \
    --inputs "${inputs_csv}" \
    --labels "${labels_csv}" \
    --overlay \
    -o "${out}"

  echo "${out}" >"${BATCH_DIR}/compare-out.txt"
  log "compare.md:   ${out}/compare.md"
  log "compare.html: ${out}/compare.html"
  # index pointer for the suite
  printf '%s\n' "${out}" >>"${ROOT}/generated/batch/a-suite-latest-compares.txt"
}

run_suite_once() {
  local suite_name="$1"
  load_jobs "${suite_name}"
  BATCH_ID="$(date +%Y%m%d-%H%M%S)"
  BATCH_DIR="${ROOT}/generated/batch/a-${suite_name}-${BATCH_ID}"
  mkdir -p "${BATCH_DIR}"
  LOG_FILE="${BATCH_DIR}/batch.log"
  REPORT_LIST="${BATCH_DIR}/report-dirs.txt"
  : >"${REPORT_LIST}"
  : >"${BATCH_DIR}/results.tsv"

  log "---- suite ${suite_name}: ${#JOBS[@]} jobs → ${BATCH_DIR} ----"
  log "cgroup_profile=${HAB_CGROUP_PROFILE:-<unset>}"
  log "continue_on_error=${CONTINUE_ON_ERROR} resume_batch=${RESUME_BATCH:--} preflight=${DO_PREFLIGHT} report_gate=${REQUIRE_REPORT_GATE} require_complete=${REQUIRE_COMPLETE}"
  preflight_jobs

  if [[ "${DO_PREFLIGHT}" == "1" && "${COMPARE_ONLY}" -ne 1 && "${DRY_RUN}" -ne 1 ]]; then
    local pf_args=(--base)
    [[ -n "${PREFLIGHT_PROFILE}" ]] && pf_args+=(--profile "${PREFLIGHT_PROFILE}")
    # Map suite jobs → --db list (best-effort)
    local dbs=() entry _l _rel jname
    for entry in "${JOBS[@]}"; do
      IFS='|' read -r _l _rel jname <<<"${entry}"
      case "${jname}" in
        *postgresql*) dbs+=("postgresql") ;;
        *mysql*) dbs+=("mysql") ;;
        *tidb*) dbs+=("tidb") ;;
        *kaiwudb*) dbs+=("kaiwudb") ;;
        *oceanbase*) dbs+=("oceanbase") ;;
        *cockroach*) dbs+=("cockroachdb") ;;
        *yugabyte*) dbs+=("yugabyte") ;;
      esac
    done
    if [[ "${#dbs[@]}" -gt 0 ]]; then
      local uniq
      uniq="$(printf '%s\n' "${dbs[@]}" | awk '!a[$0]++' | paste -sd, -)"
      pf_args+=(--db "${uniq}")
    fi
    set +e
    hab_bench_preflight "${pf_args[@]}"
    local pfrc=$?
    set -e
    if [[ "${pfrc}" -ne 0 ]]; then
      log "ERROR: bench preflight failed — refuse suite ${suite_name} (flow step 2)"
      echo "suite=${suite_name}" >"${BATCH_DIR}/SUMMARY.txt"
      echo "preflight=FAIL" >>"${BATCH_DIR}/SUMMARY.txt"
      echo "PARTIAL" >"${BATCH_DIR}/suite-status.txt"
      return 1
    fi
  fi

  local fails=0
  if [[ "${COMPARE_ONLY}" -eq 1 ]]; then
    set +e
    collect_existing_reports
    fails=$?
    set -e
  else
    ensure_ui
    local entry label rel name rc
    # Keep -e off for the whole job loop: ignored-SIGPIPE + broken tee pipe can
    # make bare log/echo fail and abort the suite before "continue after".
    set +e
    for entry in "${JOBS[@]}"; do
      IFS='|' read -r label rel name <<<"${entry}"
      run_one "${label}" "${rel}" "${name}"
      rc=$?
      if [[ "${rc}" -ne 0 ]]; then
        fails=$((fails + 1))
        if [[ "${CONTINUE_ON_ERROR}" == "0" ]]; then
          log "fail-fast: stopping after ${label}"
          break
        fi
        log "continue after ${label} failure (fails=${fails})"
      fi
    done
    set -e
  fi

  local cmp_rc=0
  set +e
  build_compare "${suite_name}" "${#JOBS[@]}"
  cmp_rc=$?
  set -e
  {
    echo "suite=${suite_name}"
    echo "batch_dir=${BATCH_DIR}"
    echo "failures=${fails}"
    echo "jobs=${#JOBS[@]}"
    echo "require_complete=${REQUIRE_COMPLETE}"
    echo "report_gate=${REQUIRE_REPORT_GATE}"
    [[ -f "${BATCH_DIR}/suite-status.txt" ]] && echo "status=$(cat "${BATCH_DIR}/suite-status.txt")"
    [[ -f "${BATCH_DIR}/compare-out.txt" ]] && echo "compare=$(cat "${BATCH_DIR}/compare-out.txt")"
  } >"${BATCH_DIR}/SUMMARY.txt" || true
  log "suite ${suite_name} done fails=${fails} cmp_rc=${cmp_rc} summary=${BATCH_DIR}/SUMMARY.txt" || true
  if [[ "${fails}" -gt 0 || "${cmp_rc}" -ne 0 ]]; then
    return 1
  fi
  if [[ "${REQUIRE_COMPLETE}" == "1" ]] && ! hab_suite_is_complete "${BATCH_DIR}/results.tsv" "${#JOBS[@]}"; then
    return 1
  fi
  return 0
}

main() {
  local suites=() total_fails=0 rc
  case "${SUITE}" in
    all) suites=(a1 a2 a3 a4 a5 a6) ;;
    a1|a2|a3|a4|a5|a6|a7|a7s34|a8) suites=("${SUITE}") ;;
    *)
      echo "ERROR: unknown suite '${SUITE}' (a1|a2|a3|a4|a5|a6|a7|a7s34|a8|all)" >&2
      exit 2
      ;;
  esac

  mkdir -p "${ROOT}/generated/batch"
  : >"${ROOT}/generated/batch/a-suite-latest-compares.txt"
  MASTER_LOG="${ROOT}/generated/batch/a-suite-${SUITE}-$(date +%Y%m%d-%H%M%S).log"
  # tee via process-substitution + pipefail can SIGPIPE-kill the suite after a
  # failed job (stdout closed); ignore PIPE and disable pipefail for logging.
  trap '' PIPE
  set +o pipefail
  exec > >(tee -a "${MASTER_LOG}") 2>&1

  log "A formal batch start suite=${SUITE} dry_run=${DRY_RUN} compare_only=${COMPARE_ONLY}"
  log "master_log=${MASTER_LOG}"

  local s
  for s in "${suites[@]}"; do
    set +e
    run_suite_once "${s}"
    rc=$?
    set -e
    total_fails=$((total_fails + rc)) || true
  done

  log "A formal batch complete suite=${SUITE} total_fails=${total_fails}" || true
  if [[ -s "${ROOT}/generated/batch/a-suite-latest-compares.txt" ]]; then
    log "compare outputs:" || true
    sed 's/^/  /' "${ROOT}/generated/batch/a-suite-latest-compares.txt" || true
  fi
  [[ "${total_fails}" -eq 0 ]] || exit 1
}

main
