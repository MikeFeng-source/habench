#!/usr/bin/env bash
# Before one lab round, stop every other database on 75/76/77 and make sure
# the database under test is up.
#
# Co-resident databases are stopped so the cgroup cap is the database under test.
# A numeric profile is stamped on the node and kept by limit-keeper.sh.
#
# Usage:
#   ./scripts/lab/isolate-round-db.sh --db kaiwudb
#   ./scripts/lab/isolate-round-db.sh --db postgresql --dry-run
#
# Single-node databases (postgresql, mysql, influxdb) are started only on the
# first lab host. Distributed databases are started on every host.
# Other databases are stopped on every host either way.
#
# Env:
#   HAB_LAB_HOSTS       space-separated, default 10.110.105.75 76 77
#   HAB_SSH_USER        default root
#   HAB_SSH_PORT        default 2233
#   HAB_CGROUP_PROFILE  forwarded so a start/reattach keeps the suite cap
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
NODE_SCRIPT="${ROOT}/scripts/lab/lib/isolate-node.sh"
# shellcheck source=../cgroup/lab-host-exec.sh
. "${ROOT}/scripts/cgroup/lab-host-exec.sh"

DB=""
DRY_RUN=0

usage() {
  sed -n '2,16p' "$0" | sed 's/^# \{0,1\}//'
  exit "${1:-0}"
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage 0 ;;
    --db)
      DB="${2:-}"
      shift 2
      ;;
    --dry-run) DRY_RUN=1; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      usage 2
      ;;
  esac
done

[[ -n "${DB}" ]] || { echo "ERROR: --db required" >&2; usage 2; }
[[ -f "${NODE_SCRIPT}" ]] || { echo "ERROR: missing ${NODE_SCRIPT}" >&2; exit 1; }

if [[ -n "${HAB_LAB_HOSTS:-}" ]]; then
  # shellcheck disable=SC2206
  HOSTS=(${HAB_LAB_HOSTS})
else
  HOSTS=(10.110.105.75 10.110.105.76 10.110.105.77)
fi

case "${DB}" in
  postgresql|mysql|influxdb) PRIMARY=("${HOSTS[0]}") ;;
  kaiwudb|tidb|oceanbase|tdengine|cockroachdb|yugabyte|iotdb)
    PRIMARY=("${HOSTS[@]}")
    ;;
  *)
    echo "ERROR: unknown database '${DB}'" >&2
    exit 2
    ;;
esac

log() { printf '[isolate] %s\n' "$*"; }

run_node() {
  local host="$1" action="$2" db="$3" role="${4:-}"
  local env_prefix="export HAB_CGROUP_PROFILE=$(printf '%q' "${HAB_CGROUP_PROFILE:-}");"
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: ${host} ${action} ${db} ${role}"
    return 0
  fi
  log "${host} ${action} ${db} ${role}"
  if is_local_lab_host "${host}"; then
    # shellcheck disable=SC2086
    env HAB_CGROUP_PROFILE="${HAB_CGROUP_PROFILE:-}" \
      bash "${NODE_SCRIPT}" "${action}" "${db}" ${role:+"$role"} || return $?
    return 0
  fi
  # stdin is the node script; remote bash -s does not see the orchestrator's files.
  lab_ssh "${host}" "${env_prefix} bash -s -- $(printf '%q ' "${action}" "${db}" ${role:+"$role"})" \
    <"${NODE_SCRIPT}" || return $?
}

is_primary() {
  local host="$1" h
  for h in "${PRIMARY[@]}"; do
    [[ "$h" == "$host" ]] && return 0
  done
  return 1
}

log "round db=${DB} hosts=${HOSTS[*]} primary=${PRIMARY[*]} profile=${HAB_CGROUP_PROFILE:-<unset>}"

fails=0
for host in "${HOSTS[@]}"; do
  if ! run_node "${host}" stop-others "${DB}"; then
    log "ERROR: stop-others failed on ${host}"
    fails=$((fails + 1))
  fi
done
if [[ "${fails}" -ne 0 ]]; then
  log "ERROR: refused to start ${DB} while other databases are still up"
  exit 1
fi

for host in "${PRIMARY[@]}"; do
  if ! run_node "${host}" ensure-up "${DB}"; then
    log "ERROR: ensure-up ${DB} failed on ${host}"
    fails=$((fails + 1))
  fi
done
if [[ "${fails}" -ne 0 ]]; then
  exit 1
fi

# Suite-level cgroup verify runs before isolation, while every database is still up.
# Recheck the database that will actually serve this round.
if [[ -n "${HAB_CGROUP_PROFILE:-}" && "${HAB_CGROUP_PROFILE}" != "unlimited" ]]; then
  for host in "${PRIMARY[@]}"; do
    if ! run_node "${host}" verify-cgroup "${DB}"; then
      log "ERROR: cgroup verify failed on ${host} for ${DB} profile=${HAB_CGROUP_PROFILE}"
      fails=$((fails + 1))
    fi
  done
  if [[ "${fails}" -ne 0 ]]; then
    exit 1
  fi
else
  log "skip cgroup recheck (HAB_CGROUP_PROFILE unset or unlimited)"
fi

for host in "${HOSTS[@]}"; do
  role="peer"
  if is_primary "${host}"; then
    role="primary"
  fi
  if ! run_node "${host}" verify "${DB}" "${role}"; then
    log "ERROR: verify failed on ${host} (${role})"
    fails=$((fails + 1))
  fi
done

if [[ "${fails}" -ne 0 ]]; then
  exit 1
fi
if [[ "${DRY_RUN}" -eq 1 ]]; then
  log "DRY-RUN OK: would leave only ${DB} up for this round"
else
  log "OK: only ${DB} is up for this round"
fi
