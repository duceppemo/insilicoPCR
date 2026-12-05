# insilicoPCR 3.0.0 on Bruce-ladder, López-Goñi et al. 2008 (level 2, assemblies)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-02. Data set: [`level2/bruceladder_lopezgoni2008`](../../level2/bruceladder_lopezgoni2008/SOURCE.md).
Rules: [`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

The eight primer pairs of the Bruce-ladder multiplex on 23 reference and vaccine strains of *Brucella* that
have an assembly under their name: 184 pairs, 131 with a band at the bench and 53 without. **The result of a
strain is the ladder the paper gives for its species**, not a result printed for that strain (see the data
set's notes).

## What was run

```bash
python3 -I validation/level2/bruceladder_lopezgoni2008/build.py $WORK
datasets download genome accession --inputfile accessions.txt --include genome   # the 23 of assemblies.tsv
$APP/run-insilicoPCR.sh -i $WORK/assemblies -p $WORK/primers.fasta -o $WORK/out_primary -t 16
$APP/run-insilicoPCR.sh -i $WORK/assemblies -p $WORK/primers.fasta -o $WORK/out_dntp -t 16 --dntp 1.6
python3 -I validation/scripts/score.py --truth .../truth.tsv --results $WORK/out_primary/results.json \
    --out $RECORD --label primary --needed-tm 59
python3 -I validation/scripts/score.py ... --label anyproduct --primers-only
```

The run with the paper's dNTP gives the same call for every pair.

## Result

**By the protocol's call** (`Positive`: a product of the pair at a size the pair declares):

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| band at the bench (131) | 121 | **1** missed | 9 |
| no band (53) | **1** extra | 51 | 1 |

- Inclusivity agreement: 121 of 122, 99.2% (95% interval 95.5 to 99.9); 9 pairs without an answer.
- Exclusivity agreement: 51 of 52, 98.1% (89.9 to 99.7); 1 pair without an answer.

**Counting any product of the primer pair, whatever its size** (`tables_anyproduct.md`): 130 of the 131 bands
have one, and the tables for the pairs without a band are the same.

Every deletion the ladder rests on is called in every strain that carries it (*omp31* in *B. abortus*, the
1,682-bp band in *B. ovis*, 794 in *B. canis*, 587 in S19, 272 in *B. abortus* and *B. melitensis*, 152 in
*B. neotomae*), with the one exception below. RB51 gives its longer band (2,526 bp for a published 2,524).

## The twelve pairs that differ

`disagreements.tsv` lists them.

**One missed, `rule-strict`: the band of Rev.1.** The 218-bp band is Rev.1's alone: its reverse primer ends on
the point mutation of that vaccine strain. On the Rev.1 assembly the primer has one mismatch within its last
five bases (a 3' penalty of 2); on every other strain it has two (a penalty of 5). The bench tells the two
apart: a band in Rev.1, none elsewhere. The default (`--3p-penalty 0`) rejects both, so Rev.1 is not told from
*B. melitensis*.

**One extra and one without an answer, `sequence`: *B. abortus* B3196.** Its draft assembly gives the 272-bp
product, which *B. abortus* lacks, on a contig of 2,689 bp, and holds sites for both *omp31* primers, on
different contigs (`across-ends`). Both regions are deleted in *B. abortus*. The seven other *B. abortus*
assemblies show neither. This looks like contigs of another *Brucella* in that draft, and is worth a look by
someone who knows the record.

**Nine bands with a product of another size than the paper's, so without an answer:**

| Pairs | Product | Paper | Cause |
|---|---|---|---|
| BMEI1435 in the four *B. suis*, *B. neotomae* and *B. pinnipedialis* (6) | 813 bp, no gap | 794 | `truth`: the product is 19 bp longer in these species than in *B. abortus*, *B. melitensis* and *B. ovis* (794); a gel does not show it, and `size=794` allows 10 bp |
| bp26 in *B. pinnipedialis* B2/94 (1) | 1,294 bp, no gap | 1,320 | `truth`: a nominal size, 26 bp off |
| bp26 in *B. ceti* B1/94 (1) | 1,123 bp | 1,320 | `sequence`: the product spans a gap of 773 N in the scaffold, inside the insertion |
| bp26 in *B. abortus* Tulya (1) | 845 bp | 450 | `sequence`: the product spans a gap of 466 N in the scaffold |

The program reported each of these products. What it could not do is call them the assay's target from sizes
that a paper rounds: declared as the sizes the genomes give (`size=794,813`, `size=450,1294`), the six and the
one would be positive.

Other sizes are within the 10 bp that `size=` allows: 590 for a published 587 in every strain, 451 to 453 for
450, 151 for 152.

## What this record does not say

- The truth is a species' ladder, which the paper says each of its 625 strains gave; no strain's own gel is
  printed.
- These are reference strains, sequenced by other laboratories than those that typed them.
- A multiplex is declared with `mix=`: no product of two pairs' primers together was reported in any strain.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.

## Corrections of 2026-12-03 (review)

The stored tables re-score exactly (the `anyproduct` tables with `--primers-only` and no `--needed-tm`).

1. **The truth here is a pattern by species.** A strain is given the ladder that the paper prints for its
   species, which is the protocol's wording for level 3, not level 2. The record's figures are to be read that
   way.
2. **The extra call is shown, not suspected.** By the review's comparison, the contig that holds the 272-bp
   product in *B. abortus* B3196 (NZ_GG774515.1, 2,689 bp) is identical over its whole length to *B. suis*
   biovar 4 strain 40 (GCF_000160275.1, same submitter) and shares almost nothing with any other *B. abortus*
   assembly. Cause `sequence`.
3. The seven products of another size than the nominal one carry `truth` in `disagreements.tsv`. A pair
   without an answer needs no cause, and the bench band is not in doubt. For bp26 in B2/94 the sizes add up:
   450 + 842 (IS*711*) + 2 = 1,294.
4. Of the 38 negatives with a 3' penalty of 5 or more, 22 are the *rpsL* primer made for Rev.1 and 16 are
   BR0953 on strains that have lost the region, where the "site" is a chance one.
