# insilicoPCR 3.0.0, sybr_conc300

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 44 | **80** missed | 0 |
| laboratory negative | **1** extra | 137 | 0 |

- Inclusivity agreement: 44 of 124, 35.5% (27.6 to 44.2)
- Exclusivity agreement: 137 of 138, 99.3% (96.0 to 99.9)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| CID1 | 1 / 4 | 27 / 0 | 0 | 0 |
| CID2 | 4 / 18 | 36 / 0 | 0 | 0 |
| FVR1 | 1 / 4 | 24 / 0 | 0 | 0 |
| FVR2 | 7 / 12 | 10 / 0 | 0 | 0 |
| HYPO | 10 / 11 | 10 / 1 | 0 | 0 |
| PCLA | 6 / 9 | 14 / 0 | 0 | 0 |
| TSC1 | 2 / 6 | 7 / 0 | 0 | 0 |
| TSC2 | 8 / 4 | 0 / 0 | 0 | 0 |
| TSC3 | 2 / 8 | 2 / 0 | 0 | 0 |
| TSC4 | 3 / 4 | 7 / 0 | 0 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime | 20 | 17 | 0 |
| F:3prime R:3prime | 13 | 71 | 0 |
| F:3prime R:other | 0 | 9 | 0 |
| F:3prime R:tm | 5 | 11 | 0 |
| F:other R:3prime | 0 | 1 | 0 |
| F:other R:other | 0 | 1 | 0 |
| F:tm | 7 | 1 | 0 |
| F:tm R:3prime | 6 | 18 | 0 |
| F:tm R:other | 0 | 2 | 0 |
| F:tm R:tm | 3 | 2 | 0 |
| R:3prime | 20 | 3 | 0 |
| R:tm | 6 | 1 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 2 | 6 | 0 |
| -10 to -5 | 5 | 0 | 0 |
| -5 to -2 | 8 | 0 | 0 |
| -2 to 0 | 1 | 0 | 0 |
| 0 to 2 | 14 | 1 | 0 |
| 2 to 5 | 15 | 0 | 0 |
| 5 to 10 | 14 | 0 | 0 |
| 10 or more | 1 | 0 | 0 |
| rejected by the 3' rule | 64 | 130 | 0 |
| Tm not reported | 0 | 1 | 0 |

