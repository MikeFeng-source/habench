#!/usr/bin/env bash
# Wait until default gate targets are healthy.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
COMPOSE="$ROOT/src/main/resources/deploy/docker/gate/docker-compose.gate.yml"
TIMEOUT="${GATE_WAIT_SEC:-180}"

echo "Waiting up to ${TIMEOUT}s for gate-postgres / gate-mysql / gate-tdengine ..."
deadline=$((SECONDS + TIMEOUT))
while (( SECONDS < deadline )); do
  ok=1
  for c in habench-gate-postgres habench-gate-mysql habench-gate-tdengine; do
    st="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}' "$c" 2>/dev/null || echo missing)"
    if [[ "$st" != "healthy" && "$st" != "running" ]]; then
      ok=0
    fi
  done
  if [[ "$ok" -eq 1 ]]; then
    # prefer healthy
    pg="$(docker inspect -f '{{.State.Health.Status}}' habench-gate-postgres 2>/dev/null || echo none)"
    my="$(docker inspect -f '{{.State.Health.Status}}' habench-gate-mysql 2>/dev/null || echo none)"
    if [[ "$pg" == "healthy" && "$my" == "healthy" ]]; then
      echo "targets ready (tdengine may still be warming)"
      docker compose -f "$COMPOSE" ps
      exit 0
    fi
  fi
  sleep 3
done

echo "TIMEOUT waiting for gate targets" >&2
docker compose -f "$COMPOSE" ps >&2 || true
exit 1
