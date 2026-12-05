# insilicoPCR 3.0.0, anyproduct

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 130 | **1** missed | 0 |
| laboratory negative | **1** extra | 51 | 1 |

- Inclusivity agreement: 130 of 131, 99.2% (95.8 to 99.9)
- Exclusivity agreement: 51 of 52, 98.1% (89.9 to 99.7)

## Kind: RB51

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 5 | **0** missed | 0 |
| laboratory negative | **0** extra | 3 | 0 |

- Inclusivity agreement: 5 of 5, 100.0% (56.6 to 100.0)
- Exclusivity agreement: 3 of 3, 100.0% (43.9 to 100.0)

## Kind: Rev.1

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 6 | **1** missed | 0 |
| laboratory negative | **0** extra | 1 | 0 |

- Inclusivity agreement: 6 of 7, 85.7% (48.7 to 97.4)
- Exclusivity agreement: 1 of 1, 100.0% (20.7 to 100.0)

## Kind: S19

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 4 | **0** missed | 0 |
| laboratory negative | **0** extra | 4 | 0 |

- Inclusivity agreement: 4 of 4, 100.0% (51.0 to 100.0)
- Exclusivity agreement: 4 of 4, 100.0% (51.0 to 100.0)

## Kind: abortus

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 40 | **0** missed | 0 |
| laboratory negative | **1** extra | 22 | 1 |

- Inclusivity agreement: 40 of 40, 100.0% (91.2 to 100.0)
- Exclusivity agreement: 22 of 23, 95.7% (79.0 to 99.2)

## Kind: canis

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 6 | **0** missed | 0 |
| laboratory negative | **0** extra | 2 | 0 |

- Inclusivity agreement: 6 of 6, 100.0% (61.0 to 100.0)
- Exclusivity agreement: 2 of 2, 100.0% (34.2 to 100.0)

## Kind: ceti

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 6 | **0** missed | 0 |
| laboratory negative | **0** extra | 2 | 0 |

- Inclusivity agreement: 6 of 6, 100.0% (61.0 to 100.0)
- Exclusivity agreement: 2 of 2, 100.0% (34.2 to 100.0)

## Kind: melitensis

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 18 | **0** missed | 0 |
| laboratory negative | **0** extra | 6 | 0 |

- Inclusivity agreement: 18 of 18, 100.0% (82.4 to 100.0)
- Exclusivity agreement: 6 of 6, 100.0% (61.0 to 100.0)

## Kind: neotomae

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 6 | **0** missed | 0 |
| laboratory negative | **0** extra | 2 | 0 |

- Inclusivity agreement: 6 of 6, 100.0% (61.0 to 100.0)
- Exclusivity agreement: 2 of 2, 100.0% (34.2 to 100.0)

## Kind: ovis

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 5 | **0** missed | 0 |
| laboratory negative | **0** extra | 3 | 0 |

- Inclusivity agreement: 5 of 5, 100.0% (56.6 to 100.0)
- Exclusivity agreement: 3 of 3, 100.0% (43.9 to 100.0)

## Kind: pinnipedialis

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 6 | **0** missed | 0 |
| laboratory negative | **0** extra | 2 | 0 |

- Inclusivity agreement: 6 of 6, 100.0% (61.0 to 100.0)
- Exclusivity agreement: 2 of 2, 100.0% (34.2 to 100.0)

## Kind: suis

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 28 | **0** missed | 0 |
| laboratory negative | **0** extra | 4 | 0 |

- Inclusivity agreement: 28 of 28, 100.0% (87.9 to 100.0)
- Exclusivity agreement: 4 of 4, 100.0% (51.0 to 100.0)

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| BMEI1435 | 22 / 0 | 1 / 0 | 0 | 0 |
| BMEII0987 | 22 / 0 | 1 / 0 | 0 | 0 |
| BR0953 | 6 / 0 | 16 / 1 | 0 | 0 |
| bp26 | 23 / 0 | 0 / 0 | 0 | 0 |
| eryC | 22 / 0 | 1 / 0 | 0 | 0 |
| omp31 | 13 / 0 | 9 / 0 | 1 | 0 |
| rpsL | 0 / 1 | 22 / 0 | 0 | 0 |
| wboA | 22 / 0 | 1 / 0 | 0 | 0 |

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime R:3prime | 0 | 16 | 0 |
| F:tm R:3prime | 0 | 1 | 0 |
| F:tm R:tm | 0 | 10 | 0 |
| R:3prime | 1 | 22 | 0 |
| R:tm | 0 | 2 | 0 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | positive | negative | not-scored |
|---|---|---|---|
| below -10 | 0 | 11 | 0 |
| -10 to -5 | 0 | 1 | 0 |
| -5 to -2 | 0 | 0 | 0 |
| -2 to 0 | 0 | 0 | 0 |
| 0 to 2 | 0 | 0 | 0 |
| 2 to 5 | 0 | 0 | 0 |
| 5 to 10 | 0 | 0 | 0 |
| 10 or more | 0 | 0 | 0 |
| rejected by the 3' rule | 1 | 39 | 0 |
| Tm not reported | 130 | 2 | 0 |

