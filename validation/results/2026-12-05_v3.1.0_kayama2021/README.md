# insilicoPCR 3.1.0 and 3.0.0 on Kayama et al. 2021 (level 1): the judgement of the `three-prime` call

Runs of 2026-12-05 (GitHub's clock: 2026-12-06, about 00:40 UTC). Data set:
[`level1/kayama2021`](../../level1/kayama2021/SOURCE.md), as merged in PR #186 (`e6b0827`). Rules:
[`PROTOCOL.md`](../../PROTOCOL.md), its two additions of 2026-12-05, both committed before any run.

72 primer sets on 31 synthetic 16S rRNA templates (made from their oligos), 2,232 gel results: 554 bands, 1,678
none. GoTaq, 33 cycles, annealing at 56 °C, so a site needs 51 °C.

**The outcome: the data cannot judge the call.** The primary run of 3.1.0 calls 7 pairs `three-prime`, of 2 groups
of primer sets, under the protocol's minimum of 30 pairs of 5 groups. By the rule fixed before the run, the call is
to ship off by default (`--3p-flag-penalty 0`) until another data set judges it (maintainer, 2026-12-06: a pull
request and its review now, the release later).

## What was run

From the repository's root, with `SOURCES` the download folder of `build.py fetch`, `WORK` a work folder, `APP310`
and `APP300` the published Linux ZIPs of 3.1.0 and 3.0.0 unpacked:

```bash
RECORD=validation/results/2026-12-05_v3.1.0_kayama2021
python3 -I validation/level1/kayama2021/build.py build "$SOURCES" "$WORK"
for v in 3.1.0 3.0.0; do
  app=$APP310; [ "$v" = 3.0.0 ] && app=$APP300
  "$app/run-insilicoPCR.sh" -i "$WORK/templates" -p "$WORK/primers.fasta" -o "$WORK/out_v${v}_primary" -t 16
  "$app/run-insilicoPCR.sh" -i "$WORK/templates" -p "$WORK/primers.fasta" -o "$WORK/out_v${v}_conc500" -t 16 \
      --oligo-conc 500
done
# The four results.json, their fields Input, Primer file and Output folder emptied, as results_<run>.json.gz
# (gzip -9 -n), <run> one of v3.1.0_primary, v3.1.0_conc500, v3.0.0_primary, v3.0.0_conc500. Then, for each run:
gzip -dc "$RECORD/results_<run>.json.gz" > results_<run>.json
python3 -I validation/scripts/score.py --truth validation/level1/kayama2021/truth.tsv \
    --results results_<run>.json --out "$RECORD" --label <run> --needed-tm 51
# For each setting (primary: 250 nM; conc500: 500 nM):
python3 -I validation/scripts/three_prime_call.py --truth validation/level1/kayama2021/truth.tsv \
    --results "$RECORD/results_v3.1.0_<setting>.json.gz" --primers "$WORK/primers.fasta" \
    --out "$RECORD" --label v3.1.0_<setting>
"$APP310/runtime/linux/jdk/bin/java" -cp "$APP310/insilicoPCR.jar" validation/scripts/SiteScan.java \
    "$WORK/primers.fasta" "$WORK/templates" 3 0.8 <250 or 500> 3 | LC_ALL=C sort | gzip -9 -n \
    > "$RECORD/site_scan_<setting>.tsv.gz"
# And, from the record folder, for each run:
(cd "$RECORD" && python3 -I causes.py --pairs pairs_<run>.tsv --results results_<run>.json.gz \
    --scan site_scan_<setting>.tsv.gz --truth ../../level1/kayama2021/truth.tsv --needed-tm 51 \
    --out disagreements_<run>.tsv)
```

`APP310` is `insilicoPCR-3.1.0-linux-x64.zip`, sha256
`87529d5bb99e38df0d4588303c181da06a97ade5dd01864a9fcb88549e469c7c`; `APP300` the 3.0.0 ZIP of the protocol. Each
run took about a second. These four are the only runs of any version on the set. `validation/scripts/rescore_all.sh`
scores them again with the other records.

**Paths and times.** In the copies of the program's output kept here, the three fields that named folders of the
computer the runs were made on are emptied; nothing else in them is changed. That computer's clock was set back by
about 45 minutes during the session, so the dates in the runs' `run.json` (not kept here) put the primer file's
change after the run; its sha256 there (`8dd8df5f…`) is that of the file `build.py build` makes.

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
| primary | 7 (penalty 2: 4; 3: 3) | 7, 100% (64.6 to 100) | 2 (set 43, set 50) | 6 (penalty 4: 4; 6: 2) | 4, 66.7% (30.0 to 90.3) |
| `--oligo-conc 500` | 9 | 9, 100% (70.1 to 100) | 2 | 8 | 5, 62.5% (30.6 to 86.3) |

With `three-prime` taken as positive, the primary run's inclusivity is 63 of 554 (11.4%), its exclusivity unchanged;
as negative, the figures of 3.0.0. No pair has a product of one primer alone. All 7 bands agree with the call's
reading (a product the reaction may make), but 7 pairs of 2 sets cannot say how often that holds.

**Refused above the flag line, a reading settled after a review.** The protocol's second addition counts a pair
called `none` whose primers' reasons say the 3' rule alone refuses a site that reaches the Tm needed. As first
scored, a primer whose only accepted sites are flagged ones (its reason: "its only accepted sites fail the 3' rule,
kept by the flag line ...") was not counted as such, and two pairs were left out: set 43 on T05 (a band) and set 53
on T04 (no band), each a forward primer with only flagged sites, facing a reverse site refused at penalty 4. A
review showed that the reason says just that of the primer, and they are counted since (4 of 6 with a band, where
the first scoring gave 3 of 4). This was decided after the numbers were seen; the outcome does not depend on it.
The rule reads the reasons only: of the 8 pairs at 500 nM, set 52 on T14 has its two sites facing away from each
other, so they would give no product even if the 3' rule accepted them.

## Why the set holds so few

Most bands of this set do not come from primer sites that the Tm rule, or any rule on a site's Tm, would weigh:

- **The missed bands.** For each pair the program misses, `site_scan_primary.tsv.gz` gives the best Tm of each
  primer over every window of its length on the template, on either strand, placed without a gap, whatever its 3'
  end (the release's own Tm code, at the defaults, to 0.001 °C). For the weaker primer of a missed pair, that Tm has
  a median of 27.4 °C (quartiles 22.4 and 33.7 °C), 24 °C under the 51 °C needed; for the pairs with no band it is
  26.2 °C (20.7 and 31.9). Only 4 of the 491 missed pairs have a window reaching 51 °C for both primers. Set 1 gives
  a band on 30 of the 31 templates; on 28 of those 30 its weaker primer has no window above 36 °C (median 19.1 °C).
- **The extra pairs.** Each of the 12 is a set on a template where both its primers pair perfectly (their Tms 60.5
  to 79.2 °C): the template it was designed on, by its perfect match. The gel shows no band. Seven are the seven
  sets that pair perfectly with template 18, none of which has a band there, while template 18 has 13 bands with
  other sets. Of the 65 sets with a perfectly matched template, 53 have a band on it.

The paper designed its primers with "high homology to the target template and low homology to others", and says
that conventional design "does not predict the amplification in the template DNA other than the intended one",
which is what its network was trained for. That these bands are not predicted by similarity is this record's
reading of the scan, not the paper's statement.

## Every disagreement gets a cause (`disagreements_<run>.tsv`, all four runs)

The rule was chosen by the maintainer on 2026-12-06, **after the runs**, between three offered (all missed pairs
`rule-strict`; all `unexplained`; split by the scan). It is applied by `causes.py`, to the Tm to 0.001 °C (a first
scoring used the scan to 0.1 °C, which put set 50 on T13, at 50.999 °C, among the `rule-strict` pairs):

| Cause | 3.1.0 primary | 3.0.0 primary | 3.1.0, 500 nM | 3.0.0, 500 nM | What it is |
|---|---|---|---|---|---|
| `rule-strict` | 4 | 11 | 5 | 14 | Missed; each primer has a window reaching 51 °C. In 3.1.0: set 43 on T14, T21 and T30 (refused by the 3' rule alone, penalties 4 to 6) and on T05 (forward site flagged, reverse refused at penalty 4); at 500 nM also set 50 on T12. 3.0.0 adds the pairs 3.1.0 calls `three-prime` |
| `truth` | 4 | 4 | 4 | 4 | Missed; set 51 on T09, T10, T29, T30, where set 34, the same primer pair, has no band (protocol, second addition) |
| `unexplained` | 483 missed, 12 extra | 483 missed, 12 extra | 480 missed, 12 extra | 480 missed, 12 extra | Missed: one primer has no window reaching 51 °C, so a site that made the band cannot be shown. Extra: both primers pair perfectly and there is no band |

The 12 extra pairs fit the words of `rule-lenient` ("the program accepts a site that failed at the bench"), but
each is a perfect match of both primers on the template the set was designed on, at Tms of 60.5 to 79.2 °C: no rule
on a site's Tm or 3' end would refuse them, and why the gel shows no band cannot be shown from the paper, so they
are `unexplained`, as the maintainer chose. They are consistent with the gel missing some products; they do not
show it.

No pair is a `defect` or `search-reach`. For the 4 `rule-strict` pairs of the primary run, each window the scan
finds at or above 51 °C is a site the program accepts, flags, or names in `no_product.tsv` with its Tm. In the
other missed pairs, six windows of a primer reach 51 °C that the program does not name in its reasons:

- three end in a 3' mismatch and lie beyond the search's documented reach (4 substitutions from the primer, and no
  8 bases in a row in common): set 32's forward primer on T04 (54.4 °C), set 33's on T19 (53.4 °C) and set 15's on
  T29 (51.8 °C);
- three are the program's own site, read lower by its alignment than by a placement without a gap: set 30's reverse
  primer and set 31's forward primer on T29 (the place the program names, at 50.7 and 51.9 °C, against 54.6 and
  55.7 °C), and set 54's forward primer on T14 (49.7 against 52.0 °C): the difference that
  [`2026-12-03_v3.0.0_three_prime_sites`](../2026-12-03_v3.0.0_three_prime_sites/README.md) describes.

In each of the six the other primer has no window above 36 °C (set 54's reverse primer: 29.4 °C), so no call would
change. The rule `rule-strict` takes each primer's best window anywhere on the template; for the 4 pairs it names,
the two windows face each other.

**Reading the tables of `score.py` for 3.1.0.** Release 3.1.0 gives the Tm of a site the 3' rule refuses, so
`score.py`'s `rejected` column counts such a primer as `tm`, not `3prime`, and "the weakest site" row "rejected by
the 3' rule" is empty: the 3' refusals are among the Tm rows. And for a primer whose only accepted sites are
flagged ones (92 pairs of the primary run, 23 with a band), `BestSiteTm`, which `score.py` takes, is that of its
best site that is not flagged: such pairs stand lower in "the weakest site" table than their flagged sites melt.
`disagreements_*.tsv` gives each reason in full.

## What this record does not say

It does not say how well the program predicts PCR on 16S templates with Kayama's primers in general: the gel's
bands are largely not explained by any site of the pair. The inclusivity of 10% is the agreement with this gel, by
the protocol's rules, and is not compared with other data sets.
