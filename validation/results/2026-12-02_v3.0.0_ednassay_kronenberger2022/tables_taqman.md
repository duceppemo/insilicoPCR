# insilicoPCR 3.0.0, taqman

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 11 | **48** missed | 0 |
| laboratory negative | **0** extra | 71 | 0 |

- Inclusivity agreement: 11 of 59, 18.6% (10.7 to 30.4)
- Exclusivity agreement: 71 of 71, 100.0% (94.9 to 100.0)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| CID1 | 1 / 1 | 3 / 0 | 0 | 0 |
| CID2 | 1 / 2 | 19 / 0 | 0 | 0 |
| FVR1 | 1 / 0 | 4 / 0 | 0 | 0 |
| FVR2 | 1 / 5 | 13 / 0 | 0 | 0 |
| HYPO | 2 / 10 | 9 / 0 | 0 | 0 |
| PCLA | 0 / 4 | 11 / 0 | 0 | 0 |
| TSC1 | 0 / 5 | 4 / 0 | 0 | 0 |
| TSC2 | 3 / 6 | 4 / 0 | 0 | 0 |
| TSC3 | 1 / 10 | 3 / 0 | 0 | 0 |
| TSC4 | 1 / 5 | 1 / 0 | 0 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime | 8 | 12 | 0 |
| F:3prime R:3prime | 3 | 11 | 0 |
| F:3prime R:tm | 0 | 5 | 0 |
| F:tm | 3 | 4 | 0 |
| F:tm R:3prime | 2 | 5 | 0 |
| F:tm R:tm | 0 | 3 | 0 |
| P:tm | 21 | 16 | 0 |
| P:tm R:3prime | 1 | 2 | 0 |
| R:3prime | 5 | 11 | 0 |
| R:tm | 5 | 2 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 4 | 17 | 0 |
| -10 to -5 | 5 | 5 | 0 |
| -5 to -2 | 14 | 3 | 0 |
| -2 to 0 | 6 | 0 | 0 |
| 0 to 2 | 8 | 0 | 0 |
| 2 to 5 | 3 | 0 | 0 |
| 5 to 10 | 0 | 0 | 0 |
| 10 or more | 0 | 0 | 0 |
| rejected by the 3' rule | 19 | 46 | 0 |
| Tm not reported | 0 | 0 | 0 |

