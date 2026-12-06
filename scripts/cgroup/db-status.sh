#!/usr/bin/env bash
# Show cgroup limits and current usage for a database on this node.
#
# Usage: db-status.sh [db]
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

list_dbs() {
  python3 - "$(hab_cgroup_config_path)" <<'PY'
import sys
from pathlib import Path
try:
    import yaml
except ImportError:
    sys.exit(0)
raw = yaml.safe_load(Path(sys.argv[1]).read_text(encoding="utf-8")) or {}
for db in sorted((raw.get("db_defaults") or {}).keys()):
    print(db)
PY
}

# cpu.max file → "CORES" or empty when the cap is max / missing.
cpu_quota_cores() {
  local q p
  read -r q p <<<"${1:-}"
  if [[ -z "${q}" || "${q}" == "max" ]]; then
    return 0
  fi
  p="${p:-100000}"
  awk -v q="$q" -v p="$p" 'BEGIN{ if (p+0<=0) exit; printf "%.4g", (q+0)/(p+0) }'
}

# One-second CPU use as a percent of the quota. Empty when unlimited.
sample_cpu_pct() {
  local leaf="$1" cores="$2" u1 u2
  [[ -n "$cores" && -r "$leaf/cpu.stat" ]] || return 0
  u1="$(awk '/^usage_usec /{print $2; exit}' "$leaf/cpu.stat")"
  sleep 1
  u2="$(awk '/^usage_usec /{print $2; exit}' "$leaf/cpu.stat")"
  awk -v a="${u1:-0}" -v b="${u2:-0}" -v q="$cores" 'BEGIN{
    d=b-a; if (d<0) d=0
    if (q+0<=0) exit
    printf "%.1f", 100.0 * (d/1000000.0) / q
  }'
}

show_one() {
  local db="$1" sample="${2:-0}"
  local leaf
  leaf="$(hab_cgroup_leaf_path "$db")"
  echo "=== $db ==="
  local stamp keeper pid
  stamp="$(hab_cgroup_read_stamp_profile "$db" || true)"
  if [[ -n "$stamp" ]]; then
    echo "  stamp: $stamp"
  else
    echo "  stamp: (none)"
  fi
  keeper="$(hab_cgroup_keeper_pidfile "$db" 2>/dev/null || true)"
  if [[ -n "$keeper" && -f "$keeper" ]]; then
    pid="$(tr -d '[:space:]' <"$keeper" 2>/dev/null || true)"
    if [[ -n "$pid" ]] && kill -0 "$pid" 2>/dev/null; then
      echo "  keeper: pid $pid"
    else
      echo "  keeper: stale pidfile"
    fi
  else
    echo "  keeper: down"
  fi
  if [[ ! -d "$leaf" ]]; then
    echo "  cgroup: (not created)"
    return 0
  fi
  echo "  path: $leaf"
  local cpu_line mem_max mem_cur cores cpu_pct
  cpu_line="$(tr -d '\r' <"$leaf/cpu.max" 2>/dev/null || echo max)"
  mem_max="$(tr -d '[:space:]' <"$leaf/memory.max" 2>/dev/null || echo max)"
  mem_cur="$(tr -d '[:space:]' <"$leaf/memory.current" 2>/dev/null || echo 0)"
  cores="$(cpu_quota_cores "$cpu_line")"
  if [[ -n "$cores" ]]; then
    if [[ "$sample" == "1" ]]; then
      cpu_pct="$(sample_cpu_pct "$leaf" "$cores")"
      echo "  cpu: ${cpu_pct:-0}% of ${cores} cores (100% = cpu.max)"
    else
      echo "  cpu quota: ${cores} cores (100% = cpu.max)"
    fi
  else
    echo "  cpu: 不限制"
  fi
  if [[ -n "$mem_max" && "$mem_max" != "max" ]]; then
    awk -v c="$mem_cur" -v m="$mem_max" '
      function hb(n,    i) {
        i=1
        while (n>=1024 && i<5) { n/=1024; i++ }
        return sprintf("%.2f %s", n, u[i])
      }
      BEGIN {
        split("B KiB MiB GiB TiB", u)
        printf "  memory: %s / %s (%.1f%% of memory.max)\n", hb(c+0), hb(m+0), 100.0*(c+0)/(m+0)
      }'
  else
    echo "  memory: 不限制"
  fi
  echo "  cpu.max: ${cpu_line}"
  echo "  memory.max: ${mem_max}"
  echo "  memory.current: ${mem_cur}"
  if [[ -r "$leaf/cgroup.procs" ]]; then
    local n
    n="$(wc -l <"$leaf/cgroup.procs" | tr -d ' ')"
    echo "  procs: $n"
    head -5 "$leaf/cgroup.procs" | sed 's/^/    /'
  fi
}

if [[ $# -ge 1 ]]; then
  show_one "$1" 1
  exit 0
fi

while IFS= read -r db; do
  [[ -n "$db" ]] || continue
  show_one "$db"
done < <(list_dbs)
