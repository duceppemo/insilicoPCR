#!/bin/bash
# Part R, rework of reads: run a build on the SETTLE parts, one run at a time, at low priority, 8 threads.
#
#   validation/partR/run_settle.sh APP WORK BUILD MODE PART [PART ...]
#
# APP    the build's run-insilicoPCR.sh
# WORK   the folder that holds input/<part> (settle_inputs.py)
# BUILD  a name for the build: the runs go to WORK/runs/BUILD/<PART>_<MODE>
# MODE   a value of --read-extension, or "default" (the option left out)
# PART   A_E A_B A_E_T A_B_T S_B S_C ext94
#
# ext94 needs ECOLI94_PRIMERS set to the primers.fasta that validation/level2/ecoli_beghain2018/build.py writes
# (sha256 70caa272...). A run whose results.json exists is skipped, so the script can be started again.
set -uo pipefail
if [ $# -lt 5 ]; then sed -n '2,13p' "$0"; exit 2; fi
APP=$1 WORK=$2 BUILD=$3 MODE=$4; shift 4
R=$(cd "$(dirname "$0")" && pwd)
T=8
mode_option=()
[ "$MODE" != default ] && mode_option=(--read-extension "$MODE")
mkdir -p "$WORK/runs/$BUILD" "$WORK/logs/$BUILD"
for part in "$@"; do
    case $part in
        A_E|A_E_T) primers=$R/shares_2026/primers_ecoli.fasta ;;
        A_B|A_B_T) primers=$R/shares_2026/primers_brucella.fasta ;;
        S_B|S_C)   primers=$R/simulated_2026/primers_settle.fasta ;;
        ext94)     primers=${ECOLI94_PRIMERS:?set ECOLI94_PRIMERS for ext94} ;;
        *) echo "unknown part: $part" >&2; exit 2 ;;
    esac
    name=${part}_$MODE
    out=$WORK/runs/$BUILD/$name
    if [ -s "$out/results.json" ]; then echo "[skip] $BUILD/$name"; continue; fi
    rm -rf "$out"
    t0=$SECONDS status=0
    nice -n 10 "$APP" -i "$WORK/input/$part" -p "$primers" -o "$out" -t $T "${mode_option[@]}" \
        > "$WORK/logs/$BUILD/$name.log" 2>&1 || status=$?
    echo "[$(date '+%F %T')] $BUILD/$name: exit $status ($((SECONDS - t0)) s)"
done
