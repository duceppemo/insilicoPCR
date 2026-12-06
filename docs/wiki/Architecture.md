# Architecture

insilicoPCR uses a shared pipeline behind both the graphical interface and command-line interface.

![insilicoPCR architecture](https://raw.githubusercontent.com/duceppemo/insilicoPCR/master/docs/assets/architecture.svg)

One dispatcher starts the desktop GUI when it is given no arguments and the command line otherwise. Both run the same pipeline stages, which search the samples for the primers and, for reads, call the bundled BBTools, pass the primer sites found to the shared analysis core, and write the reports from the amplicons it calls. The tools come from the portable runtime of the release ZIP or, without one (the ZIP without a runtime, Bioconda), from `PATH`.

## Entry points

| Area | Entry point |
|---|---|
| Dispatcher | `ca.canada.inspection.dispatchpcr.Dispatcher` |
| GUI | `ca.canada.inspection.insilicopcr.MainRun` |
| CLI | `ca.canada.inspection.dispatchpcr.CliConfig` (options to a `PipelineConfig`) |
| Pipeline | `ca.canada.inspection.pipeline.InSilicoPcrPipeline` |
| Analysis core | `ca.canada.inspection.pcr` |

The dispatcher starts the GUI when no command-line arguments are provided. When CLI arguments are present, `CliConfig` reads them into a `PipelineConfig`, and the dispatcher runs the pipeline with it (exit code 0 done, 1 failed, 2 wrong command line, 3 done with samples left out). The defaults of a run and the checks of its settings are in one place, `PipelineConfig.builder` (with `AmpliconOptions.builder` for the amplicon rules), which the command line, the application and the tests all start from; the command line sets only the options it is given, and its help reads the defaults from the same constants. `RunSettings` describes a run's settings once, each with its command-line option, for the run's messages, `log.txt` and the HTML report's **Run details** (a `report.RunDetails`).

## Packages

Each package depends only on those below it in this table, so there are no cycles:

| Package | Holds | Uses |
|---|---|---|
| `dispatchpcr` | The entry point and the command-line options | everything below |
| `insilicopcr` (and `insilicopcr.ui`) | The application window and its dialogs | `pipeline`, `gel`, `pcr`, `util` |
| `pipeline` | The run: its steps, the external programs, the runtime layout (`AppPaths`); no JavaFX (`PackageRulesTest`) | `gel`, `report`, `pcr`, `model`, `util` |
| `gel` | The synthetic gel: its geometry, the viewers, the image files | `report` (to read `report.tsv`), `pcr` |
| `report` | The files a run writes and reads back: `report.tsv` (its columns in `ReportColumn`, written by `ConsolidatedReport`, read by `ReportTsv`), `samples.tsv`, `no_product.tsv`, the HTML report, the FASTQ diagnostics, and `results.json` (`ResultsFile`: the same tables, `Table`, typed, and the calls of the grid) | `pcr`, `model`, `util` |
| `pcr` | The analysis core: primer IDs, hit filtering, amplicon calling, read-level calls; no report file | `finder`, `model`, `util`, `thermo` |
| `finder` | The program's own search for primer sites, without BLAST (the search of a run since 3.0, [below](#the-site-finder-cacanadainspectionfinder)): words of each oligo looked up along a sequence, and the oligo aligned from end to end where one points | `util` |
| `util` | Input checks, sequence file helpers, the version, JSON as a run writes and reads it (`Json`), a file's size, date and checksum (`FileStamp`) (`Version`, filled in from `pom.xml` at build time) | `model` |
| `model` | `Sample` (its name, files and type, and its `Hits`), `Hits` (accepted primer hits on a set of sequences, with their descriptions, each site's Tm, and the best rejected site of each oligo, a `NearMiss`) and `Site` (an oligo on a sequence, aligned from end to end: what the search finds, the rules judge and the reports describe) | nothing |
| `thermo` | Melting temperatures (since 2.0): Primer3's `thal` (`Thal`, the thermodynamic alignment behind `ntthal`) ported to Java, and the same calculation for two sequences an alignment has already placed on each other (`Thal.placed`, what a site's Tm is); what tells, without a Tm, that a placed oligo cannot melt at a temperature (`MeltingBound`, which decides the places the finder proposes); with Primer3's nearest-neighbour parameters (`ThalParameters`, read from the resources under `thermo/primer3_config`). Under GPL-3.0-or-later, like the Primer3 code it is ported from (GPL-2.0-or-later) | nothing |

The GUI runs the same pipeline: `insilicopcr.PcrPipelineTask` runs `InSilicoPcrPipeline` on a background thread and gives it a `RunMonitor` that sends messages, program output and progress to the window; cancelling the task (**Stop**, or the window closing) kills the external programs. The run itself keeps what it says (`RunLog`, in `InSilicoPcrPipeline`) and writes `log.txt` however it ends, as on the command line. The command line gives it the console (`Dispatcher.consoleMonitor()`: `RunMonitor.CONSOLE` with its external programs tracked, and stopped when the program is). A finished run returns a `RunResult` (its report, HTML report and samples), which the window's buttons use; `log.txt` names the same report and samples, which `PreviousRun` reads back to reopen the run. Every external program (BBTools; BLAST+ too up to 2.x) is started by one class, `pipeline.ExternalProgram`.

## Pipeline stages (`ca.canada.inspection.pipeline`)

`InSilicoPcrPipeline.run` goes through the steps of `RunMonitor.Step` in order, reporting each one to the monitor. Every step is called from there, so the method reads as the run; each step is a class with a static entry point:

| Step | Classes | What happens |
|---|---|---|
| Dependencies | `RuntimeDependencies` | Find the bundled tools, or those on `PATH` |
| Primers | `PrimerService` | Read the primer FASTA (every assay needs `-F` and `-R`), write `work/primers.fasta` (each sequence a degenerate primer stands for); first, so that a mistake there is found before the input is read |
| Input check | `util.InputCheck` | Find the samples and check their files |
| Reads | `FastqProcessor`, `BbtoolsCommands`, `ChildJavaMemory` | FASTQ samples: two rounds of BBDuk baiting, Tadpole mini-assembly, BBMerge of baited pairs. Each BBTools command runs in the folder of the file it writes and names its files relative to it (`BbtoolsCommands.Command`): BBTools reads a comma in a file argument as a list of files |
| Site search | `SiteSearchRunner`, `SiteSearch`, `SitesFile`, `util.FastaSummary` | each sample's FASTA read once for its sequences' descriptions, lengths and circles; every sample searched for the primers, several samples at a time within the memory budget, by the program's own finder ([below](#the-site-finder-cacanadainspectionfinder)), each sequence whole; each table filtered to the accepted sites as they are attached to their sample, in one pass |
| Read search, read extension | `ReadLevelStage`, `ReadExtensionStage`, `BaitedReads` | FASTQ samples: amplicons called on the baited reads; reads extended for products longer than a read. `BaitedReads` owns the baited reads written as FASTA (written by the read search, read back by both); FASTQ files are read by `util.FastqRecords`, multi-line FASTA by `util.FastaScanner` |
| Reports | `ReportGenerator`, `FastqDiagnosticsStage`, `QaLogWriter` | Writes `report.tsv` and the other tables, the FASTQ diagnostics, the HTML report, the `--gel` image, `results.json`, the manifest `run.json` (`Manifest`) and, last, the record in `log.txt`; returns the `RunResult`; runs no program |

The output folder's layout is written in three places only. `RunFiles` holds the names of the files at the top of a run's folder (`results.json`, `run.json`, `report.tsv`, `samples.tsv`, `no_product.tsv`, `fastq_diagnostics.tsv`, `report.html`, `gel.png`, `log.txt`). Each table of a run is made once, as a `report.Table`, from which its TSV file and its list of `results.json` are both written (`ResultsFile` types the values; `util.Json` writes and reads JSON, with no library); the calls of `results.json` are the cells of the HTML report's grid (`ReportGrid`). `pipeline.Manifest` writes `run.json`. `PipelineDirectories` holds the folder itself, `sites/`, `work/` and the primer database, and decides whether a folder may be used: it refuses one that holds another run (`claim`), replaces that run's files when `--force` is given (`replaceEarlierRun`), and removes the working files when the run ends (`removeWork`, only from a `work/` the run marked as its own). `SampleFiles` holds the files of one sample, every one named after the sample, not its input file: its table of sites in `sites/<sample>.tsv`, and its working files in `work/<sample>/` (the baited reads, the mini-assembly, the read search and extension files). `RunLog` wraps the run's monitor and keeps every message for `log.txt`, which `QaLogWriter` starts with the record of a finished run. The steps that write a file and those that read it both ask `SampleFiles` for it; the FASTA a sample is searched in (its own, or the mini-assembly of its reads) is `PipelineContext.searchedFasta`.

Every external program is started through the run's monitor (`RunMonitor.runProgram`, which runs it with `ExternalProgram`), so a test can stand in for a program that fails or runs out of memory without running it. Samples are processed several at a time by `ParallelStageRunner`, on daemon threads, which stops starting new samples once one has failed, or once the run is cancelled. For the BBTools steps, `ChildJavaMemory.share` splits the threads and the memory between the samples running at once: three quarters of the memory insilicoPCR leaves free on the computer, and at least half of its heap, in all; at least 4 GB (when the budget has it) and at most 64 GB per program. A BBTools program that runs out of memory stops in one of two ways: with exit code 3, from `-XX:+ExitOnOutOfMemoryError`, when the Java runtime runs out of heap; or with exit code 1 after printing `This program ran out of memory.`, when one of its k-mer tables, sized from the heap, is full (Tadpole on a large sample, with heap to spare). `ExternalProgram` reads the programs' error output, passing it on, to recognise that line (`ProgramFailedException.saidOutOfMemory`). `FastqProcessor` sets such a sample aside and, after the others, runs it again alone with everything, from the step that ran out. The user-facing behaviour is on [Threads and memory in FASTQ mode](Command-line-Interface#threads-and-memory-in-fastq-mode).

## Shared analysis core (`ca.canada.inspection.pcr`)

The pipeline delegates the scientific decisions to one JavaFX-free package:

| Class | Responsibility |
|---|---|
| `PrimerId` | The primer naming rule (`<assay>-F`, `-R`, `-P`): reads an ID into its assay and role, and groups a run's primers by assay |
| `PrimerPanel` | The primers of a run, read once by `PrimerService`: each oligo's sequence (a degenerate one as it is written, and the sequences it stands for, which are what is searched: `expanded`, `searched`), the assays they form, which have a probe, and the product sizes the file declares; passed to every step that needs the primers |
| `AmpliconOptions` | Immutable knobs: the Tm rule (`TmGate`), 3' window/penalty, the flag line (`--3p-flag-penalty`, since 3.1) and the assays that declare `3p=strict` (`StrictThreePrime`), product size limits |
| `TmGate` | The Tm rule (`--anneal-temp`, `--tm-margin`, the reaction): a site's Tm on the template under it, by `thermo.Thal`, against the annealing temperature (the run's, or the assay's `ta=`, `AnnealTemps`) less the margin; each oligo's Tm on a perfect match for the log |
| `NoProduct` | Why an assay made no product in a sample: the oligo without an accepted site, its best site and the rule it fails, or sites that pair into no product; written as `no_product.tsv` |
| `SiteRules` | The rules a site is accepted by: a primer's weighted 3' penalty, then the site's Tm by `TmGate` (probes are exempt from the 3' rule); and the primer sites cut by a contig's end, kept apart for the split warning |
| `SiteTable` | The table of sites a search writes and a sample's folder keeps, the one class that knows its columns (those blastn was asked for up to 2.x): a line written, a line read back as a `Site`, and the one loop that judges a table's sites (contigs, baited reads, extended reads), as `SitesFile.keepAccepted` filters the table and takes its sites in one pass |
| `AmpliconCaller` | Pairs forward/reverse hits: same contig, opposite strands, convergent orientation, size limits |
| `Products` | Finds the products in a set of `Hits` as `ReportRow`s: hits paired into amplicons; for an assay with a probe, each product marked detected or not by whether its probe binds within; the same rules for a sample's contigs and for the reads and extended reads FASTQ mode searches, which are given as `Hits`, not as samples. `Products.ofRun` makes the run's rows, in report order, once: the report file, the HTML report and the gel show these |
| `ProductSizes` | When amplicons of different sizes are one product (10 bp apart at most): the rule the read search, the read extension and the declared sizes share |
| `ReportRow` | One product as the report lists it (amplicon, primers, mismatches, probe, each site's Tm); passed between the steps of a run, and turned into TSV columns only when the report is written |
| `ReadLevelCaller` | FASTQ mode: calls amplicons on baited reads treated as tiny contigs, one call per product size, with the support rules (≥ 2 fragments to list a product; `--read-min-fraction` of the informative ones, reads carrying a primer at the product's locus, for it to make its assay positive: under that share it is listed as a minority product, since 3.0; the same share labels the mini-assembly's products that a read or a merged pair holds whole) |
| `ReadExtensionCaller` | FASTQ mode: for assays in no contig and in no read, picks the primer-carrying reads to extend and finds products on the extended reads (at least 2 reads seeded from one primer, either one), reported when `PairSupport` confirms them |
| `PairSupport` | FASTQ mode: checks a product found on extended reads against the sample's read pairs (every window inside enough fragments; no repeat longer than the window), so that a wrong turn through a repeat is not reported |
| `FastqDiagnostics` | FASTQ mode: explains assays the mini-assembly did not report though their oligos are in the reads. Its statuses say which are called from reads and which withheld (`Status.isCalled`, `isWithheld`). Its `SPLIT_ACROSS_CONTIGS` means the primers hit the mini-assembly's contigs but never the same one, with each hit's distance to its contig end (measured as by `SplitAcrossContigs`); unlike the assemblies' "primers at contig ends", it does not require them to point off the ends |
| `ExpectedSizes` | Product sizes declared in primer FASTA headers (`size=`, `other=`); labels report rows `target` / `other` / `unexpected` and never filters |
| `StrictThreePrime` | The assays whose primer FASTA headers declare `3p=strict` (since 3.1): none of their sites is flagged by the flag line |
| `AssayVerdict` | What a sample shows for an assay (target size, other product, minority product, seen in too few reads, primers at contig ends, ...), with why; also which kinds count as positive, how they group (positive, other size, withheld, negative) and which product sizes decide each. The HTML report draws it and counts by these, with no rule of its own |
| `SplitAcrossContigs` | Assemblies: assays without a product whose primers point off the ends of two contigs (or both ends of one), with the smallest product joining them would give |

The files are written and read by `ca.canada.inspection.report`:

| Class | Responsibility |
|---|---|
| `ConsolidatedReport` | Writes the run's rows as `report.tsv` (standard and qPCR modes); it finds nothing |
| `ReportTsv` | Reads a `report.tsv` back into `ReportRow`s with their size check, by column name, for the gel (of a run, a past run or a report opened in the application), refusing a file that is not a report; UTF-8, UTF-16 or the Windows encoding, cells a spreadsheet quoted unquoted. A finished run's HTML report is made from its rows, not from the file |
| `HtmlReport` | Writes the self-contained HTML report from the run's `ReportRow`s (the verdict of each sample and assay from `pcr.AssayVerdict`): sample-by-assay grid, per-assay summary, amplicon table; its style and script are the resources `report.css` and `report.js` |
| `SamplesReport` | Writes `samples.tsv` beside the report: every sample, analysed or left out and why, with its products counted (since 1.0) |
| `NoProductReport` | Writes `no_product.tsv` beside the report from the `pcr.NoProduct` rows: each assay without a product in a sample, and why (since 2.0) |
| `FastqDiagnosticsReport` | Writes `fastq_diagnostics.tsv` from the `FastqDiagnostics` findings |

Three classes outside these packages take part in every run as well:

| Class | Responsibility |
|---|---|
| `util.InputCheck` | Finds the samples of the input and checks every file before the run; a sample with a faulty file is left out and reported, the others are run |
| `util.FastqCheck` | Reads a FASTQ file to its end and names the first fault (empty, gzip damaged or cut short, file ending inside a read, malformed read) |
| `pipeline.RunFailure` | Tells a failure the user can act on (reported as `Error:` and `Cause:` lines) from one that points at the program (reported with its stack trace) |

## The site finder (`ca.canada.inspection.finder`)

3.0 replaces BLAST with a search of the program's own. It searches every FASTA file of a run (contigs, baited reads, extended reads) and writes the places it proposes as a table (`pipeline.SiteSearch`, `SitesFile`, `pcr.SiteTable`), from which each is read as a `Site` and judged (`pcr.SiteRules`). The table keeps the columns `blastn` wrote, for whoever reads the file; the program itself works on `Site`, which replaced the BLAST hit and what repaired it (`BlastResult`, `BlastHitParser`, `BlastHits`, `BlastField`, `TrimmedEnds`, `QueryTemplates`). A run's search begins with it and ends with it (`SiteSearch.begin`, `end`), and its settings say `Search for primer sites: the program's own`, in the run's messages, `log.txt` and the HTML report, where 2.x listed BLAST's e-value. BLAST itself is gone: no `blastn` or `makeblastdb` is started or bundled, `-e` is refused with a message, and the classes that ran it (`BlastRunner`, `BlastQuery`, `BlastDatabaseBuilder`) are removed. The tests of the steps around the search stand it in with `SiteSearch.standIn`.

| Class | Responsibility |
|---|---|
| `finder.SiteFinder` | The words of every oligo, on both strands, in three tables; one pass along a sequence looks each word up, and each word found is a place to align the oligo. Then the probes, at every base between the primer sites that hold them |
| `finder.Aligner` | The oligo aligned from end to end on the template near that place: mismatch 2, each base of an indel 3, an indel as far from the oligo's 3' end as the bases allow; a primer found by its last 5 bases keeps them paired. A site's place, its mismatches and the bases under the oligo all come from this one alignment (up to 2.x BLAST's local alignments stopped at a mismatch near an end, and the bases left out were read back from the sequence) |
| `finder.Candidate` | A place the finder proposes, with its alignment: an oligo by its number, not yet a `Site` the rules judged |
| `finder.FastaSearch` | A FASTA file read once and searched in chunks on the run's threads; the sites in the file's order, the same whatever the threads. Circles are searched as circles, and a long sequence whole: no pieces, no junction |
| `pcr.SiteOligos` | What the rules need of each oligo's sites, for the finder to propose every site they can accept and few others: how it is looked up (the 3' rule), and whether it can melt where it is aligned (the Tm rule); which oligos are an assay, which primer sites hold its probe |

**Which sites can be found.** With the default 3' rule (`--3p-penalty 0`, a window of 5 or more), a primer's site is accepted only when the primer's last bases pair, so a primer is looked up by its last 5 bases: every site the 3' rule accepts holds them, and none is missed whatever its other mismatches. BLAST needed 7 bases in a row somewhere: a 20-base site with mismatches at bases 2, 8 and 15, melting at 56 °C, has none, and 2.x does not find it. A primer under a 3' rule that takes mismatches is looked up by every 4 bases it holds: its sites with no 4 bases in a row left are missed (the Tm rule accepts some, of long oligos melting above 70 °C with a mismatch every fourth base). A probe is looked for inside products (below). A primer is also looked up where its last bases are not, for the reasons of `no_product.tsv`, the contig-end warning (next but one paragraph) and, since 3.1, the sites the flag line keeps (`--3p-flag-penalty`): every place within 3 substitutions of it is found (a primer of 17 bases or more; 2 for 13 to 16), and places further from it, or cut by a contig's end, when they hold 8 of its bases in a row.

**Which sites are proposed.** A primer's last 5 bases come about 10,000 times in a bacterial genome, and a site's Tm takes about 0.02 ms: too long for every one of those places. A place is proposed when the oligo, as aligned there, can melt at the Tm a site needs, and that is told by a limit, not by a Tm (`thermo.MeltingBound`; `SiteOligos.floor` gives it to the finder as each oligo's `SiteFinder.Floor`).

- The duplex the Tm calculation reports is a chain of base pairs: an end, then for each further pair a stack on the pair before it or a loop back to an earlier one, then the other end. Its enthalpy and its entropy are the sums of its parts', and its Tm is `H / (S + R ln(C/4))`.
- With a negative enthalpy, a Tm of T or above is the same thing as a free energy at T, `H - T (S + R ln(C/4))`, of zero or below. That free energy is a sum over the parts too.
- So the least it can be, over every chain the alignment's lines allow, is found pair by pair in a table the size of the alignment. The ends, the stacks and the single mismatches count what Primer3's tables give them; any other loop counts the least a loop can add, whatever its bases and length.
- When that least is above zero, no duplex there melts at T, and the place is left out. How `thal` picks its chain does not matter: whichever it reports is one of the chains.

A site the rules accept is therefore always proposed. That follows from how the Tm is worked out; it replaces a score threshold fitted to 355,000 measured sites, which the finder had first. For the second step to hold a duplex must have a negative enthalpy, as any real one has: `TmGate` gives the Tm 0 to a structure that has not (none with a Tm above 0 °C was met in millions of placed sites).

The tests check it on every build, in two ways. `MeltingBoundTest`: on 30,000 placed oligos, at 5 to 90 °C and under five reactions, the limit is never above the free energy of the duplex `thal` reports, and equals it for some, so the parts are counted as `thal` counts them. `SiteOligosTest`: through the finder itself, of every place it aligns an oligo at, the limit says no to none the run accepts. The same check on a 3.3 Mb *Brucella* assembly (57% GC), with 600 primers and 10 probes cut from it: 12.9 million places aligned, 5,064 accepted, none refused.

It is also sharper than the score was. On random DNA, of the places that hold the last bases of a primer melting at 57 to 64 °C, 2 in 100,000 pass, more than half of them accepted; the score let 2.8% through. For primers melting above 66 °C, 0.12% pass (the score: 12%), a quarter of them accepted and nearly all the others within 10 °C below the minimum. In the *Brucella* assembly, where chance stretches are GC-rich, 0.65% pass. The limit takes 0.7 µs a place, beside 2 µs for the alignment; with the places kept for an oligo's best site (below), a place costs about 3 µs in all.

**An oligo's best site, when none is accepted.** `no_product.tsv` names the best site of an oligo that has none accepted. Two kinds of places are kept for it, three of each:

- **Where the primer's last bases pair**, the highest-melting places that do not pass. They are found exactly, not by a guess: the same limit, at a temperature a little below the Tm of the third one kept so far, tells which places cannot melt that high, and only the others have their Tm worked out (`SiteOligos.TmFloor`). The scans of a file share how far the worst place one of them keeps is from a site (`SiteFinder.Nearest`), so that each thread does not work out Tms until its own three settle.
- **Where they do not**, which the default 3' rule rejects whatever the Tm (since 3.1 the flag line keeps some of them, when they melt high enough: `--3p-flag-penalty`), the places that differ least from the primer (2 for a mismatch, 3 for each base of an indel, as the aligner counts). Every place within 3 substitutions of a primer of 17 bases or more is found (2 for 13 to 16 bases, as the words fit fewer): one substitution at least is among its last bases, so two at most fall before them, and of three words of 4 bases apart from each other there, one is whole; where one is, the primer is compared to the sequence base by base, and aligned if no more than 3 differ. Places further off, or with an indel, are found by the primer's words of 8 bases, as before. A place that holds the primer's last bases, within the 2 bases an alignment may shift them, is read from them only: from another word it could be read with an indel among its last bases, as a site that fails the 3' rule.

Since 3.0 the search also keeps, for each oligo, the three places most like it (`SiteFinder.Kept.ALIKE`: by the differences of their alignment, whatever the floor says of them), and for a probe the place most like it in each stretch between two sites of its primers that face each other (`Kept.REGION`), so that every product without its probe can be shown the probe's best place in it, on a contig and on each read. Of the places kept, the report names two. The best site (`NearMiss.closerThan`) is the one most like the oligo: fewest differences, then one that passes the 3' rule, then the higher Tm. It is the oligo's own site where the sequence has one, and says why the assay fails on this target. Beside it, the reason names the site nearest to being accepted (`NearMiss.nearerToAcceptedThan`: it passes the 3' rule and melts highest) when that is another place within 5 °C of the Tm needed. No one order answers both questions. Measured on 6,216 primers' own sites degraded on purpose (1 to 5 substitutions, indels, at either end), in two genomes: of those rejected, the search kept 78.8% with the nearest places alone and keeps 93.3% now, at the same search time, and the degraded site is the one named in 79.7% of all rejected cases (72.9% before). On 251 rejected sites of *L. monocytogenes* primers in *L. innocua*, 66.2% (62.5% before). An order by the 3' rule or the Tm first names the degraded site in 24 to 62% of the cases the search proposes, and the site nearest to being accepted in 94 to 100%. On the full tier's site cases without a product, the reason stated is the designed one in 118 of the 120 cases with a 3' mismatch, and in 470 of the 508 others; of the 38, 13 say rightly that the sites do not pair, and 25 name a place that fails the 3' rule and differs less from the primer than the designed site, which has 3 to 5 substitutions (with the order of the first 3.0 review, which put a site melting within 10 °C of the Tm needed before any other, 487 and 8). `SiteOligosTest` checks the kept places against every place aligned, and `SiteFinderTest` that each of the 1,360 ways to put three substitutions in a 22-base primer is found.

At first the three best-scoring alignments were kept (3 for each pair of neighbouring matched columns, less 1 for each column that does not match, over the best stretch). That was enough while the score let many places through to be judged; once few passed, it left out a site with four scattered mismatches behind chance alignments with a longer run of matches. The score is still in the table, where BLAST's bit score was.

**A probe is looked for inside products.** A probe counts only inside a product of its assay's primers, so on contigs (an assembly, and the mini-assembly of a FASTQ sample) that is where it is looked for: once a sequence's primer sites are known, the probe is aligned with its 3' end on every base, on both strands, from the first base of a primer site of its assay to the last base of one that faces it, when the rules accept both and they lie no further apart than the longest product (`SiteFinder.Scan.between`; `SiteOligos.inner` gives the test of a primer site, the run's own, and the reach; round the origin on a circle). No word of the probe is needed: every site of it in a product is found. And the rest of the genome is not searched for it, which was most of the work of a panel with probes: on a 3.3 Mb *Brucella* assembly with 300 assays cut from it, each with a probe, the search takes 6 s instead of 88 s (16 threads), with the same probe site in each of the 300 products. A probe melting at 75 °C has some 40 sites of 55 °C or more scattered in that genome, which no product ever used.

What follows from it:

- `no_product.tsv` names a probe only where it was looked for: the primers face each other and the probe between them has no accepted site (its best site there is given). Where no two primer sites face each other the line says so of the primers, and no longer that "every oligo has a site" because the probe matched somewhere else.
- On reads (baited, merged and extended reads) a probe is also looked up by its 4-base words along each read, as before: a read can hold a probe without its primers, such reads draw the reads of a product's middle to the mini-assembly (`BaitAnchors`), and the FASTQ diagnostics count them. Between the primer sites of a read, the probe is aligned at every base as on a contig.

**A site's Tm is that of the oligo where its alignment puts it.** Up to 2.x, with BLAST, the Tm calculation was given the bases under a site and looked for its own alignment of the oligo on them (`Thal.thal`, Primer3's search). It had to: BLAST's alignment can stop short of the oligo's ends, and says nothing of the bases it left out. The finder aligns each oligo from end to end, so the oligo is kept where that alignment puts it (`Thal.placed`, `TmGate.Placement`), and that is the only way a Tm is worked out: an oligo's own Tm, on its perfect complement, is that of a perfect site, the two paired end on end (the number Primer3's search gives, on 20,000 oligos of 7 to 60 bases; `Thal.thal` stays in `thermo` as the port of Primer3 that `Thal.placed` is checked against, and no run calls it). It is the same calculation with Primer3's parameters, in which a base of the oligo pairs only with the base the alignment puts under it or, when the alignment has an indel, with one as far from it as the indel moves the bases (the indel sits where it is most stable, not only in the column the aligner wrote it in). Mismatches, bulges and open ends are as they are most stable there. The oligo slid along the template is not looked for: that is another site, with an alignment and a Tm of its own. An oligo longer than 60 bases is scored whole (Primer3's search takes no two sequences both longer, and 2.x scored such an oligo on its last 60). While a run could still ask for BLAST, it worked out its Tms as 2.x does, to the last digit.

What it changes, measured on sites the 3' rule accepts (1,200 random primers of 18 to 28 bases, 480,000 sites with 1 to 6 substitutions or a 1-base indel; `ThalTest` and `TmGateTest` hold the cases):

- It takes 0.02 ms where the search takes 0.3.
- A perfect site has the same Tm, always. So do 98% of the sites with one substitution, 96% with three, and all but 1 in 9,000 with an indel.
- Of 51,000 sites accepted either way for primers melting at 57 to 64 °C, 7 are accepted only by the search and 34 only in place; for primers melting at 66 to 75 °C, of 186,000, 144 and 617. Where the two differ, the search has most often read a mismatch as two bulges, one on each strand a base apart (the oligo slid by one base over a pair or two): more stable at 37 °C than the mismatch, which is how Primer3 chooses a structure, but melting several degrees lower than the stretch of the duplex before it. Kept in place, the oligo has the Tm of that stretch.
- On the [benchmark](Benchmark), judged then by 2.x's rule: nothing scored changes in the standard tier or in the read cases of the full tier; of the full tier's 1,415 scored assembly cases, 6 give a product the rule does not (primers melting above 66 °C with two mismatches, the search's Tm 50 to 53 °C, in place 55 °C or more). On 12 *Brucella* assemblies with a 12-oligo qPCR panel, no site accepted by the search is lost, and one site of a probe, outside any product, is accepted in place (52.9 and 55.5 °C).

The Tm in place is the rule of 3.0, and the benchmark's own judge (`benchmark.Rule`) follows it.

**One site, one alignment.** An oligo shifted along its own site can align again (a primer ending in `TATATA`, two bases on, with a 2-base indel). Its alignment goes through the place of the site's own, so its Tm is the site's, and it would be accepted as a second site, with a second product a few bases off. Of the alignments of one oligo on one strand that share half its length or more of the sequence, the best is the site; one as good is a site too (a tandem repeat holds a primer at every unit); a worse one is the same site read another way: the oligo cannot be on it twice (`FastaSearch.distinct`).

Three things keep that from costing a site the rules accept:

- **The reading the rules accept is the site.** "Best" is the fewest differences, and the fewest differences do not always go with the highest Tm: a short GC-rich stretch of a long oligo can melt above an alignment of the whole with more matches spread out. So an alignment the rules accept is never given up for one they reject (the run's own test, which `SiteOligos.inner` gives the finder), and the fewest differences choose only between two accepted ones, or two rejected ones.
- **An alignment gives way only to one that stays.** They are gone through from the fewest differences. Every accepted alignment then either stays or shares half the oligo with an accepted one that does.
- **A primer found by its last 5 bases keeps them paired.** With a base missing from a run at the primer's end, leaving its last base hanging costs no more than an indel further in; that reading belongs to the next place over, and here the alignment has the indel before the last bases. Likewise an alignment whose end base falls outside what it may use, where the sequence does not end, is not a site cut by a sequence end, and is dropped: where the oligo fits from end to end, another word points.

On the *Brucella* assembly, with 300 primer pairs and their probes (melting at 62 to 84 °C) looked up along the whole genome as they are on reads: 47,455 accepted alignments on 34,680 distinct places. Chosen by the alignments alone, as the finder did at first, 2,101 of those alignments were left with no accepted site on their place; now none is.

On the [benchmark](Benchmark), judged by 3.0's rule: every assembly case of the full tier is right (1,534, none left unscored), in 21 s, and its read cases take 4 minutes (with BLAST, 37). The read cases not found (105 of 564) are the gaps of read mode, repeats inside a product and sites no read is baited for ([Limitations](Limitations#known-gaps)), not the search's. Before the rule changed, on the same cases, the finder and BLAST gave the same result for every read case, and for every assembly case but the sites BLAST does not find. On two *Brucella* read sets and their assemblies, the same.

## Synthetic gel (`ca.canada.inspection.gel`)

The gel viewer (`InteractiveGelViewer`, one gel of up to 100 samples at a time, with a page bar for larger runs) and the `--gel` image (`GelImageWriter`, in `gel` with the rest of the JavaFX drawing) share plain classes that need no window and have unit tests:

| Class | Responsibility |
|---|---|
| `GelScale` | The gel's log scale (base pairs to position), the ladder, and the small per-band variations |
| `GelLayout` | Geometry of a gel picture: where the gel sits, lane width, picture size, the baseline of the slanted lane labels |
| `LaneBand` | One band of a sample lane: the amplicons it stands for, where it sits, how strong it looks; one factory for the window and every picture, splitting bands of one size by what colours them (gene or size check); a search across gels counts bands the same way (`LaneBand.groups`) |
| `BandPaint` | Colours of the gel and of the bands |
| `GelText` | Text about the amplicons of a band: tooltips, details, selection and search |
| `GelPages` | Splitting the lanes of a large run into pages of samples (the window's gels and the `--gel` files) |
| `GelSelection` | The window's selected bands: what a click, a dragged box and Ctrl+A select |
| `GelColorMode` | How the bands are coloured (black, by assay, by size check, read from the report's `SizeCheck` column) and so which bands of one size are drawn apart; `GelColors` gives the colours and legends, with a colour of its own for a product its probe does not detect |
| `GelScene` | What a gel picture is made of (gel, lanes, ladder, bands, labels, the legend of its colours), whatever draws it; the window draws its bands in their colours too, and restyles them when hovered, selected or searched |
| `GelNodes` | A `GelScene` as JavaFX nodes, for the viewer |
| `GelSvg` | A `GelScene` as an SVG document |
| `GelImages` | PNG and PDF files of the gel and their default names, one a gel for a paged run |
| `GelPicture` | A gel as a picture to keep, at its own size and without the window's outlines: the `GelScene` of a page and its image on a canvas. The `--gel` files and the window's Save PNG, SVG and PDF all come from it |
| `SyntheticGelImage` | The `--gel` PNG files: each gel of the run drawn by `GelPicture`, without a window |

`Site` (in `model`) carries the whole alignment (strand, the oligo's first and last base in it, the two rows of bases; its mismatches and indels are counted from the rows) and computes where the full primer lies (`fivePrimeTerminus`, `fullStart`, `fullEnd`, `toSequenceEnd`), the mismatch counts the report gives (`primerMismatches`; `alignedMismatches`, for a probe), the 3'-end mismatch counts and weighted penalties. The rules themselves are documented on the [Amplicon Calling](Amplicon-Calling) page, and covered by unit tests under `src/test/java`. `EndToEndTest` runs whole runs on the five-isolate example with the BBTools of the checkout.

## How a run flows

The order a run goes through, from the entry point to the files it writes. It is not the package layering: there, `report` and `gel` build on `pcr`, below them (see [Packages](#packages) above).

```text
Dispatcher
   ↓
GUI (PcrPipelineTask + window RunMonitor)  /  CLI (Dispatcher.consoleMonitor)
   ↓
Shared pipeline (InSilicoPcrPipeline)
   ↓
Primers, input check, FASTQ processing, search for primer sites, read search and extension
   ↓
The site finder (finder, SiteSearch); external programs, for reads: BBTools (ExternalProgram, ParallelStageRunner)
   ↓
Analysis core (pcr): hit filtering, amplicon calling, read-level calls
   ↓
Reports (report) and synthetic gel (gel)
```

## Design goals

- Keep GUI and CLI behavior consistent.
- Keep runtime discovery centralized.
- Keep external tool execution isolated from UI code.
- Keep reports and synthetic gel visualization based on structured pipeline output.
- Preserve portable release behavior across Windows and Linux.
