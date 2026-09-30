#!/usr/bin/env bash

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "${SCRIPT_DIR}" || exit 1

export HAB_SSH_PORT="${HAB_SSH_PORT:-2233}"

REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
if [[ -f "${REPO_ROOT}/scripts/check-java.sh" ]]; then
    # shellcheck source=/dev/null
    . "${REPO_ROOT}/scripts/check-java.sh"
    hab_require_java 11 || exit 1
fi
# Prefer OpenJDK 17 when present — Java 25 ProcessBuilder has spawned "exec spawn helper"
# failures for python3/report on some lab hosts.
if [[ -z "${HAB_JAVA_FORCE:-}" ]]; then
  for cand in \
      /usr/lib/jvm/java-17-openjdk-amd64/bin/java \
      /usr/lib/jvm/java-17-openjdk/bin/java \
      /usr/lib/jvm/java-11-openjdk-amd64/bin/java; do
    if [[ -x "${cand}" ]]; then
      export HAB_JAVA="${cand}"
      break
    fi
  done
fi
JAVA_BIN="${HAB_JAVA:-java}"
echo "Using Java: ${JAVA_BIN} ($("${JAVA_BIN}" -version 2>&1 | head -1))"

if [ $# -lt 1 ] ; then
    echo "usage: $(basename $0) EXPERIMENT_YAML" >&2
    echo "  Start ./runUIServer.sh in another terminal for realtime charts (metrics ingest)." >&2
    exit 2
fi

EXPERIMENT="$1"
if [ ! -f "${EXPERIMENT}" ] ; then
    echo "${EXPERIMENT}: no such file" >&2
    exit 1
fi

EXPERIMENT_ABS="$(cd "$(dirname "${EXPERIMENT}")" && pwd)/$(basename "${EXPERIMENT}")"

UI_URL="${HABENCH_UI_URL:-http://127.0.0.1:8080}"
TOKEN="${HABENCH_UI_TOKEN:-}"
# Optional legacy path: run inside UI JVM (HABENCH_EXPERIMENT_IN_UI=1)
IN_UI="${HABENCH_EXPERIMENT_IN_UI:-0}"

setCP() {
    export myCP="../habench.jar:../lib/*"
}

setCP || exit 1

# Fail fast if package is older than YAML fields (e.g. phases.rpoSettleSec).
JAR_FILE="${SCRIPT_DIR}/../habench.jar"
if [ ! -f "${JAR_FILE}" ]; then
    echo "ERROR: missing ${JAR_FILE}; run: mvn -Dskip.ui=true -DskipTests package" >&2
    exit 1
fi
if ! javap -classpath "${JAR_FILE}" com.github.habench.control.experiment.PhaseConfig 2>/dev/null \
    | grep -q 'setRpoSettleSec'; then
    echo "ERROR: ${JAR_FILE} is too old (no PhaseConfig.rpoSettleSec)." >&2
    echo "  Rebuild from repo root, then re-run:" >&2
    echo "    mvn -Dskip.ui=true -DskipTests package" >&2
    echo "    cd target/run && ./runExperiment.sh <yaml>" >&2
    ls -la "${JAR_FILE}" >&2 || true
    exit 1
fi

if [ -x "${SCRIPT_DIR}/chaosblade/blade" ]; then
    export CHAOSBLADE_HOME="${SCRIPT_DIR}/chaosblade"
    export PATH="${SCRIPT_DIR}/chaosblade:${PATH}"
fi

STATUS_JSON="$(curl -sf "${UI_URL}/api/experiments/status" 2>/dev/null || true)"
UI_UP=0
if echo "${STATUS_JSON}" | grep -q '"standalone_ui"[[:space:]]*:[[:space:]]*true' ; then
    UI_UP=1
fi

if [ "${IN_UI}" = "1" ] && [ "${UI_UP}" = "1" ]; then
    REL_FILE="${EXPERIMENT_ABS#"${SCRIPT_DIR}/"}"
    if [ "${REL_FILE}" = "${EXPERIMENT_ABS}" ]; then
        echo "ERROR: with HABENCH_EXPERIMENT_IN_UI=1, YAML must live under ${SCRIPT_DIR}" >&2
        exit 1
    fi
    AUTH_ARGS=()
    if [ -n "${TOKEN}" ]; then
        AUTH_ARGS=(-H "Authorization: Bearer ${TOKEN}")
    fi
    echo "HABENCH_EXPERIMENT_IN_UI=1 — submitting into UI process: ${REL_FILE}"
    RESP="$(curl -sf -X POST "${UI_URL}/api/experiments/start-yaml" \
        -H "Content-Type: application/json" \
        "${AUTH_ARGS[@]}" \
        -d "{\"file\":\"${REL_FILE}\"}" 2>&1)" || {
        echo "Failed to submit experiment to UI at ${UI_URL}" >&2
        exit 1
    }
    echo "${RESP}"
    if echo "${RESP}" | grep -q '"started"[[:space:]]*:[[:space:]]*false\|"error"' ; then
        exit 1
    fi
    echo "Waiting for experiment to finish ..."
    while true ; do
        PHASE="$(curl -sf "${UI_URL}/api/experiments/current" 2>/dev/null \
            | sed -n 's/.*"phase"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' \
            | head -1)"
        if [ "${PHASE}" = "COMPLETED" ]; then echo "Experiment completed."; exit 0; fi
        if [ "${PHASE}" = "FAILED" ]; then echo "Experiment failed." >&2; exit 1; fi
        sleep 3
    done
fi

export HABENCH_UI_URL="${UI_URL}"
if [ -n "${TOKEN}" ]; then
    export HABENCH_UI_TOKEN="${TOKEN}"
fi
# Default ingest on when UI is up; set HABENCH_UI_INGEST=0 to disable.
if [ -z "${HABENCH_UI_INGEST:-}" ]; then
    if [ "${UI_UP}" = "1" ]; then
        export HABENCH_UI_INGEST=1
    else
        export HABENCH_UI_INGEST=0
    fi
fi

if [ "${UI_UP}" = "1" ]; then
    echo "UI at ${UI_URL} — running experiment in standalone JVM with metrics ingest"
else
    echo "No UI at ${UI_URL} — standalone JVM only (no realtime browser metrics)"
    echo "  Tip: start ./runUIServer.sh first, then re-run for live charts via ingest."
fi

# Prefer scripts/ha-report (lab nodes often lack .cursor/skills).
REPORT_SCRIPT="${HABENCH_REPORT_SCRIPT:-}"
if [ -z "${REPORT_SCRIPT}" ]; then
    for candidate in \
        "${SCRIPT_DIR}/../../scripts/ha-report/generate_ha_report.py" \
        "${SCRIPT_DIR}/../../.cursor/skills/habench-ha-report/scripts/generate_ha_report.py"; do
        if [ -f "${candidate}" ]; then
            REPORT_SCRIPT="${candidate}"
            break
        fi
    done
fi
JAVA_REPORT_ARGS=()
if [ -n "${REPORT_SCRIPT}" ] && [ -f "${REPORT_SCRIPT}" ]; then
    JAVA_REPORT_ARGS=(-Dhabench.report.script="${REPORT_SCRIPT}")
fi

# Heap default: raise for large TSBS loads. Note: "Requested array size exceeds VM limit"
# is NOT fixed by -Xmx alone (Java array hard cap ~2GB); UiIngest + SQL fingerprinting
# bound that path. Override with HABENCH_JAVA_OPTS.
DEFAULT_JAVA_OPTS="-Xms512m -Xmx4g"
JAVA_OPTS="${HABENCH_JAVA_OPTS:-${DEFAULT_JAVA_OPTS}}"
# shellcheck disable=SC2206
JAVA_OPTS_ARR=( ${JAVA_OPTS} )

"${JAVA_BIN}" "${JAVA_OPTS_ARR[@]}" -Dhabench.run.dir="${SCRIPT_DIR}" "${JAVA_REPORT_ARGS[@]}" \
    -cp "$myCP" com.github.habench.Habench --experiment "${EXPERIMENT_ABS}"
