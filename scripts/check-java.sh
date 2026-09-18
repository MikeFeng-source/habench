#!/usr/bin/env bash
# Require Java 11+ for habench (bytecode 55). Auto-pick a suitable JVM when
# the default `java` on PATH is too old (common on lab nodes with Java 8).
#
# Usage:
#   ./scripts/check-java.sh              # exit 0 if Java 11+ found
#   ./scripts/check-java.sh --print      # print selected java binary
#   source ./scripts/check-java.sh && hab_require_java 11
set -euo pipefail

_hab_java_major() {
  local jav="$1" line ver
  line="$("$jav" -version 2>&1 | head -1)"
  # java version "1.8.0_412"  → 8
  if [[ "${line}" =~ version\ \"1\.([0-9]+) ]]; then
    ver="${BASH_REMATCH[1]}"
  # openjdk version "25.0.3" / "11.0.28" → 25 / 11
  elif [[ "${line}" =~ version\ \"([0-9]+) ]]; then
    ver="${BASH_REMATCH[1]}"
  else
    return 1
  fi
  [[ -n "${ver}" && "${ver}" =~ ^[0-9]+$ ]] || return 1
  printf '%s' "${ver}"
}

_hab_java_candidates() {
  local j home
  if [[ -n "${HAB_JAVA:-}" ]]; then printf '%s\n' "${HAB_JAVA}"; fi
  if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/java" ]]; then
    printf '%s\n' "${JAVA_HOME}/bin/java"
  fi
  if command -v java >/dev/null 2>&1; then command -v java; fi
  for home in \
    /usr/lib/jvm/java-25-openjdk-amd64 \
    /usr/lib/jvm/java-25-openjdk \
    /usr/lib/jvm/java-21-openjdk-amd64 \
    /usr/lib/jvm/java-21-openjdk \
    /usr/lib/jvm/java-17-openjdk-amd64 \
    /usr/lib/jvm/java-17-openjdk \
    /usr/lib/jvm/java-11-openjdk-amd64 \
    /usr/lib/jvm/java-11-openjdk; do
    [[ -x "${home}/bin/java" ]] && printf '%s\n' "${home}/bin/java"
  done
  if command -v update-alternatives >/dev/null 2>&1; then
    while IFS= read -r j; do
      [[ -n "${j}" && -x "${j}" ]] && printf '%s\n' "${j}"
    done < <(update-alternatives --list java 2>/dev/null || true)
  fi
}

hab_pick_java() {
  local min="${1:-11}" jav major seen=""
  while IFS= read -r jav; do
    [[ -n "${jav}" && -x "${jav}" ]] || continue
    [[ " ${seen} " == *" ${jav} "* ]] && continue
    seen+=" ${jav}"
    major="$(_hab_java_major "${jav}")" || continue
    if [[ "${major}" -ge "${min}" ]]; then
      printf '%s' "${jav}"
      return 0
    fi
  done < <(_hab_java_candidates | awk '!seen[$0]++')
  return 1
}

hab_require_java() {
  local min="${1:-11}" jav major default_major=""
  if ! jav="$(hab_pick_java "${min}")"; then
    echo "ERROR: Java ${min}+ required (habench is bytecode 55 / Java 11)." >&2
    if command -v java >/dev/null 2>&1; then
      default_major="$(_hab_java_major "$(command -v java)" 2>/dev/null || true)"
      default_major="${default_major:-unknown}"
      echo "  default java is version ${default_major:-unknown}" >&2
      java -version >&2 2>&1 || true
    else
      echo "  no java on PATH" >&2
    fi
    echo "  fix (Debian/Ubuntu lab node):" >&2
    echo "    apt-get update && apt-get install -y openjdk-11-jdk-headless" >&2
    echo "  or set: export JAVA_HOME=/usr/lib/jvm/java-11-openjdk-amd64" >&2
    echo "  or rsync target/ from a machine that ran: mvn -DskipTests package" >&2
    return 1
  fi
  major="$(_hab_java_major "${jav}")"
  export HAB_JAVA="${jav}"
  export JAVA_HOME="$(cd "$(dirname "${jav}")/.." && pwd)"
  export PATH="${JAVA_HOME}/bin:${PATH}"
  if [[ "${HAB_JAVA_QUIET:-0}" != "1" ]]; then
    echo "Using Java ${major}: ${jav}" >&2
  fi
  return 0
}

if [[ "${BASH_SOURCE[0]}" != "${0}" ]]; then
  return 0 2>/dev/null || exit 0
fi

PRINT=0
MIN=11
while [[ $# -gt 0 ]]; do
  case "$1" in
    --print) PRINT=1; shift ;;
    --require) MIN="${2:-11}"; shift 2 ;;
    -h|--help)
      sed -n '3,9p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *) echo "unknown arg: $1" >&2; exit 2 ;;
  esac
done

hab_require_java "${MIN}"
if [[ "${PRINT}" -eq 1 ]]; then
  printf '%s\n' "${HAB_JAVA}"
fi
