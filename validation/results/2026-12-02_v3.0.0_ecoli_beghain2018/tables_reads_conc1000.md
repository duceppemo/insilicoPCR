# insilicoPCR 3.0.0, reads_conc1000

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 445 | **6** missed | 5 |
| laboratory negative | **0** extra | 335 | 10 |

- Inclusivity agreement: 445 of 451, 98.7% (97.1 to 99.4)
- Exclusivity agreement: 335 of 335, 100.0% (98.9 to 100.0)

## Kind: group-specific

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 17 | **0** missed | 0 |
| laboratory negative | **0** extra | 0 | 0 |

- Inclusivity agreement: 17 of 17, 100.0% (81.6 to 100.0)
- Exclusivity agreement: 0 of 0, -

## Kind: quadruplex

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 428 | **6** missed | 5 |
| laboratory negative | **0** extra | 335 | 10 |

- Inclusivity agreement: 428 of 434, 98.6% (97.0 to 99.4)
- Exclusivity agreement: 335 of 335, 100.0% (98.9 to 100.0)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| GpC | 11 / 0 | 0 / 0 | 0 | 0 |
| GpE | 6 / 0 | 0 / 0 | 0 | 0 |
| TspE4C2 | 83 / 4 | 104 / 0 | 5 | 0 |
| arpA | 107 / 2 | 84 / 0 | 3 | 0 |
| chuA | 107 / 0 | 88 / 0 | 1 | 0 |
| yjaA | 131 / 0 | 59 / 0 | 6 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime | 0 | 73 | 0 |
| F:3prime R:3prime | 0 | 66 | 0 |
| F:3prime R:tm | 0 | 56 | 0 |
| F:tm | 4 | 24 | 0 |
| F:tm R:3prime | 0 | 17 | 0 |
| F:tm R:tm | 0 | 15 | 0 |
| R:3prime | 2 | 53 | 0 |
| R:tm | 0 | 31 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 0 | 65 | 0 |
| -10 to -5 | 0 | 5 | 0 |
| -5 to -2 | 0 | 2 | 0 |
| -2 to 0 | 5 | 0 | 0 |
| 0 to 2 | 0 | 0 | 0 |
| 2 to 5 | 0 | 0 | 0 |
| 5 to 10 | 0 | 0 | 0 |
| 10 or more | 0 | 0 | 0 |
| rejected by the 3' rule | 2 | 271 | 0 |
| Tm not reported | 449 | 2 | 0 |

