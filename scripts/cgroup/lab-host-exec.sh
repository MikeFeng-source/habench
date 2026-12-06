#!/usr/bin/env bash
# Detect lab node self + run commands locally or via SSH (port 2233).
# Source from install-to-lab.sh / run-a-matrix-all.sh — not executed directly.
set -euo pipefail

: "${SSH_USER:=root}"
: "${SSH_PORT:=2233}"

is_local_lab_host() {
  local target="$1" ip hn
  [[ -z "${target}" ]] && return 1
  if [[ "${target}" == "127.0.0.1" || "${target}" == "localhost" ]]; then
    return 0
  fi
  hn="$(hostname -s 2>/dev/null || true)"
  [[ -n "${hn}" && "${target}" == "${hn}" ]] && return 0
  hn="$(hostname -f 2>/dev/null || true)"
  [[ -n "${hn}" && "${target}" == "${hn}" ]] && return 0
  if command -v hostname >/dev/null 2>&1; then
    for ip in $(hostname -I 2>/dev/null); do
      [[ -n "${ip}" && "${ip}" == "${target}" ]] && return 0
    done
  fi
  return 1
}

lab_ssh() {
  local host="$1"
  shift
  local ident=()
  if [[ -n "${HAB_SSH_IDENTITY:-}" && -f "${HAB_SSH_IDENTITY}" ]]; then
    ident=(-i "${HAB_SSH_IDENTITY}" -o IdentitiesOnly=yes)
  fi
  ssh -p "${SSH_PORT}" "${ident[@]}" -o BatchMode=yes -o ConnectTimeout=15 -o StrictHostKeyChecking=accept-new \
    "${SSH_USER}@${host}" "$@"
}

# Run a remote shell script string on host (local bash -c when this machine).
lab_exec_sh() {
  local host="$1" script="$2"
  if is_local_lab_host "${host}"; then
    bash -c "${script}"
  else
    lab_ssh "${host}" "${script}"
  fi
}

lab_exec_sh_capture() {
  local host="$1" script="$2"
  if is_local_lab_host "${host}"; then
    bash -c "${script}"
  else
    lab_ssh "${host}" "${script}"
  fi
}
