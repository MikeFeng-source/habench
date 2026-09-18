#!/usr/bin/env bash
# Install JDK 11 + Maven (+ docker CLI) inside the gate runner container.
#
#   ./scripts/gate/bootstrap-runner.sh
#   GATE_RUNNER_ID=kaiwu_dev ./scripts/gate/bootstrap-runner.sh
set -euo pipefail

CID="${GATE_RUNNER_ID:-kaiwu_dev}"
if ! docker inspect "$CID" >/dev/null 2>&1; then
  CID="${GATE_RUNNER_ID:-8dee81fb2586}"
fi

echo "==> bootstrap inside $CID"

docker exec -u root "$CID" bash -lc '
set -euo pipefail
export DEBIAN_FRONTEND=noninteractive
if ! command -v java >/dev/null 2>&1 || ! java -version 2>&1 | grep -q "11\|17\|21"; then
  apt-get update -y
  apt-get install -y --no-install-recommends openjdk-11-jdk-headless maven curl ca-certificates gnupg
fi
# docker CLI (daemon is host via mounted sock)
if ! command -v docker >/dev/null 2>&1; then
  apt-get update -y
  apt-get install -y --no-install-recommends docker.io || apt-get install -y --no-install-recommends docker-cli || true
fi
# compose plugin optional
command -v docker >/dev/null && docker version --format "{{.Client.Version}}" || echo "WARN: docker CLI missing"
java -version
mvn -v | head -3
echo "REPO check:"
ls -la /home/inspur/src/github.com/benchmark/scripts/ci-gate.sh
'

echo "bootstrap OK"
