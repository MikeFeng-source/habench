#!/usr/bin/env bash
# Sync KaiwuDB SVT sampler + JDBC jars from a kwjdbc-svt checkout (or docker/mvn/jars).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
SRC="${1:-/home/blackhole/connect/kwjdbc-svt/docker/mvn/jars}"
mkdir -p "$ROOT/lib"
cp -f "$SRC/kaiwudb-svt-sampler-1.2.0-SNAPSHOT.jar" "$ROOT/lib/"
cp -f "$SRC/kaiwudb-jdbc-2.1.0.jar" "$ROOT/lib/"
ls -la "$ROOT/lib"
