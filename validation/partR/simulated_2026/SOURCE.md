# Part R: reads simulated from designed genomes (Phase 0 of the FASTQ rework, parts B and C)

No paper: this data set is made here. It holds what real read sets cannot: a product in two versions at exact
shares (part B), and products longer than a read at exact shares, with a chance product of the same assay beside
them (part C). The plan it follows was approved by the maintainer on 2026-12-06; this version was made on 2026-12-07,
after a review by five readers, and revised on 2026-12-08 after a second review, **before any of its reads was run**
by insilicoPCR. The [protocol](../../PROTOCOL.md)'s additions of 2026-12-07 and 2026-12-08 say how it is scored.

Source and terms: the two genomes are public records of NCBI (GenBank U00096.3, BA000007.3); everything else is
made by `build.py` (Python 3.13).

## The genomes

| Part | Genome | sha256 of the FASTA as fetched |
|---|---|---|
| settle | *E. coli* K-12 MG1655, U00096.3 (4,641,652 bp) | `28a7167d…446b6152` |
| judge | *E. coli* O157:H7 Sakai, BA000007.3 (5,498,578 bp) | `2293b793…88ca1786` |

The split is by genome: every design below is made on both, in the same way, and nothing of the judge genome is
used to settle anything. (The plan said "by genome and insertion size"; with every size in both parts, the split
by genome alone keeps the judge part a whole second case.)

## The designs (`truth_design.tsv`, primers in `primers_settle.fasta`, `primers_judge.fasta`)

Each assay is a pair of 22-base primers taken from the genome itself at a locus of its own (`build.py`
`design_locus`): GC 50 to 60%, a G or C at the 3' end, no run of five, and a 3' 14-mer found once in the genome
on either strand; loci at least 5 kb apart. All at `ta=58`, each with `size=` its native product.

- **Part B, versions** (four assays, a native product of 150 bp each). The `variant` genome carries, at the
  middle of each product, an insertion of 50, 200 or 1,000 bp of random sequence (`V_ins50`, `V_ins200`,
  `V_ins1000`: products of 200, 350 and 1,150 bp) or a deletion of 60 bp (`V_del60`: 90 bp).
- **Part C, long products** (four assays): `L300`, `L1000`, `L4000` (products of 300, 1,000 and 4,000 bp) and
  `L1000c`, a second 1,000-bp product whose two primers also have a **chance site**: a 150-bp product planted at
  95% of the native genome (and at the same place, 6,300 bp earlier, in the lacking genome), each primer with one
  substitution, none in its first 4 or last 8 bases. The `lacking` genome has the spans of the four products
  deleted; the chance site is in both genomes.
- **Every assay's primers are in every genome**, and every assay has a product in every genome but the four `L`
  assays in the lacking genome, by design. The part-C assays have their products in both part-B genomes; the part-B
  assays have their native 150-bp products in both part-C genomes. A run on a sample uses all eight assays.

**A design check, on the genomes only.** insilicoPCR 3.1.2 (Linux ZIP, sha256 `8c456dbe…cf0c`) was run on the
eight designed genomes, not on any read, with each part's primers (`designcheck/` of the work folder). It shaped
the design three times, each disclosed here:

- the first design's chance site had two substitutions in each primer: the settle genome's site melted at 51.0 °C
  against the 53.0 °C needed, the judge genome's was accepted (that run is not kept). Both now have one;
- a substitution in the first bases of a primer was read as an unpaired 5' base; substitutions now avoid the first
  4 bases. The program still reads the settle site's forward primer as 0 mismatches and one unpaired 5' base;
- in the settle genome, `V_ins200`'s first locus also gave a 3,916-bp product of its primers (Tm 53.1 °C):
  `SKIP` in `build.py` passes over it, and the next locus was taken.

The final check: every product is found once, at its designed size, where it should be and nowhere else. **The
chance site's margins**: the Tm of its sites less the 53.0 °C needed is 10.6 (forward) and 1.7 °C (reverse) in the
settle genome, 8.8 and 4.7 °C in the judge genome. A rework that moves the Tm or the 3' rule can make the case
disappear: the record says so if it does.

## The reads (`design.tsv`, `mixtures.sha256`)

Simulated as the benchmark's `ReadSimulator` does (fragments drawn evenly along the genome from either strand, a read
from each end, 0.2% substitutions, quality `I`), on fragments short enough for the two mates of most pairs to overlap: 2
x 150 on 250 +- 25 bp, 2 x 100 on 170 +- 17 bp (by that model, 2.4% and 4.1% of the pairs do not overlap at all; 6.2% and
13.8% overlap by fewer than the 12 bases that `holders.tsv` takes as merged). A read's name ends in `.a` or `.b`: the genome it came
from (the program does not read the names; the record can count reads against the truth with them).

- **Part B**: the variant genome's read pairs at 100, 70, 50, 30, 20, 10, 5, 2 and 1% of a sample, the rest from
  the native genome, and the native genome alone (`variant000`); 2 x 150; 60 times the genome. 10 samples a part.
- **Part C**: the native genome's read pairs at the same shares, the rest from the lacking genome, and the lacking
  genome alone (`native000`); 2 x 150 and 2 x 100; 60 times the genome. 20 samples a part.

**What the reads hold** (`holders.tsv`, `products.tsv`; `build.py holders`). `products.tsv` gives every product of
each assay in each of the eight designed genomes, with its size and start, found by the exact sequence of its two
primers (the chance product by its own sequence). `holders.tsv` gives, for every sample, product and source genome,
the read pairs whose fragment spans the product, and those of them that hold it whole: in one read, or in two mates
that overlap by at least 12 bases. It replays the draws of each pool and checks every read pair it regenerates
against the pool. In the settle part, at 100% of their genome:

- part B: the 150-bp native products, 6 to 21 pairs; the 200-bp version 10, the 90-bp version 37; the 350 and
  1,150-bp versions none, in any sample: they can be found only from the mini-assembly or by extension, and have no
  share from reads (release 3.1.2 gives them no count: the "other version" it counts is that of a probe);
- part C: the 150-bp chance product, 12 to 18 pairs a sample at 2 x 150 and 3 to 5 at 2 x 100 (judge part: 15 to 21
  and 2 to 6); the 150-bp products of part B's assays 14 to 22 at 2 x 150 in the native genome (10 to 22 with the
  lacking genome) and 2 to 9 at 2 x 100; no pair holds a product of
  part C (300 bp and over) whole.

**One draw at each share.** With so few holding pairs, and the samples nested, the share among the pairs that hold a
version whole is a draw around the design share, often far from it: in the settle part, `V_del60` at 1% has 3
pairs of the 90-bp version against 21 of the native one (12.5%), and `V_ins50` at 50% has 4 against 3. The share of
part B is therefore compared with the share among the holding pairs (`holders.tsv`), with the design share beside
it (maintainer's answer of 2026-12-08); whether a version is present follows the design. In the judge part, from 1
to 10% no read pair even spans the 90 or the 200-bp version: those samples hold the variant only in reads that do
not reach across its locus.

Sampling as in `mixtures_2026`: each genome and read profile has one pool in a fixed order, "n pairs" is its first n,
and the pairs of a sample are shuffled; the samples of one part are therefore nested, not independent. Seed `20261207`.
`build.py design WORK`, then `build.py reads WORK` and `build.py holders WORK`, rebuilds everything; `designs.sha256`
and `mixtures.sha256` (of each file's uncompressed content) say whether a rebuild is the same; `truth_design.tsv`
has no checksum, the repository's copy is the one to compare (on 2026-12-08 only its note text changed).

## What the truth is

For each sample and assay, by design (`truth_design.tsv`, `design.tsv`): which product(s) the sample holds, at
which size, and the share of its read pairs drawn from a genome holding each. A unit is an assay and a product
size. In part B both versions are products of the assay: the native one in `100 - share`% of the read pairs, the
variant's in `share`%, and the share scored is the share among the read pairs that hold a version whole
(`holders.tsv`). In part C the long product is in the native genome's share; the 150-bp chance product of `L1000c`
is in every read pair's genome (100%), and is scored as its own unit; part B's genomes do not hold it (0%). The
products of the part C assays are in both genomes of part B, those of the part B assays (150 bp) in both genomes of
part C (`products.tsv`). `holders.tsv` has no row for a product a genome lacks (the chance product in part B, the `L`
products in the lacking genome): read it as 0 pairs.

## What this data set does not say

- Reads from a model: even depth, no adapters, no fall of quality along a read. What real reads add is part A
  (`partR/shares_2026`).
- Two genomes of one species; the products are where the design put them, not where assays are.
- The chance site is one design (one substitution in each primer, 150 bp). It is an analogue of the case of
  `mixtures_2026` pair B6 (a short product, held whole by reads, beside a product found by extension), not that
  case: there the short read product was the assay's own at 147 bp.
