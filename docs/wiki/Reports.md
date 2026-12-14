# Reports

insilicoPCR produces report files that summarize primer hits, predicted amplicons, and consolidated results across samples.

## Report types

- the run's log (`log.txt`; `QAlog.txt` up to 2.x): first the record of the run, then every message it gave. The record: the version, the input files and samples, every setting that decides the results (each with its command-line option: the Tm rule and the reaction it assumes, the 3' rule, product length, how the primer sites were found (`Search for primer sites: the program's own`, where 2.x listed BLAST's e-value), threads, input check, and the FASTQ settings when there are reads), the versions of the tools used (`Tools:` BBTools, Java; since 0.15.3, with BLAST+ up to 2.x), the assays sharing a reaction (`mix=`), each oligo's Tm on a perfect match (since 2.0; one below the Tm a site needs is flagged), then what the run found worth a note, and for how many assay-sample pairs (and assays) there was no product (and, apart, a product reported under another assay of the reaction, `mix=`), naming `no_product.tsv`. The run's messages (on the console, or in the window) list the same settings at their start, and the HTML report under **Run details** (the e-value, threads, input check and Tadpole settings since 0.15.2)
- detailed per-sample tables of the primer and probe sites the rules accept (`sites/<sample>.tsv`)
- consolidated TSV report (`report.tsv`)
- the samples of the run (`samples.tsv`, since 1.0): every sample, analysed or left out, with its number of products and how many of them are detected; see [Samples file](#samples-file)
- the assays without a product (`no_product.tsv`, since 2.0): for each sample, each assay that gave no product, and why; see [Assays without a product](#assays-without-a-product)
- HTML report (`report.html`): the same results as a page to read; see [HTML report](#html-report)
- the results as one document (`results.json`, since 3.0): the tables of `report.tsv`, `samples.tsv`, `no_product.tsv` and `fastq_diagnostics.tsv` with their values typed, and the call of each sample for each assay, for a program to read; see [Results as one document](#results-as-one-document)
- the manifest of the run (`run.json`, since 3.0): the version, settings, tools, input files and the files written; see [Manifest](#manifest)
- FASTQ-mode diagnostics (`fastq_diagnostics.tsv`), when any input is FASTQ
- with `--gel`, the synthetic gel as `gel.png`; in the application, from its gel viewer

Since 3.0, **a folder holds one run**, and every file has one name, at the top of the folder: a script reads `results.json`, or `report.tsv`, without looking for the latest. A run into a folder that already holds a run is refused (exit code 2), unless `--force` is given, which replaces that run's files; the application gives each run a folder of its own in the folder chosen. Up to 2.x a folder held run after run (`report(1).tsv`, `QAlog(1).txt`, and so on) in `consolidated_report/` and `detailed_report/`: see [Outputs](Running-Analyses#outputs) for the names of each version side by side.

## HTML report

Every run writes `report.html` next to `report.tsv`. It
is one self-contained file: open it in any browser, offline, or send it to a colleague. It follows the
browser's light or dark theme and prints. It shows exactly the rows of the TSV and hides none (on a run of more
than 10,000 amplicons, "All amplicons" lists the first 10,000, saying so, while the grid and the counts cover every
one, and a click on a grid cell whose rows are past them says `report.tsv` has them: since 0.15.3, before which such a page, millions of rows, could not be opened, or even written; 0.15.3 listed 50,000, a page that took some 40 seconds to open); a printout shows
every row, whatever the filter boxes or a click on a cell left on screen (before 0.15.2 it left out the rows they
hid, without saying so). After a click on a cell, the browser's Back button shows every row again.

![HTML report of five samples and two assays](https://raw.githubusercontent.com/duceppemo/insilicoPCR/master/docs/assets/report/html-report.png)

The report of a run on five FASTA files with two assays that both declare their product size (the **Run
details** section at the bottom is not shown). `isolate_04` gives the `toxA` product at 583 bp instead of
312 bp: the product is reported and marked as an unexpected size, and the sample is not counted as positive
for that assay. The genomes, the primer file and the report of this run are in the repository under
[`docs/examples/five-isolates`](https://github.com/duceppemo/insilicoPCR/tree/master/docs/examples/five-isolates).

| Section | What it shows |
|---|---|
| Summary | Number of samples, assays and amplicons, and how many sample/assay pairs fall in each outcome below |
| Input not analysed | Only when a sample is left out (since 0.13.0): the sample, the file and what is wrong with it. A file may be faulty (replace it); files may share a sample name, or have names that differ only in case, or a name may make no sample name (rename the files); or the sample holds long reads (since 3.0: assemble them, or give sequences already assembled as FASTA); or, since 3.1.2, insilicoPCR itself failed on the sample's read-level search (`an error of insilicoPCR in its read-level search`: please report it, with `log.txt`, which holds its trace). Such a sample is in no other section: nothing was run on it, or, in the last case, nothing of it is reported. See [Input check](Running-Analyses#input-check) |
| Samples by assay | One row per sample, one column per assay, and in each cell the outcome with the product size in bp. Samples without any product are listed too. Each column head gives the number of positive samples. Click a cell to list its amplicons |
| By assay | Per assay: the sizes it declares, how many samples are positive, and their names |
| All amplicons | Every row of the TSV, with a filter box. Since 2.0 it shows each primer's Tm on its site (`Tm F/R (°C)`) and the probe's (`Probe Tm (°C)`). The size check of a row has the colour of its outcome in the grid. Since 3.0, that of a product of one primer alone is a grey word in a light grey outline, without the tick and the colour of a product at its target: its size is what `SizeCheck` says, and the product is not the assay's. Since 3.0, a row that other assays of its reaction make too is tagged `also <assay>` (see [A product listed under another assay](#the-calls)) |
| Read-level evidence | FASTQ input only: products called from reads (whole or extended), minority products, and products seen in too few reads to be reported |
| Why no product | Since 2.0, only when the run has such a row: an assay that gave no product in a sample, or a product its probe does not detect, or whose product is listed under another assay of its reaction. The oligo without an accepted site, its best site, its Tm, and the rule it fails, as in [`no_product.tsv`](#assays-without-a-product) |
| Primers at contig ends | FASTA input only (since 0.15.0): assays with no product of their primer pair whose primers point off the ends of two contigs, or both ends of one, with the smallest product joining them would give. See [Limitations](Limitations#assemblies-fasta) |
| Run details | Version, date, input, primer file, the assays sharing a reaction (`mix=`), every setting that decides the results, and the versions of the tools used (`Tools`), as in `log.txt` |

The outcome of a sample for an assay uses the [product sizes declared in the primer file](Primer-FASTA-Format#declaring-product-sizes-optional), when there are any:

| Mark | Outcome | Meaning |
|---|---|---|
| Solid green, `✓` | Target size | A product of the assay's primer pair, of the size the assay is designed to give (`size=`). This is the positive test |
| Solid blue | Amplified | A product of the primer pair of an assay that declares no size: the PCR is positive, and the size is for you to check |
| Amber outline, `≈` | Other known product | Only a product declared as another known size (`other=`) |
| Red dashed outline, `!` | Unexpected size | Only a product of a size the primer file does not declare |
| Dashed outline, `①` | One primer alone | Since 3.0. The assay's only products are made by one of its primers without the other: one primer on both strands where its site repeats inverted, or two variants of one primer facing each other ([`Pairing`](#pairing-and-source-columns) `one-primer`). A tube would give this band, and the amplicon table lists it; it is not the product of the assay's primer pair, and the sample is not positive for the assay. Before 3.0 it decided the cell by its size, as a product of the pair does. Beside a product of the pair, the pair decides and this one shows as `+1`. If the assay's probe does not detect it: **Probe not detected**. If the contig ends or the reads say more of the pair's product (**Primers at contig ends**, **Not checkable from reads**, the other FASTQ states), the cell shows that state, and its note says both. What to do: check its row, [`no_product.tsv`](#assays-without-a-product) for why the pair gave nothing, and whether the primer's site repeats inverted in your target, a weakness of the design worth noting |
| Dotted outline, `◔` | Minority product | FASTQ input, since 3.0: the product is listed, but the reads that hold it are under `--read-min-fraction` (default 30%) of the reads that could hold it. A product called from reads is listed when 2 reads or more hold it (`MINORITY_PRODUCT`); a product of the mini-assembly is listed whatever the number of reads that hold it whole, none or one included. The product is in the amplicon table with its support, and the cell shows its size; the assay is neither positive nor negative: a mixed or contaminated sample, or a locus of which only some copies match the assay. Up to 2.x such a product was not reported |
| Double outline, `3′` | 3' mismatch | Since 3.1: the assay's only products that count are made by primer sites that melt high enough, but of which one has a mismatch near its 3' end that the 3' rule refuses, kept up to `--3p-flag-penalty` (off by default since 3.1.1; 3 in 3.1.0) ([Amplicon Calling](Amplicon-Calling#the-flag-line---3p-flag-penalty-since-31)). The product is in the amplicon table with its penalty (`ThreePrimePenalty`), and the cell shows its size; the assay is neither positive nor negative: a reaction may make it late or weakly, or not at all. An assay whose primer file declares `3p=strict` is never in this state. Beside a product that counts, the cell keeps that product's outcome and its note names the flagged one. A product in hand, it decides the cell over what the reads or the contig ends say of a product the 3' rule would accept (`Seen in too few reads`, `Primers at contig ends`, ...), which its note adds after its own. A product of one primer alone whose site is a flagged one keeps the state **One primer alone**, its note saying so. The amplicon table shows such a product with its size only (no tick, no green) and a tag `3' mismatch (penalty)`, which the filter box finds |
| Dotted outline, `?` | Seen in too few reads | FASTQ input: a complete amplicon is in one read only, too few to report (`WEAK_READ_SUPPORT`) |
| Dashed outline, `⇄` | Not confirmed by read pairs | FASTQ input: extended reads hold a product, but the read pairs do not confirm it; not reported (`EXTENSION_NOT_SUPPORTED_BY_PAIRS`, `EXTENSION_THROUGH_UNRESOLVED_REPEAT`) |
| `◇` | Primers at contig ends | FASTA input: no contig holds a product of the assay's pair that counts (none, or only ones its probe does not detect), but the primers point off the ends of two contigs, or both ends of one, and joined they would give one within `--max-length`. Neither positive nor negative: the assembly may break inside the product, or the sequence may be circular. Check with a more complete assembly, or with the reads |
| `○` | Not checkable from reads | FASTQ input: both primers are in the reads and no product was found, but the reads could not have shown one: with `--read-extension off`, a product of the declared size is longer than a read or merged pair could hold; or the reads extended from the primers loop in a tandem repeat on the way to the product (`EXTENSION_IN_TANDEM_REPEAT`, since 0.15.3). Not a reliable negative; rerun with the [read extension](#read-extension-products-longer-than-a-read) on, or confirm on an assembly (of long reads, for a repeat) or by PCR |
| `⊘` | Probe not detected | A product was found, but its probe has no accepted site in it (since 3.0): the assay does not detect it. Negative for the assay; the cell shows the product's size beside the mark, and the product is in the amplicon table. See [Probe detection column](#probe-detection-column) |
| `·` | No product | |
| `◐` beside the size | A primer binds only partly | Added to any of the outcomes above when every product that decides it has a primer with unaligned 5' bases. The product is reported as usual; whether such a primer anneals in a reaction is for you to judge from the [primer binding columns](#primer-binding-columns) |

A positive PCR is not always a positive test: only a product of the assay's primer pair (never one that a primer makes alone, since 3.0) and of the target size is counted as positive for
an assay that declares one. Products of other sizes are never hidden. They are marked, and they are all in the amplicon table. Products that do not decide a cell show on it as `+N`: another size beside the target, a product of one primer alone beside one of the pair, or products beside an outcome that the reads or the contig ends decide (since 3.0). Outcomes are told apart by
shape and symbol as well as colour. A small dot on a mark means the product was called from reads rather
than from the mini-assembly.

## Consolidated report


The consolidated report is the primary summary table: one row per predicted amplicon that passed the [amplicon calling rules](Amplicon-Calling). A sample with no product has no row: [`samples.tsv`](#samples-file) lists every sample.

### File format

Since 1.0, every report has every column, in one order, whatever the primer file holds; a column that does not apply to a row is empty. The header line is the format:

```text
Sample	Assay	GenomeLocation	AmpliconSize	Contig	ContigDescription	ForwardPrimer	ReversePrimer	ForwardMismatches	ReverseMismatches	Forward3PrimeMismatches	Reverse3PrimeMismatches	Strand	Probe	ProbeLocation	ProbeSize	ProbeMismatches	Forward5PrimeUnpaired	Reverse5PrimeUnpaired	Pairing	Source	SizeCheck	ForwardTm	ReverseTm	ProbeTm	ProbeDetected	ReadsSupporting	ReadsInformative	Minority	ThreePrimePenalty	ReadsCountedOn
```

Before 1.0, the probe columns were there only when an assay of the primer file had a probe, and `SizeCheck` only when an assay declared a size, so the columns after them moved from one primer file to the next. Columns renamed in 1.0:

| Before 1.0 | Since 1.0 |
|---|---|
| `Gene` | `Assay` |
| `Contig Description` | `ContigDescription` |
| `ForwardPrimers` / `ReversePrimers` | `ForwardPrimer` / `ReversePrimer` |
| `Forward5PrimeUnaligned` / `Reverse5PrimeUnaligned` | `Forward5PrimeUnpaired` / `Reverse5PrimeUnpaired` |

`Pairing` and `Source` are new in 1.0. `ForwardTm`, `ReverseTm` and `ProbeTm` are new in 2.0, after `SizeCheck`: the columns of 1.x keep their places. The application still reads reports written before 1.0, under their old column names (**Open Previous Run**, the gel).

What a script can rely on:

- The file is UTF-8 without a byte-order mark; every line ends in LF (`\n`), on every system; the cells of a line are separated by tabs; the first line is the header.
- A tab or a line break in a value (a FASTA header's description may hold one) is written as a space.
- A cell a spreadsheet would take for a formula (it starts with `=` or `@`, or with `+` or `-` and is not a number: a contig description `=HYPERLINK(...)`, a sample file named `-ctrl.fasta`) is written after an apostrophe, since 0.15.3: `'-ctrl`. Excel and LibreOffice then show the text as it is, where they showed `#NAME?`, or a link to follow. A value that starts with an apostrophe followed by such text gets one more (`'-a` is written `''-a`). To read a cell back, take off a leading apostrophe when the rest of the cell would itself be written after one; the program's own readers (the gel, **Open Previous Run**) do so. A strand `-` and a number such as `-5` are written as they are.
- A value that starts and ends with a double quote (a file named `"isolate 7".fasta`) is quoted as a spreadsheet quotes it: between double quotes, each of its own doubled (`"""isolate 7"""`). To read such a cell back, take off the outer quotes and make each doubled quote one.
- The rows are in this order: by sample name, compared as Java compares strings (character by character, case-sensitive: `ISO2` before `iso1`, and `iso10` before `iso2`); within a sample, first the products found on its sequences (an assembly's contigs, or the mini-assembly of reads), assay by assay in name order, each assay's products in the order they are found (its designed products before those of one primer alone; its primers in primer-file order, a degenerate primer's variants in [their order](Primer-FASTA-Format#degenerate-bases), then the order the sites are found in: not by position), then the products of two assays that share a reaction (`mix=`); then, for reads, the products called from reads, then those called by extending reads. The same data and settings give the same order on every run.

### Standard PCR mode columns

| Column | Meaning |
|---|---|
| `Sample` | Sample name (from the input file name) |
| `Assay` | Assay name (primer ID without the `-F`/`-R`/`-P` suffix); for a product of two assays that share a reaction (`mix=`), their names joined by `+` (`stxQ+toxA`), since 0.15.3 |
| `GenomeLocation` | 1-based start-end of the product on the contig; on a circular sequence, a product across its origin starts after it ends (`1780-279`, since 0.15.3) |
| `AmpliconSize` | Product length in bp: both primers in full and the template between their 3' ends. It can differ from the span of `GenomeLocation`: by the length of an insertion or deletion inside a primer site, where a primer runs off a contig's start (the location then starts at 1), and round a circle's origin, where the location starts after it ends (see [Amplicon Calling](Amplicon-Calling)) |
| `Contig` | Contig/sequence ID the product sits on |
| `ContigDescription` | Free text from the contig FASTA header; for a product called from reads, how the reads support it (below) |
| `ForwardPrimer` / `ReversePrimer` | Primer IDs that formed the pair, as the primer file gives them (up to 2.x a degenerate primer's ID was followed by `_n`, the number of the sequence found; since 3.0 it is the oligo's own). Since 0.15.3 they can name one role twice (`toxA-F` and `toxA-F`: a product of one primer alone, at an inverted repeat) or two assays (a product of two assays in one reaction); the first is then the primer on the plus strand, and `Pairing` says which it is. The HTML report tags such a product **one primer** or **two assays**, and says why in the cell's hover text. See [Amplicon Calling](Amplicon-Calling#stage-2-amplicon-calling) |
| `ForwardMismatches` / `ReverseMismatches` | Mismatches + indels for each primer, for information: since 2.0 the site's Tm decides, not this count (see [Tm columns](#tm-columns)). Every base of the primer is compared with the template, to its 3' end; a 3' base beyond the end of a contig or read counts too. Unpaired 5' bases are not included (see [Primer binding columns](#primer-binding-columns)) |
| `Forward3PrimeMismatches` / `Reverse3PrimeMismatches` | Number of imperfections within the 3'-end window (default last 5 bases) |
| `Strand` | `+` when the forward primer matched the plus strand; `-` when the assay matched the reverse strand |

### qPCR/probe columns

After `Strand`, in every report since 1.0 (before, only when at least one assay in the primer file defined a `-P` probe), and empty on a row without a probe:

| Column | Meaning |
|---|---|
| `Probe` | Probe ID. When the probe binds twice inside a product, the row shows the site with the fewest mismatches, then the one nearest the product's start (since 0.15.3) |
| `ProbeLocation` | 1-based start-end of the probe on the contig (across a circle's origin, as for the product) |
| `ProbeSize` | Length of the probe match |
| `ProbeMismatches` | Mismatches + indels in the probe alignment. Each sequence a degenerate probe stands for is searched; a product has one row, with the sequences of primers and probe that match best (since 0.15.2 on contigs, as on reads since 0.13.0; before, on a contig, each sequence that hit gave its own row) |

Probe-less assays in the same run keep these columns empty.

### Probe detection column

Since 3.0, last in the file (the columns before it keep their places); `ThreePrimePenalty` since 3.1, after them; `ReadsCountedOn` since 3.2, last:

| Column | Meaning |
|---|---|
| `ProbeDetected` | `yes`: the probe has an accepted site entirely within the product. `no`: it has none there. Empty for an assay without a probe |
| `ReadsSupporting` | Since 3.0, for a product called from reads (`Source` `reads`): the reads or read pairs that hold it; since 3.2, with those that hold it but for sequencing errors (see [Read-level calls](#read-level-calls)). Also for a product of the mini-assembly that a read or a merged pair holds whole: the reads that hold this version of it (with an accepted site of its probe or without, as the contig has it), all its sizes within 10 bp counted together as one product. It is `0` when no read holds this version and 2 reads or more hold the other one, at a size no shorter than the contig's. Empty for any other product: one of an assembly given as input, one found by read extension, one of the mini-assembly that no read holds whole in either version (as one longer than a read) or whose other version a single read holds, and one of the mini-assembly made by one primer alone or by the primers of two assays (`Pairing` `one-primer` or `two-assays`). Not for a product of the mini-assembly that the 3' rule alone refuses (`ThreePrimePenalty`, since 3.1): the reads keep the 3' rule without the flag line, and would count another product |
| `ReadsInformative` | Since 3.0, for the same products: the reads that could have held the product (see [Read-level calls](#read-level-calls)). Empty for any other product |
| `Minority` | Since 3.0: `yes` for a minority product: the reads that hold it are under `--read-min-fraction` of the informative reads. It is a product called from reads, which at least 2 reads hold, or a product of the mini-assembly that has the reads' counts (see `ReadsSupporting`), whatever the number of reads that hold it (none or one included). It is listed with its support and does not make its assay positive; up to 2.x it was not reported. Empty otherwise. **A script that counts the rows of an assay as its positives must read this column too** |
| `ThreePrimePenalty` | Since 3.1: for a product whose primer site the 3' rule refuses and the flag line keeps (`--3p-flag-penalty`), the 3' penalty of that site (the higher of two): the site melts high enough, the 3' rule alone refuses it. The product is listed and does not make its assay positive (call `three-prime`). Empty otherwise. **A script that counts the rows of an assay as its positives must read this column too** |
| `ReadsCountedOn` | Since 3.2: what `ReadsSupporting` and `ReadsInformative` were counted on: `product` when they count the reads that hold the whole product, or could have (a product no longer than the reads); the only value in 3.2, others may come. Empty for a product without counts |

**A product whose probe does not detect it is reported, with `no`.** Up to 2.x such a product had no row: the report could not tell "no product" from "a product the probe misses". The product is what the primers make in the tube; the assay is still **not detected** in that sample: it stays in [`no_product.tsv`](#assays-without-a-product) with the probe's reason (also when the sample holds the same product with its probe as a minority product), and the HTML report does not count it as positive (its cell shows `⊘`, **Probe not detected**, with the product's size, and its hover text says `Not detected: a product was found, but its probe has no accepted site in it.`; the products table tags the probe `(not detected)`). On the [gel](Synthetic-Gel-Visualizer) it has a band, in a colour of its own with a legend entry, **Probe not detected**.

- **A script that counts the rows of an assay as its positives must read this column**: a row with `no` is a product, not a detection. The [calls](#the-calls) of `results.json` give the answer for each sample and assay without counting rows. The `Products` count of [`samples.tsv`](#samples-file) includes these products too.
- On a `no` row, `Probe`, `ProbeLocation`, `ProbeSize`, `ProbeMismatches` and `ProbeTm` give the probe's best rejected site within the product, the one that melts highest. The search keeps the probe's best place in each stretch between two primer sites that face each other, and the best few of the sample; when none of them lies whole in this product, `Probe` names the probe and the other four are empty.
- **From reads.** A product called straight from the reads of a read set ([read-level calls](#read-level-calls)) has a row for each version of it that the reads hold: with an accepted probe site (`yes`), and without one (`no`). Each version is counted on the reads that hold it, and those alone, against the same informative reads: 6 reads with the probe and 15 without, of 21, give `yes` with 6 of 21 and `no` with 15 of 21. Each version needs at least 2 reads to be listed, and is a minority product under `--read-min-fraction`, like any product called from reads. The assay is detected when the version with the probe counts; a few reads without the probe beside it (a sequencing error in the probe's site, or a few copies that differ) are then a minority product, and the assay stays positive. A product without its probe never makes its assay positive. The `no` row is that of a read without the probe, and gives the probe's best place in that read. A version the mini-assembly already reports is not repeated: the contig's row has the same counts. The reads and the contigs therefore list the same versions of a product that 2 reads or more hold, with the same counts, in a reaction of several assays (`mix=`) too. The contigs may list more: a contig is listed whatever the number of reads that hold its version, 0 or 1 included, and the reads never list a version that 0 or 1 read holds.
- **By read extension.** A product found by [read extension](#read-extension-products-longer-than-a-read) is detected (`yes`) when the extended reads that hold it with an accepted probe site are enough to close it (2 seeded from one primer). When they are not, but those that hold it are, with the probe or without, it is the product all the same: closed, checked against the read pairs, and reported with `no`; its row, that of an extended read, gives the probe's best place in it. It is not added when the mini-assembly or the reads report the product without its probe already.
- **In the FASTQ diagnostics** such an assay has the status `PRODUCT_NOT_DETECTED`, which says where the product is held, in place of a status that says no complete amplicon was found, or that a primer is missing from the reads (`PARTIAL_BAIT`). A status that says something else of the reads (a product called, withheld, or one of another size than the product without its probe, which the reads could not have shown) stays, and its `ReadDetail` adds where the product without its probe is held. When the reads hold two versions of the product, `ReadDetail` starts with `with its probe,` and then gives the version without the probe. This happens with `MINORITY_PRODUCT` (e.g. 3 of 12 reads with the probe, 9 without), `WEAK_READ_SUPPORT` (1 read with the probe) and `CALLED_FROM_READS` (most reads with the probe, a few without, which are listed as a minority product). In a reaction of several assays (`mix=`), the product may be in the report under another assay, whose probe detects it.

### Primer binding columns

After the probe columns:

| Column | Meaning |
|---|---|
| `Forward5PrimeUnpaired` / `Reverse5PrimeUnpaired` | Bases at the primer's 5' end that do not pair with the template: among its first 5, the mismatches and indels; and every primer base beyond the end of a contig or read, however many. Named `Forward5PrimeUnaligned` / `Reverse5PrimeUnaligned` before 1.0 |

These bases are **not** counted in the mismatch columns; differences past them are. A row can therefore show
`0` mismatches for a primer whose first bases do not pair. Whether such a site is accepted is for its Tm to say
(since 2.0; in 1.x, `--5p-truncation` let up to 5 such bases through, whatever the primer's length): 5'
bases that do not pair lower the Tm, and a 17-base primer held by its last 9 bases melts far below 55 °C and is
rejected, while a 22-mer designed at 60 °C with 2 unpaired 5' bases usually still reaches it.

Compare the number with the primer's length, and see `ForwardTm` / `ReverseTm`. The
HTML report gives both numbers (`20 of 22 bases`) and marks such products with `◐`.

### Pairing and source columns

Since 1.0, after the primer binding columns (before, only the primer IDs and the wording of `ContigDescription` told these apart):

| Column | Meaning |
|---|---|
| `Pairing` | How the primers came together: `designed` (an assay's forward primer with its reverse primer), `one-primer` (one role twice: a product of one primer alone) or `two-assays` (primers of two assays that share a reaction, `mix=`). **A script that counts the rows of an assay as its positives must read this column**: a `one-primer` row is a product of the tube, not of the assay's pair, and does not make the sample positive for the assay (since 3.0). See [Amplicon Calling](Amplicon-Calling#stage-2-amplicon-calling) |
| `Source` | What the product was called on: `assembly` (a contig of an assembly given as input), `mini-assembly` (a contig of the mini-assembly of a FASTQ sample's baited reads; `assembly` before 2.1), `reads` (a read or merged pair: a [read-level call](#read-level-calls)) or `extension` (an extended read: a [read-extension call](#read-extension-products-longer-than-a-read)) |

### Size label column

After `Source` (the last column before 2.0, which added the [Tm columns](#tm-columns) after it). It is filled for the assays that [declare product sizes](Primer-FASTA-Format#declaring-product-sizes-optional) in the primer file (before 1.0 the column was there only when at least one assay declared a size):

| Column | Meaning |
|---|---|
| `SizeCheck` | `target`: a product of the size the assay is designed to give (`size=`); for a `one-primer` row this is its size alone, not the assay's product (see `Pairing`). `other`: another product it is known to give (`other=`). `unexpected`: a size the primer file does not declare. Empty for an assay that declares nothing, and for a product of two assays |

The label is information only. Every product is reported whatever its size, with or without a declaration; an `unexpected` row is a product a real PCR would amplify too.

### Tm columns

Since 2.0, after `SizeCheck`. Each oligo's Tm on its site, in °C with one decimal, as the [Tm rule](Amplicon-Calling#tm-on-the-template---anneal-temp---tm-margin) worked it out: Primer3's thermodynamic alignment of the oligo with the template under it, in the reaction the run assumes (`--na`, `--mg`, `--dntp`, `--oligo-conc`). Every reported site reaches its assay's annealing temperature (`--anneal-temp`, or the assay's [`ta=`](Primer-FASTA-Format#annealing-temperature-optional)) less `--tm-margin`: 55 °C by default.

| Column | Meaning |
|---|---|
| `ForwardTm` / `ReverseTm` | Tm of the forward and reverse primer on their sites |
| `ProbeTm` | Tm of the probe on its site; empty for a row without a probe |

A site's Tm is usually at most the oligo's Tm on a perfect match, which the run's messages and `log.txt` list (a mismatched or unpaired end base can stack on the duplex and melt a little higher). In the five-isolate example, every site is a perfect match:

```text
Sample      Assay  AmpliconSize  SizeCheck   ForwardTm  ReverseTm  ProbeTm
isolate_01  stxQ   118           target      59.6       59.4       65.0
isolate_01  toxA   312           target      59.7       61.3
```


### Circular sequences

Since 0.15.3, a circular sequence is searched as a circle: a PCR on a plasmid, a mitochondrial genome or a complete chromosome makes the product across its origin, which on the sequence as written is in two pieces, at its two ends. A sequence is circular when

- its FASTA header says so: `circular=true` (Unicycler, Flye, Bakta) or `[topology=circular]` (NCBI's submission tools), in the description after the ID;
- or it is a contig of the FASTQ-mode mini-assembly, of 100 bp or more, that closes on itself: one Tadpole calls a `self-loop`, or one whose end repeats 12 or more of its first bases. Tadpole writes a circle with some of its first bases again at its end, 2 or k - 1 of them on a self-loop; the circle is the contig without them.

A sequence whose header says it is circular is searched as a circle whatever its length.

A product across the origin is reported with its location starting after it ends: on a 3,000-bp plasmid, `2901-100` is 2,901 to 3,000 then 1 to 100, 200 bp. A primer or probe site across the origin is found whole. In the per-sample table of sites (`sites/<sample>.tsv`) such a site ends past the sequence's length (`2989-3012` on a 3,000-bp circle): its positions go on past the origin, where the report gives them on the circle (`2989-12`). A circle is never in the HTML report's *Primers at contig ends* (`◇`): it has no ends.

The mini-assembly builds its contigs on one thread, since 0.15.3: built on several, its contigs differed between runs of the same reads (a circle written from another point, contigs numbered otherwise, now and then one lost or joined), and so did the report. Its k-mers are still loaded on every thread (Tadpole's `buildthreads=1`, with `ways=31`): the same contigs as on one thread throughout. On 9.7 million baited reads it takes 112 s (305 s on one thread throughout, 43 s on 16 threads throughout, with contigs that varied).

## Samples file

Since 1.0, every report has beside it `samples.tsv` (`report_samples.tsv` up to 2.x): one line per sample of the run, analysed or left out. A sample with no product has no row in `report.tsv`; this file, or the `samples` and `calls` of [`results.json`](#results-as-one-document), is where a script finds it, as a negative. Before 1.0 only `QAlog.txt` listed the samples.

| Column | Meaning |
|---|---|
| `Sample` | Sample name |
| `Status` | `analysed`, or `not-analysed`: a sample left out (a faulty input file, long reads, a name shared with another sample; `Reason` says which; see [Input check](Running-Analyses#input-check)) |
| `Input` | `assembly` or `reads` |
| `Files` | The sample's file names (not their folders), joined with `; ` |
| `Products` | The number of products the sample has in `report.tsv` (rows of one assay at one place count once), those their probe does not detect included (`ProbeDetected` `no`, since 3.0): `0` for an analysed sample with no product. Empty for a sample not analysed, which is neither positive nor negative |
| `Detected` | Since 3.0: the number of those products that count: their probe detects them (or their assay has no probe), they are not minority products, they are not made by one primer alone (`Pairing` `one-primer`), and no primer site of them is one the 3' rule alone refuses (`ThreePrimePenalty`, since 3.1). A product of two assays counts here, as does one of another size than its assay's target: `Detected` above 0 does not say the sample is positive for an assay; the calls of [`results.json`](#the-calls) and the HTML report's grid do. A sample with `Products` above 0 and `Detected` 0 is positive for no assay. Empty for a sample not analysed |
| `Reason` | For a sample not analysed, what is wrong with its files, as in the warning (several joined with `; `); empty otherwise |

The lines are sorted by sample name, in the order of `report.tsv`. The file is written as `report.tsv` is: UTF-8 without a byte-order mark, LF line ends, tabs between cells, and its cells written the same way ([File format](#file-format)).

## Assays without a product

Since 2.0, every report has beside it `no_product.tsv` (`report_no_product.tsv` up to 2.x): for each sample, each assay that gave no product, and why. `report.tsv` lists what the reactions make; this file, what they do not, and the rule that decided it. The rules are the same for every assay, and an assay may give no product in silico because it is poorly designed, or because its published conditions differ from the run's: this file says which oligo fails, and by how much.

Since 3.1, with the flag line on (`--3p-flag-penalty` above `--3p-penalty`; off by default since 3.1.1), an assay whose products are all ones the 3' rule alone refuses (`ThreePrimePenalty` in `report.tsv`) is not in this file: its products are in the report, as for a minority product. (Its probe is, when it detects none of them; and, in a reaction of several assays, an assay whose flagged product is listed under another assay reads `its product is reported under ...; its own primer site there fails the 3' rule, kept by the flag line: a 3' mismatch, neither positive nor negative`.) A primer whose only accepted sites are such flagged sites, and which pair into no product, is named with the reason of its own best site, the one most like it, followed by `; its only accepted sites fail the 3' rule, kept by the flag line 3 (--3p-flag-penalty) as 3' mismatches, and give no product: the best melts at ...` (or, without a rejected site, `its only sites fail the 3' rule, ...`). A best site that fails the 3' rule within the flag line, its Tm too low too, says both (`... within the flag line 3 (--3p-flag-penalty): reaching the Tm needed, it would give a 3' mismatch, not a product that counts`).

FASTQ input, since 3.0: a [minority product](#read-level-calls) does not take an assay out of this file when the sample also holds the assay's product without its probe. The assay is then listed with the probe's reason, like any assay whose product its probe does not detect. An assay whose only products are minority products is not listed: it is neither positive nor negative, and `report.tsv` and the diagnostics give the counts.

| Column | Meaning |
|---|---|
| `Sample` | Sample name |
| `Assay` | Assay name |
| `Oligo` | The primer or probe with no accepted site (a degenerate oligo by its ID, with the best site of the sequences it stands for; of several primers of one role, the one that came closest). One row per such oligo. Empty when every oligo has a site but none pair into a product |
| `Reason` | Why, in words (below) |
| `BestSite` | The oligo's best site, as `contig:start-end(strand)`; empty when there is none. Since 3.0 it is the site most like the oligo, its own site where the sequence has one: the one that differs least from it (2 for a mismatch or an unpaired base, 3 for each base of an indel); of two that differ alike, the one that passes the 3' rule, then the higher Tm. It says why the assay fails on this target. When a site of another place passes the 3' rule and melts within 5 °C of `NeededTm`, the reason names it too, as `another site comes nearer to being accepted: it melts at 49.9 °C (contig:start-end(strand))`. The two are different questions: on primers' own sites degraded on purpose, the first order names the degraded site 93.5% of the time and an order by Tm 24 to 62% |
| `BestSiteTm` | Its Tm, °C; empty for none. One that would round to `NeededTm` without reaching it is shown 0.1 °C under it (49.98 °C is `49.9` when 50 °C is needed). A site that fails the 3' rule has its Tm too (since 3.1; empty up to 3.0), which can reach `NeededTm`: the reason then says the 3' rule alone refuses it |
| `NeededTm` | The Tm a site of the assay needs: `--anneal-temp`, or the assay's `ta=`, less `--tm-margin` |

The reasons:

- `no site reaches 55 °C; the best melts at 51.5 °C (2 mismatches and indels, 5 unpaired 5' bases)`: the oligo has sites, all too weak.
- `no site is accepted; the best fails the 3' rule, with a 3' penalty of 4, more than 0 (--3p-penalty) (1 mismatch or indel); it melts at 59.0 °C, so the 3' rule alone refuses it`: a primer whose site has a mismatched 3' end. Its other sites, if any, are chance matches. Since 3.1 the reason gives the site's Tm. With the flag line on (for example `--3p-flag-penalty 3`; off by default since 3.1.1) it also says why the line does not keep the site: above the line, ` and the flag line 3 (--3p-flag-penalty)` after `(--3p-penalty)`, `, and its assay declares 3p=strict`, `, not flagged: its 3' end runs past the end of the sequence`, or, within the line, `, within the flag line 3 (--3p-flag-penalty): reaching the Tm needed, it would give a 3' mismatch, not a product that counts` (its Tm is too low as well). Up to 3.0 it read `... more than 0 (--3p-penalty) (1 mismatch or indel)`.
- `...; its only accepted sites fail the 3' rule, kept by the flag line 3 (--3p-flag-penalty) as 3' mismatches, and give no product: the best melts at 53.1 °C (contig:1-18(+))` (since 3.1, with the flag line on): added after the reason of its own best site, for a primer whose only accepted sites are flagged ones that pair into no product. Without a rejected site to name, the row reads `its only sites fail the 3' rule, kept by the flag line 3 ...` and names the best flagged one.
- `no site: none was found` (up to 2.x: `no site: BLAST found no match`).
- for a probe, the first and the third read `no site between its primers' sites reaches 55 °C; ...` and `no site: none was found between its primers' sites` (since 3.0): a probe is looked for only between two sites of its primers that face each other, so the reason says nothing of a site it may have elsewhere in the sequence.
- `no site reaches 55 °C, and its Tm on a perfect match is 53.3 °C: it is unlikely to anneal at this temperature (lower the annealing temperature, --anneal-temp or the assay's ta=, or raise --tm-margin)`: the oligo itself is too short or too A/T-rich for the run's temperature, and its assay is unlikely to give a product in any sample. For a degenerate oligo, this is said only when every one of its sequences is below.
- with an empty `Oligo`: `every oligo has a site, but no forward and reverse site face each other on one sequence within 5000 bp (--max-length)`, with `with a probe site between them` for a probe assay. The distance reads `150 to 5000 bp apart (--min-length, --max-length)` or `at least 150 bp apart (--min-length)` when the run sets a shortest product.
- with an empty `Oligo`, for a probe assay whose probe was not looked for (since 3.0): `each primer has a site, but no forward and reverse site face each other on one sequence within 5000 bp (--max-length) (the probe is looked for between two such sites)`.
- for a probe, since 3.0: `the primers make a product, but the probe has no accepted site in it: its accepted sites lie elsewhere` (`the primers make a product in the reads, ...` for a product called from reads). The product is in `report.tsv` with `ProbeDetected` `no`.
- for a probe, since 3.0, FASTQ input: `no site reaches 55 °C in the product the reads hold (ProbeDetected no in the report); the best melts at 34.1 °C (5 mismatches and indels)`, with `BestSite` as `read:start-end` (the read or extended read is the `Contig` of the product's row in `report.tsv`); or `no accepted site in the product the reads hold (ProbeDetected no in the report)` when the probe has no place in it. The product is one called from the reads or by read extension, not on a contig of the mini-assembly; its primers are not listed, whatever the mini-assembly holds of them. When the mini-assembly holds a rejected site of the probe, the reason is the first of this list, about the mini-assembly's best site, which need not lie in the product the reads hold.
- any of the first two can end with `; another site comes nearer to being accepted: it melts at 49.9 °C (contig:start-end(strand))` (since 3.0): see `BestSite` below.
- with an empty `Oligo`: `its product is reported under a: the two assays share a reaction (mix=) and make it at the same place`: the assay did make its product, and `report.tsv` lists it once, under the other assay of its reaction (see [Primer FASTA Format](Primer-FASTA-Format#assays-in-one-reaction-multiplex)). For a product called from reads: `its product is reported under a: the two assays share a reaction (mix=), and their primers of the same sequences make it in the reads at the same size`. `log.txt` counts these apart from the assays without a product. Since 3.0 the grid's cell of such an assay, and its call in `results.json`, are decided from that product by the assay's own declared sizes, with a note saying where it is listed.

A reason ends with `; the report has a product of one of its primers alone` when `report.tsv` has, under the assay's name, a product of one of its primers without the other (`Pairing` `one-primer`) that its probe detects, or whose assay has no probe: a product of the tube, not the one the assay was designed for. Since 3.0, when such products are the assay's only ones, the grid shows **One primer alone**, not a positive, and the call in `results.json` is `one-primer`, unless the contig ends or the reads decide the cell ([the grid's legend](#html-report) says when). Beside a product of the assay's pair, that product decides. One its probe does not detect leaves the cell **Probe not detected**.

For a FASTQ sample, the reason is about the mini-assembly (`in the mini-assembly (the FASTQ diagnostics say what the reads show)`): see the [diagnostics file](#diagnostics-file) for what the reads show.

From the five-isolate example (`isolate_03` lacks the `stxQ` target; columns `BestSite`, `BestSiteTm`, `NeededTm` left out):

```text
Sample      Assay  Oligo   Reason
isolate_03  stxQ   stxQ-F  no site reaches 55 °C; the best melts at 26.8 °C (6 mismatches and indels)
isolate_03  stxQ   stxQ-R  no site reaches 55 °C; the best melts at 10.2 °C (4 mismatches and indels, 2 unpaired 5' bases)
```

The probe has no row: it is looked for only between primer sites that face each other, and `isolate_03` has none.

The file is written as `report.tsv` is ([File format](#file-format)). To accept weaker sites, lower `--anneal-temp` (or the assay's `ta=`) or raise `--tm-margin`.

## Results as one document

Since 3.0, every run that finishes writes `results.json` beside its reports: the run's results in one file, for a program to read. **It is the contract.** Each of its lists but `calls` is the table of a TSV file, and the two are written from one table by the same code, so a script that reads `results.json` gets what the reports hold, without parsing a TSV cell or joining three files.

```json
{
  "schema": "insilicoPCR/results/2",
  "run": { "version": "3.2.0", "date": "2026-11-30T19:15:02Z", "settings": { "Threads (-t)": "8", "...": "..." } },
  "samples":  [ { "Sample": "isolate_01", "Status": "analysed", "Input": "assembly",
                  "Files": ["isolate_01.fasta"], "Products": 2, "Detected": 2, "Reason": null } ],
  "calls":    [ { "Sample": "isolate_01", "Assay": "stxQ", "Call": "target", "Group": "positive",
                  "Positive": true, "Products": 1, "Sizes": [118], "Note": null } ],
  "products": [ { "Sample": "isolate_01", "Assay": "stxQ", "AmpliconSize": 118, "ForwardTm": 59.6,
                  "ProbeDetected": true, "Minority": false, "...": "..." } ],
  "no_product":        [ ],
  "fastq_diagnostics": [ ]
}
```

| Member | What it holds |
|---|---|
| `schema` | The layout's name and number; see [what it promises](#what-the-schema-promises) |
| `run` | `version`: the version that made the run. `date`: when its reports were written, UTC to the second. `settings`: the settings the HTML report lists under **Run details**, label and value, both text. They are for people: their labels and wording may change, and which are there depends on the run (those of reads only with reads). The first three are the full paths of the input (the paths, a comma between, when several are given), the primer file and the output folder |
| `samples` | The rows of [`samples.tsv`](#samples-file), sorted by sample (as text is compared character by character: upper case before lower case) |
| `calls` | One row for each sample and assay of the primer file: what the sample shows for the assay. In no TSV file; see [the calls](#the-calls) |
| `products` | The rows of [`report.tsv`](#consolidated-report), in its order |
| `no_product` | The rows of [`no_product.tsv`](#assays-without-a-product): by sample, then assay, then oligo (forward, reverse, probe) |
| `fastq_diagnostics` | The rows of [`fastq_diagnostics.tsv`](#diagnostics-file), in its order: by status (`CALLED_FROM_READS`, `CALLED_BY_EXTENSION`, `MINORITY_PRODUCT`, `WEAK_READ_SUPPORT`, `NOT_IN_READS`, `NOT_CLOSED_BY_EXTENSION`, `EXTENSION_IN_TANDEM_REPEAT`, `EXTENSION_NOT_SUPPORTED_BY_PAIRS`, `EXTENSION_THROUGH_UNRESOLVED_REPEAT`, `PARTIAL_BAIT`, `PRODUCT_NOT_DETECTED`), then sample, then assay. Empty for a run without reads |

The file is UTF-8 without a byte order mark, its lines end in LF, and characters outside ASCII are written as they are (`°C`): open it as UTF-8 (`open(path, encoding="utf-8")` in Python, where Windows would otherwise guess another encoding).

**Which runs write it.** Only a run that finishes. One that fails, or is stopped from the application, leaves no `results.json` and no reports; one that is killed (Ctrl-C, `kill`, a scheduler) leaves what it had written, which may be reports without `results.json`, or a `results.json.part` cut short. It is written just before [`run.json`](#manifest), and both just before the record at the head of `log.txt`, which is what marks a run finished. A folder that holds `results.json` and no `log.txt` with a line starting `Consolidated report:` is that of a run killed as it ended, and is not to be read.

**Fields and values.** In the four lists that are TSV files, a row is an object whose fields are the TSV columns, under the same names and in the same order: the columns documented on this page are the fields. The values are typed:

| In the TSV file | In `results.json` |
|---|---|
| A count or a size: `AmpliconSize`, `ForwardMismatches`, `ReverseMismatches`, `Forward3PrimeMismatches`, `Reverse3PrimeMismatches`, `ProbeSize`, `ProbeMismatches`, `Forward5PrimeUnpaired`, `Reverse5PrimeUnpaired`, `ReadsSupporting`, `ReadsInformative`, `ThreePrimePenalty` (`report.tsv`); `Products`, `Detected` (`samples.tsv`); `ReadsWithForward`, `ReadsWithReverse`, `ReadsWithProbe`, `CheckableLength` (`fastq_diagnostics.tsv`) | A whole number, or `null` where the cell is empty (`ReadsSupporting` of a product of an assembly, `ProbeSize` without a probe, `Products` of a sample not analysed) |
| A temperature, in °C: `ForwardTm`, `ReverseTm`, `ProbeTm` (`report.tsv`); `BestSiteTm`, `NeededTm` (`no_product.tsv`) | A number, as written (`59.6`, `55.0`), or `null` where the cell is empty |
| `ProbeDetected`: `yes`, `no`, or empty for an assay without a probe | `true`, `false`, or `null` |
| `Minority`: `yes` or empty | `true` or `false` |
| `Files`: the sample's files, joined with `; ` | A list of the names, each whole (a name that itself holds `; ` reads as two in the TSV cell, and is one here) |
| Every other column, places among them (`GenomeLocation`, `ProbeLocation`, `BestSite`) | Text; an empty cell is `null` |

The text is the run's own, not a TSV cell's: a name a spreadsheet would take for a formula has no apostrophe before it, a text between quotes is not quoted again, and a tab or a line break in a contig's description is kept, where the TSV cell has a space.

### The calls

`calls` answers "what does this sample show for this assay?" for every sample and every assay of the primer file, the negatives and the samples left out too. For a sample analysed, a row is the cell of the grid of the [HTML report](#html-report). The rows are sorted by sample, then assay (as text is compared character by character: upper case before lower case).

| Field | What it holds |
|---|---|
| `Sample`, `Assay` | The pair |
| `Call` | What the sample shows for the assay, one of the values below |
| `Group` | How the call counts: `positive`, `other-size`, `withheld`, `undetermined`, `negative`, or `not-analysed` |
| `Positive` | The plain answer, where there is one: `true` for a call of the group `positive`, `false` for one of the group `negative`, `null` for every other, which is neither |
| `Products` | How many products the sample has for the assay, whatever they count for: one product is one place, as [`samples.tsv`](#samples-file) counts. `null` for a sample not analysed |
| `Sizes` | Every size behind the grid's cell, each once, smallest first: the sizes of the products that decide the call. For `not-detected`: those of the pair's products that the probe does not detect (those of one primer alone when the pair has none). For `one-primer`: those of the products of one primer alone that the probe detects, or all of them for an assay without a probe. The cell itself shows two at most. Empty when no product decides the call (a call the reads or the contig ends decide); `null` for a sample not analysed |
| `Note` | What the grid's cell adds (why a product is withheld, what the reads show, where a product is listed that another assay of the reaction makes too), or `null` |

| `Call` | `Group` | Meaning | In the grid |
|---|---|---|---|
| `target` | `positive` | A product of the assay's primer pair, of the size the assay declares as its target | Target size |
| `amplified` | `positive` | A product of the primer pair of an assay that declares no size | Amplified |
| `other` | `other-size` | Only a product declared as another known size (`other=`) | Other known product |
| `unexpected` | `other-size` | Only a product of a size the primer file does not declare | Unexpected size |
| `one-primer` | `other-size` | Only products that one of the assay's primers makes alone, whatever their size: not the product of its pair | One primer alone |
| `minority` | `withheld` | Minority products (held by under `--read-min-fraction` of the reads that could hold them), and none that counts | Minority product |
| `three-prime` | `withheld` | Since 3.1: products whose primer sites melt high enough but which the 3' rule alone refuses (a flagged site, `--3p-flag-penalty`), and none that counts | 3' mismatch |
| `inconclusive` | `withheld` | A complete amplicon in one read only, not reported | Seen in too few reads |
| `unconfirmed` | `withheld` | Extended reads hold a product that read pairs do not confirm, not reported | Not confirmed by read pairs |
| `across-ends` | `undetermined` | No product of the assay's primer pair that counts on any one contig, but the primers point off contig ends: one could span them | Primers at contig ends |
| `unchecked` | `undetermined` | No product, and the reads could not have shown one: one of the declared size is longer than they can hold, or the extended reads loop in a tandem repeat | Not checkable from reads |
| `not-detected` | `negative` | Products, none of which its probe detects | Probe not detected |
| `none` | `negative` | No product | No product |
| `not-analysed` | `not-analysed` | The sample was left out of the run (a faulty file, long reads, a name shared with another sample: nothing was run on it; since 3.1.2, an error of insilicoPCR in its read-level search: nothing of it is reported) | not in the grid |

A script that needs a yes or a no reads `Positive`, and treats `null` as no answer. `false` means that no product was found (`none`), or only products their probe does not detect (`not-detected`). One that needs more reads `Group`, or `Call`: `withheld` is a product seen and not counted, `undetermined` a product the run could not have shown, `other-size` a product that is not the assay's target: of another size, or made by one primer alone.

**A product listed under another assay.** Assays of one reaction (`mix=`) whose primers make the same product have it listed once in `report.tsv`:

- a product of their primer pairs, when no probe tells the assays apart (none, or the same one): under the first of them by name;
- a product that one primer makes alone, whatever their probes: under the assay whose probe detects it (or that has no probe), then the first by name. This is so for a primer the assays share, and for a primer of one assay that makes, alone, the molecule that is another assay's designed product (then listed as that assay's product).

The other assays made it too. Since 3.0, the call of each, and its cell in the page's grid, is decided from that product together with any product listed under its own name:

- **by its own declared sizes**: a product at the first assay's target size is `unexpected` for an assay that declares another size, and `amplified` for one that declares none;
- **by what its own probe says of it**: an assay whose probe has no site in a shared product of one primer alone is `not-detected`.

Before 3.0 the cell read "No product". Its `Note` says where the product is. When all its products are listed elsewhere it starts `Reported under <assay>.` (several names are joined by ` and `, in the order of their names). When it has products under its own name too, the note holds `1 more product is reported under <assay>.` (or `2 more products are reported under …`), after what the cell says. The page explains this once, above the grid. A click on the cell lists its own rows and the shared ones, and a shared row is tagged `also <assay>` in the amplicon table: it is listed under the other assay's name, with that assay's size check.

[`no_product.tsv`](#assays-without-a-product) does not change: it says where a product is listed only for a product of the primer pair, when the assay's own pair has no product under its name that its probe detects. Such an assay can be positive in the grid from another product.

**Products of two assays.** When the primers of two assays of one reaction (`mix=`) make a product together, the grid of the HTML report has a column for it (`A+B`). That is no assay of the primer file, and `calls` has no row for it: the product is in `products`, with [`Pairing`](#pairing-and-source-columns) `two-assays` and the two names joined in `Assay`, and it counts for neither assay's call. `samples.tsv` does count it among the sample's products, so the `Products` of a sample's calls can add up to fewer than its `Products` there; or to more, when a product is listed under another assay of its reaction: it counts in both assays' calls, and once in `samples.tsv`.

```python
import json
with open("results/results.json", encoding="utf-8") as file:
    results = json.load(file)
assert results["schema"] == "insilicoPCR/results/2"
for call in results["calls"]:
    print(call["Sample"], call["Assay"], call["Call"], call["Positive"], sep="\t")
```

With pandas, `pandas.DataFrame(results["calls"]).pivot(index="Sample", columns="Assay", values="Call")` gives the grid as a table.

### What the schema promises

`insilicoPCR/results/2` names the layout (since 3.2; `insilicoPCR/results/1` in 3.0 and 3.1: `ReadsSupporting` now also counts the reads that hold a product but for sequencing errors, and `ReadsCountedOn` was added). Under the same number:

- a field, a list or a member may be **added**: a script ignores those it does not know;
- a **value** may be added to a field that holds one of a few (`Call`, `Group`, `Status`, `Input`, `Pairing`, `Source`, `SizeCheck`, `ReadsCountedOn`, the `Status` and `Assembly` of the diagnostics): a script takes a `Call` it does not know by its `Group`, a `Group` it does not know as no answer, and any other value it does not know as one it has no rule for, not as an error;
- the **wording** of what is written for people may change: `Reason`, `Note`, `ReadDetail`, `AssemblyDetail`, `ContigDescription`, and the labels and values of `run.settings`.

A field renamed, removed or given another meaning, the type of a value changed, or the order of a list's rows changed, changes the number. Compare `schema` as a whole (`insilicoPCR/results/2`).

**What is not in it.** The assays themselves (their primers' sequences, their declared sizes, their reactions) are in the primer file, whose checksum [`run.json`](#manifest) gives; a product's `SizeCheck` says what its size is for its assay. Each oligo's Tm on a perfect match, and the run's warnings, are in `log.txt`.

## Manifest

Since 3.0, every run that finishes writes `run.json` beside its reports: what the run was made on, with what, and the files it wrote. It describes the run; the program decides nothing from it.

| Member | What it holds |
|---|---|
| `schema` | `insilicoPCR/run/1`, with the same promise as that of `results.json`: members and values of `status` may be added under the same number, and `settings` and `tools` are text for people |
| `version`, `date` | The version that made the run, and when its reports were written: the same `date` as in `results.json` |
| `command` | The arguments of the command line, a list, as they were given (relative paths as typed, without the program's own name); `null` for a run of the application |
| `settings` | The run's settings, as in `results.json`: for people |
| `tools` | The programs the run used and their versions, as one text (`BBTools 40.06, Java 25.0.5.1+2-LTS (Eclipse Adoptium), Tadpole assembling as up to 40.05 (assemblydefaults=f)`; the last part since 3.1.1, when the program gives Tadpole that option) |
| `primers` | The primer file: its full `path`, its `size` in bytes, when it was last `modified`, and its `sha256` (lower-case hexadecimal, of the file's bytes: of the compressed file when it is gzipped), all taken as the run read it. The primer file decides every result: its checksum says which one a run used, whatever became of the file since |
| `inputs` | The inputs given (`-i`), as full paths: a list, of one or more (several since 3.0), in the order given |
| `samples` | Each sample: its `name`, its `status` (`analysed` or `not-analysed`), and its `files`, each with its full `path`, its `size` and when it was last `modified`. They are as the files were when the run ended, not when it read them. No checksum: a set of reads is tens of gigabytes, and reading it once more would cost minutes a sample. The samples analysed come first, in the order they were run, then those left out |
| `outputs` | The files the run wrote, in the order it wrote them (its reports, its gel pictures, `results.json`, then its tables of sites), each by its `path` in the run's folder (with `/`), its `size` and its `sha256`: a copy of the folder can be checked against it. `log.txt` is listed last with `size` and `sha256` `null`, since the run's messages are added to it as the run ends; a script that checks the folder skips it. Not listed: `run.json` itself, the working files kept with `--keep-work`, and the lock file |

Times are in UTC, to the second (`2026-11-30T19:15:02Z`). The `size` and `modified` of a file that is gone are `null`. The file is UTF-8 without a byte order mark.

`run.json` holds full paths of your input files and the command line as you typed it. That is what makes it a record of the run. `results.json` and `report.html` hold the full paths of the input, the primer file and the output folder among the run's settings, and `log.txt` those and the name of the user who ran it. Look at them before you pass a results folder on.

## Detailed per-sample reports

The `sites` folder keeps each sample's primer and probe sites (`sites/<sample>.tsv`; `detailed_report/<sample>/<sample>.tsv` up to 2.x) that the rules accept (with a header line), the ones its products are made from: useful for auditing a call. Since 3.1 they include the flagged sites (`--3p-flag-penalty`): the table does not mark them; `report.tsv` gives the `ThreePrimePenalty` of their products. Its columns are those 2.x asked of BLAST, `-outfmt "6 qseqid sseqid positive mismatch gaps evalue bitscore slen length qstart qend qseq sstart send sseq"`, the sequence as the query and the oligo as the subject. Since 3.0 the program's own search fills them: each site is the oligo aligned from end to end (`sstart` and `send` are its first and last base), `evalue` is 0, and `bitscore` holds the alignment's score (3 for each pair of neighbouring matched columns, less 1 for each column that does not match), not a BLAST statistic. Before 0.15.3 the table kept every alignment blastn wrote, rejected ones included: 1.5 million lines (140 MB) for one bacterial genome and a 40-assay panel, of which a few thousand were primer sites. A sequence is searched whole, whatever its length (from 0.15.3 to 2.x one longer than 1 Mb was given to BLAST in overlapping pieces of 1 Mb, its hits put back on it: BLAST's e-value grows with the length of the sequence searched, and on a whole chromosome a primer site with 2 or 3 mismatches could be dropped).

## FASTQ mode and false negatives

FASTQ input is not assembled into a genome. The reads are baited twice with BBDuk (reads carrying a primer
k-mer, then reads overlapping those of them that hold a primer site the rules accept: since
0.15.3, before which the second baiting started from every read of the first, and with permissive settings took
whole families of rRNA, mitochondrial and repeat reads that share a short k-mer with a primer and hold no site; and
since 0.15.3 those reads are trimmed of adapter read-through and poly-G tails first, an adapter in one baiting every
adapter dimer of the library),
the baited reads are mini-assembled with Tadpole, and the resulting contigs are searched for the primers, as an assembly is. The mini-assembly can **omit the target region** or **break inside the
amplicon**, so the forward and reverse primers land on different contigs. Recruitment reaches only so far from
each primer: the reads holding a primer site come with their mates (about one fragment length), and the second
baiting adds the pairs that share a k-mer with one of them, mates included (about one more). A product longer than
the baited reads cover from its two primers cannot be assembled whole, and the longer the product, the more often
the assembly breaks inside it; [read extension](#read-extension-products-longer-than-a-read) baits further, in rounds.
Since 2.0, baiting allows 1 edit (a substitution, an insertion or a deletion) on k-mers 5 bases shorter than the
shortest oligo of the pass, probes included (at least 17 bases, and shorter than that oligo; oligos too short for that floor bait in a pass of
their own), then 2 substitutions on 18-base k-mers of the oligos of 18 to 21 bases in a second pass: the bait takes
reads in, and the Tm rule decides.
Up to 1.x the edits were `-m` (at most 2), with 3 substitutions on 19-base k-mers at `-m 3`. A primer site with more
differences in every k-mer may still bait no read, a [known gap](Limitations#known-gaps). The diagnostics then list the assay as `PARTIAL_BAIT` when the other primer
(or only the probe) baits reads, and not at all when no oligo of the assay does. `PARTIAL_BAIT` also lists an assay whose primer is in the reads at a site
whose Tm is too low, and says so.

### Read-level calls

To catch what the mini-assembly misses, the first-pass reads are also searched directly. Overlapping pairs are
merged with BBMerge, and each read or merged pair is treated as a tiny contig: it is searched for the primers
and the same hit filters, amplicon rules and probe check apply (a product its probe does not detect is reported with
`ProbeDetected` `no`: [Probe detection column](#probe-detection-column)). A read only counts when it holds the
**whole** product, both primers included.

A product the assembly did not report is reported from reads when at least **2 reads** (the two reads of one pair count once) hold a complete amplicon.
It makes its assay positive when they make up at least **30% of the informative reads**; under that share it is a **minority product**: listed all the same, with its support (`ReadsSupporting`, `ReadsInformative`) and `Minority` `yes`, the assay being neither positive nor negative (since 3.0; up to 2.x a product under the share was not reported, `WEAK_READ_SUPPORT`). The share labels a product and never hides one, as a declared size does. The informative reads are those that carry the assay's forward or reverse
primer **at the product's locus** and reach far enough from it to have shown the amplicon. A real target shows in most informative reads
(not all: a sequencing error in a primer or probe can lower a site's Tm below the minimum; since 3.2 most such
reads count for the product, below), while a few
contaminating or index-hopped reads from another library show in few of them. The 30% default comes from the
two read sets in [#7](https://github.com/duceppemo/insilicoPCR/issues/7) (real targets at 68% and 83%, a
contaminant signal at 18%); change it with `--read-min-fraction` (0–1), or in the GUI under **FASTQ settings…**. Raise it for
exclusivity work on runs that may carry contamination, lower it for noisy reads. The value
used is recorded in `log.txt`. The same share applies to the mini-assembly's own products that a read or a merged pair holds whole (below):
raised to 0.9, it labels the contig products of a pure sample too, wherever under 90% of the informative reads
hold the product. That is by design; keep it in mind when you raise it.

**The share is a rough guide, not an allele fraction.** A read supports a product only when it holds the whole
of it, both primers included. A read is informative as soon as it carries one primer at the locus and has room
for the product. So in a sample with two versions of a product, some reads of one version are informative for the
other without supporting either, and the shares of the two versions add up to less than 1 (0.83 to 0.96 in
simulated mixes). A true 50/50 mix can show one version under 30%. These are known limits. Judge a minority product by its counts, and confirm on an assembly when the call matters.

**Reads with sequencing errors** (since 3.2). A read with an error in its far primer's site does not hold the
product by the rules: up to 3.1 it stayed informative, against the product, and the share of a product that every
copy of a locus holds was about 14 points too low (*Brucella* read sets of the validation, 2026-12-13). A read at
the locus that holds no product of the assay, and reaches the product's far end, is now aligned, from its primer, to each product of the assay, and judged against the one
it matches best by its bases at the sites that could refuse it: the far primer's and the probe's. Bases at a site
that 2 read pairs or more, and 1% of the informative read pairs or more, show alike are a version of the locus that
no product shows (another strain's site that the rules refuse): its reads stay informative, against the product. So
do a read's bases that show more than half of such a version's differences at the site: that version's read, with an
error of its own there. Other bases are sequencing errors, and the read holds the product and counts in
`ReadsSupporting`, unless it differs from the product in more than 1 place in 10 of its bases (3 at the least; a
run of bases inserted or lost is one place, and an N none): such a read is of another version, or of another
locus. A read that two products match equally well counts for neither. A site's bases are judged whole: reads with many errors share one wrong
base by chance, and seldom a whole site's, or most of it. A difference elsewhere in the product refuses no site and makes no version (a read that holds the
product can show one too); it counts only towards the 1 in 10. The description says how many of the supporting reads
hold the product with a sequencing error (`…, 3 of them with a sequencing error in the product`). A real version
that fewer read pairs show than that (1 or 2, or under 1% of the informative ones: 3 of 400) looks like errors, and
its reads count for the product they are closest to. A read whose only error is in the probe's site holds the
product without the probe, and counts there, as before 3.2 (`ProbeDetected` `no`, above).

**Which reads are informative.** A primer can match other places in the genome, all the more under permissive
settings (a large `--tm-margin` accepts short partial matches, which a 100 Mb genome holds hundreds of times by
chance). A read carrying the primer at such a place would never have shown the product, so it says
nothing about it. A read is therefore informative only when the bases that follow the primer (up to 30, inside
the product) resemble those of a read holding the product: at most 20% of them may differ. That threshold is
deliberately loose: the reads of a related organism at the same locus still count, and they are what
separates a contaminant from the sample itself. Reads carrying the primer elsewhere are counted apart and
shown in the diagnostics (`… more read(s) carry a primer elsewhere in the genome`). The bases compared run from the
primer to the far end of the shortest product at most, the other primer's site included; when there are fewer
than 10 (a product less than 10 bases longer than the primer), every read carrying a primer counts as
informative.

A low share can also be real biology rather than contamination: in a pooled or outbred sample, or for a
multi-copy gene, only some copies of the locus may match the primers and probe well enough. Such a product
is listed as a minority product under the default; its row and its `ReadDetail` give the counts to judge by.

**Products of the mini-assembly take the same counts** (since 3.0). A contig is built of the reads of every
version of a locus, and says nothing of each one's share: in a sample where a fifth of the copies keep a probe's
site, Tadpole builds a contig with the site and one without, and the sample was detected with nothing to say on
how few reads. A product of the mini-assembly that a read or a merged pair holds whole now gives, in `ReadsSupporting` and
`ReadsInformative`, the reads that hold that version of it (with an accepted site of its probe or without; its
sizes within 10 bp counted together, as one product) and those that could, and is a minority product under the
same share. The product is listed in any
case, whatever the number of reads that hold it whole: the rule of 2 reads is for products called from reads.
The label says it does not make its assay positive. When no read holds the contig's version and 2 reads or more
hold the other one (with the probe where the contig lacks it, or the reverse) at a size no shorter than the
contig's, the row gives `0` of the reads
that could hold it, and is a minority product: Tadpole can build a contig of a version that a tenth of the copies
have, and that no single read holds whole. With one read of the other version, as many as a sequencing error
gives, the row is left without counts: a pure sample with read errors, whose contig no read held whole with the
probe's site, read "0 of 2" on one read that lacked it. With `--read-min-fraction 0` nothing is a minority product. A product
of which the reads hold neither version whole, as one longer than a read, has no such count and no label: there the report
cannot tell a minority from the rest (as for [read extension](#read-extension-products-longer-than-a-read)). The run's messages and `log.txt` warn of each minority
product of a mini-assembly; the diagnostics file, which lists the assays the mini-assembly does not report,
has no row for it.

**One assay, several products.** When the primers of an assay give amplicons of different sizes in the reads
(the target, and another place where both primers happen to land), each product is called on its own support
and gets its own row, like separate bands on a gel. Sizes within 10 bp of each other are one product: length
variants of a single locus. Such a product has one row, at the size most of its reads hold (the smaller, when
two sizes are held alike), on a read of that size; the other sizes are in the diagnostics (`size(s) 118,125 bp`).
On the contigs of the mini-assembly each such version has its own row, and both rows carry the reads' counts of
the group, not of each size: a contig of a size no read holds, within 10 bp of a size that reads hold, takes
their count, so "0 of N" does not tell such size versions apart. A product the mini-assembly already reports is not repeated; a product it lacks is
added even when the assembly reports the same assay at another size. Since 2.0, a product the mini-assembly
reports with more primer bases unpaired than the reads show is added too, and its description says so (`in the
mini-assembly only with primer sites that pair less well`). That happens, for example, when a contig ends inside a
primer and the bases it has still give the primer a Tm above the minimum (in 1.x, when `--5p-truncation` let the bases past its end through). Before, the contig's product hid the reads'
product, whose primers pair completely. As everywhere in insilicoPCR, every
product a real PCR would amplify is reported, whatever its size: check `AmpliconSize` against the size the
assay is designed for before calling a test positive (the [`SizeCheck` column](#size-label-column)
does that comparison for you when the primer file declares the size).

Read-level rows appear in `report.tsv` like any other amplicon, with the representative read as `Contig` (its
coordinates are on that read), `Source` `reads`, and a `ContigDescription` starting with `FASTQ read-level call:` and giving the
support, e.g. `complete amplicon in 17 of 25 informative read(s) (68%)`. Reads are counted per DNA fragment:
the two unmerged reads of one pair count once, whether supporting or informative.

Read-level calling only works when an amplicon fits in a read or a merged pair: at most the fragment length
of the library, and no more than about twice the read length minus the overlap BBMerge needs (roughly 580 bp
for 2 x 300 bp reads). The longest amplicon the reads could have held is given as `CheckableLength` in the
diagnostics. A longer amplicon is looked for by extending the reads, described next.

### Read extension: products longer than a read

Since 0.13.0. A product longer than a read or merged pair used to come from the mini-assembly only, and the mini-assembly
often breaks inside high-copy, variable regions such as rDNA: at every position where the copies differ it sees
a branch and stops. For an assay that neither the mini-assembly nor a read reports, **although reads carry both
of its primers**, the reads themselves are therefore extended (which assays exactly is a setting, below):

1. Up to 150 reads carrying the forward primer and up to 150 carrying the reverse primer are taken as seeds,
   spread evenly over the input (a degenerate primer is one primer, whichever of its sequences a read holds).
2. Tadpole extends each seed both ways through the k-mers (k = 31) of all the baited reads, by up to the maximum
   amplicon length (`-l`; 5000 bases with `-l 0`), and at a branch goes on along the k-mers that more reads hold there.
   The baited reads run out about a fragment from each primer, so this is done in rounds (since 0.15.3).
   While an assay has no product closed and its extended reads still grow towards the product:
   - the sample's reads sharing a k-mer with the last 500 bases of each extended read are baited, with their
     mates. Only the end that the seed's primer points to is used: the product lies that way.
   - every seed still open is extended again, through the reads that round 1's extended reads reach in the
     baited reads, plus all the reads the rounds baited.

   An assay whose extended reads stop growing towards the product, or reach `-l` that way, takes no more rounds
   and keeps that round's outcome. There are at most 20 rounds. Before 0.15.3, a product longer than 1.5 to 2 kb
   never closed, however deep the sample. Kept: `_extensionEnds.fasta` (the ends of the last round),
   `_extensionLocalReads.fastq.gz` (the baited reads round 1 reached) and `_extensionReads.fastq.gz` (the reads
   the rounds baited).
3. The extended reads are searched like contigs: same hit filters, amplicon rules and probe check (a product
   its probe does not detect is reported with `ProbeDetected` `no`: [Probe detection column](#probe-detection-column)).
4. A product must be held by at least **2 extended reads seeded from one primer**, either one. Before 0.15.3 it
   needed 2 from each: at a locus of two products (two alleles, a mixture of strains, paralogs) the reads of one
   primer follow one branch and those of the other the other, and neither product was called. Sizes within 10 bp
   of each other are one product, taken at its most frequent size.
5. Such a product is then **checked against the sample's read pairs**, described below, and reported only when
   they support it over its whole length. Each product reported gets its own row.

Before 0.15.3, the rule was two-sided, 2 extended reads from each primer: it kept out an extension that takes a
wrong branch on its own, which the reads of the other primer, extended the other way, do not follow (on the test
runs a real product was held by 67 to 98% of the extended reads of each side, and such a false join by one read of
one side), but it also kept out both products of a locus of two. A product held from one side only is now called,
and what keeps out a wrong branch, taken from one side or from both, is the read-pair check.

**The read-pair check.** Where two places in the genome share a repeat, an extension can enter the repeat at
one place and leave it at the other, and it does so from both primers alike: both sides then agree on a product
that does not exist. A read pair is one DNA fragment, and no fragment of the sample spans a junction the
sample does not have. So every read of the sample that shares 31 bases with the product is fetched from the
input (not from the baited reads, which thin out away from the primers), each pair is laid on the product, and
two rules are applied:

- **Every window must lie inside read pairs.** For windows of 100, 150, 200 ... bases, the pairs whose
  fragment (from the start of one read to the end of its mate) contains the whole window are counted. The
  largest window is used whose median count is at least 10 and at least 30% of the median count of 100-base
  windows, so that the check adapts to the depth and to the fragment length of the library. The product is
  withheld when some window is held by fewer than 2 pairs, or fewer than 10% of the median, and when even
  100-base windows have a median under 10: too few pairs to tell.
- **No repeat longer than that window.** Pairs cannot bridge a repeat longer than the window they verify:
  every window is then held by fragments of one place or the other, for a real product and for a wrong turn
  alike. Such a repeat is recognised by the reads of its other copy, which match the product over the repeat
  only: many reads start matching at one position and many stop matching at another. The product is then
  withheld, real or not. (A small insertion or deletion in some copies of a locus makes reads stop matching
  from both directions at one position, which is not taken for a repeat.)

On a benchmark of simulated 2 x 250 bp pairs from a bacterial genome edited to hold 19 real products and
repeat traps (a wrong turn through a repeat of 40 to 1000 bp giving the declared size), the extension without
this check reported 1 to 4 false products per run, each held by most of the extended reads of both sides. With
it, it reported none at 60x and at 20x, and found 5 or 6 of the 10 real products that only an extension can
find at 60x, and 3 at 20x. What it costs: real products through a repeat longer than the verified window (300
to 350 bases at 60x, 200 to 250 at 20x) are withheld together with the traps they cannot be told from.

Unpaired reads are their own fragments: the same rules apply, with windows no longer than a read.

Rows called this way have `Source` `extension` and a `ContigDescription` starting with `FASTQ read-extension call:` and giving the
support, e.g. `142 of 150 forward-seeded and 145 of 150 reverse-seeded reads` and `every 150-base window held
by at least 2403 read pairs`. `Contig` is the extended read (`extended_read_<n>`), and the coordinates are on
it. Working files, kept with `--keep-work` under `work/<sample>/`: `_extensionSeeds.fasta`, `_extendedReads.fasta`,
`_extendedReads.blast.txt`, and, when a product was checked, `_extensionCandidates.fasta` (the products checked)
and `_extensionCandidateReads.fastq.gz` (the reads fetched for them).

**An extended read is not an assembled consensus.** It is one path through a locus that can exist
in many slightly different copies, extended from a primer through the reads, and it can switch from one
copy to another along the way. Its **size** is
the result; do not take its sequence as the sequence of the sample. Two length variants of one locus can show
as two close sizes (1072 and 1074 bp for a field population), reported as one product.

What the extension does not do:

- It does not overrule the read-level rules. A product the reads hold as a minority product, or in one read
  only (`WEAK_READ_SUPPORT`), keeps that standing: if the extended reads hold it too, it is not added again.
  In the default mode such a product also keeps its assay from being extended, as any product in the reads
  does: a longer product of that assay is not looked for. `--read-extension target` looks for the size an assay
  declares (`size=`).
- It does not weigh the product against the rest of the sample as the 30% rule does, and gives no minority
  label (`Minority` is for products called straight from reads, and for those of the mini-assembly that fit in
  a read). A product needs 2 extended
  reads seeded from one primer, whatever share of the seeds they are; the counts are in the row for you to judge. A primer
  that also matches elsewhere in the genome gives seeds that never reach the product, which lowers the share
  without meaning anything: a single product whose two primers each have 5 other sites in the genome is held by
  22 of 150 extended reads from either side (15%). On 165 products that are the expected ones (135 of the
  benchmark, 30 of two *Brucella* read sets) the better-seeded side holds the product in 50 to 100% of its
  extended reads.
- Of two versions of a product longer than a read (two alleles, a mixture of strains), it usually reports one,
  sometimes both, and not necessarily the commoner one. With 80% of a 3,514 bp version and 20% of a 3,214 bp
  one, two of three simulated read sets gave the 20% version alone, and one gave both; at 90%, and at 100x, the
  commoner version was reported. Mixes of a 4,000 bp product with a 4,300 bp allele at 50/50, 80/20 and 90/10
  each gave the 4,000 bp product alone, held by every extended read. See [Limitations](Limitations#known-gaps).
- It needs coverage: with a handful of reads carrying the primers (single juveniles in the test runs) the
  extension stops before joining them, and the assay stays negative with status `NOT_CLOSED_BY_EXTENSION`; with
  too few read pairs on a product (about 20x and less) the check cannot confirm it.
- It cannot confirm a product through a repeat longer than the read pairs can bridge. Such a product is
  withheld with status `EXTENSION_THROUGH_UNRESOLVED_REPEAT`; an assembly of long reads is what settles it.

**Which assays are extended** is set with `--read-extension` (GUI: **FASTQ settings…**, *Extend reads for*):

| Value | Reads are extended for |
|---|---|
| `unreported` (default) | An assay that nothing reports in the sample: no contig and no read holds a product. An assay whose only products lack their probe (`ProbeDetected` `no`) is extended too: a product its probe detects may lie elsewhere. So is one whose only products on the contigs are ones the 3' rule alone refuses (`ThreePrimePenalty`, since 3.1): a product it accepts may lie elsewhere. The run is then longer for such a sample. Any other product in the reads keeps the assay out, a minority product or one in a single read too: a longer product of that assay is not looked for, and the diagnostics' `ReadDetail` says so |
| `target` | Those, and an assay that declares a target size (`size=`) of which the sample shows no product yet, whatever other products it shows. Use it when an assay can give a short product somewhere else and its real, long product would otherwise never be looked for. The rounds of such an assay go on past a product the sample already shows, with its probe or without, towards the declared size (since 3.0: the short product, found again, ended them). When the declared size is not in the sample they go on until the extended reads stop growing or reach `-l`, each round a pass over the sample's reads |
| `off` | None; long products are then left at `NOT_IN_READS` |

In every case reads must carry both primers, and a product needs 2 extended reads seeded from one primer (rule 4) and the read pairs' support. A product the extended
reads hold at a size the sample already shows (on a contig or in reads, within 10 bp) is not reported a second
time. The extension adds from a few seconds to a few minutes per sample that has such an assay (the read-pair
check reads the input once more when a product needs checking), and nothing otherwise. In `target` mode, an assay that shows a product and not its declared size costs more: one real sample took 54 s where the default mode took 23 s. The value used is recorded in `log.txt` and in the HTML report.

**A FASTQ-mode negative is weaker evidence than a negative on a genome assembly**; for exclusivity or diagnostic
work, confirm negatives on an assembly of the reads.

### Diagnostics file

Every assay the mini-assembly did not report but whose oligos are in the baited reads, and every assay it
reports only at another size than a product called from reads or with primer sites that pair less well than the
reads' (`LESS_PAIRED_SITES`), is listed in
`fastq_diagnostics.tsv` (`report_fastq_diagnostics.tsv` up to 2.x),
summarized in `log.txt`, and noted on the console or in the GUI log.

| Column | Meaning |
|---|---|
| `Sample` / `Assay` | Sample and assay (`Assay` was named `Gene` before 1.0) |
| `Status` | What the reads show; see below |
| `Assembly` | Why the mini-assembly did not report it; see below. `PRODUCT_WITHOUT_PROBE` when it does hold the product, without its probe; `THREE_PRIME_PRODUCT` (since 3.1) when it holds it as a 3' mismatch |
| `ReadsWithForward` / `ReadsWithReverse` / `ReadsWithProbe` | Baited reads (or merged pairs) holding the whole oligo with an accepted hit; every oligo a read carries is counted, and a read holding several sequences of a degenerate primer counts once |
| `CheckableLength` | Longest amplicon a read carrying one of the primers could have held |
| `ReadDetail` / `AssemblyDetail` | Details for the two classifications. `ReadDetail` lists each product seen in reads with its support and sizes, strongest first, and the reads set aside for carrying a primer elsewhere in the genome |

| Status | Meaning |
|---|---|
| `CALLED_FROM_READS` | Reported in `report.tsv` from reads |
| `CALLED_BY_EXTENSION` | A product that no contig and no read holds, but at least 2 reads extended from one of its primers do, and that the read pairs support: reported in `report.tsv` (`FASTQ read-extension call`). `ReadDetail` gives the size and the extended reads holding it per side, then any product withheld or held by too few extended reads. With `--read-extension target` the assay can show other products too (`Assembly` is then `OTHER_PRODUCT_ONLY`) |
| `EXTENSION_NOT_SUPPORTED_BY_PAIRS` | Extended reads hold a product, but read pairs do not span one of its windows, or are too few to verify it. **Not reported, and warned about**: this is what a wrong turn through a repeat looks like. So too for a product without an accepted site of its probe (`ReadDetail` says so): the reads have not settled the assay, since a wrong turn says nothing of the real product. `ReadDetail` gives the weakest window, its position and the median |
| `EXTENSION_THROUGH_UNRESOLVED_REPEAT` | Extended reads hold a product that passes through a repeat with another copy in the sample, longer than the read pairs can bridge. **Not reported, and warned about**: a real product and a wrong turn look the same there. `ReadDetail` gives the repeat's position |
| `MINORITY_PRODUCT` | Since 3.0: at least 2 reads hold a complete amplicon, but under `--read-min-fraction` (default 30%) of the informative reads. **Reported as a minority product, and warned about** (`Minority` `yes` in `report.tsv`): contamination, index hopping, a mixed sample, or a locus of which only some copies match the assay. The assay is neither positive nor negative. This status is for an assay with no product that counts. A minority product beside a product of the same assay that counts has no status of its own and no warning: the assay is `CALLED_FROM_READS`, a note, and its `ReadDetail` names the minority product (`also complete amplicon in 4 of 18 informative read(s) (22.2%), size(s) 312 bp, a minority product`). In the default mode the reads of a `MINORITY_PRODUCT` assay are not extended, so a longer product of it is not looked for: `ReadDetail` says so, and `--read-extension target` looks for the size the assay declares (`size=`). Up to 2.x this was `WEAK_READ_SUPPORT`, not reported |
| `WEAK_READ_SUPPORT` | A complete amplicon in one read only (two reads of one pair count once). **Not reported, and warned about**. As for `MINORITY_PRODUCT`, the default mode does not extend the reads of such an assay, and `ReadDetail` says so. Up to 2.x, also a product in 2 reads or more under `--read-min-fraction` of the informative reads, which is now `MINORITY_PRODUCT` |
| `NOT_IN_READS` | Both primers are in the reads, but no read holds a complete amplicon, and the reads were not extended (`--read-extension off`). Conclusive only for amplicons up to `CheckableLength`; a longer amplicon cannot be ruled out |
| `NOT_CLOSED_BY_EXTENSION` | Both primers are in the reads, no read holds a complete amplicon, and extending the reads did not join the primers (at least 2 extended reads of one primer holding a product). `ReadDetail` gives the number of reads extended and anything seen too few times. A negative, weaker than one on an assembly, especially when few reads carry the primers |
| `EXTENSION_IN_TANDEM_REPEAT` | As `NOT_CLOSED_BY_EXTENSION`, but most of the extended reads end in a tandem repeat ((AT)n, (CAG)n, a VNTR), which they loop in: at a branch the extension goes on along the k-mers more reads hold, and in a repeat longer than a k-mer the repeat's own k-mers outnumber the way out. **Inconclusive**, since 0.15.3 (before, a plain negative): a product through the repeat is neither shown nor ruled out; confirm it on an assembly of long reads, or by PCR. `ReadDetail` names the repeat's unit |
| `PRODUCT_NOT_DETECTED` | The sample holds the assay's product, in the mini-assembly, in reads or in extended reads, but the probe has no accepted site in it (since 3.0). The product is in the report with `ProbeDetected` `no`, or, in a `mix=` reaction, under another assay of the reaction whose probe detects it (`yes`); the assay is not detected. `ReadDetail` says where the product is held and on what support. It takes the place of `NOT_IN_READS`, `NOT_CLOSED_BY_EXTENSION`, `EXTENSION_IN_TANDEM_REPEAT` or `PARTIAL_BAIT`, which such an assay read as before 3.0, when the product without its probe is of the size the assay declares, or the reads say nothing more of the assay; a status that says something else of the reads stays, its `ReadDetail` saying where the product without its probe is held |
| `PARTIAL_BAIT` | Only some of the assay's primers have a site in the reads that the rules accept. Either the reads carry the primer at a site whose Tm is too low (`ReadDetail` then says the mini-assembly holds a site the rules reject, and `the no-product report gives it and why`, for a site within 10 °C of the Tm it needs or failing the 3' rule alone), or one primer site diverged beyond what the bait matches (1 edit in a k-mer, or 2 substitutions in an 18-mer of an oligo of 18 to 21 bases): usually a true negative, sometimes a site an assembly would accept (a [known gap](Limitations#known-gaps)) |

| Assembly | Meaning |
|---|---|
| `NOT_ASSEMBLED` | The forward or reverse primer has no accepted hit on any contig (for `PARTIAL_BAIT` rows, typically the primer missing from the reads too) |
| `SPLIT_ACROSS_CONTIGS` | Both primers hit contigs, never the same one. `AssemblyDetail` lists up to 3 hits per primer (then `+N more`) and each one's distance to the contig end in the primer's extension direction; short distances on both sides mean the assembly broke inside the amplicon |
| `NO_VALID_PAIR` | Both primers share a contig but form no product (orientation, `--min-length`/`--max-length`) |
| `PRODUCT_WITHOUT_PROBE` | The mini-assembly holds the product, but the probe has no accepted site in it (since 3.0): the product is in the report with `ProbeDetected` `no`, or, in a `mix=` reaction, under another assay of the reaction whose probe detects it. `AssemblyDetail` names the contig |
| `THREE_PRIME_PRODUCT` | Since 3.1: the mini-assembly holds the product, a primer site of it refused by the 3' rule alone and kept by the flag line (`--3p-flag-penalty`): it is in the report as a 3' mismatch (`ThreePrimePenalty`), neither positive nor negative. The reads keep the 3' rule without the flag line, so the status (`PARTIAL_BAIT`, `NOT_CLOSED_BY_EXTENSION`, ...) says what they hold under that rule; an assay of a negative status (`PARTIAL_BAIT`, `NOT_IN_READS`, `NOT_CLOSED_BY_EXTENSION`) is listed apart in the log, not among the negatives; one called from reads or withheld keeps its group |
| `OTHER_PRODUCT_ONLY` | The assembly reports the assay, but only at another size (listed in `AssemblyDetail`); the product in `ReadDetail` was added from reads |
| `LESS_PAIRED_SITES` | The assembly reports the product, but with more primer bases unpaired than the reads show (mismatches, or 5' bases past a contig end); the product in `ReadDetail` was added from reads too. Since 2.0: before, the contig's product hid the reads' |

`log.txt` also records the Tadpole settings used. The command-line options `--tadpole-k`,
`--tadpole-min-seed`, `--tadpole-min-cov` and `--tadpole-min-contig`, or **FASTQ settings…** in the GUI, tune
the mini-assembly; the defaults
(`k=31 mincountseed=2 mincov=1 mincontig=60`) are less strict than Tadpole's own (`mincountseed=3
mincontig=500`), which drops contigs spanning short amplicons.

### Working files

A run works with these files under `work/<sample>/` in its output folder, and removes them when it ends (since 3.0; up to 2.x they stayed, in `detailed_report/<sample>/`, tens to hundreds of megabytes a sample). `--keep-work` (in the application, **Working files, After the run: Kept in the run's folder** in the FASTQ settings) keeps them, for checking a call by hand: `_targetMatches.fastq.gz` (the first baiting: reads sharing a k-mer with a primer),
`_baitAnchors.fastq.gz` (those of them holding a primer site the rules accept, with their mates, since 0.15.3),
`_baitAnchorsTrimmed.fastq.gz` (the anchors with adapter read-through and poly-G tails cut off, each mate on its own:
what the second baiting baits from, since 0.15.3; one anchor ending in a TruSeq adapter baited every adapter dimer of
a library),
`_doubleTargetMatches.fastq.gz` (the second baiting: reads overlapping the anchors), `_assembly.fasta` (the
mini-assembly, searched like an assembly, its sites in `sites/<sample>.tsv`), `_merged.fastq.gz` / `_unmerged.fastq.gz` (BBMerge output, paired-end input only), `_baitedReads.fasta`
(the reads searched, renamed `read_<n>` with the original name as description) and `_baitedReads.blast.txt`
(their primer and probe sites the rules accept, the file named as when BLAST found them: since 0.15.3, as in the sample's own table; before, every alignment, half a
million lines for one sample), and, when reads were extended, `_extensionSeeds.fasta`, `_extendedReads.fasta`,
`_extendedReads.blast.txt`, `_extensionCandidates.fasta`, `_extensionCandidateReads.fastq.gz`, `_extensionEnds.fasta`
and `_extensionReads.fastq.gz`.

## Mode behavior

The probe requirement is decided per assay (since version 0.8.0): assays with a `-P` probe are detected only with probe support inside the amplicon (since 3.0 a product without it is still reported, with `ProbeDetected` `no`), while probe-less assays are reported on their primer pair alone — both can live in the same primer FASTA file. See [Standard PCR vs qPCR](Standard-PCR-vs-qPCR).

## Synthetic gel

The synthetic gel visualizer reads consolidated result data and displays predicted amplicons as gel-like bands. See [Synthetic Gel Visualizer](Synthetic-Gel-Visualizer).
