# insilicoPCR 3.0.0, primary

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 139 | **226** missed | 0 |
| laboratory negative | **0** extra | 464 | 0 |

- Inclusivity agreement: 139 of 365, 38.1% (33.2 to 43.2)
- Exclusivity agreement: 464 of 464, 100.0% (99.2 to 100.0)

## Kind: Tiller2008_1st

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 40 | **125** missed | 0 |
| laboratory negative | **0** extra | 22 | 0 |

- Inclusivity agreement: 40 of 165, 24.2% (18.3 to 31.3)
- Exclusivity agreement: 22 of 22, 100.0% (85.1 to 100.0)

## Kind: openPrimeR2017

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 99 | **101** missed | 0 |
| laboratory negative | **0** extra | 442 | 0 |

- Inclusivity agreement: 99 of 200, 49.5% (42.6 to 56.4)
- Exclusivity agreement: 442 of 442, 100.0% (99.1 to 100.0)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| Opt5_1 | 2 / 10 | 35 / 0 | 0 | 0 |
| Opt5_10 | 1 / 9 | 37 / 0 | 0 | 0 |
| Opt5_11 | 1 / 0 | 18 / 0 | 0 | 0 |
| Opt5_12 | 5 / 6 | 12 / 0 | 0 | 0 |
| Opt5_13 | 14 / 6 | 27 / 0 | 0 | 0 |
| Opt5_14 | 2 / 0 | 45 / 0 | 0 | 0 |
| Opt5_15 | 0 / 0 | 20 / 0 | 0 | 0 |
| Opt5_16 | 1 / 2 | 14 / 0 | 0 | 0 |
| Opt5_2 | 6 / 4 | 37 / 0 | 0 | 0 |
| Opt5_3 | 20 / 6 | 21 / 0 | 0 | 0 |
| Opt5_4 | 19 / 14 | 14 / 0 | 0 | 0 |
| Opt5_5 | 17 / 6 | 24 / 0 | 0 | 0 |
| Opt5_6 | 3 / 0 | 44 / 0 | 0 | 0 |
| Opt5_7 | 1 / 13 | 33 / 0 | 0 | 0 |
| Opt5_8 | 1 / 20 | 25 / 0 | 0 | 0 |
| Opt5_9 | 6 / 5 | 36 / 0 | 0 | 0 |
| Tiller_VH_1 | 7 / 33 | 7 / 0 | 0 | 0 |
| Tiller_VH_3 | 22 / 20 | 4 / 0 | 0 | 0 |
| Tiller_VH_4_6 | 9 / 33 | 5 / 0 | 0 | 0 |
| Tiller_VH_5 | 2 / 39 | 6 / 0 | 0 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime | 78 | 101 | 0 |
| F:other | 2 | 78 | 0 |
| F:tm | 146 | 285 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 120 | 284 | 0 |
| -10 to -5 | 13 | 1 | 0 |
| -5 to -2 | 13 | 0 | 0 |
| -2 to 0 | 0 | 0 | 0 |
| 0 to 2 | 0 | 0 | 0 |
| 2 to 5 | 0 | 0 | 0 |
| 5 to 10 | 0 | 0 | 0 |
| 10 or more | 0 | 0 | 0 |
| rejected by the 3' rule | 78 | 101 | 0 |
| Tm not reported | 141 | 78 | 0 |

