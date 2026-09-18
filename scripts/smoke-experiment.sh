#!/usr/bin/env bash
# Smoke entry:
#   1) L0 Sysbench+HA / TPC-C+HA fixtures (OceanBase / TiDB / KaiwuDB) — always, no cluster
#   2) L0 TSBS fixtures (KaiwuDB / TDengine) — always, no cluster
#   3) L1 integration smoke (Sysbench / TPC-C / TSBS + noop chaos + PostgreSQL)
#
# Requires: JDK 11+, Maven. Docker optional if SMOKE_JDBC_URL is set.
#
#   ./scripts/smoke-experiment.sh
#   SMOKE_JDBC_URL='jdbc:postgresql://127.0.0.1:5432/postgres' \
#     SMOKE_JDBC_USER=postgres SMOKE_JDBC_PASSWORD=postgres ./scripts/smoke-experiment.sh
#
# L0-only (vendor config smoke):
#   ./scripts/smoke-experiment.sh --l0-only
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "${ROOT}"

L0_ONLY=0
for arg in "$@"; do
  case "$arg" in
    --l0-only) L0_ONLY=1 ;;
    -h|--help)
      sed -n '2,17p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
  esac
done

# Docker Engine 25+/29 rejects docker-java default API 1.32 used by Testcontainers.
export DOCKER_API_VERSION="${DOCKER_API_VERSION:-1.44}"
export MAVEN_OPTS="${MAVEN_OPTS:-} -Dapi.version=1.44"

echo "Running L0 vendor smoke: Sysbench/TPC-C HA (OB/TiDB/KaiwuDB) + TSBS (KaiwuDB/TDengine)"
mvn -Dskip.ui=true \
  -Dtest=SysbenchVendorHaSmokeTest,TpccVendorHaSmokeTest,TsbsVendorSmokeTest \
  test

if [[ "${L0_ONLY}" -eq 1 ]]; then
  echo "L0-only requested; skipping L1 Failsafe smoke"
  exit 0
fi

echo "Running L1 integration smoke: mvn -Dskip.ui=true -Psmoke verify"
mvn -Dskip.ui=true -Psmoke verify
