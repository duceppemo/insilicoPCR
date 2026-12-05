# insilicoPCR 3.0.0 on Döring et al. 2019 (level 1)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-02. Data set: [`level1/doring2019`](../../level1/doring2019/SOURCE.md). Rules:
[`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

829 pairs of a forward primer and a cloned immunoglobulin gene, each run three times with plain Taq at 55 or
57 °C and read on a gel: 365 gave a band, 464 gave none.

## What was run

```bash
python3 -I validation/level1/doring2019/build.py $WORK Homo_sapiens_IGH_functional_exon_exp.fasta
$APP/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers.fasta -o $WORK/out_primary -t 16
$APP/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers.fasta -o $WORK/out_paper -t 16 \
    --oligo-conc 200 --mg 1.5 --dntp 0.2
python3 -I validation/scripts/score.py --truth validation/level1/doring2019/truth.tsv \
    --results $WORK/out_primary/results.json --out $RECORD --label primary
python3 -I validation/scripts/score.py --truth validation/level1/doring2019/truth.tsv \
    --results $WORK/out_paper/results.json --out $RECORD --label paper
```

## Result

**Primary run (defaults, `ta=55` or `ta=57`):**

| | in silico positive | in silico negative |
|---|---|---|
| band on the gel (365) | 139 | **226** missed |
| no band (464) | **0** extra | 464 |

- Exclusivity agreement: 464 of 464, 100% (95% interval 99.2 to 100).
- Inclusivity agreement: 139 of 365, 38.1% (33.2 to 43.2).

With the paper's reaction (`--oligo-conc 200 --mg 1.5 --dntp 0.2`): 136 of 365, and 464 of 464.

**Whenever the program reports a product here, the gel showed a band. It reports one for under half of the
bands.**

## What the 226 missed pairs are

By the number of mismatches the source counts between the primer and the template:

| Mismatches | Band on the gel | Called positive | Missed: 3' rule | Missed: Tm | Missed: no site found |
|---|---|---|---|---|---|
| 0 | 54 | 54 | | | |
| 1 | 62 | 42 | 20 | | |
| 2 | 56 | 33 | 23 | | |
| 3 | 17 | 7 | 8 | 2 | |
| 4 | 12 | 2 | 7 | 2 | 1 |
| 5 | 7 | 0 | 1 | 6 | |
| 6 | 18 | 1 | 0 | 17 | |
| 7 | 40 | 0 | 1 | 39 | |
| 8 to 12 | 99 | 0 | 18 | 80 | 1 |

`disagreements.tsv` gives each pair its cause:

- **`rule-strict`, 127 pairs (up to 7 mismatches, where the primer's place is known).** 60 are the 3' rule: a
  mismatch within the last five bases, in a primer that otherwise differs little (43 of them have one or two
  mismatches in all). 66 are the Tm: the site melts 2 to 36 °C below what is needed, and the reaction still
  gave a band. One has no site the search reports.
- **`unexplained`, 99 pairs (8 to 12 mismatches).** Where the primer lay in the clone is not known: the
  authors themselves call the place uncertain, and the clone holds sequence that is not published.

The primers of Set 2 (Tiller et al. 2008) end in bases that most of these genes share and differ from them
further up: 125 of their 165 bands are missed, against 101 of 200 for Set 1.

**No pair is a `defect`.** `site_scan.tsv` is an exhaustive check (`scripts/SiteScan.java`, the release's own
Tm code): for every primer, every position of every template on both strands. A window that pairs with the
primer's last five bases and reaches the Tm needed exists for exactly the 139 pairs the program calls
positive, and for none of the 690 it calls negative; the Tm it reports is the scan's.

## The weakest site against the gel

For the pairs the 3' rule does not reject and for which a Tm is reported, the forward site's Tm less the Tm
needed:

| Tm less needed | Band | No band |
|---|---|---|
| below -20 | 42 | 276 |
| -20 to -10 | 78 | 8 |
| -10 to -5 | 13 | 1 |
| -5 to 0 | 13 | 0 |
| 0 or more | 139 | 0 |

Among the pairs the 3' rule rejects: 78 bands, 101 without.

So in this reaction the line between a band and none lies some 10 to 20 °C below the one the program draws.
The Tm still orders the pairs: nothing without a band is above -5 °C.

## What this record does not say

- This is an end-point reaction on a plasmid, 25 cycles, read by eye. A plasmid is a very strong template:
  a primer that anneals poorly still gives a band. It is the easy case for a reaction and the hard one for a
  rule made to say what a diagnostic assay detects.
- The templates are rebuilt in part: only the forward primer's site is the experiment's own sequence.
- 20 primers, one reverse primer, one gene family: pairs of one primer are not independent.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.

## Corrections of 2026-12-03 (review)

The stored tables re-score exactly.

1. **About half of the 99 `unexplained` pairs have a cause.** 60 of them are primers of Set 2 (Tiller). For 50
   of those, the source's own column `Position_3terminus` puts the nearest mismatch six or more bases from the
   3' end, and the program reports a site under the Tm: by the protocol's list they are `rule-strict` (Tm).
   The causes then read about 177 `rule-strict` (Tm about 116, the 3' rule 60, no site 1) and about 49
   `unexplained`. **In this data set the Tm, not the 3' rule, is the first cause of a miss.**
2. **Every template holds the reverse primer's site twice**: the spacer that `build.py` adds ends with it. All
   139 positive pairs therefore show two products. No call changes.
3. The reaction ran **25 cycles** (`SOURCE.md`).
4. The Tm of the sites that the 3' rule refuses, which the reports do not give, is now measured:
   [`../2026-12-03_v3.0.0_three_prime_sites`](../2026-12-03_v3.0.0_three_prime_sites/README.md).
