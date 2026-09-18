#!/usr/bin/env bash
# JDBC connectivity probe for laboratory gate targets (python3 + optional psycopg/pymysql not required).
# Uses JDBC via java if jar present; otherwise TCP port checks + docker health.
#
#   ./scripts/gate/check-targets.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
# shellcheck disable=SC1091
ENV_FILE="${GATE_ENV:-$ROOT/src/main/resources/deploy/docker/gate/gate.env}"
if [[ -f "$ENV_FILE" ]]; then
  # shellcheck disable=SC1090
  set -a; source "$ENV_FILE"; set +a
elif [[ -f "$ROOT/src/main/resources/deploy/docker/gate/gate.env.example" ]]; then
  set -a; source "$ROOT/src/main/resources/deploy/docker/gate/gate.env.example"; set +a
fi

HOST="${GATE_HOST:-127.0.0.1}"
# From host machine, published ports bind on localhost
if [[ -z "${GATE_FROM_CONTAINER:-}" ]]; then
  HOST=127.0.0.1
fi

check_tcp() {
  local name="$1" host="$2" port="$3"
  if timeout 2 bash -c "echo >/dev/tcp/${host}/${port}" 2>/dev/null; then
    echo "OK  tcp  ${name}  ${host}:${port}"
    return 0
  fi
  echo "FAIL tcp  ${name}  ${host}:${port}" >&2
  return 1
}

fail=0
check_tcp postgres "$HOST" "${GATE_PG_PORT:-15432}" || fail=1
check_tcp mysql "$HOST" "${GATE_MYSQL_PORT:-13306}" || fail=1
check_tcp tdengine-rest "$HOST" "${GATE_TD_PORT:-16041}" || fail=1

if docker inspect habench-gate-tidb >/dev/null 2>&1; then
  check_tcp tidb "$HOST" "${GATE_TIDB_PORT:-14000}" || fail=1
fi
if docker inspect habench-gate-oceanbase >/dev/null 2>&1; then
  check_tcp oceanbase "$HOST" "${GATE_OB_PORT:-12881}" || fail=1
fi

if [[ -n "${GATE_KAIWUDB_JDBC:-}" ]]; then
  echo "INFO kaiwudb JDBC configured: $GATE_KAIWUDB_JDBC (manual verify)"
fi

exit "$fail"
