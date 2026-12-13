#!/bin/bash
# Part R, rework of reads, step 1 of Change 1: ShareLosses.java on each run of run_keepwork.sh, then the summary.
#
#   validation/partR/share_losses/measure.sh APP_DIR JDK WORK BUILD OUT
#
# APP_DIR  the unpacked build (its insilicoPCR.jar): the classes the measure runs with are the build's own
# JDK      a JDK of the build's Java (javac is needed: the app's runtime has none)
# WORK     as for run_keepwork.sh; the runs are WORK/losses/BUILD/<part>
# OUT      the folder of the tables; OUT/summary.md is the summary
set -euo pipefail
if [ $# -ne 5 ]; then sed -n '2,10p' "$0"; exit 2; fi
APP_DIR=$1 JDK=$2 WORK=$3 BUILD=$4 OUT=$5
HERE=$(cd "$(dirname "$0")" && pwd)
R=$(cd "$HERE/.." && pwd)
declare -A primers=(
    [A_E_T]=$R/shares_2026/primers_ecoli.fasta
    [A_B_T]=$R/shares_2026/primers_brucella.fasta
    [S_B]=$R/simulated_2026/primers_settle.fasta
    [S_C]=$R/simulated_2026/primers_settle.fasta
)
mkdir -p "$OUT/classes"
"$JDK/bin/javac" -d "$OUT/classes" -cp "$APP_DIR/insilicoPCR.jar" "$HERE/ShareLosses.java"
status=0
for part in A_E_T A_B_T S_B S_C; do
    [ "$(cat "$WORK/losses/$BUILD/$part.status" 2>/dev/null)" = 0 ] || { echo "no finished run: $part" >&2; exit 2; }
    nice -n 10 "$JDK/bin/java" -cp "$OUT/classes:$APP_DIR/insilicoPCR.jar" ShareLosses "$part" \
        "$WORK/losses/$BUILD/$part" "${primers[$part]}" "$OUT" 4 || status=1
done
rm -rf "$OUT/classes"
python3 -I "$HERE/summarize.py" "$OUT" A_E_T A_B_T S_B S_C > "$OUT/summary.md"
exit $status
