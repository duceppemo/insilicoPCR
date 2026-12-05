# insilicoPCR 3.0.0 on the Hoover 2026 assays, genomes of known species (level 3)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-02. Data set: [`level3/brucella_hoover2026`](../../level3/brucella_hoover2026/SOURCE.md). Rules:
[`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

**Level 3: the expected result is what the paper reports for a species, not a laboratory result of the genome
run.** It is never added to the figures of levels 1 and 2.

Four probe assays at `ta=62` on 31 genomes, one for each species of the genus. Eight genomes are of species
the paper ran at the bench: 32 pairs with an expected result.

| | in silico positive | in silico negative |
|---|---|---|
| expected positive (11) | 11 | 0 |
| expected negative (21) | 0 | 21 |

The run at the paper's primer concentration (`--oligo-conc 500`) gives the same call for every pair. The
weakest site among the positives melts at 61.3 °C, where 57 is needed.

## The 23 genomes without an expected result

For description only:

- the genus assay gives a product, with its probe, in *B. amazoniensis*, *B. papionis*, *B. pinnipedialis* and
  *B. vulpis*;
- it gives none in *B. inopinata* BO1 and in the 18 other genomes (the 17 species that were *Ochrobactrum*, and
  one *Brucella* without a species name);
- no species assay gives a product in any of the 23.

## What this record does not say

Eight genomes are a small set. A wider one of this kind exists (every RefSeq assembly of the classical
species, by its label, less the records known to be mislabelled) and would say more.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.

## Corrections of 2026-12-03 (review)

1. **This record is not blind, and should have said so.** The paper assessed these primers and probes with an
   earlier version of this program (`in_silico_PCR v0.5`) on 1,160 RefSeq assemblies of the classical species,
   and one of its authors maintains the program. The 31 control genomes are from a set that BrucellaID's
   curation had already run with insilicoPCR 0.10.1 and these assays, with the same outcome. So 11 of 11 and
   21 of 21 repeat a result known beforehand: they show that 3.0.0 gives it too, and nothing about the bench.
2. The command, which the page lacked:
   `python3 -I validation/scripts/score.py --truth validation/level3/brucella_hoover2026/expected.tsv --results $WORK/out_primary/results.json --out $RECORD --label primary --needed-tm 57`.
   `results_conc500.json.gz`, missing until now, is added (the run of 2026-12-02, paths emptied).
3. The wording of this page was changed once after its commit without a dated note (467a004: which genomes
   the 18 not scored are).

## Added 2026-12-05

Before the repository's `validation` branch was published, its history was rewritten to empty the local
paths in the results stored by its first commits; nothing else in them changed, and `a81e924` (the protocol)
keeps its name. The commit named above as `467a004` is now `589d488`.
