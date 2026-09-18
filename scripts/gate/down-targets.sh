#!/usr/bin/env bash
# Tear down laboratory gate JDBC targets.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
COMPOSE="$ROOT/src/main/resources/deploy/docker/gate/docker-compose.gate.yml"
docker compose -f "$COMPOSE" --profile tidb --profile oceanbase down
echo "gate targets down"
