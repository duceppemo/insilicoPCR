# Kayama et al. 2021: 72 primer sets on 31 templates, read on a gel

> Kayama K., Kanno M., Chisaki N., Tanaka M., Yao R., Hanazono K., Camer G.A., Endoh D. (2021) *Prediction of
> PCR amplification from primer and template sequences using recurrent neural network.* Scientific Reports
> 11:7493. [doi:10.1038/s41598-021-86357-1](https://doi.org/10.1038/s41598-021-86357-1), PMC8021588.

**Held for one purpose**: to judge the call for products that the 3' rule alone refuses, decided on 2026-12-05
(see the [protocol](../../PROTOCOL.md), "Changes to this protocol"). It is a level 1 data set: synthetic
synthetic templates, made from oligos whose sequences are printed, a defined reaction, a measured outcome. **No version of the program had
been run on it when this was written.**

## The experiment

- **Templates**: 31 double-stranded DNAs, each a stretch of the 16S rRNA gene of one bacterial phylum (or
  group), made by overlap-extension PCR from ten oligos each (Supplementary Table 2); 100,000 copies a reaction.
  Supplementary Table 1 prints, for each, a stretch of a GenBank record (396 to 481 bp; the text says "435 to 481
  bases"): for 21 of the 31, it is not what the oligos make (below).
- **Primers**: 72 sets of 19-22 bases (Table 1), designed on the templates on purpose with high homology to
  the target template and low homology to the others, "ignoring some of the conventionally known annealing
  temperatures", for products of about 100 to 150 bp. Every set was run on every template: 2,232 reactions.
- **Reaction**: GoTaq Green Hot Master Mix (Promega), "0.5 µM primer" (read as of each primer), 2 min at 95 °C,
  then 33 cycles of
  30 s at 95 °C, 30 s at **56 °C**, 30 s at 72 °C, and 2 min at 72 °C; 1.5% agarose gel, ethidium bromide.
- **The result**: Table 4's caption: "Number 0: No PCR product, 1: PCR product can be confirmed" (the Results:
  "0 (no PCR amplification) or 1 (PCR product is visible)"). The methods, scoring the network, speak of "the
  expected PCR band". The paper prints no size for each set, and does not say whether a band of another size was
  scored 1: the protocol counts a product of any size, on the caption's words. (A product cannot be longer than
  its template: 435 to 481 bp as made.)

A further 54 primer sets (Table 2) were run on the same templates, but the paper gives their results only as
totals (Table 5C: 79 positive, 1,595 negative); they are not used.

## What was taken, and from where

| File here | From |
|---|---|
| `source/gel_results.tsv` | The result of each set on each template (72 rows, 31 columns), read by `ReadResults.java` from the pictures of Tables 4, 7A and 7B |
| `truth.tsv` | The same, one row for each pair, made by `build.py` |
| `template_differences.tsv` | For each template, how the one made from its oligos differs from the stretch Supplementary Table 1 prints |

`build.py fetch` downloads, into a download folder outside the repository, the full text (Europe PMC; checked by
the sha256 of the primer table taken out of it, `052cfc14…`), Supplementary Information 1 (`MOESM1.docx`,
`1bcb8947…`) and the three pictures (`Tab4.jpg` `c351a86b…`, `Tab7a.jpg` `3e423565…`, `Tab7b.jpg` `e8f74400…`; full
sha256 in `build.py`). `build.py build` writes the primer file (each set at `ta=56`; no `size=`, since none is
printed) and the 31 templates into a work folder. The templates and the primers are not kept here. The commands
are in `build.py`, run from the repository's root; `ReadResults.java` needs Java 11 or later.

**The templates as made.** Each template is built from its ten oligos of Supplementary Table 2, as
overlap-extension PCR makes it: the oligos alternate strands, and each joins the next where the end of one is the
start of the other (10 to 24 bases; every join is found in one way only, so no template is left out). For 10 of
the 31 the result is the printed stretch exactly; for 21 it is not (`template_differences.tsv`): longer at its
ends (template 6: 465 bp, printed 396), or with bases that differ inside (template 3: 70, template 17: 124, its
oligos named `candidateNC10_oe1` to `oe10`). The printed stretches are exactly the GenBank records' ranges; the
oligos were made from other sequences. What was amplified in the tube is what the oligos make, so the program is
given those (decided by the maintainer on 2026-12-05, before any run). Template 1 holds no `W` as made (the
printed stretch has one); template 27 holds an `R` (A or G), as its oligo is printed.

**Reading the results from pictures.** The paper prints the 2,232 results three times, all as pictures: Table 4
as a 0 or a 1 in each cell, Table 7A as a colour (the result with the network's prediction), Table 7B the same for
the cells kept by under-sampling, the others white. `ReadResults.java` reads the digit by its strokes (a 0 shows
two side by side on most of its rows, a 1 on one at most) and each colour by the nearest reference, and writes the
table only if: every picture has the size its grid was measured on; no cell is blank or between a 0 and a 1; the
digits and Table 7A agree on every cell; Table 7A's colours add up to the paper's Table 5A (312 + 242 positive,
197 + 1,481 negative); and every 1 is red or pink in Table 7B, every 0 blue, light blue or white. They agree on all
2,232. A reviewer read all 72 rows of Table 4 by eye, and the row colours of Table 4 (20 or more positives, one,
none) agree with the row totals. A grid shifted by a row or a column in all the pictures, recompressed copies and
scaled copies were tried: each either gives this table or stops with no file written.

## Notes

- **Sets 34 and 51 are the same primer pair** (`GCCAATACAAACAGTTGCAAAT`, `TACCAGCTCTCATAGTTTGACG`, named
  `aim_1758f`/`aim_1775r` and `ai2_1244_f`/`ai2_1244_r`), and the gel differs on 4 of the 31 templates (set 34
  positive on T24 only; set 51 on T9, T10, T24, T29, T30): the one measure of how far the gel repeats itself. Both
  are kept. 24 primers are shared by two or three sets; joined by a shared primer, the 72 sets are 47 groups.
- Positive pairs cluster by set: some sets amplify nearly every template (set 1: 30 of 31), many none. Pairs of
  one set are not independent, and the record reports by group of sets too.
- The reaction's Mg2+ and dNTP are those of the commercial mix and are not printed; they are left at the
  program's defaults (3 mM Mg2+), above what such mixes hold (about 1.5 to 2 mM): a site's Tm is then likely
  somewhat higher than in the tube.
- Table 4's caption says its pink rows have "more than 20" positives; set 5, pink, has 20, as both pictures show.
- Table 5B, as printed, swaps two cells against Table 7B (pink 174 and light blue 138); Table 5A agrees with
  Tables 4 and 7A, and is the one checked.

## Changed before any run, after a review (2026-12-05)

Five reviewers read this data set before any run. What changed: the templates are made from their oligos (they
were the printed stretches); `ReadResults.java` reads Table 7B too, takes a blank cell as an error (a blank cell
read as a 1 in two pictures, so a grid shifted alike in both passed the comparison), checks the pictures' sizes,
reads a digit by its strokes in a window a pixel wider (its rule had been set while comparing two readings, a
pixel from failing) and writes through a temporary file; `build.py` fetches the pictures from the address PubMed
Central redirects to, says so when a server answers with a page, checks every file before writing it, and checks
`gel_results.tsv` in full. The gel table itself is unchanged.

## Source and terms

The article and its supplementary information are under CC BY 4.0 (Crossref and Europe PMC, checked
2026-12-05). `source/gel_results.tsv` is this repository's reading of its Tables 4, 7A and 7B, and
`template_differences.tsv` its comparison of the paper's two Supplementary Tables.
