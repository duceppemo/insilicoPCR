# Döring et al. 2019: 20 forward primers on 47 immunoglobulin gene templates

> Döring M., Kreer C., Lehnen N., Klein F., Pfeifer N. (2019) *Modeling the amplification of immunoglobulins
> through machine learning on sequence-specific features.* Scientific Reports 9:10748.
> [doi:10.1038/s41598-019-47173-w](https://doi.org/10.1038/s41598-019-47173-w). Open access, Creative Commons
> Attribution 4.0.

The authors cloned 47 human heavy-chain variable genes (leader, V region, the start of the constant region)
into plasmids, and ran each with 20 forward primers and one reverse primer, three times, with plain Taq
polymerase. Five people read each gel: a band, or none. It is a level 1 data set
([protocol](../../PROTOCOL.md)), with what Knight et al. lack: many reactions that gave nothing.

## What was taken, and from where

| File | From | Kept here? |
|---|---|---|
| `source/feature_matrix.csv` | figshare, [doi:10.6084/m9.figshare.6736232](https://doi.org/10.6084/m9.figshare.6736232) (CC BY 4.0): one row for each primer and template pair, with the gel call (`Experimental_Coverage`) | Yes, unchanged (sha256 `eb1b17ba…1a89f3`) |
| `Homo_sapiens_IGH_functional_exon_exp.fasta` | The authors' package, [openPrimeR](https://github.com/matdoering/openPrimeR), `inst/extdata/IMGT_data/templates/`: leader and V region of each allele of the experiment | No: it is IMGT's data. Download it; sha256 `d0ade18f661525338b75f309b40d39cbeffa214269d621335577d0367b846541` |

The reverse primer and the reaction are from the paper's methods.

## The reaction

25 µl with 2 U Platinum Taq, **0.2 µM** of each primer, 0.2 mM dNTP, **1.5 mM MgCl2**, 6% Kb extender; 25
cycles of 30 s at 94 °C, 30 s at **55 °C** (the 16 primers of Set 1, `Opt5_*`) or **57 °C** (the 4 primers of
Set 2, Tiller et al. 2008), and 55 s at 72 °C. Reverse primer in every reaction: `GGTTGGGGCGGATGCACTCC`. The
band expected is of 600 to 700 bp.

So each forward primer is an assay with that reverse primer, at `ta=55` or `ta=57`. The second run of the
protocol uses `--oligo-conc 200 --mg 1.5 --dntp 0.2`.

## The templates are rebuilt in part

The clones' full sequences are not published. A template here is:

1. the leader and V region of the allele, from the authors' file;
2. a fixed stretch of 60 bases standing in for what the clone holds next (D, J, the start of the constant
   region), which is not published;
3. the reverse primer's site, as its exact complement.

So **only the forward primer's site is the experiment's**. The reverse site is perfect in every template, as
in the clones (one constant region), and the size of a product means nothing here: no size is declared.

**Check that these are the sequences the authors analysed.** The matrix gives the number of mismatches of
each pair. Counted again here on the rebuilt templates (the fewest substitutions anywhere on the template),
it is the same for all 293 pairs with up to 7 mismatches. Above that the count here is lower in 279 of 536
pairs, by 1 to 4: with that many differences a primer has several equally poor places to lie, and the source
counts at the designed one. `truth.tsv` gives both counts.

## What is scored

829 pairs: 365 `Amplified`, 464 `Unamplified`. The paper started from 940 pairs and left out those with more
than 12 mismatches; the published matrix holds 829.

A band was read on a gel after 25 cycles from a plasmid: a strong template. **Pairs with 8 to 12 mismatches
gave a band in 99 of 537 cases.** Where in the clone the primer lay in those cases is not known, and the
clone holds sequence that is not published (the rest of the insert, the vector).

## Added 2026-12-03, after a review

- **The matrix is smaller than the paper's data set.** The paper analysed 908 pairs after its cut at 12
  mismatches (382 amplified); the published matrix holds 829 (365). The 79 others are not in it, and four
  primers (Opt5_11, 12, 15, 16) keep 17 to 23 of the 47 templates.
- "All 293 pairs … 279 of 536" above should read 292 and 537.
- `build.py` says of its spacer that it holds no primer site. It ends with the reverse primer's site, so each
  template holds that site twice and each positive pair shows two products. No call depends on it.
- The openPrimeR repository has moved from the address given above.

## Added 2026-12-05: source and terms

- The article is under CC BY 4.0 (Crossref, checked 2026-12-05). `source/feature_matrix.csv` is under CC BY 4.0
  by the DataCite record of doi:10.6084/m9.figshare.6736232.v1 (figshare's own API shows no licence for it).
