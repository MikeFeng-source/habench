#!/usr/bin/env bash
# Host CPU / memory / disk-IO sampler + data-dir size snapshots.
# Runs entirely on the DB node; the driver only uploads/starts/stops/fetches.
#
# Usage:
#   host_metrics_collector.sh start    --out DIR --interval SEC --paths PATH[,PATH...] [--experiment-id ID]
#   host_metrics_collector.sh stop     --out DIR
#   host_metrics_collector.sh status   --out DIR
#   host_metrics_collector.sh run-loop --out DIR --interval SEC --disk DEV   # internal
#
# Outputs under --out:
#   metrics.csv   epoch_ms,cpu_util,mem_used_bytes,mem_used_pct,disk_read_bps,disk_write_bps,disk_util
#   summary.json  bytes_before / bytes_after / disk_device / …
#   collector.pid
set -euo pipefail

SELF="$(readlink -f "$0" 2>/dev/null || realpath "$0" 2>/dev/null || echo "$0")"

CMD="${1:-}"
shift || true

OUT_DIR=""
INTERVAL_SEC=10
DATA_PATHS=""
EXPERIMENT_ID=""
DISK_DEV=""

while [[ $# -gt 0 ]]; do
  case "$1" in
    --out) OUT_DIR="$2"; shift 2 ;;
    --interval) INTERVAL_SEC="$2"; shift 2 ;;
    --paths) DATA_PATHS="$2"; shift 2 ;;
    --experiment-id) EXPERIMENT_ID="$2"; shift 2 ;;
    --disk) DISK_DEV="$2"; shift 2 ;;
    *) echo "unknown arg: $1" >&2; exit 2 ;;
  esac
done

if [[ -z "$OUT_DIR" ]]; then
  echo "--out DIR required" >&2
  exit 2
fi

PID_FILE="$OUT_DIR/collector.pid"
CSV_FILE="$OUT_DIR/metrics.csv"
SUMMARY_FILE="$OUT_DIR/summary.json"
LOG_FILE="$OUT_DIR/collector.log"
ENV_FILE="$OUT_DIR/collector.env"

mkdir -p "$OUT_DIR"

read_cpu_total_idle() {
  awk '/^cpu / {
    idle=$5+$6;
    total=0; for (i=2;i<=NF;i++) total+=$i;
    print total, idle; exit
  }' /proc/stat
}

read_mem() {
  awk '
    /^MemTotal:/ { total=$2 }
    /^MemAvailable:/ { avail=$2 }
    END {
      if (total <= 0) { print 0, 0; exit }
      used = (total - avail) * 1024
      pct = 100.0 * (total - avail) / total
      printf "%.0f %.2f\n", used, pct
    }
  ' /proc/meminfo
}

resolve_disk_dev() {
  local path="$1"
  # Prefer an existing path: walk parents, then common lab SSD mount.
  if [[ -z "$path" || ! -e "$path" ]]; then
    local cand
    if [[ -n "$path" ]]; then
      cand="$path"
      while [[ -n "$cand" && "$cand" != "/" ]]; do
        cand=$(dirname "$cand")
        if [[ -e "$cand" ]]; then
          path="$cand"
          break
        fi
      done
    fi
  fi
  if [[ -z "$path" || ! -e "$path" ]]; then
    for cand in /data/fyx/ssd /data/fyx /data; do
      if [[ -e "$cand" ]]; then
        path="$cand"
        break
      fi
    done
  fi
  if [[ -z "$path" || ! -e "$path" ]]; then
    lsblk -dn -o NAME,TYPE 2>/dev/null | awk '$2=="disk"{print $1; exit}'
    return
  fi
  local src
  src=$(findmnt -n -o SOURCE -T "$path" 2>/dev/null || true)
  if [[ -z "$src" ]]; then
    lsblk -dn -o NAME,TYPE 2>/dev/null | awk '$2=="disk"{print $1; exit}'
    return
  fi
  # Resolve mapper symlinks (/dev/mapper/foo -> /dev/dm-0). Plain `stat` on the
  # symlink yields maj:min 0:0 and breaks /sys/dev/block lookup.
  local real="$src"
  if [[ -L "$src" ]]; then
    real=$(readlink -f "$src" 2>/dev/null || echo "$src")
  fi
  local base
  base=$(basename "$real")
  if grep -qE "[[:space:]]${base}[[:space:]]" /proc/diskstats 2>/dev/null; then
    echo "$base"
    return
  fi
  # Fallback: maj:min via the resolved block node (not the symlink).
  if [[ -b "$real" ]]; then
    local majmin dm
    majmin=$(stat -c '%t:%T' "$real" 2>/dev/null || true)
    if [[ -n "$majmin" && "$majmin" != "0:0" ]]; then
      dm=$(basename "$(readlink -f "/sys/dev/block/$majmin" 2>/dev/null)" 2>/dev/null || true)
      if [[ -n "$dm" ]] && grep -qE "[[:space:]]${dm}[[:space:]]" /proc/diskstats 2>/dev/null; then
        echo "$dm"
        return
      fi
    fi
  fi
  base=$(basename "$src")
  if grep -qE "[[:space:]]${base}[[:space:]]" /proc/diskstats 2>/dev/null; then
    echo "$base"
    return
  fi
  if [[ -r "/sys/block/$base/stat" ]]; then
    echo "$base"
    return
  fi
  local parent
  parent=$(lsblk -no PKNAME "$real" 2>/dev/null | head -n1 || true)
  if [[ -n "$parent" ]] && grep -qE "[[:space:]]${parent}[[:space:]]" /proc/diskstats 2>/dev/null; then
    echo "$parent"
    return
  fi
  # last resort: strip partition suffix
  echo "$base" | sed -E 's/p?[0-9]+$//'
}

read_diskstats() {
  local dev="$1"
  awk -v d="$dev" '
    $3==d {
      print $6+0, $10+0, $13+0; exit
    }
  ' /proc/diskstats
}

du_paths_json() {
  local paths_csv="$1"
  local total=0
  local first=1
  printf '{'
  if [[ -n "$paths_csv" ]]; then
    local IFS=','
    # shellcheck disable=SC2086
    set -- $paths_csv
    for p in "$@"; do
      p="${p#"${p%%[![:space:]]*}"}"
      p="${p%"${p##*[![:space:]]}"}"
      [[ -z "$p" ]] && continue
      local b=0
      if [[ -e "$p" ]]; then
        b=$(du -sb "$p" 2>/dev/null | awk '{print $1}')
        b=${b:-0}
      else
        echo "warn: data path missing, counted as 0: $p" >&2
      fi
      total=$((total + b))
      if [[ $first -eq 0 ]]; then printf ','; fi
      first=0
      # escape backslash and quote in path for JSON
      local pe
      pe=$(printf '%s' "$p" | sed 's/\\/\\\\/g; s/"/\\"/g')
      printf '"%s":%s' "$pe" "$b"
    done
  fi
  if [[ $first -eq 0 ]]; then printf ','; fi
  printf '"_total":%s}' "$total"
}

now_ms() {
  date +%s%3N 2>/dev/null || echo $(($(date +%s) * 1000))
}

write_summary_partial() {
  local before_json="$1"
  local after_json="${2:-}"
  local disk_dev="$3"
  local started="$4"
  local stopped="${5:-}"
  local read_bytes="${6:-}"
  local write_bytes="${7:-}"
  local host
  host=$(hostname -s 2>/dev/null || hostname || echo unknown)
  local paths_json='[]'
  if [[ -n "$DATA_PATHS" ]]; then
    paths_json='['
    local first=1
    local IFS=','
    # shellcheck disable=SC2086
    set -- $DATA_PATHS
    for p in "$@"; do
      p="${p#"${p%%[![:space:]]*}"}"
      p="${p%"${p##*[![:space:]]}"}"
      [[ -z "$p" ]] && continue
      local pe
      pe=$(printf '%s' "$p" | sed 's/\\/\\\\/g; s/"/\\"/g')
      if [[ $first -eq 0 ]]; then paths_json+=','; fi
      first=0
      paths_json+="\"$pe\""
    done
    paths_json+=']'
  fi
  {
    printf '{\n'
    printf '  "host": "%s",\n' "$host"
    printf '  "experiment_id": "%s",\n' "$EXPERIMENT_ID"
    printf '  "data_paths": %s,\n' "$paths_json"
    printf '  "disk_device": "%s",\n' "$disk_dev"
    printf '  "interval_sec": %s,\n' "$INTERVAL_SEC"
    printf '  "started_at_ms": %s,\n' "$started"
    if [[ -n "$stopped" ]]; then
      printf '  "stopped_at_ms": %s,\n' "$stopped"
    else
      printf '  "stopped_at_ms": null,\n'
    fi
    printf '  "bytes_before": %s,\n' "$before_json"
    if [[ -n "$after_json" ]]; then
      printf '  "bytes_after": %s,\n' "$after_json"
    else
      printf '  "bytes_after": null,\n'
    fi
    if [[ -n "$read_bytes" ]]; then
      printf '  "disk_read_bytes_total": %s,\n' "$read_bytes"
    else
      printf '  "disk_read_bytes_total": null,\n'
    fi
    if [[ -n "$write_bytes" ]]; then
      printf '  "disk_write_bytes_total": %s\n' "$write_bytes"
    else
      printf '  "disk_write_bytes_total": null\n'
    fi
    printf '}\n'
  } >"$SUMMARY_FILE"
}

do_run_loop() {
  local disk_dev="${DISK_DEV:-sda}"
  local prev_total prev_idle prev_rd prev_wr prev_ms prev_ts
  read -r prev_total prev_idle < <(read_cpu_total_idle)
  read -r prev_rd prev_wr prev_ms < <(read_diskstats "$disk_dev")
  prev_rd=${prev_rd:-0}; prev_wr=${prev_wr:-0}; prev_ms=${prev_ms:-0}
  prev_ts=$(now_ms)

  echo "epoch_ms,cpu_util,mem_used_bytes,mem_used_pct,disk_read_bps,disk_write_bps,disk_util" >"$CSV_FILE"

  while true; do
    sleep "$INTERVAL_SEC" || true
    local total idle used_b used_pct rd wr ms ts
    read -r total idle < <(read_cpu_total_idle)
    read -r used_b used_pct < <(read_mem)
    read -r rd wr ms < <(read_diskstats "$disk_dev")
    rd=${rd:-0}; wr=${wr:-0}; ms=${ms:-0}
    ts=$(now_ms)

    local dt_cpu=$((total - prev_total))
    local di_cpu=$((idle - prev_idle))
    local cpu_util="0.00"
    if [[ $dt_cpu -gt 0 ]]; then
      cpu_util=$(awk -v t="$dt_cpu" -v i="$di_cpu" 'BEGIN{printf "%.2f", 100.0*(t-i)/t}')
    fi

    local elapsed_ms=$((ts - prev_ts))
    [[ $elapsed_ms -lt 1 ]] && elapsed_ms=1
    local elapsed_s
    elapsed_s=$(awk -v m="$elapsed_ms" 'BEGIN{printf "%.6f", m/1000.0}')
    local read_bps write_bps disk_util
    read_bps=$(awk -v a="$rd" -v b="$prev_rd" -v s="$elapsed_s" 'BEGIN{printf "%.0f", (a-b)*512/s}')
    write_bps=$(awk -v a="$wr" -v b="$prev_wr" -v s="$elapsed_s" 'BEGIN{printf "%.0f", (a-b)*512/s}')
    disk_util=$(awk -v a="$ms" -v b="$prev_ms" -v s="$elapsed_s" 'BEGIN{
      u=100.0*(a-b)/(s*1000.0); if(u<0)u=0; if(u>100)u=100; printf "%.2f", u
    }')

    echo "${ts},${cpu_util},${used_b},${used_pct},${read_bps},${write_bps},${disk_util}" >>"$CSV_FILE"

    prev_total=$total; prev_idle=$idle
    prev_rd=$rd; prev_wr=$wr; prev_ms=$ms
    prev_ts=$ts
  done
}

do_start() {
  if [[ -f "$PID_FILE" ]]; then
    local old
    old=$(cat "$PID_FILE" 2>/dev/null || true)
    if [[ -n "$old" ]] && kill -0 "$old" 2>/dev/null; then
      echo "already running pid=$old"
      exit 0
    fi
  fi

  local first_path=""
  if [[ -n "$DATA_PATHS" ]]; then
    first_path=$(echo "$DATA_PATHS" | cut -d, -f1)
    first_path="${first_path#"${first_path%%[![:space:]]*}"}"
    first_path="${first_path%"${first_path##*[![:space:]]}"}"
  fi
  local disk_dev
  disk_dev=$(resolve_disk_dev "$first_path")
  disk_dev=${disk_dev:-sda}

  local before
  before=$(du_paths_json "$DATA_PATHS")
  local started
  started=$(now_ms)
  write_summary_partial "$before" "" "$disk_dev" "$started" ""

  {
    echo "DATA_PATHS=$DATA_PATHS"
    echo "INTERVAL_SEC=$INTERVAL_SEC"
    echo "EXPERIMENT_ID=$EXPERIMENT_ID"
    echo "DISK_DEV=$disk_dev"
    echo "STARTED_AT_MS=$started"
    # store before JSON in a sidecar file (may contain quotes)
    echo "$before" >"$OUT_DIR/bytes_before.json"
  } >"$ENV_FILE"

  nohup "$SELF" run-loop --out "$OUT_DIR" --interval "$INTERVAL_SEC" --disk "$disk_dev" \
    >>"$LOG_FILE" 2>&1 &
  echo $! >"$PID_FILE"
  echo "started pid=$(cat "$PID_FILE") out=$OUT_DIR disk=$disk_dev"
}

do_stop() {
  if [[ -f "$ENV_FILE" ]]; then
    # shellcheck disable=SC1090
    source "$ENV_FILE"
  fi
  DATA_PATHS="${DATA_PATHS:-}"
  EXPERIMENT_ID="${EXPERIMENT_ID:-}"
  DISK_DEV="${DISK_DEV:-unknown}"
  STARTED_AT_MS="${STARTED_AT_MS:-0}"
  INTERVAL_SEC="${INTERVAL_SEC:-10}"
  local before='{"_total":0}'
  if [[ -f "$OUT_DIR/bytes_before.json" ]]; then
    before=$(cat "$OUT_DIR/bytes_before.json")
  fi

  if [[ -f "$PID_FILE" ]]; then
    local pid
    pid=$(cat "$PID_FILE" 2>/dev/null || true)
    if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
      kill "$pid" 2>/dev/null || true
      for _ in 1 2 3 4 5 6 7 8 9 10; do
        kill -0 "$pid" 2>/dev/null || break
        sleep 0.2
      done
      kill -9 "$pid" 2>/dev/null || true
    fi
    rm -f "$PID_FILE"
  fi

  local after
  after=$(du_paths_json "$DATA_PATHS")
  local stopped
  stopped=$(now_ms)
  # Integrate disk read/write bytes from metrics.csv (bps × Δt).
  local write_bytes=0 read_bytes=0
  if [[ -f "$CSV_FILE" ]]; then
    read -r read_bytes write_bytes < <(awk -F, '
      NR==1 { next }
      {
        ts=$1+0; rb=$5+0; wb=$6+0
        if (prev_ts>0) {
          dt=(ts-prev_ts)/1000.0
          if (dt>0) { r+=rb*dt; w+=wb*dt }
        }
        prev_ts=ts
      }
      END { printf "%.0f %.0f\n", r+0, w+0 }
    ' "$CSV_FILE")
  fi
  write_summary_partial "$before" "$after" "$DISK_DEV" "$STARTED_AT_MS" "$stopped" \
    "$read_bytes" "$write_bytes"
  echo "stopped out=$OUT_DIR write_bytes=${write_bytes} read_bytes=${read_bytes}"
}

do_status() {
  if [[ -f "$PID_FILE" ]] && kill -0 "$(cat "$PID_FILE")" 2>/dev/null; then
    echo "running pid=$(cat "$PID_FILE")"
    exit 0
  fi
  echo "stopped"
  exit 1
}

case "$CMD" in
  start) do_start ;;
  stop) do_stop ;;
  status) do_status ;;
  run-loop) do_run_loop ;;
  *)
    echo "usage: $0 start|stop|status --out DIR [--interval SEC] [--paths P1,P2] [--experiment-id ID]" >&2
    exit 2
    ;;
esac
