# insilicoPCR 3.0.0 on Dupas et al. 2019 (level 2, assemblies)

2026-12-02. Data set: [`level2/xylella_dupas2019`](../../level2/xylella_dupas2019/SOURCE.md). Rules:
[`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

Six probe assays for *Xylella fastidiosa* and its subspecies, on the 19 strains of the paper's Table 1 that have
an assembly at NCBI under their own name: 114 pairs.

## What was run

```bash
python3 -I validation/level2/xylella_dupas2019/build.py $WORK
datasets download genome accession --inputfile accessions.txt --include genome   # the 19 of assemblies.tsv
$APP/run-insilicoPCR.sh -i $WORK/assemblies -p $WORK/primers.fasta -o $WORK/out_primary -t 16
python3 -I validation/scripts/score.py --truth validation/level2/xylella_dupas2019/truth.tsv \
    --results $WORK/out_primary/results.json --out $RECORD --label primary --needed-tm 55
```

`assemblies.sha256` gives the checksum of each sequence file as downloaded.

## Result

| | in silico positive | in silico negative |
|---|---|---|
| a Ct at the bench (45) | 45 | 0 |
| no signal (69) | 0 | 69 |

- Inclusivity agreement: 45 of 45 (95% interval 92.1 to 100).
- Exclusivity agreement: 69 of 69 (94.7 to 100).

Every product is of the published size, with its probe detected. No disagreement, so no cause to give.

## How hard a test this is

Not hard, and the record should be read so:

- **In every positive pair each site is strong:** the weakest melts at 63.4 °C where 55 is needed. One
  mismatch is known in this set, under the XF probe in CFBP 8416 (the paper notes it; Ct 21.1): its site melts
  at 67.4 °C and is accepted.
- **In every negative pair both primers are without a site.** These assays were designed on regions a
  subspecies has and the others lack, so a negative here is a missing region, not a site that differs a little.

It shows that on assemblies the program reports what assays of this kind do at the bench, for strains inside
the species. It does not test the line the rule draws: no pair lies near it.

## What this record does not say

- 19 strains, all *X. fastidiosa*. The 30 strains of other bacteria of the paper are not in it.
- Whether each assembly is of the culture that was tested is not stated in the paper.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.
