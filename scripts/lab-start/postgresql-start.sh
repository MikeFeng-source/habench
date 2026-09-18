#!/usr/bin/env bash
# PostgreSQL start (cgroup entry, .75).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

SERVICE="${HAB_PG_SERVICE:-postgresql}"

lab_start_db_start postgresql -- systemctl start "$SERVICE"
lab_start_db_reattach postgresql
