#!/bin/bash
# Part R, rework of reads, step 1 of Change 1: the settle samples of samples.tsv run by a build with --keep-work, so
# that measure.sh can read the reads each one searched and the primer sites the rules accepted on them.
#
#   validation/partR/share_losses/run_keepwork.sh APP WORK BUILD
#
# APP    the build's run-insilicoPCR.sh
# WORK   the folder of the settle runs: input/<part> as settle_inputs.py made it (settle samples only)
# BUILD  a name for the build (letters, digits, . _ -): the runs go to WORK/losses/BUILD/<part>, each with its log
#        WORK/losses/BUILD/<part>.log and its exit status WORK/losses/BUILD/<part>.status
#
# Every sample of samples.tsv must be a settle sample of its design file and be in WORK/input/<part>; otherwise
# the script stops before any run. A part whose status is 0 is skipped; any other is made again from scratch, its
# input folder WORK/losses/input/<part> (links to the files in WORK/input/<part>) made anew. Defaults otherwise, as
# the 3.1.2 baseline: 8 threads, nice -n 10, one run at a time. Exits 1 if a run failed, 2 on a wrong argument.
set -uo pipefail
if [ $# -ne 3 ]; then sed -n '2,15p' "$0"; exit 2; fi
APP=$1 WORK=$2 BUILD=$3
HERE=$(cd "$(dirname "$0")" && pwd)
R=$(cd "$HERE/.." && pwd)
T=8
[ -x "$APP" ] || { echo "not executable: $APP" >&2; exit 2; }
[[ $BUILD =~ ^[A-Za-z0-9._-]+$ && $BUILD != . && $BUILD != .. && $BUILD != input ]] \
    || { echo "BUILD must be a plain name (letters, digits, . _ -), not input: $BUILD" >&2; exit 2; }

declare -A primers=(
    [A_E_T]=$R/shares_2026/primers_ecoli.fasta
    [A_B_T]=$R/shares_2026/primers_brucella.fasta
    [S_B]=$R/simulated_2026/primers_settle.fasta
    [S_C]=$R/simulated_2026/primers_settle.fasta
)
# The settle samples of each part, from the design files: the list is checked against them, not trusted.
declare -A settle
while IFS=$'\t' read -r part sample; do settle[$part $sample]=1; done < <(
    awk -F'\t' 'NR == 1 {for (i = 1; i <= NF; i++) c[$i] = i; next}
        $c["part"] == "settle" && $c["series"] == "T" {print "A_" $c["set"] "_T\t" $c["sample"]}' \
        "$R/shares_2026/design.tsv"
    awk -F'\t' 'NR == 1 {for (i = 1; i <= NF; i++) c[$i] = i; next}
        $c["part"] == "settle" {print "S_" $c["set"] "\t" $c["sample"]}' "$R/simulated_2026/design.tsv")

parts=()
declare -A listed
while IFS=$'\t' read -r part sample; do
    [ "$part" = part ] && continue
    [ -n "${primers[$part]:-}" ] || { echo "unknown part in samples.tsv: $part" >&2; exit 2; }
    [ -n "${settle[$part $sample]:-}" ] || { echo "not a settle sample of $part: $sample" >&2; exit 2; }
    [ -z "${listed[$part $sample]:-}" ] || { echo "listed twice in samples.tsv: $part $sample" >&2; exit 2; }
    listed[$part $sample]=1
    found=0
    for mate in _1 _2 _R1 _R2; do
        [ -e "$WORK/input/$part/$sample$mate.fastq.gz" ] && found=$((found + 1))
    done
    [ "$found" = 2 ] || { echo "not in $WORK/input/$part: $sample" >&2; exit 2; }
    [[ " ${parts[*]} " == *" $part "* ]] || parts+=("$part")
done < "$HERE/samples.tsv"
[ ${#parts[@]} -gt 0 ] || { echo "no sample in samples.tsv" >&2; exit 2; }

mkdir -p "$WORK/losses/$BUILD" || exit 2
failed=0
for part in "${parts[@]}"; do
    out=$WORK/losses/$BUILD/$part
    status_file=$out.status
    if [ "$(cat "$status_file" 2>/dev/null)" = 0 ] && [ -s "$out/results.json" ]; then
        echo "[skip] $BUILD/$part"; continue
    fi
    rm -rf "$out" "$status_file"
    folder=$WORK/losses/input/$part
    rm -rf "$folder"
    mkdir -p "$folder" || exit 2
    while IFS=$'\t' read -r p sample; do
        [ "$p" = "$part" ] || continue
        for f in "$WORK/input/$part/$sample"_*.fastq.gz; do
            ln -s "$(readlink -f "$f")" "$folder/$(basename "$f")" || exit 2
        done
    done < "$HERE/samples.tsv"
    t0=$SECONDS status=0
    nice -n 10 "$APP" -i "$folder" -p "${primers[$part]}" -o "$out" -t $T --keep-work \
        > "$out.log" 2>&1 || status=$?
    echo "$status" > "$status_file"
    echo "[$(date '+%F %T')] $BUILD/$part: exit $status ($((SECONDS - t0)) s)"
    [ "$status" = 0 ] || failed=1
done
exit $failed
