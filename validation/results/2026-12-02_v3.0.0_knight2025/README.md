# insilicoPCR 3.0.0 on Knight et al. 2025 (level 1)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-02. Data set: [`level1/knight2025`](../../level1/knight2025/SOURCE.md). Rules:
[`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`, before this run.

238 templates (223 changed, 15 unchanged) of 15 SARS-CoV-2 real-time assays, each run in the laboratory at
four amounts of template, at an annealing temperature of 55 °C.

## What was run

```bash
python3 -I validation/level1/knight2025/build.py $WORK
$APP/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers.fasta -o $WORK/out_primary -t 16
$APP/run-insilicoPCR.sh -i $WORK/templates -p $WORK/primers.fasta -o $WORK/out_conc900 -t 16 --oligo-conc 900
python3 -I validation/scripts/score.py --truth validation/level1/knight2025/truth.tsv \
    --results $WORK/out_primary/results.json --out $RECORD --label primary --needed-tm 50
python3 -I validation/scripts/score.py --truth validation/level1/knight2025/truth.tsv \
    --results $WORK/out_conc900/results.json --out $RECORD --label conc900 --needed-tm 50
```

`$APP` is the published `insilicoPCR-3.0.0-linux-x64.zip` unpacked (sha256 in the protocol). Every assay has
`ta=55`, so a site needs 50 °C. Each run took two seconds.

## Result

**Primary run (defaults, `ta=55`)**, scored pairs only (`works` against `failed`):

| | in silico positive | in silico negative |
|---|---|---|
| laboratory positive (168) | 136 | **32** missed |
| laboratory negative (8) | **0** extra | 8 |

- Inclusivity agreement: 136 of 168, 81.0% (95% interval 74.3 to 86.2).
- Exclusivity agreement: 8 of 8 (67.6 to 100): eight failed templates are too few to say much.
- The 62 `impaired` templates (detected, but late or lost at a low amount) are not in these figures: the
  program calls 6 of them positive and 56 negative.

With the paper's primer concentration (`--oligo-conc 900`): 141 of 168 (83.9%), 8 of 8; 11 of the 62 impaired
called positive.

The full tables are in `tables_primary.md` and `tables_conc900.md`, every pair in `pairs_*.tsv`, and the
program's own output in `results_*.json.gz`.

## What the 32 missed pairs are

`disagreements.tsv` gives each one its cause.

| Cause | Pairs | What rejected the site |
|---|---|---|
| `rule-strict` | 23 | **The 3' rule**: one mismatch within the last five bases of a primer (15 forward, 8 reverse) |
| `rule-strict` | 5 | The Tm of the forward primer: 47.7 to 49.0 °C where 50 is needed (all China N, three unpaired 5' bases and one mismatch) |
| `rule-strict` | 2 | The Tm of a probe: the 13-base probe of BVP 501Y on its unchanged template (44.7 °C), and a probe across a 6-base deletion (C4 ORF8, 48.0 °C) |
| `truth` | 2 | BVP 501Y in experiment SFN-058: the same printed templates are 7 to 12 cycles late in two other experiments |

No pair is a `defect`: in each, the program applied its rule as documented to the printed site.

### The 3' rule

The default rejects a primer site with any mismatch in its last five bases (`--3p-penalty 0`). Over the whole
data set it rejected **54** templates for that reason alone or first:

| Laboratory class | Templates |
|---|---|
| `works` (at most 5 cycles late at every amount) | 24 |
| `impaired` | 29 |
| `failed` | 1 |

At the highest amount of template, the 24 that work are 0.1 to 4.8 cycles late (two are earlier than the
unchanged template). A mismatch on the last base itself is among them (CDC N1 forward, 4.2 cycles late; CDC N1
reverse, 1.4).

### The Tm rule

For the templates the 3' rule does not reject, the lowest Tm among a template's sites, less the 50 °C needed:

| Weakest Tm less needed | failed | impaired | works |
|---|---|---|---|
| below -5 | 7 | 6 | 1 |
| -5 to 0 | 0 | 21 | 7 |
| 0 to 5 | 0 | 4 | 23 |
| 5 or more | 0 | 2 | 113 |

The Tm puts these sites in the order the reaction does: nothing failed above the line, and all but one of
the templates that work below it are within 5 °C of it. The one that is not is the unchanged template of
BVP 501Y, whose 13-base probe melts at 44.7 °C by the program's calculation. The `impaired` templates sit
around the line, on both sides.

## What this record does not say

- It is one chemistry (a one-step master mix, 900 nM primers), 15 assays, and changes chosen because they were
  seen in circulating genomes, not drawn evenly. Four assays (CDC N1, CDC N2, China N, C4 ORF8) hold 181 of
  the 223 changed templates, and pairs of one assay are not independent.
- `works` allows up to 5 cycles of delay. A program that answers yes or no cannot say "late": 62 templates are
  left out of the main figures for that reason.
- Only 8 templates failed outright, so this data set says little about exclusivity.

## Added 2026-12-02: an exhaustive check of the search

`site_scan.tsv` (`scripts/SiteScan.java`, the release's own Tm code) gives, for every oligo and every template,
the best Tm over every position on both strands, and the best among positions that pair with the oligo's last
five bases. Both primers have such a position reaching 50 °C for exactly the 153 templates on which the
program reports a product of the primer pair, and for none of the 85 others. The result above is unchanged.

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.

## Corrections of 2026-12-03 (review)

The stored tables re-score exactly. What changes is what is said about them.

1. **The headline counts templates that match by construction.** The 15 unchanged templates are rebuilt from
   the oligos themselves, and two "changed" templates are printed without their change (CDCN1_043,
   CDCN2_047). On the changed templates alone the figure is **122 of 153, 79.7%** (`tables_primary.md`, kind
   `changed`), and 120 of 151 without those two.
2. **The figure depends on which control a template is compared with.** 80 of the 223 changed templates were
   run in an experiment without a control and are classed against the mean of the assay's other control runs
   (for China N, 52 of 55 against a single run). By the review's recount, one cycle more or less on those
   templates moves the result from 134 of 159 (84.3%) to 137 of 180 (76.1%). The interval printed above does
   not carry this.
3. **The misses sit in three assays**: CDC N1 12, China N 10, BVP 501Y 6, of 32. Pairs of one assay are not
   independent.
4. **BVP 501Y.** Experiment SFN-058 was run with primers other than Table 1's (its early templates are those
   with the Omicron forward site). So BVP501Y_007, from that experiment, is doubtful truth like _004 and _010:
   the 3' rule accounts for **22** missed pairs, not 23, and `truth` for 3. The assay's 13-base probe is very
   likely one with locked bases or a minor-groove binder (its source designs such probes), which the program
   does not model: the miss of the unchanged template (probe at 44.7 °C) is then `not-modelled`, not
   `rule-strict`. On primers alone that template is called (60.3 and 59.9 °C); the five other scored BVP
   templates are refused at a primer.
5. **"181 of the 223 changed templates"** in four assays is 176 (CDC N1 50, CDC N2 53, China N 55, C4 ORF8 18).
6. **The second run raised the probes too.** `--oligo-conc 900` sets every oligo to 900 nM, and the paper has
   the probes at 250 nM. Two templates of C4 ORF8 change call through the probe alone: with the probes at
   250 nM the second run would read 140 of 168, and 10 of the 62 impaired called positive. The CDC N1 and N2
   assays were run from a supplier's premixed set, whose concentrations are not in the sources kept here.
7. `impaired` covers templates that are late **or** not detected at a low amount.
