#!/usr/bin/env bash
# Run on a lab DB node. Stop every known database except the round under test,
# or start/check that database.
#
# Usage:
#   isolate-node.sh stop-others <keep-db>
#   isolate-node.sh ensure-up <db>
#   isolate-node.sh verify <db> <primary|peer>
#
# primary: kept DB must be up, every other DB must be down.
# peer:    every other DB must be down (kept DB is not hosted here).
set -uo pipefail

ACTION="${1:-}"
DB="${2:-}"
ROLE="${3:-primary}"
# Graceful stop window before SIGKILL. Large engines need far more than a couple of seconds.
STOP_WAIT="${HAB_ISOLATE_STOP_WAIT_SEC:-60}"

ALL_DBS=(
  kaiwudb tidb postgresql mysql oceanbase tdengine
  cockroachdb yugabyte iotdb influxdb
)

log() { printf 'isolate-node: %s\n' "$*" >&2; }

# Lab PostgreSQL only. A distro postgres on the same host is not this database.
lab_postgres_pids() {
  local pid exe
  for pid in $(pgrep -x postgres 2>/dev/null || true); do
    exe="$(readlink -f "/proc/${pid}/exe" 2>/dev/null || true)"
    if [[ "$exe" == /data/fyx/postgres/bin/postgres ]]; then
      printf '%s\n' "$pid"
    fi
  done
}

tidb_units() {
  systemctl list-unit-files --type=service --no-legend 2>/dev/null \
    | awk '{print $1}' | sed 's/\.service$//' | grep -E '^(tidb|tikv|pd)-[0-9]+$' || true
}

db_alive() {
  case "$1" in
    kaiwudb) pgrep -x kwbase >/dev/null 2>&1 ;;
    # Any leftover component counts as not stopped (PD included).
    tidb)
      pgrep -x tidb-server >/dev/null 2>&1 \
        || pgrep -x tikv-server >/dev/null 2>&1 \
        || pgrep -x pd-server >/dev/null 2>&1
      ;;
    postgresql) lab_postgres_pids | grep -q . ;;
    mysql) pgrep -x mysqld >/dev/null 2>&1 ;;
    oceanbase) pgrep -x observer >/dev/null 2>&1 ;;
    tdengine) pgrep -x taosd >/dev/null 2>&1 ;;
    cockroachdb) pgrep -x cockroach >/dev/null 2>&1 ;;
    yugabyte) pgrep -x yb-tserver >/dev/null 2>&1 || pgrep -x yb-master >/dev/null 2>&1 || pgrep -x yugabyted >/dev/null 2>&1 ;;
    # Bracket so pgrep does not match its own argv. ConfigNode alone still counts as up.
    iotdb)
      pgrep -f '[o]rg.apache.iotdb.db.service.DataNode' >/dev/null 2>&1 \
        || pgrep -f '[o]rg.apache.iotdb.confignode.service.ConfigNode' >/dev/null 2>&1
      ;;
    influxdb) pgrep -f '[i]nfluxdb3' >/dev/null 2>&1 ;;
    *) return 1 ;;
  esac
}

# Ready to serve. TiDB needs PD as well as TiKV and tidb-server.
# IoTDB SQL is the DataNode; a leftover ConfigNode is alive but not ready.
db_ready() {
  case "$1" in
    tidb)
      pgrep -x pd-server >/dev/null 2>&1 \
        && pgrep -x tikv-server >/dev/null 2>&1 \
        && pgrep -x tidb-server >/dev/null 2>&1
      ;;
    iotdb)
      pgrep -f '[o]rg.apache.iotdb.db.service.DataNode' >/dev/null 2>&1
      ;;
    *) db_alive "$1" ;;
  esac
}

wait_until_dead() {
  local db="$1" sec="$2" i
  for ((i = 0; i < sec; i++)); do
    db_alive "$db" || return 0
    sleep 1
  done
  return 1
}

known_db() {
  local d
  for d in "${ALL_DBS[@]}"; do
    [[ "$d" == "$1" ]] && return 0
  done
  return 1
}

systemctl_stop() {
  local u
  for u in "$@"; do
    systemctl stop "$u" >/dev/null 2>&1 || true
  done
}

force_kill_x() {
  local name
  for name in "$@"; do
    pkill -9 -x "$name" >/dev/null 2>&1 || true
  done
}

request_stop() {
  local db="$1"
  case "$db" in
    kaiwudb)
      pkill -TERM -x kwbase >/dev/null 2>&1 || true
      ;;
    tidb)
      local units=()
      mapfile -t units < <(tidb_units)
      if [[ "${#units[@]}" -gt 0 ]]; then
        systemctl stop "${units[@]}" >/dev/null 2>&1 || true
      else
        systemctl_stop tidb-4000 tikv-20160 pd-2379
      fi
      pkill -TERM -x tidb-server >/dev/null 2>&1 || true
      pkill -TERM -x tikv-server >/dev/null 2>&1 || true
      pkill -TERM -x pd-server >/dev/null 2>&1 || true
      ;;
    postgresql)
      systemctl_stop postgresql
      if [[ -x /data/fyx/postgres/bin/pg_ctl && -d /data/fyx/ssd/postgres ]]; then
        su -s /bin/bash postgres -c \
          "/data/fyx/postgres/bin/pg_ctl -D /data/fyx/ssd/postgres stop -m fast" \
          >/dev/null 2>&1 || true
      fi
      ;;
    mysql)
      systemctl_stop mysql mysqld
      ;;
    oceanbase)
      pkill -TERM -x observer >/dev/null 2>&1 || true
      ;;
    tdengine)
      systemctl_stop taosd taosadapter taoskeeper taos-explorer
      ;;
    cockroachdb)
      pkill -TERM -x cockroach >/dev/null 2>&1 || true
      ;;
    yugabyte)
      local yb_bin="/data/fyx/yugabyte/yugabyte-2026.1.0.0/bin/yugabyted"
      local base
      if [[ -x "$yb_bin" ]]; then
        for base in /data/fyx/ssd/yugabyte/node*; do
          [[ -d "$base" ]] || continue
          runuser -u fengyouxu -- "$yb_bin" stop --base_dir="$base" >/dev/null 2>&1 || true
        done
      fi
      pkill -TERM -x yugabyted >/dev/null 2>&1 || true
      pkill -TERM -x yb-tserver >/dev/null 2>&1 || true
      pkill -TERM -x yb-master >/dev/null 2>&1 || true
      ;;
    iotdb)
      pkill -TERM -f '[o]rg.apache.iotdb.db.service.DataNode' >/dev/null 2>&1 || true
      pkill -TERM -f '[o]rg.apache.iotdb.confignode.service.ConfigNode' >/dev/null 2>&1 || true
      ;;
    influxdb)
      if [[ -x /data/fyx/influxdb/stop.sh ]]; then
        bash /data/fyx/influxdb/stop.sh >/dev/null 2>&1 || true
      fi
      systemctl_stop influxdb influxdb3
      pkill -TERM -f '[i]nfluxdb3' >/dev/null 2>&1 || true
      ;;
    *)
      log "no stop handler for ${db}"
      return 1
      ;;
  esac
}

force_stop() {
  local db="$1" pid
  case "$db" in
    kaiwudb) force_kill_x kwbase ;;
    tidb) force_kill_x tidb-server tikv-server pd-server ;;
    postgresql)
      while read -r pid; do
        [[ -n "$pid" ]] && kill -9 "$pid" >/dev/null 2>&1 || true
      done < <(lab_postgres_pids)
      ;;
    mysql) force_kill_x mysqld ;;
    oceanbase) force_kill_x observer ;;
    tdengine)
      force_kill_x taosd taosadapter taoskeeper
      pkill -9 -x taosexplorer >/dev/null 2>&1 || true
      ;;
    cockroachdb) force_kill_x cockroach ;;
    yugabyte) force_kill_x yugabyted yb-tserver yb-master ;;
    iotdb)
      pkill -9 -f '[o]rg.apache.iotdb.db.service.DataNode' >/dev/null 2>&1 || true
      pkill -9 -f '[o]rg.apache.iotdb.confignode.service.ConfigNode' >/dev/null 2>&1 || true
      ;;
    influxdb) pkill -9 -f '[i]nfluxdb3' >/dev/null 2>&1 || true ;;
    *) return 1 ;;
  esac
}

stop_one() {
  local db="$1"
  db_alive "$db" || return 0
  log "stopping ${db} (grace ${STOP_WAIT}s, then SIGKILL)"
  request_stop "$db" || return 1
  if wait_until_dead "$db" "$STOP_WAIT"; then
    log "stopped ${db}"
    return 0
  fi
  log "SIGKILL ${db} after ${STOP_WAIT}s"
  force_stop "$db" || true
  if wait_until_dead "$db" 15; then
    log "stopped ${db} after SIGKILL"
    return 0
  fi
  log "stop failed: ${db} still running"
  pgrep -a -x kwbase tidb-server tikv-server pd-server mysqld observer taosd cockroach yb-tserver yugabyted 2>/dev/null || true
  lab_postgres_pids | sed 's/^/lab-postgres pid /' >&2 || true
  return 1
}

reattach() {
  local db="$1"
  local cg="${HAB_CGROUP_DIR:-/data/fyx/habench/cgroup}/db-reattach.sh"
  [[ -x "$cg" ]] || return 0
  if [[ -n "${HAB_CGROUP_PROFILE:-}" ]]; then
    "$cg" "$db" --profile "${HAB_CGROUP_PROFILE}" >/dev/null 2>&1 || true
  else
    "$cg" "$db" >/dev/null 2>&1 || true
  fi
}

ensure_up() {
  local db="$1"
  local ha="/data/fyx/habench"
  local lab="${ha}/lab-start/${db}-start.sh"
  local rec="${ha}/${db}-recover.sh"
  if db_ready "$db"; then
    reattach "$db"
    log "ensure-up: ${db} already running"
    return 0
  fi
  log "ensure-up: starting ${db}"
  case "$db" in
    postgresql|mysql)
      if [[ -f "$lab" ]]; then
        bash "$lab" || true
      else
        systemctl start "$db" >/dev/null 2>&1 || true
      fi
      ;;
    influxdb)
      if [[ -x /data/fyx/influxdb/start.sh ]]; then
        bash /data/fyx/influxdb/start.sh || true
      else
        log "ensure-up: missing /data/fyx/influxdb/start.sh"
        return 1
      fi
      ;;
    tidb)
      local units=() u
      mapfile -t units < <(tidb_units)
      if [[ -f "$lab" ]]; then
        bash "$lab" node || true
      elif [[ "${#units[@]}" -gt 0 ]]; then
        for u in "${units[@]}"; do
          systemctl start "$u" >/dev/null 2>&1 || true
        done
      fi
      # tidb-recover.sh starts TiKV + tidb-server and waits for their ports. It does not start PD.
      if [[ -f "$rec" ]]; then
        bash "$rec" || true
      fi
      for u in "${units[@]}"; do
        [[ "$u" == pd-* ]] || continue
        systemctl start "$u" >/dev/null 2>&1 || true
      done
      ;;
    tdengine)
      if [[ -f "$lab" ]]; then
        bash "$lab" all || true
      fi
      if [[ -f "$rec" ]]; then
        bash "$rec" || true
      fi
      ;;
    *)
      if [[ -f "$rec" ]]; then
        bash "$rec" || true
      elif [[ -f "$lab" ]]; then
        bash "$lab" || true
      else
        log "ensure-up: no start script for ${db}"
        return 1
      fi
      ;;
  esac
  if db_ready "$db"; then
    reattach "$db"
    log "ensure-up: ${db} up"
    return 0
  fi
  log "ensure-up: ${db} still down"
  return 1
}

stop_others() {
  local keep="$1" d rc=0
  for d in "${ALL_DBS[@]}"; do
    [[ "$d" == "$keep" ]] && continue
    stop_one "$d" || rc=1
  done
  return "$rc"
}

verify() {
  local keep="$1" role="$2" d rc=0
  for d in "${ALL_DBS[@]}"; do
    [[ "$d" == "$keep" ]] && continue
    if db_alive "$d"; then
      log "verify FAIL: ${d} still running"
      rc=1
    fi
  done
  if [[ "$role" == "primary" ]]; then
    if db_ready "$keep"; then
      log "verify OK: ${keep} up, others down"
    else
      log "verify FAIL: ${keep} is not ready"
      rc=1
    fi
  elif [[ "$rc" -eq 0 ]]; then
    log "verify OK: other databases down (peer)"
  fi
  return "$rc"
}

norm_cpu() {
  local q p
  read -r q p <<<"$1"
  if [[ -z "${q}" || "${q}" == "?" ]]; then
    printf '?'
    return 0
  fi
  if [[ "${q}" == "max" ]]; then
    printf 'max'
    return 0
  fi
  printf '%s %s' "${q}" "${p:-100000}"
}

# After the round database is up: leaf exists, procs>0, and cpu/memory match the profile.
verify_cgroup() {
  local db="$1"
  local leaf="/sys/fs/cgroup/habench/${db}"
  local procs cpu mem profile resolver got line k v exp_cpu="" exp_mem=""
  if [[ ! -d "$leaf" ]]; then
    log "cgroup FAIL: leaf missing ${leaf}"
    return 1
  fi
  procs="$(wc -l <"$leaf/cgroup.procs" | tr -d ' ')"
  cpu="$(cat "$leaf/cpu.max" 2>/dev/null || echo '?')"
  mem="$(cat "$leaf/memory.max" 2>/dev/null || echo '?')"
  if [[ "${procs:-0}" -eq 0 ]]; then
    log "cgroup FAIL: ${db} procs=0 cpu=${cpu} mem=${mem}"
    return 1
  fi
  profile="${HAB_CGROUP_PROFILE:-}"
  if [[ -z "$profile" || "$profile" == "unlimited" ]]; then
    log "cgroup OK: ${db} procs=${procs} cpu=${cpu} mem=${mem} (no numeric profile)"
    return 0
  fi
  resolver="${HAB_CGROUP_DIR:-/data/fyx/habench/cgroup}/resolve_profile.py"
  if [[ ! -f "$resolver" ]]; then
    log "cgroup FAIL: resolver missing ${resolver}"
    return 1
  fi
  got="$(python3 "$resolver" --db "$db" --profile "$profile")" || {
    log "cgroup FAIL: cannot resolve profile ${profile}"
    return 1
  }
  while IFS= read -r line; do
    k="${line%%=*}"
    v="${line#*=}"
    case "$k" in
      HAB_CG_CPU_MAX) exp_cpu="$v" ;;
      HAB_CG_MEMORY_MAX) exp_mem="$v" ;;
    esac
  done <<<"$got"
  if [[ "$(norm_cpu "$cpu")" != "$(norm_cpu "$exp_cpu")" || "$mem" != "$exp_mem" ]]; then
    log "cgroup FAIL: ${db} cpu=${cpu} (want ${exp_cpu}) mem=${mem} (want ${exp_mem})"
    return 1
  fi
  local cgdir kpid pidfile
  cgdir="${HAB_CGROUP_DIR:-/data/fyx/habench/cgroup}"
  if [[ -f "${cgdir}/limit-keeper.sh" ]]; then
    kpid=""
    for pidfile in \
      "/var/lib/habench/cgroup-active/${db}.keeper.pid" \
      "${cgdir}/active/${db}.keeper.pid"; do
      if [[ -f "$pidfile" ]]; then
        kpid="$(tr -d '[:space:]' <"$pidfile" 2>/dev/null || true)"
        break
      fi
    done
    if [[ -z "$kpid" ]] || ! kill -0 "$kpid" 2>/dev/null; then
      log "cgroup FAIL: limit keeper not running for ${db}"
      return 1
    fi
    log "cgroup keeper pid=${kpid}"
  fi
  log "cgroup OK: ${db} profile=${profile} procs=${procs} cpu=${cpu} mem=${mem}"
  return 0
}

known_db "$DB" || { log "unknown db '${DB}'"; exit 2; }

case "$ACTION" in
  stop-others) stop_others "$DB" ;;
  ensure-up) ensure_up "$DB" ;;
  verify) verify "$DB" "$ROLE" ;;
  verify-cgroup) verify_cgroup "$DB" ;;
  *)
    log "usage: $0 stop-others|ensure-up|verify|verify-cgroup <db> [primary|peer]"
    exit 2
    ;;
esac
