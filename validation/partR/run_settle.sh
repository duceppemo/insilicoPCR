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
# (sha256 70caa272...). WORK/logs/BUILD/<run>.status holds each run's exit status; a run whose status is 0 is
# skipped, so the script can be started again; any other run is made again from scratch. Exits 1 if a run failed.
set -uo pipefail
if [ $# -lt 5 ]; then sed -n '2,14p' "$0"; exit 2; fi
APP=$1 WORK=$2 BUILD=$3 MODE=$4; shift 4
R=$(cd "$(dirname "$0")" && pwd)
T=8
ECOLI94_SHA256=70caa272cd619c8837021d0e22ec172ccc3d0615e00d82da577627413ef2b418
mode_option=()
[ "$MODE" != default ] && mode_option=(--read-extension "$MODE")

# Every argument is checked before the first run.
[ -x "$APP" ] || { echo "not executable: $APP" >&2; exit 2; }
declare -A primers
for part in "$@"; do
    case $part in
        A_E|A_E_T) primers[$part]=$R/shares_2026/primers_ecoli.fasta ;;
        A_B|A_B_T) primers[$part]=$R/shares_2026/primers_brucella.fasta ;;
        S_B|S_C)   primers[$part]=$R/simulated_2026/primers_settle.fasta ;;
        ext94)
            [ -n "${ECOLI94_PRIMERS:-}" ] || { echo "set ECOLI94_PRIMERS for ext94" >&2; exit 2; }
            [ "$(sha256sum < "$ECOLI94_PRIMERS" | cut -d' ' -f1)" = "$ECOLI94_SHA256" ] \
                || { echo "ECOLI94_PRIMERS is not the file of level2/ecoli_beghain2018 (sha256)" >&2; exit 2; }
            primers[$part]=$ECOLI94_PRIMERS ;;
        *) echo "unknown part: $part" >&2; exit 2 ;;
    esac
    [ -d "$WORK/input/$part" ] || { echo "no input folder: $WORK/input/$part" >&2; exit 2; }
done

mkdir -p "$WORK/runs/$BUILD" "$WORK/logs/$BUILD"
failed=0
for part in "$@"; do
    name=${part}_$MODE
    out=$WORK/runs/$BUILD/$name
    status_file=$WORK/logs/$BUILD/$name.status
    if [ "$(cat "$status_file" 2>/dev/null)" = 0 ] && [ -s "$out/results.json" ]; then
        echo "[skip] $BUILD/$name"; continue
    fi
    rm -rf "$out" "$status_file"
    t0=$SECONDS status=0
    nice -n 10 "$APP" -i "$WORK/input/$part" -p "${primers[$part]}" -o "$out" -t $T ${mode_option[@]+"${mode_option[@]}"} \
        > "$WORK/logs/$BUILD/$name.log" 2>&1 || status=$?
    echo "$status" > "$status_file"
    echo "[$(date '+%F %T')] $BUILD/$name: exit $status ($((SECONDS - t0)) s)"
    [ "$status" = 0 ] || failed=1
done
exit $failed
