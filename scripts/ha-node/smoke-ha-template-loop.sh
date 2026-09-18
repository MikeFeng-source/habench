#!/usr/bin/env bash
# P0-2 五库 HA 模板闭环冒烟（node-process）
#
# 闭环阶段：
#   1) static   — db-capabilities + YAML 结构（databaseId / inject / recover / fault_type）
#   2) kill     — verify-kill-recover（杀进程 → 连不上 → recover → 连得上）
#   3) experiment（可选）— 3 分钟 sysbench HA 短跑（需已 mvn package）
#
# Usage:
#   ./scripts/ha-node/smoke-ha-template-loop.sh                  # static + kill（默认）
#   ./scripts/ha-node/smoke-ha-template-loop.sh --dry-run        # 仅 static
#   ./scripts/ha-node/smoke-ha-template-loop.sh --db tidb
#   ./scripts/ha-node/smoke-ha-template-loop.sh --with-experiment
#   ./scripts/ha-node/smoke-ha-template-loop.sh --skip-kill --with-experiment
#
# Env:
#   SSH_PORT=2233 SSH_USER=root HAB_REMOTE_DIR=/data/fyx/habench
#   SKIP_INSTALL=1   # 传给 verify / run-ha-experiment
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

SUITE_DIR="${SUITE_DIR:-$ROOT/generated/compare/sysbench-ha-smoke}"
FIVE=(kaiwudb tidb oceanbase cockroachdb yugabyte)

DRY_RUN=0
WITH_EXPERIMENT=0
SKIP_KILL=0
SKIP_STATIC=0
DB_ARG="all"
HOST_ARG=""

usage() {
  sed -n '2,20p' "$0" | sed 's/^# \?//'
  exit 2
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --dry-run) DRY_RUN=1; shift ;;
    --with-experiment) WITH_EXPERIMENT=1; shift ;;
    --skip-kill) SKIP_KILL=1; shift ;;
    --skip-static) SKIP_STATIC=1; shift ;;
    --db) DB_ARG="${2:-}"; shift 2 ;;
    --host) HOST_ARG="${2:-}"; shift 2 ;;
    --suite-dir) SUITE_DIR="${2:-}"; shift 2 ;;
    -h|--help) usage ;;
    *) echo "unknown arg: $1" >&2; usage ;;
  esac
done

dbs=()
if [[ "$DB_ARG" == "all" ]]; then
  dbs=("${FIVE[@]}")
else
  IFS=',' read -r -a dbs <<< "$DB_ARG"
fi

section() { echo; echo "=== $* ==="; }
pass() { echo "PASS: $*"; }
fail() { echo "FAIL: $*" >&2; exit 1; }

yaml_for() {
  local db="$1"
  echo "$SUITE_DIR/sysbench-${db}-ha-smoke-3m.yaml"
}

# ---------- 1) static ----------
static_check_one() {
  local db="$1"
  local yaml
  yaml="$(yaml_for "$db")"
  [[ -f "$yaml" ]] || fail "missing template $yaml"

  python3 "$ROOT/scripts/lib/db_capabilities.py" check \
    --db "$db" --scene sysbench --ha --goal ha >/dev/null \
    || fail "capabilities reject HA for $db"

  # Reject standalone sneaking into suite
  if ! grep -qE "^[[:space:]]*databaseId:[[:space:]]*${db}[[:space:]]*$" "$yaml"; then
    fail "$yaml missing databaseId: $db"
  fi
  if ! grep -qE 'fault_type:[[:space:]]*node-process' "$yaml"; then
    fail "$yaml missing fault_type: node-process comment"
  fi
  if ! grep -q 'injectCommand:' "$yaml"; then
    fail "$yaml missing injectCommand"
  fi
  if ! grep -q 'recoverCommand:' "$yaml"; then
    fail "$yaml missing recoverCommand"
  fi
  if ! grep -qi "${db}-inject.sh\|injectCommand" "$yaml"; then
    fail "$yaml inject script not aligned with $db"
  fi
  # Ensure chaos enabled
  if ! grep -qE 'enabled:[[:space:]]*true' "$yaml"; then
    fail "$yaml chaos/verify not clearly enabled"
  fi
  pass "static $db ($yaml)"
}

# ---------- 2) kill preflight ----------
kill_check() {
  local args=(--db "$DB_ARG")
  [[ -n "$HOST_ARG" ]] && args+=(--host "$HOST_ARG")
  section "kill/recover preflight (node-process)"
  bash "$ROOT/scripts/ha-node/verify-kill-recover.sh" "${args[@]}"
  pass "verify-kill-recover --db $DB_ARG"
}

# ---------- 3) short experiment ----------
run_experiment_one() {
  local db="$1"
  local yaml
  yaml="$(yaml_for "$db")"
  section "short HA experiment: $db (≈3m)"
  local args=(--db "$db" --yaml "$yaml")
  [[ -n "$HOST_ARG" ]] && args+=(--host "$HOST_ARG")
  bash "$ROOT/scripts/ha-node/run-ha-experiment.sh" "${args[@]}"
  pass "experiment $db"
}

# ---------- main ----------
section "P0-2 HA template smoke — dbs=${dbs[*]} dry_run=$DRY_RUN with_experiment=$WITH_EXPERIMENT"

[[ -d "$SUITE_DIR" ]] || fail "suite dir missing: $SUITE_DIR (regenerate YAML under generated/compare/sysbench-ha-smoke)"

if [[ "$SKIP_STATIC" -eq 0 ]]; then
  section "static checks (capabilities + YAML structure)"
  python3 "$ROOT/scripts/lib/db_capabilities.py" validate
  for db in "${dbs[@]}"; do
    static_check_one "$db"
  done
fi

if [[ "$DRY_RUN" -eq 1 ]]; then
  section "dry-run complete (skipped kill + experiment)"
  echo "OK: static smoke passed for ${#dbs[@]} db(s)"
  exit 0
fi

if [[ "$SKIP_KILL" -eq 0 ]]; then
  # verify-kill-recover expects comma list or all
  if [[ "$DB_ARG" == "all" ]]; then
    DB_ARG="kaiwudb,tidb,oceanbase,cockroachdb,yugabyte"
  fi
  kill_check
fi

if [[ "$WITH_EXPERIMENT" -eq 1 ]]; then
  if [[ ! -x "$ROOT/target/run/runExperiment.sh" ]] && [[ ! -f "$ROOT/target/habench.jar" ]]; then
    fail "need mvn package (target/run/runExperiment.sh) for --with-experiment"
  fi
  for db in "${dbs[@]}"; do
    # Yugabyte often needs a short settle after kill/recover before DDL/prepare is stable.
    if [[ "$db" == "yugabyte" && "$SKIP_KILL" -eq 0 ]]; then
      section "yugabyte settle 45s after kill/recover preflight"
      sleep 45
    fi
    run_experiment_one "$db"
  done
fi

section "summary"
echo "OK: HA template closed-loop smoke finished"
echo "  static: yes"
echo "  kill/recover: $([[ $SKIP_KILL -eq 0 ]] && echo yes || echo skipped)"
echo "  experiment: $([[ $WITH_EXPERIMENT -eq 1 ]] && echo yes || echo skipped)"
echo
echo "Next: archive sample reports after --with-experiment, then add network templates (fault_type: network)."
