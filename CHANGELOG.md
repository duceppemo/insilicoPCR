# Changelog

## 3.1.2 (2026-12-06)

The summary of this release, and what to change when coming from 3.1.1, is
in `docs/release-notes/3.1.2.md`.

### Changes (3.1.2)

- **Large FASTQ runs no longer run out of memory searching many samples at
  once** (#184). Since 3.0 the primer sites are searched in the program's
  own heap, and the read-level search of each sample holds memory in
  proportion to its baited reads (4.2 to 9.5 times the size of the FASTA of
  reads, measured, the most for short reads); the number of samples
  searched at once was counted against BBTools' memory budget, 2 GiB a
  search, as when blastn searched, and a run of dozens of samples of 100
  million read pairs ran out of a heap of 30 GB. Each search of reads (the
  second bait's, and the read-level search with its calls) now reserves,
  before it holds anything per read, 600 bytes of heap for each read (64
  more for each oligo of the panel past 5: several assays on one target put
  a site of each on the same reads) and 4 for each byte of them, out of 70%
  of the heap, and waits while others hold
  it; one larger than all of it runs alone. A read-level search takes the
  run's threads shared among the searches running then, within those the
  others took, not a share among all the samples (the second bait's keeps
  its sample's share, beside the BBTools programs of the others). 16
  samples of 250,000 read pairs in a 2 GB heap ran out of memory; they now
  run, with the reports of 3.1.1.
- The reads of each sample that carry an oligo, kept until the reports, are
  kept as numbers (about a fifteenth of the memory), and the second bait
  gives back its sites before it writes its anchors.
- **Out of memory says so**: the run ends with `insilicoPCR ran out of
  memory`, the heap it had of the computer's memory, and how to give it
  more (`JDK_JAVA_OPTIONS=-Xmx<n>g`, which Java's launcher reads, whatever
  starts it; up to 60% of the computer's memory, or to unset
  `_JAVA_OPTIONS`, which overrides it), instead of a stack trace; in the
  window and in `log.txt` too. `JDK_JAVA_OPTIONS` and `_JAVA_OPTIONS`
  are not passed on to BBTools' programs (`_JAVA_OPTIONS` gave each one its
  heap instead of the one insilicoPCR gives it).
- **One sample's failed read-level search no longer loses the run**: the
  sample is left out (as an error of insilicoPCR to report, or for a full
  disk or a lost mount, as such; exit code 3,
  `samples.tsv` and the reports say why, its stack trace in `log.txt`, its
  table of sites removed), the others are reported. When several read sets
  all fail, or the failed one is the run's only sample, or the failure is an
  error of the Java runtime (out of memory, even when it reaches the stage
  wrapped in another exception), the run still fails.
- **The search for primer sites no longer waits for ever after an error in
  one of its tasks** (#185). A task that failed with an `Error` (out of
  memory) while taking or making its scan, or while giving it back, kept
  its permit; with every permit taken, the reader of the file waited for
  ever (a run sat at 0% CPU for 13 hours). The permit is given back first,
  and the search ends with the task's failure as soon as the reader sees it.
- A run cancelled while its input files were checked fast went on: the
  check now looks at the cancel before each file's result (a test failed so
  now and then).

## 3.1.1 (2026-12-06)

The summary of this release, and what to change when coming from 3.1.0, is
in `docs/release-notes/3.1.1.md`.

### Changes (3.1.1)

- **The `three-prime` call is off by default** (`--3p-flag-penalty 0`;
  it was 3 in 3.1.0). The call was to be judged on a data set apart, with
  rules fixed in `validation/PROTOCOL.md` before any run on it (Kayama et
  al. 2021, 72 primer sets on 31 templates, 2,232 gel results). 3.1.0
  called 7 of its pairs `three-prime`, all of which the gel shows
  amplified, but 7 pairs of 2 primer groups are under the protocol's
  minimum of 30 pairs of 5 groups, and by its rule the call is off by
  default until another data set judges it
  (`validation/results/2026-12-05_v3.1.0_kayama2021`). With the default, a
  run gives the products and calls of 3.0. `--3p-flag-penalty 3` (the
  window's **3' flag line**) gives the call as in 3.1.0; `3p=strict` keeps
  its meaning when the flag line is on.
- **The `three-prime` call is experimental, and its removal is planned for
  3.2** unless a data set that can judge it is found first. The search
  finds its sites only best-effort (it looks a primer up by its last bases,
  those that mismatch in such a site), and the published results that could
  judge it are few. What stays: `no_product.tsv` says when the 3' rule alone
  refuses a site, with the site's Tm (since 3.1).
- **BBTools 40.06** (was 40.05) in the portable ZIPs (#182). Its Tadpole
  assembles by default with a postpass on branches and other new defaults.
  The mini-assembly keeps the assembly of 40.05: the program gives Tadpole
  `assemblydefaults=f` when its classes have those defaults (40.06; an older
  Tadpole refuses the option, and the ZIP without a runtime and Bioconda's
  package take 40.04 or later), and `log.txt`'s `Tools:` line says so. With
  it the contigs are those of 40.05: byte for byte on the same baited reads,
  and on 48 *Brucella* read sets the same products and calls. BBMerge 40.06
  corrects its estimate of the errors in the overlap of two reads of
  different lengths, and merges a few such pairs otherwise (53 pairs of 6
  *Brucella* read sets; none where the mates are of one length): a count of
  reads, the read a call names, and the reads extended can differ by a read
  or two. There is no option to keep the old BBMerge. The new assembly was tested apart: the same results on
  the benchmark's reads (6 assemblies of simulated reads); on the 48
  *Brucella* read sets 18 more products on contigs (8 the reads had given,
  10 new 3' mismatches) and one call of 192 changed. Releases before 3.1.1
  run by conda with BBTools 40.06 assemble its new way: pin `bbmap=40.05` to
  run them as tested.
- `bbtools.jar` holds BBTools' classes only (21.6 MB): its own tests and
  source files, which 40.06 doubled, are left out (the jar was 24 MB with
  40.05, 49 MB with all of 40.06). `resources/` and `networks/` are those of
  the release (the networks serve Tadpole's new assembly, which the program
  does not use). The portable ZIPs grow about 22 MB.
- CI runs the ZIP without a runtime on conda's BBTools 40.05 too.

## 3.1.0 (2026-12-05)

The summary of this release, and what to change when coming from 3.0.0, is
in `docs/release-notes/3.1.0.md`.

### Changes (3.1)

- **A product the 3' rule alone refuses is listed, as a call of its own.**
  A primer site whose Tm reaches what the site needs, and which fails the
  3' rule with a penalty above `--3p-penalty` and at most a new flag line,
  `--3p-flag-penalty` (default 3), is kept as a flagged site. A product
  with one is listed in `report.tsv` with its penalty (new last column
  `ThreePrimePenalty`) and called `three-prime` (group `withheld`,
  `Positive` null; "3' mismatch" in the HTML report, a greyish tan band on
  the gel): neither positive nor negative, as a reaction may make it late
  or weakly, or not at all. In `samples.tsv` it is among `Products`, not
  among `Detected`. Beside a product of the same assay that counts, the
  assay keeps its call and the cell's note names it; of two rows of one
  molecule (two primers of a role, two assays of a `mix=` reaction), one
  the 3' rule accepts is listed before a flagged one. Up to 3.0 such a product was not reported, and the
  assay read `none`. The validation of 3.0 (`validation/SUMMARY.md`) found
  that the bench made such products in 69 of 71 end-point cases at a 3'
  penalty of 1 to 3, often late. The call is to be judged on data set
  apart for it (Kayama et al. 2021), by an addition to
  `validation/PROTOCOL.md` made before any run on them.
- **`3p=strict`** in a primer's header: an assay that relies on a 3'
  mismatch to stay negative (allele-specific, species-discriminating) is
  never flagged, and keeps the 3' rule as up to 3.0.
- `--3p-flag-penalty 0` gives the 3' rule of 3.0. The window's amplicon
  settings have the field (**3' flag line**); the run's settings list it.
- `no_product.tsv` gives the Tm of a best site that fails the 3' rule
  (`BestSiteTm`, empty up to 3.0), and the reason says when the 3' rule
  alone refuses it and why it is not flagged, or that its Tm is too low
  as well. A primer whose only sites are flagged ones that pair into no
  product is named. A site whose 3' end runs past a contig's end is not
  flagged (the base is not known to mismatch), and flagged sites are not
  used by the contig-ends check.
- `fastq_diagnostics.tsv`: a new `Assembly` value, `THREE_PRIME_PRODUCT`,
  for a mini-assembly whose only product of the assay is flagged; the log
  lists such assays apart, not among the negatives.
- The amplicon table of the HTML report shows a flagged product with its
  size only and a tag `3' mismatch (penalty)`; the gel's hover text says it
  once for the product.
- A key starting with a digit in a primer header (`3prime=strict`) is now
  warned about as an unknown key.
- **Reading a 3.1 report with 3.0:** 3.0 does not know `ThreePrimePenalty`
  and shows a flagged product as one that counts (its gel and **Open
  Previous Run**). Open 3.1 runs with 3.1.
- In 3.1 the read-level calls and the extended reads keep the 3' rule of
  3.0; products of the mini-assembly's contigs are flagged like an
  assembly's. A flagged product does not keep an assay from being looked
  for in the reads.
- The search is unchanged: a primer is still looked up by its last 5
  bases, and its places where they do not pair are found within 3
  substitutions of it or with 8 bases in a row in common. Looking flaggable
  primers up by every 4 bases made a search 11 to 17 times as long on
  assemblies (196 *E. coli*, 1,794 *Brucella*). Against that look-up the
  products found are the same on Knight 2025 (211) and eDNAssay (83)
  templates and on the 1,794 *Brucella* genomes (5,852), 2 of 376 are
  missed on Döring 2019 templates, and on *E. coli* assemblies the products
  missed are all of one primer alone, at chance sites of 4 to 6
  substitutions. Of two readings of one place, one the 3' rule accepts is
  its site before a flagged one.

## 3.0.0 (2026-12-01)

The summary of this release, and what to change when coming from 2.1.1, is
in `docs/release-notes/3.0.0.md`. The entries below are the record of the
work, newest first: a later entry can change what an earlier one says.

### Changes (3.0)

- **Minority products, after a review of the three entries on them
  below** (on simulated mixes of two versions of a product; none of this
  is in a release).
  - `no_product.tsv` keeps the probe's reason. Where most reads hold a
    product without its probe and a minority hold it with the probe, the
    minority product's row took the assay out of the file. The assay is
    listed again, with why its probe does not detect the product: on
    contigs too, with its best site and Tm there (it read "its accepted
    sites lie elsewhere", with no site, when the minority version was a
    contig: those sites are in that version). An assay whose only
    products are minority products is not listed, as before, also when
    its product without the probe is a minority product too.
  - A product without its probe, called from reads, is counted on the
    reads that hold it without the probe, and those alone. It counted the
    reads with the probe too, beside the row of that version: 6 reads with
    the probe and 15 without, of 21, read `yes` 6 of 21 and `no` 21 of 21.
    They now read 6 of 21 and 15 of 21. Such a product needs 2 reads to be
    listed, like any product called from reads: 6 reads with the probe and
    1 without (a sequencing error) no longer give a `no` row.
  - The reads list each version of a product that 2 reads or more hold,
    as the contigs do, with the same counts. The version without the probe
    was left out of the read-level rows whenever the version with the
    probe was called; in a reaction of several assays (`mix=`) it was
    merged into the version with the probe, whatever their counts. Each
    version is now listed by its own reads: 17 reads with the probe and 4
    without, of 21, give a `yes` row that counts and a `no` row labelled a
    minority product, from reads as on contigs. The assay stays positive,
    with status `CALLED_FROM_READS`. A contig with the probe no longer
    stands for the reads without it. The contigs list more: a contig is
    listed whatever the number of reads that hold it, 0 or 1 included,
    and the reads never list a version 0 or 1 read holds.
  - A product of the mini-assembly that no read holds is "0 of N", a
    minority product, when 2 reads or more hold its other version. Where a
    tenth of the copies keep a probe's site, Tadpole can build a contig
    with the site though no single read holds the product whole with it.
    That row had no counts, and made the sample positive. It now has
    `ReadsSupporting` 0, `ReadsInformative` from the reads that could hold
    it, and `Minority` `yes`. With one read of the other version, as many
    as a sequencing error gives, the row is left as it was: a pure sample
    with 3% of read errors read "0 of 2, minority", no longer positive. A
    product longer than a read stays without counts.
  - Sizes within 10 bp are one product, as before, and its row now shows
    the size most reads hold (the smaller, of two held alike), on a read
    of that size. It showed the size of the read that sorted first: 118 bp
    for a sample with 10% of 118 bp and 90% of 125 bp.
  - A share shown beside a minority label is always under the threshold
    shown. The threshold is shown to a tenth of a percent, rounded up
    (`--read-min-fraction 0.8914` reads 89.2%; it read 89%, under which
    41 of 46 reads, 89.1%, read as reaching it), and a minority's share to
    a tenth, rounded down (6 of 44 reads 13.6%; 8 of 27, 29.6%, not "30%";
    199 of 200 under a share of 1, 99.5%, not "100%"). Whole numbers lose
    their ".0" (30%, 25%). The rows, the HTML report, the gel and a report
    read back show the same share: it read 14% in the HTML report and
    13.6% read back. A share that is not a minority's is a whole percent,
    as before.
  - A minority product whose share has a decimal reads back from
    `report.tsv` as a call from reads. The window's gel showed it as
    "Called on: assembly", with read counts.
  - Wording. The log, the HTML report, the gel's hover text and the
    diagnostics say "under 30% (--read-min-fraction) of the reads that
    could hold it", or "under the share a call needs", not "a minority of
    the reads", which is untrue with a share above 0.5; one product is "1
    product"; each contig row is counted, and the row without its probe
    is named as such. A read-extension row no longer says the extended
    read is "the best-supported path": see the entry on read extension
    below.
  - `--read-min-fraction`: its help, the window's tooltip and the settings
    in `log.txt` say that the share also labels the mini-assembly's own
    products that a read or a merged pair holds whole. A run with a high
    share has them labelled in a pure sample too, by design.
  - The read extension is unchanged: in the default mode, any product of
    an assay in the reads or on a contig, a minority product or one in a
    single read too, stops the extension for that assay, and a longer
    product of it is not looked for. The diagnostics say so for such an
    assay, with the way to look for the size it declares:
    `--read-extension target`.
  - `--read-extension target` finds a declared size beside a short
    product the sample already shows: see the entry below.
  - After a second review of these changes: a share that reaches a
    threshold of tenths of a percent no longer reads as under it (3 of 9
    reads against 0.333 read "33%" beside "33.3%"; it reads "33.3%").
    "0 of N" is not given to a contig's version longer than the sizes
    the reads hold of the other version: the N reads had room for the
    shorter one, not all of them for this one (a 126 bp contig read
    "0 of 16" on 130-base reads, 5 of which had the room). In
    `no_product.tsv`, a probe whose accepted sites are in a minority
    product only is no longer said to have no site "in the
    mini-assembly": its reason is for the product without it, and says
    where its accepted sites are; and an assay reported under another
    of its reaction (`mix=`) that is itself listed there says so. The
    gel's hover text of a contig's minority product reads "under the
    share a call needs" too. The diagnostics' note on reads that were
    not extended gives advice that holds in a `target` run as well.
  - Known limits, now in the wiki and to be revisited after 3.0: the share
    is a rough guide, not an allele fraction. The shares of two versions
    add up to less than 1 (0.83 to 0.96 in simulated mixes), a true 50/50
    mix can show one version under 30%, and 3% of read errors put the
    product of a pure sample under 30%.

- **`--read-extension target` no longer ends its rounds on a product the
  sample already shows.** A short product in the reads, closed again by
  the extended reads in round 1, settled the assay, and the declared
  target, which more rounds would have reached, was never looked for
  (in 2.x too). With 85% or 90% of a 3,214 bp target and the rest a
  354 bp version in the reads, it now reports both (3 rounds, where it
  took 1). Where no read holds the short version whole, the extended
  reads still close it first, as a new product, and the rounds end
  there: one simulated read set of 90/10 still gives the 354 bp product
  alone. The rounds still end when the reads stop growing towards the
  product, and after the last round. The default mode is unchanged: its
  assays show no product. So for a
  product the sample shows without its probe: a 300 bp product without
  the probe settled an assay declaring 3,000 bp in round 1, and the
  3,000 bp product, with its probe, is now found. The price is rounds:
  an assay whose declared size is not in the sample is extended until
  its reads stop growing or reach `-l`, each round a pass over the
  sample's reads (one real sample with such an assay: 1 round and 23 s
  before, 9 rounds and 54 s now).

- **An oligo of more than 100 bases is refused** when the primer file is
  read, with a message that names it: its melting temperature cannot be
  worked out reliably (the calculation, Primer3's, holds for duplexes of up
  to about 110 base pairs). Such an oligo was accepted and judged.

- **One limit to how much longer or shorter the template under an oligo
  may be, whichever way a site is found.** The template under an oligo may be longer or shorter than the
  oligo by 2 bases at most, or by a tenth of the oligo's length when that
  is more (3 for 30 bases, 4 for 43). The limit was 2 for a site found by
  the oligo's last bases and up to 6 for one found by a word of it: a long
  primer's site with three single-base deletions was accepted under a 3'
  rule that tolerates mismatches and missed under the default one. The
  benchmark tiers and the Brucella concordance give the same results as
  before.

- **In a reaction of several assays (`mix=`), a degenerate primer's read
  product is matched by the sequence it was found as.** The read products
  of two assays are one molecule when their primers have the same
  sequences and make the same size. A degenerate primer was compared as
  written, so its product and that of an assay whose primer is one of its
  sequences were reported twice. Each product now carries, internally,
  the sequence each primer was found as (`report.tsv` is unchanged).

- **Several inputs in one run.** `-i` takes one or more files or folders
  (`-i runA/ runB/ extra.fasta`, or what a shell pattern gives,
  `-i reads/*.fastq.gz`); before, one file or one folder, and anything
  more was refused. The samples of all of them make one run. A sample is
  the files of one name in one folder: a name that two folders hold is
  left out as not analysed, its files named by their paths. An input
  given twice, or a file given with the folder that holds it, is
  refused. `run.json` lists the inputs (`inputs`, a list; it was
  `input`, one path). The window takes one file or one folder, as
  before.

- **Two kinds of grid cell no longer mislead**, in the HTML report and in
  the calls of `results.json`.
  - **A product of one primer alone is not a positive.** One primer on
    both strands (its site repeated inverted) makes a product, which the
    report lists with `Pairing` `one-primer`. Before, it decided its
    assay's cell by its size, as a product of the pair does: at the
    target size, or for an assay without `size=`, the cell read positive,
    beside a row of `no_product.tsv` saying the assay's own pair gave
    nothing. Now, when such products are the assay's only ones, the cell
    reads **One primer alone** (call `one-primer`, `Positive` null),
    whatever their size. Three cases differ: beside a product of the
    assay's pair, the pair's products decide; one that the assay's probe
    does not detect leaves the cell **Probe not detected**, as before;
    and when the contig ends or the reads say more of the pair's own
    product, the cell shows that state, with both notes. **A script that
    counts the rows of an assay as its positives must read `Pairing`.**
    `Detected` in `samples.tsv` does not count such a product. The gel
    draws its band hollow (a grey outline, no fill), by assay and by size
    check, with **One primer alone** in the legend. In the page's
    amplicon table its size check is a grey word, without the tick and
    the colour of a product at its target.
  - **An assay whose product is listed under another assay of its
    reaction is not a negative.** Assays of one reaction (`mix=`) whose
    primers make the same product have it listed once. A product of
    their primer pairs is under the first by name, when no probe tells
    them apart. A product that one primer makes alone is under the assay
    whose probe detects it (or that has no probe), then the first by
    name. The other assays showed "No product". Their cell and their
    call are now decided from that product, by their own declared sizes
    and by what their own probe says of it. The note says where the
    product is listed (`Reported under <assay>.`, or `1 more product is
    reported under <assay>.` for an assay with products of its own); a
    click on the cell lists it with the assay's own rows, and the row is
    tagged `also <assay>`. This includes a primer of one assay that
    makes, alone, the molecule that is another assay's designed product.
  - A cell's hover text lists its first 20 products and says how many
    more there are.

- **`results.json`: the results as one document, for a program to read.**
  Every run that finishes writes it beside its reports. Its lists are the
  tables of the TSV files (`samples`, `products`, `no_product`,
  `fastq_diagnostics`), their fields named as the TSV columns are and
  their values typed (a number as a number, yes or no as `true` or
  `false`, a sample's files as a list, an empty cell as `null`), plus one
  list that is in no TSV file: `calls`, a row for each sample and assay of
  the primer file with what the sample shows for it (`target`,
  `not-detected`, `minority`, `none`, `not-analysed`, ...), how that
  counts (`Group`) and the plain answer where there is one (`Positive`:
  `true`, `false`, or `null` for a call that is neither, such as a product
  withheld or one the run could not have shown), as the HTML report's
  grid shows it. `schema` names the layout (`insilicoPCR/results/1`); the
  Reports page says what may change under that number. Each list and its
  TSV file are written from one table by the same code: **a TSV column
  renamed is now a change of the schema**.
- **`run.json`: the manifest of a run.** The version, the command line,
  the settings, the tools, the primer file with its SHA-256 as the run
  read it, each input file with its size and time of last change, and the
  reports and tables the run wrote with their sizes and SHA-256. It holds
  full paths and the command line as typed.
- A Tm that rounds to zero from below is written `0.0`, not `-0.0`, in
  `report.tsv`, `no_product.tsv` (its reasons too) and `results.json`.

- **One run, one folder, under fixed names.** Every file a run writes has
  one name, at the top of its output folder: `results.json`, `run.json`,
  `report.tsv`, `samples.tsv`, `no_product.tsv`, `fastq_diagnostics.tsv`,
  `report.html`, `gel.png`, `log.txt`, and `sites/<sample>.tsv`. `consolidated_report/`,
  `detailed_report/`, `QAlog.txt` and the numbered files of a second run
  (`report(1).tsv`) are no more: a script reads `report.tsv` without
  looking for the latest. **This breaks every path a script read in a 2.x
  folder**; the Outputs section of the Running page lists the old and new
  names side by side.
  - A folder that already holds a run is refused, with exit code 2 and
    nothing written: **a script that reruns into one folder now needs
    `--force` or a new folder**. `--force` replaces that run's files: only
    files a run writes, all of them or none, and only once the new run has
    read its primers and checked its input. Refused all the same: a folder
    of a run of 2.x, one with a `work` folder that is not a run's, and one
    holding files under names a run writes (`samples.tsv`, `report.html`,
    `log.txt`, `run.json` are common names) that no run wrote.
  - The application gives each run a folder of its own in the folder
    chosen (`insilicoPCR_2026-11-30_141502`).
  - The working files of FASTQ input (baited and merged reads, the
    mini-assembly, extended reads: tens to hundreds of megabytes a sample)
    are written under `work/` and removed when the run ends, however it
    ends. `--keep-work` (in the application, a FASTQ setting) keeps them.
    Up to 2.x they were always kept.
  - `log.txt` is one file, written by the command line and the application
    alike: the record of the run (what `QAlog.txt` held), then every
    message the run gave, with what its programs printed. A run that
    failed, or was stopped from the application, leaves its messages and
    how it ended, with no record: a command-line run keeps them too, which
    it did not. A run that is killed (Ctrl-C, `kill`, a scheduler) writes
    no log; it leaves `work/` and `sites/`, and the next run into that
    folder needs `--force`.
  - Other names that changed: `primer_tmp.fasta` is `work/primers.fasta`
    (kept with `--keep-work` only), `synthetic_gel_report.png` is `gel.png`
    (`gel_page_001.png` and on for more than 100 samples).
  - **Open Previous Run** opens a folder of 3.0; a folder of 2.x or
    earlier is not reopened.

- **A run that leaves samples out exits with code 3.** The run finishes
  and writes its reports in full for the samples analysed; samples left
  out (a faulty file, names that clash, long reads) are named as before, and on the last
  line of standard error ("1 sample was not analysed (isolate_02): the
  reports hold the 3 samples analysed. Exit code 3; give --allow-partial
  for 0."). The application ends its output area with the same count and
  names. The exit code was 0, and a script could not tell such a run
  from a complete one without reading its reports. `--allow-partial`
  gives 0. A run with no sample to analyse still fails with code 1; its
  message reads "every sample is left out", where it read "every input
  file is faulty" (a file of long reads is not faulty). The benchmark
  takes exit code 3 for a finished run, and scores the cases of a sample
  left out as `NOT_ANALYSED`: not right, and no negative. No scenario
  means a sample to be left out: such a case fails the benchmark's exit
  status, as a run that did not finish does, with a baseline or without
  (a concordance, whose samples are the user's, is not failed for it;
  against a baseline, a case that was scored and whose sample is now
  left out is worse than the baseline). With `--allow-partial` the last
  line still counts and names the samples left out.

- **Long reads are refused.** A FASTQ sample where more than 1 read in
  100 is longer than 1,000 bases (Nanopore, PacBio) is left out by the
  input check as not analysed, with what it found ("193 of 300 reads are
  longer than 1,000 bases, the longest 15,302"): neither positive nor
  negative, in the run's warnings, `log.txt`, `samples.tsv`,
  `results.json`, `run.json` and the HTML report as any sample left out.
  It was baited, assembled and called by rules made for short reads, and
  its negatives were worth nothing. Give an assembly of the reads.
  Sequences already assembled and saved as FASTQ (contigs, a reference)
  are refused the same way when they are longer than 1,000 bases: give
  them as FASTA. Shorter ones, such as most Sanger reads, are run as
  short reads, which they are not. In a sample of 100 reads or more, one
  stray long record does not refuse the sample. `--input-check quick`
  judges a sample by the first 1,000 reads of each file, and its message
  says which reads it looked at ("999 of the first 1,000 reads are longer
  ...", "49 of the 59 reads before a fault in the file ...", or for a
  pair what it looked at in each file). The HTML report's tile for
  samples left out reads "samples not analysed" (it added "faulty input
  files", which a file of long reads is not). The hint of its "Input
  not analysed" section names the kinds of reason with their advice
  (replace a faulty file, rename files whose names clash, make no sample
  name or cannot be used as they are, assemble long reads) and leaves
  the rest to each row; `log.txt` names the kinds, and each sample's
  line says which. The number of reads before a cut in a gzipped file
  is now every read before it (the last block read was lost with the
  error: "after 0 complete reads" for a small file). The sample
  model has a library kind (short or long reads), for a mode of their own
  later.

- **A product of the mini-assembly takes the reads' counts, and can be a
  minority product too.** A contig is built of the reads of every version
  of a locus: in a sample where a fifth of the copies keep a probe's site,
  Tadpole builds a contig with the site and one without, and the sample
  was detected with nothing to say on how few reads. A product of the
  mini-assembly that a read or a merged pair holds whole now has
  `ReadsSupporting` and
  `ReadsInformative` (the reads that hold that version of it, and those
  that could) and `Minority` `yes` under `--read-min-fraction`. The
  product is listed in any case, whatever the number of reads that hold
  it whole (none or one included): the rule of 2 reads is for products
  called from reads. The run's messages and `log.txt` warn of each. A
  product that no read holds whole in either version, as one longer than
  a read, has no count and no label. On the
  benchmark's read cases, 44 contig products carry counts, the lowest
  share 80%, none a minority; verdicts unchanged.

- **Read-extension products get no minority label**, by decision: the
  share of extended reads that hold a product is not a share of the
  sample. Of two versions of a product longer than a read, the extension
  usually reports one, sometimes both, and not necessarily the commoner
  one. Mixes of a 4,000 bp product with a 4,300 bp allele at 50/50, 80/20
  and 90/10 each gave the 4,000 bp product alone, in every extended read;
  with 80% of a 3,514 bp version and 20% of a 3,214 bp one, two of three
  read sets gave the 20% version alone and one gave both. (This entry
  said that the extension follows the best-supported path, and so did
  each extension row of the report; the rows now say "one path through
  the reads, extended from a primer".) A single product whose primers have
  other sites in the genome is held by a small share of the extended
  reads (15% with 5 other sites each). This is now a known gap in the
  Limitations page; the rule for extension products is unchanged.

- **A product a minority of the reads holds is listed, as a minority
  product.** A product called straight from reads needed 2 reads and
  `--read-min-fraction` (30%) of the informative reads; under that share it
  was not reported (`WEAK_READ_SUPPORT`), and the report could not tell
  "no product" from "a product in a fifth of the reads".
  - Such a product, held by 2 reads or more, is now a row of `report.tsv`.
    Three new last columns: `ReadsSupporting` and `ReadsInformative`, for
    every product called from reads, and `Minority`, `yes` for these.
    **A script that counts an assay's rows as its positives must read
    `Minority`**, as it must read `ProbeDetected`.
  - The assay is neither positive nor negative. HTML report: a state of its
    own, **Minority product** (`◔`), with the product's size, its share in
    the hover text, and a tile. Gel: the band is drawn in a light grey,
    with the legend entry **Minority product**. `samples.tsv`:
    counted in `Products`, not in `Detected`.
  - Diagnostics: new status `MINORITY_PRODUCT`. `WEAK_READ_SUPPORT` is now
    a product in one read only, still not reported.
  - The share labels a product and never hides one, as a declared size
    does. This entry covers the products called from reads. The products
    on the contigs of the mini-assembly take the same label, and those
    found by read extension take none: see the two entries above.

- **The best rejected site is the one most like the primer, and a site
  nearer to being accepted is named beside it.** `BestSite` in
  `no_product.tsv` is the site that differs least from the oligo;
  when a site of another place passes the 3' rule and melts within 5 °C
  of the Tm needed, the reason adds "another site comes nearer to being
  accepted: it melts at 49.9 °C (...)". The two are different questions,
  and no one order answers both: on 5,737 primers' own sites degraded on
  purpose, "differs least" names the degraded site 93.5% of the time
  (88.7% on 177 natural sites between two *Listeria* species), the order
  before it 91.1% (75.1%), and an order by the 3' rule or the Tm 24 to
  62%; on genomes with chance sites only, it is the reverse.

- **The search keeps the places most like each oligo, and a probe's best
  place in each product.** It kept, of the places it does not propose as
  sites, the three nearest to being accepted: a primer's own site, changed
  too much, was often not among them, and the run named a chance place.
  It now keeps the three most like the oligo too. Of 5,414 primers' own
  sites degraded on purpose and rejected, 93.3% are kept (78.8% before),
  at the same search time, and the degraded site is the one named in
  79.7% of them (72.9%). For a probe, the place most like it is kept for
  each stretch between two primer sites that face each other: a product
  without its probe called from reads, or by read extension, now gives
  the probe's best place in its row (`ProbeLocation`, `ProbeSize`,
  `ProbeMismatches`, `ProbeTm` were empty), and
  `no_product.tsv` names it. A probe place cut by the end of a
  read is not shown: part of it lies outside the product.

- **In a reaction of several assays (`mix=`), assays with different probes
  each keep their row of the product**, with their own `ProbeDetected`. A
  duplex with a probe for each target, or each allele, reported the
  molecule once, and the second assay read "no product" whatever its
  probe did. Assays without a probe, or with the same probe, are reported
  once as before.

- **`samples.tsv` has a `Detected` column**, after `Products`: the
  products that count (their probe detects them, or their assay has no
  probe; not minority products, nor products of one primer alone). A
  sample with products and `Detected` 0 is positive for no assay.

- **An extension product without its probe that the read pairs do not
  confirm reads as "not confirmed by read pairs"**, as with its probe
  (`EXTENSION_NOT_SUPPORTED_BY_PAIRS`), its detail saying it lacks the
  probe. It was a plain negative: an extension the pairs do not confirm
  may be a wrong turn, and says nothing of the real product.

- **Gel: the tenth assay's colour is a dark indigo**, not a grey that
  read like the dark grey of a product its probe does not detect.

- **Fixes from two reviews of the 3.0 code** (three reviewers each time:
  the code by part, then the fixes, the probe cases on simulated genomes
  and reads, and the documentation against a run; none of these is in a
  release).
  - HTML report: a cell whose products all lack their probe has a state of
    its own, **Probe not detected** (`⊘`), with a tile and a legend entry.
    It read "No product" beside "a product was found". Negative as before.
    A product its probe does not detect is marked in a cell's hover text.
  - `no_product.tsv`: for a product called from reads, or by read
    extension, without its probe, the probe is said to have no accepted
    site in the product the reads hold (it said "none was found in the
    mini-assembly"), and the primers of such a product are no longer
    listed as without a site.
  - `no_product.tsv`: a probe's reason says where it was looked
    for, "no site between its primers' sites reaches 55 °C": it read "no
    site reaches 55 °C" for a probe with a perfect site elsewhere in the
    sequence, where a probe is not looked for.
  - `no_product.tsv`: a probe with accepted sites, none of them in
    the product, is named with that reason (the row had no oligo). In a
    `mix=` reaction, an assay whose read product without its probe is
    reported under another assay gets the probe's reason too.
  - FASTQ diagnostics: new `Assembly` value `PRODUCT_WITHOUT_PROBE`, for a
    mini-assembly that holds the product without its probe (it read
    `NO_VALID_PAIR`). "Seen in too few reads" beside a product reported
    without its probe says that what it counts is the product with its
    probe. Neither the detail nor the log says "reported as not detected"
    any more, which was untrue of a product that a `mix=` reaction reports
    under another assay. A product closed by extension without its probe
    is described as what it is: reported, or, when the read pairs do not
    confirm it, not reported and why.
  - Search: a primer under a 3' rule that tolerates mismatches
    (`--3p-penalty` above 0) is also read from its last bases. Found by a
    word alone, a site with an indel next to the 3' window could be
    aligned with its 3' end a base or two off and missed, where the
    default rule accepts it. And a site cut by the end of a linear
    sequence keeps to the length limit too (it could have one base more
    deleted than a site may).
  - `log.txt` counted an assay whose product is in the report, not
    detected, among those with "no product": it is counted apart, as "a
    product its probe does not detect". The "Why no product" section of
    the HTML report says it lists those assays too.
  - Gel viewer: in a band of several products (in black, or two assays of
    one size), the tooltip and the copied details say which one its probe
    does not detect; the search finds such bands by `probe not detected`;
    and of two bands drawn 3 px apart, each can be pointed at (the later
    one covered the other, whose tooltip could not be reached).
  - `--help` no longer shows `[-e value]` in its usage line; the diagrams
    of the documentation no longer show BLAST, and say Java 25, which is
    what a release bundles (they said 26).
  - In a reaction of several assays (`mix=`), a product that one assay's
    probe detects could be reported under another assay whose probe does
    not, by its name: the positive assay then had no row. The detected
    product is now the one kept; an assay whose probe does not detect the
    product is no longer said to have made it "under" the other.
  - FASTQ diagnostics: a product without its probe at another size than
    the assay declares no longer turns "not checkable from the reads" into
    a plain negative (one of the declared size does: it is found).
  - Read extension goes on for an assay whose only closed product lacks
    its probe while some extended read holds the product with the probe:
    later rounds may close it with the probe.
  - `no_product.tsv`: an oligo's best rejected site no longer
    depends on the order the sites are met in (three sites could each be
    "closer" than the next); the order is the one of the entry above. An
    assay whose product is reported without its probe gets the probe's
    reason, not "no two primer sites face each other"; and a primer too
    weak to anneal is quoted its own Tm on a perfect match, not that of
    another primer of its role.
  - HTML report: the sizes a cell shows leave out a product its probe does
    not detect.

- **Read extension reports a product without its probe too**, which
  completes the two entries below.
  - A product found by extending reads is detected when the extended
    reads that hold it with an accepted probe site are enough to close it,
    as before. When they are not, but those that hold it are, with the
    probe or without, it is closed all the same, checked against the read
    pairs, and reported with `ProbeDetected` `no`; not a second time when
    the mini-assembly or the reads report it without its probe already.
  - New status in `fastq_diagnostics.tsv`, `PRODUCT_NOT_DETECTED`:
    the sample holds the product (in the mini-assembly, in reads or in
    extended reads) but its probe does not detect it. Such an assay read
    as `NOT_IN_READS` or `NOT_CLOSED_BY_EXTENSION`, "no complete
    amplicon", or as `PARTIAL_BAIT`, which was no longer true of a product
    the report lists. A status that says something else of the reads stays,
    and its `ReadDetail` says where the product without its probe is held.

- **Read-level calls report a product without its probe too.** What 3.0
  does for contigs (below), for the products called straight from reads.
  - A product is detected when the reads that hold it with an accepted
    probe site are enough for a call on their own, as before (at least 2
    reads or pairs, and `--read-min-fraction` of the informative reads).
  - A product that at least 2 reads hold without an accepted probe site
    is reported with `ProbeDetected` `no`, on the support of those reads,
    whether or not the product is also called with its probe (changed in
    the review of the minority products, at the top of this list: it was
    reported on the support of all the reads that hold the product, and
    only when those with the probe were too few for a call). An assay
    with no product its probe detects stays not detected (its diagnostics
    status, `PRODUCT_NOT_DETECTED`, is in the entry above).
  - Nothing is added when the mini-assembly reports the product without
    its probe already.

- **A product without its probe is reported, as not detected.** For an
  assay with a probe, a product in which the probe has no accepted site had
  no row at all: the report could not tell "no product" from "a product the
  probe misses".
  - **Breaking:** `report.tsv` has a new last column, `ProbeDetected`
    (`yes`, `no`, empty for an assay without a probe), and a row for each
    such product, with `no`. A script that counts an assay's rows as its
    positives must read the column.
  - On a `no` row the probe columns give the probe's best rejected site
    within the product (the highest-melting), when the search kept one
    there; otherwise only the probe's name.
  - The assay stays not detected: it is still in `no_product.tsv`,
    the HTML report does not count it as positive (its cell says why, and
    the products table tags the probe "not detected"), and the steps that
    ask whether an assay has its product are told it has none.
  - On the gel it has a band, since the primers make it. Coloured by assay
    or by size check, the band is in a colour of its own (dark grey), and
    the legend lists "Probe not detected" when the gel has one; its
    tooltip says so too.
  - For products found on contigs (an assembly, or the mini-assembly of a
    read set); the entry above adds the calls made straight from reads.

- **A degenerate oligo is one oligo.** A primer or probe with IUPAC codes
  was expanded when the primer file was read, and from there on each of its
  sequences was a primer of its own (`toxA-F_0`, `toxA-F_1`, ...). It is
  now one oligo, as the file writes it; its sequences are expanded for the
  search only.
  - **Breaking:** the reports name it by its own ID: `ForwardPrimer`,
    `ReversePrimer` and `Probe` in `report.tsv`, `Oligo` in
    `no_product.tsv`, and the HTML report say `toxA-F` where 2.x said
    `toxA-F_3`. A sample's table of sites and `primer_tmp.fasta` still name
    the sequence.
  - Nothing changes in which sites are accepted: every sequence the oligo
    stands for is still searched and judged as an oligo of its own, at the
    run's oligo concentration, and a site is the oligo's when one of them
    is accepted there. Reading a degenerate base as whichever base pairs at
    the site was tried and dropped: on sites planted with up to three
    changes it gave another Tm than the best of the sequences for about 1
    site in 20 (up to 2.5 °C lower), and some sites near the minimum were
    no longer accepted.
  - The HTML report's run details list the degenerate oligos with the
    number of sequences each stands for; `log.txt` already gave it with
    each oligo's Tm.
  - A primer named like a sequence of a degenerate one (`X-F_1` beside a
    degenerate `X-F`) no longer stops the run: the two are two primers of
    one role.
  - In `no_product.tsv` a degenerate oligo has one best site, the
    closest of those of its sequences.

- **A site in place of a BLAST hit.** Inside the program a primer or probe
  site was still a BLAST hit (`BlastResult`: query and subject positions,
  the subject numbered backwards on the minus strand), and the code that
  repaired BLAST's alignments was still there. It is now a `Site`: the oligo
  aligned from end to end on a sequence, as the search finds it.
  - Nothing changes in what a run writes: reports, per-sample tables of
    sites and the files kept in a sample's folder are the same, byte for
    byte, on the five-isolate example and on two *Brucella* samples, as
    assemblies and as reads. The table of sites keeps its columns.
  - Gone with the BLAST hit: `TrimmedEnds` and `QueryTemplates`, which read
    back from the FASTA file the bases BLAST left out of an alignment (a
    sample's FASTA is no longer read a second time for its sites, and the
    warning about sequences "with a trimmed primer or probe hit" that could
    not be found there is gone with it); a hit whose aligned bases were not
    known; a count of mismatches given apart from the alignment it counts.
  - `SiteRules` judges a site (the 3' rule, then the Tm) and `SiteTable` is
    the one class that knows the table's columns, in place of
    `BlastHitParser`, `BlastHits`, `BlastField` and `BlastTsv`. The finder's
    own record of a place it proposes is `finder.Candidate`.
- **One way to work out a Tm.** The 2.x calculation, which let Primer3's
  search find its own alignment of an oligo on the bases under a site, is
  removed: only a run with BLAST used it. A site's Tm is that of the oligo
  where its alignment puts it, and so is an oligo's own Tm, on its perfect
  complement (the Tms in `log.txt`, and the "unlikely to anneal" notes).
  - Nothing changes in the results: every benchmark case is the same as its
    baseline. The two calculations give an oligo of 7 to 60 bases the same
    Tm on its complement (checked on 20,000, repeats and palindromes among
    them).
  - An oligo longer than 60 bases has the Tm of the whole of it in the log,
    as its sites already had; 2.x gave that of its 3'-most 60 (half a degree
    apart at most on the cases tested).
  - `no_product.tsv` names a probe only where it was looked for,
    between two sites of its primers that face each other, whatever built
    the run's options (a test that built them as 2.x did still named one
    looked for nowhere).
  - `AmpliconOptions.placedSites` and `SiteSearch.settings` are gone.
    `Thal.thal`, the port of Primer3's own search, stays in `thermo` as what
    `Thal.placed` is checked against; no run calls it.
- **BLAST is removed.** A run starts no `blastn` and no `makeblastdb`, and
  the program no longer needs them installed. To compare a result with
  2.x's, run a 2.x release beside it (the benchmark does, with `--app`).
  - **Breaking:** `-e`/`--evalue` is refused, as the options removed in 2.0
    are: `-e was removed in 3.0: it was BLAST's e-value, and the program
    now finds primer sites itself ... Leave it out`, exit code 2, and the
    usage line of `--help` no longer shows `[-e value]`. The
    window has no e-value field, and its FASTQ settings name
    `Memory for BBTools`.
  - The portable ZIPs no longer hold NCBI BLAST+ (`runtime/linux/blast`,
    `runtime/windows/blast`, its licence and that of nghttp2): about 90 MB
    of programs less in the repository's files, and `VERSIONS.txt` has no
    `BLAST+` line. The ZIP without a runtime, and so the conda package,
    needs Java and BBTools only (the Bioconda recipe still lists `blast`
    until it is updated for 3.0).
  - `log.txt` has no `BLAST Location` line; `Tools:` names BBTools and
    Java; the run's settings say
    `Search for primer sites: the program's own`. The environment variable
    `INSILICOPCR_FINDER` and the property `insilicopcr.finder`, which chose
    the search for one unreleased day, are no longer read.
  - What is kept from BLAST is the shape of the per-sample table
    (`sites/<sample>.tsv`, the columns 2.x asked of
    blastn), and with it the names of the classes that read it. The 2.x way
    of working out a site's Tm, which only a run with BLAST used, was still
    in the code after this change; the entry above removes it.
  - The memory setting (`--memory`) still limits how many samples are
    searched at once, at 2 GB each: blastn's figure, kept as a caution.
  - Removed with it: `BlastRunner` (now `SiteSearchRunner`), `BlastQuery`
    (the decompressed copy and the 1 Mb pieces), `BlastDatabaseBuilder`;
    the Windows test harness's cases that killed a run during blastn and
    held its database open; BLAST from the packaging scripts, the smoke
    test and the monthly check of newer versions; the run of the quick
    tier's assembly cases with BLAST in `BenchmarkTest`.
- **The program's own search for primer sites is now the search of a run**,
  in place of BLAST: nothing has to be set (the entries below describe it,
  from when a run had to ask for it). For one more change BLAST was still
  there behind `INSILICOPCR_FINDER=blast`, to compare with 2.x; the entry
  above removes it.
  - What changes in the results, from 2.x
    (`docs/wiki/Amplicon-Calling.md`, "The search for primer sites"):
    - Sites BLAST could not find are found (it needs 7 matching bases in a
      row somewhere in a site).
    - A site's Tm is that of the oligo where it is aligned, on the bases
      from its 5' end to its 3' end. 2.x let the Tm calculation look for its
      own alignment in a window around the BLAST hit. The same number on a
      perfect site, and on 98 of 100 sites with one substitution; the sites
      accepted differ for 1 in 1,000 (ordinary primers) to 4 in 1,000
      (primers melting above 66 °C), most of them accepted now.
    - With `--3p-penalty` above 0 only: an indel inside the 3' window is
      scored as an indel, where 2.x counted a mismatch for every base it
      shifts (a 1-base A/T deletion two bases from the 3' end: 3, where 2.x
      counted three mismatches, 7 or more).
      With the default, a site with such an indel is rejected, as before.
    - Gap characters (`-`) are left out of a sequence wherever they are;
      blastn refused a file whose first sequence line held nothing else,
      and its sample was not analysed.
    - `-e` changes nothing (a run given one says so): the search has no
      such cut-off.
  - What a run says: `Search for primer sites: the program's own` among its
    settings (`log.txt`, the HTML report's run details), in place of
    the e-value; `Tools:` no longer names BLAST+, which is not started, and
    no primer database is made (`primer_tmp.fasta.n*`);
    `Completed the search for primer sites` in place of `Completed BLAST`;
    `no site: none was found` in `no_product.tsv`.
  - The benchmark judges by 3.0's rule: the oligo's Tm where it differs
    least from the planted site (2 for a mismatch, 3 for each base of an
    indel), found by a small alignment of the benchmark's own, on the bases
    under the oligo and none beside them. A site planted with four
    substitutions near its 5' end can be read with one indel, and is judged
    so. No case is left unscored for depending on a convention (119 of the
    full tier's 1,320 site cases were): the search finds every planted site
    the rule accepts and no other, 1,320 of 1,320. BLAST, judged by the same
    rule, differs on 15. The baselines are rewritten from the default
    search; `BenchmarkTest` also runs the quick tier's assembly cases with
    BLAST.
  - Measured with the default search: every assembly case of the full
    tier is right (1,534) and 459 of its 564 read cases, the others being
    the gaps of read mode (a repeat inside a product, a site no read is
    baited for). On the standard tier BLAST gives the same result for every
    case but one, a site its Tm accepts and the rule rejects, in 398 s
    against 134 s. Two *Brucella* read sets with their assemblies give what
    they gave, and the five-isolate example its report, byte for byte.
- The program has its own search for primer sites, which 3.0 uses in place
  of BLAST (`ca.canada.inspection.finder`). At first a run had to ask for
  it (`INSILICOPCR_FINDER=builtin`).
  - A primer is looked up by its last 5 bases, which every site the default
    3' rule accepts holds, and aligned from end to end where they are found:
    no accepted site is missed for want of a longer exact match (BLAST needs
    7 bases in a row). A site's place, mismatches and Tm come from that one
    alignment, so the Tm no longer depends on where BLAST stopped.
  - It stands in for `blastn` on contigs, reads and extended reads, and
    writes the same table: every rule after it is unchanged. A circle is
    searched as a circle and a long sequence whole.
  - On the benchmark: every scored case of the full tier's assemblies is
    right (1,415; two are not with BLAST), and its read cases give the same
    results as with BLAST, case for case, in 5 minutes instead of 37 (the
    standard tier: 133 s instead of 344 s). Two *Brucella* read sets with
    their assemblies give the same too, and the five-isolate example its
    report, byte for byte.
  - Known limits, in `docs/wiki/Architecture.md`: the site of a primer
    under a 3' rule that takes mismatches, and a probe's on a read without
    its primers, need 4 of their bases in a row; a site the 3' rule rejects
    is found for certain within 3 substitutions of its primer, and further
    from it when it holds 8 of the primer's bases in a row.
- With the finder, a probe is looked for inside products: on contigs it is
  aligned at every base between two sites of its assay's primers that the
  rules accept and that face each other within the longest product, and
  nowhere else.
  - Every site of a probe in a product is found, whatever its mismatches
    (it needed 4 bases in a row).
  - The rest of the genome is not searched for probes: on a 3.3 Mb assembly
    with 300 probe assays, 6 s instead of 88 s, and the same probe site in
    each product.
  - `no_product.tsv` names a probe only where it was looked for,
    between primer sites that face each other, with its best site there;
    otherwise the line is about the primers.
  - On reads a probe is also looked up along each read, as before: reads
    that hold a probe without its primers still draw the reads of a
    product's middle, and are counted by the FASTQ diagnostics.
- With the finder, a site's Tm is that of the oligo where the finder aligned
  it (`Thal.placed`): Primer3's calculation and parameters, without its
  search for an alignment of its own anywhere in the bases under the site.
  An indel still sits wherever it is most stable; the oligo slid along the
  template is another site. A run with BLAST works out its Tms as before.
  - 0.02 ms a site instead of 0.3, and an oligo longer than 60 bases is
    scored whole.
  - The same Tm for every perfect site, 98% of the sites with one
    substitution and nearly every site with an indel. Where it differs it
    is most often higher: Primer3's search had read a mismatch as a bulge on
    each strand, a structure that melts lower than the stretch before it.
  - On the benchmark, 6 of the full tier's 1,415 scored assembly cases give
    a product that 2.x's rule does not (primers melting above 66 °C, two
    mismatches, 50 to 53 °C by the search and 55 °C or more in place); the
    standard tier and every read case are unchanged. The numbers are in
    `docs/wiki/Architecture.md`; which Tm is 3.0's rule is decided when the
    finder becomes the default.
- With the finder, which places are proposed as sites no longer rests on a
  threshold fitted to measurements. A place is proposed when the oligo, as
  aligned there, can melt at the Tm a site needs, and that is told by a
  lower limit of the free energy, at that temperature, of every duplex the
  Tm calculation can report there (`thermo.MeltingBound`, from the same
  Primer3 tables). No site the rules accept can be left out: it follows from
  how the Tm is worked out, and the tests check it on every build against
  the Tm calculation and against the run's own acceptance test.
  - Sharper too: on random DNA, 2 in 100,000 of the places that hold an
    ordinary primer's last bases have their Tm worked out, where the fitted
    score let 2.8% through (0.12% instead of 12% for primers melting above
    66 °C).
  - An oligo's best site, which `no_product.tsv` names when none is
    accepted, is now the highest-melting of all the places that hold the
    primer's last bases: the three highest-melting places that do not pass
    are kept for each oligo, found with the same limit at a lower
    temperature, and no longer its three best-scoring alignments. For a
    primer under the default 3' rule, as many are kept of the places where
    its last bases do not pair.
  - A sample's table of sites (`sites/<sample>.tsv`)
    holds fewer rejected sites: those that could have melted at the minimum,
    and those kept for each oligo's best site.
  - A structure whose enthalpy is not negative is no duplex for the Tm rule
    (Tm 0), with BLAST as well. None with a Tm above 0 °C was met.
- With the finder, a site the rules accept is no longer given up for another
  reading of its place. Of the alignments of an oligo that share half its
  length, the one with the fewest differences was the site; the fewest
  differences do not always go with the highest Tm, and where the rules
  rejected that one, an accepted reading of the same place was lost with it.
  - The reading the rules accept is now the site, and an alignment gives way
    only to one that stays. On a 3.3 Mb *Brucella* assembly, for 300 probes
    melting at 62 to 84 °C looked up along the whole genome (as they are on
    reads), 2,101 of 47,455 accepted alignments had been left with no
    accepted site on their place; none is now.
  - A primer found by its last 5 bases keeps them paired in its alignment,
    and an alignment whose end base falls outside what it may use, where the
    sequence does not end, is no longer reported as a site cut by a sequence
    end.

- `no_product.tsv`, with BLAST as with the finder: of two places that
  both look like an oligo's site, one failing the 3' rule and one melting
  within 10 °C of the minimum, the one that differs less from the oligo is
  named as its best site (2 for a mismatch, 3 for each base of an indel); it
  was always the second. Most oligos have, somewhere in a genome, a place
  with many mismatches that melts a few degrees short, which then hid the
  oligo's own site with a mismatch at its 3' end. A site that fails the 3'
  rule looks like the oligo's when it is within 3 mismatches of it, counted
  the same way (a mismatch and a 2-base indel no longer do).
  - On the full tier's site cases without a product, the reason stated is
    the designed one in 118 of the 120 cases with a 3' mismatch (78 before),
    and in 421 of the 436 with a Tm too low (427 before). In the six, the
    chromosome holds by chance a place within 3 differences of the primer,
    one of them among its last bases, which is now the one named. Before, it
    was the designed site in three of them (4 substitutions, melting 6 to
    7 °C short) and in the other three another chance place, further from
    the primer, that melted nearer the minimum than the designed site. No
    outcome changes; the baselines carry the new reasons (2 cases of the
    quick and standard tiers, 47 of the full).
- With the finder, the places kept to name a primer's best site where its
  last bases do not pair are found for certain when they are within 3
  substitutions of the primer, wherever those fall (three words of 4 bases
  apart from each other, then the primer compared base by base), and those
  kept are the ones that differ least from it. They were found only when
  they held 8 of the primer's bases in a row. A place that holds the
  primer's last bases is read from them only, and no longer also from
  another word with an indel among its last bases.

### Tests

- A benchmark is part of the repository (`docs/wiki/Benchmark.md`): samples
  whose products are known, run through the command line and scored from the
  report files, with each case's result kept as a baseline in
  `benchmark/baselines`. It uses none of the program's classes but the Tm
  calculation, so the same cases compare two versions.
  - Synthetic suites, written from fixed seeds: `sites` (primer sites with
    substitutions, insertions and deletions, judged by the documented rule
    on the planted bases), `geometry` (perfect sites arranged every
    documented way) and `reads` (the same products in simulated read pairs,
    and in the same chromosome as an assembly).
  - `BenchmarkTest` runs the quick tier on every build (about a minute and a
    half) and fails on a case that differs from the baseline, for the worse
    or for the better. `scripts/benchmark/run.sh` runs any tier, against
    this build or a release (`--app`).
  - `--concordance` runs real samples as an assembly and as its reads, with
    a primer file's assays and assays cut from each sample's own contigs.
  - A run that leaves a sample out (exit code 3, since 3.0) is a finished
    run: the cases of that sample are `NOT_ANALYSED`, never right, and a
    case the baseline scored that can no longer be scored is worse than
    the baseline (see the entry on exit code 3 above).
  - On 2.1.1, every scored case is right on assemblies in the quick and
    standard tiers. On reads the standard tier finds 118 of 144: products
    through a repeat or a tandem repeat, the bait gap of the Limitations
    page, and one 800-bp product at 15x are missed.
  - The full tier's baseline (`benchmark/baselines/full.tsv`, 1,979 scored
    cases) gives the rates on 2.1.1. On assemblies, 1,413 of 1,415: one
    site that melts at 56 °C with three mismatches is not found, and one
    insertion site is accepted on a Tm the rule's windows do not reach. On
    reads, 468 of 564: of 252 products of 100 bp to 4.5 kb, all but 3,
    missed at 15x; the bait gap 20 of 36; a repeat of 150, 300 and 600 bp
    inside a 1.5-kb product 12, 6 and 1 of 24; a tandem repeat 0 of 24.

## 2.1.1 (2026-11-27)

### Changed

- FASTQ read extension is faster, with the same products and diagnostics:
  - Each round baits the sample's reads only from the end of each extended
    read that its primer points to, the side the product lies on. The end
    behind the primer bait reads that no product holds.
  - An assay leaves the rounds once its extended reads stop growing towards
    the product, or reach `-l` that way. It keeps that round's outcome, as
    an assay still open after the last round does. Before, the rounds went
    on while any end of any open assay grew, so one negative assay whose
    reads grew away from its product kept a whole sample's rounds going.
  - After round 1, Tadpole extends through the baited reads that round 1's
    extended reads reach (`_extensionLocalReads.fastq.gz`), not through all
    of the baited reads every round. The rounds still bait reads past that
    from the sample's reads.
  - Checked against 2.1.0 on a 65x *Brucella* read set with 50 designed
    products of 300 bp to 4.9 kb, 48 *Brucella* read sets and four
    *Globodera* samples: the same products and the same diagnostics. Time
    went from 278 to 222 s on the 50-product set, and from 1,490 to 1,195 s
    on a *Globodera* sample whose seven negative assays kept 11 rounds going
    (now 9).
  - A read-extension row's `GenomeLocation`, the product's place on its
    extended read, can change, because the reads now grow less behind the
    primers. Its size does not.

## 2.1.0 (2026-11-27)

### Added

- Synthetic gel: a band's hover text shows how each primer and probe binds
  (mismatches and indels, those in the 3' window, unpaired 5' bases, Tm),
  its weakest site, and what it was called on (the assembly, or how many
  reads support it). Co-migrating amplicons each give their weakest site;
  "Band details" adds each one's binding, contig, location, strand and the
  report's description. A saved SVG keeps the same text as each band's
  title. The search also finds a band by a primer or probe ID
  (`GamelRos-R`). A popup near the screen's edge opens on the other side
  of the pointer instead of being cut off.

### Changed

- `report.tsv`: a product of a FASTQ sample's mini-assembly (Tadpole's
  contigs of its baited reads) has `Source` `mini-assembly`, not
  `assembly`, which now means an assembly given as input only. The HTML
  report tags these contigs `mini-assembly` in the amplicons table (and says
  so in the grid's tooltips), and the
  synthetic gel's hover text says "Called on: mini-assembly of the baited
  reads (Tadpole)". A report written before still reads as it was. Scripts
  that take `assembly` for every contig product of reads should read
  `mini-assembly` too.
- Internal: the 1.x mismatch-count code, which only tests still ran, is
  removed; each site's Tm is kept with its hit; primer header labels and the
  range checks of the settings are read in one place. The reports are the
  same. A rejected `--tm-margin`, `--na`, `--mg` or `--dntp` is now shown as
  written (`-1`, not `-1.0`).
- FASTQ input: a sample in which no read holds an accepted primer site is
  not baited a second time nor assembled (the second bait read every read
  of the sample to keep none). Its reports are the same.
- `--gel` draws the gel from the run's rows instead of reading `report.tsv`
  back. The pictures are the same.
- Each assembly (and mini-assembly) is read once for its sequence
  descriptions, lengths and circles, instead of up to four times (a
  gzipped one decompressed each time; it is still decompressed again for
  blastn).
- FASTQ input, unpaired reads: the baited reads are searched with blastn
  once, not twice (the second search was of the same reads).
- The window reads a report for the gel viewer (**View Gel Image**, a
  previous run, a report TSV) on a thread of its own: it no longer stops
  answering while a large report is read.

### Fixed

- Two assays sharing a reaction (`mix=`) and their primers: the assay whose
  product the report gives under the other was looked for again in FASTQ
  input. Its reads were extended, the diagnostics called it missing, and a
  product from reads alone was not said to be reported under the other in
  `report_no_product.tsv`. Each assay is now called on its reads, and a
  product the reads hold for both (same primer sequences, same size) is
  reported once; products of other primers at one size are both reported.
- `report_no_product.tsv` counted a mismatch within a primer's first 5'
  bases twice, as a mismatch and as an unpaired 5' base ("2 mismatches and
  indels, 1 unpaired 5' base" for one of each). The same count chose the
  site shown for an oligo without an accepted site.
- The window: a run stopped just after it finished kept its reports, but
  **View Gel Image** and **View HTML Report** opened the previous run's.
- A run whose reports could not all be written (a full disk) left those
  already written, and a `report.tsv` cut short, without a QAlog, and the
  next run numbered its report after them. They are now removed, as for a
  stopped run.
- FASTQ input: a sample that ran out of memory, run again alone, whose reads
  BBDuk then refused, failed the run instead of being left out.
- CI: a manual run started on a release tag published the release without
  checking that the program's version is the tag's. Qodana analysed the
  code as Java 21.
- CI and releases: a release tag is checked first, in seconds (its form,
  `pom.xml`'s version, the `CHANGELOG.md` heading, that it is on `master`),
  not by the smoke test minutes in; a run again on a tag no longer replaces
  the published ZIPs (Zenodo and the Bioconda recipe hold the first ones),
  and a tag with a suffix is a pre-release. The version is worked out once
  for both builds, and a manual run's is checked. The ZIP without a runtime
  is tested with, and its `VERSIONS.txt` names, the BLAST+ and BBTools the
  portable ZIP bundles (they were written by hand, and fell behind). A
  checkout without Git LFS fails at once. The Windows tests run beside the
  Windows ZIP's build and harness, every job has a time limit, and a push
  to a pull request cancels its run still going. The Windows ZIP has a
  `VERSIONS.txt` too. `scripts/docs/publish-wiki.sh` no longer deletes, or
  overwrites and pushes, a folder that is not the wiki's clone.

### Documentation

- Wiki, Why Tm: a "What the margin shows" section, from 46 *Brucella*
  assemblies and 19 *Globodera* read sets: the published assays that rely
  on a weak site or match another species, and how to read an assay that
  gives no product (`ta=`, then the reason as a finding about the assay).
- Wiki checked against the code, 25 statements corrected: among them, a
  site can melt a little above the oligo's perfect-match Tm;
  `Forward5PrimeUnpaired` counts every primer base past a contig end; the
  `Products` column counts products; the launchers run the command line
  too; the pipeline makes the BLAST database before baiting the reads; the
  1.x mismatch counts are gone from `AmpliconOptions`; and the messages of
  a FASTA file that does not start with `>`. The no-runtime ZIP's
  `VERSIONS.txt` names BBTools 40.05 too.

## 2.0.0 (2026-11-26)

### Breaking (2.0)

- A primer or probe site is accepted when its Tm on the template reaches
  `--anneal-temp` (default 60 °C) less `--tm-margin` (default 5 °C), and a
  primer's 3' end passes the 3' rule (`--3p-window`, `--3p-penalty`, as
  before). One rule for every oligo of every assay. The Tm is Primer3's
  thermodynamic alignment (`ntthal`), ported to Java, on the template under
  the site with the bases BLAST left out. `--na`, `--mg`, `--dntp` and
  `--oligo-conc` set the reaction (defaults 50 mM, 3 mM, 0.8 mM, 250 nM).
  See the wiki page Why-Tm for the evidence.
- `ta=<°C>` on a primer header (as `size=`) gives the assay's own annealing
  temperature: its sites are judged at it, the other assays at
  `--anneal-temp`, so that assays published at different temperatures run in
  one file. Assays of one `mix=` reaction share one temperature. The log,
  `QAlog.txt` and the run details list them.
- `-m`/`--mismatches`, `--probe-mismatches` and `--5p-truncation` are
  removed: a command line that gives one fails and says what to give instead.
  Unpaired 5' bases and bases past a contig end lower a site's Tm instead of
  being free up to a count. FASTQ mode baits reads with 1 edit per k-mer,
  then, for oligos of 18 to 21 bases, 2 substitutions per 18-base k-mer in a
  second pass.
- The window has an annealing temperature in place of Mismatches; Amplicon
  settings has the Tm margin and the reaction, and no longer probe mismatches
  or 5' unpaired bases.
- `report.tsv` has three more columns after `SizeCheck`: `ForwardTm`,
  `ReverseTm` and `ProbeTm`. The columns of 1.x keep their places. The HTML
  amplicon table shows them.
- `report_no_product.tsv` (new) and the HTML report ("Why no product") say,
  for each assay without a product in a sample, which oligo has no accepted
  site, its best site and the rule that site fails, or that the sites pair
  into no product. The best site is one that looks like the oligo's (within
  10 °C of the Tm it needs, or failing the 3' rule alone and differing by 3
  bases at most) before a chance match of a few bases; `QAlog.txt` counts them (assay-sample pairs, and assays). An assay of a `mix=` reaction
  whose product is reported under the other assay is listed with that
  assay's name, and counted apart. The log lists each oligo's Tm on
  a perfect match (a degenerate oligo's range on one line), and flags one
  below the minimum.
- Oligos longer than 60 bases are scored on their 3'-most 60 against the
  whole template strand under them, as Primer3's thermodynamic alignment
  takes no longer pair on both sides.
- A reaction with no cations for a Tm (`--na 0` with `--mg` at or below
  `--dntp`) is refused, and so is a `--tm-margin` at or above
  `--anneal-temp` or an assay's `ta=`: a site without a duplex melts at
  0 °C, and a minimum of 0 °C or below accepted every hit.
- FASTQ mode: a second bait pass keeps the reads within 2 substitutions of an
  18-base k-mer of an oligo of 18 to 21 bases. One edit per k-mer missed
  sites the Tm rule accepts, most in short primers: 2 mismatches in the first
  5 bases of an 18-base primer leave neither of its 17-mers within 1 edit. Of
  random sites the Tm rule accepts, on 9 panels, the bait missed 7% with 2
  substitutions and 19% with 3; now 1.3% and 13%. On a *Globodera* sample the
  run took 357 s instead of 310 s; the pass for every oligo took 588 s, for
  0.4% and 7%. Sites with more differences may still bait no read (wiki
  Limitations).
- Licence: GPL-3.0-or-later (Primer3's code is GPL), from MIT.
- The five-isolate example's `stxQ` primers melted at 54.0 and 53.3 °C, under
  the 55 °C a site needs at 60 °C. Two bases of each are now G or C (59.6 and
  59.4 °C), written into the genomes and reads; the products are the same.
- `report_fastq_diagnostics.tsv`: a `PARTIAL_BAIT` row's `ReadDetail` now
  says "no read carries a site of the reverse primer that the rules accept",
  and adds when the mini-assembly holds a site the rules reject: one within
  10 °C of the Tm it needs, or that fails the 3' rule alone and differs from
  the primer by 3 bases at most, not a chance match of a few bases. It said "no
  read carries the reverse primer", though it counted accepted sites only,
  and with the Tm rule a primer is often in the reads at a site that melts
  too low.
- The tutorial, its example reports and the GUI and report pictures are from
  2.0.0. The tutorial's primer file gives each assay's published annealing
  temperature (`hly702` `ta=55`, `hlyQ` `ta=60`). Without it, at 60 °C,
  `hly702` gives no product on the read set SRR17090570, whose reverse primer
  site (a mismatch at the primer's 4th base) melts at 54.5 °C. 1.x accepted
  that site within `--5p-truncation`.
- `report_no_product.tsv`: a site's Tm that would round to the Tm it failed
  is shown 0.1 °C under it (49.98 °C read `50.0` against a needed 50).

### Changed

- FASTQ mode: oligos too short for the bait's k floor (17: 16 plus the one
  edit 2.0 baits with) bait in a BBDuk pass of their own. Before, they brought
  every oligo's k down to theirs. The other oligos keep the k of the shortest
  of them, and the reads of both passes are pooled, each pair once. A
  23-primer *Globodera* panel with 15-base probes, baited with 1 edit (1.x at
  `-m 1`), took 59% of a sample's reads with k=14 for every oligo. Now it
  takes 4.3%: k=14 for oligos of 15 to 17 bases, k=17 for the others. The run
  took 38 minutes instead of 3 hours.
- FASTQ mode: a product the mini-assembly reports with more primer bases
  unpaired than the reads show no longer hides the reads' product, which is
  reported too (`FastqDiagnostics` `Assembly` = `LESS_PAIRED_SITES`).

## 1.0.3 (2026-11-23)

### Changed

- FASTQ mode at `-m 3` also baits the reads within 3 substitutions of an oligo
  of 19 bases or more (a second BBDuk pass: 19-base k-mers, `hdist=3`, no
  indel), whose reads are added to the first bait's. The first bait matches 2
  edits at most: a site with 3 substitutions in each of its k-mers baited no
  read, and its product was missed though an assembly gives it. Now 3
  substitutions bait every site of a 20- to 25-base primer (51% to 97%
  before). On SRR642185 at `-m 3` the pass added 0.4% of the reads, the run
  took the same time and the reports were the same. Below `-m 3` nothing
  changes. See Limitations, "Known gaps".

### Documentation

- Installation with conda: `conda create -n insilicopcr -c conda-forge -c
  bioconda insilicopcr`, now that the Bioconda package exists (README,
  Installation).

## 1.0.2 (2026-11-19)

### Changed

- JavaFX 27.0.1 (was 26.0.1), for the window and the synthetic gel; its
  license notices in `third_party/OpenJFX` follow (the IJG JPEG notice is now
  version 10). Libraries and build plugins are updated monthly by Dependabot.
- BBTools 40.05 (was 40.04) in the portable ZIPs (#137). BBDuk, BBMerge and
  Tadpole are unchanged in it; its file reading and writing were reworked.
  Reports are the same as with 40.04 on the five-isolate genomes and reads,
  SRR642185 and a 2 x 300 bp nematode sample whose 1.4 GB multi-member
  (bcl-convert) FASTQ files BBDuk read whole (23,469,372 reads), in the same
  time. CI's `conda-check` now installs BBTools 40.05.

### Documentation

- FASTQ mode: the reads a primer site baits, stated exactly ([Limitations,
  Known gaps](https://github.com/duceppemo/insilicoPCR/wiki/Limitations#known-gaps)):
  a site always baits when some k consecutive primer bases differ from it by
  at most `-m` edits, at most 2, of which one deletion. The pages said `-m 3`
  baited k-mers with 3 substitutions; BBDuk uses its edit limit (2) alone when
  both are given, so it never did. Measured bait rates are given for sites
  beyond the rule. Nothing changes in what a run does.

### Maintenance

- A monthly CI run on `master`, which also tests the ZIP without a runtime on
  the newest Java, BLAST+ and BBTools the Bioconda recipe allows and opens an
  issue when a newer Java 25 update, BLAST+ or BBTools is out than the latest
  release bundles. Dependabot proposes newer libraries and GitHub Actions each
  month.
- Windows test harness: its waits for a run to take its output folder, and for
  a program to kill, end after 60 seconds or with the run, not after a count of
  tries. Each try queries the processes, which took seconds on a busy runner,
  and 600 tries once held the job for its whole hour.

## 1.0.1 (2026-11-19)

### Changed

- Java 25 (LTS): insilicoPCR is built for Java 25, and the portable ZIPs
  bundle it, instead of Java 26, a short-term release whose updates ended
  when Java 27 came out. It runs on Java 25 or later. Reports are the same as
  with 1.0.0 (five-isolate genomes and reads, two FASTQ samples).

### Added

- `insilicoPCR-<version>-linux-x64-no-runtime.zip` in each release: insilicoPCR
  and its libraries without Java, BLAST+ and BBTools, for package managers and
  containers (the Bioconda package is made from it). Without a `runtime`
  folder beside it, insilicoPCR runs the `blastn`, `makeblastdb` and BBTools
  (`bbduk.sh`, its classes in `bbtools.jar` or in `current/`, as conda has
  them) found on `PATH`, in the Java runtime that runs it; `QAlog.txt` names
  them. Its launcher takes Java 25 or later from `JAVA_HOME` or `PATH`. CI
  runs it on conda's Java, BLAST+ and BBTools before each release.

## 1.0.0 (2026-11-17)

### Changed (the 1.0 formats: what scripts may rely on)

- `report.tsv` has every column in every report, in one order, empty where it
  does not apply: the probe columns and `SizeCheck` were left out when no
  assay had a probe or a size, which moved the columns after them. Renamed:
  `Gene` to `Assay`, `Contig Description` to `ContigDescription`,
  `ForwardPrimers`/`ReversePrimers` to `ForwardPrimer`/`ReversePrimer`,
  `Forward5PrimeUnaligned`/`Reverse5PrimeUnaligned` to
  `Forward5PrimeUnpaired`/`Reverse5PrimeUnpaired` (they count mismatches
  BLAST kept aligned too, since 0.15.3). New: `Pairing` (`designed`,
  `one-primer`, `two-assays`) and `Source` (`assembly`, `reads`,
  `extension`), which only the primer IDs and the description's wording told.
  The program still reads earlier reports (Open Previous Run, the gel).
- `report_samples.tsv` beside each report: every sample, analysed or left out
  and why, with its products counted. A sample without a product has no row
  in `report.tsv`, and only `QAlog.txt` listed the samples.
- `report_fastq_diagnostics.tsv`: `Gene` is `Assay`.
- Standard output holds insilicoPCR's own lines, among them `Report written
  to <report.tsv>` (only the HTML report was named); what BLAST+ and BBTools
  print goes to standard error (makeblastdb's went to standard output). A
  command-line mistake prints its message and where to look on standard
  error, not the whole help on standard output.
- Exit codes: 2 when the command line cannot be used as given, nothing
  started (now also an output folder that is a file, and `-v -v`); 1 when the
  run started and failed.
- `--memory` is the name of `--bbtools-memory`, which sizes the BLAST searches
  too since 0.15.3; the old name still works. In the application it is
  **Memory for BBTools and BLAST** (**FASTQ settings…**), and `QAlog.txt` and
  the HTML report list it for every run, not only FASTQ ones.
- Application labels: **Max 5' unpaired bases** (was "unaligned", as the
  report's columns), **E-value** (was "Evalue"); the gel viewer says assay,
  not gene (**By assay**, **Assay legend**, `Assay:` in a band's details).
  The 3'-penalty help says how an indel is scored: as a mismatch at its place,
  plus 1 (it said "+1").
- Primer file: `+` is refused in every assay ID (only in `mix=` assays
  before), as the report joins two assays' names with it; a `key=value` word
  in a header that the program does not read (`Tm=60`, a mistyped
  `sise=420`) is named in a warning, as such words could change meaning in a
  later release.

### Fixed

- Primers overlapping head to head: the other primer's 3' end must lie past
  every base of a primer that does not pair with the template: a mismatch or
  an indel BLAST kept in its alignment did not count (0.15.4 counted only the
  5' bases it left out), nor 3' bases left out. Such products, which cannot
  be made (the strand the primer made carries those bases), were reported.
- FASTQ: two read sets left out for their file names (a comma, an equals
  sign) failed the run, the assemblies beside them with it, as if BBTools
  could not run; they are left out with a message ("BBTools cannot be given
  the file"), and the others are run.
- Application: **Stop**, then **Run** into the same output folder before the
  first run had ended, let go of its lock on Linux, and another run could
  start in it.
- Windows: only a folder reparse point (a junction) where a run writes is
  refused as a link: 0.15.4 refused any reparse point, such as a file of a
  deduplicated volume.
- The command line checks the primer file's sequences before it makes the
  output folder: a primer with a letter that is not a base left an empty
  folder behind.
- *Primers at contig ends*: "at least N bp" is the larger of the bases on the
  two contigs and the longer primer's length; 0.15.4 added the primer bases
  past the contig ends, which may be on the other contig where contigs
  overlap.
- `--tadpole-k` longer than a sample's reads leaves its mini-assembly empty:
  a warning says so (only blastn's "Query is Empty" did).
- Messages: an integer too large or too small for the program
  (`-m 99999999999`) is said to be so, not "not an integer"; `-e -1` is
  named as `--evalue` and as given; `-1e-400` and `0d` are no longer "too
  small"; the Tadpole settings give the same bound for 0 and -1; a primer
  header with no ID says so.
- Linux launcher: `--enable-native-access`, as on Windows: `--gel` printed
  the JVM's "restricted method" warnings.

## 0.15.4 (2026-11-17)

### Fixed

- Primers overlapping head to head (0.15.3): a pair was taken as facing each
  other when one primer's 3' end lay on 5' bases of the other that BLAST left
  out and that do not pair with the template (or were not compared with it).
  Such a product cannot be made: the 3' end sits on a mismatch in the strand
  the other primer made. Those 5' bases count only where they pair, as before
  0.15.3 where they do not.
- *Primers at contig ends* (0.15.3) named chance matches: a hit whose 3' end
  runs off a contig end must now have at least 12 of its bases (or half the
  primer, if more) aligned on the contig. Hits of 7 to 9 bases had made every such
  warning on 2,022 Brucella genomes (71), and took the place of the real pair
  0.15.0 named. Its "at least N bp" now counts the primer bases past the
  contig ends too (two 17-mers made "at least 15 bp").
- FASTQ input: an output folder with `#` in its path failed every run with
  reads, BBTools reading the `#` of a file it writes as the mate's number (it
  wrote into `run12` and `run22` beside `run#2`). The files are named from
  their folder; a sample whose own file name has a `#` is left out with a
  message.
- Command line: the input, the primer file and the output folder are checked
  before the output folder is made, as the application does: a primer file
  with a mistake left an empty output folder (and its lock file) behind, and
  an output that is a file failed as "Unable to create directory".
- Application: a run refused because another run holds its output folder
  added its lines to that run's `log.txt`; it writes nothing there now.
- Windows: an output folder holding a junction where a run writes (made with
  `mklink /J`, which Java does not see as a link) is refused as one holding a
  symbolic link is; and those names are matched whatever their case
  (`Detailed_Report`). Sample names `COM0`, `LPT0`, `COM¹` to `LPT³`, `CONIN$`
  and `CONOUT$`, which Windows keeps for devices, are left out with a message
  as `COM1` was.
- Windows, command line: what BLAST+ and BBTools print is shown in the
  console's own encoding: accents in their messages came out wrong in
  `cmd.exe` ("RÚsultats").
- Report files end their lines in LF on every system: on Windows, `report.tsv`,
  `QAlog.txt` and others ended them in CRLF, the HTML report and others in LF.
- Application: an e-value too small for a number (`1e-400`) is said to be so,
  in the command line's words, not to be "not greater than 0"; messages name
  the window's settings beside the command-line options (`-t`,
  `--bbtools-memory`, `--input-check quick`).

### Changed

- The HTML report lists at most 10,000 amplicons (50,000 in 0.15.3): a page of
  50,000 took some 40 seconds to open. The grid and counts still cover every
  product, and `report.tsv` has every row.
- Application: **Mismatches** offers 0 to 10, not 0 to 3.

## 0.15.3 (2026-11-16)

### Added

- Third-party notices: the ZIPs hold the licenses of the programs and libraries
  they bundle (BBTools, BLAST+, nghttp2 in the Windows ZIP, OpenJFX), in
  `third_party/`, listed in `THIRD-PARTY-NOTICES.md`; the smoke test fails a
  ZIP without them.
- The versions of the tools a run uses (BLAST+, BBTools, Java) are in its
  `QAlog.txt` and the HTML report's run details (`Tools:`), and the Linux ZIP
  lists what it bundles in `VERSIONS.txt`.
- Products of one primer alone are reported: a forward primer with a forward
  primer of its assay (itself or another variant), or a reverse with a reverse,
  where a sequence repeats inverted. They are a product of the tube; until now
  a documented gap, reported as nothing. Such a row is under its assay, with
  its size check, its primer columns naming one role twice, and the HTML report
  tags it **one primer**.
- Multiplex reactions: assays given the same `mix=<name>` in the primer file
  share a reaction, and their primers also pair with each other, any role with
  any role. Such a product is reported under the two assays' names joined by
  `+` (`stxQ+toxA`, its own column of the HTML report), tagged **two assays**.
  Assays without `mix=` are run on their own, so one file can hold singleplex
  and multiplex assays. `QAlog.txt` lists the groups. In one reaction, a product
  at one place is reported once (two assays may repeat a shared primer under
  their own IDs). FASTQ read-level and extension calls are an assay's forward
  with its reverse primer only.
- Application: while a run goes on, **Run** is **Stop**, which stops it (after
  confirmation) and leaves the window open; before, only closing the window
  stopped a run.

### Fixed

- FASTQ: a bait anchor (a first-bait read with a primer site) ending in
  adapter read-through baited every adapter dimer of the library in the
  second baiting: 72% of SRR35797377's 23.7 million reads, all assembled (2
  minutes, 535 MB, for the report of 14 seconds). The anchors are trimmed of
  adapters (BBTools' list) and poly-G tails before they bait, each mate on its
  own (an adapter dimer's mate is kept). On 48 Brucella read sets the calls
  are those of before.
- An assembly broken inside a primer site (the primer's 3' end on the next
  contig) left the assay negative without a word: a primer hit rejected only
  because its 3' end runs off a contig is kept for the "Primers at contig
  ends" warning (never for a product), which names it.
- Round 13 fixes:
  - Primers overlapping head to head faced away when BLAST left the 5' bases
    of one unaligned past the other's 3' end, and their product (shorter than
    a primer and `--5p-truncation`) was dropped: they face each other by the
    primers in full, as the size counts them.
  - The report numbers: from `report(999999).tsv` on, the next report's
    number was one the folder's readers ignore, and every run after it failed
    after its work. A folder with no number left is refused at the start.
  - An assay alone in its `mix=` reaction with `+` in its ID was refused; only
    assays sharing a reaction are.
  - Of two probe sites in a product, equally bound, the row shows the one
    nearest the product's start (it showed the first BLAST listed).
- Reports, round 12: an assay whose extended reads loop in a tandem repeat
  (`EXTENSION_IN_TANDEM_REPEAT`) was explained in the HTML report as a product
  too long for the reads, and left out of its read-level evidence: the mark's
  text says both, and the section counts it. The "assays" tile counted a
  column of products of two assays (`A+B`) as one more assay. The gel shows
  whether a band is of one primer or of two assays (hover text and details),
  as the report does. The HTML run details list the assays sharing a
  reaction (`mix=`), as `QAlog.txt` does.
- Round 12 fixes:
  - The output folder's link check refused folders holding links where a run
    does not write (an input folder inside it with linked reads, a `.venv`):
    only the entries a run writes, and its two report folders, are checked.
  - A probe across a circle's origin whose 5' bases BLAST left unaligned
    started before position 1 (`ProbeLocation` `-2-23`): it starts at the
    circle's end (`2998-23`).
  - `report(1000000).tsv` was counted, the next report never was, and every
    run after the next failed: numbers from a million on are ignored.
  - In a `mix=` reaction, an assay ID with `+` is refused: `a` with `b+c` and
    `a+b` with `c` were both reported as `a+b+c`.
  - FASTQ: a read extension whose read-pair check failed in a later round lost
    the products of the rounds before it; they are kept, with a note.
  - FASTQ diagnostics gave a primer on a circle a distance to the contig end
    (`-8 bp`): it says the circle's length, at the hit's positions on it.
  - A Tadpole self-loop is trimmed of the 2 or k - 1 bases Tadpole repeats
    only; other matches of its ends are chance (a product across its origin
    came out short by them). A sequence marked circular is one at any length
    (under 100 bp it was searched as linear).
  - The Linux ZIP is dated in UTC (two time zones gave two archives).
- Circular sequences: a product across the origin of a plasmid, a
  mitochondrial genome or a complete chromosome was in two pieces at the
  sequence's ends, and not reported. A FASTA record whose header says
  `circular=true` or `[topology=circular]`, and a contig of the mini-assembly
  that closes on itself, are searched as circles: a site across the origin is
  found whole, and a product across it is reported, its location starting
  after it ends (`2901-100`).
- FASTQ mode: the mini-assembly gave different contigs on runs of the same
  reads (a circle written from another point, contigs numbered otherwise, one
  in a thousand lost or joined), and the report differed: a product across a
  circle's origin was found on some runs only. It builds its contigs on one
  thread (Tadpole's `buildthreads=1`, `ways=31`), loading its k-mers on all
  of them: the same contigs as on one thread, 112 s on 9.7 million baited
  reads (305 s on one thread, 43 s with contigs that varied).
- Output safety: an output folder holding symbolic links where a run writes
  (one reused from another run, or unpacked from an archive) made the run
  write through them, overwriting or deleting the files they point to: such a
  folder is refused. A cell of `report.tsv` a spreadsheet takes for a formula
  (`=HYPERLINK(...)` in a contig description, a sample file `-ctrl.fasta`) is
  written after an apostrophe. A file name holding a control or invisible
  character (a line break, an escape sequence, a zero-width or right-to-left
  mark) is refused, and shown escaped: it wrote lines in QAlog.txt, or took
  over the terminal. Names differing only in their Unicode form are refused as
  those differing in case are. A sample name too long for its result files'
  names is left out (the run failed, or hung in FASTQ mode). A report number
  past a million (`report(99999999999).tsv`) is ignored: it failed the run.
- The window: a message holding a long path (a faulty primer file, an empty
  folder) did not wrap, and pushed Run and the buttons beside it out of the
  window, the reason cut short. A run that failed or was stopped turned off the
  View buttons of the last run that finished. An output path that is a file is
  named before the run, which failed after its first steps. A path pasted as a
  file URI (`file:///...`), in single quotes or with escaped spaces was taken
  for a relative one. The window has a minimum size, Run is its default button,
  the second progress bar counts the samples of each FASTQ step too, and its
  log, as `log.txt`, is single-spaced, as the console's, each run under a line
  with its date, input, primers and output.
- FASTQ: the second baiting started from every read of the first, and with
  permissive settings (`-m 3 --5p-truncation 6`, a short k-mer) the first
  holds reads of rRNA, mitochondria and repeats that share a k-mer with a
  primer and no site: the second took their whole families, a third of a
  15-million-pair library (17 minutes, 19 GB). It starts from the reads of the
  first that hold a primer site the rules accept (searched with blastn, which
  the primers' database, built first now, allows).
- FASTQ: at a locus of two product sizes (two alleles, a mixture of strains,
  paralogs), the reads extended from the forward primer followed one branch
  and those from the reverse primer the other, and with 2 extended reads
  needed from each side, neither product was called: the assay read as a
  negative. 2 extended reads of one primer, either one, close a product now;
  the check against the sample's read pairs still decides whether it is
  reported, and an assay takes more extension rounds until a product the pairs
  support closes (a wrong turn closed from one side does not end its search).
- FASTQ: a product through a tandem repeat ((AT)n, (CAG)n, a VNTR) was a plain
  negative: the extended reads loop in the repeat, which they cannot cross
  (their ends facing the product are looked at: a repeat beside a primer, on
  the side away from the product, is not one to cross).
  Such an assay is `EXTENSION_IN_TANDEM_REPEAT`, inconclusive, and takes no
  more extension rounds.
- Input files left out without a word: a link to a file that does not exist
  is named and its sample left out; a file named like a sequence file of a
  kind not read (`x.fas`, `x.fasta.bz2`) is named. A file named `.fasta`,
  `..fasta` or `...fasta` made the sample "", "." or "..", whose results went
  to the report folder itself or above it: left out. The run's output folder
  inside the input folder is no longer named as a subfolder of inputs not read.
- An option given twice (`-t 2 -t 3`) ran with the first value: refused. A file
  that cannot be opened says why ("permission denied"), not its path alone.
  `-e 1e-400`, `--bbtools-memory -1` and the Tadpole settings are named in
  their messages as given; `-t` above the processors is warned about. A primer
  file with `>tox A-F` is named for its ID's missing suffix, not as a
  duplicate to rename `tox_1`, which is refused too.
- A run stopped by Ctrl-C or `kill` said nothing: it says it did not end.
- FASTQ: a product longer than 1.5 to 2 kb was never found, however deep the
  sample: the read extension grew reads only through the baited reads, which
  run out about a fragment from each primer. It now baits in rounds: the
  sample's reads sharing a k-mer with the ends that grew of the extended reads
  of an assay not yet closed, each read once, then extends that assay's seeds
  again, until it closes, no end grows or no read is new, or 20 rounds; an
  assay closed in a round keeps that round's products, and a round that fails
  keeps what the rounds before it found. Products of 1.5 to 4.9 kb in 30x and 80x reads, all
  missed before, are found.
- FASTQ: one sample's reads stopped the whole run when BBDuk could not read
  them, every other sample with it: `-m 4` or more (BBDuk takes at most 3
  substitutions; baiting now uses 3), a gzipped file named `.GZ`, a read
  holding `J`, `Z`, `.`, `-` or `*` (the input check now takes the letters
  BBDuk takes), an `=` in a file's path (BBTools reads a value from it), a
  file cut short past the quick input check. The input check now names the
  first three; the others leave their sample out with a warning, as an
  assembly blastn refuses does (when every read set is refused, the run
  fails, assemblies beside them or not: the fault is then not the files'). An `=` in the output folder's path works.
- A read set of one file named as one read of a pair (`_R1`, its mate missing,
  or given alone with `-i`) ran as single-end reads without a word: warned.
- An insertion or deletion in a primer site changed `AmpliconSize` by its
  length, though the primer, not the site, is copied into the product: the
  size is both primers in full and the template between their 3' ends.
  `GenomeLocation` stays the template's span.
- One mismatch at a primer's 5th base was counted against `-m`, while two
  there (bases 1 and 5) were not, BLAST trimming those off: within
  `--5p-truncation`, a 5' mismatch or indel is a 5' unpaired base, aligned or
  not. Bases BLAST trims past the allowance are compared with the template and
  count when they differ; a site so trimmed was rejected outright.
- A primer ID whose role letter is followed by more letters (`stxQ-FAM`, a probe
  named for its dye; `toxA-Rev`) was read by its first letter: `stxQ-FAM` was a
  second forward primer, the assay lost its probe, and a product of it with
  `stxQ-R` was reported. Such an ID is refused, as is an oligo of fewer than 7
  bases, which BLAST never finds; a sequence character that is not a base is
  named.
- FASTQ diagnostics: a finding for an assay the report shows a product of one
  primer alone (or of two assays) for names it.
- A primer site within `-m 2` or `-m 3` on a long sequence (a chromosome) could
  be dropped without a word: BLAST's e-value grows with the length of the
  sequence searched, and such a site's went over the cut-off on a whole
  chromosome, where a draft of the same genome kept it (on a 48 Mb sequence
  with a 40-assay panel: none of 5,689 such sites, all of them in a draft). A
  sequence longer than 1 Mb is searched in overlapping 1 Mb pieces, its hits
  put back on it, each from the one piece that holds it whole; that costs what
  a draft does (3 times the search time on that sequence).
- The BLAST table of each sample (`detailed_report/<sample>/<sample>.tsv`) kept
  every alignment blastn wrote, 1.5 million lines (140 MB) for one bacterial
  genome and a 40-assay panel, a few thousand of them primer sites, and was
  then copied again to add its header: some 1.4 TB for 5,000 genomes. It keeps
  the hits the rules accept, filtered in each sample's search as it ends.
- The HTML report was built whole in memory: on a large run (some 1.6 million
  amplicon rows) it outgrew the largest string Java holds, after all the BLAST
  work, and the run failed. It is written as it is made, and "All amplicons"
  lists the first 50,000 rows, saying so; `report.tsv` has them all. A click on
  a grid cell whose rows are past them says so too, and the page is written
  beside its place and moved there, never left cut short.
- The BLAST searches ran one per thread, with no regard to memory: 1.7 to 3 GB
  each with a large panel, 55 to 70 GB at `-t 32`. They run within the memory
  budget the BBTools programs share, the threads left over going to each.
- FASTQ: a primer site with an indel, or with mismatches in its 5' bases that
  `--5p-truncation` lets a hit on an assembly leave unaligned, baited no read:
  BBDuk's first bait matched k-mers as long as the shortest primer, with
  substitutions only, and the assay was negative from reads (nor listed in the
  diagnostics) though positive on an assembly. The k-mers are shorter by
  `--5p-truncation`, at least 16 plus `-m` bases (one shorter than the shortest
  primer when `-m` allows indels, so a deletion can match), and up to 2 insertions or
  deletions are allowed besides `-m` substitutions (`edist`, the most BBDuk
  takes). On the Brucella read set (`-m 0`) the calls and run time are
  unchanged; on a nematode read set at `-m 3`, the reads baited (126,260
  against 125,694), the run time (230 s against 224) and the call are about the
  same. A k-mer floor of 16 alone, at `-m 3`,
  baited 68 times the reads and ran 3 times as long: each substitution allowed
  keeps one more base.
- A primer whose ID held a letter outside ASCII (`Café-F`, `stxΔ-F`) found
  nothing, and its assay was negative in every sample without a word:
  makeblastdb writes such a letter as `#` and still succeeds, and the hits then
  named a primer the run did not know, which were dropped. Such an ID is
  refused, naming the letter and an ASCII spelling; and a hit naming an oligo
  the primer file does not hold is an error, not a silent skip.
- An assay declaring `other=` without `size=` could never be positive (every
  product "other" or "unexpected"); such a primer file is refused.
- An assembly whose sequence ID held a byte that is not UTF-8 (a header saved
  as Latin-1, `Québec`) stopped the whole run when BLAST's hits were read back:
  BLAST copies the ID's bytes, and they were read strictly. They are copied as
  bytes, and read as the FASTA is.
- FASTA files are read as BLAST reads them in three more ways: comments (the
  rest of a line after `;`, a line starting with `#` or `!`) are not bases, a
  `U` pairs with `A` as `T` does, and a header with no ID (BLAST names it
  `Query_1`) is refused at the input check.
- An assembly blastn refuses although the input check passed it (an aligned
  FASTA whose first sequence line is all gaps, a file with no base) stopped the
  whole run with "BLAST failed". It is a faulty input file like the others:
  its sample is left out with a warning and in "Input not analysed", and the
  others are run. Only blastn's reader refusing the file counts (its exit codes
  1 and 3): a blastn killed or failing otherwise fails the run, as does blastn
  refusing every sample.
- Input folders are read one level deep, which no page said: a sample in a
  subfolder (one folder per sample, as some sequencers' software writes them)
  was missing without a word. A subfolder holding sequence files is named in a
  warning; an input with sequence files in subfolders only says so; the `-i`
  help, the window's tooltip and the docs say it.
- A run stopped while it wrote its reports left them (`report(n).tsv`, its HTML
  report, gel pictures, diagnostics) without a QAlog naming them, although the
  window says a stopped run writes no report; they are removed.
- Command line: a killed run (`kill`, Ctrl-C) could end with a Java stack
  trace, or with `Error: blastn failed with exit code 130` when Ctrl-C reached
  the program first; it prints `Run cancelled`.
- **Open Previous Run** read the sample names of `QAlog.txt` with their
  surrounding spaces trimmed: a sample named `Sample 1 ` (from `Sample 1
  _R1.fastq.gz`) showed as an empty lane beside the one holding its bands.
- A `.gz` input file that is not gzip stayed open after the input check said
  so, until Java's garbage collector came by; on Windows it could not be
  renamed meanwhile.
- Application: the log area kept every line of the run, and on a run of
  hundreds of FASTQ samples (some 100,000 lines of the programs' output) the
  window slowed down, its Stop button with it. It keeps the latest lines;
  `log.txt` keeps them all.
- **Open Report TSV** read the whole chosen file before checking it is a
  report: a sample's BLAST table, named like a report and gigabytes on a large
  assembly, froze the window. The first line is checked first.
- HTML report: the read-level evidence table marked every withheld product `?`,
  also those its grid cell marks `⇄` (not confirmed by read pairs); it uses the
  grid's mark.
- Messages named Java fields, not options: `--min-length 6000` alone said
  `minAmpliconLength (6000) is larger than maxAmpliconLength (5000)`, `-t 0`
  said `threads must be >= 1`; they name `--min-length`, `-l` and `-t`. The
  window asked for "a reference file" for its primer file.
- Docs: the Reports page gave "Not confirmed by read pairs" the old `?` mark;
  the probe's mismatch budget is `--probe-mismatches`, not the total budget
  (Standard PCR vs qPCR); the file an open Excel keeps a rerun from replacing is
  a sample's BLAST table, not a report, which is never replaced
  (Troubleshooting); the window's limits on threads and mismatches, and the
  lock's fallback on file systems that cannot lock, are documented.
- A product made by several variants of a degenerate primer named a variant
  whose first base does not pair, rather than one that pairs over its whole
  length, when the two had no mismatch in their alignments: BLAST leaves a
  mismatch at a primer's first bases out of the alignment, so it counted
  nowhere. The variant with fewer unpaired 5' bases is named now
  (`Forward5PrimeUnaligned` / `Reverse5PrimeUnaligned` show it), on contigs and
  from reads alike.
- Input check:
  - An assembly starting with blank lines was refused as "not a FASTA file";
    BLAST reads it, and so does the check now.
  - A FASTQ file saved with a byte order mark (by a Windows editor) was refused
    as "not a FASTQ file", although 0.15.2 said such files were read; it is,
    and BBTools reads it too.
  - Each assembly was read twice, once for its form and once for its sequence
    IDs; it is read once, and a gzipped one cut short is named as such ("the
    gzip stream ends early") at either `--input-check` depth.
- FASTQ diagnostics: a read support just under the threshold was printed
  rounded up to it ("89 of 300 informative read(s) (30%) ... needs ... 30%");
  such a share is printed to a tenth, rounded down (29.6%).
- The bases a hit's trimmed ends are compared with: each query that is in no
  searched file cost a further read through every file; it is looked up once.
- A run whose every input file is faulty ended with empty reports and exit code
  0, which a workflow manager running one job per sample, given one truncated
  file, took for success. It stops after naming the files, with `No sample of
  ... can be analysed` and exit code 1.
- Command line: a run killed (`kill`, a workflow manager stopping its job) took
  each program it stopped for a failed one, printing `Error: Tadpole failed with
  exit code 137` and going on to its next step; it is cancelled.
- Windows:
  - A sample name ending with a space or a dot (`Sample 1 _R1.fastq.gz`) stopped
    the whole run with `Trailing char < >`; such a sample, or one named after a
    device (`con.fasta`), is left out with a warning and the others are run.
  - The output folder's path length and code page were checked only after the
    input check, which reads every read of every FASTQ file; they are checked
    first. The length is worked out from the files each sample's folder gets
    (`SampleFiles`), not from a copy of the longest name.
  - FASTQ input from an installation whose path has an accented letter and a
    `#` or `%` failed inside BBTools; the run stops at once saying why.
- `scripts/release-windows.ps1` under Windows PowerShell 5.1 (which
  `release-windows.bat` started) ran `./mvnw`, the Unix script, and could then
  package a jar an earlier build left; Maven's exit code was not checked. It
  needs PowerShell 7 (`pwsh`, which the `.bat` now starts when installed) and
  stops when Maven fails.
- Application:
  - An input folder that cannot be listed (another user's, without
    permission) made **Run** do nothing, without a message; it says so.
  - Dropping both files of a read pair on the input field kept the first,
    which was then run alone as single-end reads; a field takes one file or
    folder, and a drop of several is refused.
- HTML report: "Seen in too few reads" and "Not confirmed by read pairs" had the
  same mark (`?`) and look; the second is `⇄`, with a dashed border. A grid
  cell without a product (those two, "Primers at contig ends", "Not checkable
  from reads") gave its outcome in a hover text only; a screen reader reads it.
- Gel: a sample named between quotes (`"isolate 7".fasta`) was split into two
  lanes, one empty: `report.tsv` read back without its quotes. Such a cell is
  written as a spreadsheet quotes it, and reads back as it was.
- Gel: a sample whose name held a control character made a saved SVG no
  program opens; such characters are replaced in the SVG.
- Windows test harness: the two cases killing a run passed as "skipped" when no
  program was seen to be killed, so they could stop testing without anyone
  knowing; they fail then. New cases: sample names Windows cannot give a
  folder, and an input whose every file is faulty.

### Changed

- Code, round 13 (no change in what a run does): the run's own FASTQ files
  are read by one reader (`FastqRecords`), which recognises gzip by its first
  bytes and closes the file when its gzip header cannot be read (the bait
  anchors' reader left it open); files written beside their place and moved
  over it, and work files deleted quietly, go through one helper
  (`OutputFiles`; the HTML report is now moved atomically too); a BBTools
  command names its own program in the log; positions on a circle are put
  there by one function; unused methods removed. The read extension's rounds
  are a class of their own (`ExtensionRounds`, a method a step); the HTML
  report takes one `Input` and builds its grid apart (`ReportGrid`, tested
  without HTML); the FASTQ diagnostics' log and QAlog lines come from one
  table of statuses. A test of the HTML report's listing cap takes under a
  second (16 s), and the FASTQ steps are tested with stand-in programs. The
  documented quick build
  (`-DexcludedGroups=end-to-end -Djacoco.haltOnFailure=false`) named a
  property surefire ignores.
- FASTQ mode is faster on large samples, with the same results: a round of the
  read extension reads the sample's files once, not twice (the candidate
  products and the grown ends baited in one pass), the check after the rounds
  takes its reads from the last round's, the mini-assembly loads its k-mers on
  every thread, the pool of extended reads is built when first needed, and
  the reads it keeps are compressed faster. Nematode S3 (1.7 million baited
  reads, 7 extension rounds): 786 s to 491 s; PCN (9.7 million): 482 s to
  259 s; Brucella: 8 s as before. Reports, diagnostics and assemblies are
  byte for byte those of before.
- License: copyright of His Majesty the King in Right of Canada, as represented
  by the Canadian Food Inspection Agency (Crown copyright); still the MIT
  License. `CITATION.cff`, `.zenodo.json` and `pom.xml` name the agency.
- The Linux ZIP lists its entries in one order, each dated by the commit.
- CI: the workflows read the repository only; the job publishing a release
  alone may write. Actions are pinned to commits. The Windows job fails when
  the tests that need BLAST+, BBTools or a display did not run. A release's
  notes start with `docs/release-notes/<version>.md` when there is one.
- Documentation: system requirements and launcher options (Installation),
  where to get help (Troubleshooting), `EXTENSION_IN_TANDEM_REPEAT` among the
  FASTQ-mode negatives.
- Documentation: the exit codes and what a stopped run says are on the
  command-line page; `--bbtools-memory` is described as the memory of the
  BLAST searches too, assemblies' included; the baiting limits, the files kept
  per FASTQ sample, the new input warnings and primer-file refusals are
  documented; the FAQ, the tutorial's `-m 2` run and the indel rule (an indel
  near a primer's 3' end still shifts the size) are corrected.
- The window checks the input as the run does, by the files' names, and says
  what the run says: it judged them by their content, in words of its own. A
  folder whose files are all faulty now starts the run, which names each file
  and why, as on the command line.
- **Open Previous Run** no longer reopens a run of a version before 0.15.1,
  whose `QAlog.txt` names neither its report nor its samples: the code that
  worked them out from the folder's dates and the logged input list is gone.
  It says so, and to open the run's `report.html` or run it again.
- CI: the Linux job fails when a test that needs BLAST+, BBTools, the example
  files (Git LFS), Chrome or a display skipped itself or did not run
  (`scripts/ci/require-tests-ran.sh`): nothing failed then, and they could be
  turned off unseen. Two tests of the parallel steps that failed now and then on
  a loaded computer wait for their items to start instead of sleeping.
- Finding the products is faster on a long sequence with many primer sites: a
  site is compared with its partner's sites within the longest product of it
  (`-l`) only, not with every site on the sequence, and the variants of a
  degenerate primer with no site are passed over. 20,000 sites per primer on a
  48 Mb chromosome took 12 s a sample; 0.3 s. The products are the same.
- CI: the ZIPs of builds that are not a release (pull requests, pushes to
  `master`) are named for the version in `pom.xml`, not for a placeholder
  0.8.0, and the smoke test checks that the program reports it.
- CI: the Windows ZIP of every build, pull requests included, goes through a
  Windows test harness (`scripts/wintest/run-windows-tests.ps1`, about 70
  cases: install and data folders with spaces, accents, symbols and letters
  outside the code page, long paths, files from Windows tools, reruns, two runs
  into one folder, a run killed from Task Manager); a release is published only
  once it passes. Its results are the build's `wintest-results` artifact.
- Tests:
  - The window's default settings are compared with the command line's own
    (`CliConfig`), not with a library default both could drift from.
  - The HTML report's printout is checked in the browser against the page's
    print style sheet, not by reading the CSS as text.
  - The lock of an output folder is tested from another process, as two runs
    take it, not only twice within one program.
  - Windows' path limit is checked against every file `SampleFiles` names.
  - Test-only overloads in the application's code are gone
    (`HtmlReport.cell`, `FastqSettingsDialog.parse`, `FastqSettings`).

## 0.15.2 (2026-11-15)

### Added

- FASTQ mode: `--bbtools-memory <GB>` (in the application, **FASTQ settings…**,
  **BBTools memory**) sets the memory the BBTools programs running at once share,
  instead of the automatic budget, which counts the memory insilicoPCR leaves free
  on the computer but not what other users' programs take on a shared one.
- Gel viewer: **Color: By size check** draws each band by what its size is for
  its assay, as the report's `SizeCheck` column says when the primer file
  declares sizes: green for the target size, amber for another known product,
  red for an unexpected size, blue when the assay declares no size, with a
  legend. The hover text and band details give the size check, and searching
  `unexpected`, `other` or `target` finds those products. It replaces the
  **Color by gene** check box with a choice of black, by gene or by size check.
  Every product is still drawn.

### Fixed

- Windows: an output folder whose path has a letter outside ASCII (`Données`,
  `Résultats`, `C:\Users\Rémi\...`) stopped every run at `makeblastdb`
  ("LMDB runtime error: mdb_env_open: The system cannot find the path
  specified"). The primer database is now a version 4 BLAST database, which has
  no LMDB index; the database files of an earlier run into the folder are
  deleted first, so that blastn cannot read its primers.
- FASTQ mode: insilicoPCR installed in a folder whose path has a letter outside
  ASCII (`C:\Users\Rémi\Downloads\insilicoPCR`) could run no FASTQ sample:
  BBTools looked for its resources at a garbled path ("Cannot find
  primes.txt.gz", then a NullPointerException). BBTools is then started through
  a small launcher that gives it its jar's path as it is.
- A primer file saved by Notepad or another Windows editor as UTF-8 with a byte
  order mark was refused for "a sequence before its first header line". The mark
  is now skipped in every FASTA and FASTQ file insilicoPCR reads itself, and an
  assembly saved so is searched from a copy without it, which blastn otherwise
  refuses ("a line that doesn't look like plausible data").
- Windows: a run ended from Task Manager, by a workflow manager or an IDE's stop
  button left its programs running: blastn, which prints nothing while it
  searches, ran on to the end of its search, writing into the output folder.
  The programs a run starts are now put in a Windows job object that ends them
  with insilicoPCR, however it ends. The launcher and the JAR's manifest enable
  the native access this needs; the launcher also enables it for JavaFX, whose
  warning ("A restricted method in java.lang.System has been called") opened the
  console window of every session of the application.
- Windows: an output folder deep enough that the files of a run passed 260
  characters failed once a program started, with "CreateProcess error=267, The
  directory name is invalid" or BLAST's "File is not accessible". It is now
  refused before any program runs, with the path, its length and how much
  shorter it must be. A FASTA file whose own path is that long, which Java reads
  but BLAST+ cannot, is searched from a copy in the sample's folder.
- A report of the last run held open in Excel stopped the next run into the
  folder with blastn's "File is not accessible"; the run now stops before
  blastn, naming the file and saying that it is open in another program.
- Windows command line: a path typed with a backslash before its closing quote
  (`-i "C:\my data\" -p ...`), which keeps the quote and the rest of the line
  in the path, was reported as unexpected arguments; a letter outside the
  computer's code page (such as `数`), which reaches Java as `?`, as "Illegal
  char <?>". Both now say what happened and what to type instead.
- Application: a path pasted with its quotes, as Windows Explorer's **Copy as
  path** gives it, cleared the field; the quotes are now dropped.
- Application on Windows: a path with a letter outside the computer's code page
  (`数据`, `Δ`) failed at makeblastdb with "exit code 2"; the run now stops
  before any program, naming the path and the letter (the output folder, an
  input file; a primer file there runs, as insilicoPCR reads it itself). The programs' output in
  the window and in `log.txt` is read in the code page they print in: a folder
  such as `Résultats` showed as `R�sultats`.
- Gel viewer: the window of a gel of one or two lanes was narrower than its
  toolbar, and every toolbar label was cut short (`Save F…`, `Zo…`). The window
  now opens at least as wide as the toolbar.
- An output folder whose path holds a space (`C:\Users\Jane Doe\run`, `/data/my
  results`) stopped every run at `makeblastdb`: BLAST+ splits database paths at
  their spaces itself. The BLAST programs now run in the output folder and are
  given the database by its name; the application's "Path MUST NOT contain
  spaces" warning is gone. There, makeblastdb still prints an error from a check
  of its own, followed by a `Note:` that the database is complete; the run goes on.
- The BLAST e-value of a run was recorded nowhere, and each record of a run
  left out some of its settings: `QAlog.txt` its mismatch, 3'/5' and length
  rules, the HTML report its e-value, threads and Tadpole settings. They now
  list the same settings, each with its command-line option, and the run's log
  lists them at its start.
- FASTQ mode: an output folder whose path holds a comma (`results, run 2`)
  stopped the run at Tadpole: BBTools reads a comma in a file name as a list of
  files. The BBTools programs now run in the sample's folder, and a file whose
  path has a comma is given by its path relative to that folder, worked out from
  the folders as they are on disk (an output folder reached through a symbolic
  link, as `/scratch` often is, works too). A comma that is left (in the name of
  a read file, or of a folder holding the reads but not the output) stops the
  run with a message naming the file to rename. A program that fails is named
  with the folder it ran in, to run it again by hand.
- Two sequences of one assembly with the same ID (assemblies joined into one
  file, each with contigs named `1`, `2`, ...) could pair a primer on one with a
  primer on the other into a product of two molecules: BLAST names a hit's
  sequence by its ID only. Such a file is left out with a warning (`two
  sequences share an ID`), as other faulty files are.
- A degenerate primer reported one product once for every pair of its variants
  that made it (up to 64 rows for one product of two primers with three
  degenerate bases each), and so did several primers of one role. A product is
  one row now, naming the variants that bind best, as products called from
  reads already were.
- With `--max-length 0` (no limit), any two primers pointing off the ends of two
  contigs were marked "primers at contig ends", megabases from them. Such a
  product is looked for up to 5000 bp, as far as the read extension reaches.
- FASTQ mode: the read-pair check of an extended product (`PairSupport`) merged
  16-base seeds that differ in their first base (A with G, C with T): only more
  alignments to check, no wrong verdict.
- Docs: how many bases after a primer tell whether a read comes from the
  product's locus (`Reports`) now says what the code does.
- A second run into an output folder replaced its `QAlog.txt`, which then named
  only the new report: the first report kept no record of its run and could no
  longer be reopened. Each report now has its own log (`QAlog(1).txt` beside
  `report(1).tsv`), and **Open Previous Run** opens the latest.
- FASTQ mode: the BBTools programs got half of insilicoPCR's own heap, rounded
  down: with Java's default heap, 2 GB on a 16 GB computer, the rest of its
  memory left unused, and less than the 4 GB the docs promised. They now get
  three quarters of the memory insilicoPCR leaves free on the computer (a
  container's limit inside one), and at least half of its heap, rounded: 9 GB
  on that computer.
- **Open Report TSV**: a report saved by Excel as "Unicode Text" (UTF-16) was
  refused as not a report, and a cell Excel put between quotes (a name with a
  quote or a comma) kept them; both read now.
- HTML report: assay/sample pairs "not checkable from reads" had no summary
  tile, unlike the other outcomes. On large runs the page carried a hover text
  on every "No product" cell, a third of its size (47 MB for 5,000 samples by 40
  assays); a cell with nothing to add has none now, and the filter boxes wait
  for typing to stop before filtering tens of thousands of rows.
- Gel viewer: on a run of several gels, the search counted bands of the gel
  shown only, and the search across gels grouped bands of one size otherwise
  than the gel drawn by gene or by size check; the count gives both (`2 matches
  on this gel, 7 on all gels`). The save dialogs and their messages could open
  behind the gel window. In the window, a coloured band's lower edge was drawn
  from black, not from its colour as in a saved picture.
- Two runs into one output folder at the same time (a workflow manager running
  a job per sample into one folder) overwrote each other's primer database and
  reports and failed at random, or searched each other's primers and reported
  nothing. A run holds its output folder; a second one stops at once with
  `Another run is using the output folder` (exit code 1).
- Command line: a run killed (`kill`, a workflow manager stopping its job, Task
  Manager) left its BBTools programs running and writing, with their memory;
  they are stopped with it. A killed BLAST search's decompressed copy of an
  assembly is removed by the next run into the folder.
- A step that runs several samples at once reported a sample's failure only
  once the samples before it in the list had finished (an hour of Tadpole);
  it stops the others at the first failure, and reports that failure.
- A report deleted from a folder made the next run take its name, a lower number
  than an earlier run's, and **Open Previous Run** opened the earlier run; a new
  report is numbered after the highest one. A run whose report was deleted is
  passed over for the one before it, not an error.
- An assembly holding characters BLAST leaves out of a sequence (alignment gaps
  `-` and `.`, digits, `*`) was read with them: the bases compared with a hit's
  trimmed ends were shifted from BLAST's positions, which could wrongly reject
  or accept the hit, and contig lengths were off. Only the nucleotide letters
  BLAST counts are read now.
- `--input-check quick` let an assembly with two sequences of one ID through;
  the check of the IDs is made at both depths.
- Two products of different sizes at a contig's start (primers of different
  lengths hanging off it) were reported as one row; each keeps its own.
- Two contigs of over a gigabase each gave "primers at contig ends" a negative
  size (an integer overflow).
- FASTQ diagnostics: when the reads carry only the probe of an assay, the detail
  said the forward primer alone was missing; it names both.
- HTML report:
  - The amplicon filter matched across two cells: with samples S1 to S15 and
    an assay 16S, a search for S11 also showed S1's 16S row ("S1" and "16S"
    read as "s116s"). It matches within a cell.
  - A printout after a filter or a click on a cell left out the rows they hid,
    without saying so; it shows every row.
  - A click on a cell just after typing in the filter was undone when the
    filter ran; the browser's Back button now returns from a cell's rows to
    them all; the sample filter ignores blanks around what is typed; "1
    amplicon".
  - A screen reader announces a grid cell as its sample, assay and outcome, the
    marks beside it, and the count of rows shown when it changes.
- Gel viewer:
  - A selected band's lane lost its highlight when the pointer passed over
    another band of the lane, and on every key typed in the search; the lane
    stays highlighted while one of its bands is selected.
  - A long legend (dozens of genes) ran off the bottom of the window; it
    scrolls.
  - On a run of several gels, the search looked through every gel twice per
    key typed; it looks once, when the typing stops.
- Command line: an input with no FASTA or FASTQ file at all (an empty folder, a
  mistyped `-i`) ended with empty reports and exit code 0, which a workflow
  manager took for success; it stops with exit code 1. Arguments the command
  line does not expect are refused (exit code 2): `-i reads/*.fastq.gz`,
  expanded by the shell, gave `-i` its first file and silently left the others
  out.
- The BLAST hit files of a run (`<sample>.tsv`, `*.blast.txt`) were readable by
  their owner only, unlike the other files; colleagues sharing the output folder
  could not open them.
- An output folder that is the input folder through a symbolic link was not
  refused, and the run analysed its own primer database as a sample.
- An e-value of `Infinity` (or `1e999`) was accepted, and the run failed at
  blastn, after the FASTQ steps. It is refused at once.
- A file or folder name with an accented letter could not be opened under a
  non-UTF-8 locale (`LANG=C`: cron jobs, batch schedulers, containers), with a
  stack trace in one case. The Linux launcher switches to UTF-8 itself, and the
  error is a message saying to.
- An error from a file the system refused (a folder that cannot be written to)
  gave the file without the reason; it says `permission denied`, or whatever
  the reason is.
- Cancelling a run waited for the work under way in a step that handles several
  samples at once (writing a sample's baited reads, for one) to finish; that work
  is stopped now.
- FASTQ mode: single-end reads (one FASTQ file) were given to BBDuk as
  interleaved pairs. A file with an odd number of reads stopped the run
  (`Incomplete interleaved FASTQ pair`), and with an even number each baited
  read brought its unrelated neighbour into the mini-assembly. They are read as
  single reads now.
- Every run on Linux made the bundled BLAST+ executable (`chmod +x`), and
  stopped when that failed: a user who does not own a shared installation
  (`/opt/insilicoPCR`) could not run it. It is now done only when needed, and a
  failure is a warning.
- Primer file: a record without a sequence was left out, so a probe written
  without one turned its qPCR assay into a PCR assay, reported on its primers
  alone; and of two records with one ID, only the last was searched. Both now
  stop the run with a message, as does a primer too degenerate to search (more
  than 65,536 sequences).
- Primer file: a primer named like a sequence of a degenerate primer (`X-F_1`
  beside a degenerate `X-F`, whose sequences are named `X-F_0`, `X-F_1`, ...)
  replaced that sequence without a word, and a file without a `>` line left the
  run with no primer. Both stop the run with a message now.
- Application: a primer file not named like a FASTA file (`primers.txt`) was
  refused, although the command line reads it, and a gzipped one
  (`primers.fasta.gz`) was accepted, then could not be read. Both read now, in
  the application as on the command line.
- The output folder may no longer be the input folder: the primer database the
  run writes there was analysed as a sample.
- Application, gel viewer:
  - **Save PNG** and **Save PDF** saved a cropped or shrunken picture when the gel
    was zoomed; they save the whole gel at its own size.
  - A save that failed (a folder that cannot be written to, a full disk) said
    nothing; it is a message, and a save that works says where it went.
  - The last lane's slanted name was cut at the right edge of saved pictures,
    and names longer than about 85 characters at the bottom.
  - Ctrl+A in the search box selected every band instead of the text.
  - Ctrl+A (select the bands that match the search) left bands selected
    before, which did not match it, highlighted and counted as selected.
  - Searching across gels counted samples by name and lanes without a band,
    unlike the search on the gel shown: they match the same way now.
  - Bands of products longer than 25 kb (`--max-length 0`) were drawn under the
    gel's top border; they sit just below the wells.
- `--gel` image: a gene legend of more than about 33 assays was cut off, and
  beyond 10 assays genes shared colours (and legend entries); every gene has a
  colour of its own and the picture is tall enough for the legend.
- Application, gel viewer: **Save PNG** and **Save PDF** saved what the window
  showed, with the selection outlines and the fading of bands a search does not
  match, while **Save SVG** did not; none had the gene legend of a gel coloured by
  gene. The three now save the gel as `--gel` draws it, legend included, and so
  does `--gel` itself (one drawing of the bands, where the window and the picture
  differed in band strength and in how bands of one size from two assays are
  drawn).
- `--gel` drew every sample on one picture, too large for a run of a few hundred
  samples; it writes a picture per 100 samples (`..._page_001.png`), as the gel
  viewer pages them.
- `--gel` on a run without a product warned that a graphical environment was
  required; it draws the gel with empty lanes, as the gel viewer does. An image
  that cannot be written (a full disk) now says so, instead of blaming the
  graphical environment.
- **Open Report TSV** read a BLAST TSV of `detailed_report` as a report and drew
  a gel of meaningless 0 bp bands; it now says the file is not a report. A
  report saved by Excel as "Text (Tab delimited)" with an accented letter did
  not open; it does.
- A tab in a sample's file name split its lane in two on the gel, and shifted
  the columns of the FASTQ diagnostics TSV.
- Application: a failure during a run stopped from the window was shown as
  "Run cancelled" without its stack trace, even when it was a fault of the
  program; only the stop itself is shown so now.
- Windows: the launcher failed in a folder whose name holds a parenthesis (a
  second download, `... (1)`, or `Program Files (x86)`). The release check now
  runs the launchers users run, into a folder with a space in its path, and
  checks that the program reports the version of its ZIP.
- Application: a run of more than 100 samples opened another gel viewer, without
  band selection, the band menu or selection by dragging, which drew its
  bands with other spacing and strength, so the same report looked different
  at 100 and at 101 samples. There is one viewer now: it shows 100 samples a
  gel, with **Previous gel** / **Next gel** (Page Up / Page Down; on a gel of one
  page they scroll it) for more, and every gel has all the tools; a search that finds nothing on the gel shown
  turns to the first gel with a match.
- The warning that trimmed primer or probe hits lay on sequences missing from the
  searched file (their trimmed bases then go uncompared) went to the console
  only, so the application's window and `log.txt` never showed it, and was
  given for assemblies only; it is now a `Warning:` line of the run for
  assemblies, baited reads and extended reads alike.
- The rows of a degenerate primer's or probe's variants were listed in
  `report.tsv` and the HTML report in an order that could change from one run
  of the same data to the next (also in 0.15.0 and 0.15.1); they now follow the
  primer file.
- A read pair whose mate suffixes differ in case (`s_r1.fastq.gz`,
  `s_R2.fastq.gz`) was left out as two files with the same sample name: read 2
  sorted first. A sample's files are now in name order whatever the case.
- Application: closing the window while a run wrote its reports left a
  `QAlog.txt` naming that stopped run as the folder's last finished one; it now
  writes none, so the folder's log still names the last finished run (reports
  the stopped run had written may remain, unnamed). `QAlog.txt` is written
  whole or not at all: a write that stops partway leaves the previous log.
  Closing the window during the input check is a cancelled run, not a failure
  with a stack trace on the console.
- **Open Previous Run** on a folder whose `QAlog.txt` was written before
  0.15.1 took the newest report in the folder, which could be one a later,
  unfinished run had left; it now takes the newest report no newer than the
  log, or the newest report when none is (a folder copied without its dates).
- Application: closing the window while the read extension ran on the last
  FASTQ sample did not stop the run: the stopped program read as a failed
  one, the read extension went on to the next step, and the stopped run
  wrote its reports and `QAlog.txt`. A stopped program now stops the run, and
  the run checks after each step that it was not stopped, so a stopped run
  writes no report; its `log.txt` always ends with `Run cancelled`.
- Application: after confirming that the window should close during a run,
  the window waited for the run to stop (20 seconds at most) without
  repainting; it now closes at once, and the program ends once the run has
  stopped.
- A build without the HTML report's style or script failed every later run
  with a Java error, not an `Error:` line; it fails each run's HTML report
  with that line.

### Changed

- Gel viewer: the gel is laid out for a fixed size, the one the main window
  opens at, not for the size the main window has when the viewer is opened: a
  maximised main window no longer gives a larger gel, and a page change no
  longer resizes it.
- Docs: two known gaps are described on the Limitations page, to be revisited:
  products of one primer alone (at an inverted repeat) or of two assays'
  primers are not called, and in FASTQ mode a primer site with an indel or 5'
  mismatches may bait no read; neither is named in the output.
- Tests: the HTML report's script is tested in a real browser (headless Chrome,
  where one is installed, as on the CI's Linux machines).
- Tests: the Windows release job runs the tests before building its ZIP; until
  now they ran on Linux only.
- Tests: CI runs the tests under a virtual display, so those that draw the gel
  run there too; the application's form-to-run step (`RunForm`) is tested
  without the window; a test keeps each package importing only from the
  layers below it; and the read-level search's shortcuts that left out the
  check of which locus a read comes from are test fixtures now
  (`TestEvidence`), so the code a run uses always checks it.
- Code: what a sample shows for an assay (target size, other product, seen in
  too few reads, not checkable from reads, ...) is decided in
  `pcr.AssayVerdict`, tested apart from the HTML report, which only draws it.
- Code: assemblies are read without building lines (`util.FastaScanner`, which
  the trimmed-end check already used), also to load contig descriptions and
  lengths, which read a contig written on one line as one string; the ID and
  description of a FASTA header are read by one rule everywhere.
- Code: the columns of the BLAST TSV are one list (`pcr.BlastField`) for the
  `-outfmt` given to blastn, the header and the parser, which read them by
  position; blastn is run from one command line (`BlastTsv.blastn`) for
  contigs and reads; and the files named after a report (its HTML page, its
  FASTQ diagnostics, its gel image) take their name from one rule
  (`ConsolidatedReport.sibling`).
- Code: a report row says what its call was made on (`ReportRow.Source`: the
  assembly, reads with their support, or extended reads with their seeds) as
  data, and the HTML report shows the rows the run made instead of reading
  `report.tsv` back and parsing that from the Contig Description text. The
  row's fields are grouped (where the amplicon lies, how each primer binds,
  the probe, the source).
- Code: one reader of a BLAST TSV into a sample (`pcr.BlastHits`) for contigs,
  baited reads and extended reads, which each had their own copy; the FASTA a
  sample is searched in (`Sample.searchedFasta`) and the hits of a set of
  oligos (`Sample.hitsOf`) are each worked out in one place.
- Code: a sample's products are worked out once and reused by the report, the
  FASTQ steps and the diagnostics, instead of four times for a FASTQ sample.
  `Open Previous Run` finds a pre-0.15.1 run's reports by the rule that names
  them (`ConsolidatedReport.isReportFile`); two drawing helpers nothing used
  are gone.
- Code: the output folder's layout is written in two places
  (`PipelineDirectories`, and `SampleFiles` for the files of a sample), which
  the steps that write a file and those that read it both ask; the BLAST
  report reader is given where a sample's report is.
- Code: the command line sets only the options it is given, so its defaults
  are those of `PipelineConfig.builder` and `AmpliconOptions.builder`, which
  sets the amplicon rules by name; its help reads them from the same constants.
- Code: what counts as positive, how the kinds of verdict group and which
  products decide one are on `pcr.AssayVerdict.Kind`, and which FASTQ
  statuses are called or withheld on `FastqDiagnostics.Status`; the HTML report
  counts by these, with no rule of its own. A test keeps the FASTQ diagnostics
  and the report rows agreeing on which assays were called from reads.
- Code: a sample's accepted hits are a value of their own (`model.Hits`); the
  read searches give their reads' hits as one, instead of a stand-in sample
  whose "contigs" were reads, and a sample's name is fixed when it is made.
  The mismatch count is written once (`BlastResult.primerMismatches`,
  `alignedMismatches`), the run's rows are made once (`Products.ofRun`) and
  `ConsolidatedReport` only writes them.
- Code (FASTQ mode): one reader of FASTQ records (`util.FastqRecords`), one
  owner of the baited reads written as FASTA (`BaitedReads`); every external
  program is started through the run's monitor, so tests stand in for a
  failing one (the read extension's out-of-memory note is tested).
- Code: a primer's role is passed as `PrimerId.Role`, not a letter; the DNA
  complement, the "same product" size rule (`ProductSizes`) and the list of
  sequence-file extensions are each written once; unused code is gone
  (`BlastResult` getters and its sample name, two `HtmlReport.render`
  overloads, test-only overloads and constants).
- Code: where a primer's full length lies on its sequence is written once
  (`BlastResult.fivePrimeTerminus`, `fullStart`, `fullEnd`, `toQueryEnd`), for
  the product's ends, the reads that hold a product and the products across
  contig ends; the rules that comparing BLAST's trimmed bases cannot relax are
  one method, which decides both when to compare and whether a hit passes. The
  FASTQ diagnostics decide each status from the products the read extension
  adds or withholds, not from whether their description is empty. A sample's
  hits are reached one way (`Sample.hits()`), and the products worked out from
  them are kept under typed keys.
- Code: a FASTQ sample's mini-assembly has one path, its `SampleFiles`, which
  the steps ask through the run (`PipelineContext.searchedFasta`), instead of a
  path the read step set on the sample for three later steps to read. The read
  search and the read extension take the run's folders, as the other steps do.
  The settings dialogs take their limits and rules (Tadpole minimums, length
  order, a share from 0 to 1) from the setting classes, which keep checking them.
  The release scripts name a ZIP built without a version after the project's.

## 0.15.1 (2026-11-14)

### Fixed

- Command line: a run that failed on a fault of the program itself could be
  reported as a wrong command line (exit code 2 and the usage text) instead of
  a failed run (exit code 1 and the stack trace a bug report needs). Only the
  command line is now checked as such.
- FASTQ mode: a file of the read extension that could not be read or written
  stopped the whole run; like a failed program there, it now leaves the
  sample's assays as the read-level search left them, with a `Warning:` line,
  and the run goes on.

- The gel viewer saved a PNG of the gel in the run's output folder each time it
  opened: it could not open a run in a folder it cannot write to (someone
  else's run, with **Open Previous Run** or **Open Report TSV**), and it
  replaced the `--gel` picture of the same name with one drawn from other
  lanes. It now writes only when asked (**Save PNG...**). The name it offers is
  the one `--gel` writes, also for `report(1).tsv` (`synthetic_gel_report(1).png`;
  the viewer offered `synthetic_gel_report_1_.png`).

- Application: **View Gel Image** and **View HTML Report** showed the newest
  report in the output folder, which another run into the same folder (the
  command line, a second window) could have written; they now show the report
  the window's own run wrote. The gel has a lane for every sample of the run,
  with or without a band, as `--gel` draws it; it had lanes for the samples
  with a band only.
- Application: `log.txt` was written when the window closed, for the last run
  only, so an earlier run of the same window into another folder got none. What
  the window showed of a run is now added to `log.txt` at the end of that run,
  also when it fails or is stopped.
- Closing the application during a run: the run was left to the Java runtime to
  end, possibly in the middle of writing a report, and its worker threads could
  keep the program running after the window had gone. The window now stops the
  run and its programs and waits for it (20 seconds at most) before closing.
  It no longer writes a `QAlog.txt` of its own for a stopped run: the folder
  keeps the log of the last run that finished there.
- `QAlog.txt` names the report the run wrote (`Consolidated report:`) and the
  samples it analysed (`Sample analysed:`), and its input list holds the files
  of those samples instead of everything in the input folder when the log was
  written. **Open Previous Run** reads them back, so it shows that run's
  report, without lanes for files added to the input folder later. Logs
  written before 0.15.1 are read as before.

- An assembly named `<name>_R1.fasta`, `<name>_R2.fasta` or `<name>_assembly.fasta`,
  or with an upper-case extension (`ISO2.FASTA`), was searched but reported
  with no product, whatever it held: its BLAST results were filed under a name
  worked out from the file name with other rules than the sample's, and then
  left out as the results of no sample, with a warning on the terminal only.
  The results are now filed and read under the sample's own name. An assembly
  keeps a `_R1`/`_R2` ending in its sample name (`strain_R1`), as it already
  kept `_1`/`_2`: read pairs are FASTQ files only. Found on renamed copies of
  the five-isolate example genomes, three of which lost all their products
  (also with 0.15.0).
- The input check leaves out, with a warning, files that share a sample name
  without being a read pair (`x.fasta` and `x.fastq`, which were searched as
  one sample, or `x.fasta` and `x.fna`), and sample names that differ only in
  case (`iso2.fasta`, `ISO2.fna`), whose results would share a folder on
  Windows and macOS.

- FASTQ input: a sample whose Tadpole ran out of its share of memory, when
  several samples ran at once, stopped the run with `Tadpole failed with exit
  code 1` instead of being run again alone. Tadpole's k-mer table is sized
  from its heap, and when it is full BBTools stops the program itself, after
  printing `This program ran out of memory.`, without the Java runtime running
  out of memory; only the runtime's exit code 3 was recognised. That line is
  now recognised too: such a sample is set aside and run again alone, and a
  sample that runs out alone gets the `ran out of memory` message and its
  advice. Found on 4 Globodera read sets sharing 48 GB (12 GB each): one
  stopped with 5.8 of its 12 GB in use.

- An assay missing its forward or its reverse primer was left out of every
  report without a word, so it looked negative in every sample. The run now
  stops when it reads the primer file and names the missing primers (`Every
  assay needs a forward (-F) and a reverse (-R) primer, but toxA-R is missing
  ...`). The application checks the same before a run.
- FASTQ mode: the read a call from reads names in the report's Contig column
  (`read_<n>`) could change from one run of the same data to the next, as
  BBDuk and BBMerge wrote the baited reads in a different order each time
  with several threads. They now keep the order they read them in
  (`ordered=t`), so the same data gives the same report.

- A file that could not be read or written at the end of a run (the report
  folder on a full disk, the BLAST reports, the diagnostics, the gel image)
  ended the run with a Java stack trace, as if insilicoPCR itself had failed.
  It is now an `Error:` line naming the file.

- `report.tsv`: a tab or line break in a contig's description (a FASTA header
  holding one) shifted the columns after it; it is written as a space.
- Opening a report TSV in the application: a file saved by a spreadsheet with a
  byte order mark, or without the header line, drew no gel or a wrong one; both
  read now.
- A primer file with an incomplete assay was only rejected after the whole
  input check, which reads every read of every FASTQ file: the primer file is
  now read first.

### Changed

- Code: the window's run task (`PcrPipelineTask`) and the `--gel` image writer
  (`GelImageWriter`) moved out of `pipeline`, so JavaFX is only in `gel` and
  `insilicopcr` (a test keeps it so); methods and overloads nothing used are
  gone. A tool missing from the installation (BLAST+, BBTools, the Java
  runtime) is reported as its message instead of a stack trace.
- Code (FASTQ mode): whether a product called from reads or from extended reads
  is one the sample already shows is decided by one rule
  (`ReadLevelCaller.sameProduct`), where the two callers each had their own;
  the report rows of read-level calls are made next to the read-level caller
  instead of in the diagnostics step, and what a sample already shows is
  worked out once per sample for the read extension, instead of twice.
- The synthetic gel is drawn by one piece of code (`gel.GelScene`) for the
  viewer, the paged viewer of runs of more than 100 samples, the `--gel` image
  and the SVG files, which each drew their own: the paged viewer and the SVG
  files now show bands, the ladder and the gel's texture as the viewer and the
  image do.
- Code: the columns of `report.tsv` are one list, `report.ReportColumn`, from
  which the report's header and rows are written and by whose names it is read
  back; they were written in `ReportRow`, named in `ConsolidatedReport` and read
  in `ReportTsv`, matched by hand.
- Code: the defaults of a run and the checks of its settings are in one place,
  `PipelineConfig.builder`, which the command line and the application both
  start from (the command line kept a copy of every setting, and the
  application its own e-value default).
- The application's dialogs (errors, the exit confirmation) are JavaFX
  dialogs owned by its window, instead of Swing ones.
- The portable releases no longer ship five libraries that nothing used
  (ControlsFX, FormsFX, Ikonli, BootstrapFX, JavaFX FXML): 1.7 MB less.
- FASTQ mode: when the `-t` threads do not divide evenly between the samples
  baited and assembled at once, the ones left over now go to some of those
  samples, one each, instead of sitting idle (`-t 16` with 3 samples: 5 or 6
  threads each, 16 in all, where it was 5 each).
- Code: `InSilicoPcrPipeline.run` now calls every step of a run in order;
  the read-level search and the read extension, which ran inside the report
  step, are steps of their own, and `ReportGenerator` only writes the reports.
  Every step is a class with a static entry point, and three wrapper classes
  are gone. The HTML report and the gel read `report.tsv` with one reader
  (`ReportTsv`) into `ReportRow`s, instead of each with its own.
- Code: the files a run writes and reads back (`report.tsv`, the HTML
  report, the FASTQ diagnostics) are in a `report` package, apart from the
  analysis in `pcr`; finding a sample's products moves from
  `ConsolidatedReport` to `pcr.Products`, which the TSV writer and the
  calls from reads both use. `Sample`'s leftover accessors that handed out
  its own collections (`getFiles`, `getBlastResults`, `getContigDict`) and
  its duplicate methods are gone.
- Code: the primers of a run travel as one `PrimerPanel` (sequences, assays,
  which have a probe, declared sizes), built once, instead of as a map of
  sequences that each step grouped by assay again, with the declared sizes
  passed beside it. `HtmlReport.write` has one form instead of four.
- Code: the primer naming rule (`<assay>-F/-R/-P`) is read in one place
  (`PrimerId`) instead of seven.
- Code: products pass between the steps of a run as `ReportRow` records,
  turned into report columns only when `report.tsv` is written, instead of as
  lists of strings read back by column number. The HTML report's style and
  script are resource files instead of Java strings, and a sample's file type
  is an enum. `report.tsv` and the HTML report are unchanged.
- Code: packages no longer depend on each other in a cycle. `Sample` and
  `BlastResult` moved to a new `model` package, the gel code to `gel`, and
  `AppPaths` to `pipeline`; the `commandpcr` wrapper is gone (the dispatcher
  runs the pipeline). The version is written once, in `pom.xml`, and read at
  run time (`util.Version`), instead of being copied into `Dispatcher.java`.

## 0.15.0 (2026-11-14)

### Added

- Assembly (FASTA) input: an assay with no product whose primers point off the
  ends of two contigs, or off both ends of one, is now warned about when
  joining them would give a product within `--max-length`. A product is called
  on one contig only, so one that spans a break in the assembly, or the start
  of a circular plasmid or chromosome, used to be a silent negative. The
  warning gives the hits and the smallest product (`Warning:` in the log and in
  `QAlog.txt`), and the HTML report marks the cell `◇ Primers at contig ends`
  and lists them in their own section. On 48 SKESA assemblies of Brucella with
  a 4-assay qPCR panel it fired once.

### Changed

- CI: the GitHub Actions used by the build and release workflows are updated
  to their Node 24 versions (checkout v7, setup-java v6, upload-artifact v7,
  download-artifact v8, codecov v7, action-gh-release v3), before GitHub
  removes Node 20.

### Documentation

- New Limitations page, with a figure: insilicoPCR applies sequence rules only
  (no melting temperature, dimers, hairpins, efficiency or multiplex
  competition), and the cases where the report can say less than a real PCR
  would (a fragmented assembly; in FASTQ mode, a long repeat in the product,
  few reads carrying the primers, too few read pairs to confirm, a product in
  few of the reads), each with what the report says and what to do. The README,
  Amplicon Calling and the FAQ say so too.

## 0.14.0 (2026-11-13)

### Changed

- The application now runs the same pipeline as the command line, instead of a
  copy of it. Results are unchanged (the five-isolate example gives the same
  report from both). What the application does differently:
  - FASTQ samples are baited, merged and assembled several at a time, as on the
    command line, instead of one after the other;
  - the primer BLAST database (`primer_tmp.fasta*`) stays in the output folder,
    as on the command line, instead of a `.tmp` folder deleted after the run.
- FASTQ mode: the samples baited, merged and assembled at the same time now
  share the threads and the memory. Each BBTools process used to get all of
  `-t` and half of the heap, so 40 samples on 64 threads started 40 processes
  of 64 threads at once, each allowed half the heap. Now as many samples run
  at once as each can have 4 GB of that half, at most one per thread, and each
  gets its share of the threads and of the half (up to 64 GB). Each step is
  split anew, so BBMerge, on the paired samples only, gets what they leave. A
  single sample still gets everything. The log says how it was split.
- FASTQ mode: a sample whose BBTools program runs out of its share of memory
  is set aside with a warning and run again at the end, alone, with all the
  threads and memory, from the step that ran out. If it runs out alone too,
  the run stops with `<program> ran out of memory on sample <name>` and says
  to raise `-Xmx` (or, at the 64 GB cap, that more does not help), instead of
  `failed with exit code 1`. When the read extension runs out of memory, its
  warning says so. BBTools programs now run with `-XX:+ExitOnOutOfMemoryError`,
  so running out of memory in any of their threads stops them (exit code 3)
  rather than possibly leaving them running on without that thread's work.
- A failed BLAST+ or BBTools command is reported as
  `<program> failed with exit code <n>: <command line>`, from the command line
  and from the application alike.

### Tests

- Whole runs of the five-isolate example (assemblies, reads, read extension,
  faulty input files, a cancelled run) are now part of the unit tests, with the
  BLAST+ and BBTools of the checkout.
- The synthetic gel's layout, colours, text, paging and SVG/PDF/PNG writing
  are now plain classes with unit tests, and the three gel pictures (the
  viewer, the paged viewer and the `--gel` image) no longer keep copies of the
  same code. Every picture is byte-for-byte what it was.
- Line coverage went from 48% to 70% (72% where a display lets the gel be
  drawn), and the build fails if it drops below the floors set in `pom.xml`.

## 0.13.0 (2026-11-13)

### Added

- FASTQ mode: products longer than a read or merged pair are now found
  (**read extension**). Until now such a product could only come from the
  mini-assembly, which breaks inside high-copy, variable regions such as rDNA,
  and the assay stayed negative (`NOT_IN_READS`, "not checkable from reads" in
  the HTML report). For an assay that neither the mini-assembly nor a read
  reports although reads carry both of its primers, up to 150 reads per primer
  are now extended through all the baited reads with Tadpole (`mode=extend`,
  `k=31`), always along the better-supported branch, by up to the maximum
  amplicon length each way. The extended reads are searched like contigs, with
  the same hit filters, amplicon rules and probe requirement. A product must
  be held by at least 2 reads extended from the forward primer and at least 2
  extended from the reverse primer (sizes within 10 bp are one product), and
  is then checked against the sample's read pairs: where two places share a
  repeat, the extension takes the same wrong turn from both sides, but no read
  pair spans a junction the sample does not have. Every window of the product
  (the largest of 100, 150, ... bases that the depth still fills) must lie
  inside read pairs, and a product through a repeat longer than that window,
  where a real product and a wrong turn look the same, is withheld. On a
  benchmark of simulated reads with repeat traps the unchecked extension
  reported 1 to 4 false products per run; checked, none, at the price of the
  real products through repeats longer than about 300 bp. On the *Globodera*
  runs behind 0.11.0 this reports the universal 28S control (1074 bp, 2 x 300 bp
  reads) in the five *Globodera* reference samples, held by 70% to 97% of the
  extended reads of each side (over 90% in three of them), and nothing in the
  samples and assays where a primer is missing. Every row that 0.12.1 reports
  for these samples is reported unchanged.
  - Rows are marked `FASTQ read-extension call` in `Contig Description`, with
    the number of extended reads holding the product per side and the window
    the read pairs verified. `Contig` is the extended read, kept in
    `detailed_report/<sample>/<sample>_extendedReads.fasta`.
    **An extended read is the best-supported path through a locus that can
    exist in many slightly different copies; it is not an assembled
    consensus.** Its size is the result; do not use its sequence as the
    sample's sequence.
  - `report_fastq_diagnostics.tsv` has four new statuses:
    `CALLED_BY_EXTENSION`; `NOT_CLOSED_BY_EXTENSION` (both primers in the
    reads, but neither a read nor the extended reads hold a complete
    amplicon); `EXTENSION_NOT_SUPPORTED_BY_PAIRS` and
    `EXTENSION_THROUGH_UNRESOLVED_REPEAT` (extended reads hold a product that
    the read pairs do not confirm; not reported, and warned about). The
    counts, the weakest window or the repeat are in `ReadDetail`.
    `NOT_IN_READS` remains for runs without the extension.
  - The HTML report shows such a product as called from reads, and no longer
    marks a long declared target "not checkable from reads" once the reads
    were extended: it is found, it is "not confirmed by read pairs", or it is
    a negative with the reason.
  - `--read-extension <unreported|target|off>` (GUI: **FASTQ settings…**)
    chooses the assays. `unreported`, the default: assays that nothing
    reports in the sample. `target`: those, and assays that declare `size=`
    and show no product of that size yet, whatever else they show; a product
    the sample already shows is not reported twice. `off`: none. The value is
    recorded in `QAlog.txt` and in the HTML run details. The extension adds
    from a few seconds to a few minutes per sample that has such an assay,
    and nothing otherwise.
- Input check: every input file is checked before the run, and a sample with
  a faulty file is left out with a warning while the others are run. Until
  now an empty file was skipped without a word (the sample was simply absent
  from the report), a pair with one empty file was run as single-end reads,
  and a damaged file stopped the whole run inside BBDuk.
  - Faults found in FASTQ files: empty (also an empty gzip stream, what a
    library without reads looks like); not gzip, or a gzip stream damaged or
    cut short; a file that ends inside a read; a read that is not four lines
    of the expected kind (no `@` header, no `+` line, a quality line of
    another length, a character that is not a base or a quality score, a blank
    line between reads); FASTA under a `.fastq` name; and two files of a pair
    with different numbers of reads. Each is reported with the file, the read
    and the line.
  - Faults found in assemblies: empty, header lines only, not starting with
    `>`, and a gzip stream cut short.
  - Reported as `Warning:` lines (terminal, or the output area of the
    application), in `QAlog.txt` (`Input not analysed`, with one
    `Sample not analysed: <name>` line per sample), and at the top of the HTML
    report (a section **Input not analysed** and a summary tile). Such a
    sample is in no table of the report and has no lane in the synthetic gel:
    nothing was run on it, so it is neither positive nor negative. The exit
    code stays 0.
  - Every read is read, which costs one more pass over each FASTQ file, about
    as long as decompressing it (files are checked in parallel).
    `--input-check quick` reads the first read of each file only. The
    application always checks every read, and no longer refuses to start
    because one file of the input folder is faulty.
- `docs/examples/five-isolates`: the small synthetic data set pictured on the
  Reports page (five genomes, two assays with declared sizes) and its report.
- CI runs each portable ZIP it builds, on Linux and on Windows, on that
  example (`scripts/ci/smoke-test.sh`): two genomes gzipped, the report
  compared with the expected one, and a folder with faulty files checked to
  give its warnings and the result of its one good sample. It also runs FASTQ mode on simulated reads of
  one genome (`docs/examples/five-isolates/reads`, written by `make-reads.py`),
  so baiting, merging and the mini-assembly are run on Windows before a
  release.

### Changed

- **FASTQ-mode results can gain rows versus 0.12.1**: products of assays that
  0.12.1 left at `NOT_IN_READS`. Rows that 0.12.1 reports are unchanged, and a
  product in too few reads to be reported (`WEAK_READ_SUPPORT`) stays
  unreported: the extension does not overrule the read-level rules.
- Application: a failed run is reported in the output area as `Run failed` and
  an `Error:` line (with `Cause:` lines when they add something), like the
  command line, when the failure is one the user can act on: an external tool
  that failed, a file or folder that cannot be read or written, a mistake in
  the primer file. It showed a Java stack trace for every failure. A failure
  that points at the program keeps its stack trace, and the terminal the
  application was started from gets the stack trace in every case.


### Fixed

- FASTQ mode, degenerate probes: a product called from reads (or from extended
  reads) is reported on one representative read, and when two variants of a
  degenerate probe both hit that read within `--probe-mismatches`, the variant
  shown was arbitrary: `ProbeMismatches` could read `1` although another
  variant matched exactly, and the choice could change from run to run. The
  representative is now the row with the fewest primer mismatches, then the
  fewest probe mismatches, so the best-matching variant is shown. Which
  products are reported does not change, only the `Probe`, `ProbeLocation`,
  `ProbeSize` and `ProbeMismatches` of such a row, and with them the read it is
  shown on. Between variants of a degenerate primer that bind a read alike, the
  one shown is now always the same.
- A sequence file, not gzipped, with a byte that is not UTF-8 in a header (an
  accented letter written in Latin-1, say): when the byte was near the start of
  the file the sample was skipped without a word, and when it was further on
  the run stopped with `Could not parse contigs` (`Input length = 1`). Such a
  byte is now read as a replacement character, as it already was in a gzipped
  file, and the sample is analysed.
- Memory on very large contigs. Since 0.12.0 the contig a hit lies on is read
  to compare the hit's trimmed ends with it, and it was built as text and then
  copied: about three bytes per base for a moment. A single contig of 1 Gb
  needed more than a 2 GB Java heap (the default on a machine with 8 GB) and
  the run ended with `OutOfMemoryError`; 0.11.0 ran it. The contig is now held
  at one byte per base and read without building its lines, so a contig written
  on one line costs no more than a wrapped one. Results are unchanged.

## 0.12.1 (2026-11-13)

### Fixed

- Gzipped assemblies (`.fasta.gz`, `.fna.gz`, `.ffn.gz`, `.fsa.gz`, `.fa.gz`)
  were accepted as input and then given to `blastn` as they were. `blastn`
  does not read gzip, so the run stopped with `BLAST query error`, on the
  command line. The application failed as well, with `Unable to read sequence
  file`: it also read the compressed file as text when listing its contigs. A
  gzipped assembly is now decompressed to a temporary file in the sample's
  `detailed_report` folder for the time of the search, and its contigs are read
  through gzip. Results are the same as for the plain file.
- Application: a `blastn` search that failed went unnoticed. The run carried
  on to the end and the sample was shown without any product, as if it had been
  searched and found negative. The run now stops with `Run failed` and the
  message `BLAST failed with exit code ... for query ...`, as a failing BBTools
  step already did. The command line always stopped on a failed search.
- Command line: a failing external tool (BLAST+, BBTools) ended the run with a
  Java stack trace. It now ends with the tool's own message followed by an
  `Error:` line naming the stage and a `Cause:` line with the full command line
  and exit code, like the input mistakes since 0.12.0. The exit code stays 1.

### Changed

- The `-m` help text and the tooltip of the mismatch field say "3' bases that
  do not pair with the template count" where they said "unaligned 3' bases
  count", which described the counting before 0.12.0.

## 0.12.0 (2026-11-12)

### Added

- The report says how much of each primer is bound. `report.tsv` gains two
  columns, `Forward5PrimeUnaligned` and `Reverse5PrimeUnaligned`: the bases at
  the 5' end of each primer that do not pair with the template (of the bases
  BLAST left out of its alignment, the ones that differ from the template, so a
  single SNP at the fourth base counts 1, not 4). The bases BLAST left out are
  allowed up to `--5p-truncation` and were not shown anywhere: the mismatch
  columns do not count them, so a 17-base primer held by its last 9 bases
  (`--5p-truncation 8`) read as a perfect match, `0` mismatches. The columns
  come after the probe columns; `SizeCheck` stays last. Read columns by name.
- HTML report: the amplicon table has a `5′ unpaired F/R` column, with the
  paired length of each primer as a tooltip (`forward primer 9 of 17 bases`).
  A product whose primer binds only partly carries a `◐` mark there, and a
  grid cell carries it when every product that decides its outcome is bound
  that way, so a "target size" resting on primers that may not anneal is
  visible at a glance. Nothing is hidden or reclassified by it.

### Fixed

- Probes: a single mismatch near either end of a probe was miscounted. BLAST
  (`blastn-short`, match +1, mismatch -3) trims a mismatch followed by three or
  fewer matching bases off the end of its local alignment. A mismatch at the
  first or last two probe bases was therefore left out of the alignment and the
  hit reported `0` probe mismatches; one at the third or fourth base from
  either end left 3-4 bases unaligned, more than the 2 a probe may have, so the
  hit was rejected whatever `--probe-mismatches` allowed (no amplicon at all
  for a qPCR assay with its probe, with one mismatch). The bases BLAST trimmed
  are now read from the sample sequence (contig, assembly or read) and
  compared, and the ones that differ count as probe mismatches; `ProbeLocation`
  and `ProbeMismatches` describe the whole probe. Only bases beyond the end of
  the sequence stay unaligned (at most 2, as before).
- Primers: one mismatch near the 3' end was counted once per base BLAST
  trimmed, not once. A mismatch at distance 1-3 from the 3' terminus is cut
  off with the 1-3 matching bases after it, and every trimmed base counted as a
  mismatch, in the `-m` budget and in the 3' penalty alike: one mismatch two
  bases from the 3' end weighed 3 mismatches and a penalty of 7-10 instead of 1
  and 2-3, so `-m 3 --3p-penalty 2` rejected a primer it should accept. The
  trimmed 3' bases are now compared with the sample sequence and only those
  that do not pair count; a 3' base beyond the end of a contig or read still
  counts as a mismatch. With `--3p-penalty 0` (the default) a mismatch inside
  the 3' window still rejects the primer, as before. Runs with `-m 2` or more
  can gain amplicons all the same: two mismatches close together just outside
  the window (5 to 7 bases from the 3' terminus) make BLAST trim past them and
  the matching bases after them, every trimmed base counted, and the primer
  was rejected; they now count as the two mismatches they are. The 5' rule is
  unchanged: `--5p-truncation` still counts the bases BLAST left out, paired
  or not.
- The sequences that trimmed hit ends are compared with are read alongside the
  BLAST report, one contig or read at a time (BLAST reports the hits of each
  query together, in file order), not loaded up front, so a primer that hits a
  large assembly millions of times does not load the assembly into memory.
- Command line: a mistake in the input is reported as its message instead of a
  Java stack trace. A primer file that declares two different sizes for one
  assay, a size that cannot be read, a primer ID without `-F`/`-R`/`-P` or a
  sequence with characters that are not bases now ends the run with one
  `Error:` line (and a `Cause:` line when the underlying error says more),
  exit code 1 as before. A failure inside the program keeps its stack trace.

## 0.11.0 (2026-11-10)

Four FASTQ-mode problems found on a 16-assay, 46-oligo *Globodera* panel run over
2 x 300 bp reads with permissive settings (`-m 1 --5p-truncation 8`). Replayed on
the 48 *Brucella* read sets behind #7 (default settings), no call changes.

### Fixed

- FASTQ mode: the read-level search could take hours after BLAST had finished.
  For every amplicon found on a read, the report code copied the table of all
  baited reads, and it compared every forward hit of the sample with every
  reverse hit. Hits are now looked up per read (or contig). On a sample with
  940,000 baited reads and 27 million BLAST hits this step went from 2 h 05 min
  to 19 s, with identical output. Assembly input with very many contigs gains
  from the same change.
- FASTQ mode: reads carrying a primer somewhere else in the genome no longer
  count against a read-level call. The share of informative reads was taken over
  every read holding one of the assay's primers, wherever it matched; a primer
  that also lands at many unrelated places (hundreds, under permissive settings)
  drowned a real product: a *G. pallida*-specific assay had 16 supporting reads
  out of 617 "informative" ones (3%) in a *G. pallida* reference sample. A read
  is now informative only when the bases following the primer resemble those of
  a read holding the product (up to 30 bases, at most 20% different), so the
  reads of a related organism at the same locus still count. The same assay is
  now at 16 of 63 (25%) and 13 of 42 (31%) in two reference samples; what is
  left is real variation at the reverse primer and probe sites, and is reported
  as such. The diagnostics give the reads set aside
  (`N more read(s) carry a primer elsewhere in the genome`).
- FASTQ mode: an assay with amplicons of several sizes in the reads was called
  as one, on pooled support, with the size of whichever read matched best. The
  smallest size also set which reads were long enough to count, so a product
  was diluted by reads too short to hold it (a 266 bp product at 22% because of
  three reads holding a 119 bp one; it is now called at 86%). Each product
  (sizes within 10 bp of each other) is now called on its own support and gets
  its own row.
- FASTQ mode: a product called from reads is added even when the mini-assembly
  reports the same assay at another size; before, any assembly row for the
  assay, including one where both primers land elsewhere, hid it. The
  diagnostics list it with `Assembly` = `OTHER_PRODUCT_ONLY`.
- Amplicon size on a contig that starts inside a primer was too small by the
  primer bases lying before the contig (a 72 bp product on a 61 bp contig was
  reported as 66 bp). The size now counts both primers in full, as it already
  did at the other contig end, and `--min-length`/`--max-length` apply to that
  size. `GenomeLocation` is unchanged. Affects FASTA input too, for contigs
  ending inside a primer site.
- A primer FASTA header with text after the ID (`>assay-F forward primer`)
  made the assay silently negative: the whole line was used as the primer ID,
  which no BLAST hit matched. The ID now ends at the first blank and the rest
  is a description. The GUI reads the primer file with the same code as the
  command line.

### Added

- HTML report: every run writes `consolidated_report/report.html` next to the
  TSV, one self-contained file (no network needed, light and dark themes,
  printable). A sample-by-assay grid shows which samples are positive for
  which assay, with the product size in each cell and samples without a
  product included; then a summary per assay with the names of the positive
  samples, every amplicon of the TSV with a filter, the read-level evidence
  for FASTQ input, and the run settings. When the primer file declares
  product sizes, only a product of the target size counts as positive; a
  product of another size is marked as such and never hidden. For FASTQ
  input, a negative for an assay whose declared product is longer than the
  reads could hold is marked "not checkable from reads" instead of negative.
  Command line and GUI; in the GUI, **View HTML Report** opens the page of
  the last run in the web browser.
- Primer file: an assay can declare the product sizes it is known to give, on
  the header of any of its primers: `>assay-F size=434 other=575,960-980`
  (`size=` the product it is designed for, `other=` other known products; a
  single size matches give or take 10 bp, a range exactly). The report then
  ends with a `SizeCheck` column: `target`, `other`, `unexpected`, or empty for
  an assay that declares nothing. **It labels rows and removes none**: every
  product is reported whatever its size, as before. The column is absent when
  no assay declares a size, and the ranges used are recorded in `QAlog.txt`.
  Command line and GUI.

### Changed

- `report_fastq_diagnostics.tsv`: `ReadDetail` lists each product seen in reads,
  strongest first (`…; also complete amplicon in 3 of 3924 informative read(s)
  (0%), size(s) 119 bp, not reported`). The first product keeps the 0.10
  wording.
- **FASTQ-mode results can change versus 0.10.1**: products that the old
  counting left at `WEAK_READ_SUPPORT` can now be called, including products of
  unexpected size where both primers of a probe-less assay land elsewhere under
  permissive settings. Check `AmpliconSize`.
- Docs: Reports explains which reads are informative, how several products of
  one assay are handled, and the size limit of read-level calls (an amplicon
  must fit in a read or merged pair).

## 0.10.1 (2026-11-07)

### Fixed

- FASTQ mode: a single-end sample rerun into an output folder that held an
  earlier paired run of the same sample name could be reported positive from
  the earlier run's merged reads. The reads searched are now chosen from the
  sample's input files, not from what is on disk.
- FASTQ mode: read-level support is counted per DNA fragment, so the two
  unmerged reads of one pair can no longer meet the 2-read minimum alone. On
  ERR2938678 (#7) BA's support becomes 17 of 25 informative reads (68%,
  was 17 of 28); calls on the #7 read sets are unchanged.
- FASTQ mode: the diagnostics' reads-per-primer counts no longer count a read
  twice when it matches two expansions of a degenerate primer.
- GUI: **Open Previous Run** read the FASTQ-mode lines of `QAlog.txt` as input
  files (fake gel lanes; on Windows the run would not open). Both QA log
  writers now end the input list with a blank line, and the reader stops
  there or at the first `FASTQ mode` line of logs written by 0.10.0.
- GUI: `QAlog.txt` is rewritten on every run, like on the command line,
  instead of collecting every later run's FASTQ lines under the first run's
  header.
- GUI: the read-level BLAST search logs to the window and is stopped when the
  window is closed during a run, like the other external tools; a process
  that starts while the window is closing is killed too, so it can no longer
  keep the application alive.
- GUI: a path typed or pasted into the input, primer or output field is
  used (a leading `~` is the home folder; relative paths are made absolute);
  before, only a chosen or dropped path was, even after the text was edited,
  and the output field did not accept typing at all.
- GUI: closing the window writes `QAlog.txt` and `log.txt` to the folder of
  the last run started, and **View Gel Image** opens that run's report,
  rather than whatever the output field holds by then. Closing without
  having run anything no longer writes logs.
- GUI: **Open Previous Run** showed extra empty gel lanes: one per read file
  for paired FASTQ input (e.g. `S_1` and `S_2` next to `S`), and one per
  non-sequence file or subfolder entry of a folder input. It now keeps only
  sequence files, as the pipeline does, and pairs mates using the run's own
  file list, so the lanes stay right after the inputs are moved.
- GUI: **Run** is disabled while a run is in progress, so two runs can no
  longer write to the same output folder at once.

### Added

- FASTQ mode: `--read-min-fraction <0-1>` sets the share of informative reads
  that must hold a complete amplicon for a read-level call (default 0.3, as
  in 0.10.0). The value used is recorded in `QAlog.txt`.
- GUI: **Amplicon settings…** holds probe mismatches, the 3'-end window and
  penalty, the 5'-truncation allowance and the min/max amplicon length (max
  moved off the main window, which also fixes its label overlapping the
  field); **FASTQ settings…** holds the Tadpole settings and the read-level
  call threshold. A ` *` marks a button whose settings differ from the
  defaults. Mismatches above 3, running on every core and the `--gel` PNG
  export remain command-line only.
- GUI: the "Input is a directory" radio button is gone. Input type was
  already detected automatically; **Select ▾** now offers **File…** or
  **Folder…**. The primer and output rows moved up to make room.

### Changed

- FASTQ mode: the read-level BLAST search splits the thread budget between
  samples instead of using one thread per sample.
- Docs: the e-value help, README, GUI tooltip and a new "BLAST e-value"
  section of Amplicon Calling explain why the 1e5 default is deliberate.

## 0.10.0 (2026-11-06)

### FASTQ mode: targets the mini-assembly misses are called from reads (#7)

An assay could be reported negative in FASTQ mode although its oligos were in
the baited reads, because the Tadpole mini-assembly omitted the target region
or broke inside the amplicon. Nothing in the reports told this apart from
"target absent". On the two read sets in #7 (SRR642185, ERR2938678), FASTQ
mode now reports the same assays as a SKESA assembly of the same reads.

- The first-pass baited reads are searched directly: pairs are merged with
  BBMerge, and each read or merged pair goes through the same hit filters and
  amplicon/probe rules as a contig, counting only reads that hold the whole
  product. An assay the assembly missed is reported from reads when at least 2
  reads, and at least 30% of the reads that could have shown it, hold a
  complete amplicon. Such rows are marked `FASTQ read-level call` in
  `report.tsv`, with their support.
- Every assay the assembly missed whose oligos are in the reads is listed in
  `consolidated_report/report_fastq_diagnostics.tsv`: `CALLED_FROM_READS`,
  `WEAK_READ_SUPPORT` (amplicon in too few reads: contamination or index
  hopping? not reported, warned about), `NOT_IN_READS` (with the longest
  amplicon the reads could have held) or `PARTIAL_BAIT`, plus why the assembly
  missed it (`NOT_ASSEMBLED`, `SPLIT_ACROSS_CONTIGS` with each primer's contig
  and distance to the contig end, `NO_VALID_PAIR`). Summarized in `QAlog.txt`
  and on the console/GUI log; per-oligo read counts are exact.
- The bundled BBTools now includes `networks/bbmerge.bbnet.gz`: BBMerge 40.04
  loads it at startup and crashed without it (the 40.04 update synced only
  `config/` and `resources/`). The release layout checks require it.
- Tadpole defaults are now `mincountseed=2 mincontig=60` (Tadpole's own are
  3 and 500; a contig over a short amplicon is often under 500 bp), and
  `--tadpole-k`, `--tadpole-min-seed`, `--tadpole-min-cov` and
  `--tadpole-min-contig` expose the settings on the command line. The
  settings used are recorded in `QAlog.txt`. **FASTQ-mode results can change
  versus 0.9.0**: more of the baited region is now assembled.
- The docs now state that a FASTQ-mode negative is weaker evidence than an
  assembly-mode negative.

### GUI FASTQ mode now baits and assembles exactly like the command line

The GUI ran its own copy of the BBDuk/Tadpole commands, which had drifted
from the command-line pipeline:

- The first baiting pass pointed at `<output>/primer_tmp.fasta`, a file only
  the command-line pipeline writes; the GUI writes its primers to
  `<output>/.tmp/primer_tmp.fasta`. GUI FASTQ runs therefore failed in BBDuk,
  or silently baited with a previous command-line run's primers when one had
  used the same output folder. The GUI now baits with the primers of the run.
- The second baiting pass still used `-m` as `hdist` (the 0.9.0 out-of-memory
  fix only reached the command line); it now runs with `hdist=0`.
- Children were started with a fixed `-Xmx7g` instead of the heap-scaled
  value the command line uses, and without `overwrite=t`.

Both pipelines now build these commands from one shared class
(`BbtoolsCommands`), so they cannot diverge again.

## 0.9.0 (2026-11-03)

### Bundled BBTools updated to 40.04 (fixes silent truncation of bcl-convert FASTQs)

BBTools 39.94's multithreaded reader stopped silently at a gzip member
boundary partway into multi-member (concatenated) `.fastq.gz` files — the
default output of Illumina bcl-convert/DRAGEN — whenever BBDuk ran with more
than one thread. FASTQ-mode runs failed with the misleading
`truncated or corrupt input` / `There appear to be different numbers of reads
in the paired input files` errors on intact inputs (#5). The bundled BBTools
is now 40.04, where upstream fixed the threaded reader; multi-member FASTQs
are read completely with no repacking needed.

### FASTQ mode: second baiting pass no longer applies the mismatch budget as hdist

The read-recruitment (second BBDuk) pass used `-m` as `hdist` while loading
every first-pass matching read as a k-mer reference. The mutant k-mer
expansion (~3,200x per k-mer at `hdist=2`, ~26,000x at 3) made the table
exceed any configurable child heap on large samples, aborting the run with
an `OutOfMemoryError`. Recruiting reads that overlap already-matched reads
only needs exact k-mers, so this pass now runs with `hdist=0`; memory use is
bounded and `-m` still applies to primer baiting and amplicon calling.

## 0.8.0

> Note: this release was developed as "0.7.0" but a v0.7.0 tag and GitHub
> release (2026-07-09) already existed from earlier work, so it ships as
> 0.8.0. All "0.8.0" behavior notes below refer to this release.

### Mixed PCR + qPCR runs

Standard PCR assays and qPCR/probe assays can now share one primer FASTA
file and one run. The probe requirement is decided per assay from the
primer file: an assay that defines a `-P` probe is reported only when the
probe hits inside the amplicon (a defined-but-missing probe keeps the assay
negative), while probe-less assays are reported on their primer pair alone.
When any assay defines a probe, the report carries the probe columns, left
empty on probe-less rows. Previously, a single `-P` primer switched the
whole report to qPCR mode and silently dropped all probe-less assays.

### Amplicon calling is now realistic (breaking behavior change)

Previous versions paired **any** forward/reverse BLAST hits found on the same
contig, regardless of distance or orientation, which reported "phantom"
amplicons (same-strand pairs, divergent pairs, products megabases long) that
would never form in a real reaction. Version 0.8.0 reports a pair only when:

- the primers sit on **opposite strands in convergent orientation** (3' ends
  facing each other) on the same contig;
- the product length is within **`--min-length`/`--max-length`**
  (new options; default maximum 5000 bp, `-l 0` disables the cap);
- each primer passes the **mismatch budget** (`-m`): BLAST mismatches + indels
  + 3' bases BLAST left unaligned (terminal mismatches are trimmed by local
  alignment and used to slip through unnoticed);
- each primer passes a **weighted 3'-end check** over the last `--3p-window`
  bases (default 5): mismatches score 3 on the terminal base, 2 at positions
  -1/-2, 1 beyond; +1 when a G/C pair is broken within the last 3 bases;
  +1 for indels. The sum must not exceed `--3p-penalty` (default 0 = perfect
  3' end). Hydrolysis probes (-P) are exempt from 3' rules.

### Report format changes

- Replaced the `ForwardEndMismatch`/`ReverseEndMismatch` columns (alignment
  length minus primer length) with `Forward3PrimeMismatches`/
  `Reverse3PrimeMismatches` (imperfections within the 3' window) and a new
  `Strand` column.
- `ForwardMismatches`/`ReverseMismatches` now count mismatches + indels +
  unaligned 3' bases, matching the `-m` budget.
- Samples are written in stable alphabetical order.

### New CLI options and GUI field

- `-l, --max-length <bp>` (default 5000, 0 = unlimited), `--min-length <bp>`
- `--3p-window <n>` (default 5), `--3p-penalty <score>` (default 0)
- GUI gains a "Max amplicon (bp)" field.

### Tutorial, gel export, and read-pair fixes

- New wiki tutorial using downloaded public data: mixed conventional +
  TaqMan assays (hly, *Listeria monocytogenes*) against the EGD-e
  reference assembly and real Illumina reads, with *L. innocua* assembly
  and reads as negative controls.
- New `-g/--gel` CLI option renders the synthetic gel PNG without the GUI;
  lanes are kept for samples with no amplicons, so negative controls show
  as empty lanes like on a real gel. The exported image is cropped to its
  content and, like the interactive viewer, colors bands by gene and
  includes a gene legend (the palette is now shared between both).
- ENA/SRA-style `_1`/`_2` paired FASTQ files are now grouped into one
  paired-end sample (previously only `_R1`/`_R2` were recognized, so each
  mate was treated as its own single-end sample). The bare-digit form is
  only applied to FASTQ, never FASTA.
- The 5'-end truncation allowance is now configurable (`--5p-truncation`)
  and defaults to 5 (was a fixed 2): BLAST trims the whole 5' tail at a
  single 5'-proximal SNP, which used to cause false-negative primer hits
  for strain variants that real PCR amplifies without trouble.

### Tests, coverage, and community files

- Test suite grown from 0 to 105 unit tests with edge cases across the
  analysis core, gel data model (lane ordering, size rounding, palette),
  sample/file utilities (gzip detection, pair grouping heuristics),
  BLAST report scanning, CLI option parsing and validation, and input
  validation. Headless (non-GUI) line coverage is 45%; the amplicon
  core classes sit at 86-100%.
- Added CONTRIBUTING.md, CODE_OF_CONDUCT.md (Contributor Covenant 2.1),
  and SECURITY.md (private vulnerability reporting via GitHub).

### Second review pass and probe model

- Hydrolysis probes get their own mismatch budget (`--probe-mismatches`,
  default: same as `-m`): probes are longer and bind hotter than primers,
  so screens can legitimately allow them one extra mismatch. Probe
  coverage is now a fixed rule (at most 2 unaligned terminal bases) and
  no longer silently follows the primer `--5p-truncation` setting.
- Bare `_1`/`_2` FASTQ pairing now requires the mate file to exist and
  backs off when a `_3` sibling suggests sequential sample numbering, so
  distinct single-end samples are never merged into a fake pair.
- An all-negative run raises "No amplicons were found" again in the GUI
  gel viewer instead of rendering a blank gel; in the exported PNG,
  same-size bands from different assays are drawn as separate offset
  bands so no gene is hidden; the band intensity model is shared between
  the viewer and the export; `--gel` failure handling no longer swallows
  JVM errors and reports a truthful message if export is attempted twice
  in one process.

### Review-pass fixes

- Amplicon coordinates now include primer bases BLAST left unaligned at the
  5' end, so `GenomeLocation`/`AmpliconSize` always reflect the full primer
  footprint (previously up to 2 bp short per primer).
- Primer IDs are validated when the primer file is loaded: an ID that does
  not follow `<assay>-F/-R/-P` fails fast with a clear message instead of
  either aborting after the BLAST stage or being silently unreportable.
- The GUI validates the E-value (and max amplicon length) before switching
  into the running state, so a typo can no longer freeze the window, and the
  Mismatches selector gained a tooltip explaining the 0.8.0 semantics.
- BLAST reports with no matching sample in the run now print a warning
  instead of being silently ignored; CI fails if the coverage report is
  missing.

### Internals and quality

- The GUI and CLI now share one analysis core (`ca.canada.inspection.pcr`):
  identical hit filtering, amplicon calling, and report writing in both modes.
- First unit test suite (JUnit 5; BLAST hit filtering, 3'-penalty scoring on
  both strands, amplicon orientation/size rules, report writer, degenerate
  primer expansion) with JaCoCo coverage uploaded to Codecov from CI.
- Added `CITATION.cff` and `.zenodo.json`; tagged releases are archived on
  Zenodo with a DOI.
- Removed dead code (unused `Find.java`, legacy duplicated BLAST parser and
  report writer in `Methods`), replaced the in-memory TSV header insertion
  with the streaming version, and rewrote degenerate-primer expansion to a
  single shared implementation.
- README/wiki: corrected the workflow diagram (assemblies BLAST directly;
  BBDuk/Tadpole only process reads; amplicon calling happens after BLAST),
  new banner, new "Amplicon Calling" wiki page, documented report columns.
