# Why the share of 3.1.2 reads low: the informative reads that do not hold a product (part R, settle samples)

2026-12-13. Step 1 of Change 1 of the rework of reads ("measure first", the plan approved on 2026-12-12; the
protocol's addition of the same date): for each informative read pair of a product called from reads that does not
hold the product, why not. No program change; release 3.1.2, on **settle samples only**. Nothing here is scored
against a rule: it settles the design of Change 1 before its code.

## What was run

Release 3.1.2 (the ZIP of the settle baseline, `results/2026-12-12_v3.1.2_partR_settle_baseline`), at its
defaults with `--keep-work`, on 50 settle samples (`validation/partR/share_losses/samples.tsv`), taken from the
settle input folders that `settle_inputs.py` made and checked:

- part A, series T at 100% and 50%: every settle pair of set E (6 pairs, 12 samples) and set B (4 pairs, 8 samples);
- part B (simulated): its 10 settle samples;
- part C (simulated): its 20 settle samples.

```bash
validation/partR/share_losses/run_keepwork.sh $APP $WORK 3.1.2
validation/partR/share_losses/measure.sh $APP_DIR $JDK $WORK 3.1.2 $OUT
```

8 threads, `nice -n 10`, one run at a time; every run ended with exit 0 (A_E_T 250 s, A_B_T 322 s, S_B 269 s,
S_C 852 s: S_B and S_C as in the baseline, 276 and 851 s).

`ShareLosses.java` runs on the build's own jar: the reads each sample searched (`work/<sample>/<sample>_baitedReads.fasta`),
the primer sites the rules accepted on them (`_baitedReads.blast.txt`), the build's own `ReadLevelCaller.evaluate`,
`Products`, `SiteTable` and `SiteRules`, and the run's own search for primer sites (reached by reflection), run
again on the reads to see the sites the rules reject. It works out the supporting and informative read pairs of
each product again, as `ReadLevelCaller.call` does, and checks them against the build's counts, product by product,
and against every row of `report.tsv` that carries read counts: **no difference**, on 184 products and 184 rows
(`*_check.tsv` empty). Each informative read pair that does not hold its product is then given one class (the
header of `ShareLosses.java`), and `summarize.py` calls it a **version** or an **error**:

- a version: it holds another product of the assay, or the other primer's site at another size, or the bases that
  make it a loss (the far primer's or the probe's site as the read shows it, either strand) are shown by another
  lost read pair of the same product too;
- an error: those bases are shown by no other read pair (a sequencing error, most likely), or the read ends before
  the far primer (none here).

At a low share, one read pair of a real version looks like an error; that is why the samples are at 100% and 50%.

## Files

- `summary.md`: the tables of `summarize.py`.
- `<run>_products.tsv.gz`: one row per product called from reads, its supporting, informative and elsewhere read
  pairs as the build counts them, and its lost read pairs by class.
- `<run>_reads.tsv.gz`: one row per lost read pair: its class and what decided it (the site, its mismatches and
  gaps, why the rules reject it, and its bases as the read shows them).

## Result

- **Lost read pairs.** Of 3,205 informative read pairs, 928 do not hold their product: set B of part A 456 of
  1,509, part B 453 of 919, part C 19 of 749, set E of part A none (28 read pairs, 2 assays: its products are
  mostly longer than its 144-base reads).
- **What is lost at a locus that one version fills is sequencing error at the far primer.** Every error is a
  site's bases seen once: the far primer's site rejected by the rules (115 in set B, 1 or 2 mismatches; 19 in part
  C, all of `V_ins50`), or not proposed at all (62 in set B), and the probe's site 3 times. No read ends before the
  far primer. Taken out of the informative read pairs, the *Brucella* share at a true share of 100% moves from
  14.3 points low to 1.4 (mean over 12 products; `Bru_genus` 85.8% to 98.8%), and part C from 97.2% to 100.0%
  (`V_ins50` 86.5% to 100%).
- **What is lost to a version is the other strain, or the other version.** At 50%, 276 of the 456 lost read pairs
  of set B are versions: the second strain's reads at the same locus, whose far primer the rules refuse there
  (BA-R and BM_10-R with one mismatch in the 3' window, the bases recurring in tens of read pairs: what makes the
  assays species-specific), or with its far primer at another size (BS at 85 bp for 102 bp). These are what the
  share of the locus counts, as decided on 2026-12-12: with the errors taken out, set B at 50% reads 46.8% on
  average (now 42.3%). In part B, 422 of 453 are versions: the other version's product (256) or its reads (the
  changed versions of `V_ins200` and `V_ins1000`, longer than a read, 166 read pairs whose bases recur where the
  native far primer would be).
- **Set E at 50%** reads 100% (6 products) for a true share of 50%: the other strain lacks the locus, so no read of
  it carries the primer there, as the plan says (decision 1); no read pair is lost.

## What it changes in the design of Change 1

The assignment of reads to versions must tell a read's own errors from a version: a read whose differences from a
known version are its own (shown by no other read pair) is that version's, and differences that two read pairs or
more share make a version of their own, counted in the denominator (the "another version" of the plan), whether or
not the rules accept its primer sites. That alone takes the *Brucella* share at 100% from 14 points low to about 1,
and keeps the second strain in the denominator at 50%. The plan of the rework (Change 1) is updated with these
numbers.
