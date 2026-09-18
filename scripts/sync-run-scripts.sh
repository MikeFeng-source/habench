#!/usr/bin/env bash
# Copy launcher scripts from src/main/resources → target/run (no mvn required).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="${ROOT}/src/main/resources"
DST="${ROOT}/target/run"
for f in runExperiment.sh runUIServer.sh; do
  [[ -f "${SRC}/${f}" ]] || { echo "missing ${SRC}/${f}" >&2; exit 1; }
  mkdir -p "${DST}"
  cp -a "${SRC}/${f}" "${DST}/${f}"
  chmod +x "${DST}/${f}"
  echo "sync-run: ${SRC}/${f} → ${DST}/${f}"
done
