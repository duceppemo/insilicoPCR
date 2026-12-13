# Why the share of 3.1.2 reads low: the informative reads that do not hold a product (part R, settle samples)

2026-12-13. Step 1 of Change 1 of the rework of reads ("measure first", in the plan of the rework the maintainer
approved on 2026-12-12; the protocol's addition of the same date): for each informative read pair of a product
called from reads that does not hold the product, why not. No program change; release 3.1.2, on **settle samples
only**. Nothing here is scored against a rule: it settles the design of Change 1 before its code.

## What was run

Release 3.1.2 (the ZIP of the settle baseline, `results/2026-12-12_v3.1.2_partR_settle_baseline`), at its
defaults with `--keep-work`, on 50 settle samples (`validation/partR/share_losses/samples.tsv`; the script checks
each against the design files and takes its files from the settle input folders that `settle_inputs.py` made):

- part A, series T at 100% and 50%: every settle pair of set E (6 pairs, 12 samples) and set B (4 pairs, 8 samples);
- part B (simulated): its 10 settle samples;
- part C (simulated): its 20 settle samples.

```bash
APP=insilicoPCR-3.1.2/insilicoPCR-linux-x64/run-insilicoPCR.sh  # the release, unpacked
APP_DIR=insilicoPCR-3.1.2/insilicoPCR-linux-x64
JDK=...    # a JDK 25 or later (javac): the app's runtime has none
WORK=...   # the folder of the settle runs (input/<part> by settle_inputs.py)
OUT=...    # the folder of the tables
validation/partR/share_losses/run_keepwork.sh $APP $WORK 3.1.2
validation/partR/share_losses/measure.sh $APP_DIR $JDK $WORK 3.1.2 $OUT
for f in $OUT/*_products.tsv $OUT/*_reads.tsv; do gzip -9n -c $f > $(basename $f).gz; done   # into this folder
```

8 threads, `nice -n 10`, one run at a time. Every run ended with exit 0 (`<part>.status`). The runs' `log.txt`
give 249 s (A_E_T), 322 s (A_B_T), 267 s (S_B) and 851 s (S_C); the `log.txt` of the baseline's runs of all of
parts B and C give 275 and 851 s.

`ShareLosses.java` runs on the build's own jar: the reads each sample searched (`work/<sample>/<sample>_baitedReads.fasta`),
the primer sites the rules accepted on them (`_baitedReads.blast.txt`), the build's own `ReadLevelCaller.evaluate`,
`Products`, `SiteTable` and `SiteRules`, and the run's own search for primer sites (reached by reflection), run
again on the reads to see the sites the rules reject. It works out the supporting, informative and elsewhere read
pairs of each product again, as `ReadLevelCaller.call` does, and checks them, with each product's sizes and the
size shown, against the build's counts; it checks them against `report.tsv` both ways, by version
(`ProbeDetected`): each of its 184 rows with read counts is a product with the same counts, and each product that 2
reads or more hold has such a row. **No difference** on any part (the `Differences` table of `summary.md`). Of the
186 products, 2 are held by one read only and have no row (`V_ins50` at 200 bp in two samples of part B). Each
informative read pair that does not hold its product is then given one class (the header of `ShareLosses.java`),
and `summarize.py` calls it a **version** or an **error**:

- a version: it holds another product of the assay, or the other primer's site at another size, or the bases of
  the site that makes it a loss (the far primer's, rejected by the rules or not proposed by the search, or the
  probe's; as the read shows them, either strand) are shown by another lost read pair of the same product too;
- an error: those bases are shown by no other lost read pair of the product, or the read ends before the far
  primer (none here).

A single site is taken for a sequencing error; it is a guess, and at a low share one read pair of a real version
looks the same, which is why the samples are at 100% and 50%. The classes look at the far primer's and the probe's
sites only: a read that differs from the product elsewhere, and holds both sites, holds the product.

## Files

- `summary.md`: the tables of `summarize.py`.
- `<run>_products.tsv.gz`: one row per product called from reads, its supporting, informative and elsewhere read
  pairs as the build counts them, and its lost read pairs by class.
- `<run>_reads.tsv.gz`: one row per lost read pair: its class and what decided it (the site, its mismatches and
  gaps, why the rules reject it, and its bases as the read shows them).

## Result

- **Lost read pairs.** Of 3,205 informative read pairs, 928 do not hold their product: set B of part A 456 of
  1,509, part B 453 of 919, part C 19 of 749, set E of part A none. Set E has 28 informative read pairs on 14
  products of 2 assays, at 152 and 211 bp: longer than its 144-base reads, they are held by merged pairs only.
- **At a true share of 100%, almost all of the loss is errors.** In set B, 130 of the 144 lost read pairs of the
  12 products at a true share of 100% (the 8 of `Bru_genus`, which both strains of a pair hold, and 4 at 100% of
  the sample) are single sites; taken out of the informative read pairs, the share moves from 14.3 points low to
  1.6 (mean over the 12; `Bru_genus` 85.8% to 98.5%). Of the 178 errors of set B (both
  shares), the far primer's site is rejected by the rules in 114 (1 mismatch in 85, 2 in 24, 3 in 4, 1 mismatch
  and 1 gap in 1) or not proposed in 61, and the probe's site is rejected in 3. The 14 versions at 100% are
  recurring sites of `Bru_genus` (10) and BS (2), and BS's far primer at another size (2).
- **Part C** moves from 97.2% to 100.0%: its 19 errors are rejected far primer sites, 18 of `V_ins50` and 1 of
  `V_ins1000`. The simulated samples share their reads, and the 19 are 4 read sequences: 9 and 8 samples show the
  same two reads of `V_ins50`.
- **At 50%, most of the loss is the other strain.** Of the 312 lost read pairs of set B at 50%, 264 are versions:
  the second strain's reads at the same locus, whose far primer the rules refuse there (BA-R and BM_10-R with one
  mismatch in the 3' window, penalty 2; 18 to 52 read pairs per sample, at 50% only), or whose far primer lies at
  another size (BS-F at 85 bp for 102 bp: 68 read pairs, 31 and 36 of them in B01-T050 and B03-T050). These are what the share
  of the locus counts, as decided on 2026-12-12. With the 48 errors taken out, set B at 50% reads 46.8% on average
  (now 42.3%; 3.2 points low).
- **Part B**: 422 of its 453 lost read pairs are versions: the other version's product (208, `V_del60` and
  `V_ins50`), the other primer's site at another size (48), and recurring bases where the far primer would be
  (166: the changed versions of `V_ins200`, 53, and `V_ins1000`, 39, longer than a read, and of `V_del60`, 65, and
  `V_ins50`, 9). 31 are single sites.
- **Set E at 50%** reads 100% on its 6 products, for a true share of 50% (each a product of the minor strain only,
  in `truth.tsv`), on 1 or 2 read pairs each: no read of the other strain carries the primer at that locus, as the
  share of the locus intends; no read pair is lost.

## What it changes in the design of Change 1

The assignment of reads to versions must tell a read's own errors from a version: a read whose differences from a
known version are its own (shown by no other read pair) is that version's, and differences that two read pairs or
more share make a version of their own, counted in the denominator (the "another version" of the plan), whether or
not the rules accept its primer sites. On these samples that alone takes the *Brucella* share at 100% from 14
points low to under 2, and keeps the second strain in the denominator at 50%. The plan of the rework (Change 1) is
updated with these numbers.
