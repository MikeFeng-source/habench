#!/usr/bin/env bash
# Example recover script for a local 3-node install after chaos kill.
# Used by chaosblade local-3node profiles via recoverCommand.
#
# Configure for your deployment:
#   export DB_INSTALL_BIN=/path/to/db/bin
#   export DB_BINARY=./your-server   # binary name inside DB_INSTALL_BIN
#
# Default paths below are placeholders — edit before use.

set -euo pipefail

BIN="${DB_INSTALL_BIN:-/opt/db/install/bin}"
DB_BINARY="${DB_BINARY:-./db-server}"
cd "${BIN}" || exit 1

port_listening() {
  local port="$1"
  if command -v ss >/dev/null 2>&1; then
    ss -ltn | grep -q ":${port} "
    return $?
  fi
  command -v nc >/dev/null 2>&1 && nc -z 127.0.0.1 "${port}" 2>/dev/null
}

start_node() {
  local port="$1"
  shift
  if port_listening "${port}"; then
    echo "SQL ${port} already up, skip"
    return 0
  fi
  echo "starting DB on SQL port ${port}..."
  nohup "$@" >>"db-recover-${port}.log" 2>&1 &
  sleep 3
  if ! port_listening "${port}"; then
    echo "failed to bring up port ${port}, see db-recover-${port}.log" >&2
    return 1
  fi
}

# Example: three local listeners — replace flags with your server's CLI.
start_node 26367 "${DB_BINARY}" start --insecure --listen-addr=127.0.0.1:26367 --http-addr=127.0.0.1:8091 \
  --store=./db-data1 --join=127.0.0.1:26367 --locality=region=n1
start_node 26368 "${DB_BINARY}" start --insecure --listen-addr=127.0.0.1:26368 --http-addr=127.0.0.1:8092 \
  --store=./db-data2 --join=127.0.0.1:26367 --locality=region=n2
start_node 26369 "${DB_BINARY}" start --insecure --listen-addr=127.0.0.1:26369 --http-addr=127.0.0.1:8093 \
  --store=./db-data3 --join=127.0.0.1:26367 --locality=region=n3

echo "recoverLocal3node: done"
