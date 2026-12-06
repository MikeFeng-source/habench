#!/usr/bin/env bash
# Database evaluation preflight (流程图步骤 1 / 4，不含 2a 重装本身).
#
# Extends connectivity with bench-gate checks:
#   - SSH + host-metrics writability
#   - data_paths exist + du readable
#   - optional cgroup attach/profile match
#   - version probe, max_connections / OB memory hints
#   - disk free headroom, local Java 17 tip
#   - CRDB organization/license probe (best-effort)
#
# Usage:
#   ./scripts/lab/check-bench-preflight.sh
#   ./scripts/lab/check-bench-preflight.sh --base          # also run check-7db-lab --process --cluster
#   ./scripts/lab/check-bench-preflight.sh --profile medium-8c32g
#   ./scripts/lab/check-bench-preflight.sh --db postgresql,mysql --min-disk-gb 50
#   ./scripts/lab/check-bench-preflight.sh --strict-cgroup # FAIL if profile mismatch / procs=0
#
# Env:
#   SSH_USER / SSH_PORT / HAB_CGROUP_PROFILE / HAB_CGROUP_REMOTE_DIR
#   MYSQL_* / PG_* / OB_* / YB_* / CRDB_USER (default root)
#   MIN_DISK_GB (default 80)
#   Secrets: config/lab.env (see config/lab.env.example)
#
# Exit 0 only when fail=0 (WARN does not fail unless noted).
# IMPORTANT: run outside Cursor sandbox (host netns for 10.110.105.x).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# skill copy → walk up to repo root (pom.xml)
ROOT="${SCRIPT_DIR}"
while [[ "${ROOT}" != "/" && ! -f "${ROOT}/pom.xml" ]]; do ROOT="$(dirname "${ROOT}")"; done
[[ -f "${ROOT}/pom.xml" ]] || { echo "ERROR: repo root not found from ${SCRIPT_DIR}" >&2; exit 2; }
BASE_CHECK="${ROOT}/scripts/lab/check-7db-lab.sh"
# shellcheck source=lib/lab-env.sh
. "${ROOT}/scripts/lab/lib/lab-env.sh"
hab_load_lab_env

SSH_USER="${SSH_USER:-root}"
SSH_PORT="${SSH_PORT:-${HAB_SSH_PORT:-2233}}"
REMOTE_CG="${HAB_CGROUP_REMOTE_DIR:-/data/fyx/habench/cgroup}"
PROFILE="${HAB_CGROUP_PROFILE:-}"
MIN_DISK_GB="${MIN_DISK_GB:-80}"
SUT_THREADS_HINT="${SUT_THREADS_HINT:-80}"

DO_BASE=0
STRICT_CGROUP=0
ONLY_DBS=""

HOSTS=(10.110.105.75 10.110.105.76 10.110.105.77)
H75="10.110.105.75"

MYSQL_USER="${MYSQL_USER:-root}"
MYSQL_PASS="${MYSQL_PASS:-root}"
PG_USER="${PG_USER:-postgres}"
PG_PASS="${PG_PASS:-postgres}"
OB_USER="${OB_USER:-root@sys}"
OB_PASS="${OB_PASS:-${HAB_OB_PASSWORD:-}}"
YB_USER="${YB_USER:-yugabyte}"
YB_PASS="${YB_PASS:-yugabyte}"
CRDB_USER="${CRDB_USER:-root}"

# db|topology|primary_host:port|sql_kind|data_paths (comma-separated)
# topology: single | dist
DB_SPECS=(
  "postgresql|single|${H75}:5432|pg|/data/fyx/ssd/postgres"
  "mysql|single|${H75}:3306|mysql|/data/fyx/ssd/mysql-data"
  "tidb|dist|${H75}:4000|mysql|/data/fyx/ssd/tidb_data"
  "kaiwudb|dist|${H75}:26267|pg|/data/fyx/ssd/kaiwudb"
  "oceanbase|dist|${H75}:2881|mysql|/data/fyx/ssd/oceanbase/data/sstable,/data/fyx/ssd/oceanbase/data/slog"
  "cockroachdb|dist|${H75}:26367|pg|/data/fyx/ssd/cockroachdb"
  "yugabyte|dist|${H75}:5433|pg|/data/fyx/ssd/yugabyte"
)

usage() {
  sed -n '2,28p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --base) DO_BASE=1; shift ;;
    --strict-cgroup) STRICT_CGROUP=1; shift ;;
    --profile)
      PROFILE="${2:-}"
      [[ -n "${PROFILE}" ]] || { echo "ERROR: --profile needs name" >&2; exit 2; }
      shift 2
      ;;
    --min-disk-gb)
      MIN_DISK_GB="${2:-}"
      shift 2
      ;;
    --db)
      ONLY_DBS="${2:-}"
      [[ -n "${ONLY_DBS}" ]] || { echo "ERROR: --db needs list" >&2; exit 2; }
      shift 2
      ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

want_db() {
  local id="$1"
  [[ -z "${ONLY_DBS}" ]] && return 0
  [[ ",${ONLY_DBS}," == *",${id},"* ]]
}

ok=0
fail=0
warn=0
skip=0

pass() { echo "OK    $*"; ok=$((ok + 1)); }
bad()  { echo "FAIL  $*" >&2; fail=$((fail + 1)); }
soft() { echo "WARN  $*"; warn=$((warn + 1)); }
note() { echo "SKIP  $*"; skip=$((skip + 1)); }

ssh_run() {
  local host="$1"
  shift
  ssh -p "${SSH_PORT}" -o ConnectTimeout=5 -o BatchMode=yes -o StrictHostKeyChecking=no \
    "${SSH_USER}@${host}" "$@"
}

warn_if_sandboxed() {
  if [[ -r /proc/1/ns/net && -r /proc/self/ns/net ]]; then
    local host_ns self_ns
    host_ns="$(readlink /proc/1/ns/net 2>/dev/null || true)"
    self_ns="$(readlink /proc/self/ns/net 2>/dev/null || true)"
    if [[ -n "${host_ns}" && -n "${self_ns}" && "${host_ns}" != "${self_ns}" ]]; then
      echo "WARN: not in host netns (Cursor sandbox?). Lab may be unreachable." >&2
    fi
  fi
}

check_ssh_metrics() {
  local host="$1"
  local out
  if ! ssh_run "${host}" 'echo ok' >/dev/null 2>&1; then
    bad "ssh/metrics  ${host}:${SSH_PORT} unreachable"
    return 1
  fi
  set +e
  out=$(ssh_run "${host}" 'tmpdir=$(mktemp -d /tmp/habench-preflight.XXXXXX) && echo test >"$tmpdir/probe" && rm -rf "$tmpdir" && echo ok' 2>&1)
  set -e
  if [[ "${out}" == *ok* ]]; then
    pass "ssh/metrics  ${host} writable (/tmp probe)"
    return 0
  fi
  bad "ssh/metrics  ${host} cannot write probe  ${out}"
  return 1
}

check_data_paths() {
  local db="$1" paths_csv="$2"
  local hosts=("${H75}")
  local topology="$3"
  if [[ "${topology}" == "dist" ]]; then
    hosts=("${HOSTS[@]}")
  fi
  local path host out rc
  IFS=',' read -r -a paths <<<"${paths_csv}"
  for host in "${hosts[@]}"; do
    for path in "${paths[@]}"; do
      [[ -n "${path}" ]] || continue
      set +e
      out=$(ssh_run "${host}" "if [[ -e '${path}' ]]; then du -sb '${path}' 2>/dev/null | awk '{print \$1}'; else echo MISSING; fi" 2>&1)
      rc=$?
      set -e
      if [[ ${rc} -ne 0 ]]; then
        bad "datadir  ${db}  ${host}:${path}  ssh/du failed  ${out}"
        continue
      fi
      if [[ "${out}" == "MISSING" ]]; then
        bad "datadir  ${db}  ${host}:${path}  missing (L2 data_paths)"
        continue
      fi
      if [[ "${out}" =~ ^[0-9]+$ ]]; then
        pass "datadir  ${db}  ${host}:${path}  bytes=${out}"
      else
        soft "datadir  ${db}  ${host}:${path}  unexpected du=${out}"
      fi
    done
  done
}

check_disk_free() {
  local host="$1"
  local out gb
  set +e
  out=$(ssh_run "${host}" "df -BG /data/fyx/ssd 2>/dev/null | awk 'NR==2{gsub(/G/,\"\",\$4); print \$4}'" 2>&1)
  set -e
  if [[ ! "${out}" =~ ^[0-9]+$ ]]; then
    soft "disk  ${host}  cannot read df /data/fyx/ssd (${out})"
    return 0
  fi
  gb="${out}"
  if [[ "${gb}" -lt "${MIN_DISK_GB}" ]]; then
    bad "disk  ${host}  /data/fyx/ssd avail=${gb}G < min=${MIN_DISK_GB}G"
    return 1
  fi
  pass "disk  ${host}  /data/fyx/ssd avail=${gb}G (>=${MIN_DISK_GB}G)"
}

check_cgroup_db() {
  local db="$1"
  local hosts=("${HOSTS[@]}")
  # single-node DBs only need 75
  if [[ "${db}" == "postgresql" || "${db}" == "mysql" ]]; then
    hosts=("${H75}")
  fi
  local host state cpu mem procs
  for host in "${hosts[@]}"; do
    set +e
    state=$(ssh_run "${host}" "
      leaf='${REMOTE_CG%/}/../sys/fs/cgroup/habench/${db}'
      # deployed tree uses system cgroup; prefer standard leaf
      for p in /sys/fs/cgroup/habench/${db} /sys/fs/cgroup/habench/${db}.scope; do
        if [[ -d \"\$p\" ]]; then leaf=\"\$p\"; break; fi
      done
      if [[ ! -d \"\$leaf\" ]]; then echo MISSING; exit 0; fi
      cpu=\$(cat \"\$leaf/cpu.max\" 2>/dev/null || echo '?')
      mem=\$(cat \"\$leaf/memory.max\" 2>/dev/null || echo '?')
      procs=\$(wc -l <\"\$leaf/cgroup.procs\" 2>/dev/null || echo 0)
      echo \"cpu.max=\$cpu memory.max=\$mem procs=\$procs\"
    " 2>&1)
    set -e
    if [[ "${state}" == "MISSING" ]]; then
      if [[ "${STRICT_CGROUP}" -eq 1 || -n "${PROFILE}" ]]; then
        bad "cgroup  ${db}@${host}  leaf missing (apply profile first)"
      else
        soft "cgroup  ${db}@${host}  leaf missing (ok if not using cgroup this run)"
      fi
      continue
    fi
    cpu=$(echo "${state}" | sed -n 's/.*cpu.max=\([^ ]*\).*/\1/p')
    mem=$(echo "${state}" | sed -n 's/.*memory.max=\([^ ]*\).*/\1/p')
    procs=$(echo "${state}" | sed -n 's/.*procs=\([0-9]*\).*/\1/p')
    procs="${procs:-0}"
    if [[ "${procs}" -eq 0 ]]; then
      if [[ "${STRICT_CGROUP}" -eq 1 ]]; then
        bad "cgroup  ${db}@${host}  procs=0 (limits set but DB not attached)"
      else
        soft "cgroup  ${db}@${host}  procs=0 (reattach before Ax)"
      fi
    else
      pass "cgroup  ${db}@${host}  procs=${procs} cpu.max=${cpu} mem=${mem}"
    fi
    if [[ -n "${PROFILE}" ]]; then
      soft "cgroup  ${db}@${host}  target profile=${PROFILE} (hard match: run-a-matrix-all --verify-cgroup)"
    fi
  done
}

pg_query() {
  local host="$1" port="$2" user="$3" pass="$4" db="$5" sql="$6"
  PGPASSWORD="${pass}" PGCONNECT_TIMEOUT=3 \
    timeout 8 psql "host=${host} port=${port} user=${user} dbname=${db} sslmode=disable" -Atc "${sql}" 2>/dev/null
}

mysql_query() {
  local host="$1" port="$2" user="$3" pass="$4" db="$5" sql="$6"
  MYSQL_PWD="${pass}" timeout 8 mysql -h"${host}" -P"${port}" -u"${user}" \
    --connect-timeout=3 --protocol=TCP -N -e "${sql}" "${db}" 2>/dev/null
}

check_pg_caps() {
  local name="$1" host="$2" port="$3" user="$4" pass="$5" db="$6"
  if ! command -v psql >/dev/null 2>&1; then
    note "caps  ${name}  psql missing"
    return 0
  fi
  local ver mc
  ver=$(pg_query "${host}" "${port}" "${user}" "${pass}" "${db}" "SELECT version()" | head -1 || true)
  if [[ -n "${ver}" ]]; then
    pass "version ${name}  ${ver:0:80}"
  else
    soft "version ${name}  empty (report database_version risk)"
  fi
  mc=$(pg_query "${host}" "${port}" "${user}" "${pass}" "${db}" "SHOW max_connections" | head -1 || true)
  if [[ "${mc}" =~ ^[0-9]+$ ]]; then
    if [[ "${mc}" -lt "${SUT_THREADS_HINT}" ]]; then
      bad "conns  ${name}  max_connections=${mc} < sutThreads hint ${SUT_THREADS_HINT}"
    else
      pass "conns  ${name}  max_connections=${mc} (>=${SUT_THREADS_HINT})"
    fi
  else
    soft "conns  ${name}  cannot read max_connections"
  fi
}

check_mysql_caps() {
  local name="$1" host="$2" port="$3" user="$4" pass="$5" db="$6"
  if ! command -v mysql >/dev/null 2>&1; then
    note "caps  ${name}  mysql client missing"
    return 0
  fi
  local ver mc
  ver=$(mysql_query "${host}" "${port}" "${user}" "${pass}" "${db}" "SELECT VERSION()" | head -1 || true)
  if [[ -n "${ver}" ]]; then
    pass "version ${name}  ${ver}"
  else
    soft "version ${name}  empty"
  fi
  mc=$(mysql_query "${host}" "${port}" "${user}" "${pass}" "${db}" "SHOW VARIABLES LIKE 'max_connections'" | awk '{print $2}' | head -1 || true)
  if [[ "${mc}" =~ ^[0-9]+$ ]]; then
    if [[ "${mc}" -lt "${SUT_THREADS_HINT}" ]]; then
      bad "conns  ${name}  max_connections=${mc} < sutThreads hint ${SUT_THREADS_HINT}"
    else
      pass "conns  ${name}  max_connections=${mc} (>=${SUT_THREADS_HINT})"
    fi
  else
    soft "conns  ${name}  cannot read max_connections"
  fi
}

check_ob_memory() {
  local host="$1"
  if ! command -v mysql >/dev/null 2>&1; then
    note "ob-mem  mysql client missing"
    return 0
  fi
  local out
  out=$(mysql_query "${host}" 2881 "${OB_USER}" "${OB_PASS}" oceanbase \
    "SELECT /*+ READ_CONSISTENCY(WEAK) */ VALUE FROM oceanbase.__all_virtual_sys_parameter_stat WHERE NAME='memory_limit' LIMIT 1" 2>/dev/null | head -1 || true)
  if [[ -z "${out}" ]]; then
    # fallback: tenant tip
    out=$(mysql_query "${host}" 2881 "${OB_USER}" "${OB_PASS}" oceanbase \
      "SHOW PARAMETERS LIKE 'memory_limit'" 2>/dev/null | head -1 || true)
  fi
  if [[ -n "${out}" ]]; then
    pass "ob-mem  ${host}  memory_limit tip: ${out:0:60}"
  else
    soft "ob-mem  ${host}  cannot read memory_limit — confirm tenant RAM before wh100 load"
  fi
}

check_crdb_license() {
  local host="$1" port="$2"
  if ! command -v psql >/dev/null 2>&1; then
    note "crdb-lic  psql missing"
    return 0
  fi
  local org lic
  org=$(pg_query "${host}" "${port}" "${CRDB_USER}" "" defaultdb "SHOW CLUSTER SETTING cluster.organization" 2>/dev/null | head -1 || true)
  lic=$(pg_query "${host}" "${port}" "${CRDB_USER}" "" defaultdb "SHOW CLUSTER SETTING enterprise.license" 2>/dev/null | head -1 || true)
  if [[ -z "${org}" && -z "${lic}" ]]; then
    soft "crdb-lic  ${host}:${port}  cannot read license settings — high-fail risk on stress"
    return 0
  fi
  if [[ -z "${lic}" || "${lic}" == "NULL" || "${lic}" == "" ]]; then
    soft "crdb-lic  ${host}:${port}  enterprise.license empty/unset (org=${org:-none})"
  else
    pass "crdb-lic  ${host}:${port}  license present (org=${org:-none})"
  fi
}

check_local_java() {
  local ver
  if ! command -v java >/dev/null 2>&1; then
    soft "java  not on PATH (driver host should use Java 17 for runExperiment)"
    return 0
  fi
  ver=$(java -version 2>&1 | head -1 || true)
  if echo "${ver}" | grep -qE '"1?7[\.\"]|version \"17'; then
    pass "java  ${ver}"
  else
    soft "java  ${ver} — prefer Java 17 (report spawn / D13)"
  fi
}

# ---------- main ----------
warn_if_sandboxed
echo "=== bench preflight ($(date '+%F %T %z')) ==="
echo "hosts=${HOSTS[*]} filter=${ONLY_DBS:-all} profile=${PROFILE:-none} min_disk_gb=${MIN_DISK_GB} strict_cgroup=${STRICT_CGROUP} base=${DO_BASE}"
echo

if [[ "${DO_BASE}" -eq 1 ]]; then
  echo "---- base: check-7db-lab --process --cluster ----"
  if [[ ! -x "${BASE_CHECK}" ]]; then
    bad "base script missing: ${BASE_CHECK}"
  else
    set +e
    if [[ -n "${ONLY_DBS}" ]]; then
      "${BASE_CHECK}" --process --cluster --db "${ONLY_DBS}"
    else
      "${BASE_CHECK}" --process --cluster
    fi
    brc=$?
    set -e
    if [[ ${brc} -eq 0 ]]; then
      pass "base  check-7db-lab exit=0"
    else
      bad "base  check-7db-lab exit=${brc}"
    fi
  fi
  echo
fi

echo "---- driver host ----"
check_local_java
echo

echo "---- SSH / host-metrics channel ----"
for h in "${HOSTS[@]}"; do
  check_ssh_metrics "$h" || true
done
echo

echo "---- disk headroom (/data/fyx/ssd) ----"
for h in "${HOSTS[@]}"; do
  check_disk_free "$h" || true
done
echo

for spec in "${DB_SPECS[@]}"; do
  IFS='|' read -r db topology endpoint sql_kind paths <<<"${spec}"
  want_db "${db}" || continue
  host="${endpoint%%:*}"
  port="${endpoint##*:}"
  echo "---- ${db} (${topology}) ----"

  check_data_paths "${db}" "${paths}" "${topology}" || true
  check_cgroup_db "${db}" || true

  case "${db}" in
    postgresql)
      check_pg_caps postgresql "${host}" "${port}" "${PG_USER}" "${PG_PASS}" postgres || true
      ;;
    mysql)
      check_mysql_caps mysql "${host}" "${port}" "${MYSQL_USER}" "${MYSQL_PASS}" test || true
      ;;
    tidb)
      check_mysql_caps tidb "${host}" "${port}" root "" test || true
      ;;
    kaiwudb)
      check_pg_caps kaiwudb "${host}" "${port}" root "" defaultdb || true
      ;;
    oceanbase)
      check_mysql_caps oceanbase "${host}" "${port}" "${OB_USER}" "${OB_PASS}" test || true
      check_ob_memory "${host}" || true
      ;;
    cockroachdb)
      check_pg_caps cockroachdb "${host}" "${port}" "${CRDB_USER}" "" defaultdb || true
      check_crdb_license "${host}" "${port}" || true
      ;;
    yugabyte)
      check_pg_caps yugabyte "${host}" "${port}" "${YB_USER}" "${YB_PASS}" yugabyte || true
      ;;
  esac
  echo
done

echo "=== summary: ok=${ok} fail=${fail} warn=${warn} skip=${skip} ==="
echo "note: WARN = soft; FAIL blocks Ax. Init/reinstall (flow 2a) is out of scope here."
if [[ "${fail}" -gt 0 ]]; then
  exit 1
fi
exit 0
