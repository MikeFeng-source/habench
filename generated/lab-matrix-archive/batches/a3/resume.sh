#!/usr/bin/env bash
set -euo pipefail
ROOT=/data/fyx/habench
RUN_DIR=$ROOT/target/run
REPORTS=$ROOT/generated/reports
BATCH=/data/fyx/habench/generated/batch/a-a3-resume-20260923-065729
LOG=/data/fyx/habench/generated/batch/matrix-gap-a3-resume.log
COMPARE=$("$ROOT/scripts/resolve-ha-report.sh" generate_compare_report.py)
export HAB_SSH_PORT=2233

stamp(){ date "+%Y-%m-%d %H:%M:%S %z"; }
log(){ printf "[%s] %s\n" "$(stamp)" "$*"; }

run_one(){
  local label=$1 name=$2
  local yaml=$ROOT/generated/compare/tpcc/${name}.yaml
  local marker=$BATCH/.marker-$name
  log "==== BEGIN $label ($name) ===="
  touch "$marker"; sleep 1
  set +e
  ( cd "$RUN_DIR" && ./runExperiment.sh "$yaml" )
  local rc=$?
  set -e
  if [[ $rc -ne 0 ]]; then
    log "FAIL $label exit=$rc"
    echo "${label}|${name}|FAIL|rc=${rc}|" >>"$BATCH/results.tsv"
    return $rc
  fi
  local newest="" d i
  for i in $(seq 1 15); do
    shopt -s nullglob
    newest=""
    for d in "$REPORTS/${name}-"*; do
      [[ -d $d && -f $d/report.md ]] || continue
      [[ $d -ot $marker ]] && continue
      newest=$d
    done
    shopt -u nullglob
    [[ -n $newest ]] && break
    sleep 2
  done
  if [[ -n $newest ]]; then
    log "OK $label -> $newest"
    echo "${label}|${name}|OK|rc=0|${newest}" >>"$BATCH/results.tsv"
    echo "$newest" >>"$BATCH/report-dirs.txt"
    return 0
  fi
  local rj
  rj=$(ls -dt "$RUN_DIR"/habench-results/${name}-*_*/report.json 2>/dev/null | head -1 || true)
  if [[ -n ${rj:-} && -f $rj ]]; then
    local outdir=$REPORTS/${name}-$(date +%Y%m%d%H%M%S)-regen
    mkdir -p "$outdir"
    local GEN=$("$ROOT/scripts/resolve-ha-report.sh" generate_ha_report.py)
    set +e
    python3 "$GEN" --from-json "$rj" --experiment-yaml "$yaml"       --collect-hw --kwbase-home /data/fyx/kaiwudb -o "$outdir/report.md"
    local grc=$?
    set -e
    if [[ $grc -eq 0 && -f $outdir/report.md ]]; then
      log "OK $label (offline regen) -> $outdir"
      echo "${label}|${name}|OK|rc=0|${outdir}" >>"$BATCH/results.tsv"
      echo "$outdir" >>"$BATCH/report-dirs.txt"
      return 0
    fi
  fi
  log "OK_NO_REPORT $label"
  echo "${label}|${name}|OK_NO_REPORT|rc=0|" >>"$BATCH/results.tsv"
  return 1
}

JOBS=(
  "MySQL-wh100|tpcc-mysql-wh100-stress-1h"
  "TiDB-wh100|tpcc-tidb-wh100-stress-1h"
)
fails=0
for entry in "${JOBS[@]}"; do
  IFS="|" read -r label name <<<"$entry"
  set +e
  run_one "$label" "$name"
  rc=$?
  set -e
  [[ $rc -eq 0 ]] || fails=$((fails+1))
done

labels=(); inputs=()
while IFS="|" read -r label name status _rc report; do
  [[ $status == OK && -n ${report:-} ]] || continue
  labels+=("$label"); inputs+=("$report")
done <"$BATCH/results.tsv"

if [[ ${#inputs[@]} -ge 2 && -f $COMPARE ]]; then
  out=$REPORTS/compare-a-a3-$(date +%Y%m%d-%H%M%S)
  IFS_SAVE=$IFS; IFS=","; ic="${inputs[*]}"; lc="${labels[*]}"; IFS=$IFS_SAVE
  log "compare -> $out (${#inputs[@]} reports)"
  set +e
  python3 "$COMPARE" --inputs "$ic" --labels "$lc" --overlay -o "$out"
  set -e
  echo "$out" >"$BATCH/compare-out.txt"
fi

{
  echo "suite=a3-resume-mysql-tidb-wh100"
  echo "batch_dir=$BATCH"
  echo "failures=$fails"
  [[ -f $BATCH/compare-out.txt ]] && echo "compare=$(cat $BATCH/compare-out.txt)"
} >"$BATCH/SUMMARY.txt"
log "DONE fails=$fails summary=$BATCH/SUMMARY.txt"
