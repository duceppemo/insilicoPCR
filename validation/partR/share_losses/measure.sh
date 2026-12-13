#!/bin/bash
# Part R, rework of reads, step 1 of Change 1: ShareLosses.java on each run of run_keepwork.sh, then the summary.
#
#   validation/partR/share_losses/measure.sh APP_DIR JDK WORK BUILD OUT
#
# APP_DIR  the unpacked build (its insilicoPCR.jar): the classes the measure runs with are the build's own
# JDK      a JDK of the build's Java (javac is needed: the app's runtime has none)
# WORK     as for run_keepwork.sh; the runs are WORK/losses/BUILD/<part>
# OUT      the folder of the tables (<part>_products.tsv, _reads.tsv, _check.tsv); OUT/summary.md the summary
#
# Every part must have a finished run (status 0, results.json) before anything is measured. Each part's tables
# are removed before it is measured, so that none is left from another build. A part whose counts differ from the
# build's is measured to the end and its differences head the summary; one that fails leaves no summary. Exits 1
# if a part's counts differ or a part failed, 2 on a wrong argument or a missing run.
set -euo pipefail
if [ $# -ne 5 ]; then sed -n '2,14p' "$0"; exit 2; fi
APP_DIR=$1 JDK=$2 WORK=$3 BUILD=$4 OUT=$5
HERE=$(cd "$(dirname "$0")" && pwd)
R=$(cd "$HERE/.." && pwd)
PARTS=(A_E_T A_B_T S_B S_C)
declare -A primers=(
    [A_E_T]=$R/shares_2026/primers_ecoli.fasta
    [A_B_T]=$R/shares_2026/primers_brucella.fasta
    [S_B]=$R/simulated_2026/primers_settle.fasta
    [S_C]=$R/simulated_2026/primers_settle.fasta
)
for part in "${PARTS[@]}"; do
    run=$WORK/losses/$BUILD/$part
    [ "$(cat "$run.status" 2>/dev/null)" = 0 ] && [ -s "$run/results.json" ] \
        || { echo "no finished run: $run" >&2; exit 2; }
done

mkdir -p "$OUT"
classes=$(mktemp -d "$OUT/classes.XXXXXX")
trap 'rm -rf "$classes" "$OUT"/tmp_*.sites.tsv "$OUT/summary.md.part"' EXIT
"$JDK/bin/javac" -d "$classes" -cp "$APP_DIR/insilicoPCR.jar" "$HERE/ShareLosses.java"
status=0
for part in "${PARTS[@]}"; do
    rm -f "$OUT/${part}_products.tsv" "$OUT/${part}_reads.tsv" "$OUT/${part}_check.tsv"
    nice -n 10 "$JDK/bin/java" -cp "$classes:$APP_DIR/insilicoPCR.jar" ShareLosses "$part" \
        "$WORK/losses/$BUILD/$part" "${primers[$part]}" "$OUT" 4 || status=1
done
python3 -I "$HERE/summarize.py" "$OUT" "${PARTS[@]}" > "$OUT/summary.md.part"
mv "$OUT/summary.md.part" "$OUT/summary.md"
exit $status
