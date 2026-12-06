#!/usr/bin/env bash
# Matrix A1–A6 one-click formal batch with per-suite cgroup limits.
#
# Applies OS-level CPU/memory caps on lab DB nodes before each suite, then runs
# scripts/lab/run-a-suite.sh (stress, reports + compare).
#
# Cgroup profiles (per DB, per node):
#   A1          → small-4c16g   (4C + 16GiB)
#   A2/A3/A5/A6 → medium-8c32g  (8C + 32GiB)
#   A4          → large-16c64g  (16C + 64GiB)
#
# Usage:
#   ./scripts/lab/run-a-matrix-all.sh                         # A1→A6 serial
#   ./scripts/lab/run-a-matrix-all.sh --install-cgroup --dry-run   # preview install only
#   ./scripts/lab/run-a-matrix-all.sh --install-only               # install + setup, then exit
#   ./scripts/lab/run-a-matrix-all.sh --suite a2              # single suite
#   ./scripts/lab/run-a-matrix-all.sh --from a3               # resume from A3 (inclusive)
#   ./scripts/lab/run-a-matrix-all.sh --dry-run
#   ./scripts/lab/run-a-matrix-all.sh --apply-cgroup --suite a1   # apply limits only (no benchmark)
#   ./scripts/lab/run-a-matrix-all.sh --verify-cgroup --suite a1  # check limits match A1 profile
#   ./scripts/lab/run-a-matrix-all.sh --no-cgroup             # skip cgroup (not formal)
#   ./scripts/lab/run-a-matrix-all.sh --no-isolate            # leave other databases running
#   ./scripts/lab/run-a-matrix-all.sh --suite a2 --formal     # lock+preflight+gates+cgroup rollback
#
# Pass-through to run-a-suite.sh: --no-ui --fail-fast --compare-only
#   --preflight --require-report-gate --require-complete
#   --formal = --preflight --require-report-gate --require-complete + lab lock + cgroup rollback
#
# IMPORTANT: run in a system terminal / SSH session — Cursor agent sandbox cannot
# reach 10.110.105.x or apply remote cgroup.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
RUN_SUITE="${ROOT}/scripts/lab/run-a-suite.sh"
INSTALL_CG="${ROOT}/scripts/cgroup/install-to-lab.sh"
# shellcheck source=lib/lab-env.sh
. "${ROOT}/scripts/lab/lib/lab-env.sh"
hab_load_lab_env
# shellcheck source=lib/bench-flow-common.sh
. "${ROOT}/scripts/lab/lib/bench-flow-common.sh"
export HAB_FLOW_ROOT="${ROOT}"
# shellcheck source=cgroup/lab-host-exec.sh
. "${ROOT}/scripts/cgroup/lab-host-exec.sh"
# shellcheck source=cgroup/_common.sh
. "${ROOT}/scripts/cgroup/_common.sh"
SSH_USER="${HAB_SSH_USER:-root}"
SSH_PORT="${HAB_SSH_PORT:-2233}"
export HAB_SSH_PORT="${SSH_PORT}"
REMOTE_CG="${HAB_CGROUP_REMOTE_DIR:-/data/fyx/habench/cgroup}"
HOSTS=(10.110.105.75 10.110.105.76 10.110.105.77)

SUITE="${SUITE:-all}"
FROM_SUITE=""
DRY_RUN=0
NO_CGROUP=0
INSTALL_CGROUP=0
INSTALL_ONLY=0
VERIFY_CGROUP=0
APPLY_CGROUP=0
FAIL_FAST=0
DO_LOCK=0
DO_ROLLBACK=0
FORMAL=0
SUITE_EXTRA=()

ALL_SUITES=(a1 a2 a3 a4 a5 a6)

usage() {
  sed -n '2,30p' "$0" | sed 's/^# \{0,1\}//'
  exit 0
}

while [[ $# -gt 0 ]]; do
  case "$1" in
    -h|--help) usage ;;
    --suite)
      SUITE="${2:-}"
      [[ -n "${SUITE}" ]] || { echo "ERROR: --suite needs name" >&2; exit 2; }
      shift 2
      ;;
    --from)
      FROM_SUITE="${2:-}"
      [[ -n "${FROM_SUITE}" ]] || { echo "ERROR: --from needs a1|a2|a3|a4|a5|a6" >&2; exit 2; }
      shift 2
      ;;
    --dry-run) DRY_RUN=1; SUITE_EXTRA+=(--dry-run); shift ;;
    --no-ui) SUITE_EXTRA+=(--no-ui); shift ;;
    --fail-fast) FAIL_FAST=1; SUITE_EXTRA+=(--fail-fast); shift ;;
    --compare-only) SUITE_EXTRA+=(--compare-only); shift ;;
    --preflight) SUITE_EXTRA+=(--preflight); shift ;;
    --require-report-gate) SUITE_EXTRA+=(--require-report-gate); shift ;;
    --require-complete) SUITE_EXTRA+=(--require-complete); shift ;;
    --formal)
      FORMAL=1
      DO_LOCK=1
      DO_ROLLBACK=1
      SUITE_EXTRA+=(--preflight --require-report-gate --require-complete)
      # Bind Java auto-report soft-fail off for formal matrix (R3).
      export HABENCH_REPORT_FAIL_ON_ERROR="${HABENCH_REPORT_FAIL_ON_ERROR:-1}"
      shift
      ;;
    --lab-lock) DO_LOCK=1; shift ;;
    --cgroup-rollback) DO_ROLLBACK=1; shift ;;
    --no-cgroup) NO_CGROUP=1; shift ;;
    --no-isolate) SUITE_EXTRA+=(--no-isolate); shift ;;
    --install-cgroup) INSTALL_CGROUP=1; shift ;;
    --install-only) INSTALL_CGROUP=1; INSTALL_ONLY=1; shift ;;
    --apply-cgroup) APPLY_CGROUP=1; shift ;;
    --verify-cgroup) VERIFY_CGROUP=1; shift ;;
    *)
      echo "Unknown arg: $1" >&2
      exit 2
      ;;
  esac
done

stamp() { date '+%Y-%m-%d %H:%M:%S %z'; }
log() { printf '[%s] %s\n' "$(stamp)" "$*"; }

suite_profile() {
  hab_suite_cgroup_profile "$1"
}

# Rollback OS caps to unlimited after a suite (flow step 9).
rollback_cgroup_suite() {
  local suite="$1" dbs=() db host
  mapfile -t dbs < <(suite_dbs "${suite}")
  log "cgroup rollback suite=${suite} profile=unlimited dbs=${dbs[*]}"
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would rollback cgroup to unlimited"
    return 0
  fi
  for host in "${HOSTS[@]}"; do
    local remote_cmd="CG='${REMOTE_CG}';"
    for db in "${dbs[@]}"; do
      remote_cmd+=" bash \"\${CG}/db-reattach.sh\" '${db}' --profile unlimited || echo WARN: rollback ${db} failed;"
    done
    lab_exec_sh "${host}" "${remote_cmd}" || log "WARN: cgroup rollback ssh issues on ${host}"
  done
}

suite_dbs() {
  case "$1" in
    a1) printf '%s\n' postgresql mysql ;;
    a2|a4|a5|a6) printf '%s\n' postgresql mysql tidb kaiwudb oceanbase cockroachdb yugabyte ;;
    a3) printf '%s\n' postgresql mysql tidb ;;
    *)
      echo "ERROR: unknown suite '$1'" >&2
      return 2
      ;;
  esac
}

resolve_suites() {
  local out=() s start=0
  case "${SUITE}" in
    all) out=("${ALL_SUITES[@]}") ;;
    a1|a2|a3|a4|a5|a6) out=("${SUITE}") ;;
    *)
      echo "ERROR: unknown suite '${SUITE}' (a1|a2|a3|a4|a5|a6|all)" >&2
      exit 2
      ;;
  esac
  if [[ -n "${FROM_SUITE}" ]]; then
    case "${FROM_SUITE}" in
      a1|a2|a3|a4|a5|a6) ;;
      *)
        echo "ERROR: unknown --from '${FROM_SUITE}'" >&2
        exit 2
        ;;
    esac
    out=()
    for s in "${ALL_SUITES[@]}"; do
      [[ "${start}" -eq 1 || "${s}" == "${FROM_SUITE}" ]] && start=1 && out+=("${s}")
    done
    [[ "${#out[@]}" -gt 0 ]] || { echo "ERROR: --from ${FROM_SUITE} matched no suites" >&2; exit 2; }
  fi
  printf '%s\n' "${out[@]}"
}

# When verifying/applying cgroup for suite=all, operate on one suite at a time.
cgroup_target_suite() {
  local suites=()
  mapfile -t suites < <(resolve_suites)
  if [[ "${SUITE}" == "all" && ( "${VERIFY_CGROUP}" -eq 1 || "${APPLY_CGROUP}" -eq 1 ) ]]; then
    log "NOTE: --suite all with cgroup op → using first suite '${suites[0]}' (use --suite aN for others)"
  fi
  printf '%s\n' "${suites[0]}"
}

profile_limits() {
  local profile="$1" db="${2:-postgresql}"
  python3 "${ROOT}/scripts/cgroup/resolve_profile.py" --db "${db}" --profile "${profile}"
}

remote_db_cgroup_state() {
  local host="$1" db="$2"
  local script="leaf='/sys/fs/cgroup/habench/${db}'; \
    if [[ ! -d \"\${leaf}\" ]]; then echo MISSING; exit 0; fi; \
    echo cpu.max=\$(cat \"\${leaf}/cpu.max\" 2>/dev/null || echo '?'); \
    echo memory.max=\$(cat \"\${leaf}/memory.max\" 2>/dev/null || echo '?'); \
    echo procs=\$(wc -l < \"\${leaf}/cgroup.procs\" 2>/dev/null || echo 0)"
  lab_exec_sh "${host}" "${script}"
}

ssh_host() {
  lab_ssh "$@"
}

ssh_check() {
  local host="$1"
  local out rc=0
  if is_local_lab_host "${host}"; then
    if [[ -x "${REMOTE_CG}/db-reattach.sh" ]]; then
      return 0
    fi
    echo "missing ${REMOTE_CG}/db-reattach.sh on local host"
    return 1
  fi
  out="$(ssh -p "${SSH_PORT}" -o BatchMode=yes -o ConnectTimeout=15 -o StrictHostKeyChecking=accept-new \
    "${SSH_USER}@${host}" "test -x '${REMOTE_CG}/db-reattach.sh'" 2>&1)" || rc=$?
  printf '%s\n' "${out}"
  return "${rc}"
}

preflight_ssh_hint() {
  local host="$1" out="$2"
  if grep -qE 'REMOTE HOST IDENTIFICATION HAS CHANGED|Host key verification failed' <<<"${out}"; then
    log "  fix: ssh-keygen -f \"\${HOME}/.ssh/known_hosts\" -R '[${host}]:${SSH_PORT}'"
    log "  then: ssh -p ${SSH_PORT} ${SSH_USER}@${host} true"
  elif grep -qE 'Permission denied' <<<"${out}"; then
    log "  fix: ssh-copy-id -p ${SSH_PORT} ${SSH_USER}@${host}   # or set HAB_SSH_USER / key"
  elif grep -qE 'Connection refused|Connection timed out|No route' <<<"${out}"; then
    log "  fix: check ${host}:${SSH_PORT} reachable from this host"
  fi
}

preflight_ssh() {
  local host fails=0 out rc
  for host in "${HOSTS[@]}"; do
    out="$(ssh_check "${host}")" || rc=$?
    rc=${rc:-0}
    if [[ "${rc}" -eq 0 ]]; then
      if is_local_lab_host "${host}"; then
        log "SSH OK ${host} (local, ${REMOTE_CG})"
      else
        log "SSH OK ${host} (${REMOTE_CG})"
      fi
    else
      log "ERROR: cannot SSH to ${host}:${SSH_PORT} (${SSH_USER})"
      sed 's/^/  /' <<<"${out}" || true
      preflight_ssh_hint "${host}" "${out}"
      if grep -q 'db-reattach.sh' <<<"${out}"; then
        log "  (remote missing ${REMOTE_CG} — run: $0 --install-cgroup)"
      elif ! grep -qE 'REMOTE HOST|Permission denied|Connection' <<<"${out}"; then
        log "  (remote missing ${REMOTE_CG}/db-reattach.sh — run: $0 --install-cgroup)"
      fi
      fails=$((fails + 1))
    fi
  done
  if [[ "${fails}" -gt 0 ]]; then
    log "preflight: ${fails} host(s) unreachable; matrix needs SSH to 75/76/77 for cgroup"
    log "  skip cgroup (informal): $0 --no-cgroup"
    exit 1
  fi
}

install_cgroup_lab() {
  log "install cgroup scripts → lab nodes (${REMOTE_CG})"
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would run ${INSTALL_CG}"
    return 0
  fi
  bash "${INSTALL_CG}" --ssh-port "${SSH_PORT}" --ssh-user "${SSH_USER}"
  local host
  for host in "${HOSTS[@]}"; do
    log "setup-cgroup2 on ${host}"
    if is_local_lab_host "${host}"; then
      bash "${REMOTE_CG}/setup-cgroup2.sh"
    else
      lab_ssh "${host}" "bash '${REMOTE_CG}/setup-cgroup2.sh'"
    fi
  done
  if [[ "${INSTALL_ONLY}" -eq 1 ]]; then
    log "install-only complete (${REMOTE_CG} on ${#HOSTS[@]} hosts)"
    log "next: $0 --apply-cgroup --suite a1 && $0 --verify-cgroup --suite a1"
    return 0
  fi
}

apply_cgroup_suite() {
  local suite="$1" profile dbs=() db host
  profile="$(suite_profile "${suite}")"
  mapfile -t dbs < <(suite_dbs "${suite}")

  log "cgroup suite=${suite} profile=${profile} dbs=${dbs[*]}"

  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: would apply ${profile} on ${#HOSTS[@]} hosts for: ${dbs[*]}"
    return 0
  fi

  for host in "${HOSTS[@]}"; do
    log "cgroup apply host=${host} profile=${profile}"
    local remote_cmd="export HAB_CGROUP_PROFILE='${profile}'; CG='${REMOTE_CG}';"
    for db in "${dbs[@]}"; do
      remote_cmd+=" bash \"\${CG}/db-reattach.sh\" '${db}' --profile \"\${HAB_CGROUP_PROFILE}\" || echo WARN: reattach ${db} failed;"
    done
    lab_exec_sh "${host}" "${remote_cmd}"
  done
}

verify_cgroup_suite() {
  local suite="$1" profile dbs=() db host
  local fails=0 expected_cpu expected_mem state cpu mem procs
  profile="$(suite_profile "${suite}")"
  mapfile -t dbs < <(suite_dbs "${suite}")

  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN: skip cgroup verify for suite=${suite} profile=${profile}"
    return 0
  fi

  eval "$(profile_limits "${profile}" "${dbs[0]}")"
  expected_cpu="${HAB_CG_CPU_MAX}"
  expected_mem="${HAB_CG_MEMORY_MAX}"

  log "verify suite=${suite} profile=${profile} expect cpu.max=${expected_cpu} memory.max=${expected_mem}"

  for db in "${dbs[@]}"; do
    for host in "${HOSTS[@]}"; do
      state="$(remote_db_cgroup_state "${host}" "${db}")"
      if [[ "${state}" == "MISSING" ]]; then
        log "FAIL ${host} ${db}: cgroup not created (run --apply-cgroup --suite ${suite})"
        fails=$((fails + 1))
        continue
      fi
      cpu="$(printf '%s\n' "${state}" | awk -F= '/^cpu.max=/{print $2}')"
      mem="$(printf '%s\n' "${state}" | awk -F= '/^memory.max=/{print $2}')"
      procs="$(printf '%s\n' "${state}" | awk -F= '/^procs=/{print $2}' | tr -d ' ')"
      if ! hab_cgroup_cpu_max_matches "${cpu}" "${expected_cpu}" || [[ "${mem}" != "${expected_mem}" ]]; then
        log "FAIL ${host} ${db}: cpu.max=${cpu} memory.max=${mem} (want ${expected_cpu} / ${expected_mem})"
        fails=$((fails + 1))
        continue
      fi
      if [[ "${procs:-0}" -eq 0 ]]; then
        log "WARN ${host} ${db}: limits set but no PIDs attached (is ${db} running?)"
      else
        log "OK   ${host} ${db}: cpu.max=${cpu} procs=${procs}"
      fi
    done
  done
  return "${fails}"
}

run_suites() {
  local suites=() s total_fails=0 rc
  mapfile -t suites < <(resolve_suites)

  log "matrix run suites=${suites[*]} cgroup=$([[ "${NO_CGROUP}" -eq 1 ]] && echo off || echo on) dry_run=${DRY_RUN} install_cgroup=${INSTALL_CGROUP}"

  # Deploy/setup remote cgroup tools before preflight when requested.
  if [[ "${INSTALL_CGROUP}" -eq 1 ]]; then
    install_cgroup_lab
    if [[ "${INSTALL_ONLY}" -eq 1 ]]; then
      return 0
    fi
    if [[ "${DRY_RUN}" -eq 1 && "${APPLY_CGROUP}" -eq 0 && "${VERIFY_CGROUP}" -eq 0 ]]; then
      log "DRY-RUN: install preview only (no verify, no benchmark)"
      log "next: $0 --install-only && $0 --apply-cgroup --suite a1"
      return 0
    fi
  fi

  if [[ "${NO_CGROUP}" -ne 1 && "${DRY_RUN}" -ne 1 ]]; then
    preflight_ssh
  fi

  if [[ "${VERIFY_CGROUP}" -eq 1 || "${APPLY_CGROUP}" -eq 1 ]]; then
    local target rc=0
    target="$(cgroup_target_suite)"
    if [[ "${APPLY_CGROUP}" -eq 1 ]]; then
      apply_cgroup_suite "${target}"
    fi
    set +e
    verify_cgroup_suite "${target}"
    rc=$?
    set -e
    if [[ "${rc}" -ne 0 ]]; then
      log "cgroup verify FAILED (${rc} check(s)); fix with: $0 --apply-cgroup --suite ${target}"
      exit 1
    fi
    log "cgroup verify OK for suite=${target}"
    return 0
  fi

  for s in "${suites[@]}"; do
    HAB_CGROUP_PROFILE="$(suite_profile "${s}")"
    export HAB_CGROUP_PROFILE
    if [[ "${NO_CGROUP}" -ne 1 ]]; then
      apply_cgroup_suite "${s}"
      set +e
      verify_cgroup_suite "${s}"
      local vrc=$?
      set -e
      if [[ "${vrc}" -ne 0 && "${FORMAL}" -eq 1 ]]; then
        log "ERROR: cgroup verify failed for ${s} under --formal; refuse suite"
        total_fails=$((total_fails + 1))
        if [[ "${DO_ROLLBACK}" -eq 1 ]]; then
          rollback_cgroup_suite "${s}" || true
        fi
        if [[ "${FAIL_FAST}" -eq 1 || "${FORMAL}" -eq 1 ]]; then
          break
        fi
        continue
      fi
    else
      log "WARN: --no-cgroup: suite ${s} runs without OS resource caps (not formal matrix)"
    fi

    log "======== begin run-a-suite.sh --suite ${s} ========"
    set +e
    bash "${RUN_SUITE}" --suite "${s}" "${SUITE_EXTRA[@]}"
    rc=$?
    set -e
    if [[ "${DO_ROLLBACK}" -eq 1 && "${NO_CGROUP}" -ne 1 ]]; then
      rollback_cgroup_suite "${s}" || true
    fi
    if [[ "${DRY_RUN}" -eq 1 ]]; then
      log "DRY-RUN: suite ${s} preview rc=${rc} (ignored)"
      continue
    fi
    if [[ "${rc}" -ne 0 ]]; then
      total_fails=$((total_fails + rc))
      log "ERROR: suite ${s} finished with failures (rc=${rc})"
      if [[ "${FAIL_FAST}" -eq 1 || "${FORMAL}" -eq 1 ]]; then
        log "fail-fast/formal: stopping matrix"
        break
      fi
    else
      log "suite ${s} OK"
    fi
  done

  log "matrix complete total_fails=${total_fails} formal=${FORMAL}"
  if [[ "${DRY_RUN}" -eq 1 ]]; then
    log "DRY-RUN finished (no real load). Build first: mvn -DskipTests package"
    return 0
  fi
  [[ "${total_fails}" -eq 0 ]] || exit 1
}

mkdir -p "${ROOT}/generated/batch"
MASTER_LOG="${ROOT}/generated/batch/a-matrix-all-$(date +%Y%m%d-%H%M%S).log"
exec > >(tee -a "${MASTER_LOG}") 2>&1
log "master_log=${MASTER_LOG} formal=${FORMAL} lock=${DO_LOCK} rollback=${DO_ROLLBACK}"

if [[ "${DO_LOCK}" -eq 1 && "${DRY_RUN}" -ne 1 && "${VERIFY_CGROUP}" -ne 1 && "${APPLY_CGROUP}" -ne 1 ]]; then
  hab_lab_lock_acquire "run-a-matrix-all:$$:${SUITE}" || exit 1
  trap 'hab_lab_lock_release' EXIT
fi

run_suites
