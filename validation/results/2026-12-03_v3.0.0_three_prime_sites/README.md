# The Tm of the sites that the 3' rule refuses (3.0.0, from the stored records)

2026-12-03. No new run of the program: a measurement on the sequences of nine primary runs, made after a
review showed that the records spoke of sites "passing the Tm" without knowing it. Release 3.0.0 does not
work out the Tm of a site that fails the 3' rule, and its reports leave it empty.

## What was done

```bash
python3 -I validation/scripts/three_prime_tm.py --results $RECORD/results_<run>.json.gz \
    --primers $WORK/primers.fasta --sequences <the FASTA files that were run> --out sites.tsv
awk -F'\t' 'NR>1{print $1"|"$2"|"$3"\t"$6"\t"$7}' sites.tsv | java -cp $APP/insilicoPCR.jar:. SiteTm 3 0.8 250
python3 -I validation/scripts/three_prime_table.py validation/results validation/results/2026-12-03_v3.0.0_three_prime_sites
```

For each row of a no-product report whose reason is the 3' rule, the reported best site is cut out of the
sequence with three bases on either side, and `SiteTm.java` gives the highest Tm of the oligo placed on any
window of its length there, with the release's own Tm code at the defaults (3 mM Mg2+, 0.8 mM dNTP, 250 nM).
`sites_<record>.tsv.gz` holds every site with its penalty, the Tm needed and the Tm found; `tables.md` the
three tables.

**How far to trust it.** The oligo is placed without a gap. On 341 sites that the program rejects on the Tm,
whose Tm it does report, this measure is within 0.1 °C for 220, lower for 99 (weak sites, where the program
allows a gap or unpaired 5' bases) and higher for 22 (by 0.2 to 3 °C near the line, more on sites far under
it). A site within a degree of the line could fall on either side.

## Result

Pairs called negative for which the only reasons listed are 3' refusals, **whose refused sites all reach the
Tm needed**: for these the 3' rule is all that stands between the pair and a product.

| Record | Laboratory result | Penalty 1 | 2 | 3 | 4 | 5 or more |
|---|---|---|---|---|---|---|
| Knight (real-time, Ct) | works | 8 | 10 | 4 | 1 | 0 |
| | impaired | 5 | 8 | 5 | 1 | 3 |
| | failed | 0 | 1 | 0 | 0 | 0 |
| Döring (gel, 25 cycles) | band | 21 | 16 | 10 | 5 | 2 |
| | no band | 0 | 1 | 0 | 0 | 2 |
| eDNAssay, primers alone (45 cycles) | amplified | 8 | 3 | 8 | 7 | 1 |
| | not amplified | 0 | 0 | 0 | 6 | 3 |
| MTBC (gel) | no band | 0 | 1 | 0 | 1 | 3 |
| Bruce-ladder (gel, by species) | band | 0 | 1 | 0 | 0 | 0 |
| | no band | 0 | 0 | 0 | 0 | 22 |
| E. coli (gel) | band | 2 | 0 | 0 | 0 | 0 |
| | no band | 0 | 0 | 0 | 2 | 0 |
| Hoover, 31 genomes (expected by species) | expected negative | 0 | 14 | 6 | 0 | 0 |
| Hoover, RefSeq (expected by species) | expected negative | 0 | 1,606 | 1,194 | 0 | 0 |
| | expected positive | 0 | 10 | 4 | 0 | 0 |

`tables.md` gives the same for every pair, and for the pairs with a refused site **under** the Tm, which are
most of the negatives of the assemblies: there the reported site is a chance one or a distant relative, and
the 3' rule is not what refuses the product (Xylella 21 of 21, E. coli 188 of 190, eDNAssay 81 of 90
non-amplifying pairs, Döring 98 of 101 pairs without a band).

- With a laboratory result behind them, pairs at **a penalty of 1 to 3** amplify in 69 cases and fail to in 2
  (Döring 47 and 1, eDNAssay 19 and 0, E. coli 2 and 0, Bruce-ladder 1 and 0, MTBC 0 and 1), and in Knight 22
  work, 18 are impaired and 1 fails.
- At **5 or more**, 3 amplify and 30 do not, 22 of the 30 being one primer made to tell a vaccine strain apart
  (Bruce-ladder *rpsL*); Knight has 3 impaired templates there.
- At **4** the counts are 12 and 9.
- The Hoover rows are not laboratory results and are not independent of the program (see that data set's
  notes): 2,800 pairs at a penalty of 2 or 3 where the assays are expected to stay negative. The refused
  sites melt at 59.0 °C (BA), 61.8 °C (BS) and 57.2 °C (BM_10) where 57 is needed; BM_10 is at the line.

## What this does not say

- The laboratory results are an end point (a band, any signal in 45 cycles) except in Knight. Whether a
  reaction that amplifies late counts as positive depends on how the assay is read.
- A pair's penalty is the highest among its refused primers; pairs with two refused primers are counted once.
