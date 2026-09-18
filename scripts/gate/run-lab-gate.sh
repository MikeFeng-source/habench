#!/usr/bin/env bash
# Run habench gates against the laboratory runner + optional live targets.
#
# Modes:
#   default           — ./scripts/ci-gate.sh (no live DB; L0 + HA/RPO unit + package)
#   --with-l1-smoke   — also -Psmoke (needs Docker sock in runner or host Docker)
#   --with-targets    — assert gate JDBC targets are up (tcp), then ci-gate
#   --inside-runner   — docker exec into kaiwu_dev and run from mounted repo
#
#   ./scripts/gate/run-lab-gate.sh
#   ./scripts/gate/run-lab-gate.sh --with-l1-smoke --with-targets
#   ./scripts/gate/run-lab-gate.sh --inside-runner
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

WITH_L1=0
WITH_TARGETS=0
INSIDE=0
EXTRA=()

for a in "$@"; do
  case "$a" in
    --with-l1-smoke) WITH_L1=1; EXTRA+=(--with-l1-smoke) ;;
    --with-targets) WITH_TARGETS=1 ;;
    --inside-runner) INSIDE=1 ;;
    --all-unit) EXTRA+=(--all-unit) ;;
    -h|--help)
      sed -n '2,18p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "unknown arg: $a" >&2
      exit 2
      ;;
  esac
done

if [[ "$WITH_TARGETS" -eq 1 ]]; then
  "$ROOT/scripts/gate/check-targets.sh"
fi

run_gate() {
  chmod +x scripts/ci-gate.sh scripts/ci/check_ha_node_env_quoting.py
  ./scripts/ci-gate.sh "${EXTRA[@]}"
}

if [[ "$INSIDE" -eq 1 ]]; then
  CID="${GATE_RUNNER_ID:-kaiwu_dev}"
  docker exec -u root -w /home/inspur/src/github.com/benchmark \
    -e DOCKER_API_VERSION="${DOCKER_API_VERSION:-1.44}" \
    "$CID" bash -lc "./scripts/ci-gate.sh $(printf '%q ' "${EXTRA[@]}")"
else
  export DOCKER_API_VERSION="${DOCKER_API_VERSION:-1.44}"
  run_gate
fi

echo "lab gate finished"
