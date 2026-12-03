# insilicoPCR 3.0.0 on the Hoover 2026 assays, the RefSeq panel of the genus (level 3)

2026-12-02. Data set: [`level3/brucella_hoover2026`](../../level3/brucella_hoover2026/SOURCE.md)
(`build_refseq.py`, `refseq_panel.tsv`). Rules: [`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

**Level 3: the expected result is what the paper reports for a species, applied to a genome by its label. No
genome here has a laboratory result of its own, and a label can be wrong.** These figures are never added to
those of levels 1 and 2.

The four probe assays at `ta=62` on 1,794 RefSeq assemblies: every assembly of the eight classical species the
paper ran at the bench, with the six labels the paper itself revises (its Table S5), and the relatives of the
genus. 1,371 genomes are scored (5,484 pairs). Not scored: 399 genomes of species the paper did not run, and the 24
that BrucellaID's curation lists on distance and MLST, left out beforehand (five of them carry the label of a
species the paper ran).

```bash
python3 -I validation/level3/brucella_hoover2026/build_refseq.py $WORK <folder of the panel's genomes>
$APP/run-insilicoPCR.sh -i $WORK/refseq -p $WORK/primers.fasta -o $WORK/out_refseq -t 4      # 4 min 46 s
python3 -I validation/scripts/score.py --truth .../expected_refseq.tsv \
    --results $WORK/out_refseq/results.json --out $RECORD --label refseq --needed-tm 57
```

## Result

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| expected positive (2,620) | 2,601 | **17** | 2 |
| expected negative (2,864) | **7** | 2,857 | 0 |

- 2,601 of 2,618, 99.4% (95% interval 99.0 to 99.6); 2,857 of 2,864, 99.8% (99.5 to 99.9).

## The 26 pairs that differ: 19 genomes

`disagreements.tsv` lists them.

**Eight genomes carry the wrong label (15 pairs, `sequence`).** Each gives, for every assay, what another
species gives; a Mash distance to reference genomes, which owes nothing to these assays, says the same:

| Assembly | Label | By distance and by the assays |
|---|---|---|
| GCF_000292045.1 (104M) | *B. abortus* | *B. suis* (0.00004 to strain 1330) |
| GCF_016091955.1, GCF_016091965.1, GCF_018604785.1, GCF_041861985.1 | *B. abortus* | *B. melitensis* (0.0010 to 16M, 0.0022 to *B. abortus* 2308) |
| GCF_055388155.1 | *B. melitensis* | *B. suis* (0.00001 to 1330) |
| GCF_055389475.1 | *B. melitensis* | *B. abortus* (0.0012 to 2308, 0.0024 to 16M) |
| GCF_055389085.1 | *B. melitensis* | *B. canis* (0.00002 to ATCC 23365): no species assay fires, as for *B. canis* |

The first seven are the genomes primer-finder's validation had set aside on their assay content; the eighth is
new here.

**Two assemblies the paper lists as over-fragmented (2 pairs, `sequence`).** The *B. suis* assay gets no answer
(`across-ends`): its primers lie on two contigs, as the paper's Table S4 says.

**Four genomes of *B. suis* biovar 5, or as far from the others (4 pairs, `truth`).** The *B. suis* assay is
rejected on a mismatch in the last five bases of its forward primer. The expectation is by species; whether a
strain of this biovar was at the bench is not printed.

**Five pairs `unexplained`.** Two assemblies lack the locus of the genus assay altogether. Three genomes are of
the labelled species by distance and differ from it under an oligo (a 3' mismatch under a reverse primer,
twice; a probe site below the Tm needed, once): what the bench gives for such a strain is not known.

So no pair is shown to be an error of the program, and nine pairs remain where the expectation by species
cannot be checked.

## The species assays rest on the 3' rule

Of the 2,857 pairs called negative as expected, 2,855 are species assays, and **in every one the primers'
sites reach the Tm needed: the product is refused by the 3' rule alone** (a mismatch within the last five
bases of one primer, with a 3' penalty of 2 or 3). These assays tell *B. abortus*, *B. melitensis* and
*B. suis* apart by a base at a primer's 3' end, and the paper reports no cross-reaction at the bench, read
with its Ct cut-offs.

That is the other side of what the level 1 records show, where sites with the same penalties often still
amplify, a few cycles late (see the summary of the validation).

## The genomes without an expected result

For description: the genus assay gives a product in 15 of the 17 genomes of the other classical species
(*B. pinnipedialis*, *B. amazoniensis*, *B. vulpis*, *B. inopinata*) and in none of the 315 genomes of the
relatives (the species that were *Ochrobactrum*, *Pseudochrobactrum*, *Falsochrobactrum*); no species assay
gives a product in any of those. Among the 86 *Brucella* sp. without a species name, 50 give the genus
product and 20 a species product.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.
