# Command-line Interface

insilicoPCR can run without the JavaFX graphical interface. This is useful for automation, batch analysis, remote Linux machines, HPC environments, and workflow managers such as Nextflow or Snakemake.

Use the bundled Java runtime from the portable release so the command does not depend on a system Java installation.

## Show help

From inside the extracted Linux portable release folder:

```bash
cd insilicoPCR-linux-x64
./runtime/linux/jdk/bin/java -jar insilicoPCR.jar -h
```

`./run-insilicoPCR.sh -h` does the same, and switches to UTF-8 under a locale that is not (see [Portable Releases](Portable-Releases#cli-use)).

Expected help output:

```text
usage: java -jar insilicoPCR.jar -i <input ...> -o <output> -p <primers>
            [-t n] [--anneal-temp °C] [-l bp]
    --3p-flag-penalty <score>    A product whose primer sites reach the Tm
                                 but which the 3' rule refuses only up to
                                 this 3' penalty is listed as a 3'
                                 mismatch (call three-prime), neither
                                 positive nor negative; 0 lists none (the
                                 default since 3.1.1: the call is not
                                 judged yet), 3 (as in 3.1.0) those up to
                                 a 3' penalty of 3; an assay whose primer
                                 header gives 3p=strict is never flagged;
                                 default: 0
    --3p-penalty <score>         Maximum weighted 3'-end penalty
                                 (mismatch: 3 at terminus, 2 at -1/-2, 1
                                 beyond; +1 if a G/C pair is broken near
                                 the terminus; an indel scores as a
                                 mismatch at its place, +1); default: 0
    --3p-window <n>              Bases at the primer 3' end checked with
                                 the weighted 3' penalty; default: 5
    --allow-partial              Exit with code 0 when the run finishes
                                 with samples left out (a faulty file,
                                 long reads, an error of insilicoPCR in
                                 one sample's read-level search); without
                                 it, such a run writes its reports and
                                 exits with code 3
    --anneal-temp <°C>           Annealing temperature of the reaction: a
                                 primer or probe site is accepted when its
                                 Tm on the template (Primer3's
                                 thermodynamic alignment) reaches it less
                                 --tm-margin, and a primer's 3' end passes
                                 the 3' rule. An assay whose primer header
                                 gives ta=<°C> is judged at that
                                 temperature instead; default: 60
    --bbtools-memory <GB>        Same as --memory (its name before 1.0)
    --dntp <mM>                  Reaction, for the Tm: dNTP; default: 0.8
    --force                      Replace the files of the run the output
                                 folder already holds; without it, a
                                 folder that holds a run is refused (one
                                 run, one folder)
 -g,--gel                        Also write the synthetic gel image as PNG
                                 (requires a graphical environment)
 -h,--help                       Print help and usage
 -i,--input <path ...>           Input: one or more files or folders of
                                 .fasta/.fastq files (the files directly
                                 in a folder: subfolders are not read)
    --input-check <full|quick>   How the input files are checked before
                                 the run. full: every read of every FASTQ
                                 file is read, and the two files of a pair
                                 must hold the same number of reads.
                                 quick: the first read of each file for
                                 its format, and the lengths of the first
                                 1,000 reads; faster on large files but
                                 blind to a file cut short. A sample with
                                 a faulty file is left out with a warning
                                 and the others are run; default: full
    --keep-work                  Keep the run's working files (FASTQ
                                 input: the baited and merged reads, the
                                 mini-assembly, the extended reads) under
                                 work/ in the output folder; without it,
                                 they are removed when the run ends
 -l,--max-length <bp>            Maximum amplicon length in bp, 0 =
                                 unlimited; default: 5000
    --memory <GB>                Memory in GB that the BBTools programs
                                 running at once share in FASTQ mode (each
                                 gets at most 64 GB; fewer samples run at
                                 once rather than any getting under 4 GB),
                                 and that limits how many samples are
                                 searched for the primers at once, for
                                 assemblies too. Set it on a computer
                                 shared with others; default: three
                                 quarters of the memory insilicoPCR leaves
                                 free on the computer (a job's limit on a
                                 cluster), at least half of its own heap
    --mg <mM>                    Reaction, for the Tm: Mg2+; default: 3
    --min-length <bp>            Minimum amplicon length in bp; default: 0
    --na <mM>                    Reaction, for the Tm: monovalent cations;
                                 default: 50
 -o,--output <dir>               Directory for output files: the run's own
                                 (one that holds a run is refused, see
                                 --force)
    --oligo-conc <nM>            Reaction, for the Tm: concentration of
                                 each primer and probe; default: 250
 -p,--primers <file>             Primer FASTA file
    --read-extension <mode>      FASTQ mode: which assays the reads
                                 carrying both primers are extended for,
                                 through the reads baited in rounds, to
                                 find products longer than a read or
                                 merged pair. One of: unreported (assays
                                 found in no contig and in no read),
                                 target (those, and assays that declare
                                 size= and show no product of that size
                                 yet), off (none); default: unreported
    --read-min-fraction <0-1>    FASTQ mode: share of informative reads
                                 (carrying a primer at the product's locus
                                 and long enough) that must hold a
                                 complete amplicon for the product to
                                 count. It applies to a product called
                                 from reads (one the mini-assembly missed,
                                 which at least 2 reads hold) and to a
                                 product of the mini-assembly that a read
                                 or a merged pair holds whole; under it,
                                 the product is listed as a minority
                                 product; default: 0.3
 -t,--threads <n>                Number of worker threads; default:
                                 available processors
    --tadpole-k <n>              FASTQ mode: Tadpole k-mer length;
                                 default: 31
    --tadpole-min-contig <bp>    FASTQ mode: minimum contig length kept
                                 (Tadpole mincontig); must not exceed the
                                 amplicons you expect; default: 60
    --tadpole-min-cov <n>        FASTQ mode: minimum average contig
                                 coverage (Tadpole mincov); default: 1
    --tadpole-min-seed <n>       FASTQ mode: minimum k-mer count to seed a
                                 contig (Tadpole mincountseed); default: 2
    --tm-margin <°C>             How far below --anneal-temp a site's Tm
                                 may be; default: 5
 -v,--version                    Print version
```

## Required options

| Option | Meaning |
|---|---|
| `-i`, `--input` | Input FASTA/FASTQ file, or a folder of them: the files directly in it, not its subfolders |
| `-o`, `--output` | Output directory: the run's own folder. One that already holds a run is refused, unless `--force` (since 3.0); see [Outputs](Running-Analyses#outputs) |
| `-p`, `--primers` | Primer FASTA file |

## Optional options

| Option | Default | Meaning |
|---|---|---|
| `-t`, `--threads` | available processors | Number of worker threads |
| `--anneal-temp` | `60` | Annealing temperature of the reaction, °C. A primer or probe site is accepted when its Tm on the template reaches it less `--tm-margin`, and a primer's 3' end passes the 3' rule: see [Amplicon Calling](Amplicon-Calling#tm-on-the-template---anneal-temp---tm-margin). An assay whose primer header gives [`ta=`](Primer-FASTA-Format#annealing-temperature-optional) is judged at its own |
| `--tm-margin` | `5` | How far below `--anneal-temp` a site's Tm may be, °C: sites need 55 °C by default |
| `-l`, `--max-length` | `5000` | Maximum amplicon length in bp; `0` disables the limit |
| `--min-length` | `0` | Minimum amplicon length in bp |
| `--3p-window` | `5` | Number of bases at the primer 3' end checked with the weighted penalty |
| `--3p-penalty` | `0` | Maximum tolerated weighted 3'-end penalty |
| `--3p-flag-penalty` | `0` (`3` in 3.1.0) | Since 3.1: a product whose primer sites reach the Tm but which the 3' rule refuses only up to this 3' penalty is listed as a 3' mismatch (call `three-prime`), neither positive nor negative. `0` lists none: the 3' rule as up to 3.0, the default since 3.1.1, as no data set has judged the call yet; `3` (as in 3.1.0) lists those up to a 3' penalty of 3. An assay whose primer file declares `3p=strict` is never flagged. See [Amplicon Calling](Amplicon-Calling#the-flag-line---3p-flag-penalty-since-31) |
| `--na` | `50` | Reaction, for the Tm: monovalent cations (Na+, K+), mM |
| `--mg` | `3` | Reaction, for the Tm: Mg2+, mM |
| `--dntp` | `0.8` | Reaction, for the Tm: dNTP, mM |
| `--oligo-conc` | `250` | Reaction, for the Tm: concentration of each primer and probe, nM |
| `--force` | off | Since 3.0: replace the files of the run the output folder already holds. Without it, a folder that holds a run is refused (exit code 2): one run, one folder. Only files a run writes are removed (its reports, `results.json` and `run.json`, gel pictures, log, `sites/*.tsv`, its own `work/`), all of them or none, once the new run has read its primers and checked its input. A folder of a run of 2.x, one holding a `work` folder that is not a run's, or one holding files named as a run's that no run wrote, is refused all the same: see [Outputs](Running-Analyses#outputs) |
| `--keep-work` | off | Since 3.0: keep the run's working files under `work/` in the output folder (FASTQ input: the baited and merged reads, the mini-assembly, the extended reads; tens to hundreds of megabytes a sample). Without it they are removed when the run ends, however it ends. Up to 2.x they were always kept, in `detailed_report/<sample>/` |
| `--allow-partial` | off | Since 3.0: exit with code `0` when the run finishes with samples left out; without it such a run writes its reports and exits with code `3`. See [Exit codes](#exit-codes-and-stopping-a-run) |
| `--input-check` | `full` | How the input files are checked before the run: `full` reads every read of every FASTQ file and compares the read counts of the two files of a pair; `quick` reads the first read of each file for its format, and since 3.0 the lengths of the first 1,000 reads; it does not see a file cut short further on. A sample with a faulty file is left out with a warning, and so is a sample of long reads (since 3.0). See [Input check](Running-Analyses#input-check) |
| `-g`, `--gel` | off | Also write the synthetic gel image as PNG (needs a graphical environment) |
| `--tadpole-k` | `31` | FASTQ mode: Tadpole k-mer length |
| `--tadpole-min-seed` | `2` | FASTQ mode: minimum k-mer count to seed a contig (Tadpole `mincountseed`) |
| `--tadpole-min-cov` | `1` | FASTQ mode: minimum average contig coverage (Tadpole `mincov`) |
| `--tadpole-min-contig` | `60` | FASTQ mode: minimum contig length kept (Tadpole `mincontig`); keep it below the shortest amplicon you expect |
| `--read-min-fraction` | `0.3` | FASTQ mode: share (0–1) of informative reads that must hold a complete amplicon for the product to count. It applies to a product called from reads (one the mini-assembly missed, which at least 2 reads hold) and, since 3.0, to a product of the mini-assembly that a read or a merged pair holds whole. Under that share the product is listed as a minority product, not left out (since 3.0). A high value therefore labels the mini-assembly's products of a pure sample too. See [Read-level calls](Reports#read-level-calls) |
| `--read-extension` | `unreported` | FASTQ mode: which assays the reads carrying both primers are extended for, to find products longer than a read or merged pair. `unreported`: assays found in no contig and in no read (any product in the reads, a minority product or one in a single read too, keeps an assay out). `target`: those, and assays that declare `size=` and show no product of that size yet. `off`: none. See [Read extension](Reports#read-extension-products-longer-than-a-read) |
| `--memory <GB>` | automatic | Memory the BBTools programs running at once share in FASTQ mode, each at most 64 GB; it also limits how many samples are searched for the primers at once, for assemblies too (since 0.15.3); fewer samples run at once rather than any getting under 4 GB. Set it on a computer shared with others; automatic is three quarters of the memory insilicoPCR leaves free on the computer (a job's limit on a cluster), at least half of its own heap (since 0.15.2). Named `--bbtools-memory` before 1.0; that name is still accepted, and giving both is an error |
| `-v`, `--version` | | Print version |
| `-h`, `--help` | | Print help |

The `--read-min-fraction`, `--read-extension` and `--tadpole-*` options only affect FASTQ input, where reads are baited and mini-assembled before they are searched for the primers; see [FASTQ mode and false negatives](Reports#fastq-mode-and-false-negatives). `--memory` sets the memory of the BBTools programs of FASTQ input, and since 0.15.3 that of the searches for primer sites too, assemblies' included: on a computer shared with others, set it for a run of assemblies as well. In the GUI they are all under **FASTQ settings…**.

The values of `--read-extension` and `--input-check` are read in any letter case (`--read-extension Target` is `target`).

### Threads and memory in FASTQ mode

The BBTools programs that bait and assemble the reads run as separate Java processes. Their heap comes out of a budget of three quarters of the memory insilicoPCR leaves free on the computer (a container's limit inside one), and at least half of insilicoPCR's own heap, which the Java `-Xmx` option sets (`java -Xmx96g -jar insilicoPCR.jar ...`, or `JDK_JAVA_OPTIONS=-Xmx96g ./run-insilicoPCR.sh ...` with the launcher, which also works for the application; on Windows, `set JDK_JAVA_OPTIONS=-Xmx96g` before `run-insilicoPCR.bat`); without it, Java takes a quarter of the computer's memory. On a 16 GB computer, that gives BBTools 9 GB (before 0.15.2, the budget was half of insilicoPCR's heap only: 2 GB). The log gives the budget: `Child Java memory: 9 GB for the BBTools programs running at once`. `--memory <GB>` sets it instead (in the application: **FASTQ settings…**, **Memory for BBTools**): on a computer shared with others, the automatic budget counts the memory free of insilicoPCR, not of the other users' programs. Samples are processed several at a time, and those running at once share the `-t` threads and that heap. No sample gets less than 4 GB when the budget holds that much: with less to share, fewer samples run at once, and a budget under 4 GB goes whole to one sample at a time. A sample alone gets all the threads and the whole budget, up to 64 GB. Each step is split anew (BBMerge runs on paired samples only), and the read extension, which runs one sample at a time, gives each sample everything. The log says how it was split, for example `BBTools: 2 samples at a time, each with 4 threads and -Xmx4g`. When the threads do not divide evenly, the ones left over go to some of the samples running at once, one each, so all of `-t` is used: `BBTools: 3 samples at a time, each with 5 or 6 threads (16 in all) and -Xmx16g`.

The search for primer sites on assemblies and mini-assemblies runs within the same budget: as many samples at once as it holds at about 2 GB each, up to one per thread, and the threads left over go to each search. The figure is blastn's, the search of 2.x (with a large panel each blastn takes 1.7 to 3 GB, and before 0.15.3 one ran per thread, which at `-t 32` needed 55 to 70 GB); the run's log says when the memory limits them (`Search for primer sites: 12 samples at a time, each with 2 threads (within 24 GB)`). The searches of reads (the second bait's, and the read-level search) are counted against insilicoPCR's own heap since 3.1.2: each reserves about 600 bytes for each baited read (64 more for each oligo of the panel past 5) and 4 for each byte of them, out of 70% of the heap, and waits while others hold it; a read-level search takes the run's threads shared among the searches running then, within those the others took. Up to 3.1.1 they too were counted at 2 GB each against BBTools' budget, and a run of dozens of large samples ran out of the heap ([Troubleshooting](Troubleshooting#a-run-fails-with-insilicopcr-ran-out-of-memory)).

A sample whose BBTools program runs out of its share of memory is set aside with a warning, and once the other samples are done, it is run again alone, with all the threads and the whole budget, from the step that ran out. Only if it runs out of memory alone too does the run fail, saying to give the BBTools programs more memory with `--memory`; see [Troubleshooting](Troubleshooting#fastq-run-fails-with-ran-out-of-memory-on-sample).

See [Amplicon Calling](Amplicon-Calling) for exactly how the Tm rule, the 3'-end penalty, and the size limits decide which amplicons are reported, and [Why Tm](Why-Tm) for why a site is judged by its Tm.

### Options removed in 2.0

`-m`/`--mismatches`, `--probe-mismatches` and `--5p-truncation` were removed in 2.0: a site is accepted by its Tm, whatever its mismatches. A command line that still gives one stops with exit code `2` and says what to do instead:

```text
Error: -m was removed in 2.0: a primer or probe site is accepted when its Tm reaches --anneal-temp (default 60 °C) less --tm-margin (default 5 °C), whatever its mismatches. Leave -m out; lower --anneal-temp or raise --tm-margin to accept weaker sites
Run insilicoPCR --help for the options.
```

### Option removed in 3.0

`-e`/`--evalue` was BLAST's e-value. 3.0 finds primer sites itself ([Amplicon Calling](Amplicon-Calling#the-search-for-primer-sites)) and has no such cut-off: a command line that still gives one stops with exit code `2`.

```text
Error: -e was removed in 3.0: it was BLAST's e-value, and the program now finds primer sites itself, every one that can reach the minimum Tm. Leave it out
Run insilicoPCR --help for the options.
```

## Example: assembly folder

```bash
./runtime/linux/jdk/bin/java \
  -jar insilicoPCR.jar \
  -i assemblies/ \
  -p primers.fasta \
  -o results/
```

## Example: read folder, reaction annealed at 58 °C

```bash
./runtime/linux/jdk/bin/java \
  -jar insilicoPCR.jar \
  -i reads/ \
  -p primers.fasta \
  -o results/ \
  -t 8 \
  --anneal-temp 58
```

Sites then need a Tm of 53 °C.

## Example: inclusivity screen that tolerates 3'-end wobble

```bash
./runtime/linux/jdk/bin/java \
  -jar insilicoPCR.jar \
  -i assemblies/ \
  -p primers.fasta \
  -o results/ \
  --tm-margin 8 \
  --3p-penalty 3
```

## Example: long-range PCR (no product size cap)

```bash
./runtime/linux/jdk/bin/java \
  -jar insilicoPCR.jar \
  -i assemblies/ \
  -p primers.fasta \
  -o results/ \
  -l 0
```

In FASTQ mode, the read extension still extends reads by at most 5000 bases each way with `-l 0`; a longer product is found only if the mini-assembly or a read holds it.

## Notes

- The input path can be a single sequence file or a directory.
- The primer FASTA must follow the required `-F`, `-R`, and optional `-P` naming convention.
- Standard PCR and qPCR/probe assays can be mixed in one primer file: an assay with a probe is detected only when the probe is inside the amplicon (since 3.0 a product without it is still reported, with `ProbeDetected` `no`), probe-less assays are reported on their primer pair alone.
- The CLI uses the same analysis engine as the graphical application, so results are identical.

## Standard output and standard error

Standard output holds insilicoPCR's own lines only: what the run does, and near its end `Report written to <path of report.tsv>` and, after it, `HTML report written to <path of report.html>` (since 3.0 the report is always `report.tsv` in the output folder). What the programs it runs print (BBTools; BLAST+ too up to 2.x) goes to standard error, as do its own warnings (`Warning: ...`) and errors (`Error: ...`); before 1.0, what `makeblastdb` printed went to standard output.

A mistake on the command line prints, on standard error only:

```text
Error: <what is wrong>
Run insilicoPCR --help for the options.
```

Before 1.0 it printed the message, then the whole help on standard output.

## Exit codes and stopping a run

| Exit code | Meaning |
|---|---|
| `0` | The run finished with every sample analysed: its reports and `log.txt` are written. A `--gel` that cannot draw the picture (no graphical environment) is a warning, and the run still ends with `0`. With `--allow-partial`, also a run that left samples out |
| `3` | Since 3.0: the run finished and wrote its reports and `log.txt` in full, but left samples out (a faulty file, long reads, since 3.1.2 a sample whose read-level search failed; each named in a warning, in `log.txt` and in `samples.tsv`). The reports hold the samples analysed; the last line on standard error names those left out. Up to 2.x such a run ended with `0`, and a script could not tell it from a complete one without reading its reports. `--allow-partial` gives `0` |
| `1` | The run could not be done, and the message says why: a primer file refused for what it holds, an input with no FASTA or FASTQ file, an input folder that cannot be read, no sample that can be analysed (every sample left out), an output folder in use, a file of the earlier run that `--force` cannot remove, a program that failed. Since 3.0 a run that fails once it has started leaves `log.txt` in its folder, with its messages and how it ended. A run refused before it starts leaves nothing, no folder and no `log.txt`: a primer file refused, an input with no FASTA or FASTQ file, an input folder that cannot be read |
| `2` | The command line cannot be used as given: an unknown option, an option given twice (`-v -v` and `-h -h` too, since 1.0), a wrong value, a path that does not exist, an output folder that is the input folder or a file (since 1.0; before, a file exited with `1`), and since 3.0 an output folder that already holds a run (`--force` replaces it), a run of 2.x, or files of your own under names a run writes. Nothing is started, and nothing is written |
| `130`, `143` | Stopped by Ctrl-C (`130`) or `kill` (`143`), as a scheduler or a workflow manager stops a job; a run stopped this way does not end with `1`. The external programs are stopped, the program prints `insilicoPCR was stopped before the run ended: its programs are stopped, and its reports are missing or incomplete (log.txt is written only by a run that ends), and its working files are left in the output folder (work/): the next run into it needs --force`, and no `log.txt` is written for the run. `work/` and `sites/` stay in the folder, and the next run into it is refused (exit code `2`) until `--force` |
