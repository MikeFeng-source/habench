#!/usr/bin/env bash
# Start laboratory gate JDBC targets (sibling containers).
#
#   ./scripts/gate/up-targets.sh              # pg + mysql + tdengine
#   ./scripts/gate/up-targets.sh --with-tidb
#   ./scripts/gate/up-targets.sh --with-oceanbase
#   ./scripts/gate/up-targets.sh --all
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
COMPOSE="$ROOT/src/main/resources/deploy/docker/gate/docker-compose.gate.yml"
PROFILES=()

for a in "$@"; do
  case "$a" in
    --with-tidb) PROFILES+=(--profile tidb) ;;
    --with-oceanbase) PROFILES+=(--profile oceanbase) ;;
    --all) PROFILES=(--profile tidb --profile oceanbase) ;;
    -h|--help)
      sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "unknown arg: $a" >&2
      exit 2
      ;;
  esac
done

command -v docker >/dev/null || { echo "docker required" >&2; exit 1; }

echo "Bringing up gate targets..."
docker compose -f "$COMPOSE" "${PROFILES[@]}" up -d
echo "Done. Wait: ./scripts/gate/wait-targets.sh"
docker compose -f "$COMPOSE" ps
