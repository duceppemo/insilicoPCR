# Part R scoring

| run | part | version | mode | samples | failed | seconds | primer file |
|---|---|---|---|---|---|---|---|
| A_E_default | A | 3.1.2 | default | 96 | 0 | 2720 | primers_ecoli.fasta |
| A_B_default | A | 3.1.2 | default | 64 | 0 | 2082 | primers_brucella.fasta |
| A_E_T_target | A | 3.1.2 | target | 60 | 0 | 1543 | primers_ecoli.fasta |
| A_B_T_target | A | 3.1.2 | target | 40 | 0 | 1543 | primers_brucella.fasta |
| S_B_default | B | 3.1.2 | default | 10 | 0 | 275 | primers_settle.fasta |
| S_C_default | C | 3.1.2 | default | 20 | 0 | 851 | primers_settle.fasta |
| S_C_target | C | 3.1.2 | target | 20 | 0 | 1118 | primers_settle.fasta |
| S_C_off | C | 3.1.2 | off | 20 | 0 | 128 | primers_settle.fasta |
| ext94_default | ext94 | 3.1.2 | default | 39 | 0 | 599 | primers.fasta |
| ext94_target | ext94 | 3.1.2 | target | 39 | 0 | 607 | primers.fasta |
| ext94_off | ext94 | 3.1.2 | off | 39 | 0 | 208 | primers.fasta |

## A_E_default

Share, reported less true (share of read pairs), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| E/D / 0.0 | 39 | 0 |  | 0 | 0 | 39 |  |  |  |  |  |
| E/D / 10.0 | 9 | 6 | 2 | 0 | 3 | 0 | 90.0 | 90.0 | 90.0 | 90.0 | 90.0 |
| E/D / 20.0 | 9 | 6 | 2 | 0 | 3 | 0 | 80.0 | 80.0 | 80.0 | 80.0 | 80.0 |
| E/D / 30.0 | 12 | 6 | 2 | 0 | 3 | 3 | 70.0 | 70.0 | 70.0 | 70.0 | 70.0 |
| E/D / 50.0 | 12 | 6 | 2 | 0 | 4 | 2 | 50.0 | 50.0 | 50.0 | 50.0 | 50.0 |
| E/D / 70.0 | 12 | 7 | 2 | 0 | 3 | 2 | 20.5 | -36.7 | -36.7 | 30.0 | 30.0 |
| E/D / 80.0 | 3 | 1 | 5 | 0 | 2 | 0 | -40.0 | -40.0 | -40.0 | -40.0 | -40.0 |
| E/D / 90.0 | 3 | 1 | 10 | 0 | 2 | 0 | -30.0 | -30.0 | -30.0 | -30.0 | -30.0 |
| E/D / 100.0 | 45 | 7 | 2 | 0 | 37 | 1 | -2.9 | -20.0 | -20.0 | 0.0 | 0.0 |
| E/T / 0.0 | 72 | 0 |  | 0 | 0 | 72 |  |  |  |  |  |
| E/T / 1.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 2.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 5.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 10.0 | 9 | 2 | 1 | 0 | 2 | 5 | 90.0 | 90.0 | 90.0 | 90.0 | 90.0 |
| E/T / 20.0 | 9 | 4 | 1 | 0 | 4 | 1 | 80.0 | 80.0 | 80.0 | 80.0 | 80.0 |
| E/T / 30.0 | 12 | 6 | 1 | 0 | 4 | 2 | 70.0 | 70.0 | 70.0 | 70.0 | 70.0 |
| E/T / 50.0 | 12 | 6 | 2 | 0 | 4 | 2 | 50.0 | 50.0 | 50.0 | 50.0 | 50.0 |
| E/T / 70.0 | 12 | 8 | 2 | 0 | 2 | 2 | 23.8 | -20.0 | -20.0 | 30.0 | 30.0 |
| E/T / 80.0 | 3 | 1 | 3 | 0 | 1 | 1 | -46.7 | -46.7 | -46.7 | -46.7 | -46.7 |
| E/T / 90.0 | 3 | 1 | 3 | 0 | 2 | 0 | -56.7 | -56.7 | -56.7 | -56.7 | -56.7 |
| E/T / 95.0 | 3 | 1 | 3 | 0 | 2 | 0 | -61.7 | -61.7 | -61.7 | -61.7 | -61.7 |
| E/T / 98.0 | 3 | 1 | 3 | 0 | 2 | 0 | -64.7 | -64.7 | -64.7 | -64.7 | -64.7 |
| E/T / 99.0 | 3 | 1 | 3 | 0 | 2 | 0 | -65.7 | -65.7 | -65.7 | -65.7 | -65.7 |
| E/T / 100.0 | 72 | 9 | 2 | 0 | 55 | 8 | -7.4 | -66.7 | -66.7 | 0.0 | 0.0 |

Share, reported less the share of the depth (bases.tsv), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| E/D / 0.0 | 39 | 0 |  | 0 | 0 | 39 |  |  |  |  |  |
| E/D / 10.0 | 9 | 6 | 2 | 0 | 3 | 0 | 90.1 | 89.8 | 89.8 | 90.3 | 90.3 |
| E/D / 20.0 | 9 | 6 | 2 | 0 | 3 | 0 | 80.2 | 79.6 | 79.6 | 80.5 | 80.5 |
| E/D / 30.0 | 12 | 6 | 2 | 0 | 3 | 3 | 70.3 | 69.4 | 69.4 | 70.6 | 70.6 |
| E/D / 50.0 | 12 | 6 | 2 | 0 | 4 | 2 | 50.4 | 49.3 | 49.3 | 50.7 | 50.7 |
| E/D / 70.0 | 12 | 7 | 2 | 0 | 3 | 2 | 20.7 | -37.0 | -37.0 | 30.6 | 30.6 |
| E/D / 80.0 | 3 | 1 | 5 | 0 | 2 | 0 | -40.3 | -40.3 | -40.3 | -40.3 | -40.3 |
| E/D / 90.0 | 3 | 1 | 10 | 0 | 2 | 0 | -30.2 | -30.2 | -30.2 | -30.2 | -30.2 |
| E/D / 100.0 | 45 | 7 | 2 | 0 | 37 | 1 | -2.9 | -20.0 | -20.0 | 0.0 | 0.0 |
| E/T / 0.0 | 72 | 0 |  | 0 | 0 | 72 |  |  |  |  |  |
| E/T / 1.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 2.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 5.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 10.0 | 9 | 2 | 1 | 0 | 2 | 5 | 89.9 | 89.8 | 89.8 | 90.1 | 90.1 |
| E/T / 20.0 | 9 | 4 | 1 | 0 | 4 | 1 | 80.2 | 79.6 | 79.6 | 80.5 | 80.5 |
| E/T / 30.0 | 12 | 6 | 1 | 0 | 4 | 2 | 70.3 | 69.4 | 69.4 | 70.6 | 70.6 |
| E/T / 50.0 | 12 | 6 | 2 | 0 | 4 | 2 | 50.4 | 49.3 | 49.3 | 50.7 | 50.7 |
| E/T / 70.0 | 12 | 8 | 2 | 0 | 2 | 2 | 23.9 | -20.4 | -20.4 | 30.6 | 30.6 |
| E/T / 80.0 | 3 | 1 | 3 | 0 | 1 | 1 | -47.0 | -47.0 | -47.0 | -47.0 | -47.0 |
| E/T / 90.0 | 3 | 1 | 3 | 0 | 2 | 0 | -56.8 | -56.8 | -56.8 | -56.8 | -56.8 |
| E/T / 95.0 | 3 | 1 | 3 | 0 | 2 | 0 | -61.8 | -61.8 | -61.8 | -61.8 | -61.8 |
| E/T / 98.0 | 3 | 1 | 3 | 0 | 2 | 0 | -64.7 | -64.7 | -64.7 | -64.7 | -64.7 |
| E/T / 99.0 | 3 | 1 | 3 | 0 | 2 | 0 | -65.7 | -65.7 | -65.7 | -65.7 | -65.7 |
| E/T / 100.0 | 72 | 9 | 2 | 0 | 55 | 8 | -7.4 | -66.7 | -66.7 | 0.0 | 0.0 |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| E/D / 0.0 | 0 | 0 | 0 | 0 | 39 | 0 | 0 | 0 |
| E/D / 10.0 | 9 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/D / 20.0 | 9 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/D / 30.0 | 9 | 3 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/D / 50.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/D / 70.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/D / 80.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/D / 90.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/D / 100.0 | 44 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 0.0 | 0 | 0 | 0 | 0 | 72 | 0 | 0 | 0 |
| E/T / 1.0 | 0 | 0 | 0 | 0 | 9 | 0 | 0 | 0 |
| E/T / 2.0 | 0 | 2 | 0 | 0 | 7 | 0 | 0 | 0 |
| E/T / 5.0 | 0 | 6 | 0 | 0 | 3 | 0 | 0 | 0 |
| E/T / 10.0 | 4 | 3 | 0 | 0 | 2 | 0 | 0 | 0 |
| E/T / 20.0 | 8 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |
| E/T / 30.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 50.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 70.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 80.0 | 2 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 90.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 95.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 98.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 99.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 100.0 | 64 | 8 | 0 | 0 | 0 | 0 | 0 | 0 |

Reported units without counts: 137 (55 from extension, 82 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 0

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## A_B_default

Share, reported less true (share of read pairs), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| B/D / 0.0 | 28 | 0 |  | 0 | 0 | 28 |  |  |  |  |  |
| B/D / 10.0 | 4 | 4 | 144 | 0 | 0 | 0 | -5.2 | -6.2 | -6.2 | -2.6 | -2.6 |
| B/D / 20.0 | 4 | 4 | 65 | 0 | 0 | 0 | -8.3 | -11.4 | -11.4 | -1.8 | -1.8 |
| B/D / 30.0 | 8 | 8 | 25 | 0 | 0 | 0 | -4.1 | -16.0 | -16.0 | 20.0 | 20.0 |
| B/D / 50.0 | 8 | 8 | 24 | 0 | 0 | 0 | -9.8 | -27.8 | -27.8 | 13.2 | 13.2 |
| B/D / 70.0 | 8 | 8 | 21 | 0 | 0 | 0 | -14.5 | -34.7 | -34.7 | 10.9 | 10.9 |
| B/D / 80.0 | 4 | 4 | 71 | 0 | 0 | 0 | -5.1 | -15.7 | -15.7 | 7.3 | 7.3 |
| B/D / 90.0 | 4 | 4 | 158 | 0 | 0 | 0 | -9.1 | -22.9 | -22.9 | -0.8 | -0.8 |
| B/D / 100.0 | 28 | 28 | 26 | 0 | 0 | 0 | -15.6 | -41.7 | -33.3 | 0.0 | 0.0 |
| B/T / 0.0 | 48 | 0 |  | 0 | 0 | 48 |  |  |  |  |  |
| B/T / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| B/T / 2.0 | 4 | 2 | 93 | 0 | 0 | 2 | 0.3 | 0.2 | 0.2 | 0.5 | 0.5 |
| B/T / 5.0 | 4 | 4 | 90 | 0 | 0 | 0 | -1.9 | -2.8 | -2.8 | -1.3 | -1.3 |
| B/T / 10.0 | 4 | 4 | 88 | 0 | 0 | 0 | -4.3 | -5.8 | -5.8 | -1.5 | -1.5 |
| B/T / 20.0 | 4 | 4 | 78 | 0 | 0 | 0 | -8.8 | -12.3 | -12.3 | -4.0 | -4.0 |
| B/T / 30.0 | 8 | 8 | 75 | 0 | 0 | 0 | -6.9 | -16.7 | -16.7 | 1.3 | 1.3 |
| B/T / 50.0 | 8 | 8 | 68 | 0 | 0 | 0 | -7.7 | -20.7 | -20.7 | 0.0 | 0.0 |
| B/T / 70.0 | 8 | 8 | 65 | 0 | 0 | 0 | -8.1 | -15.2 | -15.2 | 5.6 | 5.6 |
| B/T / 80.0 | 4 | 4 | 91 | 0 | 0 | 0 | -4.9 | -15.3 | -15.3 | 6.8 | 6.8 |
| B/T / 90.0 | 4 | 4 | 94 | 0 | 0 | 0 | -9.6 | -24.0 | -24.0 | 1.5 | 1.5 |
| B/T / 95.0 | 4 | 4 | 100 | 0 | 0 | 0 | -9.9 | -29.5 | -29.5 | -1.0 | -1.0 |
| B/T / 98.0 | 4 | 4 | 102 | 0 | 0 | 0 | -10.9 | -27.4 | -27.4 | -2.7 | -2.7 |
| B/T / 99.0 | 4 | 4 | 103 | 0 | 0 | 0 | -11.6 | -28.4 | -28.4 | -2.7 | -2.7 |
| B/T / 100.0 | 48 | 48 | 87 | 0 | 0 | 0 | -13.0 | -26.0 | -22.8 | -4.4 | -3.0 |

Share, reported less the share of the depth (bases.tsv), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| B/D / 0.0 | 28 | 0 |  | 0 | 0 | 28 |  |  |  |  |  |
| B/D / 10.0 | 4 | 4 | 144 | 0 | 0 | 0 | -4.8 | -6.8 | -6.8 | -2.5 | -2.5 |
| B/D / 20.0 | 4 | 4 | 65 | 0 | 0 | 0 | -7.6 | -12.5 | -12.5 | -1.5 | -1.5 |
| B/D / 30.0 | 8 | 8 | 25 | 0 | 0 | 0 | -4.1 | -17.5 | -17.5 | 17.7 | 17.7 |
| B/D / 50.0 | 8 | 8 | 24 | 0 | 0 | 0 | -9.8 | -29.5 | -29.5 | 10.5 | 10.5 |
| B/D / 70.0 | 8 | 8 | 21 | 0 | 0 | 0 | -14.4 | -33.9 | -33.9 | 8.6 | 8.6 |
| B/D / 80.0 | 4 | 4 | 71 | 0 | 0 | 0 | -5.8 | -17.8 | -17.8 | 5.6 | 5.6 |
| B/D / 90.0 | 4 | 4 | 158 | 0 | 0 | 0 | -9.5 | -24.1 | -24.1 | -1.7 | -1.7 |
| B/D / 100.0 | 28 | 28 | 26 | 0 | 0 | 0 | -15.6 | -41.7 | -33.3 | 0.0 | 0.0 |
| B/T / 0.0 | 48 | 0 |  | 0 | 0 | 48 |  |  |  |  |  |
| B/T / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| B/T / 2.0 | 4 | 2 | 93 | 0 | 0 | 2 | 0.5 | 0.4 | 0.4 | 0.5 | 0.5 |
| B/T / 5.0 | 4 | 4 | 90 | 0 | 0 | 0 | -1.6 | -2.3 | -2.3 | -0.9 | -0.9 |
| B/T / 10.0 | 4 | 4 | 88 | 0 | 0 | 0 | -3.9 | -6.4 | -6.4 | -1.3 | -1.3 |
| B/T / 20.0 | 4 | 4 | 78 | 0 | 0 | 0 | -8.0 | -11.9 | -11.9 | -3.7 | -3.7 |
| B/T / 30.0 | 8 | 8 | 75 | 0 | 0 | 0 | -6.9 | -16.1 | -16.1 | -1.0 | -1.0 |
| B/T / 50.0 | 8 | 8 | 68 | 0 | 0 | 0 | -7.7 | -17.3 | -17.3 | -1.3 | -1.3 |
| B/T / 70.0 | 8 | 8 | 65 | 0 | 0 | 0 | -8.1 | -14.7 | -14.7 | 3.3 | 3.3 |
| B/T / 80.0 | 4 | 4 | 91 | 0 | 0 | 0 | -5.7 | -17.3 | -17.3 | 5.1 | 5.1 |
| B/T / 90.0 | 4 | 4 | 94 | 0 | 0 | 0 | -10.0 | -25.1 | -25.1 | 0.6 | 0.6 |
| B/T / 95.0 | 4 | 4 | 100 | 0 | 0 | 0 | -10.1 | -30.2 | -30.2 | -1.5 | -1.5 |
| B/T / 98.0 | 4 | 4 | 102 | 0 | 0 | 0 | -11.0 | -27.7 | -27.7 | -2.7 | -2.7 |
| B/T / 99.0 | 4 | 4 | 103 | 0 | 0 | 0 | -11.6 | -28.5 | -28.5 | -2.8 | -2.8 |
| B/T / 100.0 | 48 | 48 | 87 | 0 | 0 | 0 | -13.0 | -26.0 | -22.8 | -4.4 | -3.0 |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| B/D / 0.0 | 0 | 1 | 0 | 0 | 28 | 0 | 0 | 0 |
| B/D / 10.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/D / 20.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/D / 30.0 | 2 | 6 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/D / 50.0 | 6 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/D / 70.0 | 8 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/D / 80.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/D / 90.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/D / 100.0 | 28 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 0.0 | 0 | 0 | 0 | 0 | 48 | 0 | 0 | 0 |
| B/T / 1.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 2.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 5.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 10.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 20.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 30.0 | 1 | 7 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 50.0 | 7 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 70.0 | 8 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 80.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 90.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 95.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 98.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 99.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 100.0 | 48 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

Reported units without counts: 0 (0 from extension, 0 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 0

**Withheld or not counted at true share 0**: 1

| sample | assay | size | role | class | detail | reason |
|---|---|---|---|---|---|---|
| B03-D010 | BS | 85 | other size | withheld | MINORITY_PRODUCT | ReadDetail names the size |

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## A_E_T_target

Share, reported less true (share of read pairs), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| E/T / 0.0 | 72 | 0 |  | 0 | 0 | 72 |  |  |  |  |  |
| E/T / 1.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 2.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 5.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 10.0 | 9 | 2 | 1 | 0 | 2 | 5 | 90.0 | 90.0 | 90.0 | 90.0 | 90.0 |
| E/T / 20.0 | 9 | 4 | 1 | 0 | 4 | 1 | 80.0 | 80.0 | 80.0 | 80.0 | 80.0 |
| E/T / 30.0 | 12 | 6 | 1 | 0 | 4 | 2 | 70.0 | 70.0 | 70.0 | 70.0 | 70.0 |
| E/T / 50.0 | 12 | 6 | 2 | 0 | 4 | 2 | 50.0 | 50.0 | 50.0 | 50.0 | 50.0 |
| E/T / 70.0 | 12 | 8 | 2 | 0 | 2 | 2 | 23.8 | -20.0 | -20.0 | 30.0 | 30.0 |
| E/T / 80.0 | 3 | 1 | 3 | 0 | 1 | 1 | -46.7 | -46.7 | -46.7 | -46.7 | -46.7 |
| E/T / 90.0 | 3 | 1 | 3 | 0 | 2 | 0 | -56.7 | -56.7 | -56.7 | -56.7 | -56.7 |
| E/T / 95.0 | 3 | 1 | 3 | 0 | 2 | 0 | -61.7 | -61.7 | -61.7 | -61.7 | -61.7 |
| E/T / 98.0 | 3 | 1 | 3 | 0 | 2 | 0 | -64.7 | -64.7 | -64.7 | -64.7 | -64.7 |
| E/T / 99.0 | 3 | 1 | 3 | 0 | 2 | 0 | -65.7 | -65.7 | -65.7 | -65.7 | -65.7 |
| E/T / 100.0 | 72 | 9 | 2 | 0 | 55 | 8 | -7.4 | -66.7 | -66.7 | 0.0 | 0.0 |

Share, reported less the share of the depth (bases.tsv), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| E/T / 0.0 | 72 | 0 |  | 0 | 0 | 72 |  |  |  |  |  |
| E/T / 1.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 2.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 5.0 | 9 | 0 |  | 0 | 0 | 9 |  |  |  |  |  |
| E/T / 10.0 | 9 | 2 | 1 | 0 | 2 | 5 | 89.9 | 89.8 | 89.8 | 90.1 | 90.1 |
| E/T / 20.0 | 9 | 4 | 1 | 0 | 4 | 1 | 80.2 | 79.6 | 79.6 | 80.5 | 80.5 |
| E/T / 30.0 | 12 | 6 | 1 | 0 | 4 | 2 | 70.3 | 69.4 | 69.4 | 70.6 | 70.6 |
| E/T / 50.0 | 12 | 6 | 2 | 0 | 4 | 2 | 50.4 | 49.3 | 49.3 | 50.7 | 50.7 |
| E/T / 70.0 | 12 | 8 | 2 | 0 | 2 | 2 | 23.9 | -20.4 | -20.4 | 30.6 | 30.6 |
| E/T / 80.0 | 3 | 1 | 3 | 0 | 1 | 1 | -47.0 | -47.0 | -47.0 | -47.0 | -47.0 |
| E/T / 90.0 | 3 | 1 | 3 | 0 | 2 | 0 | -56.8 | -56.8 | -56.8 | -56.8 | -56.8 |
| E/T / 95.0 | 3 | 1 | 3 | 0 | 2 | 0 | -61.8 | -61.8 | -61.8 | -61.8 | -61.8 |
| E/T / 98.0 | 3 | 1 | 3 | 0 | 2 | 0 | -64.7 | -64.7 | -64.7 | -64.7 | -64.7 |
| E/T / 99.0 | 3 | 1 | 3 | 0 | 2 | 0 | -65.7 | -65.7 | -65.7 | -65.7 | -65.7 |
| E/T / 100.0 | 72 | 9 | 2 | 0 | 55 | 8 | -7.4 | -66.7 | -66.7 | 0.0 | 0.0 |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| E/T / 0.0 | 0 | 0 | 0 | 0 | 72 | 0 | 0 | 0 |
| E/T / 1.0 | 0 | 0 | 0 | 0 | 9 | 0 | 0 | 0 |
| E/T / 2.0 | 0 | 2 | 0 | 0 | 7 | 0 | 0 | 0 |
| E/T / 5.0 | 0 | 6 | 0 | 0 | 3 | 0 | 0 | 0 |
| E/T / 10.0 | 4 | 3 | 0 | 0 | 2 | 0 | 0 | 0 |
| E/T / 20.0 | 8 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |
| E/T / 30.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 50.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 70.0 | 10 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 80.0 | 2 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 90.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 95.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 98.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 99.0 | 3 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| E/T / 100.0 | 64 | 8 | 0 | 0 | 0 | 0 | 0 | 0 |

Reported units without counts: 80 (27 from extension, 53 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 0

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## A_B_T_target

Share, reported less true (share of read pairs), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| B/T / 0.0 | 48 | 0 |  | 0 | 0 | 48 |  |  |  |  |  |
| B/T / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| B/T / 2.0 | 4 | 2 | 93 | 0 | 0 | 2 | 0.3 | 0.2 | 0.2 | 0.5 | 0.5 |
| B/T / 5.0 | 4 | 4 | 90 | 0 | 0 | 0 | -1.9 | -2.8 | -2.8 | -1.3 | -1.3 |
| B/T / 10.0 | 4 | 4 | 88 | 0 | 0 | 0 | -4.3 | -5.8 | -5.8 | -1.5 | -1.5 |
| B/T / 20.0 | 4 | 4 | 78 | 0 | 0 | 0 | -8.8 | -12.3 | -12.3 | -4.0 | -4.0 |
| B/T / 30.0 | 8 | 8 | 75 | 0 | 0 | 0 | -6.9 | -16.7 | -16.7 | 1.3 | 1.3 |
| B/T / 50.0 | 8 | 8 | 68 | 0 | 0 | 0 | -7.7 | -20.7 | -20.7 | 0.0 | 0.0 |
| B/T / 70.0 | 8 | 8 | 65 | 0 | 0 | 0 | -8.1 | -15.2 | -15.2 | 5.6 | 5.6 |
| B/T / 80.0 | 4 | 4 | 91 | 0 | 0 | 0 | -4.9 | -15.3 | -15.3 | 6.8 | 6.8 |
| B/T / 90.0 | 4 | 4 | 94 | 0 | 0 | 0 | -9.6 | -24.0 | -24.0 | 1.5 | 1.5 |
| B/T / 95.0 | 4 | 4 | 100 | 0 | 0 | 0 | -9.9 | -29.5 | -29.5 | -1.0 | -1.0 |
| B/T / 98.0 | 4 | 4 | 102 | 0 | 0 | 0 | -10.9 | -27.4 | -27.4 | -2.7 | -2.7 |
| B/T / 99.0 | 4 | 4 | 103 | 0 | 0 | 0 | -11.6 | -28.4 | -28.4 | -2.7 | -2.7 |
| B/T / 100.0 | 48 | 48 | 87 | 0 | 0 | 0 | -13.0 | -26.0 | -22.8 | -4.4 | -3.0 |

Share, reported less the share of the depth (bases.tsv), by set/series/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| B/T / 0.0 | 48 | 0 |  | 0 | 0 | 48 |  |  |  |  |  |
| B/T / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| B/T / 2.0 | 4 | 2 | 93 | 0 | 0 | 2 | 0.5 | 0.4 | 0.4 | 0.5 | 0.5 |
| B/T / 5.0 | 4 | 4 | 90 | 0 | 0 | 0 | -1.6 | -2.3 | -2.3 | -0.9 | -0.9 |
| B/T / 10.0 | 4 | 4 | 88 | 0 | 0 | 0 | -3.9 | -6.4 | -6.4 | -1.3 | -1.3 |
| B/T / 20.0 | 4 | 4 | 78 | 0 | 0 | 0 | -8.0 | -11.9 | -11.9 | -3.7 | -3.7 |
| B/T / 30.0 | 8 | 8 | 75 | 0 | 0 | 0 | -6.9 | -16.1 | -16.1 | -1.0 | -1.0 |
| B/T / 50.0 | 8 | 8 | 68 | 0 | 0 | 0 | -7.7 | -17.3 | -17.3 | -1.3 | -1.3 |
| B/T / 70.0 | 8 | 8 | 65 | 0 | 0 | 0 | -8.1 | -14.7 | -14.7 | 3.3 | 3.3 |
| B/T / 80.0 | 4 | 4 | 91 | 0 | 0 | 0 | -5.7 | -17.3 | -17.3 | 5.1 | 5.1 |
| B/T / 90.0 | 4 | 4 | 94 | 0 | 0 | 0 | -10.0 | -25.1 | -25.1 | 0.6 | 0.6 |
| B/T / 95.0 | 4 | 4 | 100 | 0 | 0 | 0 | -10.1 | -30.2 | -30.2 | -1.5 | -1.5 |
| B/T / 98.0 | 4 | 4 | 102 | 0 | 0 | 0 | -11.0 | -27.7 | -27.7 | -2.7 | -2.7 |
| B/T / 99.0 | 4 | 4 | 103 | 0 | 0 | 0 | -11.6 | -28.5 | -28.5 | -2.8 | -2.8 |
| B/T / 100.0 | 48 | 48 | 87 | 0 | 0 | 0 | -13.0 | -26.0 | -22.8 | -4.4 | -3.0 |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| B/T / 0.0 | 0 | 0 | 0 | 0 | 48 | 0 | 0 | 0 |
| B/T / 1.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 2.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 5.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 10.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 20.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 30.0 | 1 | 7 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 50.0 | 7 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 70.0 | 8 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 80.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 90.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 95.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 98.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 99.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| B/T / 100.0 | 48 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

Reported units without counts: 0 (0 from extension, 0 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 0

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## S_B_default

Share, reported less held (pairs holding a version whole), by version/design share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| changed / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| changed / 1.0 | 4 | 1 | 37 | 0 | 0 | 3 | -4.4 | -4.4 | -4.4 | -4.4 | -4.4 |
| changed / 2.0 | 4 | 1 | 37 | 0 | 0 | 3 | -4.4 | -4.4 | -4.4 | -4.4 | -4.4 |
| changed / 5.0 | 4 | 1 | 39 | 0 | 0 | 3 | -7.7 | -7.7 | -7.7 | -7.7 | -7.7 |
| changed / 10.0 | 4 | 1 | 35 | 0 | 0 | 3 | -10.1 | -10.1 | -10.1 | -10.1 | -10.1 |
| changed / 20.0 | 4 | 2 | 38 | 0 | 1 | 1 | -0.2 | -16.0 | -16.0 | 15.6 | 15.6 |
| changed / 30.0 | 4 | 2 | 40 | 0 | 1 | 1 | -2.3 | -20.2 | -20.2 | 15.6 | 15.6 |
| changed / 50.0 | 4 | 2 | 44 | 0 | 1 | 1 | -7.6 | -18.0 | -18.0 | 2.9 | 2.9 |
| changed / 70.0 | 4 | 2 | 44 | 0 | 1 | 1 | -4.9 | -13.9 | -13.9 | 4.2 | 4.2 |
| changed / 100.0 | 2 | 2 | 36 | 0 | 0 | 0 | -6.4 | -10.0 | -10.0 | -2.8 | -2.8 |
| native / 0.0 | 2 | 0 |  | 0 | 0 | 2 |  |  |  |  |  |
| native / 30.0 | 4 | 4 | 24 | 0 | 0 | 0 | -44.8 | -82.6 | -82.6 | 4.6 | 4.6 |
| native / 50.0 | 4 | 4 | 19 | 0 | 0 | 0 | -37.1 | -73.7 | -73.7 | 7.1 | 7.1 |
| native / 70.0 | 4 | 4 | 20 | 0 | 0 | 0 | -30.3 | -55.0 | -55.0 | 7.2 | 7.2 |
| native / 80.0 | 4 | 4 | 18 | 0 | 0 | 0 | -23.1 | -44.4 | -44.4 | 4.2 | 4.2 |
| native / 90.0 | 4 | 4 | 15 | 0 | 0 | 0 | -21.3 | -33.3 | -33.3 | 1.0 | 1.0 |
| native / 95.0 | 4 | 4 | 13 | 0 | 0 | 0 | -14.0 | -25.0 | -25.0 | 0.3 | 0.3 |
| native / 98.0 | 4 | 4 | 11 | 0 | 0 | 0 | -3.1 | -10.7 | -10.7 | 0.0 | 0.0 |
| native / 99.0 | 4 | 4 | 11 | 0 | 0 | 0 | -3.1 | -10.7 | -10.7 | 0.0 | 0.0 |
| native / 100.0 | 4 | 4 | 11 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |

Share, reported less design share, by role/design share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| chance / 0.0 | 10 | 0 |  | 0 | 0 | 10 |  |  |  |  |  |
| changed / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| changed / 1.0 | 4 | 1 | 37 | 0 | 0 | 3 | 7.1 | 7.1 | 7.1 | 7.1 | 7.1 |
| changed / 2.0 | 4 | 1 | 37 | 0 | 0 | 3 | 6.1 | 6.1 | 6.1 | 6.1 | 6.1 |
| changed / 5.0 | 4 | 1 | 39 | 0 | 0 | 3 | 10.4 | 10.4 | 10.4 | 10.4 | 10.4 |
| changed / 10.0 | 4 | 1 | 35 | 0 | 0 | 3 | 7.1 | 7.1 | 7.1 | 7.1 | 7.1 |
| changed / 20.0 | 4 | 2 | 38 | 0 | 1 | 1 | 23.2 | 6.3 | 6.3 | 40.0 | 40.0 |
| changed / 30.0 | 4 | 2 | 40 | 0 | 1 | 1 | 17.5 | 5.0 | 5.0 | 30.0 | 30.0 |
| changed / 50.0 | 4 | 2 | 44 | 0 | 1 | 1 | 3.9 | -2.3 | -2.3 | 10.0 | 10.0 |
| changed / 70.0 | 4 | 2 | 44 | 0 | 1 | 1 | -2.6 | -3.3 | -3.3 | -1.8 | -1.8 |
| changed / 100.0 | 4 | 2 | 36 | 0 | 2 | 0 | -6.4 | -10.0 | -10.0 | -2.8 | -2.8 |
| long / 100.0 | 40 | 0 |  | 0 | 40 | 0 |  |  |  |  |  |
| native / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| native / 30.0 | 4 | 4 | 24 | 0 | 0 | 0 | -11.0 | -14.6 | -14.6 | -7.4 | -7.4 |
| native / 50.0 | 4 | 4 | 19 | 0 | 0 | 0 | -17.8 | -30.0 | -30.0 | -8.6 | -8.6 |
| native / 70.0 | 4 | 4 | 20 | 0 | 0 | 0 | -25.2 | -45.0 | -45.0 | -12.9 | -12.9 |
| native / 80.0 | 4 | 4 | 18 | 0 | 0 | 0 | -24.7 | -51.4 | -51.4 | -5.0 | -5.0 |
| native / 90.0 | 4 | 4 | 15 | 0 | 0 | 0 | -25.3 | -50.0 | -50.0 | -11.4 | -11.4 |
| native / 95.0 | 4 | 4 | 13 | 0 | 0 | 0 | -21.0 | -45.0 | -45.0 | -3.3 | -3.3 |
| native / 98.0 | 4 | 4 | 11 | 0 | 0 | 0 | -7.8 | -23.0 | -23.0 | 2.0 | 2.0 |
| native / 99.0 | 4 | 4 | 11 | 0 | 0 | 0 | -8.8 | -24.0 | -24.0 | 1.0 | 1.0 |
| native / 100.0 | 4 | 4 | 11 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| chance / 0.0 | 0 | 0 | 0 | 0 | 10 | 0 | 0 | 0 |
| changed / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| changed / 1.0 | 0 | 1 | 0 | 0 | 3 | 0 | 0 | 3 |
| changed / 2.0 | 0 | 1 | 0 | 0 | 3 | 0 | 0 | 3 |
| changed / 5.0 | 0 | 1 | 0 | 0 | 3 | 0 | 0 | 3 |
| changed / 10.0 | 0 | 1 | 0 | 0 | 3 | 0 | 0 | 3 |
| changed / 20.0 | 2 | 1 | 0 | 0 | 1 | 0 | 0 | 1 |
| changed / 30.0 | 3 | 0 | 0 | 0 | 1 | 0 | 0 | 1 |
| changed / 50.0 | 3 | 0 | 0 | 0 | 1 | 0 | 0 | 1 |
| changed / 70.0 | 3 | 0 | 0 | 0 | 1 | 0 | 0 | 1 |
| changed / 100.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| long / 100.0 | 40 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| native / 30.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 50.0 | 2 | 2 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 70.0 | 3 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 80.0 | 3 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 90.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 95.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 98.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 99.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| native / 100.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

Reported units without counts: 46 (31 from extension, 15 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 16

| sample | assay | size | role | true_share | class | detail |
|---|---|---|---|---|---|---|
| B_settle_2x150_variant001 | V_ins50 | 200 | changed | 1.0 | not seen |  |
| B_settle_2x150_variant001 | V_ins200 | 350 | changed | 1.0 | not seen |  |
| B_settle_2x150_variant001 | V_ins1000 | 1150 | changed | 1.0 | not seen |  |
| B_settle_2x150_variant002 | V_ins50 | 200 | changed | 2.0 | not seen |  |
| B_settle_2x150_variant002 | V_ins200 | 350 | changed | 2.0 | not seen |  |
| B_settle_2x150_variant002 | V_ins1000 | 1150 | changed | 2.0 | not seen |  |
| B_settle_2x150_variant005 | V_ins50 | 200 | changed | 5.0 | not seen |  |
| B_settle_2x150_variant005 | V_ins200 | 350 | changed | 5.0 | not seen |  |
| B_settle_2x150_variant005 | V_ins1000 | 1150 | changed | 5.0 | not seen |  |
| B_settle_2x150_variant010 | V_ins50 | 200 | changed | 10.0 | not seen |  |
| B_settle_2x150_variant010 | V_ins200 | 350 | changed | 10.0 | not seen |  |
| B_settle_2x150_variant010 | V_ins1000 | 1150 | changed | 10.0 | not seen |  |
| B_settle_2x150_variant020 | V_ins1000 | 1150 | changed | 20.0 | not seen |  |
| B_settle_2x150_variant030 | V_ins1000 | 1150 | changed | 30.0 | not seen |  |
| B_settle_2x150_variant050 | V_ins1000 | 1150 | changed | 50.0 | not seen |  |
| B_settle_2x150_variant070 | V_ins1000 | 1150 | changed | 70.0 | not seen |  |

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## S_C_default

Share, reported less true, by profile/role/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 2x100 / both / 100.0 | 40 | 40 | 3 | 0 | 0 | 0 | -4.2 | -25.0 | -20.0 | 0.0 | 0.0 |
| 2x100 / chance / 100.0 | 10 | 10 | 3 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| 2x100 / long / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 2.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 5.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 10.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 20.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 30.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 50.0 | 4 | 0 |  | 0 | 2 | 2 |  |  |  |  |  |
| 2x100 / long / 70.0 | 4 | 0 |  | 0 | 3 | 1 |  |  |  |  |  |
| 2x100 / long / 100.0 | 4 | 0 |  | 0 | 3 | 1 |  |  |  |  |  |
| 2x150 / both / 100.0 | 40 | 40 | 12 | 0 | 0 | 0 | -2.7 | -12.5 | -12.5 | 0.0 | 0.0 |
| 2x150 / chance / 100.0 | 10 | 10 | 12 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| 2x150 / long / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 2.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 5.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 10.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 20.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 30.0 | 4 | 0 |  | 0 | 2 | 2 |  |  |  |  |  |
| 2x150 / long / 50.0 | 4 | 0 |  | 0 | 3 | 1 |  |  |  |  |  |
| 2x150 / long / 70.0 | 4 | 0 |  | 0 | 4 | 0 |  |  |  |  |  |
| 2x150 / long / 100.0 | 4 | 0 |  | 0 | 4 | 0 |  |  |  |  |  |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| 2x100 / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| 2x100 / 1.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 2.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 5.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 10.0 | 0 | 1 | 0 | 0 | 3 | 0 | 0 | 1 |
| 2x100 / 20.0 | 0 | 2 | 0 | 0 | 2 | 0 | 0 | 1 |
| 2x100 / 30.0 | 0 | 3 | 0 | 0 | 1 | 0 | 0 | 1 |
| 2x100 / 50.0 | 2 | 1 | 0 | 0 | 1 | 0 | 0 | 1 |
| 2x100 / 70.0 | 3 | 0 | 0 | 0 | 1 | 0 | 0 | 1 |
| 2x100 / 100.0 | 53 | 0 | 0 | 0 | 1 | 0 | 0 | 1 |
| 2x150 / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| 2x150 / 1.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 2.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 5.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 10.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 20.0 | 0 | 3 | 0 | 0 | 1 | 0 | 0 | 1 |
| 2x150 / 30.0 | 2 | 1 | 0 | 0 | 1 | 0 | 0 | 1 |
| 2x150 / 50.0 | 3 | 0 | 0 | 0 | 1 | 0 | 0 | 1 |
| 2x150 / 70.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x150 / 100.0 | 54 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

Reported units without counts: 21 (16 from extension, 5 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 16

| sample | assay | size | role | true_share | class | detail |
|---|---|---|---|---|---|---|
| C_settle_2x100_native001 | L1000c | 1000 | long | 1.0 | not seen | other-size/unexpected |
| C_settle_2x100_native002 | L1000c | 1000 | long | 2.0 | not seen | other-size/unexpected |
| C_settle_2x100_native005 | L1000c | 1000 | long | 5.0 | not seen | other-size/unexpected |
| C_settle_2x100_native010 | L1000c | 1000 | long | 10.0 | not seen | other-size/unexpected |
| C_settle_2x100_native020 | L1000c | 1000 | long | 20.0 | not seen | other-size/unexpected |
| C_settle_2x100_native030 | L1000c | 1000 | long | 30.0 | not seen | other-size/unexpected |
| C_settle_2x100_native050 | L1000c | 1000 | long | 50.0 | not seen | other-size/unexpected |
| C_settle_2x100_native070 | L1000c | 1000 | long | 70.0 | not seen | other-size/unexpected |
| C_settle_2x100_native100 | L1000c | 1000 | long | 100.0 | not seen | other-size/unexpected |
| C_settle_2x150_native001 | L1000c | 1000 | long | 1.0 | not seen | other-size/unexpected |
| C_settle_2x150_native002 | L1000c | 1000 | long | 2.0 | not seen | other-size/unexpected |
| C_settle_2x150_native005 | L1000c | 1000 | long | 5.0 | not seen | other-size/unexpected |
| C_settle_2x150_native010 | L1000c | 1000 | long | 10.0 | not seen | other-size/unexpected |
| C_settle_2x150_native020 | L1000c | 1000 | long | 20.0 | not seen | other-size/unexpected |
| C_settle_2x150_native030 | L1000c | 1000 | long | 30.0 | not seen | other-size/unexpected |
| C_settle_2x150_native050 | L1000c | 1000 | long | 50.0 | not seen | other-size/unexpected |

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## S_C_target

Share, reported less true, by profile/role/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 2x100 / both / 100.0 | 40 | 40 | 3 | 0 | 0 | 0 | -4.2 | -25.0 | -20.0 | 0.0 | 0.0 |
| 2x100 / chance / 100.0 | 10 | 10 | 3 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| 2x100 / long / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 2.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 5.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 10.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 20.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 30.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 50.0 | 4 | 0 |  | 0 | 3 | 1 |  |  |  |  |  |
| 2x100 / long / 70.0 | 4 | 0 |  | 0 | 4 | 0 |  |  |  |  |  |
| 2x100 / long / 100.0 | 4 | 0 |  | 0 | 4 | 0 |  |  |  |  |  |
| 2x150 / both / 100.0 | 40 | 40 | 12 | 0 | 0 | 0 | -2.7 | -12.5 | -12.5 | 0.0 | 0.0 |
| 2x150 / chance / 100.0 | 10 | 10 | 12 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| 2x150 / long / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 2.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 5.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 10.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 20.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 30.0 | 4 | 0 |  | 0 | 3 | 1 |  |  |  |  |  |
| 2x150 / long / 50.0 | 4 | 0 |  | 0 | 4 | 0 |  |  |  |  |  |
| 2x150 / long / 70.0 | 4 | 0 |  | 0 | 4 | 0 |  |  |  |  |  |
| 2x150 / long / 100.0 | 4 | 0 |  | 0 | 4 | 0 |  |  |  |  |  |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| 2x100 / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| 2x100 / 1.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 2.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 5.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 10.0 | 0 | 1 | 0 | 0 | 3 | 0 | 0 | 1 |
| 2x100 / 20.0 | 0 | 3 | 0 | 0 | 1 | 0 | 0 | 0 |
| 2x100 / 30.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x100 / 50.0 | 3 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x100 / 70.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x100 / 100.0 | 54 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x150 / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| 2x150 / 1.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 2.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 5.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 10.0 | 0 | 1 | 0 | 0 | 3 | 0 | 0 | 0 |
| 2x150 / 20.0 | 0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x150 / 30.0 | 3 | 1 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x150 / 50.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x150 / 70.0 | 4 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |
| 2x150 / 100.0 | 54 | 0 | 0 | 0 | 0 | 0 | 0 | 0 |

Reported units without counts: 26 (21 from extension, 5 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 7

| sample | assay | size | role | true_share | class | detail |
|---|---|---|---|---|---|---|
| C_settle_2x100_native001 | L1000c | 1000 | long | 1.0 | not seen | other-size/unexpected |
| C_settle_2x100_native002 | L1000c | 1000 | long | 2.0 | not seen | other-size/unexpected |
| C_settle_2x100_native005 | L1000c | 1000 | long | 5.0 | not seen | other-size/unexpected |
| C_settle_2x100_native010 | L1000c | 1000 | long | 10.0 | not seen | other-size/unexpected |
| C_settle_2x150_native001 | L1000c | 1000 | long | 1.0 | not seen | other-size/unexpected |
| C_settle_2x150_native002 | L1000c | 1000 | long | 2.0 | not seen | other-size/unexpected |
| C_settle_2x150_native005 | L1000c | 1000 | long | 5.0 | not seen | other-size/unexpected |

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## S_C_off

Share, reported less true, by profile/role/true share:

| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |
|---|---|---|---|---|---|---|---|---|---|---|---|
| 2x100 / both / 100.0 | 40 | 40 | 3 | 0 | 0 | 0 | -4.2 | -25.0 | -20.0 | 0.0 | 0.0 |
| 2x100 / chance / 100.0 | 10 | 10 | 3 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| 2x100 / long / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 2.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 5.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 10.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 20.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 30.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 50.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 70.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x100 / long / 100.0 | 4 | 0 |  | 0 | 1 | 3 |  |  |  |  |  |
| 2x150 / both / 100.0 | 40 | 40 | 12 | 0 | 0 | 0 | -2.7 | -12.5 | -12.5 | 0.0 | 0.0 |
| 2x150 / chance / 100.0 | 10 | 10 | 12 | 0 | 0 | 0 | 0.0 | 0.0 | 0.0 | 0.0 | 0.0 |
| 2x150 / long / 0.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 1.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 2.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 5.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 10.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 20.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 30.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 50.0 | 4 | 0 |  | 0 | 0 | 4 |  |  |  |  |  |
| 2x150 / long / 70.0 | 4 | 0 |  | 0 | 2 | 2 |  |  |  |  |  |
| 2x150 / long / 100.0 | 4 | 0 |  | 0 | 2 | 2 |  |  |  |  |  |

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| 2x100 / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| 2x100 / 1.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 2.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 5.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 10.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 20.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 30.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 50.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 70.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x100 / 100.0 | 51 | 0 | 0 | 0 | 3 | 0 | 0 | 1 |
| 2x150 / 0.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 0 |
| 2x150 / 1.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 2.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 5.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 10.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 20.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 30.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 50.0 | 0 | 0 | 0 | 0 | 4 | 0 | 0 | 1 |
| 2x150 / 70.0 | 2 | 0 | 0 | 0 | 2 | 0 | 0 | 0 |
| 2x150 / 100.0 | 52 | 0 | 0 | 0 | 2 | 0 | 0 | 0 |

Reported units without counts: 5 (0 from extension, 5 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 16

| sample | assay | size | role | true_share | class | detail |
|---|---|---|---|---|---|---|
| C_settle_2x100_native001 | L1000c | 1000 | long | 1.0 | not seen | other-size/unexpected |
| C_settle_2x100_native002 | L1000c | 1000 | long | 2.0 | not seen | other-size/unexpected |
| C_settle_2x100_native005 | L1000c | 1000 | long | 5.0 | not seen | other-size/unexpected |
| C_settle_2x100_native010 | L1000c | 1000 | long | 10.0 | not seen | other-size/unexpected |
| C_settle_2x100_native020 | L1000c | 1000 | long | 20.0 | not seen | other-size/unexpected |
| C_settle_2x100_native030 | L1000c | 1000 | long | 30.0 | not seen | other-size/unexpected |
| C_settle_2x100_native050 | L1000c | 1000 | long | 50.0 | not seen | other-size/unexpected |
| C_settle_2x100_native070 | L1000c | 1000 | long | 70.0 | not seen | other-size/unexpected |
| C_settle_2x100_native100 | L1000c | 1000 | long | 100.0 | not seen | other-size/unexpected |
| C_settle_2x150_native001 | L1000c | 1000 | long | 1.0 | not seen | other-size/unexpected |
| C_settle_2x150_native002 | L1000c | 1000 | long | 2.0 | not seen | other-size/unexpected |
| C_settle_2x150_native005 | L1000c | 1000 | long | 5.0 | not seen | other-size/unexpected |
| C_settle_2x150_native010 | L1000c | 1000 | long | 10.0 | not seen | other-size/unexpected |
| C_settle_2x150_native020 | L1000c | 1000 | long | 20.0 | not seen | other-size/unexpected |
| C_settle_2x150_native030 | L1000c | 1000 | long | 30.0 | not seen | other-size/unexpected |
| C_settle_2x150_native050 | L1000c | 1000 | long | 50.0 | not seen | other-size/unexpected |

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## ext94_default

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| settle / 0.0 | 0 | 3 | 0 | 0 | 65 | 0 | 0 | 0 |
| settle / 100.0 | 91 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |

Reported units without counts: 95 (0 from extension, 95 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 0

**Withheld or not counted at true share 0**: 3

| sample | assay | size | role | class | detail | reason |
|---|---|---|---|---|---|---|
| ERR1949064 | arpA | 400 | bench negative | withheld | NOT_CLOSED_BY_EXTENSION | diagnostics NOT_CLOSED_BY_EXTENSION; no_product; ReadDetail names the size |
| ERR1949078 | arpA | 400 | bench negative | withheld | EXTENSION_NOT_SUPPORTED_BY_PAIRS | diagnostics EXTENSION_NOT_SUPPORTED_BY_PAIRS; no_product; ReadDetail names the size |
| ERR1949056 | arpA | 1177 | other size | withheld | EXTENSION_NOT_SUPPORTED_BY_PAIRS | ReadDetail names the size; no_product (assay without a row) |

**Near-call units**: 0

**Units of assays without a bench result in the sample (not scored)**: 5

| sample | assay | size | class | detail |
|---|---|---|---|---|
| ERR1948986 | GpC | 220 | reported | mini-assembly |
| ERR1949015 | GpC | 220 | reported | mini-assembly |
| ERR1949018 | GpC | 220 | reported | mini-assembly |
| ERR1949044 | GpC | 220 | reported | mini-assembly |
| ERR1948998 | GpC | 220 | withheld | EXTENSION_NOT_SUPPORTED_BY_PAIRS |

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## ext94_target

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| settle / 0.0 | 0 | 3 | 0 | 0 | 65 | 0 | 0 | 0 |
| settle / 100.0 | 91 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |

Reported units without counts: 95 (0 from extension, 95 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 0

**Withheld or not counted at true share 0**: 3

| sample | assay | size | role | class | detail | reason |
|---|---|---|---|---|---|---|
| ERR1949064 | arpA | 400 | bench negative | withheld | NOT_CLOSED_BY_EXTENSION | diagnostics NOT_CLOSED_BY_EXTENSION; no_product; ReadDetail names the size |
| ERR1949078 | arpA | 400 | bench negative | withheld | EXTENSION_NOT_SUPPORTED_BY_PAIRS | diagnostics EXTENSION_NOT_SUPPORTED_BY_PAIRS; no_product; ReadDetail names the size |
| ERR1949056 | arpA | 1177 | other size | withheld | EXTENSION_NOT_SUPPORTED_BY_PAIRS | ReadDetail names the size; no_product (assay without a row) |

**Near-call units**: 0

**Units of assays without a bench result in the sample (not scored)**: 5

| sample | assay | size | class | detail |
|---|---|---|---|---|
| ERR1948986 | GpC | 220 | reported | mini-assembly |
| ERR1949015 | GpC | 220 | reported | mini-assembly |
| ERR1949018 | GpC | 220 | reported | mini-assembly |
| ERR1949044 | GpC | 220 | reported | mini-assembly |
| ERR1948998 | GpC | 220 | withheld | EXTENSION_NOT_SUPPORTED_BY_PAIRS |

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## ext94_off

Units by class, at each true share:

| group | reported | withheld | withheld (3') | probe not detected | not seen | failed | wrong calls | unexplained |
|---|---|---|---|---|---|---|---|---|
| settle / 0.0 | 0 | 0 | 0 | 0 | 68 | 0 | 0 | 0 |
| settle / 100.0 | 91 | 0 | 0 | 0 | 1 | 0 | 0 | 0 |

Reported units without counts: 95 (0 from extension, 95 from the mini-assembly)

**Wrong calls**: 0

**Wrong calls the SKESA assembly also holds (cause truth, not in the rule)**: 0

**Unexplained units**: 0

**Withheld or not counted at true share 0**: 0

**Near-call units**: 0

**Units of assays without a bench result in the sample (not scored)**: 5

| sample | assay | size | class | detail |
|---|---|---|---|---|
| ERR1948986 | GpC | 220 | reported | mini-assembly |
| ERR1949015 | GpC | 220 | reported | mini-assembly |
| ERR1949018 | GpC | 220 | reported | mini-assembly |
| ERR1949044 | GpC | 220 | reported | mini-assembly |
| ERR1948998 | GpC | 220 | not seen | undetermined/unchecked |

**Left out beforehand**: 0

**Products of one primer or of two assays**: 0

## Products and calls at the declared size

Units where the products and the call disagree: 0


## A_E_T_target against A_E_default

**Wrong calls added**: 0

**Units left unexplained that the base reports or explains**: 0

**True products lost**: 0

**Samples failed**: 0


## A_B_T_target against A_B_default

**Wrong calls added**: 0

**Units left unexplained that the base reports or explains**: 0

**True products lost**: 0

**Samples failed**: 0


## S_C_target against S_C_default

**Wrong calls added**: 0

**Units left unexplained that the base reports or explains**: 0

**True products lost**: 0

**Samples failed**: 0


## ext94_target against ext94_default

**Wrong calls added**: 0

**Units left unexplained that the base reports or explains**: 0

**True products lost**: 0

**Samples failed**: 0

