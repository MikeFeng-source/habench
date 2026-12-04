#!/usr/bin/env bash
# Next-round auto chain (Phase 0 → Wave0 → A4). Does NOT start A5/A6/A2.
#
# Default flow:
#   1) Wait for in-flight A8 suite (TD/KW-tsbs retest) to exit
#   2) Write/refresh A8 conclusion snapshot under generated/batch/
#   3) Wave0: check-7db-lab.sh --process --cluster
#   4) Optional CRDB wipe+init (license window for A4)
#   5) run-a4.sh with CONTINUE_ON_ERROR=1, HAB_CGROUP_PROFILE=large-16c64g
#   6) Gate file: forbid blind A5 if A4 incomplete
#
# Usage (on lab 75 or from repo with HABENCH_ROOT):
#   ./scripts/lab/run-next-round-auto.sh
#   ./scripts/lab/run-next-round-auto.sh --skip-wait          # A8 already done
#   ./scripts/lab/run-next-round-auto.sh --phase0-only        # wait+conclude only
#   ./scripts/lab/run-next-round-auto.sh --from-wave0         # skip wait/conclude
#   ./scripts/lab/run-next-round-auto.sh --dry-run
#   HAB_AUTO_CRDB_WIPE=0 ./scripts/lab/run-next-round-auto.sh
#   HAB_WAVE0_SOFT=1 ./scripts/lab/run-next-round-auto.sh    # warn-only on check fail
#
# Env:
#   HAB_SSH_PORT (default 2233)
#   HAB_WAIT_A8_PID_FILE  default generated/batch/a8-ha-1h.pid
#   HAB_WAIT_A8_BATCH     default generated/batch/a-a8-20261202-082755
#   HAB_AUTO_CRDB_WIPE    default 1
#   HAB_WAVE0_SOFT        default 0 (nonzero exit aborts before A4)
#   CONTINUE_ON_ERROR     default 1 for A4
#
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT"

export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"
export CONTINUE_ON_ERROR="${CONTINUE_ON_ERROR:-1}"
export HAB_CGROUP_PROFILE="${HAB_CGROUP_PROFILE:-large-16c64g}"
export HAB_AUTO_CRDB_WIPE="${HAB_AUTO_CRDB_WIPE:-1}"
export HAB_WAVE0_SOFT="${HAB_WAVE0_SOFT:-0}"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"
export PATH="${JAVA_HOME}/bin:${PATH}"

PID_FILE="${HAB_WAIT_A8_PID_FILE:-$ROOT/generated/batch/a8-ha-1h.pid}"
A8_BATCH="${HAB_WAIT_A8_BATCH:-$ROOT/generated/batch/a-a8-20261202-082755}"
LOG_DIR="$ROOT/generated/batch"
STAMP="$(date +%Y%m%d-%H%M%S)"
MASTER_LOG="$LOG_DIR/next-round-auto-$STAMP.log"
STATE_DIR="$LOG_DIR/next-round-auto-$STAMP"
mkdir -p "$STATE_DIR" "$LOG_DIR"

SKIP_WAIT=0
PHASE0_ONLY=0
FROM_WAVE0=0
DRY_RUN=0

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help)
      sed -n '2,35p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    --skip-wait) SKIP_WAIT=1; shift ;;
    --phase0-only) PHASE0_ONLY=1; shift ;;
    --from-wave0) FROM_WAVE0=1; SKIP_WAIT=1; shift ;;
    --dry-run) DRY_RUN=1; shift ;;
    --no-crdb-wipe) HAB_AUTO_CRDB_WIPE=0; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*" | tee -a "$MASTER_LOG"; }

echo "$MASTER_LOG" >"$LOG_DIR/next-round-auto.latest-log"
echo "$$" >"$LOG_DIR/next-round-auto.pid"
log "next-round-auto start root=$ROOT dry_run=$DRY_RUN skip_wait=$SKIP_WAIT phase0_only=$PHASE0_ONLY from_wave0=$FROM_WAVE0 crdb_wipe=$HAB_AUTO_CRDB_WIPE"
log "master_log=$MASTER_LOG state=$STATE_DIR"

wait_a8() {
  if [[ "$SKIP_WAIT" -eq 1 ]]; then
    log "skip wait for A8"
    return 0
  fi
  local pid=""
  if [[ -f "$PID_FILE" ]]; then
    pid="$(cat "$PID_FILE" 2>/dev/null || true)"
  fi
  if [[ -z "$pid" ]] || ! kill -0 "$pid" 2>/dev/null; then
    log "A8 pid not running (pid_file=$PID_FILE pid=${pid:-none}) — treat as done"
    return 0
  fi
  log "waiting for A8 suite pid=$pid (poll 60s)…"
  local n=0
  while kill -0 "$pid" 2>/dev/null; do
    n=$((n + 1))
    if (( n % 5 == 1 )); then
      log "still waiting A8 pid=$pid etime=$(ps -p "$pid" -o etime= 2>/dev/null | tr -d ' ')"
      local latest
      latest="$(cat "$ROOT/generated/batch/a8-continue.latest-log" 2>/dev/null || true)"
      if [[ -n "$latest" && -f "$latest" ]]; then
        grep -E 'BEGIN |END |suite a8 done|ERROR:|FAILED|COMPLETED' "$latest" 2>/dev/null \
          | grep -v INSERT | tail -5 | while read -r line; do log "  a8: $line"; done || true
      fi
    fi
    sleep 60
  done
  log "A8 suite exited"
}

conclude_a8() {
  local out="$STATE_DIR/A8-conclusion-snapshot.md"
  local results="$A8_BATCH/results.tsv"
  local latest
  latest="$(cat "$ROOT/generated/batch/a8-continue.latest-log" 2>/dev/null || true)"
  {
    echo "# A8 auto snapshot ($STAMP)"
    echo
    echo "## results.tsv (\`${A8_BATCH}\`)"
    echo '```'
    if [[ -f "$results" ]]; then cat "$results"; else echo "(missing $results)"; fi
    echo '```'
    echo
    if [[ -f "$A8_BATCH/SUMMARY.txt" ]]; then
      echo "## SUMMARY"
      echo '```'
      cat "$A8_BATCH/SUMMARY.txt"
      echo '```'
      echo
    fi
    echo "## key log lines"
    echo '```'
    if [[ -n "$latest" && -f "$latest" ]]; then
      grep -E 'BEGIN |END |Steady TPS|failover RTO|fault-window RPO|FAILED|COMPLETED|suite a8 done|ERROR:|REPORT OK|continue after' "$latest" \
        | grep -v INSERT | tail -80 || true
    else
      echo "(no latest log)"
    fi
    echo '```'
    echo
    echo "## annotations (fixed)"
    echo "- RTO=0 with inject: do **not** read as no-fault (OB/CRDB/YB cases)."
    echo "- OB absΔ>maxRowDelta: verify FAIL even if missing=0."
    echo "- TSBS RPO COUNT flat + client ACK: durability signal (IoTDB/TD), not upsert false-positive after timeShift."
  } >"$out"
  cp -f "$out" "$LOG_DIR/A8-HA-CONCLUSION-AUTO-LATEST.md"
  # Merge pointer beside human draft if present
  if [[ -f "$LOG_DIR/A8-HA-CONCLUSION-20261202.md" ]]; then
    {
      echo
      echo "---"
      echo
      echo "## Auto snapshot appended ($STAMP)"
      echo
      echo "See also: \`$out\` / \`A8-HA-CONCLUSION-AUTO-LATEST.md\`"
      echo
      if [[ -f "$results" ]]; then
        echo '```'
        cat "$results"
        echo '```'
      fi
    } >>"$LOG_DIR/A8-HA-CONCLUSION-20261202.md"
  fi
  log "wrote A8 conclusion snapshot → $out"
}

wave0() {
  log "==== Wave0 check-7db-lab --process --cluster ===="
  if [[ "$DRY_RUN" -eq 1 ]]; then
    log "DRY: would run check-7db-lab.sh"
    return 0
  fi
  set +e
  bash "$ROOT/scripts/lab/check-7db-lab.sh" --process --cluster 2>&1 | tee -a "$MASTER_LOG" | tee "$STATE_DIR/wave0-check.log"
  local rc=${PIPESTATUS[0]}
  set -e
  if [[ "$rc" -ne 0 ]]; then
    log "Wave0 FAILED rc=$rc"
    if [[ "$HAB_WAVE0_SOFT" == "1" ]]; then
      log "HAB_WAVE0_SOFT=1 — continue to A4 anyway"
      return 0
    fi
    return "$rc"
  fi
  log "Wave0 OK"
}

crdb_wipe_reinit() {
  if [[ "$HAB_AUTO_CRDB_WIPE" != "1" ]]; then
    log "skip CRDB wipe (HAB_AUTO_CRDB_WIPE=$HAB_AUTO_CRDB_WIPE)"
    return 0
  fi
  log "==== CRDB wipe+init on 75/76/77 (license window) ===="
  if [[ "$DRY_RUN" -eq 1 ]]; then
    log "DRY: would wipe CRDB stores"
    return 0
  fi
  local h
  for h in 75 76 77; do
    ssh -o BatchMode=yes -o ConnectTimeout=20 -p "$HAB_SSH_PORT" "root@10.110.105.$h" \
      'pkill -9 -x cockroach || true; sleep 1; pgrep -a cockroach || echo cockroach-down' \
      | tee -a "$MASTER_LOG" || true
  done
  ssh -o BatchMode=yes -p "$HAB_SSH_PORT" root@10.110.105.75 \
    'rm -rf /data/fyx/ssd/cockroachdb/cockroachdb-data1; mkdir -p /data/fyx/ssd/cockroachdb/cockroachdb-data1; chown -R root:root /data/fyx/ssd/cockroachdb/cockroachdb-data1'
  ssh -o BatchMode=yes -p "$HAB_SSH_PORT" root@10.110.105.76 \
    'rm -rf /data/fyx/ssd/cockroachdb/cockroachdb-data2; mkdir -p /data/fyx/ssd/cockroachdb/cockroachdb-data2; chown -R root:root /data/fyx/ssd/cockroachdb/cockroachdb-data2'
  ssh -o BatchMode=yes -p "$HAB_SSH_PORT" root@10.110.105.77 \
    'rm -rf /data/fyx/ssd/cockroachdb/cockroachdb-data3; mkdir -p /data/fyx/ssd/cockroachdb/cockroachdb-data3; chown -R root:root /data/fyx/ssd/cockroachdb/cockroachdb-data3'
  for h in 75 76 77; do
    ssh -o BatchMode=yes -p "$HAB_SSH_PORT" "root@10.110.105.$h" \
      'timeout 45 bash /data/fyx/cockroachdb/start.sh >/tmp/crdb-start-auto.log 2>&1; echo rc=$?; pgrep -a cockroach | head -1' \
      | tee -a "$MASTER_LOG"
  done
  local i ok
  for i in $(seq 1 40); do
    ok=0
    timeout 1 bash -c 'echo >/dev/tcp/10.110.105.75/26367' 2>/dev/null && ok=$((ok + 1)) || true
    timeout 1 bash -c 'echo >/dev/tcp/10.110.105.76/26368' 2>/dev/null && ok=$((ok + 1)) || true
    timeout 1 bash -c 'echo >/dev/tcp/10.110.105.77/26369' 2>/dev/null && ok=$((ok + 1)) || true
    log "CRDB ports up: $ok/3 (try $i)"
    [[ "$ok" -eq 3 ]] && break
    sleep 2
  done
  ssh -o BatchMode=yes -p "$HAB_SSH_PORT" root@10.110.105.75 \
    'cd /data/fyx/cockroachdb && ./cockroach init --insecure --host=10.110.105.75:26367' \
    | tee -a "$MASTER_LOG" || true
  sleep 4
  # A4/TPC-C YAML uses user=habench (empty password, insecure). Wipe resets users.
  ssh -o BatchMode=yes -p "$HAB_SSH_PORT" root@10.110.105.75 \
    'cd /data/fyx/cockroachdb && ./cockroach sql --insecure --host=10.110.105.75:26367 -e "
CREATE USER IF NOT EXISTS habench;
GRANT admin TO habench;
SHOW USERS;
SHOW CLUSTER SETTING enterprise.license;
SHOW CLUSTER SETTING server.max_open_transactions_per_gateway;
"' \
    | tee -a "$MASTER_LOG" | tee "$STATE_DIR/crdb-habench-user.txt"
  ssh -o BatchMode=yes -p "$HAB_SSH_PORT" root@10.110.105.75 \
    'cd /data/fyx/cockroachdb && ./cockroach node status --insecure --host=10.110.105.75:26367 && ./cockroach sql --insecure --host=10.110.105.75:26367 --user=habench -e "SELECT 1 AS habench_ok;"' \
    | tee -a "$MASTER_LOG" | tee "$STATE_DIR/crdb-status.txt"
  log "CRDB wipe+init done (habench user ready)"
}

run_a4() {
  log "==== A4 TPC-C wh100 seven-DB (NO auto A5) ===="
  log "HAB_CGROUP_PROFILE=$HAB_CGROUP_PROFILE CONTINUE_ON_ERROR=$CONTINUE_ON_ERROR"
  if [[ "$DRY_RUN" -eq 1 ]]; then
    log "DRY: would run run-a4.sh"
    return 0
  fi
  # Explicit gate: never call run-a4-a5-serial
  set +e
  bash "$ROOT/scripts/lab/run-a4.sh" 2>&1 | tee -a "$MASTER_LOG" | tee "$STATE_DIR/a4-suite.log"
  local rc=${PIPESTATUS[0]}
  set -e
  # Locate newest a-a4 batch
  local batch
  batch="$(ls -dt "$ROOT"/generated/batch/a-a4-* 2>/dev/null | head -1 || true)"
  echo "batch=${batch:-}" >"$STATE_DIR/a4-batch.txt"
  echo "rc=$rc" >>"$STATE_DIR/a4-batch.txt"
  if [[ -n "$batch" && -f "$batch/results.tsv" ]]; then
    cp -f "$batch/results.tsv" "$STATE_DIR/a4-results.tsv"
    local ok n
    ok="$(grep -cE '\|OK\|' "$batch/results.tsv" 2>/dev/null || echo 0)"
    n="$(grep -cE '.' "$batch/results.tsv" 2>/dev/null || echo 0)"
    {
      echo "a4_batch=$batch"
      echo "ok_rows=$ok"
      echo "total_rows=$n"
      echo "rc=$rc"
      echo "generated_at=$(stamp)"
      if [[ "$ok" -ge 7 ]]; then
        echo "gate=A4_COMPLETE_OK"
        echo "allow_a5=1"
      else
        echo "gate=A4_INCOMPLETE"
        echo "allow_a5=0"
        echo "reason=ok_rows<$ok need 7 — do not start A5"
      fi
    } | tee "$STATE_DIR/a4-gate.txt" | tee "$LOG_DIR/a4-completion-gate.latest"
    log "A4 gate: $(cat "$STATE_DIR/a4-gate.txt" | tr '\n' ' ')"
  else
    echo -e "gate=A4_UNKNOWN\nallow_a5=0\nreason=missing results.tsv" | tee "$STATE_DIR/a4-gate.txt" | tee "$LOG_DIR/a4-completion-gate.latest"
  fi
  return "$rc"
}

# ----- main -----
if [[ "$FROM_WAVE0" -eq 0 ]]; then
  wait_a8
  conclude_a8
fi

if [[ "$PHASE0_ONLY" -eq 1 ]]; then
  log "phase0-only: stop before Wave0/A4"
  log "next-round-auto phase0 done"
  exit 0
fi

wave0
crdb_wipe_reinit
set +e
run_a4
a4_rc=$?
set -e

log "next-round-auto finished a4_rc=$a4_rc gate=$(grep ^gate= "$LOG_DIR/a4-completion-gate.latest" 2>/dev/null || echo n/a)"
log "REMINDER: A5/A2/A3 not started. Resume A4 with: ./scripts/lab/run-a4.sh --resume <a-a4-batch>"
exit "$a4_rc"
