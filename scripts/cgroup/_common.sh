#!/usr/bin/env bash
# Shared cgroup2 helpers for Habench lab DB starts.
set -euo pipefail

hab_cgroup_script_dir() {
  cd "$(dirname "${BASH_SOURCE[0]}")" && pwd
}

hab_cgroup_repo_root() {
  local d
  d="$(hab_cgroup_script_dir)"
  cd "$d/../.." && pwd
}

hab_cgroup_config_path() {
  if [[ -n "${HAB_CGROUP_CONFIG:-}" ]]; then
    printf '%s' "$HAB_CGROUP_CONFIG"
    return 0
  fi
  local deployed="${HAB_CGROUP_DIR:-/data/fyx/habench/cgroup}/resource-profiles.yaml"
  if [[ -f "$deployed" ]]; then
    printf '%s' "$deployed"
    return 0
  fi
  printf '%s/config/resource-profiles.yaml' "$(hab_cgroup_repo_root)"
}

hab_cgroup_root_path() {
  if [[ -n "${HAB_CGROUP_ROOT:-}" ]]; then
    printf '%s' "$HAB_CGROUP_ROOT"
    return 0
  fi
  printf '%s' "/sys/fs/cgroup/habench"
}

hab_cgroup_sanitize_db() {
  local db="$1"
  db="$(printf '%s' "$db" | tr '[:upper:]' '[:lower:]')"
  db="${db//[^a-z0-9._-]/_}"
  printf '%s' "$db"
}

hab_cgroup_leaf_path() {
  local db
  db="$(hab_cgroup_sanitize_db "$1")"
  printf '%s/%s' "$(hab_cgroup_root_path)" "$db"
}

hab_cgroup_load_limits() {
  # Usage: hab_cgroup_load_limits <db> [extra resolve_profile.py args...]
  local db="$1"
  shift
  local cfg resolver
  cfg="$(hab_cgroup_config_path)"
  resolver="$(hab_cgroup_script_dir)/resolve_profile.py"
  if [[ ! -x "$resolver" ]]; then
    echo "hab_cgroup: missing $resolver" >&2
    return 1
  fi
  # shellcheck disable=SC2046
  eval "$(python3 "$resolver" --db "$db" --config "$cfg" "$@")"
}

hab_cgroup_ensure_hierarchy() {
  local root leaf parent
  root="$(hab_cgroup_root_path)"
  parent="$(dirname "$root")"

  if [[ ! -d /sys/fs/cgroup ]]; then
    echo "hab_cgroup: /sys/fs/cgroup not found (need cgroup v2)" >&2
    return 1
  fi

  if [[ "$(stat -fc %T "$parent" 2>/dev/null || echo "")" != cgroup2fs ]]; then
    echo "hab_cgroup: WARN expected cgroup v2 unified hierarchy under $parent" >&2
  fi

  if [[ ! -d "$root" ]]; then
    mkdir -p "$root"
  fi

  # Enable cpu/memory on root → habench (best effort; may already be set).
  if [[ -w "$parent/cgroup.subtree_control" ]]; then
    grep -qE '(^| )cpu($| )' "$parent/cgroup.subtree_control" 2>/dev/null \
      || echo "+cpu" >>"$parent/cgroup.subtree_control" 2>/dev/null || true
    grep -qE '(^| )memory($| )' "$parent/cgroup.subtree_control" 2>/dev/null \
      || echo "+memory" >>"$parent/cgroup.subtree_control" 2>/dev/null || true
  fi
  if [[ -w "$root/cgroup.subtree_control" ]]; then
    grep -qE '(^| )cpu($| )' "$root/cgroup.subtree_control" 2>/dev/null \
      || echo "+cpu" >>"$root/cgroup.subtree_control" 2>/dev/null || true
    grep -qE '(^| )memory($| )' "$root/cgroup.subtree_control" 2>/dev/null \
      || echo "+memory" >>"$root/cgroup.subtree_control" 2>/dev/null || true
  fi
}

hab_cgroup_normalize_cpu_max() {
  # Normalize cgroup v2 cpu.max to "QUOTA PERIOD" (default period 100000).
  local s="$1" q p
  s="${s//$'\r'/}"
  read -r q p <<<"${s}"
  if [[ -z "${q}" || "${q}" == "?" ]]; then
    printf '?'
    return 0
  fi
  if [[ "${q}" == "max" ]]; then
    printf 'max'
    return 0
  fi
  p="${p:-100000}"
  printf '%s %s' "${q}" "${p}"
}

hab_cgroup_cpu_max_matches() {
  local actual="$1" expected="$2"
  local an en
  an="$(hab_cgroup_normalize_cpu_max "${actual}")"
  en="$(hab_cgroup_normalize_cpu_max "${expected}")"
  [[ "${an}" == "${en}" ]]
}

hab_cgroup_apply_limits() {
  local db="$1"
  local leaf
  leaf="$(hab_cgroup_leaf_path "$db")"
  hab_cgroup_ensure_hierarchy
  mkdir -p "$leaf"

  if [[ "${HAB_CG_CPU_MAX:-max}" != "max" ]]; then
    echo "${HAB_CG_CPU_MAX}" >"$leaf/cpu.max"
  else
    echo max >"$leaf/cpu.max"
  fi

  if [[ "${HAB_CG_MEMORY_MAX:-max}" != "max" ]]; then
    echo "${HAB_CG_MEMORY_MAX}" >"$leaf/memory.max"
  else
    echo max >"$leaf/memory.max"
  fi
}

hab_cgroup_move_pid() {
  local db="$1"
  local pid="$2"
  local leaf procs
  leaf="$(hab_cgroup_leaf_path "$db")"
  procs="$leaf/cgroup.procs"
  [[ -d "$leaf" ]] || return 0
  [[ "$pid" =~ ^[0-9]+$ ]] || return 0
  [[ -e "/proc/$pid" ]] || return 0
  echo "$pid" >>"$procs" 2>/dev/null || true
}

hab_cgroup_patterns_for_db() {
  local db="$1"
  local cfg py
  cfg="$(hab_cgroup_config_path)"
  py="$(hab_cgroup_script_dir)/resolve_profile.py"
  python3 - "$db" "$cfg" <<'PY'
import sys
from pathlib import Path

db, cfg_path = sys.argv[1], Path(sys.argv[2])
try:
    import yaml
except ImportError:
    sys.exit(0)
raw = yaml.safe_load(cfg_path.read_text(encoding="utf-8")) or {}
patterns = (raw.get("db_process_patterns") or {}).get(db) or []
for p in patterns:
    print(p)
PY
}

hab_cgroup_reattach_pids() {
  local db="$1"
  local leaf moved=0
  leaf="$(hab_cgroup_leaf_path "$db")"
  [[ -d "$leaf" ]] || return 0

  local pat
  while IFS= read -r pat; do
    [[ -n "$pat" ]] || continue
    if [[ "$pat" == pattern:* ]]; then
      local regex="${pat#pattern:}"
      local pid
      while read -r pid; do
        hab_cgroup_move_pid "$db" "$pid"
        moved=1
      done < <(pgrep -f "$regex" 2>/dev/null || true)
    else
      local pid
      while read -r pid; do
        hab_cgroup_move_pid "$db" "$pid"
        moved=1
      done < <(pgrep -x "$pat" 2>/dev/null || true)
    fi
  done < <(hab_cgroup_patterns_for_db "$db")

  if [[ "$moved" -eq 0 ]]; then
    return 0
  fi
}

hab_cgroup_run_in_leaf() {
  # Run command with current shell moved into leaf (children inherit).
  local db="$1"
  shift
  local leaf
  leaf="$(hab_cgroup_leaf_path "$db")"
  (
    echo $$ >"$leaf/cgroup.procs"
    exec "$@"
  )
}
