# Part R: real read sets mixed at known shares, chosen by fixed rules (Phase 0 of the FASTQ rework, part A)

No paper: this data set is made here, from public read sets. It is the data on which the rework of the share of a
product in reads (and of the extension default) is settled and judged. Written 2026-12-07, **before any of its
mixtures was run** by insilicoPCR. The plan it follows was approved on 2026-12-07, with two answers of the same day
(below); the [protocol](../../PROTOCOL.md)'s addition of that date says how it is scored.

It replaces [`mixtures_2026`](../mixtures_2026/SOURCE.md) for this purpose, and is built to avoid what went wrong
there: read sets taken as pure that held another strain's product, a share that could not be told apart from
depth, a read set in both parts, and no written rule for choosing the read sets.

Source and terms: the *E. coli* read sets are those of [`level2/ecoli_beghain2018`](../../level2/ecoli_beghain2018/SOURCE.md)
(ENA PRJEB20550, open data); the *Brucella* read sets are public runs of ENA, listed in `sources.tsv` with their md5.

## The rules, fixed before any read set was looked at for this purpose

A strain is used when:

- **(a)** its species or group is the one its source gives, and an independent classification agrees: for
  *E. coli* the phylogroup of the bench and the one by Mash in Table S2 of Beghain et al. 2018; for *Brucella* the
  species the run is filed under in ENA and the one BrucellaID gives (Mash distance to 429 references, nine-locus
  MLST);
- **(b)** its read set passes the **purity check** for every product of the other strain of its pair (below);
- **(c)** its depth is at least 60 times its genome; and it holds the 1,000,000 read pairs that series T takes of a
  strain alone.

Candidates are taken in run accession order until a part is full; every candidate looked at is listed with the
reason it was kept or refused (`candidates_E.tsv`, `candidates_B.tsv`).

**The purity check** (`purity_E.tsv`, `purity_B.tsv`), independent of insilicoPCR: for a product held by one strain
of a pair, the 31-mers of the product's sequence (from that strain's assembly) that are not in the other strain's
assembly; the other strain's read set is pure for that product when no read holds two of them (BBDuk 40.04,
`k=31 mm=f rcomp=t minkmerhits=2`). The product's place in its strain's assembly is taken from a run of
insilicoPCR on the assembly (3.0.0 for *E. coli*, the level 2 record's run; 3.1.2 for *Brucella*); that run says
where to look, the check itself does not use it.

**What the check found.** For *E. coli*, 170 of the 359 checks found such reads: most 2 to 10 in millions (at most
1,458), as libraries of one sequencing study bleed into each other. A strain of a pair with such reads is not used
in that pair; the next candidate is tried.

## The pairs (`pairs_E.tsv`, `pairs_B.tsv`)

**Set E, *E. coli*** (12 pairs: 6 settle, 6 judge). Minors from the read sets of 2 x 144 bases (67 to 163x), majors
from those of 2 x 147 (269 to 907x; a major needs 270x, below). The major's reads are cut to 144 bases. A pair is
the next minor in accession order with the first unused major such that the minor holds a quadruplex product
(*arpA*, *chuA*, *yjaA*, TspE4.C2) the major does not, by the bench, and both pass (b). Each strain is in one pair.
Pairs alternate settle, judge. Of the 196 read sets, 108 pass (a) and (c) (76 minors, 32 majors); refused: 80 for
their read length (2 x 94 and 2 x 244, too shallow), 6 whose bench-positive product the assembly run does not place
once, one whose two phylogroups differ, one major under 270x.

**Set B, *Brucella*** (7 pairs: 4 settle, 3 judge). Kinds, minor in major: *B. suis* in *B. abortus*, *B. suis* in
*B. melitensis*, *B. abortus* in *B. melitensis*, *B. melitensis* in *B. abortus*, the settle pair of each kind
before its judge pair. Candidates: ENA runs of the three species, paired Illumina WGS, reads of at least 240 bases
on average, at least 60x (snapshot of ENA's search of 2026-12-06, `ena_snapshot_B.tsv`). For each, in order: its
files (md5 of ENA), BrucellaID, SKESA, insilicoPCR 3.1.2 on the assembly (exactly one product of its own species'
assay, none of another's). 95 candidates looked at: 14 used, 75 under 1,000,000 read pairs, 4 whose reads hold
the other species' product, and one filed under *B. melitensis* that BrucellaID calls *B. suis* (ERR2993138).

**The missing pair** (maintainer's answer of 2026-12-07: keep 7 pairs). The judge part has no *B. suis* in
*B. melitensis* pair: four *B. suis* read sets hold 1,000,000 read pairs, three are used, and the fourth
(SRR5207335) holds 2 reads of the *B. melitensis* product. The other eight *B. suis* sets (73 to 99x) have 400,000
to 545,000 pairs.

Within a *Brucella* pair, both read sets are cut to the shorter of their longest reads (`cut` in `design.tsv`).

**Read sets also in `mixtures_2026`.** Nine *E. coli* read sets of this set were in `mixtures_2026`:
ERR1949074 (E01, settle; was E8, judge), ERR1948974 (E02, judge; was E2, settle), ERR1948983 (E04, judge; was E1,
settle), ERR1948987 (E05, settle; was E3, settle), ERR1949019 (E06, judge; was E7, judge), ERR1949020 (E07, settle;
was E7, judge), ERR1948988 (E08, judge; was E4, judge: the major of the *arpA* extension case that record
describes; here its pair is about *chuA* and TspE4.C2), ERR1949106 (E10, judge; was E8, judge), ERR1948968 (E11,
settle; was E5, judge). No *Brucella* read set was. The rules do not exclude them; what `mixtures_2026` showed of
them is in its record, and the rework was not settled on them.

## The mixtures (`design.tsv`, `truth.tsv`; built by `build.py`)

Two series for each pair (amendment of 2026-12-07):

- **T, total fixed**: 1,000,000 read pairs, the minor at 100, 70, 50, 30, 20, 10, 5, 2 and 1% of them, and the
  major alone (`T000`). Share and depth move together, as in `mixtures_2026`.
- **D, the minor's depth fixed**: the minor at 30 times its genome, and the major added to make 70, 50, 30, 20 and
  10%; and the minor alone at 30x (`D100`). A major needs 270x for 10%; shares under 10% are in series T only.

304 samples: 192 of set E, 112 of set B. Sampling as in `mixtures_2026`: each read set has one fixed order of its
read pairs, "n pairs" is the first n of it, so no read is used twice in a sample; the pairs of a sample are
shuffled. Seed `20261207`. `mixtures.sha256` gives the checksum of each file's uncompressed content.

## What the truth is (`truth.tsv`)

For each sample and assay: the share of its read pairs drawn from a strain that holds the product (by the bench for
*E. coli*, by the species for *Brucella*: `Bru_genus` in all, BA in *B. abortus*, BM_10 in *B. melitensis*, BS in
*B. suis*), its role in the pair (`minor-only`, `major-only`, `both`, `neither`), and whether it is scored. Every
product a pair is about passed the purity check, so every unit is scored. The shares are shares of read pairs; the
two strains are taken to hold the locus once, at the depth of the rest of their genome.

## What this data set does not say

- *Brucella* species are a classification (Mash and MLST), not a bench result; *E. coli* products are the bench's.
- The purity check sees reads of the other strain's product only where the two differ: a product identical in
  both strains has no 31-mer to look for (none of the pairs is about such a product).
- Seven *Brucella* pairs, three in the judge part, and one assay a species: few units carry each line of a table.
