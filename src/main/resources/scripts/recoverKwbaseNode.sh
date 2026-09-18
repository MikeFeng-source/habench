#!/usr/bin/env bash
# Recover a single kaiwuDB / kwbase node after ChaosBlade process kill.
# Intended to run ON the DB host via SSH (chaos.recoverCommand / bladeTargets.recoverCommand).
#
# Required env (set inline in YAML recoverCommand):
#   KWBASE_HOME   — directory containing ./kwbase
#   LISTEN_ADDR   — e.g. 10.110.105.75:26267
#   HTTP_ADDR     — e.g. 10.110.105.75:8080  (adjust to your deploy)
#   STORE         — e.g. ./kwbase-data
#   JOIN          — seed advertise addr, e.g. 10.110.105.75:26267
#   LOCALITY      — e.g. region=n1
#
# Optional:
#   BRPC_ADDR     — default empty (omit flag)
#   KWBASE_BIN    — default ./kwbase
#
set -euo pipefail

KWBASE_HOME="${KWBASE_HOME:?set KWBASE_HOME}"
LISTEN_ADDR="${LISTEN_ADDR:?set LISTEN_ADDR}"
HTTP_ADDR="${HTTP_ADDR:?set HTTP_ADDR}"
STORE="${STORE:?set STORE}"
JOIN="${JOIN:?set JOIN}"
LOCALITY="${LOCALITY:?set LOCALITY}"
KWBASE_BIN="${KWBASE_BIN:-./kwbase}"
BRPC_ADDR="${BRPC_ADDR:-}"

cd "${KWBASE_HOME}"

if pidof kwbase >/dev/null 2>&1 || pgrep -x kwbase >/dev/null 2>&1; then
  echo "recoverKwbaseNode: kwbase already running on $(hostname)"
  exit 0
fi

echo "recoverKwbaseNode: starting ${KWBASE_BIN} listen=${LISTEN_ADDR} store=${STORE}"

ARGS=(
  start --insecure
  --listen-addr="${LISTEN_ADDR}"
  --http-addr="${HTTP_ADDR}"
  --advertise-addr="${LISTEN_ADDR}"
  --store="${STORE}"
  --join="${JOIN}"
  --locality="${LOCALITY}"
  --background
)
if [[ -n "${BRPC_ADDR}" ]]; then
  ARGS+=(--brpc-addr="${BRPC_ADDR}")
fi

"${KWBASE_BIN}" "${ARGS[@]}"

for i in $(seq 1 30); do
  if pidof kwbase >/dev/null 2>&1 || pgrep -x kwbase >/dev/null 2>&1; then
    echo "recoverKwbaseNode: kwbase is up"
    exit 0
  fi
  sleep 1
done

echo "recoverKwbaseNode: FAILED to start kwbase; check logs under ${KWBASE_HOME}" >&2
exit 1
