#!/usr/bin/env bash
# Start a command under per-database cgroup limits (default: unlimited = passthrough).
#
# Usage:
#   db-start.sh <db> [--profile NAME] [--cpu N] [--memory SIZE] [--] <command...>
#   db-start.sh <db> --reattach-only
#
# Env overrides:
#   HAB_CGROUP_PROFILE   profile name
#   HAB_CGROUP_ENABLED=1 use medium-16c32g when profile unset (see resolve_profile.py)
#   HAB_CGROUP_CONFIG    path to resource-profiles.yaml
#
# Examples:
#   db-start.sh kaiwudb -- ./kwbase start --insecure ... --background
#   db-start.sh tidb --profile small-4c8g -- systemctl start tikv-20160
#   HAB_CGROUP_PROFILE=medium-16c32g db-start.sh mysql -- systemctl start mysql
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

usage() {
  sed -n '3,18p' "$0" | sed 's/^# \{0,1\}//'
  exit "${1:-0}"
}

if [[ $# -lt 1 ]]; then
  usage 2
fi

DB="$1"
shift

PROFILE=""
CPU=""
MEMORY=""
REATTACH_ONLY=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    --profile)
      PROFILE="${2:-}"
      shift 2
      ;;
    --cpu)
      CPU="${2:-}"
      shift 2
      ;;
    --memory)
      MEMORY="${2:-}"
      shift 2
      ;;
    --reattach-only)
      REATTACH_ONLY=1
      shift
      ;;
    -h|--help)
      usage 0
      ;;
    --)
      shift
      break
      ;;
    *)
      break
      ;;
  esac
done

# Explicit unlimited clears a stamp. With no profile at all, reuse the stamp so
# a restart stays inside the cap that was applied for this round.
CLEAR=0
if [[ "$PROFILE" == "unlimited" || "${HAB_CGROUP_PROFILE:-}" == "unlimited" ]]; then
  CLEAR=1
fi
if [[ -n "$CPU" && "$CPU" != "max" && "$CPU" != "unlimited" && "$CPU" != "0" ]]; then
  CLEAR=0
fi
if [[ -n "$MEMORY" && "$MEMORY" != "max" && "$MEMORY" != "unlimited" ]]; then
  CLEAR=0
fi
if [[ -z "$PROFILE" && -z "${HAB_CGROUP_PROFILE:-}" && -z "$CPU" && -z "$MEMORY" ]]; then
  stamped="$(hab_cgroup_read_stamp_profile "$DB" || true)"
  if [[ -n "$stamped" ]]; then
    PROFILE="$stamped"
  fi
fi

resolve_args=()
[[ -n "$PROFILE" ]] && resolve_args+=(--profile "$PROFILE")
[[ -n "$CPU" ]] && resolve_args+=(--cpu "$CPU")
[[ -n "$MEMORY" ]] && resolve_args+=(--memory "$MEMORY")

hab_cgroup_load_limits "$DB" "${resolve_args[@]}"

if [[ "${HAB_CG_UNLIMITED:-1}" == "1" && "$CLEAR" -eq 1 ]]; then
  hab_cgroup_release "$DB"
  if [[ "$REATTACH_ONLY" -eq 1 ]]; then
    exit 0
  fi
  if [[ $# -lt 1 ]]; then
    echo "db-start: missing command after --" >&2
    usage 2
  fi
  exec "$@"
fi

if [[ "${HAB_CG_UNLIMITED:-1}" == "1" ]]; then
  if [[ "$REATTACH_ONLY" -eq 1 ]]; then
    exit 0
  fi
  if [[ $# -lt 1 ]]; then
    echo "db-start: missing command after --" >&2
    usage 2
  fi
  exec "$@"
fi

hab_cgroup_apply_limits "$DB"
hab_cgroup_write_stamp "$DB"
hab_cgroup_keeper_start "$DB"
if [[ "$REATTACH_ONLY" -eq 1 ]]; then
  hab_cgroup_reattach_pids "$DB"
  exit 0
fi

if [[ $# -lt 1 ]]; then
  echo "db-start: missing command after --" >&2
  usage 2
fi

echo "db-start: db=$DB profile=${HAB_CG_PROFILE:-?} cpu=${HAB_CG_CPU_MAX:-max} mem=${HAB_CG_MEMORY_MAX:-max}" >&2
hab_cgroup_run_in_leaf "$DB" "$@"
hab_cgroup_reattach_pids "$DB"
