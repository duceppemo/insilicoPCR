# Kayama et al. 2021: 72 primer sets on 31 templates, read on a gel

> Kayama K., Kanno M., Chisaki N., Tanaka M., Yao R., Hanazono K., Camer G.A., Endoh D. (2021) *Prediction of
> PCR amplification from primer and template sequences using recurrent neural network.* Scientific Reports
> 11:7493. [doi:10.1038/s41598-021-86357-1](https://doi.org/10.1038/s41598-021-86357-1), PMC8021588.

**Held for one purpose**: to judge the call for products that the 3' rule alone refuses, decided on 2026-12-05
(see the [protocol](../../PROTOCOL.md), "Changes to this protocol"). It is a level 1 data set: synthetic
templates whose sequence is printed, a defined reaction, a measured outcome. **No version of the program had
been run on it when this was written.**

## The experiment

- **Templates**: 31 double-stranded DNAs of 396 to 481 bp, each a stretch of the 16S rRNA gene of one bacterial
  phylum (or group), made by overlap-extension PCR; 100,000 copies a reaction.
- **Primers**: 72 sets of 19-22 bases (Table 1), designed on the templates on purpose with high homology to
  the target template and low homology to the others, "ignoring some of the conventionally known annealing
  temperatures", for products of about 100 to 150 bp. Every set was run on every template: 2,232 reactions.
- **Reaction**: GoTaq Green Hot Master Mix (Promega), 0.5 µM of each primer, 2 min at 95 °C, then 33 cycles of
  30 s at 95 °C, 30 s at **56 °C**, 30 s at 72 °C, and 2 min at 72 °C; 1.5% agarose gel, ethidium bromide.
- **The result**: 1 when "the expected PCR band" was seen, 0 when not. The paper prints no size for each set.

A further 54 primer sets (Table 2) were run on the same templates, but the paper gives their results only as
totals (Table 5C: 79 positive, 1,595 negative); they are not used.

## What was taken, and from where

| File here | From |
|---|---|
| `source/gel_results.tsv` | The result of each set on each template (72 rows, 31 columns), read by `ReadResults.java` from the pictures of Tables 4 and 7A |
| `truth.tsv` | The same, one row for each pair, made by `build.py` |

`build.py fetch` downloads the full text (Europe PMC), Supplementary Information 1 and the two pictures
(PubMed Central) and checks each against its sha256; `build.py build` writes the primer file (each set at
`ta=56`; no `size=`, since none is printed) and the 31 templates into a work folder. The templates and the
primers are not kept here.

**Reading the results from pictures.** The paper prints the 2,232 results twice, both times as pictures: Table
4 as a 0 or a 1 in each cell, Table 7A as a colour (the result with the network's prediction). `ReadResults.java`
reads the digit by its shape and the colour by the nearest of the four, and writes the table only if the two
agree on every cell and the colours add up to the paper's Table 5A (312 + 242 positive, 197 + 1,481 negative).
They agree on all 2,232. The digit reader's rule (a 1 is at most 3 pixels wide and shows two strokes on at most
one line) was set while comparing the two readings; the first rows were also checked by eye.

## Notes

- Template 1 holds one `W` (A or T), as printed.
- Positive pairs cluster by set: some sets amplify nearly every template (set 1: 30 of 31), many none. Pairs of
  one set are not independent, and the record reports by set too.
- The reaction's Mg2+ and dNTP are those of the commercial mix and are not printed; they are left at the
  program's defaults.

## Source and terms

The article and its supplementary information are under CC BY 4.0 (Crossref and Europe PMC, checked
2026-12-05). `source/gel_results.tsv` is this repository's reading of its Tables 4 and 7A.
