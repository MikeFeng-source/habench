#!/usr/bin/env bash

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "${SCRIPT_DIR}" || exit 1

REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
if [[ -f "${REPO_ROOT}/scripts/check-java.sh" ]]; then
    # shellcheck source=/dev/null
    . "${REPO_ROOT}/scripts/check-java.sh"
    hab_require_java 11 || exit 1
fi
JAVA_BIN="${HAB_JAVA:-java}"

PORT=8080
BIND="${HABENCH_BIND:-127.0.0.1}"
TOKEN="${HABENCH_UI_TOKEN:-}"
while [ $# -gt 0 ] ; do
    case "$1" in
        --port)
            PORT="$2"
            shift 2
            ;;
        --bind)
            BIND="$2"
            shift 2
            ;;
        --token)
            TOKEN="$2"
            shift 2
            ;;
        *)
            echo "usage: $(basename $0) [--port PORT] [--bind 127.0.0.1|0.0.0.0] [--token SECRET]" >&2
            exit 2
            ;;
    esac
done

setCP() {
    # Do not prepend ./ — stray .class files under target/run break inner classes.
    export myCP="../habench.jar:../lib/*"
}

setCP || exit 1

JAR="../habench.jar"
if [ ! -f "${JAR}" ] ; then
    echo "ERROR: missing ${JAR} — run './scripts/build.sh' or 'mvn package' from project root first" >&2
    exit 1
fi

JAR_MTIME="$(date -r "${JAR}" '+%Y-%m-%d %H:%M:%S' 2>/dev/null || stat -c '%y' "${JAR}" 2>/dev/null | cut -d. -f1)"
echo "Using ${JAR} (${JAR_MTIME})"
echo "Bind=${BIND} port=${PORT} token=$([ -n "${TOKEN}" ] && echo set || echo none)"
echo "Default bind is loopback-only. Non-loopback bind requires --token."
echo "Realtime metrics: keep this process up, then ./runExperiment.sh <yaml>."
echo "After rebuild you MUST restart this process."

STAMP="${SCRIPT_DIR}/.habench-ui-jar.mtime"
if [ -f "${STAMP}" ]; then
    PREV="$(cat "${STAMP}" 2>/dev/null || true)"
    CUR="$(stat -c '%Y' "${JAR}" 2>/dev/null || date -r "${JAR}" '+%s')"
    if [ -n "${PREV}" ] && [ "${PREV}" != "${CUR}" ]; then
        echo "NOTE: JAR mtime changed since last UI start (${PREV} -> ${CUR}). Starting fresh process with new JAR."
    fi
fi
stat -c '%Y' "${JAR}" 2>/dev/null > "${STAMP}" || date -r "${JAR}" '+%s' > "${STAMP}" || true

for example in props.postgresql.local.example props.cluster.local.example props.postgresql.example ; do
    base="${example%.example}"
    if [ ! -f "${base}" ] && [ -f "${example}" ] ; then
        cp "${example}" "${base}"
        echo "Created ${base} from ${example} — edit if your profiles reference it"
    fi
done

if [ -x "${SCRIPT_DIR}/chaosblade/blade" ]; then
    export CHAOSBLADE_HOME="${SCRIPT_DIR}/chaosblade"
    export PATH="${SCRIPT_DIR}/chaosblade:${PATH}"
fi

EXTRA_ARGS=(--serve --port "${PORT}" --bind "${BIND}")
if [ -n "${TOKEN}" ]; then
    EXTRA_ARGS+=(--token "${TOKEN}")
fi

exec "${JAVA_BIN}" -Dhabench.run.dir="${SCRIPT_DIR}" -cp "$myCP" \
    com.github.habench.Habench "${EXTRA_ARGS[@]}"
