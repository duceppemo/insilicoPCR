# insilicoPCR 3.1.0 and 3.0.0 on Kayama et al. 2021 (level 1): the judgement of the `three-prime` call

2026-12-05 (runs; GitHub's clock: 2026-12-06 00:4x UTC). Data set: [`level1/kayama2021`](../../level1/kayama2021/SOURCE.md),
as merged in PR #186 (`e6b0827`). Rules: [`PROTOCOL.md`](../../PROTOCOL.md), its two additions of 2026-12-05, both
committed before any run.

72 primer sets on 31 synthetic 16S rRNA templates (made from their oligos), 2,232 gel results: 554 bands, 1,678
none. GoTaq, 33 cycles, annealing at 56 °C, so a site needs 51 °C.

**The outcome: the data cannot judge the call.** The primary run of 3.1.0 calls 7 pairs `three-prime`, of 2 groups
of primer sets, under the protocol's minimum of 30 pairs of 5 groups. By the rule fixed before the run, the call is
to ship off by default (`--3p-flag-penalty 0`) until another data set judges it (maintainer, 2026-12-06: a pull
request and its review now, the release later).

## What was run

```bash
python3 -I validation/level1/kayama2021/build.py build $SOURCES $WORK     # the same files as the stored work folder
for v in 3.1.0 3.0.0; do
  $APP_v/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers.fasta -o $WORK/out_v${v}_primary -t 16
  $APP_v/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers.fasta -o $WORK/out_v${v}_conc500 -t 16 --oligo-conc 500
done
python3 -I validation/scripts/score.py --truth validation/level1/kayama2021/truth.tsv \
    --results $WORK/out_<run>/results.json --out $RECORD --label <run> --needed-tm 51          # each of the four runs
python3 -I validation/scripts/three_prime_call.py --truth validation/level1/kayama2021/truth.tsv \
    --results $WORK/out_v3.1.0_<setting>/results.json --primers $WORK/primers.fasta --out $RECORD --label v3.1.0_<setting>
$APP_3.1.0/runtime/linux/jdk/bin/java -cp $APP_3.1.0/insilicoPCR.jar validation/scripts/SiteScan.java \
    $WORK/primers.fasta $WORK/templates 3 0.8 250 | sort | gzip -9 -n > site_scan.tsv.gz
python3 -I causes.py --pairs pairs_<run>.tsv --results results_<run>.json.gz --scan site_scan.tsv.gz \
    --truth ../../level1/kayama2021/truth.tsv --needed-tm 51 --out disagreements_<run>.tsv   # the two primary runs
```

`$APP_3.1.0` is the published `insilicoPCR-3.1.0-linux-x64.zip` unpacked, sha256
`87529d5bb99e38df0d4588303c181da06a97ade5dd01864a9fcb88549e469c7c`; `$APP_3.0.0` the 3.0.0 ZIP of the protocol. Each
run took 2 seconds. These four are the only runs of any version on the set.

## Result

| Run | in silico + / gel + | missed | no answer, gel + | extra | in silico − / gel − | Inclusivity | Exclusivity |
|---|---|---|---|---|---|---|---|
| 3.0.0, primary | 56 | 498 | 0 | 12 | 1,666 | 56 of 554, 10.1% (7.9 to 12.9) | 1,666 of 1,678, 99.3% (98.8 to 99.6) |
| 3.1.0, primary | 56 | 491 | 7 | 12 | 1,666 | 56 of 547, 10.2% (8.0 to 13.1) | 1,666 of 1,678, 99.3% (98.8 to 99.6) |
| 3.0.0, `--oligo-conc 500` | 56 | 498 | 0 | 12 | 1,666 | 56 of 554, 10.1% | 1,666 of 1,678 |
| 3.1.0, `--oligo-conc 500` | 56 | 489 | 9 | 12 | 1,666 | 56 of 545, 10.3% | 1,666 of 1,678 |

The calls of 3.0.0 and 3.1.0 differ only on the 7 pairs (primary) that 3.0.0 calls `none` and 3.1.0 `three-prime`.
`tables_<run>.md` gives every table of the protocol, `pairs_<run>.tsv` every pair, `results_<run>.json.gz` the
program's own output.

### The `three-prime` call (`three_prime_v3.1.0_<setting>.md`)

| Setting | `three-prime` pairs | with a band | Groups of sets | Refused above the flag line | with a band |
|---|---|---|---|---|---|
| primary | 7 (penalty 2: 4; 3: 3) | 7, 100% (64.6 to 100) | 2 (set 43, set 50) | 4 (penalty 4: 2; 6: 2) | 3 |
| `--oligo-conc 500` | 9 | 9, 100% (70.1 to 100) | 2 | 5 | 4 |

With `three-prime` taken as positive, the primary run's inclusivity is 63 of 554 (11.4%), its exclusivity unchanged;
as negative, the figures of 3.0.0. No pair has a product of one primer alone. All 7 bands agree with the call's
reading (a product the reaction may make), but 7 pairs of 2 sets cannot say how often that holds.

## Why the set holds so few

Most bands of this set do not come from primer sites that the Tm rule, or any rule on a site's Tm, would weigh:

- **The missed bands.** For each pair the program misses, `site_scan.tsv.gz` gives the best Tm of each primer over
  every window of its length on the template, on either strand, placed without a gap, whatever its 3' end (the
  release's own Tm code, at the defaults). For the weaker primer of a missed pair, that Tm has a median of 27.4 °C
  (quartiles 22.4 and 33.7 °C), 24 °C under the 51 °C needed; for the pairs with no band it is 26.1 °C (20.7 and
  31.9). Only 5 of the 491 missed pairs have a window reaching 51 °C for both primers. Set 1 gives a band on 30 of
  the 31 templates, while on 29 of them its weaker primer has no window above 36 °C (median 19.2 °C).
- **The extra pairs.** Each of the 12 is a set on a template where both its primers pair perfectly (Tm 60 to 75 °C):
  the template it was designed on, by its perfect match. The gel shows no band. Seven are the seven sets that pair
  perfectly with template 18, none of which has a band there, while template 18 has 13 bands with other sets. Of
  the 65 sets with a perfectly matched template, 53 have a band on it.

The paper says as much of its own design: primers of "high homology" to their target and "low homology" to the
others gave 554 bands, and similarity did not predict them, which is what its network was trained for.

## Every disagreement gets a cause (`disagreements_v3.1.0_primary.tsv`, `disagreements_v3.0.0_primary.tsv`)

The rule was chosen by the maintainer on 2026-12-06, **after the runs**, between three offered (all missed pairs
`rule-strict`; all `unexplained`; split by the scan). It is applied by `causes.py`:

| Cause | 3.1.0 primary | 3.0.0 primary | What it is |
|---|---|---|---|
| `rule-strict` | 5 | 12 | Missed; each primer has a window reaching 51 °C. In 3.1.0: set 43 on T14, T21, T30 (refused by the 3' rule alone, penalties 4 to 6) and on T05 (forward site flagged, reverse refused at penalty 4); set 50 on T13 (reverse site 50.9 °C, penalty 3). 3.0.0 adds the 7 `three-prime` pairs |
| `truth` | 4 | 4 | Missed; set 51 on T09, T10, T29, T30, where set 34, the same primer pair, has no band (protocol, second addition) |
| `unexplained` | 482 missed, 12 extra | 482 missed, 12 extra | Missed: one primer has no window reaching 51 °C, so a site that made the band cannot be shown. Extra: both primers pair perfectly and there is no band |

No pair is a `defect` or `search-reach`. For the 5 `rule-strict` pairs, each window the scan finds at or above
51 °C is a site the program accepts, flags, or names in `no_product.tsv` with its Tm, within 0.1 °C. In the other
missed pairs, six windows of a primer reach 51 °C that the program does not name: five end in a 3' mismatch
(their last five bases do not pair; the program names instead the site most like the primer), and one is the
program's own site, set 54's forward primer on T14 at 90-112, which it gives at 49.7 °C where a placement without
a gap gives 52.0 °C: the difference between the program's alignment and a gapless placement that
[`2026-12-03_v3.0.0_three_prime_sites`](../2026-12-03_v3.0.0_three_prime_sites/README.md) describes. In each of the
six the other primer has no window above 36 °C (set 54's reverse primer: 29.4 °C), so no call would change.

**Reading the tables of `score.py` for 3.1.0.** Release 3.1.0 gives the Tm of a site the 3' rule refuses, so
`score.py`'s `rejected` column counts such a primer as `tm`, not `3prime`, and "the weakest site" row "rejected by
the 3' rule" is empty: the 3' refusals are among the Tm rows. `disagreements_*.tsv` gives each reason in full.

## What this record does not say

It does not say how well the program predicts PCR on 16S templates with Kayama's primers in general: the gel's
bands are largely not explained by any site of the pair, and the 12 perfectly matched pairs without a band show
that the gel misses products too. The inclusivity of 10% is the agreement with this gel, by the protocol's rules,
and is not compared with other data sets.
