#!/usr/bin/env bash
# Start optional sample 3-node PostgreSQL layout via docker compose (ports 5432-5434).
# For vendor CRDB/KaiwuDB clusters, use deploy/docker/vendor/ and set COMPOSE_FILE.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
COMPOSE_FILE="${SAMPLE_DOCKER_COMPOSE:-${SCRIPT_DIR}/docker-compose.sample-3node.yml}"
PROJECT="${SAMPLE_DOCKER_PROJECT:-habench-db}"
IMAGE="${SAMPLE_DB_IMAGE:-postgres:16}"

if ! command -v docker >/dev/null 2>&1; then
  echo "docker not found in PATH" >&2
  exit 1
fi

export SAMPLE_DB_IMAGE="${IMAGE}"
docker compose -f "${COMPOSE_FILE}" -p "${PROJECT}" up -d

echo "Waiting for SQL ports 5432-5434 ..."
for i in $(seq 1 60); do
  if (echo >/dev/tcp/127.0.0.1/5432) 2>/dev/null \
    && (echo >/dev/tcp/127.0.0.1/5433) 2>/dev/null \
    && (echo >/dev/tcp/127.0.0.1/5434) 2>/dev/null; then
    break
  fi
  sleep 2
done

# Optional vendor cluster init (KaiwuDB / CRDB-style). Empty = skip (PostgreSQL sample).
INIT_BIN="${SAMPLE_DB_INIT_BINARY:-}"
if [[ -n "${INIT_BIN}" ]]; then
  INIT_HOST="${SAMPLE_DB_INIT_HOST:-habench-db-node1:26257}"
  docker exec habench-db-node1 "${INIT_BIN}" init --insecure \
    --host="${INIT_HOST}" 2>/dev/null || true
fi

echo "Sample cluster started. JDBC: jdbc:postgresql://127.0.0.1:5432/postgres?sslmode=disable"
docker compose -f "${COMPOSE_FILE}" -p "${PROJECT}" ps
