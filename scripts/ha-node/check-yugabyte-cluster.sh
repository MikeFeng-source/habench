#!/usr/bin/env bash
# Post-install / post-rebuild Yugabyte cluster health check (3-node lab).
#
# Checks per node (SSH):
#   - yugabyted / yb-master / yb-tserver / YSQL postgres processes
#   - yugabyted status → YSQL Ready
#   - replication_factor=3 on yb-master
#   - tserver_master_addrs lists all lab masters (75/76/77:7100)
#   - /dev/shm/yb_shm-* present
#   - psql SELECT 1 on advertise address
#
# Checks from runner (local):
#   - psql to each node
#   - multi-host JDBC-style URL (same as tpcc-yugabyte A2 yaml)
#   - simple DDL smoke (CREATE/DROP TABLE)
#
# Usage:
#   ./scripts/ha-node/check-yugabyte-cluster.sh
#   HOSTS=10.110.105.75,10.110.105.76,10.110.105.77 SSH_PORT=2233 ./scripts/ha-node/check-yugabyte-cluster.sh
#   ./scripts/ha-node/check-yugabyte-cluster.sh --no-ddl    # skip DDL smoke
#
set -euo pipefail

if [[ -z "${SSH_AUTH_SOCK:-}" ]]; then
  uid="${UID:-$(id -u)}"
  for cand in "/run/user/${uid}/keyring/ssh" "/run/user/${uid}/keyring/.ssh"; do
    if [[ -S "$cand" ]]; then
      export SSH_AUTH_SOCK="$cand"
      break
    fi
  done
fi

SSH_USER="${SSH_USER:-root}"
SSH_PORT="${SSH_PORT:-2233}"
YB_HOME="${HAB_YB_HOME:-/data/fyx/yugabyte/yugabyte-2026.1.0.0}"
YB_USER="${HAB_YB_USER:-fengyouxu}"
YB_PASSWORD="${YB_PASSWORD:-yugabyte}"
SQL_PORT="${HAB_SQL_PORT:-5433}"
CONNECT_TIMEOUT="${CONNECT_TIMEOUT:-4}"
MASTER_PORT="${YB_MASTER_PORT:-7100}"
SKIP_DDL=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --no-ddl) SKIP_DDL=1; shift ;;
    -h|--help)
      sed -n '2,20p' "$0" | sed 's/^# \?//'
      exit 0
      ;;
    *) echo "unknown arg: $1" >&2; exit 2 ;;
  esac
done

IFS=',' read -r -a HOSTS <<<"${HOSTS:-10.110.105.75,10.110.105.76,10.110.105.77}"

pass=0
fail=0
warn=0

ok()   { echo "  OK   $*"; pass=$((pass + 1)); }
bad()  { echo "  FAIL $*" >&2; fail=$((fail + 1)); }
note() { echo "  WARN $*"; warn=$((warn + 1)); }

node_base() {
  local host="$1"
  local last="${host##*.}"
  echo "/data/fyx/ssd/yugabyte/node${last}"
}

ssh_h() {
  local host="$1"
  shift
  ssh -o BatchMode=yes -o ConnectTimeout=8 -o StrictHostKeyChecking=accept-new \
    -p "$SSH_PORT" "${SSH_USER}@${host}" "$@"
}

require_psql() {
  command -v psql >/dev/null 2>&1 || {
    note "local psql not found — skipping client-side checks"
    return 1
  }
}

psql_local() {
  local url="$1"
  shift
  PGPASSWORD="$YB_PASSWORD" PGCONNECT_TIMEOUT="$CONNECT_TIMEOUT" \
    psql "$url" -v ON_ERROR_STOP=1 "$@"
}

echo "=== Yugabyte cluster check ==="
echo "hosts=${HOSTS[*]} ssh=${SSH_USER}@${SSH_PORT} yb_home=${YB_HOME}"
echo

# --- per-node remote checks ---
for h in "${HOSTS[@]}"; do
  h="$(echo "$h" | tr -d '[:space:]')"
  [[ -z "$h" ]] && continue
  base="$(node_base "$h")"
  echo "-------- node $h ($base) --------"

  procs="$(ssh_h "$h" "pgrep -af 'yugabyted start|yb-master|yb-tserver|${base}/data/pg_data' 2>/dev/null | grep -v grep | wc -l" || echo 0)"
  procs="${procs// /}"
  if [[ "$procs" -ge 3 ]]; then
    ok "$h processes ($procs lines: yugabyted/master/tserver/pg)"
  else
    bad "$h processes (expected >=3, got $procs)"
    ssh_h "$h" "pgrep -af 'yugabyted|yb-master|yb-tserver|postgres' 2>/dev/null | grep -v grep || true" >&2 || true
  fi

  ysql_st="$(ssh_h "$h" "sudo -u ${YB_USER} -H bash -lc '${YB_HOME}/bin/yugabyted status --base_dir=${base}'" 2>/dev/null \
    | grep -E 'YSQL Status|Replication Factor|Num Nodes' || true)"
  if echo "$ysql_st" | grep -q 'YSQL Status.*Ready'; then
    ok "$h yugabyted status YSQL Ready"
  else
    bad "$h yugabyted status not Ready"
    echo "$ysql_st" | sed 's/^/         /' >&2
  fi
  echo "$ysql_st" | sed 's/^/         /'

  rf="$(ssh_h "$h" "ps -ef | grep '[y]b-master' | tr ' ' '\n' | grep -E '^--replication_factor=' | head -1" || true)"
  if [[ "$rf" == *"replication_factor=3"* ]]; then
    ok "$h yb-master replication_factor=3"
  elif [[ -n "$rf" ]]; then
    bad "$h yb-master $rf (expected replication_factor=3)"
  else
    bad "$h yb-master replication_factor not found"
  fi

  masters="$(ssh_h "$h" "ps -ef | grep '[y]b-tserver' | tr ' ' '\n' | grep '^--tserver_master_addrs=' | head -1 | cut -d= -f2-" || true)"
  missing=()
  for peer in "${HOSTS[@]}"; do
    peer="$(echo "$peer" | tr -d '[:space:]')"
    [[ -z "$peer" ]] && continue
    if [[ "$masters" != *"${peer}:${MASTER_PORT}"* ]]; then
      missing+=("${peer}:${MASTER_PORT}")
    fi
  done
  if [[ "${#missing[@]}" -eq 0 && -n "$masters" ]]; then
    ok "$h tserver_master_addrs has all lab masters"
  else
    bad "$h tserver_master_addrs missing: ${missing[*]:-unknown} (got: ${masters:-empty})"
  fi

  shm_n="$(ssh_h "$h" 'ls /dev/shm/yb_shm-* 2>/dev/null | wc -l' || echo 0)"
  shm_n="${shm_n// /}"
  if [[ "$shm_n" -gt 0 ]]; then
    ok "$h shm files ($shm_n)"
  else
    bad "$h no /dev/shm/yb_shm-* (YSQL often Not Ready)"
  fi

  if require_psql; then
    if psql_local "host=${h} port=${SQL_PORT} user=yugabyte dbname=yugabyte sslmode=disable" \
      -c 'SELECT 1 AS ok' >/dev/null 2>&1; then
      ok "$h psql SELECT 1 (advertise)"
    else
      bad "$h psql SELECT 1 failed"
    fi
  fi
  echo
done

# --- cluster-level from runner ---
if require_psql; then
  echo "-------- cluster (local psql) --------"
  hosts_csv=""
  for peer in "${HOSTS[@]}"; do
    peer="$(echo "$peer" | tr -d '[:space:]')"
    [[ -z "$peer" ]] && continue
    [[ -n "$hosts_csv" ]] && hosts_csv+=","
    hosts_csv+="$peer"
  done
  jdbc_url="host=${hosts_csv} port=${SQL_PORT} user=yugabyte dbname=yugabyte sslmode=disable load_balance_hosts=true target_session_attrs=any"

  if psql_local "$jdbc_url" -c 'SELECT 1 AS multi_host_ok' >/dev/null 2>&1; then
    ok "multi-host psql (A2 JDBC style)"
  else
    bad "multi-host psql failed (check load_balance_hosts / firewall)"
  fi

  ver="$(psql_local "host=${HOSTS[0]// /} port=${SQL_PORT} user=yugabyte dbname=yugabyte sslmode=disable" \
    -Atc "SELECT version();" 2>/dev/null || true)"
  if [[ -n "$ver" ]]; then
    ok "version: ${ver:0:80}..."
  fi

  if [[ "$SKIP_DDL" -eq 0 ]]; then
    tbl="hab_yb_check_$(date +%s)"
    if psql_local "$jdbc_url" -c "CREATE TABLE ${tbl}(id int primary key); INSERT INTO ${tbl} VALUES (1); DROP TABLE ${tbl};" \
      >/dev/null 2>&1; then
      ok "DDL smoke CREATE/INSERT/DROP"
    else
      bad "DDL smoke failed (schema ops may hang in A2 prepare)"
    fi
  else
    note "DDL smoke skipped (--no-ddl)"
  fi
  echo
fi

# --- summary ---
echo "=== summary ==="
echo "pass=$pass fail=$fail warn=$warn"
if [[ "$fail" -eq 0 ]]; then
  echo "RESULT: READY for ensure-yugabyte-cluster / YB A2 TPC-C"
  exit 0
fi
echo "RESULT: NOT READY — fix FAIL items above, then re-run" >&2
exit 1
