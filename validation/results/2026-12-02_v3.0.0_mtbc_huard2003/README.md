# insilicoPCR 3.0.0 on Huard et al. 2003 (level 2, assemblies)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-02. Data set: [`level2/mtbc_huard2003`](../../level2/mtbc_huard2003/SOURCE.md). Rules:
[`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

Fourteen conventional PCRs of the *M. tuberculosis* complex on ten strains that have an assembly under their own
name: 131 pairs, 83 `+` and 48 `−` at the bench.

## What was run

```bash
python3 -I validation/level2/mtbc_huard2003/build.py $WORK
datasets download genome accession --inputfile accessions.txt --include genome   # the ten of assemblies.tsv
$APP/run-insilicoPCR.sh -i $WORK/assemblies -p $WORK/primers.fasta -o $WORK/out_primary -t 16
python3 -I validation/scripts/score.py --truth validation/level2/mtbc_huard2003/truth.tsv \
    --results $WORK/out_primary/results.json --out $RECORD --label primary
```

## Result

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| `+` at the bench (83) | 74 | **7** missed | 2 |
| `−` at the bench (48) | **0** extra | 44 | 4 |

- Inclusivity agreement: 74 of 81, 91.4% (95% interval 83.2 to 95.8).
- Exclusivity agreement: 44 of 44 (92.0 to 100).
- Every product is of the published size (238 to 1,116 bp).
- Every deletion is called: RD1, RD4, RD7, RD8, RD9, RD10, RD12 and RD13 are negative in each strain that has
  lost them and positive in each that has not, where the program gives an answer.

## The seven missed pairs: one primer

All seven are the *rpoB* reaction, on the seven strains of the complex. Its reverse primer as printed
(`GGATGTTGATCAGGGTCTGC`) differs from the genome at two neighbouring bases in its middle, at the very place
the paper gives for it in H37Rv (`…GATCAACGTCTGC`). The site melts at 48.2 °C where 55 is needed, and the
bench gives a band in every strain. Cause: `rule-strict`. On the three mycobacteria outside the complex the
same reaction is called positive, as at the bench.

## The six pairs without an answer

All six are in the three draft assemblies (188 to 745 contigs), with the call `across-ends`: the primers have
sites, pointing off contig ends, so a product could span two contigs and the program says it cannot tell. Two
are `+` at the bench (IS1561′, an insertion sequence, in *M. africanum* and *M. bovis*); four are `−`. None is
counted as agreement.

## What this record does not say

- Ten strains, and reference strains: whether each assembly is of the culture that was tested is not known.
- A band was read on a gel after 25 cycles from genomic DNA.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.

## Corrections of 2026-12-03 (review)

The stored tables re-score exactly.

1. The six pairs without an answer are in **four** draft assemblies, not three.
2. **Five of the six are not a break between two primer sites.** In those five a primer has no accepted site;
   the call `across-ends` comes from a stretch of 12 or so bases of a primer at the very end of a contig,
   which the program names as a primer cut by the end (documented since 0.15.3). The notes say so in their own
   way: "at least 26 / 28 / 31 / 38 bp" is less than two primers. Only IS*1561* in *M. africanum* (at least
   983 bp) is a break between two sites. So **four bench negatives lose their answer to chance matches at
   contig ends**: without them the exclusivity would read 48 of 48.
3. The *rpoB* site is 6.8 °C under what is needed, which is not a small margin; a misprint of the primer in
   the paper would explain the seven pairs as well as `rule-strict` does.
4. "Every product is of the published size" holds within the tolerance of 10 bp: RD9 gives 595 for 600.
