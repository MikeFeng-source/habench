#!/usr/bin/env bash
# Re-apply a database cgroup cap and pull matching PIDs back into the leaf.
# db-reattach.sh / db-start.sh start this after a numeric profile is stamped.
# The process exits when that stamp is removed (explicit unlimited / rollback).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

DB="${1:-}"
if [[ -z "$DB" ]]; then
  echo "limit-keeper: usage: limit-keeper.sh <db>" >&2
  exit 2
fi

INTERVAL="${HAB_CGROUP_KEEP_SEC:-2}"
pidfile="$(hab_cgroup_keeper_pidfile "$DB")"
echo $$ >"$pidfile"
trap 'exit 0' TERM INT

while true; do
  profile="$(hab_cgroup_read_stamp_profile "$DB" || true)"
  if [[ -z "$profile" || "$profile" == "unlimited" ]]; then
    exit 0
  fi
  if ! hab_cgroup_load_limits "$DB" --profile "$profile"; then
    sleep "$INTERVAL" || exit 0
    continue
  fi
  if [[ "${HAB_CG_UNLIMITED:-1}" == "1" ]]; then
    exit 0
  fi
  # Rollback may have removed the stamp while the profile was resolving.
  profile="$(hab_cgroup_read_stamp_profile "$DB" || true)"
  if [[ -z "$profile" || "$profile" == "unlimited" ]]; then
    exit 0
  fi
  hab_cgroup_apply_limits "$DB"
  hab_cgroup_reattach_pids "$DB"
  sleep "$INTERVAL" || exit 0
done
