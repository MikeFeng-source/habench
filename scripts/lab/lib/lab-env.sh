#!/usr/bin/env bash
# Load local lab secrets (never committed). Safe to source from any lab script.
#
# Search order:
#   1) $LAB_ENV_FILE
#   2) <repo>/config/lab.env
#   3) <repo>/.env.lab
#   4) $HOME/.config/habench/lab.env
#
# Exports normalized aliases: HAB_OB_PASSWORD/OB_PASS, HAB_INFLUX_TOKEN/INFLUX_TOKEN.

hab_lab_env_root() {
  if [[ -n "${HAB_FLOW_ROOT:-}" ]]; then
    printf '%s\n' "${HAB_FLOW_ROOT}"
    return 0
  fi
  local here
  here="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
  printf '%s\n' "${here}"
}

hab_load_lab_env() {
  local root candidate loaded=0
  root="$(hab_lab_env_root)"
  for candidate in \
    "${LAB_ENV_FILE:-}" \
    "${root}/config/lab.env" \
    "${root}/.env.lab" \
    "${HOME}/.config/habench/lab.env"; do
    [[ -n "${candidate}" && -f "${candidate}" ]] || continue
    set -a
    # shellcheck disable=SC1090
    # shellcheck source=/dev/null
    source "${candidate}"
    set +a
    loaded=1
    break
  done

  # Prefer HAB_* names; keep short aliases used by older scripts.
  if [[ -n "${HAB_OB_PASSWORD:-}" && -z "${OB_PASS:-}" ]]; then
    export OB_PASS="${HAB_OB_PASSWORD}"
  elif [[ -n "${OB_PASS:-}" && -z "${HAB_OB_PASSWORD:-}" ]]; then
    export HAB_OB_PASSWORD="${OB_PASS}"
  fi
  if [[ -n "${HAB_INFLUX_TOKEN:-}" && -z "${INFLUX_TOKEN:-}" ]]; then
    export INFLUX_TOKEN="${HAB_INFLUX_TOKEN}"
  elif [[ -n "${INFLUX_TOKEN:-}" && -z "${HAB_INFLUX_TOKEN:-}" ]]; then
    export HAB_INFLUX_TOKEN="${INFLUX_TOKEN}"
  fi

  if [[ "${HAB_LAB_ENV_VERBOSE:-0}" == "1" ]]; then
    if [[ "${loaded}" -eq 1 ]]; then
      echo "lab-env: loaded local secrets file" >&2
    else
      echo "lab-env: no config/lab.env (using process env only)" >&2
    fi
  fi
}

# Require OceanBase password for SQL checks that need it.
hab_require_ob_password() {
  hab_load_lab_env
  if [[ -z "${HAB_OB_PASSWORD:-${OB_PASS:-}}" ]]; then
    echo "ERROR: HAB_OB_PASSWORD / OB_PASS unset. Copy config/lab.env.example → config/lab.env" >&2
    return 2
  fi
  export OB_PASS="${OB_PASS:-${HAB_OB_PASSWORD}}"
  export HAB_OB_PASSWORD="${HAB_OB_PASSWORD:-${OB_PASS}}"
}
