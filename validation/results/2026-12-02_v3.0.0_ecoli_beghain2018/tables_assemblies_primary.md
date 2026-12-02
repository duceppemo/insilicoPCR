# insilicoPCR 3.0.0, assemblies_primary

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 446 | **9** missed | 1 |
| laboratory negative | **0** extra | 345 | 0 |

- Inclusivity agreement: 446 of 455, 98.0% (96.3 to 99.0)
- Exclusivity agreement: 345 of 345, 100.0% (98.9 to 100.0)

## Kind: group-specific

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 16 | **1** missed | 0 |
| laboratory negative | **0** extra | 0 | 0 |

- Inclusivity agreement: 16 of 17, 94.1% (73.0 to 99.0)
- Exclusivity agreement: 0 of 0, -

## Kind: quadruplex

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 430 | **8** missed | 1 |
| laboratory negative | **0** extra | 345 | 0 |

- Inclusivity agreement: 430 of 438, 98.2% (96.4 to 99.1)
- Exclusivity agreement: 345 of 345, 100.0% (98.9 to 100.0)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| GpC | 11 / 0 | 0 / 0 | 0 | 0 |
| GpE | 5 / 1 | 0 / 0 | 0 | 0 |
| TspE4C2 | 84 / 5 | 107 / 0 | 0 | 0 |
| arpA | 106 / 3 | 86 / 0 | 1 | 0 |
| chuA | 107 / 0 | 89 / 0 | 0 | 0 |
| yjaA | 133 / 0 | 63 / 0 | 0 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime | 0 | 100 | 0 |
| F:3prime R:3prime | 0 | 87 | 0 |
| F:3prime R:tm | 0 | 47 | 0 |
| F:tm | 5 | 9 | 0 |
| F:tm R:3prime | 0 | 5 | 0 |
| F:tm R:tm | 0 | 11 | 0 |
| R:3prime | 2 | 3 | 0 |
| R:tm | 2 | 83 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 1 | 102 | 0 |
| -10 to -5 | 0 | 1 | 0 |
| -5 to -2 | 5 | 0 | 0 |
| -2 to 0 | 1 | 0 | 0 |
| 0 to 2 | 0 | 0 | 0 |
| 2 to 5 | 0 | 0 | 0 |
| 5 to 10 | 0 | 0 | 0 |
| 10 or more | 0 | 0 | 0 |
| rejected by the 3' rule | 2 | 242 | 0 |
| Tm not reported | 447 | 0 | 0 |

