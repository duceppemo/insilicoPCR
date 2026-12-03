# insilicoPCR 3.0.0 on Kronenberger et al. 2022, eDNAssay (level 1)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-02. Data set: [`level1/ednassay_kronenberger2022`](../../level1/ednassay_kronenberger2022/SOURCE.md).
Rules: [`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

Ten assays on templates carrying the sequence of 82 related species, at 60 °C: the primers alone with SYBR
Green (262 pairs), and the primers with their probe on the 130 pairs that were run with one. **A test is
positive at the bench when one well of three shows amplification within 45 cycles.**

## What was run

```bash
python3 -I validation/level1/ednassay_kronenberger2022/build.py $WORK SYBR_training_data.csv \
    TaqMan_training_data.csv genbank.fasta
$APP/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers_only.fasta -o $WORK/out_sybr -t 16
$APP/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers_only.fasta -o $WORK/out_sybr_conc300 -t 16 --oligo-conc 300
$APP/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers_probes.fasta -o $WORK/out_taqman -t 16
python3 -I validation/scripts/score.py --truth .../truth_sybr.tsv --results $WORK/out_sybr/results.json \
    --out $RECORD --label sybr --needed-tm 55          # and the same for the three other tables
```

## The primers alone (SYBR Green)

| | in silico positive | in silico negative |
|---|---|---|
| amplified (124) | 43 | **81** missed |
| did not amplify (138) | **1** extra | 137 |

- Exclusivity agreement: 137 of 138, 99.3% (95% interval 96.0 to 99.9).
- Inclusivity agreement: 43 of 124, 34.7% (26.9 to 43.4).
- With the paper's primer concentration (`--oligo-conc 300`): 44 of 124, and the same 137 of 138.

By the number of mismatches the source counts between the two primers and the template:

| Mismatches | Amplified | Called positive | Missed: 3' rule | Missed: Tm | Did not amplify | Called negative |
|---|---|---|---|---|---|---|
| 0 | 10 | 10 | | | | |
| 1 | 16 | 12 | 4 | | | |
| 2 | 20 | 7 | 13 | | | |
| 3 | 21 | 4 | 12 | 5 | | |
| 4 | 22 | 6 | 13 | 3 | 4 | 4 |
| 5 | 14 | 3 | 10 | 1 | 9 | 9 |
| 6 | 9 | 1 | 4 | 4 | 20 | 20 |
| 7 or more | 12 | 0 | 8 | 4 | 105 | 104 |

**The 81 missed pairs, all `rule-strict`:** 64 are the 3' rule (a mismatch within the last five bases of a
primer), 17 the Tm of a primer.

**The one extra pair, `rule-lenient`:** the assay HYPO on *Notropis jemezanus* (seven mismatches over the two
primers). Both sites pass, at 57.9 and 55.7 °C where 55 is needed, with no mismatch in the last five bases; the
bench shows no amplification in three wells.

For the pairs the 3' rule does not reject, the weaker primer site's Tm less the 55 °C needed:

| Tm less needed | Amplified | Did not amplify |
|---|---|---|
| below -10 | 2 | 6 |
| -10 to 0 | 15 | 0 |
| 0 to 5 | 28 | 1 |
| 5 or more | 15 | 0 |

The 3' rule rejects 194 pairs: 64 amplified, 130 did not. In this data set it is the 3' rule that keeps the
other species out, and it also keeps out half of what amplifies.

## The primers with their probe (TaqMan, probes with a minor-groove binder)

With the probe given as its plain bases:

| | in silico positive | in silico negative |
|---|---|---|
| amplified (59) | 11 | **48** missed |
| did not amplify (71) | **0** extra | 71 |

Of the 48 missed, 21 are `not-modelled`: the primers pass and only the probe is rejected. Given as plain bases
these probes melt at 53.9 to 58.8 °C on a perfect match (the paper lists them at 68 to 70 °C with their
minor-groove binder), and two of the ten are under the 55 °C needed even there. The other 27 are
`rule-strict` on a primer (19 the 3' rule, 8 the Tm), as with the primers alone.

Of the 71 that did not amplify with the probe, the program rejects a primer in 55 and only the probe in 16.

**Scored on the primers alone**, as the protocol asks for such probes: 32 of 59 amplified pairs have a product,
and so do 16 of the 71 that did not amplify. That second figure is no error of the program: all but six of
these 130 pairs amplified with the primers alone at the bench, which is why they were run with a probe at all.
The table says little here; it is kept for the record (`tables_taqman_primers_alone.md`).

## What this record does not say

- "Amplified" is one well of three within 45 cycles from 5,000 copies of a synthetic template: the most
  generous reading a bench gives. A late, weak signal counts as much as an early one, and the source gives no Ct.
- Ten assays, all on mitochondrial genes of animals, with templates chosen to be close relatives.
- The probe results cannot be scored fairly while a minor-groove binder is not modelled.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.

## Corrections of 2026-12-03 (review)

The stored tables re-score exactly. `results_sybr_conc300.json.gz`, missing until now, is added (the run of
2026-12-02, paths emptied).

1. **Four of the 21 `not-modelled` pairs are too far under the Tm for a minor-groove binder to explain**: their
   probe sites melt at 34.2, 38.5, 42.8 and 43.8 °C, and the binder is worth 11 to 15 °C by this record's own
   figure. They are `rule-strict`: 17 `not-modelled`, 31 `rule-strict`.
2. **"It is the 3' rule that keeps the other species out" goes too far.** 105 of the 138 pairs that did not
   amplify have seven or more mismatches, and the reports give no Tm for a site the 3' rule refuses. Measured
   since ([`../2026-12-03_v3.0.0_three_prime_sites`](../2026-12-03_v3.0.0_three_prime_sites/README.md)): of
   the 90 non-amplifying pairs listed with a 3' refusal only, 81 have a refused site under the Tm as well.
3. The table of the probe pairs scored on primers alone (`tables_taqman_primers_alone.md`) has 16 positive
   calls where the reaction with its probe gave no signal. They are not errors of the primers: all 16
   amplified with the primers alone at the bench.
4. "All but six … amplified with the primers alone": the six are absent from the table of primers alone; they
   are not shown not to amplify.
5. One template (AP011276.1) has an `N` under the reverse primers of HYPO and CID2, where the laboratory's
   template had a base. The HYPO miss does not depend on it.
