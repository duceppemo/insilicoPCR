# Part R: real read sets mixed at known shares, chosen by fixed rules (Phase 0 of the FASTQ rework, part A)

No paper: this data set is made here, from public read sets. It is the data on which the rework of the share of a
product in reads (and of the extension default) is settled and judged. Written 2026-12-07 and revised on
2026-12-08 after a review by five readers, **before any of its mixtures was run** by insilicoPCR. The plan it follows
was approved by the maintainer on 2026-12-06, with series D answered the same day and the other answers on
2026-12-07 (below); the [protocol](../../PROTOCOL.md)'s additions of 2026-12-07 and 2026-12-08 say how it is
scored.

It replaces [`mixtures_2026`](../mixtures_2026/SOURCE.md) for this purpose, and is built to avoid what went wrong
there: read sets taken as pure that held another strain's product, a share that could not be told apart from
depth, a read set in both parts, and no written rule for choosing the read sets.

Source and terms: the *E. coli* read sets are those of [`level2/ecoli_beghain2018`](../../level2/ecoli_beghain2018/SOURCE.md)
(ENA PRJEB20550, open data); the *Brucella* read sets are public runs of ENA, listed in `sources.tsv` with their md5.
`sources.tsv` is the `sources_E.tsv` that `select_ecoli.py` writes, then the rows of the `sources_B.tsv` that
`select_brucella.py` writes: what `build.py` needs of each read set used.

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
`k=31 mm=f rcomp=t minkmerhits=2`). BBDuk flags both reads of a pair when either holds them, and the tables give its
count of reads: every count is twice the read pairs ("2 reads" is one read pair).
The product's place in its strain's assembly is taken from a run of insilicoPCR on the assembly (3.0.0 for
*E. coli*, the level 2 record's run; 3.1.2 for *Brucella*); that run says where to look, the check itself does not
use it.

**What the program has seen.** Those runs on the assemblies also chose strains: an *E. coli* strain whose
bench-positive product the run does not place once is refused, and a *Brucella* candidate is kept only when its
assembly gives exactly one product of its own species' assay and none of another's (the run used the primers of
`mixtures_2026`, the same oligos without `size=`; it counts every product of the assay, and every one was of the
designed pair, its probe detected). The strains are therefore ones whose assembly the program already calls as their
source does. Release 3.0.0 has also run each *E. coli* read set of set E whole (the level 2 record of 2026-12-02);
no *Brucella* read set and no mixture has been run.

**What the check found.** For *E. coli*, 160 of the 344 checks the selection made found such reads: 145 of them 5
read pairs or fewer, at most 729, as libraries of one sequencing study bleed into each other. When either read set
of a would-be pair holds such reads for a product of the other strain, the pair is not made and the next major is
tried. (`select_ecoli.py` keeps the checks it ran in a cache between runs; `purity_E.tsv` lists only those the final
selection consulted, in its order.)

## The pairs (`pairs_E.tsv`, `pairs_B.tsv`)

**Set E, *E. coli*** (12 pairs: 6 settle, 6 judge). Minors from the read sets of 2 x 144 bases, majors from those
whose first read is 144 bases and second 150 (147 on average, as the run table gives it: `read_length` of these
sets in `sources.tsv`; a major needs 270x, below); the major's second reads are cut to 144 bases. The read sets used
are 97 to 161x (minors) and 312 to 680x (majors). A pair is the next minor in accession order with the first unused
major such that the minor holds a quadruplex product (*arpA*, *chuA*, *yjaA*, TspE4.C2) the major does not, by the
bench, and both pass (b). Each strain is in one pair. Pairs alternate settle, judge. Of the 196 read sets, 108 pass
(a), (c) and the placement of their products in their assembly (76 minors, 32 majors); refused: 80 for their read
length (2 x 94 and 2 x 244, too shallow), 6 whose bench-positive product the assembly run does not place once, one
whose two phylogroups differ, one major under 270x. Of the 76 minors, 18 were looked at: 12 are used, and six found
no major they could be paired with (ERR1949101, ERR1949102, ERR1949103, ERR1949108, ERR1949109, ERR1949110).

**Set B, *Brucella*** (7 pairs: 4 settle, 3 judge). Kinds, minor in major: *B. suis* in *B. abortus*, *B. suis* in
*B. melitensis*, *B. abortus* in *B. melitensis*, *B. melitensis* in *B. abortus*, the settle pair of each kind
before its judge pair. Candidates: ENA runs of the three species, paired Illumina WGS, reads of at least 240 bases
on average, at least 60x (snapshot of ENA's search of 2026-12-06, `ena_snapshot_B.tsv`), in run accession order (by
prefix, then by number: SRR5207304 before SRR23826889). For each, in order: its files (md5 of ENA), BrucellaID,
SKESA, insilicoPCR 3.1.2 on the assembly (exactly one product of its own species' assay, none of another's). A
major also needs, at the pair's cut (below), the read pairs that series D takes at 10%. 50 candidates looked at: 14
used, 32 under 1,000,000 read pairs, 3 whose reads hold the other species' product (SRR5207335 and SRR3096431:
BM_10; ERR2993133: BA), and one filed under *B. melitensis* that BrucellaID calls *B. suis* (ERR2993138). One major
(SRR3096418) held too few read pairs for the minor of B02, whose reads are 251 bases long, and is the major of B06.
In `candidates_B.tsv`, `read_length` is ENA's mean and `depth` is over the assembly's length (over 3.3 Mb for a run
never assembled); in `sources.tsv`, `read_length` is the longest of the first 10,000 reads, which sets the cut.
ENA lists some read sets twice, under an ERR and an SRR accession (four of the read sets used have such a twin:
ERR2993141, ERR2993149, ERR2993136, ERR2993139); no twin of a used read set is used. The scripts do not look for
twins: none was tried because the ERR accession of each comes first in the order and the choice stopped before the
SRR one (the twin of ERR2993133, refused for BA reads, is SRR4436577, never reached). The *B. abortus* majors of
B02 and B07 (judge), SRR3096426 and SRR3096433, are two isolates of one study, place and year (ENA samples
B11-0249 and B11-0256, Wyoming, 2010), with assemblies of the same length; Mash (1,000 hashes) finds no distance
between them, nor between them and the settle major of B06 (SRR3096418, B11-0147, 2006), as *B. abortus* varies
little. They may be near-clones; no isolate is in both parts.

A read set whose reads hold the other species' product is refused as a whole, not only for that pair: it is not
tried again in a later kind, where the product checked would be another one. This is stricter than rule (b), and it
was fixed before any pair was made.

**The missing pair** (maintainer's answer of 2026-12-07: keep 7 pairs). The judge part has no *B. suis* in
*B. melitensis* pair: four *B. suis* read sets hold 1,000,000 read pairs, three are used, and the fourth
(SRR5207335) holds one read pair of the *B. melitensis* product. The other eight *B. suis* sets
(73 to 99x) have 399,795 to 545,287 pairs.

**The third species** (`purity_third_B.tsv`, for the record, not a rule). Rule (b) looks only at the products a pair
is about. Each read set of a pair was also checked, the same way, for the product of the species neither strain
is. One holds it: the major of B02, SRR3096426, has 2 read pairs of the BM_10 product (one read of each holds it;
neither holds both primers). They come late in that read set's fixed order (pairs 1,295,754 and 1,629,422), so only
B02-D010, which takes 1,767,573 of its pairs, holds them. That one unit (B02-D010, BM_10) is left out of the scoring
and listed (protocol, addition of 2026-12-08; `scored` in `truth.tsv`).

Within a *Brucella* pair, both read sets are cut to the shorter of their longest reads (`cut` in `design.tsv`): 251
bases for B02, 301 for the others.

**Read sets also in `mixtures_2026`.** Nine *E. coli* read sets of this set were in `mixtures_2026`:
ERR1949074 (E01, settle; was E8, judge), ERR1948974 (E02, judge; was E2, settle), ERR1948983 (E04, judge; was E1,
settle), ERR1948987 (E05, settle; was E3, settle), ERR1949019 (E06, judge; was E7, judge), ERR1949020 (E07, settle;
was E7, judge), ERR1948988 (E08, judge; was E4, judge: the major of the *arpA* extension case of the
[3.0.0 record](../../results/2026-12-03_v3.0.0_partR_mixtures_2026/README.md); here its pair is about *chuA* and
TspE4.C2), ERR1949106 (E10, judge; was E8, judge), ERR1948968 (E11,
settle; was E5, judge). No *Brucella* read set was. The rules do not exclude them; what `mixtures_2026` showed of
them is in its record, and the rework was not settled on them.

## The mixtures (`design.tsv`, `truth.tsv`; built by `build.py`)

Two series for each pair (amendment of 2026-12-06):

- **T, total fixed**: 1,000,000 read pairs, the minor at 100, 70, 50, 30, 20, 10, 5, 2 and 1% of them, and the
  major alone (`T000`). Share and depth move together, as in `mixtures_2026`.
- **D, the minor's depth fixed**: the minor at 30 times its genome, and the major added to make 70, 50, 30, 20 and
  10%; and the minor alone at 30x (`D100`). A major needs 270x for 10%; shares under 10% are in series T only.

304 samples: 192 of set E, 112 of set B. Sampling as in `mixtures_2026`: each read set has one fixed order of its
read pairs, "n pairs" is the first n of it, so no read is used twice in a sample; the pairs of a sample are
shuffled. The samples of one pair are therefore nested, not independent: a smaller share's minor reads are among
a larger share's. Seed `20261207`; `build.py` (Python 3.13). `mixtures.sha256` gives the checksum of each file's
uncompressed content.

**Primers** (`primers_ecoli.fasta`, `primers_brucella.fasta`): the quadruplex of Clermont et al. 2013 as in
`mixtures_2026` (`size=` 400, 288, 211 and 152 bp, `ta=59`), and the Hoover panel with `size=` its published sizes
(genus 93, BA 75, BM_10 147, BS 102 bp, `ta=62`), so that the extension mode `target` acts on both sets.

## What the truth is (`truth.tsv`)

For each sample and assay: the share of its read pairs drawn from a strain that holds the product (by the bench for *E.
coli*, by the species for *Brucella*: `Bru_genus` in all, BA in *B. abortus*, BM_10 in *B. melitensis*, BS in *B.
suis*), its role in the pair (`minor-only`, `major-only`, `both`, `neither`), and whether it is scored. Every product a
pair is about passed the purity check, so every unit is scored but one: B02-D010, BM_10 (above). The shares are shares
of read pairs; the two strains are taken to hold the locus once, at the depth of the rest of their genome.

**The share scored** is the share of read pairs (`truth.tsv`), as the plan says. What the reads of a locus show is
nearer the share of the depth: each strain's bases over its genome (its assembly's length, an estimate), over the
sum of the two. The genomes of a pair differ by up to 8% (E08), and the reads of set B by length, so the two shares
differ by up to 2 points in set E (E08) and 3.3 in set B (B03 at 50%: 46.7%). `bases.tsv` gives the share of the
depth of every sample (`depth_share_minor`), and the record reports it beside the share scored.

**Shares of bases** (`bases.tsv`, written by the build; the column `depth_share_minor` was added after the logged
build, by the same `build.py` with that column, the mixtures unchanged, and every row was recomputed from the bases and
the genome sizes in review). Where the reads of a pair were trimmed to
uneven lengths, a share of read pairs is not a share of bases. The build counts the bases from each strain in every
sample, the minor's share of them and the minor's depth; the record can give the share against either. In set E
(reads of one length) the two agree. In set B, at 10% of read pairs the minor has 8.9 to 10.5% of the bases (B03
lowest, B04 highest), and series D's minor, planned at 30x from the cut, has 25.1 to 30.0x.

## What this data set does not say

- *Brucella* species are a classification (Mash and MLST), not a bench result; *E. coli* products are the bench's.
- The purity check sees reads of the other strain's product only where the two differ: a product identical in
  both strains has no 31-mer to look for (none of the pairs is about such a product).
- The purity check covers the products a pair is about. A unit whose product neither strain holds (`neither`) was
  checked only in set B (above); in set E it was not, and libraries of that study bleed into each other (160 of 344
  checks). A product reported for such a unit may come from such reads: the protocol has those units' numbers
  given apart. Two such units of the judge part are known to be near-calls of a strain's own reads, not of bleed:
  E12, *yjaA* (IAI17's reads extend to 2,918 bp) and E04, *chuA* (NILS11's reads hold the 288-bp product in 3 reads);
  by the program's rules neither is a product, and both stay scored (protocol, revised 2026-12-11).
- The strains were chosen partly on runs of insilicoPCR on their assemblies (above).
- Seven *Brucella* pairs, three in the judge part, and one assay a species: few units carry each line of a table.
