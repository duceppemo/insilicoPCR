#!/bin/bash
# Part R, rework of reads, step 1 of Change 1: the settle samples of samples.tsv run by a build with --keep-work, so
# that measure.sh can read the reads each one searched and the primer sites the rules accepted on them.
#
#   validation/partR/share_losses/run_keepwork.sh APP WORK BUILD
#
# APP    the build's run-insilicoPCR.sh
# WORK   the folder of the settle runs: input/<part> as settle_inputs.py made it (settle samples only)
# BUILD  a name for the build: the runs go to WORK/losses/BUILD/<part>
#
# Each part of samples.tsv gets WORK/losses/input/<part>, links to the files of its samples in WORK/input/<part>;
# a sample that is not there stops the script before any run. Defaults otherwise, as the 3.1.2 baseline: 8
# threads, nice -n 10, one run at a time. WORK/losses/BUILD/<part>.status holds each run's exit status; a run whose
# status is 0 is skipped.
set -uo pipefail
if [ $# -ne 3 ]; then sed -n '2,14p' "$0"; exit 2; fi
APP=$1 WORK=$2 BUILD=$3
HERE=$(cd "$(dirname "$0")" && pwd)
R=$(cd "$HERE/.." && pwd)
T=8
[ -x "$APP" ] || { echo "not executable: $APP" >&2; exit 2; }

declare -A primers=(
    [A_E_T]=$R/shares_2026/primers_ecoli.fasta
    [A_B_T]=$R/shares_2026/primers_brucella.fasta
    [S_B]=$R/simulated_2026/primers_settle.fasta
    [S_C]=$R/simulated_2026/primers_settle.fasta
)
parts=()
while IFS=$'\t' read -r part sample; do
    [ "$part" = part ] && continue
    [ -n "${primers[$part]:-}" ] || { echo "unknown part in samples.tsv: $part" >&2; exit 2; }
    found=0
    for mate in _1 _2 _R1 _R2; do
        [ -e "$WORK/input/$part/$sample$mate.fastq.gz" ] && found=$((found + 1))
    done
    [ "$found" = 2 ] || { echo "not in $WORK/input/$part: $sample" >&2; exit 2; }
    [[ " ${parts[*]} " == *" $part "* ]] || parts+=("$part")
done < "$HERE/samples.tsv"

for part in "${parts[@]}"; do
    folder=$WORK/losses/input/$part
    rm -rf "$folder"
    mkdir -p "$folder"
    while IFS=$'\t' read -r p sample; do
        [ "$p" = "$part" ] || continue
        for f in "$WORK/input/$part/$sample"_*.fastq.gz; do
            ln -s "$(readlink -f "$f")" "$folder/$(basename "$f")"
        done
    done < "$HERE/samples.tsv"
done

mkdir -p "$WORK/losses/$BUILD"
failed=0
for part in "${parts[@]}"; do
    out=$WORK/losses/$BUILD/$part
    status_file=$out.status
    if [ "$(cat "$status_file" 2>/dev/null)" = 0 ] && [ -s "$out/results.json" ]; then
        echo "[skip] $BUILD/$part"; continue
    fi
    rm -rf "$out" "$status_file"
    t0=$SECONDS status=0
    nice -n 10 "$APP" -i "$WORK/losses/input/$part" -p "${primers[$part]}" -o "$out" -t $T --keep-work \
        > "$out.log" 2>&1 || status=$?
    echo "$status" > "$status_file"
    echo "[$(date '+%F %T')] $BUILD/$part: exit $status ($((SECONDS - t0)) s)"
    [ "$status" = 0 ] || failed=1
done
exit $failed
