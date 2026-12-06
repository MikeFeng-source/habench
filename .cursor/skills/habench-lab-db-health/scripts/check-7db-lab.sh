#!/usr/bin/env bash
# Lab 7-DB self-check on 10.110.105.75 / .76 / .77
#
# Covers:
#   Single-node (75 only): PostgreSQL :5432, MySQL :3306
#   Distributed (75/76/77): TiDB, KaiwuDB, OceanBase, CockroachDB, Yugabyte
#   Optional: SSH process presence, TiDB PD store health
#
# Usage:
#   ./scripts/lab/check-7db-lab.sh
#   ./scripts/lab/check-7db-lab.sh --tcp-only
#   ./scripts/lab/check-7db-lab.sh --no-ssh
#   ./scripts/lab/check-7db-lab.sh --process
#   ./scripts/lab/check-7db-lab.sh --cluster
#   ./scripts/lab/check-7db-lab.sh --db postgresql,mysql,tidb
#
# Env overrides:
#   SSH_USER / SSH_PORT / TCP_TIMEOUT_SEC / SQL_TIMEOUT_SEC
#   MYSQL_PASS / PG_PASS / OB_USER / OB_PASS / YB_PASS
#   Secrets: copy config/lab.env.example → config/lab.env (gitignored)
#
# Exit 0 only when all selected checks pass.
# IMPORTANT: run outside Cursor agent sandbox (needs host netns for 10.110.105.x).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
# skill copy → walk up to repo root (pom.xml)
ROOT="${SCRIPT_DIR}"
while [[ "${ROOT}" != "/" && ! -f "${ROOT}/pom.xml" ]]; do ROOT="$(dirname "${ROOT}")"; done
[[ -f "${ROOT}/pom.xml" ]] || { echo "ERROR: repo root not found from ${SCRIPT_DIR}" >&2; exit 2; }
# shellcheck source=lib/lab-env.sh
. "${ROOT}/scripts/lab/lib/lab-env.sh"
hab_load_lab_env

SSH_USER="${SSH_USER:-root}"
SSH_PORT="${SSH_PORT:-${HAB_SSH_PORT:-2233}}"
TCP_TIMEOUT_SEC="${TCP_TIMEOUT_SEC:-3}"
SQL_TIMEOUT_SEC="${SQL_TIMEOUT_SEC:-8}"
DO_TCP=1
DO_SQL=1
DO_SSH=1
DO_PROCESS=0
DO_CLUSTER=0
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

usage() {
  sed -n '2,24p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --tcp-only) DO_SQL=0; DO_SSH=0; DO_PROCESS=0; DO_CLUSTER=0; shift ;;
    --no-sql) DO_SQL=0; shift ;;
    --no-ssh) DO_SSH=0; DO_PROCESS=0; DO_CLUSTER=0; shift ;;
    --process) DO_PROCESS=1; shift ;;
    --cluster) DO_CLUSTER=1; shift ;;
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
skip=0

pass() { echo "OK    $*"; ok=$((ok + 1)); }
bad()  { echo "FAIL  $*" >&2; fail=$((fail + 1)); }
note() { echo "SKIP  $*"; skip=$((skip + 1)); }

warn_if_sandboxed() {
  if [[ -r /proc/1/ns/net && -r /proc/self/ns/net ]]; then
    local host_ns self_ns
    host_ns="$(readlink /proc/1/ns/net 2>/dev/null || true)"
    self_ns="$(readlink /proc/self/ns/net 2>/dev/null || true)"
    if [[ -n "${host_ns}" && -n "${self_ns}" && "${host_ns}" != "${self_ns}" ]]; then
      echo "WARN: not in host netns (Cursor sandbox?). Lab 10.110.105.x may be unreachable." >&2
      echo "WARN: re-run in a system terminal: $0 $*" >&2
    fi
  fi
}

check_tcp() {
  local name="$1" host="$2" port="$3"
  if timeout "${TCP_TIMEOUT_SEC}" bash -c "echo >/dev/tcp/${host}/${port}" 2>/dev/null; then
    pass "tcp  ${name}  ${host}:${port}"
    return 0
  fi
  bad "tcp  ${name}  ${host}:${port}"
  return 1
}

check_ssh() {
  local host="$1"
  if ssh -p "${SSH_PORT}" -o ConnectTimeout=5 -o BatchMode=yes -o StrictHostKeyChecking=no \
      "${SSH_USER}@${host}" 'echo ok' >/dev/null 2>&1; then
    pass "ssh  ${SSH_USER}@${host}:${SSH_PORT}"
    return 0
  fi
  bad "ssh  ${SSH_USER}@${host}:${SSH_PORT}"
  return 1
}

ssh_run() {
  local host="$1"
  shift
  ssh -p "${SSH_PORT}" -o ConnectTimeout=5 -o BatchMode=yes -o StrictHostKeyChecking=no \
    "${SSH_USER}@${host}" "$@"
}

check_mysql_sql() {
  local name="$1" host="$2" port="$3" user="$4" pass="$5" db="$6"
  if ! command -v mysql >/dev/null 2>&1; then
    note "sql  ${name}  mysql client missing (${host}:${port})"
    return 0
  fi
  local out rc=0
  set +e
  out=$(
    MYSQL_PWD="${pass}" timeout "${SQL_TIMEOUT_SEC}" mysql \
      -h"${host}" -P"${port}" -u"${user}" \
      --connect-timeout="${TCP_TIMEOUT_SEC}" \
      --protocol=TCP \
      -N -e "SELECT 1" "${db}" 2>&1
  )
  rc=$?
  set -e
  if [[ ${rc} -eq 0 && "${out}" == *1* ]]; then
    pass "sql  ${name}  ${host}:${port} (SELECT 1)"
    return 0
  fi
  bad "sql  ${name}  ${host}:${port}  rc=${rc}  ${out}"
  return 1
}

check_pg_sql() {
  local name="$1" host="$2" port="$3" user="$4" pass="$5" db="$6"
  if ! command -v psql >/dev/null 2>&1; then
    note "sql  ${name}  psql missing (${host}:${port})"
    return 0
  fi
  local out rc=0
  set +e
  out=$(
    PGPASSWORD="${pass}" PGCONNECT_TIMEOUT="${TCP_TIMEOUT_SEC}" \
      timeout "${SQL_TIMEOUT_SEC}" psql \
      "host=${host} port=${port} user=${user} dbname=${db} sslmode=disable" \
      -Atc 'SELECT 1' 2>&1
  )
  rc=$?
  set -e
  if [[ ${rc} -eq 0 && "${out}" == "1" ]]; then
    pass "sql  ${name}  ${host}:${port} (SELECT 1)"
    return 0
  fi
  bad "sql  ${name}  ${host}:${port}  rc=${rc}  ${out}"
  return 1
}

# Expect at least one matching process line on remote host.
check_proc() {
  local name="$1" host="$2" pattern="$3"
  local out
  set +e
  out=$(ssh_run "${host}" "pgrep -af '${pattern}' 2>/dev/null | grep -v 'pgrep -af' | head -3" 2>&1)
  set -e
  if [[ -n "${out}" ]]; then
    pass "proc ${name}  ${host}  (~ $(echo "${out}" | head -1 | awk '{print $1,$2}'))"
    return 0
  fi
  bad "proc ${name}  ${host}  pattern=${pattern}"
  return 1
}

check_tidb_pd_stores() {
  local url="http://${H75}:2379/pd/api/v1/stores"
  local out
  if ! command -v curl >/dev/null 2>&1; then
    note "cluster tidb  curl missing"
    return 0
  fi
  set +e
  out=$(timeout "${SQL_TIMEOUT_SEC}" curl -sf "${url}" 2>&1)
  local rc=$?
  set -e
  if [[ ${rc} -ne 0 ]]; then
    bad "cluster tidb  PD stores unreachable (${url})"
    return 1
  fi
  local up
  up=$(python3 -c '
import json,sys
d=json.load(sys.stdin)
stores=d.get("stores") or []
up=sum(1 for s in stores if (s.get("store") or {}).get("state_name")=="Up")
print(f"{up}/{len(stores)}")
' <<<"${out}" 2>/dev/null || echo "?")
  if [[ "${up}" == "3/3" ]]; then
    pass "cluster tidb  PD stores Up=${up}"
    return 0
  fi
  bad "cluster tidb  PD stores Up=${up} (want 3/3)"
  return 1
}

warn_if_sandboxed "$@"

echo "=== 7-DB lab self-check ($(date '+%F %T %z')) ==="
echo "hosts=${HOSTS[*]}  tcp=${DO_TCP} sql=${DO_SQL} ssh=${DO_SSH} process=${DO_PROCESS} cluster=${DO_CLUSTER} filter=${ONLY_DBS:-all}"
echo

# ---------- PostgreSQL (75) ----------
if want_db postgresql || want_db postgres; then
  echo "-- PostgreSQL (75:5432) --"
  if [[ "${DO_TCP}" -eq 1 ]]; then
    check_tcp postgresql "${H75}" 5432 || true
  fi
  if [[ "${DO_SQL}" -eq 1 ]]; then
    check_pg_sql postgresql "${H75}" 5432 "${PG_USER}" "${PG_PASS}" postgres || true
  fi
  echo
fi

# ---------- MySQL (75) ----------
if want_db mysql; then
  echo "-- MySQL (75:3306) --"
  if [[ "${DO_TCP}" -eq 1 ]]; then
    check_tcp mysql "${H75}" 3306 || true
  fi
  if [[ "${DO_SQL}" -eq 1 ]]; then
    check_mysql_sql mysql "${H75}" 3306 "${MYSQL_USER}" "${MYSQL_PASS}" test || true
  fi
  echo
fi

# ---------- TiDB ----------
if want_db tidb; then
  echo "-- TiDB (4000) --"
  if [[ "${DO_TCP}" -eq 1 ]]; then
    for h in "${HOSTS[@]}"; do check_tcp tidb "$h" 4000 || true; done
  fi
  if [[ "${DO_SQL}" -eq 1 ]]; then
    for h in "${HOSTS[@]}"; do check_mysql_sql tidb "$h" 4000 root "" test || true; done
  fi
  echo
fi

# ---------- KaiwuDB ----------
if want_db kaiwudb; then
  echo "-- KaiwuDB (26267/26268/26269) --"
  local_ports=(26267 26268 26269)
  if [[ "${DO_TCP}" -eq 1 ]]; then
    i=0
    for h in "${HOSTS[@]}"; do
      check_tcp kaiwudb "$h" "${local_ports[$i]}" || true
      i=$((i + 1))
    done
  fi
  if [[ "${DO_SQL}" -eq 1 ]]; then
    i=0
    for h in "${HOSTS[@]}"; do
      check_pg_sql kaiwudb "$h" "${local_ports[$i]}" root "" defaultdb || true
      i=$((i + 1))
    done
  fi
  echo
fi

# ---------- OceanBase ----------
if want_db oceanbase; then
  echo "-- OceanBase (2881) --"
  if [[ "${DO_TCP}" -eq 1 ]]; then
    for h in "${HOSTS[@]}"; do check_tcp oceanbase "$h" 2881 || true; done
  fi
  if [[ "${DO_SQL}" -eq 1 ]]; then
    for h in "${HOSTS[@]}"; do
      check_mysql_sql oceanbase "$h" 2881 "${OB_USER}" "${OB_PASS}" test || true
    done
  fi
  echo
fi

# ---------- CockroachDB ----------
if want_db cockroachdb; then
  echo "-- CockroachDB (26367/26368/26369) --"
  cr_ports=(26367 26368 26369)
  if [[ "${DO_TCP}" -eq 1 ]]; then
    i=0
    for h in "${HOSTS[@]}"; do
      check_tcp cockroachdb "$h" "${cr_ports[$i]}" || true
      i=$((i + 1))
    done
  fi
  if [[ "${DO_SQL}" -eq 1 ]]; then
    i=0
    for h in "${HOSTS[@]}"; do
      check_pg_sql cockroachdb "$h" "${cr_ports[$i]}" root "" defaultdb || true
      i=$((i + 1))
    done
  fi
  echo
fi

# ---------- Yugabyte ----------
if want_db yugabyte; then
  echo "-- Yugabyte YSQL (5433) --"
  if [[ "${DO_TCP}" -eq 1 ]]; then
    for h in "${HOSTS[@]}"; do check_tcp yugabyte "$h" 5433 || true; done
  fi
  if [[ "${DO_SQL}" -eq 1 ]]; then
    for h in "${HOSTS[@]}"; do
      check_pg_sql yugabyte "$h" 5433 "${YB_USER}" "${YB_PASS}" yugabyte || true
    done
  fi
  echo
fi

# ---------- SSH ----------
if [[ "${DO_SSH}" -eq 1 ]]; then
  echo "-- SSH (host metrics :${SSH_PORT}) --"
  for h in "${HOSTS[@]}"; do check_ssh "$h" || true; done
  echo
fi

# ---------- Process presence (optional) ----------
if [[ "${DO_PROCESS}" -eq 1 ]]; then
  echo "-- Process presence (SSH) --"
  # single-node on 75
  if want_db postgresql || want_db postgres; then
    check_proc postgresql "${H75}" '/data/fyx/postgres/bin/postgres|/data/fyx/ssd/postgres' || true
  fi
  if want_db mysql; then
    check_proc mysql "${H75}" 'mysqld.*my.cnf|/data/fyx/mysql' || true
  fi
  for h in "${HOSTS[@]}"; do
    if want_db tidb; then
      check_proc tidb-server "$h" 'tidb-server' || true
      check_proc tikv-server "$h" 'tikv-server' || true
      check_proc pd-server "$h" 'pd-server' || true
    fi
    if want_db kaiwudb; then
      check_proc kwbase "$h" 'kwbase start' || true
    fi
    if want_db oceanbase; then
      check_proc observer "$h" 'observer/bin/observer|./observer' || true
    fi
    if want_db cockroachdb; then
      check_proc cockroach "$h" 'cockroach start' || true
    fi
    if want_db yugabyte; then
      check_proc yb-master "$h" 'yb-master' || true
      check_proc yb-tserver "$h" 'yb-tserver' || true
    fi
  done
  echo
fi

# ---------- Cluster health (optional) ----------
if [[ "${DO_CLUSTER}" -eq 1 ]]; then
  echo "-- Cluster health --"
  if want_db tidb; then
    check_tidb_pd_stores || true
  fi
  echo
fi

echo "=== summary: ok=${ok} fail=${fail} skip=${skip} ==="
if [[ "${fail}" -gt 0 ]]; then
  exit 1
fi
exit 0
