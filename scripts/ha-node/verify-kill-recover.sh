#!/usr/bin/env bash
# Quick smoke for fault_type=node-process:
# kill ALL local DB processes on one host → connect fail ×2 → restart → connect ok.
# TiDB: tidb-server + tikv-server; Yugabyte: yb-tserver + yb-master.
#
# Usage:
#   ./scripts/ha-node/verify-kill-recover.sh --db tidb
#   ./scripts/ha-node/verify-kill-recover.sh --db kaiwudb,oceanbase,cockroachdb,yugabyte
#   ./scripts/ha-node/verify-kill-recover.sh --db all --host 10.110.105.76
#
# Env (optional):
#   SSH_USER=root SSH_PORT=2233 HAB_REMOTE_DIR=/data/fyx/habench
#   HAB_OB_PASSWORD / OB_PASSWORD / OB_PASS  (OceanBase root@sys; prefer config/lab.env)
#
# Prerequisite: node.env.<db> on the target host (multi-db safe).
#   python3 scripts/ha-node/install_bundle.py --bundle generated/ha-node-bundle --ssh-port 2233
# Or let this script sync per-db env via --db (default).
#
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
# shellcheck source=../lab/lib/lab-env.sh
. "${REPO_ROOT}/scripts/lab/lib/lab-env.sh"
hab_load_lab_env

# Lab root@*:2233 keys live in gnome-keyring; without SSH_AUTH_SOCK, BatchMode
# SSH fails with "Permission denied (publickey,password)".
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
REMOTE_DIR="${HAB_REMOTE_DIR:-/data/fyx/habench}"
OB_PASSWORD="${OB_PASSWORD:-${HAB_OB_PASSWORD:-${OB_PASS:-}}}"
CONNECT_TIMEOUT="${CONNECT_TIMEOUT:-3}"
SLEEP_BETWEEN_FAIL="${SLEEP_BETWEEN_FAIL:-1}"
# Hard cap so recover never hangs the verifier (tidb systemctl used to block forever).
SSH_CMD_TIMEOUT="${SSH_CMD_TIMEOUT:-150}"
BUNDLE_ROOT="${HAB_BUNDLE_ROOT:-$REPO_ROOT/generated/ha-node-bundle}"

HOST_DEFAULT="10.110.105.75"
DBS_ARG=""
HOST_ARG=""
DRY_RUN=0
SKIP_SYNC=0

usage() {
  sed -n '2,16p' "$0" | sed 's/^# \?//'
  exit 2
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --db) DBS_ARG="${2:-}"; shift 2 ;;
    --host) HOST_ARG="${2:-}"; shift 2 ;;
    --dry-run) DRY_RUN=1; shift ;;
    --skip-sync) SKIP_SYNC=1; shift ;;
    -h|--help) usage ;;
    *) echo "unknown arg: $1" >&2; usage ;;
  esac
done

if [[ -z "$DBS_ARG" ]]; then
  echo "missing --db" >&2
  usage
fi

if [[ "$DBS_ARG" == "all" ]]; then
  DBS_ARG="kaiwudb,tidb,oceanbase,cockroachdb,yugabyte,tdengine,iotdb"
fi

IFS=',' read -r -a DBS <<< "$DBS_ARG"

ssh_host() {
  local host="$1"
  shift
  # Single remote command string (avoid bash -lc eating args / hanging on login profile).
  # timeout wraps ssh so a stuck remote cannot block the verifier forever.
  timeout "$SSH_CMD_TIMEOUT" ssh -o BatchMode=yes -o ConnectTimeout=8 \
    -o ServerAliveInterval=5 -o ServerAliveCountMax=3 \
    -o StrictHostKeyChecking=accept-new \
    -p "$SSH_PORT" "${SSH_USER}@${host}" "$@"
}

# Run a remote shell snippet (kill / recover). Always one -c string.
ssh_bash() {
  local host="$1"
  local cmd="$2"
  ssh_host "$host" "bash -c $(printf '%q' "$cmd")"
}

# Push node.env.<db> (+ scripts). Never overwrites other DBs' node.env.*.
sync_remote_bundle() {
  local db="$1" host="$2"
  local local_env="$BUNDLE_ROOT/$db/$host/node.env"
  if [[ ! -f "$local_env" ]]; then
    # Fallback: single-db layout bundle/<host>/node.env
    local_env="$BUNDLE_ROOT/$host/node.env"
  fi
  if [[ ! -f "$local_env" ]]; then
    echo "  WARN: missing bundle env for $db@$host under $BUNDLE_ROOT" >&2
    return 0
  fi
  local files=()
  local name
  for name in _common.sh "${db}-inject.sh" "${db}-recover.sh"; do
    if [[ -f "$SCRIPT_DIR/$name" ]]; then
      files+=("$SCRIPT_DIR/$name")
    fi
  done
  ssh -o BatchMode=yes -o ConnectTimeout=8 -o StrictHostKeyChecking=accept-new \
    -p "$SSH_PORT" "${SSH_USER}@${host}" "mkdir -p ${REMOTE_DIR}"
  if [[ ${#files[@]} -gt 0 ]]; then
    scp -o BatchMode=yes -o ConnectTimeout=8 -o StrictHostKeyChecking=accept-new \
      -P "$SSH_PORT" "${files[@]}" "${SSH_USER}@${host}:${REMOTE_DIR}/"
  fi
  # Install as node.env.<db> only (multi-db safe).
  scp -o BatchMode=yes -o ConnectTimeout=8 -o StrictHostKeyChecking=accept-new \
    -P "$SSH_PORT" "$local_env" "${SSH_USER}@${host}:${REMOTE_DIR}/node.env.${db}"
  ssh -o BatchMode=yes -o ConnectTimeout=8 -p "$SSH_PORT" "${SSH_USER}@${host}" \
    "chmod +x ${REMOTE_DIR}/*.sh 2>/dev/null || true; grep -E '^HAB_DB=' ${REMOTE_DIR}/node.env.${db}; ls ${REMOTE_DIR}/node.env.* 2>/dev/null | tr '\n' ' '; echo"
}

# Returns 0 if SQL connect works.
try_connect() {
  local db="$1" host="$2" port="$3"
  case "$db" in
    kaiwudb|cockroachdb)
      # psql 16+ may not accept --connect-timeout; use PGCONNECT_TIMEOUT.
      PGPASSWORD="${PGPASSWORD:-}" PGCONNECT_TIMEOUT="$CONNECT_TIMEOUT" \
        psql -h "$host" -p "$port" -U root -d defaultdb \
        -c 'SELECT 1' >/dev/null 2>&1
      ;;
    yugabyte)
      PGPASSWORD="${YB_PASSWORD:-yugabyte}" PGCONNECT_TIMEOUT="$CONNECT_TIMEOUT" \
        psql -h "$host" -p "$port" -U yugabyte -d yugabyte \
        -c 'SELECT 1' >/dev/null 2>&1
      ;;
    tidb)
      mysql -h"$host" -P"$port" -uroot --connect-timeout="$CONNECT_TIMEOUT" \
        -e 'SELECT 1' >/dev/null 2>&1
      ;;
    oceanbase)
      mysql -h"$host" -P"$port" -uroot@sys -p"$OB_PASSWORD" --connect-timeout="$CONNECT_TIMEOUT" \
        -e 'SELECT 1' >/dev/null 2>&1
      ;;
    tdengine)
      # WS/REST adapter (lab: 6042); ignore native 6030 for client check.
      curl -sf --connect-timeout "$CONNECT_TIMEOUT" -u root:taosdata \
        -d 'select 1' "http://${host}:6042/rest/sql" \
        | grep -qiE '"code"[[:space:]]*:[[:space:]]*0|rows|data' 
      ;;
    iotdb)
      # JDBC port 6667 — use ss locally on the DB host when possible; here probe TCP.
      timeout "$CONNECT_TIMEOUT" bash -c "echo >/dev/tcp/${host}/${port}" 2>/dev/null
      ;;
    *)
      echo "unsupported db for connect: $db" >&2
      return 2
      ;;
  esac
}

resolve_host() {
  echo "${HOST_ARG:-$HOST_DEFAULT}"
}

resolve_port() {
  local db="$1" host="$2"
  case "$db" in
    kaiwudb)
      case "$host" in
        *105.75) echo 26267 ;;
        *105.76) echo 26268 ;;
        *105.77) echo 26269 ;;
        *) echo 26257 ;;
      esac
      ;;
    cockroachdb)
      case "$host" in
        *105.75) echo 26367 ;;
        *105.76) echo 26368 ;;
        *105.77) echo 26369 ;;
        *) echo 26257 ;;
      esac
      ;;
    tidb) echo 4000 ;;
    oceanbase) echo 2881 ;;
    yugabyte) echo 5433 ;;
    tdengine) echo 6030 ;;
    iotdb) echo 6667 ;;
    *) echo 0 ;;
  esac
}

# Kill process(es) on remote host: prefer ChaosBlade, fall back to pkill -9.
# Final success = SQL port down (more reliable than pgrep when a supervisor respawns).
kill_processes_cmd() {
  local sql_port="$1"
  shift
  local names=("$@")
  local name blade_bits="" pkill_bits=""
  for name in "${names[@]}"; do
    blade_bits+="blade create process kill --process ${name} --signal 9 || true; "
    pkill_bits+="pkill -9 -x ${name} || true; "
  done
  # shellcheck disable=SC2016
  printf '%s' \
    "if command -v blade >/dev/null 2>&1; then ${blade_bits}" \
    "else ${pkill_bits}fi; " \
    "sleep 2; " \
    "for i in 1 2 3 4 5 6 7 8 9 10; do " \
    "  ss -lnt 2>/dev/null | grep -qE ':${sql_port}( |\$)' || exit 0; " \
    "  sleep 1; " \
    "done; " \
    "echo 'kill_failed: port ${sql_port} still listening' >&2; " \
    "ss -lntp 2>/dev/null | grep -E ':${sql_port}' >&2 || true; " \
    "exit 1"
}

# Remote stop: node-process = kill ALL local processes of this DB (kill, not systemctl).
# See .cursor/skills/habench-fault-types (fault_type: node-process).
stop_cmd() {
  local db="$1"
  local port
  port="$(resolve_port "$db" "$(resolve_host)")"
  case "$db" in
    kaiwudb) kill_processes_cmd "$port" kwbase ;;
    tidb) kill_processes_cmd "$port" tidb-server tikv-server ;;
    oceanbase) kill_processes_cmd "$port" observer ;;
    # Use inject script (pkill -x) — same path as experiment YAML injectCommand.
    cockroachdb) echo "bash ${REMOTE_DIR}/cockroachdb-inject.sh" ;;
    yugabyte)
      echo "bash ${REMOTE_DIR}/yugabyte-inject.sh"
      ;;
    tdengine) echo "bash ${REMOTE_DIR}/tdengine-inject.sh" ;;
    iotdb) echo "bash ${REMOTE_DIR}/iotdb-inject.sh" ;;
    *) return 1 ;;
  esac
}

recover_cmd() {
  local db="$1"
  case "$db" in
    kaiwudb) echo "bash ${REMOTE_DIR}/kaiwudb-recover.sh" ;;
    tidb) echo "bash ${REMOTE_DIR}/tidb-recover.sh" ;;
    oceanbase) echo "bash ${REMOTE_DIR}/oceanbase-recover.sh" ;;
    cockroachdb) echo "bash ${REMOTE_DIR}/cockroachdb-recover.sh" ;;
    yugabyte) echo "bash ${REMOTE_DIR}/yugabyte-recover.sh" ;;
    tdengine) echo "bash ${REMOTE_DIR}/tdengine-recover.sh" ;;
    iotdb) echo "bash ${REMOTE_DIR}/iotdb-recover.sh" ;;
    *) return 1 ;;
  esac
}

proc_name() {
  case "$1" in
    kaiwudb) echo kwbase ;;
    tidb) echo "tidb-server+tikv-server" ;;
    oceanbase) echo observer ;;
    cockroachdb) echo cockroach ;;
    yugabyte) echo "yb-tserver+yb-master+yugabyted" ;;
    tdengine) echo taosd ;;
    iotdb) echo DataNode ;;
    *) echo unknown ;;
  esac
}

pass() { printf '  \033[32mPASS\033[0m %s\n' "$*"; }
fail() { printf '  \033[31mFAIL\033[0m %s\n' "$*"; }
step() { printf '  → %s\n' "$*"; }

verify_one() {
  local db="$1"
  local host port stop recover proc
  host="$(resolve_host)"
  port="$(resolve_port "$db" "$host")"
  stop="$(stop_cmd "$db")"
  recover="$(recover_cmd "$db")"
  proc="$(proc_name "$db")"

  echo ""
  echo "======== $db @ ${host}:${port} ========"

  if [[ "$DRY_RUN" -eq 1 ]]; then
    step "dry-run kill: $stop"
    step "dry-run recover: $recover"
    return 0
  fi

  step "preflight: baseline connect should succeed"
  if ! try_connect "$db" "$host" "$port"; then
    fail "baseline connect failed (is cluster up?)"
    case "$db" in
      kaiwudb|cockroachdb)
        PGPASSWORD="${PGPASSWORD:-}" PGCONNECT_TIMEOUT="$CONNECT_TIMEOUT" \
          psql -h "$host" -p "$port" -U root -d defaultdb -c 'SELECT 1' 2>&1 | sed 's/^/    /' || true
        ;;
      yugabyte)
        PGPASSWORD="${YB_PASSWORD:-yugabyte}" PGCONNECT_TIMEOUT="$CONNECT_TIMEOUT" \
          psql -h "$host" -p "$port" -U yugabyte -d yugabyte -c 'SELECT 1' 2>&1 | sed 's/^/    /' || true
        ;;
      tidb)
        mysql -h"$host" -P"$port" -uroot --connect-timeout="$CONNECT_TIMEOUT" -e 'SELECT 1' 2>&1 | sed 's/^/    /' || true
        ;;
      oceanbase)
        mysql -h"$host" -P"$port" -uroot@sys -p"$OB_PASSWORD" --connect-timeout="$CONNECT_TIMEOUT" -e 'SELECT 1' 2>&1 | sed 's/^/    /' || true
        ;;
    esac
    return 1
  fi
  pass "baseline connect ok"

  if [[ "$SKIP_SYNC" -eq 0 ]]; then
    step "preflight: sync node.env.${db} + scripts"
    if ! sync_remote_bundle "$db" "$host"; then
      fail "failed to sync ha-node bundle for $db"
      return 1
    fi
    pass "remote bundle synced"
  fi

  step "1) kill process ($proc)"
  if ! ssh_bash "$host" "$stop"; then
    fail "kill command failed (or timed out after ${SSH_CMD_TIMEOUT}s)"
    ssh_bash "$host" "$recover" || true
    return 1
  fi
  pass "kill issued"

  step "2) connect expect FAIL"
  sleep "$SLEEP_BETWEEN_FAIL"
  if try_connect "$db" "$host" "$port"; then
    fail "connect unexpectedly succeeded after kill"
    ssh_bash "$host" "$recover" || true
    return 1
  fi
  pass "connect failed (as expected)"

  step "3) connect expect FAIL (again)"
  sleep "$SLEEP_BETWEEN_FAIL"
  if try_connect "$db" "$host" "$port"; then
    fail "second connect unexpectedly succeeded"
    ssh_bash "$host" "$recover" || true
    return 1
  fi
  pass "connect failed again (as expected)"

  step "4) recover process (timeout ${SSH_CMD_TIMEOUT}s)"
  if ! ssh_bash "$host" "$recover"; then
    fail "recover command failed or timed out"
    return 1
  fi
  pass "recover returned"

  step "5) connect expect OK"
  local i ok=0
  for i in $(seq 1 30); do
    if try_connect "$db" "$host" "$port"; then
      ok=1
      break
    fi
    sleep 2
  done
  if [[ "$ok" -ne 1 ]]; then
    fail "connect still failing after recover"
    return 1
  fi
  pass "connect ok after recover"
  echo "  RESULT: $db OK"
  return 0
}

main() {
  local db rc=0
  echo "verify-kill-recover SSH=${SSH_USER}@*:${SSH_PORT} remote=${REMOTE_DIR}"
  echo "dbs: ${DBS[*]}"
  for db in "${DBS[@]}"; do
    db="$(echo "$db" | tr -d '[:space:]')"
    [[ -z "$db" ]] && continue
    if ! verify_one "$db"; then
      rc=1
    fi
  done
  echo ""
  if [[ "$rc" -eq 0 ]]; then
    echo "ALL PASSED"
  else
    echo "SOME FAILED"
  fi
  return "$rc"
}

main
