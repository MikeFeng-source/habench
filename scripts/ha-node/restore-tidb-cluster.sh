#!/usr/bin/env bash
# Ensure TiDB + TiKV (+ PD) are up on 10.110.105.{75,76,77}.
set -euo pipefail
SSH_PORT="${SSH_PORT:-2233}"
SSH_USER="${SSH_USER:-root}"
HOSTS=(10.110.105.75 10.110.105.76 10.110.105.77)

for h in "${HOSTS[@]}"; do
  echo "======== restore $h ========"
  ssh -p "$SSH_PORT" "${SSH_USER}@$h" 'bash -s' <<'EOS'
set -euo pipefail
if [[ -x /data/fyx/habench/lab-start/tidb-start.sh ]]; then
  bash /data/fyx/habench/lab-start/tidb-start.sh node
else
  systemctl start pd-2379 || true
  systemctl start tikv-20160 || true
  systemctl start tidb-4000 || true
  if [[ -x /data/fyx/habench/cgroup/db-reattach.sh ]]; then
    /data/fyx/habench/cgroup/db-reattach.sh tidb || true
  fi
fi
for i in $(seq 1 60); do
  ok=1
  systemctl is-active --quiet pd-2379 || ok=0
  systemctl is-active --quiet tikv-20160 || ok=0
  systemctl is-active --quiet tidb-4000 || ok=0
  ss -lntp 2>/dev/null | grep -q ':4000' || ok=0
  ss -lntp 2>/dev/null | grep -q ':20160' || ok=0
  if [[ "$ok" -eq 1 ]]; then
    echo "OK pd=$(systemctl is-active pd-2379) tikv=$(systemctl is-active tikv-20160) tidb=$(systemctl is-active tidb-4000)"
    exit 0
  fi
  sleep 1
done
echo "FAIL still down" >&2
systemctl status pd-2379 tikv-20160 tidb-4000 --no-pager >&2 || true
exit 1
EOS
done

echo "======== SQL ping ========"
for h in "${HOSTS[@]}"; do
  mysql -h"$h" -P4000 -uroot -N -e "SELECT @@hostname, 1;" 2>&1 | head -3
done

echo "======== PD stores ========"
curl -sf "http://10.110.105.75:2379/pd/api/v1/stores" | python3 -c '
import sys, json
d = json.load(sys.stdin)
print("count=", d.get("count"))
for s in d.get("stores") or []:
    st = s.get("store") or {}
    stt = s.get("status") or {}
    sid = st.get("id")
    addr = st.get("address")
    state = st.get("state_name")
    print("id=%s addr=%s state=%s" % (sid, addr, state))
'
echo "TiDB cluster restore done."
