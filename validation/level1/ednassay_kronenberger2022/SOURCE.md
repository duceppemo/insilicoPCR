# Kronenberger et al. 2022 (eDNAssay): ten assays on templates of related species

> Kronenberger J.A., Wilcox T.M., Mason D.H., Franklin T.W., McKelvey K.S., Young M.K., Schwartz M.K. (2022)
> *eDNAssay: a machine learning tool that accurately predicts qPCR cross-amplification.* Molecular Ecology
> Resources 22:2994-3005. [doi:10.1111/1755-0998.13681](https://doi.org/10.1111/1755-0998.13681).

Ten assays for fish, crayfish and a turtle were run on synthetic templates carrying the sequence of 82 related
species, each differing from the primers and the probe as that species does: first the primers alone with
SYBR Green (262 pairs), then the primers with their probe (TaqMan). It is a level 1 data set
([protocol](../../PROTOCOL.md)): the templates differ from the oligos by many mismatches at once, as a
neighbouring species does, which is what an exclusivity test meets.

## What was taken, and from where

| File | From | Kept here? |
|---|---|---|
| `SYBR_training_data.csv`, `TaqMan_training_data.csv` | The authors' repository, [NationalGenomicsCenter/eDNAssay](https://github.com/NationalGenomicsCenter/eDNAssay) at commit `d89711f`: one row for each assay and template with `Amp` or `NoAmp` | No: the repository states no licence. sha256 `c0da3d15…9bb1fc6` and `e834e889…6bcb50b` |
| `oligos.tsv` | Table 1 of the paper: the ten assays' primers and probes | Yes |
| `accessions.txt` | The GenBank accession that begins each template's name in those files | Yes |
| `genbank.fasta` | Those 82 records, from NCBI (efetch, 2026-12-02; sha256 `40075d2b…fd202c`) | No |

## The reactions

From the paper's methods. Both chemistries: 10 min at 95 °C, then 45 cycles of 15 s at 95 °C and 1 min at
**60 °C**; 5,000 copies of template; three wells, and **a test is positive when at least one well amplifies**.

- Primers alone: SYBR Green PCR Master Mix, **300 nM** of each primer; melting curves checked.
- Primers with probe: TaqMan Environmental Master Mix 2.0, primers at each assay's own concentrations (100 to
  900 nM), probe at 250 nM. **Only the templates that had amplified with the primers alone were run again**;
  the others were taken as not amplifying.

So every assay is given `ta=60`. The second run of the protocol uses `--oligo-conc 300` for the primers alone.

## The probes carry a minor-groove binder

All ten probes are `FAM–…–MGB–NFQ`, of 17 to 21 bases. The program does not model a minor-groove binder: it
computes a probe's Tm from its bases alone, some 10 °C or more under what the probe holds at the bench. By the
protocol, a probe is given as its plain bases, the record says so, and the pairs are **also scored on their
primers alone**.

## The templates

The templates were synthetic DNA of each species' sequence over the assay. A template here is the whole
GenBank record named for it (504 to 16,598 bases).

**Check that these are the sequences the authors analysed.** Their table gives the number of mismatches
between the two primers and each template. Counted again here on the GenBank records, it is the same for all
262 pairs.

## What is scored

- `truth_sybr.tsv`: the 262 pairs run with the primers alone: 124 amplified, 138 did not.
- `truth_taqman.tsv`: the 130 pairs that were run with a probe (the 124 that amplified with the primers, and 6
  the primer table does not hold): 59 amplified, 71 did not. The 138 pairs that were not run with a probe are
  not in it.

## Added 2026-12-03, after a review

- **The paper's testing set is left out**: six more assays, run on genomic DNA from tissue, whose tables carry
  no accession. Only the training set, on synthetic templates of known sequence, is level 1.
- `truth_sybr.tsv` and `truth_taqman.tsv` are built from the authors' CSV files (call and mismatch counts for
  each pair), which are not kept here.
- AP011276.1 has an `N` under the reverse primers of HYPO and CID2; the template made for the bench had a base.

## Added 2026-12-05: source and terms

- The article is under the publisher's (Wiley) terms, not an open licence (Crossref, checked 2026-12-05). The
  authors' repository states no licence (GitHub, checked 2026-12-05). None of their files is kept here: the
  truth tables hold, for each assay and template, the `Amp` or `NoAmp` call of their CSV files at commit
  `d89711f`, with this program's own columns; `oligos.tsv` holds the sequences of the paper's Table 1.
