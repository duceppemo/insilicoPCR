# insilicoPCR 3.0.0, taqman_primers_alone

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 32 | **27** missed | 0 |
| laboratory negative | **16** extra | 55 | 0 |

- Inclusivity agreement: 32 of 59, 54.2% (41.7 to 66.3)
- Exclusivity agreement: 55 of 71, 77.5% (66.5 to 85.6)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| CID1 | 1 / 1 | 3 / 0 | 0 | 0 |
| CID2 | 1 / 2 | 16 / 3 | 0 | 0 |
| FVR1 | 1 / 0 | 4 / 0 | 0 | 0 |
| FVR2 | 4 / 2 | 10 / 3 | 0 | 0 |
| HYPO | 5 / 7 | 5 / 4 | 0 | 0 |
| PCLA | 3 / 1 | 8 / 3 | 0 | 0 |
| TSC1 | 2 / 3 | 4 / 0 | 0 | 0 |
| TSC2 | 7 / 2 | 2 / 2 | 0 | 0 |
| TSC3 | 5 / 6 | 2 / 1 | 0 | 0 |
| TSC4 | 3 / 3 | 1 / 0 | 0 | 0 |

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
| P:tm R:3prime | 1 | 2 | 0 |
| R:3prime | 5 | 11 | 0 |
| R:tm | 5 | 2 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 0 | 2 | 0 |
| -10 to -5 | 1 | 4 | 0 |
| -5 to -2 | 5 | 3 | 0 |
| -2 to 0 | 2 | 0 | 0 |
| 0 to 2 | 7 | 12 | 0 |
| 2 to 5 | 11 | 3 | 0 |
| 5 to 10 | 13 | 1 | 0 |
| 10 or more | 1 | 0 | 0 |
| rejected by the 3' rule | 19 | 46 | 0 |
| Tm not reported | 0 | 0 | 0 |

