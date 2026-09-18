#!/usr/bin/env bash
# Install ChaosBlade next to runUIServer.sh (target/run/chaosblade/blade).
# Java auto-discovery checks this path via habench.run.dir.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
TARGET="${SCRIPT_DIR}/chaosblade"
VERSION="${CHAOSBLADE_VERSION:-1.7.4}"

case "$(uname -s)" in
    Linux)  OS="linux" ;;
    Darwin) OS="darwin" ;;
    *) echo "unsupported OS: $(uname -s)" >&2; exit 1 ;;
esac

case "$(uname -m)" in
    x86_64|amd64) ARCH="amd64" ;;
    aarch64|arm64) ARCH="arm64" ;;
    *) echo "unsupported arch: $(uname -m)" >&2; exit 1 ;;
esac

if [ -x "${TARGET}/blade" ]; then
    echo "chaosblade already installed: ${TARGET}/blade"
    "${TARGET}/blade" version
    exit 0
fi

PKG="chaosblade-${VERSION}-${OS}-${ARCH}.tar.gz"
OSS_BASE="${CHAOSBLADE_OSS_BASE:-https://chaosblade.oss-cn-hangzhou.aliyuncs.com/agent/github}"
URL="${CHAOSBLADE_DOWNLOAD_URL:-${OSS_BASE}/${VERSION}/${PKG}}"
TMP="$(mktemp -d)"

echo "Downloading ${URL}"
if command -v wget >/dev/null 2>&1; then
    wget -q -O "${TMP}/${PKG}" "${URL}"
elif command -v curl >/dev/null 2>&1; then
    curl -fsSL -o "${TMP}/${PKG}" "${URL}"
else
    echo "need wget or curl" >&2
    exit 1
fi

cd "${TMP}"
tar xf "${PKG}"
EXTRACTED="$(find . -maxdepth 1 -type d -name 'chaosblade-*' | head -1)"
if [ -z "${EXTRACTED}" ] || [ ! -x "${EXTRACTED}/blade" ]; then
    echo "unexpected tarball layout — blade not found under ${EXTRACTED:-?}" >&2
    exit 1
fi

rm -rf "${TARGET}"
mkdir -p "${TARGET}"
cp -a "${EXTRACTED}/." "${TARGET}/"
chmod +x "${TARGET}/blade"
chmod -R u+rwX "${TARGET}"
if [ -f "${TARGET}/chaosblade.dat" ] && [ ! -w "${TARGET}/chaosblade.dat" ]; then
    echo "warning: removing unreadable ${TARGET}/chaosblade.dat (often left by a prior sudo run)" >&2
    rm -f "${TARGET}/chaosblade.dat"
fi

rm -rf "${TMP}"
echo "Installed chaosblade to ${TARGET}/blade"
"${TARGET}/blade" version
