#!/usr/bin/env bash
# KaiwuDB node start (cgroup entry). Uses node.env.kaiwudb when present.
#
# Deploy: /data/fyx/kaiwudb/start.sh
# Or: bash /data/fyx/habench/lab-start/kaiwudb-start.sh
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

ENV_FILE="${HAB_NODE_ENV:-}"
if [[ -z "$ENV_FILE" ]]; then
  for cand in /data/fyx/habench/node.env.kaiwudb "$ROOT/../ha-node/node.env.kaiwudb"; do
    if [[ -f "$cand" ]]; then
      ENV_FILE="$cand"
      break
    fi
  done
fi

if [[ -n "$ENV_FILE" && -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
fi

: "${HAB_HOST:?HAB_HOST required (from node.env.kaiwudb)}"
: "${HAB_SQL_PORT:?HAB_SQL_PORT required}"
: "${HAB_HTTP_PORT:?HAB_HTTP_PORT required}"
: "${HAB_BRPC_PORT:?HAB_BRPC_PORT required}"
: "${HAB_KWBASE_HOME:?HAB_KWBASE_HOME required}"
: "${HAB_STORE:?HAB_STORE required}"
: "${HAB_LOCALITY:?HAB_LOCALITY required}"
: "${HAB_JOIN:?HAB_JOIN required}"

cd "$HAB_KWBASE_HOME"
[[ -x ./kwbase ]] || { echo "missing $HAB_KWBASE_HOME/kwbase" >&2; exit 1; }

LOG="${HAB_KWBASE_START_LOG:-${HAB_KWBASE_HOME}/kwbase-start-${HAB_SQL_PORT}.log}"

lab_start_db_start kaiwudb -- \
  setsid ./kwbase start --insecure \
  --listen-addr="${HAB_HOST}:${HAB_SQL_PORT}" \
  --http-addr="${HAB_HOST}:${HAB_HTTP_PORT}" \
  --store="${HAB_STORE}" \
  --join="${HAB_JOIN}" \
  --locality="${HAB_LOCALITY}" \
  --brpc-addr="${HAB_HOST}:${HAB_BRPC_PORT}" \
  --background \
  >>"$LOG" 2>&1 </dev/null

lab_start_db_reattach kaiwudb
