# Part R: read mixtures at known shares

No paper: this data set is made here, from public read sets. It is the part R of the
[protocol](../../PROTOCOL.md): what the program says of a product that only **a share** of the reads holds.

Two real read sets are mixed, read pair by read pair, at seven known shares. For each mixture the truth is
which strain each read pair came from, and nothing else. Written 2026-12-02, **before any mixture was run**.

## The read sets

`sources.tsv`: the 27 read sets, with their number of read pairs and the md5 of the two files.

- **Set E, *E. coli*** (16 strains). Read sets of [`level2/ecoli_beghain2018`](../../level2/ecoli_beghain2018/SOURCE.md),
  whose bench result for the quadruplex PCR is printed. Kept: strains with reads of 2 × 144 bases, whose four
  quadruplex reactions are called as at the bench both from the reads and from the assembly in the
  [record of 3.0.0](../../results/2026-12-02_v3.0.0_ecoli_beghain2018/README.md), and that are not in its list
  of differing pairs. Within a bench profile, strains were taken in the order of their run accession.
- **Set B, *Brucella*** (10 strains, and one case). Public read sets whose species is not the one they were
  submitted under: for each, a Mash distance and a nine-locus MLST both give the species written here
  (`curation/mislabelled_records.md` of the BrucellaID repository). The species is therefore **a
  classification, not a bench result**; the assays are those of
  [`level3/brucella_hoover2026`](../../level3/brucella_hoover2026/SOURCE.md) at `ta=62`, which tell
  *B. abortus*, *B. melitensis* and *B. suis* apart by a base at a primer's 3' end.
  `SRR642185`, itself a suspected mixture, is run whole as a described case and is not scored.

## The pairs

`pairs.tsv`: 14 pairs of a **major** and a **minor** strain, and why each was chosen.

- In each pair the minor has at least one assay that the major does not (`minor-only`). The other assays of
  the pair are carried along: `major-only` (present in the other 99 to 50% of the reads), `both`, `neither`.
- Set E covers three ways a strain can be without a product, read from the record's run on its assembly
  (`kind` in `truth.tsv`):
  - `none-accepted`: neither primer has a site that the rules accept (*chuA*, *yjaA*);
  - `one-refused-3prime`: one primer has an accepted site and the other's best site fails the 3' rule
    (TspE4.C2);
  - `one-refused-tm`: one primer has an accepted site and the other's best site is under the Tm needed
    (*arpA*).
- Set B has one kind, `other-species`: in the level 3 record, every assay of another species is refused by the
  3' rule alone.
- A strain is in one pair only in set E. In set B two read sets are in two pairs each (`ERR471315`,
  `SRR867711`): too few sets share a read length.

**What the data forced.** The two *B. melitensis* read sets have reads of 151 bases and no other species
does. In pairs B5 and B6 the *B. melitensis* reads are cut to their first 100 or 101 bases, the length of the
other strain's reads, so that a share of read pairs is also a share of bases. No other read is changed.

## The mixtures

`build.py` writes them; `design.tsv` lists the 124 samples, `truth.tsv` what each holds for each assay.

- **Shares of the minor:** 50, 30, 20, 10, 5, 2 and 1% of the read pairs, and the two strains alone at the
  same total (`pure-<run>`).
- **Total:** 1,000,000 read pairs; 500,000 in pairs B3 and B4, whose read sets are smaller. For *E. coli*
  that is 57-fold coverage, so 1% is about half a fold: at the lowest shares the minor's product may not be
  in the reads at all, and the tables must say "not seen" apart from "seen and not reported".
- **Sampling:** seed `20261202`. Each read set has one fixed random order of its read pairs, and "n pairs of
  a strain" is the first n of it, so each share holds the reads of every lower share. The pairs of a mixture
  are written in a shuffled order. `mixtures.sha256`, written by the build into the work folder, gives the
  checksum of each file's content.
- **The share that is true** is the share of read pairs. It is taken as the share of the product's locus too:
  the loci are single-copy, and the two strains' depth over them is assumed even.

## What is fixed beforehand, and what is not

- Fixed: `present` in `truth.tsv`. The minor's product is in the sample at every share above 0.
- **Not fixed: what the program should answer at a share.** The protocol does not say that 5% of a product
  is a positive. What is recorded for each (sample, assay) is the call, its group, the sizes, and the counts
  of reads the program gives (reads holding the product among the informative ones), and the tables set the
  call and that percentage against the true share.
- A product reported in a strain alone that does not have it would be a finding of its own.

## Settled on one part, judged on the other

The protocol asks that a rework of the share of a product in reads be settled on one part of the data and
judged on the rest. The parts are fixed here, by pair (`part` in `pairs.tsv`):

| Part | Set E | Set B |
|---|---|---|
| `settle` | E1, E2, E3 | B1, B3, B5 |
| `judge` | E4, E5, E6, E7, E8 | B2, B4, B6 |

Each kind of set E and each assay of set B has pairs in both parts. This first run, of 3.0.0 as published,
tunes nothing and reports both parts.

## What is run

```bash
python3 -I validation/partR/mixtures_2026/build.py $WORK --ecoli-reads $ECOLI_READS --brucella-reads $BRUCELLA_READS
$APP/run-insilicoPCR.sh -i $WORK/E/input -p $WORK/E/primers.fasta -o $WORK/E/out_primary -t 12
$APP/run-insilicoPCR.sh -i $WORK/B/input -p $WORK/B/primers.fasta -o $WORK/B/out_primary -t 12
```

Defaults throughout (`--read-min-fraction 0.3`, `--read-extension unreported`). The primer files are those of
the two data sets (the four quadruplex reactions; the four Hoover assays).

## Added 2026-12-03, after a review

- **Two read sets taken as pure were not.** BrucellaID's table of 2026-11-06 (insilicoPCR 0.10.1) already
  shows the *B. abortus* product in SRR651210 and SRR867711, the signal for which SRR642185 is set aside
  above. Pairs B1, B2 and B6 use them.
- No rule is given above for how the read sets of set B were chosen among those on disk; three *B. suis*
  sets on which 0.10.1 did not give BS alone were not counted.
- **The two parts share a read set**: ERR471315 is the minor of B2 (`judge`) and the major of B5 (`settle`).
- B4 mixes read sets of unlike length: 30% of its pairs is 27% of its bases.

## Added 2026-12-05: source and terms

- No paper. The read sets are public at the ENA and SRA; only their accessions, sizes and checksums are kept
  here.
