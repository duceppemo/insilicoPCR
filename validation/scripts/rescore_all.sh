#!/bin/bash
# Scores every stored run again from the results kept in its record, and compares with the stored tables.
#     validation/scripts/rescore_all.sh <scratch folder>
# Prints one line for each file: same, DIFF, or what is missing. Nothing in the repository is written.
set -u
V=$(cd "$(dirname "$0")/.." && pwd)
R=$V/results
S=${1:?a scratch folder}
mkdir -p "$S"
run() {  # record, label of the stored tables, truth table, label of the stored results, options of score.py ...
    local rec=$1 label=$2 truth=$3 json=$4; shift 4
    local out=$S/$rec; mkdir -p "$out"
    if [ ! -f "$R/$rec/results_$json.json.gz" ]; then echo "MISSING $rec/results_$json.json.gz"; return; fi
    gzip -dc "$R/$rec/results_$json.json.gz" > "$out/results_$json.json"
    python3 -I "$V/scripts/score.py" --truth "$V/$truth" --results "$out/results_$json.json" --out "$out" \
        --label "$label" "$@" > /dev/null || { echo "FAILED $rec $label"; return; }
    local f
    for f in pairs_$label.tsv tables_$label.md; do
        if [ -f "$R/$rec/$f" ]; then cmp -s "$R/$rec/$f" "$out/$f" && echo "same  $rec/$f" || echo "DIFF  $rec/$f"
        elif [ -f "$R/$rec/$f.gz" ]; then gzip -dc "$R/$rec/$f.gz" | cmp -s - "$out/$f" && echo "same  $rec/$f.gz" || echo "DIFF  $rec/$f.gz"
        else echo "NOFILE $rec/$f"; fi
    done
}
D=2026-12-02_v3.0.0
run ${D}_knight2025 primary level1/knight2025/truth.tsv primary --needed-tm 50
run ${D}_knight2025 conc900 level1/knight2025/truth.tsv conc900 --needed-tm 50
run ${D}_doring2019 primary level1/doring2019/truth.tsv primary
run ${D}_doring2019 paper level1/doring2019/truth.tsv paper
E=${D}_ednassay_kronenberger2022
run $E sybr level1/ednassay_kronenberger2022/truth_sybr.tsv sybr --needed-tm 55
run $E sybr_conc300 level1/ednassay_kronenberger2022/truth_sybr.tsv sybr_conc300 --needed-tm 55
run $E taqman level1/ednassay_kronenberger2022/truth_taqman.tsv taqman --needed-tm 55
run $E taqman_primers_alone level1/ednassay_kronenberger2022/truth_taqman.tsv taqman --needed-tm 55 --primers-only
run ${D}_xylella_dupas2019 primary level2/xylella_dupas2019/truth.tsv primary --needed-tm 55
run ${D}_xylella_dupas2019 conc575 level2/xylella_dupas2019/truth.tsv conc575 --needed-tm 55
run ${D}_mtbc_huard2003 primary level2/mtbc_huard2003/truth.tsv primary
B=${D}_bruceladder_lopezgoni2008
run $B primary level2/bruceladder_lopezgoni2008/truth.tsv primary --needed-tm 59
run $B anyproduct level2/bruceladder_lopezgoni2008/truth.tsv primary --primers-only
run $B dntp level2/bruceladder_lopezgoni2008/truth.tsv dntp --needed-tm 59
C=${D}_ecoli_beghain2018
for l in reads_primary reads_conc1000 assemblies_primary assemblies_conc1000; do
    run $C $l level2/ecoli_beghain2018/truth.tsv $l
done
H=${D}_brucella_hoover2026
run $H primary level3/brucella_hoover2026/expected.tsv primary --needed-tm 57
run $H conc500 level3/brucella_hoover2026/expected.tsv conc500 --needed-tm 57
run ${H}_refseq refseq level3/brucella_hoover2026/expected_refseq.tsv refseq --needed-tm 57
for l in v3.1.0_primary v3.1.0_conc500 v3.0.0_primary v3.0.0_conc500; do
    run 2026-12-05_v3.1.0_kayama2021 $l level1/kayama2021/truth.tsv $l --needed-tm 51
done
