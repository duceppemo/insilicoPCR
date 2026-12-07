# Part R: reads simulated from designed genomes (Phase 0 of the FASTQ rework, parts B and C)

No paper: this data set is made here. It holds what real read sets cannot: a product in two versions at exact
shares (part B), and products longer than a read at exact shares, with and without a chance product of the same
assay beside them (part C). Written 2026-12-07, **before any of its reads was run** by insilicoPCR. The plan it
follows was approved on 2026-12-07; the [protocol](../../PROTOCOL.md)'s addition of that date says how it is scored.

Source and terms: the two genomes are public records of NCBI (GenBank U00096.3, BA000007.3); everything else is
made by `build.py`.

## The genomes

| Part | Genome | sha256 of the FASTA as fetched |
|---|---|---|
| settle | *E. coli* K-12 MG1655, U00096.3 (4,641,652 bp) | `28a7167d…446b6152` |
| judge | *E. coli* O157:H7 Sakai, BA000007.3 (5,498,578 bp) | `2293b793…88ca1786` |

The split is by genome: every design below is made on both, in the same way, and nothing of the judge genome is
used to settle anything.

## The designs (`truth_design.tsv`, primers in `primers_settle.fasta`, `primers_judge.fasta`)

Each assay is a pair of 22-base primers taken from the genome itself at a locus of its own (`build.py`
`design_locus`): GC 50 to 60%, a G or C at the 3' end, no run of five, and a 3' 14-mer found once in the genome
on either strand; loci at least 5 kb apart. All at `ta=58`.

- **Part B, versions** (four assays, a native product of 200 bp each). The `variant` genome carries, at the
  middle of each product, an insertion of 50, 200 or 1,000 bp of random sequence (`V_ins50`, `V_ins200`,
  `V_ins1000`: products of 250, 400 and 1,200 bp) or a deletion of 100 bp (`V_del100`: 100 bp).
- **Part C, long products** (four assays): `L300`, `L1000`, `L4000` (products of 300, 1,000 and 4,000 bp) and
  `L1000c`, a second 1,000-bp product whose two primers also have a **chance site**: a 150-bp product planted at
  95% of the genome, each primer with one substitution, none in its last 8 bases. The `lacking` genome has the
  spans of the four products deleted; the chance site is in both genomes.

**A design check, on the genomes only.** insilicoPCR 3.1.2 (Linux ZIP, sha256 `8c456dbe…cf0c`) was run on the
eight designed genomes, not on any read, with each part's primers. Every product is found once, at its designed
size, where it should be and nowhere else. With **two** substitutions in each primer of the chance site (the first
design), the settle genome's site melted at 51.0 °C against the 53.0 °C needed and the judge genome's was accepted;
the chance site was therefore made with one substitution in each primer in both genomes (`CHANCE_MISMATCHES`),
so that both parts hold the case. Nothing else was changed after the check.

## The reads (`design.tsv`, `mixtures.sha256`)

Simulated as the benchmark's `ReadSimulator` does: fragments drawn evenly along the genome from either strand, a
read from each end, 0.2% substitutions, quality `I`. 2 x 150 on fragments of 350 +- 35 bp; 2 x 100 on 250 +- 25 bp.
A read's name ends in `.a` or `.b`: the genome it came from (the program does not read the names; the record
can count reads against the truth with them).

- **Part B**: the variant genome's read pairs at 100, 70, 50, 30, 20, 10, 5, 2 and 1% of a sample, the rest from
  the native genome, and the native genome alone (`variant000`); 2 x 150; 60 times the genome. 10 samples a part.
- **Part C**: the native genome's read pairs at the same shares, the rest from the lacking genome, and the lacking
  genome alone (`native000`); 2 x 150 and 2 x 100; 60 times the genome. 20 samples a part.

Sampling as in `mixtures_2026`: each genome and read profile has one pool in a fixed order, "n pairs" is its first
n, and the pairs of a sample are shuffled. Seed `20261207`. `build.py design WORK` then `build.py reads WORK`
rebuilds everything; `designs.sha256` and `mixtures.sha256` (of each file's uncompressed content) say whether a
rebuild is the same.

## What the truth is

For each sample and assay, by design: which product(s) the sample holds and the share of its read pairs drawn from
a genome holding each. In part B both versions are products of the assay (the variant's at its changed size). In
part C the long product is held by the native genome's share; the chance product of `L1000c` by every read pair's
genome (100%).

## What this data set does not say

- Reads from a model: even depth, no adapters, no fall of quality along a read. What real reads add is part A
  (`partR/shares_2026`).
- Two genomes of one species; the products are where the design put them, not where assays are.
- The chance site is one design (one substitution in each primer, 150 bp): it holds the case that blocked
  extension in `mixtures_2026` (pair B6), not every such case.
