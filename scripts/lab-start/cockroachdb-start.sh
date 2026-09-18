#!/usr/bin/env bash
# CockroachDB node start (cgroup entry).
#
# Inner start logic: set HAB_CRDB_INNER or place start-inner.sh beside this script.
# Required env (or node.env.cockroachdb):
#   HAB_CRDB_HOME, HAB_LISTEN_ADDR, HAB_HTTP_ADDR, HAB_STORE, HAB_JOIN, HAB_LOCALITY
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

ENV_FILE="${HAB_NODE_ENV:-}"
if [[ -z "$ENV_FILE" ]]; then
  for cand in /data/fyx/habench/node.env.cockroachdb; do
    [[ -f "$cand" ]] && ENV_FILE="$cand" && break
  done
fi
if [[ -n "$ENV_FILE" && -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  . "$ENV_FILE"
  set +a
fi

HOME_DIR="${HAB_CRDB_HOME:-/data/fyx/cockroachdb}"
INNER="${HAB_CRDB_INNER:-$HOME_DIR/start-inner.sh}"

if [[ -f "$INNER" ]]; then
  lab_start_db_start cockroachdb -- bash "$INNER"
  lab_start_db_reattach cockroachdb
  exit 0
fi

: "${HAB_LISTEN_ADDR:?set HAB_LISTEN_ADDR or provide start-inner.sh}"
: "${HAB_STORE:?HAB_STORE required}"
: "${HAB_JOIN:?HAB_JOIN required}"
: "${HAB_LOCALITY:?HAB_LOCALITY required}"

HTTP_ADDR="${HAB_HTTP_ADDR:-${HAB_LISTEN_ADDR%:*}:8080}"
cd "$HOME_DIR"
[[ -x ./cockroach ]] || { echo "missing $HOME_DIR/cockroach" >&2; exit 1; }

lab_start_db_start cockroachdb -- \
  ./cockroach start --insecure \
  --listen-addr="$HAB_LISTEN_ADDR" \
  --http-addr="$HTTP_ADDR" \
  --store="$HAB_STORE" \
  --join="$HAB_JOIN" \
  --locality="$HAB_LOCALITY" \
  --background

lab_start_db_reattach cockroachdb
