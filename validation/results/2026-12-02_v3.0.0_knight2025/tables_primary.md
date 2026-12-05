# insilicoPCR 3.0.0, primary

## Every scored pair

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 136 | **32** missed | 0 |
| laboratory negative | **0** extra | 8 | 0 |

- Inclusivity agreement: 136 of 168, 81.0% (74.3 to 86.2)
- Exclusivity agreement: 8 of 8, 100.0% (67.6 to 100.0)

## Kind: changed

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 122 | **31** missed | 0 |
| laboratory negative | **0** extra | 8 | 0 |

- Inclusivity agreement: 122 of 153, 79.7% (72.7 to 85.3)
- Exclusivity agreement: 8 of 8, 100.0% (67.6 to 100.0)

## Kind: control

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 14 | **1** missed | 0 |
| laboratory negative | **0** extra | 0 | 0 |

- Inclusivity agreement: 14 of 15, 93.3% (70.2 to 98.8)
- Exclusivity agreement: 0 of 0, -

## By assay

| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |
|---|---|---|---|---|
| BVP501Y | 0 / 6 | 0 / 0 | 0 | 5 |
| C3ORF3a | 1 / 0 | 0 / 0 | 0 | 1 |
| C4ORF8 | 15 / 1 | 2 / 0 | 0 | 1 |
| CDCN1 | 38 / 12 | 0 / 0 | 0 | 1 |
| CDCN2 | 39 / 2 | 0 / 0 | 0 | 13 |
| CHANS | 1 / 0 | 0 / 0 | 0 | 1 |
| ChinaN | 15 / 10 | 0 / 0 | 0 | 31 |
| FranceIP2 | 1 / 0 | 1 / 0 | 0 | 0 |
| HKUORF1b | 1 / 0 | 0 / 0 | 0 | 1 |
| JapanN2 | 15 / 1 | 0 / 0 | 0 | 1 |
| NCOVN | 2 / 0 | 0 / 0 | 0 | 0 |
| Noblis40 | 1 / 0 | 0 / 0 | 0 | 1 |
| Yale6970del | 1 / 0 | 4 / 0 | 0 | 0 |
| YoungORF1ab | 1 / 0 | 0 / 0 | 0 | 1 |
| YoungS | 5 / 0 | 1 / 0 | 0 | 5 |

## By laboratory class

| Laboratory class | in silico positive | in silico negative | no answer |
|---|---|---|---|
| failed | 0 | 8 | 0 |
| impaired | 6 | 56 | 0 |
| works | 136 | 32 | 0 |

### With `impaired` taken as failed

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 136 | **32** missed | 0 |
| laboratory negative | **6** extra | 64 | 0 |

- Inclusivity agreement: 136 of 168, 81.0% (74.3 to 86.2)
- Exclusivity agreement: 64 of 70, 91.4% (82.5 to 96.0)

### With `impaired` taken as working

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | 142 | **88** missed | 0 |
| laboratory negative | **0** extra | 8 | 0 |

- Inclusivity agreement: 142 of 230, 61.7% (55.3 to 67.8)
- Exclusivity agreement: 8 of 8, 100.0% (67.6 to 100.0)

## Why the program gave no product or no detection

What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; `tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).

| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |
|---|---|---|---|
| F:3prime | 15 | 0 | 24 |
| F:tm | 6 | 0 | 24 |
| F:tm R:3prime | 1 | 0 | 2 |
| P:tm | 2 | 7 | 2 |
| R:3prime | 8 | 1 | 3 |
| R:tm | 0 | 0 | 1 |

## The weakest site against the laboratory result

The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs (annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is not in this table's figure: such pairs are counted in the last row.

| Weakest Tm less needed Tm | failed | impaired | works |
|---|---|---|---|
| below -10 | 6 | 3 | 0 |
| -10 to -5 | 1 | 3 | 1 |
| -5 to -2 | 0 | 19 | 2 |
| -2 to 0 | 0 | 2 | 5 |
| 0 to 2 | 0 | 2 | 5 |
| 2 to 5 | 0 | 2 | 18 |
| 5 to 10 | 0 | 1 | 39 |
| 10 or more | 0 | 1 | 74 |
| rejected by the 3' rule | 1 | 29 | 24 |
| Tm not reported | 0 | 0 | 0 |

