# insilicoPCR 3.0.0, conc575

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 45 | **0** missed | 0 |
| laboratory negative | **0** extra | 69 | 0 |

- Inclusivity agreement: 45 of 45, 100.0% (92.1 to 100.0)
- Exclusivity agreement: 69 of 69, 100.0% (94.7 to 100.0)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| XF | 19 / 0 | 0 / 0 | 0 | 0 |
| XFF | 7 / 0 | 12 / 0 | 0 | 0 |
| XFFSL | 9 / 0 | 10 / 0 | 0 | 0 |
| XFM | 7 / 0 | 12 / 0 | 0 | 0 |
| XFMO | 0 / 0 | 19 / 0 | 0 | 0 |
| XFP | 3 / 0 | 16 / 0 | 0 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime R:3prime | 0 | 14 | 0 |
| F:3prime R:tm | 0 | 2 | 0 |
| F:tm R:3prime | 0 | 17 | 0 |
| F:tm R:tm | 0 | 28 | 0 |
| R:3prime | 0 | 7 | 0 |
| R:tm | 0 | 1 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 0 | 12 | 0 |
| -10 to -5 | 0 | 17 | 0 |
| -5 to -2 | 0 | 0 | 0 |
| -2 to 0 | 0 | 0 | 0 |
| 0 to 2 | 0 | 0 | 0 |
| 2 to 5 | 0 | 0 | 0 |
| 5 to 10 | 19 | 0 | 0 |
| 10 or more | 26 | 0 | 0 |
| rejected by the 3' rule | 0 | 40 | 0 |
| Tm not reported | 0 | 0 | 0 |

