#!/usr/bin/env bash
# Matrix A8: HA consistency 1h · distributed only · fault + RTO + accounting RPO.
# Plan: scripts/lab/A7-A9-PLAN.md
#
# Prerequisite: IoTDB/TDengine inject-recover on /data/fyx/habenchmark
#   python3 scripts/ha-node/install_bundle.py \
#     --bundle generated/ha-node-bundle/iotdb --remote-dir /data/fyx/habenchmark --ssh-port 2233
#   python3 scripts/ha-node/install_bundle.py \
#     --bundle generated/ha-node-bundle/tdengine --remote-dir /data/fyx/habenchmark --ssh-port 2233
#
#   ./scripts/lab/run-a8.sh --dry-run
#   ./scripts/lab/run-a8.sh
#   ./scripts/lab/run-a8.sh --compare-only
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
if [[ -f "${ROOT}/scripts/lab/generate_a8_ha_1h.py" ]]; then
  python3 "${ROOT}/scripts/lab/generate_a8_ha_1h.py" >/dev/null || true
fi
exec bash "$ROOT/scripts/lab/run-a-suite.sh" --suite a8 "$@"
