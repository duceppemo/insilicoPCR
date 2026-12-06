# Primer FASTA Format

insilicoPCR primer definitions must be provided as a FASTA file.

Each FASTA record ID must end with a role suffix.

| Suffix | Meaning |
|---|---|
| `-F` | Forward primer |
| `-R` | Reverse primer |
| `-P` | Probe |

The text before the final suffix is treated as the assay, gene, or target name. The role letter ends the ID, or comes before an underscore (`toxB-F_2`, a second forward primer): an ID such as `stxQ-FAM`, a probe named for its dye, `toxA-Rev`, `toxA-F2` or a lower-case role letter, `toxA-f`, is refused with a message, since 0.15.3 (before, the letter after the last `-` was read, so `stxQ-FAM` was a second forward primer, and its assay lost its probe). An oligo must have at least 7 bases (the shortest BLAST could find up to 2.x, kept since): a shorter one never has a hit, and is refused.

For example:

```text
targetA-F
targetA-R
targetA-P
```

all belong to the same target, `targetA`.

Every assay needs a forward (`-F`) and a reverse (`-R`) primer; the probe is optional. An assay missing either could never give a product, so the run stops at once and names what is missing, for example `Every assay needs a forward (-F) and a reverse (-R) primer, but toxA-R is missing from the primer file primers.fasta`. (Before 0.15.1, such an assay was left out of the reports without a word, and looked negative in every sample.)

Primer files in this convention can also be generated rather than written by hand: [primer-finder](https://github.com/duceppemo/primer-finder) designs selective (q)PCR assays against a group of genomes and writes them as `assays_qpcr.fasta` (the probe assays, with their `-P` entries) and `assays_pcr.fasta` (every assay, primers only), ready to pass to `-p`.

## Standard PCR mode

Use standard PCR mode when every assay has only a forward and reverse primer.

```fasta
>toxA-F
ATGCGTACGTTAGCTAGCTA
>toxA-R
TCGATCGATACGCGTACGTA

>toxB-F
GCTAGCTAGGATCGATCGAA
>toxB-R
TTCGATCGATCCTAGCTAGC
```

In standard PCR mode, a target is reported when the forward and reverse primers produce a valid amplicon.

## qPCR / probe mode

Use qPCR mode when every assay includes a probe.

```fasta
>toxA-F
ATGCGTACGTTAGCTAGCTA
>toxA-R
TCGATCGATACGCGTACGTA
>toxA-P
ACGTTAGCTAGCTACGTA

>toxB-F
GCTAGCTAGGATCGATCGAA
>toxB-R
TTCGATCGATCCTAGCTAGC
>toxB-P
CGATCGATCCTAGCTAGC
```

In qPCR mode, a target is reported as positive only when the forward primer, reverse primer, and probe are detected in the expected amplicon.

## Mixing PCR and qPCR assays

Standard PCR assays and qPCR/probe assays can be mixed in the same primer FASTA file (since version 0.8.0). The probe requirement is decided per assay:

- an assay **with** a `-P` probe is detected only when the probe is also found inside the amplicon (since 3.0 a product without it is still reported, with `ProbeDetected` `no`);
- an assay **without** a probe is reported on its primer pair alone.

The consolidated report has the probe columns whatever the primer file holds (since 1.0; before, only when at least one assay defined a probe); they are left empty on rows of probe-less assays.

## Degenerate bases

Primer sequences may contain standard IUPAC degenerate bases.

Supported bases include:

| Code | Bases |
|---|---|
| `R` | A or G |
| `Y` | T or C |
| `S` | G or C |
| `W` | A or T |
| `K` | T or G |
| `M` | A or C |
| `B` | T, G, or C |
| `D` | A, T, or G |
| `H` | A, T, or C |
| `V` | A, C, or G |
| `N` | A, T, C, or G |

Sequences should not include spaces, fluorophore names, quencher names, or non-IUPAC sequence characters. If a probe has labels such as FAM or BHQ1, remove those labels and keep only the nucleotide sequence.

A degenerate oligo is one oligo of the run: the reports name it by its ID. Every sequence it stands for is searched for and judged as an oligo of its own ([Amplicon Calling](Amplicon-Calling#degenerate-primers)), up to 65,536 (eight `N`). A more degenerate one stops the run with `Primer <ID> is too degenerate`; an inosine written as `N` counts as four bases.

The run also stops on a record without a sequence (`Primer toxA-P has no sequence in the primer file ...`) and on an ID used twice (`Primer ID toxB-F appears twice ...`; give each its own ID, such as `toxB-F_1`, `toxB-F_2`). Before 0.15.2 both were silent: a probe without a sequence turned its qPCR assay into a PCR assay reported on its primers alone, and of two records with one ID only the last was searched. A header with no ID, a `>` with nothing after it, stops the run with `The primer file ... has a header with no ID` since 1.0 (before, with a message about the naming convention and a blank where the ID goes). An oligo of more than 100 bases is refused when the primer file is read: `Primer <ID> is <n> bases long: an oligo of more than 100 bases is refused, because its melting temperature cannot be worked out reliably (the calculation, Primer3's, holds for duplexes of up to about 110 base pairs)`.

Where a single sequence is named, in a sample's table of sites (`sites/<sample>.tsv`) and in `work/primers.fasta` (kept with `--keep-work`), the sequences of a degenerate primer are named by its ID followed by `_0`, `_1`, and so on. They are numbered in this order: the degenerate base nearest the 5' end changes slowest and the one nearest the 3' end fastest, each code's bases taken in the order of the table above. `toxA-F` = `TTGRCAAY` gives `toxA-F_0` `TTGACAAT`, `toxA-F_1` `TTGACAAC`, `toxA-F_2` `TTGGCAAT` and `toxA-F_3` `TTGGCAAC`. A primer without a degenerate base keeps its ID. Up to 2.x the reports named these sequences too, and no other primer of the file could have one of their IDs (`X-F_1` beside a degenerate `X-F` stopped the run). Since 3.0 the reports name the oligo, and such a file is read as two primers of one role, `X-F` and `X-F_1`; the sequence that would share the other primer's name takes a `_` more (`X-F_1_`).

The run stops on a file with no primer, or with a sequence before its first `>` line. Before 0.15.2 these left the run with no primer to search, without a word.

The primer file may have any name, and may be gzipped (`primers.fasta.gz`), in the application as on the command line. Before 0.15.2 the application refused a primer file not named like a FASTA file (`primers.txt`), and accepted a gzipped one that the run then could not read.

## Recommended naming

Use simple names that make the assay clear:

```fasta
>geneName-F
ACTG...
>geneName-R
CAGT...
```

The ID ends at the first blank (space or tab); anything after it on the header line is a description. Use underscores or hyphens inside the assay name, and keep the final role suffix as the last part of the ID. An ID holds ASCII letters, digits and punctuation only: before 0.15.3 any other character (`é`, `Δ`) was written as `#` in BLAST's database, and a primer so renamed found nothing, without a word. Such an ID is refused, naming the character; the description after the ID can hold any.

Good:

```text
>speciesA_toxA-F
>speciesA_toxA-R
```

Also good, with a description:

```text
>speciesA_toxA-F forward primer, Smith 2010
```

Avoid:

```text
>speciesA toxA forward
>speciesA-toxA-forward
```

The first is read as the ID `speciesA`, which has no role suffix; the second ends in `-forward` instead of `-F`.

## Declaring product sizes (optional)

insilicoPCR reports **every** product a primer pair would amplify, whatever its size, as a real PCR does. An
assay that gives a product of the wrong size is still a positive PCR; whether the *test* is positive is for
you to decide from `AmpliconSize`. To make that reading easier, a header can say which sizes the assay is
known to give. The report's `SizeCheck` column then labels each of its rows. **Nothing is filtered or
hidden**: the rows are the same with or without the declaration.

```fasta
>BMros-F size=434
GGAAGTAAAAGTCGTAACAAGG
>BMros-R
AGCGCAGACATGCCGCAA

>NakhlaRosPCR-F size=103 other=453,960-980
TCTGTGCGTCGTTGAGC
>NakhlaRosPCR-R
CGCAGACATGCCGCAA
```

| Header word | Meaning | `SizeCheck` of a matching row |
|---|---|---|
| `size=` | Size of the product the assay is designed to give | `target` |
| `other=` | Sizes of other products the assay is known to give | `other` |
| | A size that matches neither | `unexpected` |
| | The assay declares nothing | *(empty)* |

Values are in bp:

| Form | Matches |
|---|---|
| `size=434` | 424 to 444 bp: the size give or take 10 bp, to take in length variants of one locus |
| `size=420-450` | exactly 420 to 450 bp; use a range when you want another tolerance |
| `size=159,163` | either size (each give or take 10 bp); sizes and ranges can be mixed, without spaces |

Rules:

- Put the words on the header of any one primer of the assay (`-F`, `-R` or `-P`), after the ID. The keys
  `size`, `other`, `mix`, `ta` and `3p` (since 3.1) are read in any letter case (`Size=434` is `size=434`). Other words on the header
  are free text and are ignored; since 1.0, a word of the form `key=value` with another key (`Tm=60`, a mistyped
  `sise=420`, and since 3.1 a key that starts with a digit, such as `3prime=strict`) is named in a warning (`Warning: the header of primer ... holds Tm=60, which insilicoPCR does not
  read ...`) and ignored: a later release might read it, and a mistyped key was ignored without a word. Write
  such a note otherwise (`Tm 60`).
- `size=` and `other=` can sit on different primers of the same assay. Giving the same word twice for one
  assay is accepted only when the values agree.
- A size that matches both `size=` and `other=` is labelled `target`.
- An assay that declares `other=` must declare `size=` too: without a target, none of its products could ever be positive. Such a primer file is refused (since 0.15.3).
- A value that cannot be read (`size=434bp`, `size=450-420`) stops the run with a message naming the primer.
- The column is in every report since 1.0, empty for the assays that declare nothing (before, it appeared
  only when at least one assay declared a size). The ranges used are recorded in `log.txt`.
- The declaration does not change `--min-length`/`--max-length`: a product outside those limits is still not
  reported, declared or not.


## Annealing temperature (optional)

Since 2.0 a primer or probe site is accepted when its Tm on the template reaches the annealing temperature less `--tm-margin` ([Amplicon Calling](Amplicon-Calling#tm-on-the-template---anneal-temp---tm-margin)). The run's temperature is `--anneal-temp` (default 60 °C). An assay published at another temperature can say so with `ta=<°C>` after a primer's ID, on any one of its primers:

```text
>hly702-F size=702 ta=55
CCTAAGACGCCAATCGAA
>hly702-R
AAGCGCTTGCAACTGCTC
>hlyQ-F size=112 ta=60
TGCAAGTCCTAAGACGCCA
...
```

Its sites are then judged at that temperature: `hly702`'s need 50 °C, `hlyQ`'s 55 °C, in one run. Assays without `ta=` are at `--anneal-temp`. The margin and the reaction (`--tm-margin`, `--na`, `--mg`, `--dntp`, `--oligo-conc`) are the run's, for every assay.

- Give the temperature the assay was published or validated at, as `size=` gives the product it was designed for. It is not a setting to make an assay pass: an assay that fails at its own temperature is reported in `no_product.tsv` with the reason.
- Assays that share a reaction (`mix=`, below) anneal at one temperature: `ta=` on one of them sets it for all, and two different values in one reaction are refused.
- A value that is not a temperature of 0 to 100 °C, or two different values for one assay, stops the run with a message naming the primer.
- The run's messages, `log.txt` and the HTML report's run details list the assays and their temperatures; the run's messages and `log.txt` also list each oligo's Tm on a perfect match with the Tm its sites need.

## Assays that rely on a 3' mismatch (optional)

Since 3.1 a product whose primer sites reach the Tm but which the 3' rule alone refuses, up to `--3p-flag-penalty` (off by default since 3.1.1; 3 in 3.1.0), is listed as a **3' mismatch** (call `three-prime`), neither positive nor negative ([Amplicon Calling](Amplicon-Calling#the-flag-line---3p-flag-penalty-since-31)). An assay that relies on a mismatch at a primer's 3' end to stay negative, such as an allele-specific or species-discriminating assay, is not read that way: declare it with `3p=strict` after a primer's ID, on any one of its primers:

```text
>BA-F ta=62 3p=strict
...
```

With the default (`--3p-flag-penalty 0`) it changes nothing: it matters only when the flag line is on. Its sites that fail the 3' rule are then refused whatever their Tm, as up to 3.0: such a product is no product of it, and `no_product.tsv` gives the reason (*"...; it melts at 59.0 °C, so the 3' rule alone refuses it"*).

- Each assay on its own: assays sharing a reaction (`mix=`) are not made strict together.
- `3p=` takes one value, `strict` (any case); another value stops the run with a message naming the primer.
- The run's messages, `log.txt` and the HTML report's run details name the assays that declare it, when the flag line is on (with `--3p-flag-penalty 0` no assay is flagged, and none is named).

## Assays in one reaction (multiplex)

A primer file can hold assays run on their own and assays run together in one tube. To say that assays share a reaction, give them the same `mix=<name>` after a primer's ID, on any one of each assay's primers:

```text
>toxA-F mix=panel1
TTTCCTCATGCAATTCAAAACC
>toxA-R
ATGTCCGTAATGTAGGCGAAA
>stxQ-F mix=panel1 size=118
...
>its-F size=434
...
```

Two assays of a group that share their primers and have a probe each (a duplex for two targets, or two alleles) each have their row of the product of their primer pair, with their own `ProbeDetected` (since 3.0). Assays that share their primers and have no probe to tell them apart (none, or the same one) have that product listed once, under the first of them by name. A product that a shared primer makes alone is listed once whatever the probes. The other assays are not negative for a product listed once: in the HTML report's grid and in `results.json`, the cell and the call of each are decided from it, by its own declared sizes and by what its own probe says of it, with a note saying where the product is listed (since 3.0; see [Reports](Reports#the-calls)). The primers of the assays of one group then also pair with each other, any role with any role, as they would in the tube: such a product is reported under the two assays' names joined by `+` (`stxQ+toxA`), tagged **two assays** in the HTML report (see [Amplicon Calling](Amplicon-Calling#stage-2-amplicon-calling)). `its`, without `mix=`, is run on its own, as every assay of a file without `mix=` is. An assay is in one reaction: two different `mix=` names for one assay are refused, and so is an assay named as a product of two assays of one reaction (an assay `a+b` beside `a` and `b` sharing `mix=`). A primer two assays of a reaction share can be written under each one's ID: the product it makes is reported once (see [Amplicon Calling](Amplicon-Calling#stage-2-amplicon-calling)). `log.txt` lists the groups. Since 0.15.3. No assay ID may hold `+`, since 1.0, as the report joins two assays' names with it (`Assay ... has '+' in its ID ...`): before, only an assay that shared a reaction was refused (`a` with `b+c`, and `a+b` with `c`, would both be reported as `a+b+c`), and an assay `a+b` run on its own still read as a product of two assays.
