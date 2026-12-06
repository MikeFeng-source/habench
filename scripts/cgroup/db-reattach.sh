#!/usr/bin/env bash
# Move running database processes into their cgroup (after systemd/tiup/obd start).
#
# Usage:
#   db-reattach.sh <db> [--profile NAME]
#
# A numeric profile is written to a stamp and kept in force by limit-keeper.sh
# (limits rewritten and new PIDs moved back every few seconds). A later call
# with no profile reapplies that stamp, so HA recover does not drop the cap.
# Caps are cleared only for an explicit unlimited profile.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

usage() {
  sed -n '3,10p' "$0" | sed 's/^# \{0,1\}//'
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

# Explicit means the caller named a profile (CLI or HAB_CGROUP_PROFILE).
# Otherwise reuse the stamp left by the last numeric apply.
EXPLICIT=0
REQUESTED=""
if [[ -n "$PROFILE" ]]; then
  REQUESTED="$PROFILE"
  EXPLICIT=1
elif [[ -n "${HAB_CGROUP_PROFILE:-}" ]]; then
  REQUESTED="${HAB_CGROUP_PROFILE}"
  EXPLICIT=1
else
  REQUESTED="$(hab_cgroup_read_stamp_profile "$DB" || true)"
fi

CLEAR=0
if [[ "$EXPLICIT" -eq 1 && "$REQUESTED" == "unlimited" ]]; then
  CLEAR=1
fi

resolve_args=()
if [[ -n "$REQUESTED" ]]; then
  resolve_args+=(--profile "$REQUESTED")
fi

hab_cgroup_load_limits "$DB" "${resolve_args[@]}"

if [[ "${HAB_CG_UNLIMITED:-1}" == "1" ]]; then
  if [[ "$CLEAR" -eq 1 ]]; then
    hab_cgroup_release "$DB"
    echo "db-reattach: db=$DB cleared caps (unlimited)" >&2
    exit 0
  fi
  # No stamp and no explicit profile: do not wipe a cap that is already on the leaf.
  # If the leaf still has a numeric cap, pull PIDs back under it.
  leaf="$(hab_cgroup_leaf_path "$DB")"
  if [[ -d "$leaf" ]]; then
    cpu_line="$(tr -d '\r' <"$leaf/cpu.max" 2>/dev/null || echo max)"
    mem="$(tr -d '[:space:]' <"$leaf/memory.max" 2>/dev/null || echo max)"
    read -r cpu_q _ <<<"$cpu_line"
    if [[ -n "${cpu_q}" && "${cpu_q}" != "max" && "$mem" != "max" && -n "$mem" ]]; then
      hab_cgroup_reattach_pids "$DB"
      echo "db-reattach: db=$DB kept existing cap cpu=${cpu_line} mem=${mem}" >&2
    fi
  fi
  exit 0
fi

hab_cgroup_apply_limits "$DB"
hab_cgroup_write_stamp "$DB"
hab_cgroup_reattach_pids "$DB"
hab_cgroup_keeper_start "$DB"
echo "db-reattach: db=$DB profile=${HAB_CG_PROFILE:-?} attached (keeper)" >&2
