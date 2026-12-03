# insilicoPCR 3.0.0 on Dupas et al. 2019 (level 2, assemblies)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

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

## Corrections of 2026-12-03 (review)

1. **The second run was due and is now made.** The paper states one reaction for these assays, with 575 nM
   primers and 200 nM probes; the data set's note said otherwise.
   `$APP/run-insilicoPCR.sh -i $WORK/assemblies -p $WORK/primers.fasta -o $WORK/out_conc575 -t 4 --oligo-conc 575`
   gives the same call on all 114 pairs: 45 of 45, 69 of 69 (`pairs_conc575.tsv`, `tables_conc575.md`,
   `results_conc575.json.gz`). The option raises the probes to 575 nM as well.
2. **"A negative here is a missing region, not a site that differs a little" is not what the output shows.**
   Single primers do have near sites on the strains an assay excludes: XFP-R at 53.2 °C where 55 is needed
   (16 pairs), XFF-R with one mismatch refused by the 3' rule (12), XFFSL-F at a 3' penalty of 1 (3); 41 of
   the 69 negatives list a 3' refusal. The pairs stay far from the line because the partner primer has no
   site.
3. The probe mismatch of XF is in **five** assemblies (CFBP 8078, 13552, 8173, 8416, 8432), not in CFBP 8416
   alone; the probe is detected in each (67.4 °C).
4. The assays were designed on genomes of this same group, and the paper already reports their agreement in
   silico. XFMO has no positive pair here (CFBP 8084 is left out).
