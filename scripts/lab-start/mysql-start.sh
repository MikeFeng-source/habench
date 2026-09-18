#!/usr/bin/env bash
# MySQL start (cgroup entry, .75).
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=_common.sh
. "$ROOT/_common.sh"

SERVICE="${HAB_MYSQL_SERVICE:-mysql}"

lab_start_db_start mysql -- systemctl start "$SERVICE"
lab_start_db_reattach mysql
