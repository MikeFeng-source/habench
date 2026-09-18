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

show_one() {
  local db="$1"
  local leaf
  leaf="$(hab_cgroup_leaf_path "$db")"
  echo "=== $db ==="
  if [[ ! -d "$leaf" ]]; then
    echo "  cgroup: (not created)"
    return 0
  fi
  echo "  path: $leaf"
  [[ -r "$leaf/cpu.max" ]] && echo "  cpu.max: $(cat "$leaf/cpu.max")"
  [[ -r "$leaf/memory.max" ]] && echo "  memory.max: $(cat "$leaf/memory.max")"
  [[ -r "$leaf/memory.current" ]] && echo "  memory.current: $(cat "$leaf/memory.current")"
  if [[ -r "$leaf/cpu.stat" ]]; then
    local usage
    usage="$(awk '/usage_usec/ {print $2}' "$leaf/cpu.stat" 2>/dev/null || true)"
    [[ -n "$usage" ]] && echo "  cpu.stat usage_usec: $usage"
  fi
  if [[ -r "$leaf/cgroup.procs" ]]; then
    local n
    n="$(wc -l <"$leaf/cgroup.procs" | tr -d ' ')"
    echo "  procs: $n"
    head -5 "$leaf/cgroup.procs" | sed 's/^/    /'
  fi
}

if [[ $# -ge 1 ]]; then
  show_one "$1"
  exit 0
fi

while IFS= read -r db; do
  [[ -n "$db" ]] || continue
  show_one "$db"
done < <(list_dbs)
