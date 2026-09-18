#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
COMPOSE_FILE="${SAMPLE_DOCKER_COMPOSE:-${SCRIPT_DIR}/docker-compose.sample-3node.yml}"
PROJECT="${SAMPLE_DOCKER_PROJECT:-habench-db}"

docker compose -f "${COMPOSE_FILE}" -p "${PROJECT}" down -v
echo "Docker cluster stopped."
