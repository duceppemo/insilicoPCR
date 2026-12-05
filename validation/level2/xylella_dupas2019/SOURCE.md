# Dupas et al. 2019: six Xylella fastidiosa real-time assays on sequenced strains

> Dupas E., Briand M., Jacques M.-A., Cesbron S. (2019) *Novel tetraplex quantitative PCR assays for
> simultaneous detection and identification of Xylella fastidiosa subspecies in plant tissues.* Frontiers in
> Plant Science 10:1732. [doi:10.3389/fpls.2019.01732](https://doi.org/10.3389/fpls.2019.01732). Open access,
> Creative Commons Attribution 4.0.

Table 1 of the paper gives, for 69 strains (39 *X. fastidiosa*, 30 other bacteria), the mean Ct of each of six
probe assays run alone, or `na` for no signal: one assay for the species (XF) and one each for the subspecies
*fastidiosa* (XFF), *fastidiosa* in the wide sense (XFFSL), *multiplex* (XFM), *morus* (XFMO) and *pauca*
(XFP). It is a level 2 data set ([protocol](../../PROTOCOL.md)).

## What was taken, and from where

| File here | From |
|---|---|
| `source/table_1_strains.tsv` | Table 1, from the paper's full text at Europe PMC (PMC6951419), as tab-separated text |
| `source/table_3_primers.tsv` | Table 3: primers, probes and product sizes |
| `assemblies.tsv` | NCBI's list of *X. fastidiosa* assemblies with their strain names, queried 2026-12-02 |

## The reaction

40 cycles of 15 s at 95 °C and 30 s at **60 °C**. The probes carry a dye and a BHQ quencher, nothing else. The
primer concentrations were set assay by assay and are not used: there is no second run for this data set.

## Which strains

A strain is kept when an assembly is filed at NCBI **under its own name** (`CFBP 8416` and `CFBP8416` are one
name). That is 19 of the 39 *X. fastidiosa* strains. Where several assemblies carry the name, the most
complete is taken, then the RefSeq copy, then the most recent: `assemblies.tsv`.

The other 20 *X. fastidiosa* strains and the 30 strains of other bacteria are left out: no assembly was looked
for under another name of theirs. So this record has **no pair outside the species**: its negatives are other
subspecies, which is the harder case.

**Whether an assembly is of the very culture that was tested is not stated.** The CFBP is the collection the
authors work beside, and several of these genomes were sequenced by the same group.

## What is scored

19 strains by 6 assays, 114 pairs: 45 with a Ct (17.0 to 24.6), 69 with `na`. The paper reports no
unexpected result among them.

## Added 2026-12-03, after a review

- **Correction.** The statement above that the primer concentrations were set assay by assay is wrong. The
  paper gives one optimised reaction, 575 nM primers and 200 nM probes, and says its Table 1 was run with it.
  The second run of the protocol (`--oligo-conc 575`) was made on 2026-12-03 and is in the record.
- The assays were designed on 58 genomes of this group, and the paper reports their agreement in silico
  before the bench. The strains are therefore ones the assays were made on or against.
- XFMO has no positive pair: CFBP 8084, its only positive strain, is left out.

## Added 2026-12-05: source and terms

- The article is under CC BY 4.0 (Crossref, checked 2026-12-05); the two tables in `source/` are its Tables 1
  and 3.
