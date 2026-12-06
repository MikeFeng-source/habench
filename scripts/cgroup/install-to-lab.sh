#!/usr/bin/env bash
# Install cgroup scripts + resource-profiles.yaml to lab DB nodes.
#
#   ./scripts/cgroup/install-to-lab.sh
#   ./scripts/cgroup/install-to-lab.sh --host 10.110.105.75 --dry-run
#
# When run ON a lab node (e.g. server75), that host is updated locally (no SSH loopback).
# Remote layout: /data/fyx/habench/cgroup/
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
REPO="$(cd "$ROOT/../.." && pwd)"
REMOTE_DIR="${HAB_CGROUP_REMOTE_DIR:-/data/fyx/habench/cgroup}"
SSH_USER="${HAB_SSH_USER:-root}"
SSH_PORT="${HAB_SSH_PORT:-2233}"
HOSTS=(10.110.105.75 10.110.105.76 10.110.105.77)
DRY_RUN=0

# shellcheck source=lab-host-exec.sh
. "$ROOT/lab-host-exec.sh"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --host)
      HOSTS=("${2}")
      shift 2
      ;;
    --remote-dir)
      REMOTE_DIR="${2}"
      shift 2
      ;;
    --ssh-user)
      SSH_USER="${2}"
      shift 2
      ;;
    --ssh-port)
      SSH_PORT="${2}"
      shift 2
      ;;
    --dry-run)
      DRY_RUN=1
      shift
      ;;
    -h|--help)
      sed -n '3,12p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

payload="$(mktemp)"
trap 'rm -f "$payload"' EXIT

tar -cf "$payload" \
  -C "$REPO/config" resource-profiles.yaml \
  -C "$ROOT" \
  _common.sh resolve_profile.py setup-cgroup2.sh db-start.sh db-reattach.sh db-status.sh limit-keeper.sh README.md lab-host-exec.sh 2>/dev/null \
  || tar -cf "$payload" \
    -C "$REPO/config" resource-profiles.yaml \
    -C "$ROOT" \
    _common.sh resolve_profile.py setup-cgroup2.sh db-start.sh db-reattach.sh db-status.sh limit-keeper.sh lab-host-exec.sh

install_on_host() {
  local h="$1"
  if is_local_lab_host "${h}"; then
    echo "==> ${h} -> ${REMOTE_DIR} (local)"
    [[ "$DRY_RUN" -eq 1 ]] && return 0
    mkdir -p "${REMOTE_DIR}"
    tar -xf "${payload}" -C "${REMOTE_DIR}"
    chmod +x "${REMOTE_DIR}"/*.sh "${REMOTE_DIR}"/resolve_profile.py 2>/dev/null || true
    return 0
  fi
  echo "==> ${h} -> ${REMOTE_DIR} (ssh)"
  if [[ "$DRY_RUN" -eq 1 ]]; then
    return 0
  fi
  # The tree is root-owned. A non-root lab login (fengyouxu) installs with sudo.
  if [[ "${SSH_USER}" == "root" ]]; then
    lab_ssh "${h}" "mkdir -p '${REMOTE_DIR}'" </dev/null
    lab_ssh "${h}" "tar -xf - -C '${REMOTE_DIR}' && chmod +x '${REMOTE_DIR}'/*.sh '${REMOTE_DIR}'/resolve_profile.py" \
      <"${payload}"
  else
    lab_ssh "${h}" "sudo -n mkdir -p '${REMOTE_DIR}'" </dev/null
    lab_ssh "${h}" "sudo -n tar -xf - -C '${REMOTE_DIR}' && sudo -n chmod +x '${REMOTE_DIR}'/*.sh '${REMOTE_DIR}'/resolve_profile.py" \
      <"${payload}"
  fi
}

for h in "${HOSTS[@]}"; do
  install_on_host "${h}"
done

echo "install-to-lab: done (${#HOSTS[@]} host(s))"
