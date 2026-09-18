#!/usr/bin/env bash
# Shared helpers for HA inject/recover scripts. Sourced by sibling scripts.
#
# Env resolution (first hit wins):
#   1) HAB_NODE_ENV (explicit)
#   2) $here/node.env.<db>  where <db> is inferred from script name
#      (tidb-recover.sh → node.env.tidb, kaiwudb-recover.sh → node.env.kaiwudb)
#   3) $here/node.env       (legacy single-file; avoid for multi-db hosts)

hab_db_from_script() {
  local base="${1:-}"
  base="$(basename "$base")"
  base="${base%-inject.sh}"
  base="${base%-recover.sh}"
  printf '%s' "$base"
}

hab_resolve_node_env() {
  local here="$1"
  local script_base="${2:-}"
  if [[ -n "${HAB_NODE_ENV:-}" ]]; then
    printf '%s' "$HAB_NODE_ENV"
    return 0
  fi
  local db
  db="$(hab_db_from_script "$script_base")"
  if [[ -n "$db" && -f "$here/node.env.$db" ]]; then
    printf '%s' "$here/node.env.$db"
    return 0
  fi
  printf '%s' "$here/node.env"
}

hab_load_node_env() {
  # Caller: hab_load_node_env "$(cd "$(dirname "$0")" && pwd)" "$(basename "$0")"
  local here="${1:-}"
  local script_base="${2:-}"
  if [[ -z "$here" ]]; then
    here="$(cd "$(dirname "${BASH_SOURCE[1]:-${BASH_SOURCE[0]}}")" && pwd)"
  fi
  if [[ -z "$script_base" ]]; then
    script_base="$(basename "${BASH_SOURCE[1]:-${BASH_SOURCE[0]}}")"
  fi
  local script_env
  script_env="$(hab_resolve_node_env "$here" "$script_base")"
  if [[ ! -f "$script_env" ]]; then
    local db
    db="$(hab_db_from_script "$script_base")"
    echo "habenchmark: missing node env at $script_env" >&2
    echo "Expected node.env.${db:-<db>} (or HAB_NODE_ENV / legacy node.env)." >&2
    echo "Install with: python3 scripts/ha-node/install_bundle.py --bundle generated/ha-node-bundle/<db> ..." >&2
    exit 1
  fi
  set -a
  # shellcheck disable=SC1090
  . "$script_env"
  set +a
  # Soft check: warn if HAB_DB disagrees with script family (do not hard-fail legacy files).
  local expect
  expect="$(hab_db_from_script "$script_base")"
  if [[ -n "${HAB_DB:-}" && -n "$expect" && "$HAB_DB" != "$expect" ]]; then
    echo "habenchmark: WARN $script_env has HAB_DB=${HAB_DB} but script expects ${expect}" >&2
  fi
}

hab_require() {
  local missing=0
  local key
  for key in "$@"; do
    if [[ -z "${!key:-}" ]]; then
      echo "habenchmark: node.env missing required $key" >&2
      missing=1
    fi
  done
  if [[ "$missing" -ne 0 ]]; then
    exit 1
  fi
}

hab_port_listening() {
  local port="$1"
  ss -lnt 2>/dev/null | grep -qE ":${port}( |$)"
}
