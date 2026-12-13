## Differences from the build's counts

Rows of `<run>_check.tsv`: where the counts worked out by ShareLosses.java differ from the build's own, a
row of `report.tsv` with read counts is not one of its products, or a product that 2 reads or more hold has
no row there with its counts. None means every count below is the build's.

| run | differences |
|---|---|
| A_E_T | 0 |
| A_B_T | 0 |
| S_B | 0 |
| S_C | 0 |

## Lost read pairs by class

Products called from reads (any number of reads, as the build counts them; a product of one read has no
row in `report.tsv`); their supporting and informative read pairs, and the informative ones that do not
hold the product, by class (ShareLosses.java).

| run | products | supporting | informative | lost | other product | probe not accepted | other product, no probe | sites accepted | far primer off the read | far primer rejected | far primer elsewhere | read ends inside | far primer not found |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| A_E_T | 14 | 28 | 28 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| A_B_T | 20 | 1053 | 1509 | 456 | 0 | 3 | 0 | 0 | 0 | 321 | 70 | 0 | 62 |
| S_B | 52 | 466 | 919 | 453 | 208 | 0 | 0 | 0 | 0 | 11 | 48 | 0 | 186 |
| S_C | 100 | 730 | 749 | 19 | 0 | 0 | 0 | 0 | 0 | 19 | 0 | 0 | 0 |

## Version or error

| run | lost | version | other product | far primer elsewhere | recurring site | error | single site | no bases | read ends | apart |
|---|---|---|---|---|---|---|---|---|---|---|
| A_E_T | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| A_B_T | 456 | 278 | 0 | 70 | 208 | 178 | 178 | 0 | 0 | 0 |
| S_B | 453 | 422 | 208 | 48 | 166 | 31 | 31 | 0 | 0 | 0 |
| S_C | 19 | 0 | 0 | 0 | 0 | 19 | 19 | 0 | 0 | 0 |

## The share without the errors

Mean over products, in points of %: the share as the build gives it (supporting over informative), and
with the errors taken out of the informative read pairs; the lost read pairs of the group, as versions and
errors. Part A: against `truth.tsv` (true share), by true share: the mean difference, and the mean absolute
difference.

| run | true share | products | lost | versions | errors | share now | without errors | now - truth | without errors - truth | abs now | abs without errors |
|---|---|---|---|---|---|---|---|---|---|---|---|
| A_E_T | 100 | 8 | 0 | 0 | 0 | 100.0 | 100.0 | +0.0 | +0.0 | 0.0 | 0.0 |
| A_E_T | 50 | 6 | 0 | 0 | 0 | 100.0 | 100.0 | +50.0 | +50.0 | 50.0 | 50.0 |
| A_B_T | 100 | 12 | 144 | 14 | 130 | 85.7 | 98.4 | -14.3 | -1.6 | 14.3 | 1.6 |
| A_B_T | 50 | 8 | 312 | 264 | 48 | 42.3 | 46.8 | -7.7 | -3.2 | 7.7 | 5.3 |
| S_B | all | 52 | 453 | 422 | 31 | 57.7 | 60.8 | | | | |
| S_C | all | 100 | 19 | 0 | 19 | 97.2 | 100.0 | | | | |

## By assay

| run | assay | products | informative | errors | share now | without errors |
|---|---|---|---|---|---|---|
| A_B_T | BA | 4 | 368 | 25 (6.8%) | 57.2 | 61.5 |
| A_B_T | BM_10 | 4 | 175 | 24 (13.7%) | 53.2 | 62.2 |
| A_B_T | BS | 4 | 262 | 32 (12.2%) | 59.4 | 68.3 |
| A_B_T | Bru_genus | 8 | 704 | 97 (13.8%) | 85.8 | 98.5 |
| A_E_T | TspE4C2 | 6 | 14 | 0 (0.0%) | 100.0 | 100.0 |
| A_E_T | yjaA | 8 | 14 | 0 (0.0%) | 100.0 | 100.0 |
| S_B | V_del60 | 18 | 557 | 10 (1.8%) | 51.3 | 51.9 |
| S_B | V_ins1000 | 9 | 126 | 3 (2.4%) | 73.8 | 75.0 |
| S_B | V_ins200 | 9 | 138 | 7 (5.1%) | 65.3 | 67.8 |
| S_B | V_ins50 | 16 | 98 | 11 (11.2%) | 51.5 | 59.0 |
| S_C | L1000c | 20 | 151 | 0 (0.0%) | 100.0 | 100.0 |
| S_C | V_del60 | 20 | 109 | 0 (0.0%) | 100.0 | 100.0 |
| S_C | V_ins1000 | 20 | 184 | 1 (0.5%) | 99.7 | 100.0 |
| S_C | V_ins200 | 20 | 162 | 0 (0.0%) | 100.0 | 100.0 |
| S_C | V_ins50 | 20 | 143 | 18 (12.6%) | 86.5 | 100.0 |
