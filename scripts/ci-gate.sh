#!/usr/bin/env bash
# habench CI gate — no live DB install required.
#
# Default (PR / push gate):
#   0) Secret / credential scan (tracked tree)
#   1) Compile
#   2) HA / RPO / accounting / recovery unit tests
#   3) L0 vendor YAML fixtures (OB/TiDB/KaiwuDB shapes)
#   4) Generator node.env quoting check (HAB_ROOTS must be source-safe)
#   5) Package jar (skip UI)
#
# Optional:
#   --all-unit          run full Surefire suite (*Test, not *IT)
#   --with-l1-smoke     also mvn -Psmoke verify (needs Docker or SMOKE_JDBC_URL)
#   --l0-only           only vendor fixture smoke + env quote check
#   --skip-package      skip final package step
#
# Exit 0 = gate green. Suitable for GitHub Actions / Jenkins.
#
#   ./scripts/ci-gate.sh
#   ./scripts/ci-gate.sh --all-unit --with-l1-smoke
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "${ROOT}"

ALL_UNIT=0
WITH_L1=0
L0_ONLY=0
SKIP_PACKAGE=0

for arg in "$@"; do
  case "$arg" in
    --all-unit) ALL_UNIT=1 ;;
    --with-l1-smoke) WITH_L1=1 ;;
    --l0-only) L0_ONLY=1 ;;
    --skip-package) SKIP_PACKAGE=1 ;;
    -h|--help)
      sed -n '2,24p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "unknown arg: $arg (see --help)" >&2
      exit 2
      ;;
  esac
done

export DOCKER_API_VERSION="${DOCKER_API_VERSION:-1.44}"
MVN=(mvn -B -Dskip.ui=true)

# Curated gate: correctness of RPO / accounting / HA orchestration without a cluster.
HA_RPO_TESTS=(
  ConsistencyVerifierTest
  HaInsertAccountingTest
  InsertHaExperimentSupportTest
  ExperimentPreflightAccountingTest
  RecoveryDetectorTest
  ChaosCycleRunnerTest
  TpccAccountingTest
  ExperimentYamlLoaderTest
  ExperimentYamlRpoConfigTest
  ChaosConfigRecoverVerifyTimeoutTest
  JdbcEndpointManagerTest
  SnapshotServiceDiffTest
  SysbenchVendorHaSmokeTest
  TpccVendorHaSmokeTest
  TsbsVendorSmokeTest
  DbCapabilityRegistryTest
)

join_by_comma() {
  local IFS=,
  echo "$*"
}

section() {
  echo ""
  echo "==> $*"
}

fail() {
  echo "ERROR: $*" >&2
  exit 1
}

section "CI gate start (all_unit=${ALL_UNIT} l1=${WITH_L1} l0_only=${L0_ONLY})"

section "Secret / credential scan"
python3 scripts/ci/check_no_secrets.py --self-test
python3 scripts/ci/check_no_secrets.py --all

if [[ "${L0_ONLY}" -eq 1 ]]; then
  section "L0 vendor fixtures only"
  "${MVN[@]}" -Dtest=SysbenchVendorHaSmokeTest,TpccVendorHaSmokeTest,TsbsVendorSmokeTest test
  section "node.env quoting check"
  python3 scripts/ci/check_ha_node_env_quoting.py
  echo "CI gate OK (l0-only)"
  exit 0
fi

section "Compile"
"${MVN[@]}" -DskipTests compile test-compile

if [[ "${ALL_UNIT}" -eq 1 ]]; then
  section "Full unit suite (Surefire *Test)"
  "${MVN[@]}" test
else
  section "HA / RPO / accounting gate tests"
  TEST_LIST="$(join_by_comma "${HA_RPO_TESTS[@]}")"
  "${MVN[@]}" -Dtest="${TEST_LIST}" test
fi

section "node.env quoting check (OceanBase HAB_ROOTS)"
python3 scripts/ci/check_ha_node_env_quoting.py

section "db-capabilities hard constraints"
python3 scripts/lib/db_capabilities.py validate
if python3 scripts/lib/db_capabilities.py check --db postgresql --scene sysbench --ha >/dev/null 2>&1; then
  fail "postgresql HA should be rejected by capabilities"
fi
if python3 scripts/lib/db_capabilities.py check --db tdengine --scene sysbench >/dev/null 2>&1; then
  fail "tdengine sysbench should be rejected by capabilities"
fi
python3 scripts/lib/db_capabilities.py check --db kaiwudb --scene tsbs --ha >/dev/null \
  || fail "kaiwudb tsbs+ha should be allowed"

if [[ "${WITH_L1}" -eq 1 ]]; then
  section "L1 integration smoke (-Psmoke; skip if no Docker/SMOKE_JDBC_URL)"
  # Failsafe ITs self-skip without Docker; still require profile.
  "${MVN[@]}" -Psmoke verify
fi

if [[ "${SKIP_PACKAGE}" -eq 0 ]]; then
  section "Package (skip UI)"
  "${MVN[@]}" -DskipTests package
  [[ -f target/habench.jar ]] || fail "missing target/habench.jar"
  if ! javap -classpath target/habench.jar \
      com.github.habench.control.experiment.PhaseConfig 2>/dev/null \
      | grep -q 'setRpoSettleSec'; then
    fail "packaged jar missing PhaseConfig.rpoSettleSec — gate jar is stale/wrong"
  fi
  if ! javap -classpath target/habench.jar \
      com.github.habench.control.experiment.VerifyConfig 2>/dev/null \
      | grep -q 'setRpoWindow'; then
    fail "packaged jar missing VerifyConfig.rpoWindow"
  fi
fi

echo ""
echo "CI gate OK"
echo "  Next (lab L3, not CI): real HA kill + per-fault RPO — see docs/habench-test-plan.md §7"
exit 0
