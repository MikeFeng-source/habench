#!/usr/bin/env bash
# Shared paths for lab-start wrappers.
set -euo pipefail

lab_start_script_dir() {
  cd "$(dirname "${BASH_SOURCE[0]}")" && pwd
}

lab_start_repo_root() {
  cd "$(lab_start_script_dir)/../.." && pwd
}

lab_start_cgroup_dir() {
  if [[ -n "${HAB_CGROUP_DIR:-}" && -x "${HAB_CGROUP_DIR}/db-start.sh" ]]; then
    printf '%s' "$HAB_CGROUP_DIR"
    return 0
  fi
  local deployed="/data/fyx/habench/cgroup"
  if [[ -x "$deployed/db-start.sh" ]]; then
    printf '%s' "$deployed"
    return 0
  fi
  local repo
  repo="$(lab_start_repo_root)/scripts/cgroup"
  if [[ -x "$repo/db-start.sh" ]]; then
    printf '%s' "$repo"
    return 0
  fi
  echo "lab-start: cgroup scripts not found (install scripts/cgroup/install-to-lab.sh)" >&2
  return 1
}

lab_start_db_start() {
  local db="$1"
  shift
  local cg
  cg="$(lab_start_cgroup_dir)"
  "$cg/db-start.sh" "$db" "$@"
}

lab_start_db_reattach() {
  local db="$1"
  local cg
  cg="$(lab_start_cgroup_dir)"
  "$cg/db-reattach.sh" "$db" || true
}

lab_start_ha_node_dir() {
  if [[ -n "${HAB_NODE_DIR:-}" && -f "${HAB_NODE_DIR}/_common.sh" ]]; then
    printf '%s' "$HAB_NODE_DIR"
    return 0
  fi
  local deployed="/data/fyx/habench"
  if [[ -f "$deployed/_common.sh" ]]; then
    printf '%s' "$deployed"
    return 0
  fi
  printf '%s' "$(lab_start_repo_root)/scripts/ha-node"
}

lab_start_load_node_env() {
  local db="$1"
  local nd
  nd="$(lab_start_ha_node_dir)"
  # shellcheck source=/dev/null
  . "$nd/_common.sh"
  hab_load_node_env "$nd" "${db}-start.sh"
}
