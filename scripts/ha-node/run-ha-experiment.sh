#!/usr/bin/env bash
# HA 发压标准流程（fault_type: node-process = kill 本机该库全部进程）
#
#   1. 安装 node.env.<db> + inject/recover 脚本（多库互不覆盖）
#   2. 可选：TiDB 集群健康恢复
#   3. 故障注入冒烟：kill → 连失败×2 → recover → 连成功
#   4. 通过后才 runExperiment.sh
#
# Usage:
#   ./scripts/ha-node/run-ha-experiment.sh --db tidb --yaml generated/compare/sysbench-ha-2h/sysbench-tidb-ha-2h-q500.yaml
#   ./scripts/ha-node/run-ha-experiment.sh --db kaiwudb --yaml path.yaml --host 10.110.105.75
#   ./scripts/ha-node/run-ha-experiment.sh --db all --suite-dir generated/compare/sysbench-ha-2h
#
# Env:
#   SSH_PORT=2233 SSH_USER=root HAB_REMOTE_DIR=/data/fyx/habench
#   SKIP_PREFLIGHT=1   # 跳过 kill 冒烟（不推荐）
#   SKIP_INSTALL=1     # 跳过 bundle 安装
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

# Lab root@*:2233 keys live in gnome-keyring; without SSH_AUTH_SOCK, BatchMode
# SSH fails with "Permission denied (publickey,password)".
if [[ -z "${SSH_AUTH_SOCK:-}" ]]; then
  uid="${UID:-$(id -u)}"
  for cand in "/run/user/${uid}/keyring/ssh" "/run/user/${uid}/keyring/.ssh"; do
    if [[ -S "$cand" ]]; then
      export SSH_AUTH_SOCK="$cand"
      echo "note: using SSH_AUTH_SOCK=$SSH_AUTH_SOCK" >&2
      break
    fi
  done
fi

SSH_USER="${SSH_USER:-root}"
SSH_PORT="${SSH_PORT:-2233}"
REMOTE_DIR="${HAB_REMOTE_DIR:-/data/fyx/habench}"
BUNDLE_ROOT="${HAB_BUNDLE_ROOT:-$ROOT/generated/ha-node-bundle}"
SKIP_PREFLIGHT="${SKIP_PREFLIGHT:-0}"
SKIP_INSTALL="${SKIP_INSTALL:-0}"

DB_ARG=""
YAML=""
HOST_ARG=""
SUITE_DIR=""

usage() {
  cat <<'EOF'
HA 发压: install → kill preflight → runExperiment

  ./scripts/ha-node/run-ha-experiment.sh --db tidb --yaml path.yaml
  ./scripts/ha-node/run-ha-experiment.sh --db all --suite-dir generated/compare/sysbench-ha-2h
  ./scripts/ha-node/run-ha-experiment.sh --db kaiwudb --yaml path.yaml --host 10.110.105.75

Env: SSH_PORT=2233 SKIP_PREFLIGHT=1 SKIP_INSTALL=1
EOF
  exit 2
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    --db) DB_ARG="${2:-}"; shift 2 ;;
    --yaml) YAML="${2:-}"; shift 2 ;;
    --host) HOST_ARG="${2:-}"; shift 2 ;;
    --suite-dir) SUITE_DIR="${2:-}"; shift 2 ;;
    --skip-preflight) SKIP_PREFLIGHT=1; shift ;;
    --skip-install) SKIP_INSTALL=1; shift ;;
    -h|--help) usage ;;
    *) echo "unknown arg: $1" >&2; usage ;;
  esac
done

[[ -n "$DB_ARG" ]] || usage

dbs=()
if [[ "$DB_ARG" == "all" ]]; then
  # Lab HA bundles currently packaged for these products (all are ha-eligible
  # in config/db-capabilities.yaml). TDengine: generated/ha-node-bundle/tdengine.
  dbs=(kaiwudb tidb oceanbase cockroachdb yugabyte)
else
  IFS=',' read -r -a dbs <<< "$DB_ARG"
  for db in "${dbs[@]}"; do
    if python3 "$ROOT/scripts/lib/db_capabilities.py" check --db "$db" --scene sysbench --ha --goal ha >/dev/null 2>&1; then
      continue
    fi
    if python3 "$ROOT/scripts/lib/db_capabilities.py" check --db "$db" --scene tsbs --ha --goal ha >/dev/null 2>&1; then
      continue
    fi
    echo "REJECT: --db $db is not HA-eligible (see config/db-capabilities.yaml)" >&2
    python3 "$ROOT/scripts/lib/db_capabilities.py" check --db "$db" --scene sysbench --ha --goal ha || true
    exit 1
  done
fi

default_yaml_for() {
  local db="$1"
  local base="${SUITE_DIR:-$ROOT/generated/compare/sysbench-ha-2h}"
  local match=""
  # Prefer newest matching profile in suite dir (2h-q500, 30m-c5m, …).
  match="$(ls -1t "$base"/sysbench-"${db}"-ha-*.yaml 2>/dev/null | head -1 || true)"
  if [[ -n "$match" ]]; then
    echo "$match"
    return
  fi
  echo "$ROOT/generated/compare/sysbench-ha-2h/sysbench-${db}-ha-2h-q500.yaml"
}

first_host_from_yaml() {
  local yaml="$1"
  # Prefer bladeTargets targetHost, else endpoints= comment.
  local h
  h="$(grep -E '^\s+targetHost:' "$yaml" 2>/dev/null | head -1 | awk '{print $2}' | tr -d '"' || true)"
  if [[ -n "$h" ]]; then
    echo "$h"
    return
  fi
  h="$(grep -E '^# endpoints=' "$yaml" 2>/dev/null | head -1 | sed 's/^# endpoints=//' | cut -d, -f1 | cut -d: -f1 || true)"
  echo "${h:-10.110.105.75}"
}

install_bundle() {
  local db="$1"
  local bundle="$BUNDLE_ROOT/$db"
  if [[ ! -d "$bundle" ]]; then
    echo "WARN: missing bundle $bundle (skip install; ensure node.env.$db on hosts)" >&2
    return 0
  fi
  echo "======== [1/4] install bundle $db → ${REMOTE_DIR}/node.env.${db} ========"
  python3 "$ROOT/scripts/ha-node/install_bundle.py" \
    --bundle "$bundle" \
    --remote-dir "$REMOTE_DIR" \
    --ssh-user "$SSH_USER" \
    --ssh-port "$SSH_PORT"
}

preflight_kill() {
  local db="$1"
  local host="$2"
  echo "======== [3/4] fault inject preflight (node-process kill) $db @ $host ========"
  local args=(--db "$db" --host "$host")
  SSH_USER="$SSH_USER" SSH_PORT="$SSH_PORT" HAB_REMOTE_DIR="$REMOTE_DIR" \
    HAB_BUNDLE_ROOT="$BUNDLE_ROOT" \
    bash "$ROOT/scripts/ha-node/verify-kill-recover.sh" "${args[@]}"
}

run_yaml() {
  local db="$1"
  local yaml="$2"
  if [[ ! -f "$yaml" ]]; then
    echo "missing yaml: $yaml" >&2
    return 1
  fi
  if [[ ! -x "$ROOT/target/run/runExperiment.sh" ]]; then
    echo "missing $ROOT/target/run/runExperiment.sh (mvn package first)" >&2
    return 1
  fi
  echo "======== [4/4] runExperiment $db ========"
  echo "yaml=$yaml"
  ( cd "$ROOT/target/run" && ./runExperiment.sh "$yaml" )
}

run_one_db() {
  local db="$1"
  local yaml="${YAML:-$(default_yaml_for "$db")}"
  local host="${HOST_ARG:-$(first_host_from_yaml "$yaml")}"

  echo ""
  echo "################ HA RUN db=$db host=$host ################"

  if [[ "$SKIP_INSTALL" != "1" ]]; then
    install_bundle "$db" || return 1
  else
    echo "======== [1/4] skip install ========"
  fi

  echo "======== [2/4] cluster prep ========"
  if [[ "$db" == "tidb" ]]; then
    bash "$ROOT/scripts/ha-node/restore-tidb-cluster.sh" || true
  elif [[ "$db" == "yugabyte" ]]; then
    bash "$ROOT/scripts/ha-node/ensure-yugabyte-cluster.sh" || return 1
  else
    echo "(no extra prep for $db)"
  fi

  if [[ "$SKIP_PREFLIGHT" != "1" ]]; then
    if ! preflight_kill "$db" "$host"; then
      echo "PREFLIGHT FAILED for $db — abort run (fix kill/recover before HA 发压)" >&2
      return 1
    fi
  else
    echo "======== [3/4] skip preflight ========"
  fi

  # Yugabyte: kill of one node can leave siblings YSQL Not Ready (no shm / recovery).
  # JDBC preflight still passes via multi-host; CREATE INDEX then hits socketTimeout.
  if [[ "$db" == "yugabyte" ]]; then
    echo "======== [3.5/4] yugabyte cluster Ready gate (post kill/recover) ========"
    if ! bash "$ROOT/scripts/ha-node/ensure-yugabyte-cluster.sh"; then
      echo "Yugabyte cluster not fully Ready after preflight — abort experiment" >&2
      return 1
    fi
    echo "yugabyte settle 20s before prepare…"
    sleep 20
  fi

  run_yaml "$db" "$yaml"
}

rc=0
for db in "${dbs[@]}"; do
  db="$(echo "$db" | tr -d '[:space:]')"
  [[ -z "$db" ]] && continue
  if ! run_one_db "$db"; then
    rc=1
    # Suite mode: continue; single db: stop
    if [[ "$DB_ARG" != "all" && "$DB_ARG" != *","* ]]; then
      exit "$rc"
    fi
    echo "======== FAILED $db (continue suite) ========" >&2
  fi
done

if [[ "$rc" -eq 0 ]]; then
  echo "======== HA RUN ALL PASSED ========"
else
  echo "======== HA RUN SOME FAILED ========" >&2
fi
exit "$rc"
