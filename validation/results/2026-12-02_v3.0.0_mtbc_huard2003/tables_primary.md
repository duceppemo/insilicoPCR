# insilicoPCR 3.0.0, primary

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 74 | **7** missed | 2 |
| laboratory negative | **0** extra | 44 | 4 |

- Inclusivity agreement: 74 of 81, 91.4% (83.2 to 95.8)
- Exclusivity agreement: 44 of 44, 100.0% (92.0 to 100.0)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| 16S | 10 / 0 | 0 / 0 | 0 | 0 |
| IS1081 | 7 / 0 | 3 / 0 | 0 | 0 |
| IS1561 | 3 / 0 | 4 / 0 | 3 | 0 |
| MPB70 | 7 / 0 | 3 / 0 | 0 | 0 |
| RD1 | 7 / 0 | 3 / 0 | 0 | 0 |
| RD10 | 3 / 0 | 4 / 0 | 0 | 0 |
| RD12 | 6 / 0 | 4 / 0 | 0 | 0 |
| RD13 | 6 / 0 | 1 / 0 | 0 | 0 |
| RD4 | 6 / 0 | 3 / 0 | 1 | 0 |
| RD7 | 3 / 0 | 7 / 0 | 0 | 0 |
| RD8 | 3 / 0 | 2 / 0 | 2 | 0 |
| RD9 | 3 / 0 | 7 / 0 | 0 | 0 |
| Rv0577 | 7 / 0 | 3 / 0 | 0 | 0 |
| rpoB | 3 / 7 | 0 / 0 | 0 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime | 0 | 4 | 0 |
| F:3prime R:3prime | 0 | 10 | 0 |
| F:3prime R:tm | 0 | 3 | 0 |
| F:tm | 0 | 7 | 0 |
| F:tm R:3prime | 0 | 6 | 0 |
| F:tm R:tm | 0 | 5 | 0 |
| R:3prime | 0 | 5 | 0 |
| R:tm | 7 | 2 | 0 |
| assay:other | 0 | 2 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 0 | 2 | 0 |
| -10 to -5 | 7 | 7 | 0 |
| -5 to -2 | 0 | 5 | 0 |
| -2 to 0 | 0 | 0 | 0 |
| 0 to 2 | 0 | 0 | 0 |
| 2 to 5 | 0 | 0 | 0 |
| 5 to 10 | 0 | 0 | 0 |
| 10 or more | 0 | 0 | 0 |
| rejected by the 3' rule | 0 | 32 | 0 |
| Tm not reported | 76 | 2 | 0 |

