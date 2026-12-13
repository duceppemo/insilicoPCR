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
- **2026-12-07, how the rework of reads is settled and judged, fixed before its data are run.** The maintainer
  approved on 2026-12-07 a plan for data on which to rework the share of a product in reads, the extension of
  reads and its default (decisions 5 and 6 of 2026-12-05), with two answers of the same day (series D stops at
  10%; seven *Brucella* pairs). No version of the program has been run on any read of these data; insilicoPCR
  3.1.2 was run on the designed genomes of `simulated_2026` only, as a check of the design (its SOURCE.md).
  - **The data**: [`partR/shares_2026`](partR/shares_2026/SOURCE.md) (part A: real read sets mixed at known
    shares, 304 samples), [`partR/simulated_2026`](partR/simulated_2026/SOURCE.md) (parts B and C: products in
    two versions, and products longer than a read, 60 samples), and the 77 read sets of
    [`partR/extension_ecoli94`](partR/extension_ecoli94/SOURCE.md) (part C, real), each split as its SOURCE.md
    says into a `settle` part and a `judge` part.
  - **What was seen before.** Release 3.0.0 has run both halves of `extension_ecoli94` in all three modes (record
    of 2026-12-03), and each *E. coli* read set of `shares_2026` whole (the level 2 record of 2026-12-02); no
    mixture of `shares_2026` and no read of `simulated_2026` has been run. The judge half of `extension_ecoli94` is
    therefore not unseen: its numbers are reported apart from those of the unseen judge parts.
  - **Settle and judge**: the `settle` parts may be run as often as the rework needs, by any build. Each `judge`
    part is run **once**, by the build the maintainer declares final (a release, the sha256 of its Linux ZIP in the
    record), and once by release 3.1.2 as the baseline; any other run made on a judge part is recorded too.
  - **Settings**: the defaults, with the data sets' primer files (`partR/mixtures_2026/primers_ecoli.fasta`,
    `.../primers_brucella.fasta`, `partR/simulated_2026/primers_<part>.fasta`, `level2/ecoli_beghain2018` for
    `extension_ecoli94`); for the modes of extension, each mode compared is run on the same samples.
  - **The share** (parts A and B): for each sample and assay whose product carries `ReadsSupporting` and
    `ReadsInformative`, the reported share (their ratio) against the true share of `truth.tsv`. Reported: the mean
    and the spread (the range, and the 10th and 90th centiles) of reported less true, at each true share, separately
    for series T and D and for each species; what a strain alone reads; for part B, each version's reported share
    against its true share, and the samples where a version of the other size is in the contigs ("0 of N").
  - **The calls** (parts A and C): at each true share, how many units are reported (`Positive` true), withheld
    (`Group` `withheld`: minority, inconclusive, unconfirmed and the others), without an answer otherwise, or
    negative. **A wrong call** is a product reported for an assay in a sample that holds none of it (true share
    0), or reported at a size the sample does not hold; every wrong call is listed with its cause.
  - **Extension** (part C, and series T of part A): for each mode compared (`unreported`, `target`, one where only
    products counted by the share stop extension, and a mix if the rework proposes one), the answers given, the
    wrong calls, the support an extended product carries against its true share, and the time of the run.
  - **No pass mark**: the numbers are reported and the maintainer decides. One rule: **a rework that adds a wrong
    call on a judge part is not adopted as it is.** The design of a rework is not changed on the numbers of a
    judge part; a design changed after its run is judged on other data.
- **2026-12-08, the addition above made exact, after two reviews by readers and before any run** (revised on
  2026-12-11 after a third review, still before any run). No version of the program has been run on any mixture of
  `shares_2026` or any read of `simulated_2026`. The maintainer's answers to the first review are of 2026-12-07, to
  the second of 2026-12-08, to the third of 2026-12-11. Where these points and the addition above differ, these hold;
  in particular they replace its sentences on what was run (its lead paragraph, and the first sentence of "What was
  seen before"; the judge half of `extension_ecoli94` is still reported apart from the unseen judge parts), on the
  primer files ("Settings"), on the share (units without counts are now kept), on the calls (what counts as reported,
  withheld or a wrong call, now for parts A, B and C) and on the one rule, which now also covers unexplained units.
  - **Dates.** The plan was approved, and series D answered, on **2026-12-06**, not 2026-12-07 as the addition above
    says; the answer on the *Brucella* pairs is of 2026-12-07.
  - **What the program has been run on.** Release 3.0.0 has run each *E. coli* read set of set E whole, and its SKESA
    assembly (the level 2 record of 2026-12-02); release 3.1.2 has run the SKESA assembly of every *Brucella* candidate
    with 1,000,000 read pairs that BrucellaID classed as its filed species (with the primers of `mixtures_2026`, the
    same oligos without `size=`), and the designed genomes of `simulated_2026`. The strains were chosen partly on the
    runs on the assemblies (an assay's product placed once in its strain's assembly; exactly one product of the species'
    own assay). So the set E judge numbers rest on strains already run alone, and the strains of both sets are ones
    whose assembly the program already calls as their source does.
  - **The chance site** of `simulated_2026` was redesigned after the design check had been run on both genomes (two
    substitutions in each primer to one, none in the first 4 bases: the settle genome's site failed the Tm, the judge
    genome's passed), and in the settle genome one locus of `V_ins200` was passed over for an extra product it gave.
    The chance site's margins, the Tm of its sites less the 53.0 °C needed: 10.6 and 1.7 °C (forward, reverse) in the
    settle genome, 8.8 and 4.7 °C in the judge genome. A rework that moves the Tm or the 3' rule can make the case
    disappear; the record says so if it does. Parts B and C were rebuilt on fragments short enough for the two reads
    of a pair to overlap (as first built, no read held most of the versions whole); they had not been run.
  - **Read sets seen before.** Five read sets of the judge pairs of set E were in `mixtures_2026`: ERR1948974 (E02),
    ERR1948983 (E04), ERR1949019 (E06), ERR1948988 (E08: the major of the *arpA* case of that record) and ERR1949106
    (E10). The judge numbers of set E are given with and without these five pairs; without them, one judge pair is
    left (E12). The judge half of `extension_ecoli94` was run by 3.0.0 (above); the *arpA* product of 1,177 bp of
    IAI42, named in the plan, is in its settle half, so no real product over 1 kb is in a judge part.
  - **The *Brucella* pairs** were chosen again after the first review, in run accession order taken by number (the
    first choice had sorted accessions as text), and with the read pairs a major needs checked at the pair's cut; none
    of either choice had been run.
  - **Different from the plan**: 304 samples in part A (6 + 6 *E. coli* pairs, 4 + 3 *Brucella* pairs), not about 360;
    *E. coli* reads of 2 x 144 (minors) and 144 + 150 (majors, cut to 144), not 2 x 150 and 2 x 250; parts B and C
    split by genome alone, every design in both parts, not by genome and insertion size; 10 samples a part in B and 20
    in C (simulated), not about 60 and 80.
  - **Primer files**, each assay with `size=` its product: `partR/shares_2026/primers_ecoli.fasta` (sha256
    `4158116d…`, the same file as that of `mixtures_2026`) and `primers_brucella.fasta` (`92708a4d…`: the oligos of
    `mixtures_2026` with `size=` the published 93, 75, 147 and 102 bp); `partR/simulated_2026/primers_settle.fasta` (`fc8c2a3f…`) and `primers_judge.fasta`
    (`932156c1…`; the designed native sizes); for `extension_ecoli94`, the `primers.fasta` that
    `level2/ecoli_beghain2018/build.py` writes (`70caa272…`). The truth: `truth.tsv` for part A, `truth_design.tsv`
    and `design.tsv` for parts B and C, with `holders.tsv` and `products.tsv` (the read pairs of each sample that hold
    each product, and where each product lies; a product with no row in `holders.tsv`, in a genome that lacks it, has
    0 pairs). The share of part A is the share of read pairs (`truth.tsv`, as the plan
    says); the share of bases and the share of the locus's coverage that the genome sizes give (`bases.tsv`) are
    reported beside it.
  - **Judge runs.** Before any judge run, the maintainer declares in a commit the final build (the sha256 of its Linux
    ZIP), its default extension mode, every mode to be compared, the threads and heap of the runs, and the scoring
    script, tested on settle runs; only then is release 3.1.2 run on the judge parts as the baseline, at its
    defaults. Each judge part is run once in each declared mode. The judge numbers do not change the declared
    default; another default is judged on other data. A run stopped by something outside the program (power, disk)
    is repeated with the same build and settings, both are recorded, and the repeat counts; a sample the program
    fails on (out of memory included) is reported as failed, without an answer. Any other run made on a judge part is
    recorded. **Once run, a judge part becomes settle data.**
  - **The unit** is an assay and a product size: a product matches a truth when its size is within 10 bp of the
    designed size (simulated) or of the product in the strain's assembly (real). In part A every strain that holds a
    product has it in its assembly at the declared `size=` (the runs on the assemblies), so the declared size is the
    unit's, for `neither` units too. The 150-bp chance product of `L1000c` is a unit of its own, at a true share of
    100% in every sample of part C and 0 in part B. Every unit is scored the same way, `L1000c`'s 1,000-bp product
    included. Products of one assay in one sample at a size the sample does not hold are one unit where their sizes,
    in either build, are within 10 bp of each other. For `extension_ecoli94` (maintainer's answer of 2026-12-11) the
    truth is the bench, as in its level 2 record: a unit is an assay at its bench size, and a product reported where
    the bench is negative is a wrong call, except one the strain's SKESA assembly also holds (3.0.0 calls it from the
    assembly), which is listed with cause `truth` and does not count for the rule.
  - **The reported share** of a unit is read from `report.tsv`: the row of `Pairing` `designed` whose size matches,
    with `ProbeDetected` `yes` (or no probe); if several such rows carry counts, the one with the most
    `ReadsSupporting`. `ReadsSupporting` 0 of `ReadsInformative` N > 0 is a share of 0 ("0 of N"). A unit without
    counts (an extended product carries none) is counted and reported at each true share, not dropped; its support is
    what the build reports for it (for 3.1.2, the reads named in `ContigDescription`), given apart. A unit with no row
    has no reported share: it is counted beside the spread at each true share, never entered as 0. `ReadsSupporting`
    counts reads or read pairs (a pair whose mates hold the product together counts once), the truth read pairs: the
    two are near, not the same.
  - **The share of part B** (maintainer's answer of 2026-12-08): the reported share of each version of the four
    `V_` assays is compared with the share among the read pairs of the sample that hold a version of that assay
    whole (`simulated_2026/holders.tsv`), not only with the design share, which is reported beside it: few pairs hold
    a version, the samples are nested, and the draw can be far from the design share. Where no pair holds either
    version, the held share is undefined and only the design share is given. Every other unit of part B, and
    whether a unit is present at all, follows the design: a version is present in every sample whose design share
    for it is above 0, so reporting it there is never a wrong call. The 350 and 1,150-bp versions are held whole by
    no read pair in any sample: they are scored for whether they are reported, and for their "0 of N" where the build
    gives one, not for the accuracy of a share. Release 3.1.2 gives none: the "other version" it counts is the
    product with or without its probe's site, at the same size, and these assays have no probe. In the judge part, from 1 to 10% no read pair even spans the 90 or the 200-bp version.
  - **Reported, withheld** (parts A, B and C). The `calls` of `results.json` answer for an assay at its declared size
    only (a product of another size is `unexpected`, `Positive` null), so a unit is read from the products: it is
    **reported** when a row of `report.tsv` of the assay's designed pair, at the unit's size, counts as `samples.tsv`
    `Detected` counts a product (its probe detects it or the assay has none, `Minority` not `yes`, no
    `ThreePrimePenalty`; this list governs, and a final build that changes what these columns mean declares the
    mapping in the commit of its judge runs); **withheld** when its only such rows are minority products, or when
    `fastq_diagnostics.tsv` gives the assay a product of that size as not reported (`WEAK_READ_SUPPORT`,
    `EXTENSION_NOT_SUPPORTED_BY_PAIRS`, `EXTENSION_THROUGH_UNRESOLVED_REPEAT`, the size read from `ReadDetail`), or
    when `ReadDetail` names a product of that size as not reported in any words, "too few to report" included, whatever
    the assay's status (the scoring script, frozen with the final build, reads `ReadDetail` of both builds and is
    tested on settle runs of both); **withheld (3')** when its only such rows carry `ThreePrimePenalty`; **probe not
    detected** when its only such rows have `ProbeDetected` `no`; otherwise it is **not seen**, and for the declared
    size the call's `Group`, whatever it is, says which. A sample that a build fails on gives it no unit at all. For
    the declared size, the record also checks that the products and the call agree.
  - **Unexplained** (maintainer's answer of 2026-12-11: what the program does not report, it must say why; a result
    in silico may differ from the bench's, and the user adjusts the settings knowing the reason). A unit is
    unexplained when (a) the build does not report it, (b) the sample holds its product (a true share above 0, by the
    design or `truth.tsv`; for `extension_ecoli94`, positive at the bench) or the unit is one of the two near-calls
    named below, and (c) the build's files give no reason for it. Every reason is the assay's own, never another
    assay's at the same size: a row of `report.tsv` of the sample under the assay's name (alone, or joined in
    `two-assays`) within 10 bp of the unit's size, of any `Pairing`, status or column (minority, `ThreePrimePenalty`,
    `ProbeDetected` `no` among them); for the declared size, the assay's status in `fastq_diagnostics.tsv` (any
    status) and its rows of `no_product.tsv`; for any size, a clause of the assay's `ReadDetail` that names that
    size (within 10 bp), or names the declared size in words; and, for every size, the assay's rows of
    `no_product.tsv` when the assay has no row in `report.tsv`. A product of the assay at another size is not a
    reason for this one. The chance product of `L1000c` is a unit like the others: if a rework's change of the Tm or
    the 3' rule loses it with none of these reasons, it is unexplained. A sample either build fails on is reported as
    failed, not as unexplained. Unexplained units are counted at each true share, for each part and build, and each
    is listed. A build that withholds a product with a reason passes this part of the rule; the record's numbers
    say what it costs.
  - **A wrong call** is a unit reported in a sample whose true share for it, by the design, is 0: a product of the
    designed pair that counts, at a size the sample does not hold, is one. Products of one primer alone (`Pairing`
    `one-primer`) or of two assays (`two-assays`), products the probe does not detect, and withheld units, at true share
    0, are listed apart. **"Adds a wrong call"** means a unit that the final build, in its declared default mode, calls
    wrongly and release 3.1.2, at its defaults, does not, on any judge part of A, B or C, whatever its cause; every such
    unit counts, in a sample 3.1.2 fails on too; a sample the final build fails on is reported as failed. **The rule
    covers unexplained units too** (maintainer's answer of 2026-12-11): a rework is not adopted as it is if its final
    build, in its declared default mode, leaves unexplained on a judge part of A, B or C a unit that 3.1.2, at its
    defaults, reports or explains; every such unit counts, and a true product lost with a reason does not. The other
    modes are reported, not ruled on. The true products the final build loses against 3.1.2 are
    reported beside the wrong calls. The purity check of part A covers only the products a pair is about, so the wrong
    calls on units whose product neither strain holds (`neither`) are also given apart. One such unit is known
    beforehand to hold reads of its product: B02-D010, BM_10 (2 read pairs of the major, SRR3096426;
    `purity_third_B.tsv` and `shares_2026/SOURCE.md`). It is left out of the rule and of the tables, and listed. Two
    `neither` units of set E are known beforehand as near-calls of a strain's own reads (the level 2 record of
    2026-12-02), and stay in the rule (maintainer's answer of 2026-12-11): E12, *yjaA* at 2,918 bp (the major IAI17's
    reads extend to that product, withheld for a repeat; its assembly has no accepted forward site) and E04, *chuA* at
    288 bp (the minor NILS11's reads hold that product whole in 3 reads, withheld for want of read pairs; its
    assembly's sites fail the Tm), each a unit (within 10 bp) in every sample of its pair that holds that strain's
    reads. By the program's rules neither is a product, so reporting one is a wrong call; the record also
    shows them apart.
  - **Approved by the maintainer on 2026-12-07, beyond the plan**: the extension modes also on series T of part A; a
    product at a size the sample does not hold as a wrong call; the 10th and 90th centiles (nearest rank), and results
    by species; the true products lost against 3.1.2; the set E judge numbers without the five pairs above.
- **2026-12-12, the rework of reads and how its default is chosen, fixed before any rework code.** The maintainer
  approved on 2026-12-12 the plan of the rework (decisions 5 and 6 of 2026-12-05: the share of a product in reads,
  the extension of reads and its default), with its recommendation taken on each of five questions: (1) what the
  share is: the share of the reads at the primer sites, not of the sample; (2) the columns: `ReadsSupporting` and
  `ReadsInformative` for every product, with a column saying where the counts come from; (3) the modes compared:
  the five below; (4) run time: a default may run up to 50% longer than 3.1.2's; (5) the final build: release 3.2.0,
  with the removal of the three-prime call. Of the read data of part R, release 3.1.2 has run the settle parts only
  ([`results/2026-12-12_v3.1.2_partR_settle_baseline`](results/2026-12-12_v3.1.2_partR_settle_baseline/README.md));
  no build has run a judge part. Where these points and the additions above differ, these hold. Below, part C means
  both its simulated half (`simulated_2026`) and its real half (`extension_ecoli94`), as in the additions above, and
  the settle runs are those `run_settle.sh` names `A_E`, `A_B`, `S_B`, `S_C` and `ext94` (series T of part A is
  within `A_E` and `A_B`).
  - **The scoring script**, [`partR/score_reads.py`](partR/score_reads.py), is frozen by this commit, before any
    rework code, with the scripts that make the settle inputs and runs (`partR/settle_inputs.py`,
    `partR/run_settle.sh`). A fix to it before the declaration commit is dated in the record of the run it first
    scores, and every settle run is scored again with it; after the declaration commit it is not changed.
  - **The share** is the share of the reads that carry an assay's primer at the product's locus, not of the
    sample: a strain that lacks the locus is not in it. The report and the wiki say so. `ReadsSupporting` and
    `ReadsInformative` carry it for every product (from the whole product, or from its primer ends for a product
    longer than a read), with a new column for which; the declaration commit gives the mapping of every column whose
    meaning changes, as above, and the scoring script follows it. The reported share is still compared with the truth
    of the additions above (`truth.tsv`, the read pairs of the sample); where a strain lacks the locus, the two differ
    by design, and the record says so.
  - **The modes compared**: `off` (for reference), `unreported` (3.1.2's default), `target`, a new mode (named
    `leftover` in the plan) that also extends an assay's primer reads that no product explains (reads at another
    locus, or of another version), and that mode joined with `target`. The new mode is the one the addition of
    2026-12-07 names "only products counted by the share stop extension", made exact: a product stops extension only
    for the reads assigned to it. Each build of the rework that proposes a default runs every mode on every settle run
    named above, with `run_settle.sh` (8 threads, `nice -n 10`, one run at a time, on the machine of the 3.1.2
    baseline).
  - **The default** is chosen on those runs, against 3.1.2 at its defaults on the same samples, in this order:
    (1) no wrong call that 3.1.2 does not make, and no unit left unexplained that 3.1.2 reports or explains, on any
    settle run (the judge rule, applied to the settle parts; wrong calls with cause `truth` do not count); (2) of the
    modes that pass (1), the fewest unexplained units, summed over parts A, B and C; (3) then the fewest true products
    lost against 3.1.2; (4) then the shortest run time, the seconds of each run's `log.txt` summed over the five
    settle runs. A mode whose summed time is more than 50% above 3.1.2's is made the default only on the maintainer's
    word, who then weighs time against units. If no mode passes (1), the record says so and the maintainer decides.
  - **The final build** is release 3.2.0, which also removes the three-prime call (shipped off by default, flag line
    0, since 3.1.1); the class `withheld (3')` then has no unit. It is declared and judged as the addition of
    2026-12-08 says; the judge runs and the rule are unchanged.
