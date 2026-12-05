# Beghain et al. 2018: the E. coli phylogroup PCRs on sequenced strains

> Beghain J., Bridier-Nahmias A., Le Nagard H., Denamur E., Clermont O. (2018) *ClermonTyping: an easy-to-use
> and accurate in silico method for Escherichia genus strain phylotyping.* Microbial Genomics 4:e000192.
> [doi:10.1099/mgen.0.000192](https://doi.org/10.1099/mgen.0.000192). Open access, Creative Commons
> Attribution 4.0.

The paper's Table S2 prints, for 334 *Escherichia* strains, the result **at the bench** of the quadruplex PCR
of Clermont et al. 2013 (*arpA*, *chuA*, *yjaA*, TspE4.C2: a `+` or a `-` for each) and of the group-specific
reactions, beside what the authors' own program finds in the genome. Only the bench columns are used here. It
is a level 2 data set ([protocol](../../PROTOCOL.md)): a published assay, strain by strain, on strains whose
reads are public under the same name.

## What was taken, and from where

| File here | From |
|---|---|
| `source/table_s2_strains.tsv` | Supplementary Table S2, as tab-separated text (`scripts/xlsx2tsv.py`), unchanged |
| `source/table_s1_primers.tsv` | Supplementary Table S1: the primers and the size of each product |
| `source/PRJEB20550_runs.tsv` | The ENA's list of the read sets of study PRJEB20550 (run, sample title, md5 of each file), fetched 2026-12-02 |

The supplement as downloaded (`mgen-4-192-s001.xlsx`): sha256
`032d6251ccec84b61a34254622dc363a2d4ea2157875fe665641ba81481da66a`.

## The reaction

From Clermont et al. 2013 (Environmental Microbiology Reports 5:58-65,
[doi:10.1111/1758-2229.12019](https://doi.org/10.1111/1758-2229.12019)): 30 cycles of 5 s at 94 °C and 20 s at
**59 °C** (quadruplex, group C) or **57 °C** (group E); 20 pmol of each primer in 20 µl (1 µM), 40 pmol for
the *arpA* primers; Taq polymerase in its supplier's buffer.

So the four quadruplex assays are given `ta=59`, `mix=quadruplex` and their published size; the group C
assay `ta=59`, the group E assay `ta=57`. The second run of the protocol uses `--oligo-conc 1000`.

## Which strains, and which are left out beforehand

`build.py` keeps a strain when Table S2 gives its bench result and exactly one read set of PRJEB20550 carries
its name (spaces, hyphens and leading zeros apart: `NILS 1` is `NILS01`). That is **196 strains**:
`runs.tsv`. `left_out.tsv` lists the other 138 with the reason:

- 124 have no read set under their name in that study (most are published complete genomes: they can be
  added as assemblies in a later record);
- 13 have a read set whose name ends in `x` (`ECOR-06x`), which the study does not explain;
- 1 has no bench result.

**Whether these reads are of the very culture that was typed is not stated** in the paper. The strains are
the authors' own collections, sequenced by them in this study, which is the best that is published.

## What is scored

- The quadruplex: 4 assays on 196 strains, 784 pairs, each a `+` or a `-` at the bench.
- The group C and group E reactions: Table S2 prints **the positives only** (they are run on some strains
  only, by the quadruplex result), so only those 17 pairs are scored, as laboratory positives.

A bench `+` is a band read on a gel. The table does not give its size: a product of another size than the
one published would have been read as it looked.

## Added 2026-12-03, after a review

- "124 … 13" above should read **122 and 15**: ECOR06 and ECOR08 have a read set ending in `x` and are filed
  in `left_out.tsv` as having none (`build.py` looks for `ECOR6X` where the study writes `ECOR06X`). No pair
  changes. Strain `042` is left out though a read set titled `O42` exists.
- **The paper marks four strains as discordant** (`#` in Table S2, which `build.py` strips): IAI17, IAI24,
  IAI42 and ECOR44. It reports the first sequencing of IAI17 as contaminated, and a longer *arpA* band in
  IAI42 with an IS*1* in it. IAI17, IAI24 and IAI42 are scored; ECOR44 has no read set under its name.
- **The group C and group E reactions** were, by Clermont's scheme, also run with a negative result on the
  strains of the profiles that call for them (49 and 15 strains). Table S2 does not print those, and they are
  not scored.
- The read sets "of 2 × 144" are of 144 or 147 bases.

## Added 2026-12-05: source and terms

- The article and its supplement are under CC BY 4.0 (Crossref, checked 2026-12-05). The ENA's list of read sets
  is public metadata. The cycling conditions are those of Clermont et al. 2013 (doi:10.1111/1758-2229.12019,
  the publisher's terms), stated here as facts, not copied.
