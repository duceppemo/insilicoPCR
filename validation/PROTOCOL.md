# Validation protocol

This file states how insilicoPCR is checked against laboratory results, and how a result is scored. It was
written and committed **before the first run**, so that no rule below was chosen after seeing what it gives.
A rule that has to change later is changed here with its date and the reason, under
[Changes](#changes-to-this-protocol), and the records made under the earlier rule are kept.

## The question

When insilicoPCR says that an assay gives a product in a sample, does the reaction give one at the bench, and
when it says none, does the reaction give none?

The answer always comes from a laboratory result, never from another program.

## What is run

- **The program:** the published release, unpacked from its ZIP. For 3.0.0:
  `insilicoPCR-3.0.0-linux-x64.zip`, sha256
  `fd49bbd4ce5869a9ce3f4220da2ede4be36cdb052a72317b9571ea4043532068`.
- **The settings:** the defaults, and each assay at the annealing temperature its source publishes, given with
  `ta=` on its forward primer. Nothing else is changed. This is the **primary** run: it is what a user gets.
- **A second run** where a source states its reaction: the same, with the source's primer concentration
  (`--oligo-conc`) and, where stated, Mg2+ (`--mg`), dNTP (`--dntp`) and monovalent salt (`--na`). It is
  reported beside the primary run and never replaces it.
- **Sizes:** an assay whose source publishes the size of its product declares it with `size=`. No product is
  filtered by its size: every product the program reports is kept in the record.
- **Probes:** a probe is given as the source prints it, without dye and quencher. A probe that carries a
  minor-groove binder or locked bases is given as its plain bases, since the program models neither; the
  record says so for each such assay, and those assays are also scored on their primers alone.

## The levels

| Level | What the truth is | What it tests |
|---|---|---|
| 1 | A reaction run on a template whose sequence is printed, with defined differences under a primer or probe | The rule that accepts a site (Tm on the template, the 3' rule), with no doubt about the sequence |
| 2 | A published assay run on named strains, strain by strain, for strains whose genome is public under the same name | The whole program, on assemblies and on reads |
| 3 | Samples whose identity is known, with no laboratory result of their own: the expected result is what the assay is published to detect | The whole program, on more samples; a weaker truth, never added to levels 1 and 2 |
| R | Mixtures of real read sets at known proportions, and products longer than a read whose sequence is known | The share of a product in reads, and the extension of reads |

## One scored pair

The unit is one **(assay, sample)** pair: one assay of a primer file on one sample (a template, an assembly,
a read set).

**The laboratory call** is the source's own: positive or negative, as its table prints it.

For a source that gives Ct values at several amounts of template rather than a call:

- **failed**: not detected at the highest amount of template tested;
- **works**: detected at every amount tested, and never more than 5 cycles later than the unchanged template
  at the same amount (5 is the largest of the cut-offs such sources use themselves);
- **impaired**: everything between: detected at the highest amount, but not at a lower one, or more than
  5 cycles late at some amount.

`works` counts as positive and `failed` as negative. `impaired` is **not scored** in the main table: a
program that answers yes or no cannot be right or wrong about it. It is counted in a table of its own, and
the result is also given with `impaired` taken as failed, and with it taken as working.

**The in silico call** is the field `Positive` of the pair's row in `calls` of `results.json`:

| `Positive` | Call |
|---|---|
| `true` | positive |
| `false` | negative |
| `null` | no answer; the row's `Group` and `Call` are recorded |

For an assay scored on its primers alone, the call is positive when the pair has a product of its primer
pair, whatever its probe says.

## The tables

For each data set, and within it for each kind of assay, one table:

| | in silico positive | in silico negative | no answer |
|---|---|---|---|
| laboratory positive | agree | **missed** | counted apart |
| laboratory negative | **extra** | agree | counted apart |

- **Inclusivity agreement** = agree / (agree + missed) among laboratory positives.
- **Exclusivity agreement** = agree / (agree + extra) among laboratory negatives.
- Each is given with its 95% interval (Wilson). A pair with no answer is in neither figure; their number is
  always printed beside it.
- **Data sets are never pooled into one figure.** They differ in chemistry, in what a negative is, and in how
  hard their cases are.
- Pairs of one assay are not independent. The tables are therefore also given per assay, and a data set's
  figures are never read without them.

## Every disagreement gets a cause

Each missed or extra pair is looked at and given one cause from this list, fixed here:

| Cause | Meaning |
|---|---|
| `sequence` | The sequence run is not the sample tested: another strain under the same name, a contaminated or broken assembly, a gap at the locus |
| `truth` | The published result is doubtful: the source itself reports it as an anomaly, or two sources disagree |
| `rule-strict` | The program rejects a site that worked at the bench (the record gives the site's Tm, the temperature it needed, and the state of the 3' end) |
| `rule-lenient` | The program accepts a site that failed at the bench (same details) |
| `not-modelled` | The reaction uses something the program does not model (a minor-groove binder, locked bases, a blocker) |
| `defect` | The program did not do what its documentation says: a site its rule accepts was not found, a product was lost in reads, a wrong size |
| `unexplained` | None of the above could be shown |

A `defect` is fixed in the program, in a later version, and the record keeps the result of the version that
had it.

## What the rule is shown against

For every scored pair of level 1, and for the disagreements of the other levels, the record gives the Tm of
each oligo's site as the program computed it, less the annealing temperature. The summary shows the
laboratory outcome against that difference, for the weakest oligo of the pair. This is what says whether the
Tm rule orders sites as a reaction does.

The validation reports these numbers. **It proposes no change to a default.** Whether a default should move
is decided afterwards, apart from this record.

## No tuning on the scored data

- The rules above are fixed before the first run.
- A data set is scored whole: no pair is dropped after its result is seen. A pair left out is left out
  beforehand, in the data set's own notes, with the reason (no sequence under the strain's name, a template
  that cannot be rebuilt).
- When a part of the program is reworked on these data (the share of a product in reads, the extension
  default), the rework is settled on one part of the data and judged on the rest, and the record says which.

## Records

- Each data set has a folder under `validation/` with its source, its truth table and the script that builds
  the inputs from the source's own files.
- Each run has a folder `validation/results/<date>_v<version>_<data set>/` with the command, the scored
  pairs, the tables and the list of disagreements.
- **A record is never rewritten.** A later run that contradicts one gets its own record, and the earlier one
  gets a line pointing to it.
- Genomes, reads and the program's output folders are not kept in the repository: the record keeps the
  accessions, the checksums of what was downloaded and the files needed to score again.

## Changes to this protocol

- **2026-12-03, a wording made exact; no rule changes.** "What the rule is shown against" speaks of a site's
  Tm less the annealing temperature. Every table of the records gives the Tm less **the Tm a site needs**
  (the annealing temperature less the margin of 5 °C), which is where the rule draws its line: the two differ
  by 5 °C throughout.
- **2026-12-03, a cause the list lacks.** A product that the reads hold and that the program withholds, by
  its documented check against read pairs, fits no cause of the list (`defect` is for a program that does not
  do what its documentation says). Such pairs are counted as without an answer and described in the record.
- **2026-12-05, a judgement of the call for products the 3' rule alone refuses, fixed before its data are
  run.** The maintainer decided on 2026-12-05 to add a call (`three-prime`, group `withheld`, `Positive`
  null) for a product whose primer sites all reach the Tm needed and of which at least one fails the 3' rule
  at a penalty above `--3p-penalty` and at most a flag line (`--3p-flag-penalty`, default 3), and an attribute
  `3p=strict` for assays that rely on a 3' mismatch. The line was chosen on the scored records of this
  validation (the table of `results/2026-12-03_v3.0.0_three_prime_sites`), so it is judged on data no version
  of the program had been run on: [`level1/kayama2021`](level1/kayama2021/SOURCE.md), 72 primer sets on 31
  templates, 2,232 gel results. Its result pictures were looked at while the results were read from them,
  after the line was fixed; nothing was counted against any rule.
  - **Runs**: release 3.0.0, as a baseline, and the first build that carries the call (named in the record
    by its commit), each with the defaults and `ta=56` (primary), and again with `--oligo-conc 500` (the
    paper's primer concentration; Mg2+ and dNTP are not printed and stay at the defaults). No `3p=strict`.
  - **The in silico call** of each pair is read as above (`Positive`), and for the new build also its `Call`.
    A product of the pair of any size counts (the paper prints no size).
  - **Reported**, for each run: the table above; for the new build, every pair by `Group` and `Call` against
    the gel; for the pairs called `three-prime`, how many the gel shows amplified (with the 95% Wilson
    interval), in all and by the pair's 3' penalty (1, 2, 3: the highest of its primers'); for the pairs called
    `none` whose only reasons are 3' refusals of sites that reach the Tm needed (penalty above 3), the same;
    each also by primer set, with the number of sets behind it.
  - **Too few to judge**: if fewer than 30 pairs, or pairs of fewer than 5 primer sets, are called
    `three-prime`, the record says that the data cannot judge the call, and the call is shipped off by default
    (flag line 0) until another data set judges it.
  - **No pass mark**: the numbers are reported and the maintainer decides. The design (the line, the call, the
    attribute) is not changed on these numbers; a design changed after this run is judged on other data.
- **2026-12-05, the judgement above made exact, after a review by five readers and before any run.** No version
  of the program has been run on the Kayama set. Where these points and the addition above differ, these hold.
  - **What was seen, and when.** The result pictures were looked at while the results were read from them, after
    the flag line was chosen; the code of the call (PR #187: which sites are flagged, how they are searched for,
    which reading of a place is kept, the contig-end rules) was written and reviewed afterwards, with the
    Kayama files at hand. No primer was compared with any template, and no Tm, 3' penalty or in silico call was
    worked out for them. A sentence of the pull request that said "many pairs carry a few mismatches near the 3'
    end" was an inference from the paper's design, not a measure, and is withdrawn. The commit times of this
    computer run about an hour ahead of GitHub's; GitHub's record of the pull requests dates them.
  - **The build judged**: the published release 3.1.0, unpacked from its Linux ZIP, as for 3.0.0 above, its
    sha256 given in the record; release 3.0.0 as the baseline. One run of each per setting below; any other run
    made on the set is recorded too.
  - **The templates**: as made, from their oligos (`level1/kayama2021/SOURCE.md`, "The templates as made"):
    every one of the 31 joins in one way only, so none is left out.
  - **Settings**: as above, `ta=56` (primary) and `--oligo-conc 500`; Mg2+ and dNTP stay at the defaults (3 mM
    and 0.8 mM), likely above the commercial mix's, so that a site's Tm is somewhat higher than in the tube: no
    third run is added for it. The 54 test sets of the paper (results as totals only) are not used.
  - **A pair's 3' penalty** is the highest `ThreePrimePenalty` of its `three-prime` products. The pairs refused
    above the flag line are those the new build calls `none` with a `no_product.tsv` reason saying the 3' rule
    alone refuses the site (its Tm reached), for every primer of the pair that has a row.
  - **Products of one primer alone** (`one-primer`, `Positive` null) are no answer in the tables, and are
    reported apart against the gel.
  - **The tables**: besides the one above (where `three-prime` is no answer), the new build's is also given with
    `three-prime` taken as positive and as negative, as for `impaired`.
  - **By primer group**: the 72 sets are 47 groups joined by a shared primer; the figures are also given by
    group (for each group, its `three-prime` pairs and how many of them the gel shows amplified), with the
    number of groups behind them. Sets 34 and 51, one primer pair under two names, are both kept; where their
    gel results differ the disagreement is counted, with cause `truth`.
  - **Too few to judge**: under 30 `three-prime` pairs in the primary run, or pairs of under 5 primer groups.
    The record then says the data cannot judge the call, and the call ships off by default (flag line 0) until
    another data set judges it: the maintainer's decision of 2026-12-05, an exception to "it proposes no change
    to a default" above, made before any run.
  - **A cause the list lacks**: a pair whose flagged site the search does not reach, as its documentation says
    (more than 3 substitutions from the primer with no 8 bases in a row in common, 2 for a primer of 13 to 16
    bases), gets the cause `search-reach`.
