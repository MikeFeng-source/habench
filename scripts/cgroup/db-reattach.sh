#!/usr/bin/env bash
# Move running database processes into their cgroup (after systemd/tiup/obd start).
#
# Usage:
#   db-reattach.sh <db> [--profile NAME]
#
# Applies limits from profile (default unlimited = no-op unless profile set).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

usage() {
  sed -n '3,7p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

DB="${1:-}"
shift || true

PROFILE=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --profile)
      PROFILE="${2:-}"
      shift 2
      ;;
    -h|--help)
      usage
      ;;
    *)
      echo "db-reattach: unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

if [[ -z "$DB" ]]; then
  usage
fi

resolve_args=()
if [[ -n "$PROFILE" ]]; then
  resolve_args+=(--profile "$PROFILE")
fi

hab_cgroup_load_limits "$DB" "${resolve_args[@]}"

if [[ "${HAB_CG_UNLIMITED:-1}" == "1" ]]; then
  exit 0
fi

hab_cgroup_apply_limits "$DB"
hab_cgroup_reattach_pids "$DB"
echo "db-reattach: db=$DB profile=${HAB_CG_PROFILE:-?} attached" >&2
