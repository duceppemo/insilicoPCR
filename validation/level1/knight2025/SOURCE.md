# Knight et al. 2025: changed templates of 15 SARS-CoV-2 assays

> Knight et al. (2025) *Scientific Reports*. [doi:10.1038/s41598-025-98444-8](https://doi.org/10.1038/s41598-025-98444-8).
> Open access, Creative Commons Attribution 4.0.

The authors took 15 public SARS-CoV-2 real-time assays and 228 sets of changes seen under their primers and
probes in circulating genomes, had each changed template made as synthetic DNA, and ran every one with the
unchanged template beside it. It is a level 1 data set ([protocol](../../PROTOCOL.md)): the sequence of every
template is printed, so a result says something about the rule that accepts a site and nothing else.

## What was taken, and from where

| File here | From | Changed? |
|---|---|---|
| `source/template_details.tsv` | Supplementary File 1, sheet "Template Details" | No: the sheet as tab-separated text (`scripts/xlsx2tsv.py`) |
| `source/experiment_results.tsv` | Supplementary File 1, sheet "Full Experiment Result" | No |
| `oligos.tsv` | Table 1 of the paper | Typed from it; the names the sheets use for each assay were added |

Supplementary File 1 as downloaded: sha256
`f9f917c27c3a5462a21e9c40ff7906a8bdd83737585a931ab7ecd0d43fd329d9`.

## The reaction

One protocol for every assay: TaqPath 1-Step RT-qPCR Master Mix, CG; primers 900 nM, probes 250 nM
(5' FAM, ZEN, 3' Iowa Black FQ); 45 or 50 cycles of denaturation at 95 °C and **30 s at 55 °C**. Templates at
50, 500, 5,000 and 50,000 copies per reaction, three reactions each; the sheet gives the mean Ct, or `ND`.
The master mix's Mg2+ is not published.

So the assays are given `ta=55`. The second run of the protocol uses `--oligo-conc 900`.

## How a template gets its class

`build.py` applies the protocol's three classes to each template:

- the Ct of the unchanged template is that of **the same experiment** (the sheet's `Study ID`) when the
  experiment ran one, and otherwise the mean of the assay's control runs (29 experiments have no control row);
- a template run in two experiments (five are) is scored when both give the same class, and is `impaired`
  otherwise;
- **an empty cell is read as not detected.** The FDA series (the CDC N1 and N2 assays) never write `ND` and
  leave nine cells empty, all at the two lowest amounts.

Five templates are listed twice in the first sheet, identically; they are one template each. That leaves 223
changed templates, and 15 unchanged ones.

**The unchanged template is rebuilt, not printed.** The sheets print only the changed templates. An assay's
unchanged template here is one of its printed templates with each site replaced by the oligo itself (the
reverse primer and, where the probe lies on the other strand, the probe, as their complement). Bases between
the sites are left as printed.

## What the sheets do not settle

- The sheet's own columns of mismatch counts (`% MM P1` and the like) do not always agree with the printed
  sequence (the template `Mut` of BVP 501Y is printed without any difference and listed with two). The
  **printed sequence** is what is run; `truth.tsv` gives the differences counted from it, for information.
- Two of the BVP 501Y templates were run as RNA; the others, and every other assay, as DNA.
- The probe of BVP 501Y is 13 bases long.

## Files made

`truth.tsv` (kept here): one row for each template, with its class, its call, how many cycles late it was at
each amount, and the template as printed. The templates as FASTA files and the primer file are written into
the work folder given to `build.py`, and are not kept.
