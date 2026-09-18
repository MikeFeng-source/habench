#!/usr/bin/env bash
# One-shot build: UI (npm) + Java (Maven). Prefer this over manual npm then mvn.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "${ROOT}"

SKIP_UI="${SKIP_UI:-false}"
SKIP_TESTS="${SKIP_TESTS:-false}"

MVN_ARGS=()
if [ "${SKIP_UI}" = "true" ]; then
  MVN_ARGS+=(-Dskip.ui=true)
fi
if [ "${SKIP_TESTS}" = "true" ]; then
  MVN_ARGS+=(-DskipTests)
fi

echo "==> Building habench (skip.ui=${SKIP_UI}, skipTests=${SKIP_TESTS})"
mvn "${MVN_ARGS[@]}" package

echo "==> Artifacts:"
echo "    ${ROOT}/target/habench.jar"
echo "    ${ROOT}/target/run/runUIServer.sh"
echo "Restart any running UI after rebuild: ./target/run/runUIServer.sh"
