#!/usr/bin/env bash
# Connectivity / SQL preflight for the 5 lab distributed databases:
#   TiDB, KaiwuDB, OceanBase, CockroachDB, Yugabyte
#
# Usage:
#   ./scripts/lab/check-5db-distributed.sh
#   ./scripts/lab/check-5db-distributed.sh --tcp-only
#   ./scripts/lab/check-5db-distributed.sh --no-ssh
#   ./scripts/lab/check-5db-distributed.sh --db tidb,oceanbase
#
# Exit 0 only when all selected checks pass.
# Secrets: config/lab.env (HAB_OB_PASSWORD) — see config/lab.env.example
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck source=lib/lab-env.sh
. "${ROOT}/scripts/lab/lib/lab-env.sh"
hab_load_lab_env

SSH_USER="${SSH_USER:-root}"
SSH_PORT="${SSH_PORT:-2233}"
TCP_TIMEOUT_SEC="${TCP_TIMEOUT_SEC:-3}"
SQL_TIMEOUT_SEC="${SQL_TIMEOUT_SEC:-8}"
DO_TCP=1
DO_SQL=1
DO_SSH=1
ONLY_DBS=""
OB_USER="${OB_USER:-root@sys}"
OB_PASS="${OB_PASS:-${HAB_OB_PASSWORD:-}}"

HOSTS=(10.110.105.75 10.110.105.76 10.110.105.77)

usage() {
  sed -n '2,14p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --tcp-only) DO_SQL=0; DO_SSH=0; shift ;;
    --no-sql) DO_SQL=0; shift ;;
    --no-ssh) DO_SSH=0; shift ;;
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

# MySQL-protocol: TiDB / OceanBase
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

# PostgreSQL-protocol: KaiwuDB / CockroachDB / Yugabyte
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
  # Surface license / auth errors clearly
  bad "sql  ${name}  ${host}:${port}  rc=${rc}  ${out}"
  return 1
}

echo "=== 5 distributed DB preflight ($(date '+%F %T %z')) ==="
echo "tcp=${DO_TCP} sql=${DO_SQL} ssh=${DO_SSH} filter=${ONLY_DBS:-all}"
echo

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
    # tenant user matches experiment YAML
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
      check_pg_sql yugabyte "$h" 5433 yugabyte yugabyte yugabyte || true
    done
  fi
  echo
fi

# ---------- SSH (host metrics) ----------
if [[ "${DO_SSH}" -eq 1 ]]; then
  echo "-- SSH (host metrics :${SSH_PORT}) --"
  for h in "${HOSTS[@]}"; do check_ssh "$h" || true; done
  echo
fi

echo "=== summary: ok=${ok} fail=${fail} skip=${skip} ==="
if [[ "${fail}" -gt 0 ]]; then
  exit 1
fi
exit 0
