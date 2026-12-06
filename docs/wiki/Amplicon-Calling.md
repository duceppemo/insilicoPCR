# Amplicon Calling

This page explains exactly when insilicoPCR reports an amplicon, and how to tune the rules. The same engine is used by the GUI and the CLI.

## Overview

insilicoPCR looks for every place a primer can anneal in a sample sequence, and aligns the primer there from end to end: a **hit**. Since 3.0 it does so with a search of its own ([below](#the-search-for-primer-sites)); 2.x searched with BLAST+. Hits are then passed through two stages:

1. **Hit filtering** — is this primer binding good enough to prime extension?
2. **Amplicon calling** — do an accepted forward hit and an accepted reverse hit form a product that would actually amplify?

Only pairs that pass both stages appear in the consolidated report.

![How insilicoPCR calls a product: the search, the Tm rule, the 3' rule, the pairing and size rules, and the probe](https://raw.githubusercontent.com/duceppemo/insilicoPCR/master/docs/assets/wiki/amplicon-calling-flow.svg)

A probe is looked for only inside a product, and judged by its Tm alone. The details of each step are below.

These are **sequence rules plus one melting temperature**: a site is judged by its Tm on the template, as Primer3 computes it, and by how well a primer's 3' end pairs. Nothing models primer dimers, hairpins, amplification efficiency, or competition between assays in a multiplex. See [Limitations](Limitations) and, for why the Tm decides, [Why Tm](Why-Tm).

The same rules apply to every oligo of every assay; only the annealing temperature can be the assay's own, the one it was published at (`ta=` in the [primer file](Primer-FASTA-Format#annealing-temperature-optional)). An assay that fails them in silico, because it is poorly designed or because its published conditions differ, gives no product, and the report says why ([no_product.tsv](Reports#assays-without-a-product)).

## Stage 1: hit filtering

For every primer or probe hit, insilicoPCR checks:

### Tm on the template (`--anneal-temp`, `--tm-margin`)

The oligo's Tm on the template under it must reach `--anneal-temp` (default **60 °C**) less `--tm-margin` (default **5 °C**): 55 °C by default. Since 2.0 this one rule replaces the mismatch counts of 1.x (`-m`, `--probe-mismatches`, `--5p-truncation`, all removed). An assay whose primer header gives its own annealing temperature (`ta=55`) is judged at it instead, so that assays published at different temperatures run in one file ([Primer FASTA Format](Primer-FASTA-Format#annealing-temperature-optional)).

The Tm is computed as Primer3's `ntthal` computes it (its thermodynamic alignment, ported to Java), with the oligo kept where its hit's alignment puts it: its mismatches, bulges, internal loops and dangling ends are counted, and the nearest-neighbour free energies give the Tm. The template is the bases under the oligo, from its 5' end to its 3' end, and none beside them. (2.x gave the calculation the site BLAST aligned, with the bases BLAST left out on either side, and let it look for its own alignment there: [what that changes](#the-search-for-primer-sites).) So:

- a mismatch costs what it costs where it sits: a G/C pair broken in the middle of a primer lowers the Tm more than an A/T pair at its 5' end;
- bases at a primer's 5' end that do not pair (a tail, an adapter, a SNP) are not free up to a count, as in 1.x: they lower the Tm, and a site still passes when the rest of the primer melts above the minimum;
- oligo bases past the end of a contig or read have no template: they lower the Tm too;
- ambiguous template bases (`N`, IUPAC codes) do not pair.

The Tm depends on the reaction. These optional settings describe it; the defaults are those of a typical qPCR reaction:

| Option | Default | Meaning |
|---|---|---|
| `--na` | 50 mM | monovalent cations (Na+, K+) |
| `--mg` | 3 mM | Mg2+ |
| `--dntp` | 0.8 mM | dNTP (they bind Mg2+) |
| `--oligo-conc` | 250 nM | each primer and probe |

The run's messages and `log.txt` list each oligo's Tm on a perfect match (a degenerate oligo's range, on one line). One below the minimum is flagged: it is unlikely to anneal anywhere at this temperature, and its assay to give a product in any sample. A site with a mismatched or unpaired end base can melt a little above the perfect match (its dangling base stacks on the duplex), so the flag is a warning, not a verdict: the report judges each site. To accept weaker sites, lower `--anneal-temp` (or the assay's `ta=`) or raise `--tm-margin`.

### Weighted 3'-end check (`--3p-window`, `--3p-penalty`)

A primer must also pass the 3' rule. DNA polymerase extends from the primer 3' end, so mismatches there matter far more than at the 5' end — and breaking a strong G/C pair near the terminus is worse than breaking an A/T pair. A duplex can melt well above the minimum and still extend poorly from a mismatched 3' end: the Tm does not see that, this rule does. The primer is aligned to its last base, so a mismatch two bases from the 3' end counts once, where it is (BLAST trims a mismatch near the end of its alignment together with the matching bases beyond it; 2.x read those bases back from the sample sequence, to the same effect). A 3' base beyond the end of a contig or read counts as a mismatch. Within the last `--3p-window` bases (default 5), every imperfection is scored:

| Imperfection | Penalty |
|---|---|
| Mismatch (or unaligned base) on the terminal 3' base | 3 |
| Mismatch 1–2 bases from the terminus | 2 |
| Mismatch 3 or more bases from the terminus | 1 |
| The broken pair involves a primer G or C within the last 3 bases | +1 |
| Insertion or deletion (see below) | the mismatch penalty of its position (3, 2 or 1 as above), +1 if a primer G or C within the last 3 bases has no template base, and +1 for the indel. Each base of an indel is scored. An extra template base between two primer bases is scored at the primer base on its 3' side, without the G/C point |

The sum must not exceed `--3p-penalty` (default **0**: a perfect 3' window is required).

Worked examples (with a window of 5):

| Situation | Penalty | Passes default (0)? |
|---|---|---|
| Perfect match over the whole window | 0 | yes |
| A/T mismatch 4 bases from the terminus | 1 | no — needs `--3p-penalty 1` |
| A/T mismatch on the terminal base | 3 | no — needs `--3p-penalty 3` |
| G/C mismatch on the terminal base | 4 | no — needs `--3p-penalty 4` |
| 1-base deletion in the template 2 bases from the terminus (A/T) | 3 (2 for its position, +1 for the indel; in 2.x 7, as 3 mismatches) | no — needs `--3p-penalty 3` |

A site must pass both rules: a tolerated 3' mismatch also lowers the site's Tm, which must still reach the minimum.

**Indels in the 3' window.** Since 3.0 the alignment places an indel wherever the primer then differs least from the template, the 3' window included, and the indel row of the table applies there. With the default `--3p-penalty 0` nothing changes: a site with an indel in the window is rejected, as before. With a higher one, a site with such an indel passes at a lower penalty than in 2.x. BLAST (`blastn-short`) keeps a gap in an alignment only when about 8 matching bases follow it, so it never placed an indel within about 7 bases of either end of a primer; 2.x compared those bases with the template one for one, and an indel showed as one mismatch for every base it shifts (the deletion above: 3 mismatches, penalty 7).

### The flag line (`--3p-flag-penalty`, since 3.1)

A mismatch at a primer's 3' end usually makes a reaction **late or weak**, not absent. Measured on published bench results ([validation](https://github.com/duceppemo/insilicoPCR/tree/master/validation), `SUMMARY.md`), primer pairs whose sites all reach the Tm and that the 3' rule alone refuses gave a product at the bench in 69 of 71 end-point cases at a 3' penalty of 1 to 3, against 3 of 33 at 5 or more; where a Ct is known, about half of those at 1 to 3 were late or lost at a low amount. Yet some assays rely on such a mismatch to tell two templates apart, and read a late reaction as negative.

So the default `--3p-penalty 0` stays, and a site that **reaches the Tm** and fails the 3' rule with a penalty above `--3p-penalty` and **at most the flag line** (`--3p-flag-penalty`; **off by default since 3.1.1**, 3 in 3.1.0) is kept as a *flagged* site. A product with a flagged primer site is listed in `report.tsv` with its penalty (`ThreePrimePenalty`) and called **`three-prime`** ("3' mismatch" in the HTML report): **neither positive nor negative**, a product a reaction may make late or weakly, or not at all ([Reports](Reports#the-calls)). In `samples.tsv` it is among the sample's `Products`, not among those `Detected`. Beside a product of the same assay that counts, the assay keeps its call and the cell's note names the flagged product. Where two primers of one role, or two assays of one reaction (`mix=`), make the same molecule, a product the 3' rule accepts is listed before a flagged one: a tube with both makes it.

**Off by default since 3.1.1.** The call was to be judged on a data set apart, with rules fixed before any run on it: Kayama et al. 2021, 72 primer sets on 31 templates, 2,232 gel results ([the record](https://github.com/duceppemo/insilicoPCR/blob/master/validation/results/2026-12-05_v3.1.0_kayama2021/README.md)). Release 3.1.0 called 7 of its pairs `three-prime`, all of which the gel shows amplified, but 7 pairs of 2 primer groups are too few to judge the call, and by the validation protocol it is off by default until another data set judges it. Give `--3p-flag-penalty 3` (or the window's **3' flag line**) to have it, as 3.1.0 did by default. **The call is experimental, and its removal is planned for 3.2** unless a data set that can judge it is found first; `no_product.tsv` will keep saying when the 3' rule alone refuses a site, with its Tm.

| Situation (window 5) | Penalty | With `--3p-flag-penalty 3` (at the default, 0, every row but the first is refused) |
|---|---|---|
| Perfect 3' window | 0 | accepted |
| One mismatch anywhere in the window, but a G/C one on the terminal base | 1 to 3 | flagged, when the site reaches the Tm |
| Two mismatches 3 or more bases from the terminus, or one of those with one 1-2 bases from it (A/T) | 2 or 3 | flagged, when the site reaches the Tm |
| A 1-base indel 3 or more bases from the terminus (an A/T or a G/C there), or 1-2 bases from it (A/T): the worked example above, a deletion 2 bases from the terminus, scores 3 | 2 or 3 | flagged, when the site reaches the Tm |
| G/C mismatch on the terminal base; two mismatches near the terminus; an indel on the terminal base | 4 or more | refused |
| A 3' base past the end of a contig or read | 3 or more (4 for a G/C base) | refused, not flagged: the base is not known to mismatch, and a product could span the break ([Primers at contig ends](Reports#html-report)) |

- **`3p=strict`**: an assay that relies on a 3' mismatch to stay negative (allele-specific, species-discriminating) declares it on one of its primers ([Primer FASTA Format](Primer-FASTA-Format#assays-that-rely-on-a-3-mismatch-optional)): none of its sites is flagged, and a product the 3' rule refuses is no product of it, as up to 3.0. With the default (`--3p-flag-penalty 0`) it changes nothing: it matters only when the flag line is above `--3p-penalty`.
- `--3p-flag-penalty 0` (the default since 3.1.1, or a value at or below `--3p-penalty`) flags nothing: the 3' rule as up to 3.0.
- `no_product.tsv` gives the Tm of the best site whatever refused it (empty for a 3' refusal up to 3.0), and the reason says when the 3' rule alone refuses it (*"...; it melts at 59.0 °C, so the 3' rule alone refuses it"*), why it is not flagged (*"and the flag line 3 (--3p-flag-penalty)"*, or *"and its assay declares 3p=strict"*), or, within the line, that its Tm is too low as well (*"within the flag line 3 (--3p-flag-penalty): reaching the Tm needed, it would give a 3' mismatch"*). A primer whose only sites are flagged ones that pair into no product is named (*"its only sites fail the 3' rule, kept by the flag line ..."*). An assay whose products are all flagged has no row there: they are in the report.
- **Not modelled**: how late. A flagged call is no prediction of a Ct, and the program cannot know how an assay is read.
- **Reads**: in 3.1 the calls made from reads (read-level calls, extended reads) keep the 3' rule as up to 3.0; a product of the mini-assembly's contigs is flagged like an assembly's. A flagged product does not keep an assay from being looked for in the reads.
- **The search**: a primer is looked up by its last 5 bases, as before; its places where they do not pair are found when they are within 3 substitutions of it (a primer of 17 bases or more; 2 for 13 to 16 bases, fewer for shorter ones), or share 8 bases in a row with it. A flagged site further from the primer than that (for example 5 substitutions, one of them in the 3' window, on a GC-rich template) can be missed. Looking primers up by every 4 bases, which finds more of them, made the search 11 to 17 times as long on assemblies. Compared with that look-up, the products missed on published test sets were 2 of 376 (Döring 2019 templates), none of 211 (Knight 2025) and 83 (eDNAssay), none of 5,852 on 1,794 *Brucella* genomes; on *E. coli* assemblies, products of one primer alone at chance sites of 4 to 6 substitutions.
- Of two readings of one place, one that passes the 3' rule is its site before a flagged one with fewer differences: the flag line only adds products.

### Probes are different

Hydrolysis probes (`-P`) report by 5'→3' exonuclease cleavage while hybridized, not by extension, so the primer 3' rule does not apply to them (their 3' end is blocked anyway). A probe site is accepted by the Tm rule alone, with the same minimum as the primers. Probes are typically longer and designed ~8–10 °C hotter than the primers, so a site with a mismatch or two usually still melts above the minimum: the Tm gives them the tolerance that 1.x gave through a separate budget (`--probe-mismatches`, removed in 2.0).

- Every probe base is compared with the template: a probe is aligned from end to end, as a primer is. Ambiguous template bases (`N`, IUPAC codes) do not pair.
- Probe bases beyond the end of the template (a probe hanging off a contig or read end) have no template: they lower the Tm.
- An accepted probe hit must lie entirely within the amplicon. Since 3.0 that is where a probe is looked for: at every base between the accepted primer sites of its assay that face each other, so that a probe site in a product is found whatever its mismatches.
- A product whose probe has no accepted site in it is still a product: since 3.0 it is reported, marked `ProbeDetected` `no`, with the probe's best site in it when the search kept one ([Reports](Reports#probe-detection-column)). The assay is not detected in that sample.

## Stage 2: amplicon calling

Two accepted primer hits are reported as an amplicon only when **all** of the rules below hold. The pairs looked at (since 0.15.3; before, the first only):

- an assay's forward primer with its reverse primer, as designed;
- **one primer alone**: an assay's forward primer with a forward primer of the same assay (itself, or another variant), or a reverse with a reverse. A primer that binds the plus strand at one place and the minus strand at another, facing within the size limit, as where a sequence repeats inverted, amplifies by itself in a real reaction. Such a product is reported under its assay, with its size check, and marked: `ForwardPrimer` and `ReversePrimer` name the same role (`toxA-F` and `toxA-F`, the first the one on the plus strand), `Pairing` is `one-primer`, and the HTML report tags it **one primer**. It does not make the sample positive for the assay (since 3.0): when such products are the assay's only ones, the report's grid shows **One primer alone** (①) and the call in `results.json` is `one-primer` (**Probe not detected** when the assay's probe does not detect it; the state of the contig ends or of the reads when they say more of the pair's own product); the gel draws its band hollow, a grey outline (dark grey when its probe does not detect it);
- **two assays that share a reaction**: when the primer file says assays are run in one tube (`mix=`, see [Primer FASTA Format](Primer-FASTA-Format#assays-in-one-reaction-multiplex)), any primer of one with any primer of the other, either role. Such a product is reported under the two assays' names joined by `+` (`stxQ+toxA`, its own column of the HTML report, with no size check and no probe asked for), with `Pairing` `two-assays`, and tagged **two assays**. Assays without `mix=` are run on their own and pair with no other.

In one reaction, a product at one place (contig, start, end, size) is reported once: two assays may repeat a shared primer under each one's ID, and the one molecule it makes would otherwise be listed under each assay and again as a product of the two. The row kept is the assay's designed product if one is, else a product of one primer, else of two assays; between equals, the first assay by name. For their designed product, assays with different probes each keep their row of the molecule (since 3.0): each probe detects it or not, and that is each assay's result, as in a duplex with a probe for each target or each allele. Reported once are the designed products of assays without a probe, and of assays with the same probe: of those, the one its probe detects, then the first assay by name. A product that one primer makes alone is reported once whatever the assays' probes: under the assay whose probe detects it (or that has none), then the first by name. Each other assay made the product too: its cell in the report's grid, and its call in `results.json`, are decided from that row by its own declared sizes and by what its own probe says of it, with a note saying where the row is listed (since 3.0; see [Reports](Reports#the-calls)). A product called from reads lies on a read of its own, so there two assays' products are one molecule when their primers have the same sequences and make the same size; a degenerate primer counts by the sequence it was found as (since 3.0; before, as written, and its product was listed again beside that of an assay whose primer is one of its sequences). Assays run on their own each report what their primers make, since each is its own tube.

FASTQ input: products called from the reads themselves ([read-level calls](Reports#fastq-mode-and-false-negatives)), and from extended reads, are an assay's forward with its reverse primer only, and so are the products the FASTQ steps count as the assay's own (in the diagnostics, and to decide which assays reads are extended for): a read folding back on one primer, or two reads of two assays, is no call. The mini-assembly, searched like an assembly, gives the others.

1. **Same contig.** Both primers hit the same input sequence.
2. **Opposite strands, convergent.** One primer anneals to the plus strand and extends rightward; the other anneals to the minus strand and extends leftward — and they must face each other. Divergent (back-to-back) and same-strand pairs never amplify and are rejected, except on a circular sequence, where a back-to-back pair faces each other across the origin (see [Reports](Reports#circular-sequences)). Primers may overlap head to head (a product shorter than the two primers together), as long as each primer's 3' end lies on bases of the other primer that pair with the template, unbroken, up to that primer's 3' end: past every base of it that does not pair, wherever it is: a mismatch, an indel, or a base past the end of the sequence (then no primer may overlap it). A 3' end on such a base would sit on a mismatch in the strand the other primer made. Since 1.0. The assay may legitimately sit on either strand of your genome: `Strand` in the report shows `+` when the forward primer matched the plus strand, `-` when the assay matched the reverse strand.
3. **Product size limits.** The product (one primer, the template between the two primers' 3' ends, and the other primer) must be at least `--min-length` (default 0) and at most `--max-length` (default **5000 bp**). Both primers count in full, including 5' bases left unaligned and bases that lie beyond a contig end, so a product on a contig that stops inside a primer is sized as on a complete template: at the contig's start, `AmpliconSize` then exceeds the span of `GenomeLocation`, which starts at base 1; at its end, `GenomeLocation` runs past the contig's last base. An indel in a primer site does not change `AmpliconSize`: the primer, not the site, is copied into the product (before 0.15.3 it changed the size by its length). `GenomeLocation` is the template's, from one primer site's 5' end to the other's: for an indel inside a primer site, its span differs from `AmpliconSize` by the indel's length. (In 2.x an indel within about 7 bases of a primer's end, which BLAST does not place, was not seen: near the 3' end it shifted the size by its length, and the location was worked out as if the site had none.) This suppresses "phantom" products from primer sites that are tens of kilobases — or megabases — apart, which would never amplify in a real reaction. Set `-l 0` to disable the cap (e.g., for long-range PCR assessments).
4. **Probe assays only: probe inside the product.** For an assay that defines a `-P` probe, the product is detected only if an accepted probe hit lies entirely within the amplicon (a product of one primer alone too; a product of two assays is reported whatever probe sees it). Since 3.0 a product without one is still reported, with `ProbeDetected` `no` ([above](#probes-are-different)); up to 2.x it had no row. Probe-less assays in the same primer file are reported on their primer pair alone (per-assay decision; mixing both kinds in one run is supported since 0.8.0).

## Typical settings

| Goal | Suggested options |
|---|---|
| Assay validation (default) | none: sites melting at 55 °C or more, perfect 3' window |
| List the products a 3' mismatch alone refuses, apart (since 3.1; the default in 3.1.0 only) | `--3p-flag-penalty 3` |
| The reaction anneals at another temperature | `--anneal-temp 58` (sites then need 53 °C) |
| Assays published at different temperatures | `ta=<°C>` on a primer header of each ([Primer FASTA Format](Primer-FASTA-Format#annealing-temperature-optional)) |
| Accept weaker sites, perfect 3' end | `--tm-margin 8` (or a lower `--anneal-temp`) |
| Also tolerate one distal (positions 4–5) 3'-window mismatch | `--3p-penalty 1` |
| A master mix with other salt or oligo amounts | `--na`, `--mg`, `--dntp`, `--oligo-conc` |
| Long-range PCR | `-l 20000` (or `-l 0` for no limit; FASTQ read extension still reaches 5000 bases each way then) |
| Check product sizes (qPCR or PCR) | declare them in the primer file (`size=`, `other=`, see [Primer FASTA format](Primer-FASTA-Format)): every product is still reported, labelled by its size |

## Degenerate primers

A primer or probe with IUPAC degenerate bases stands for several sequences (`...R...Y...` for 4), and is one oligo of the run: the reports name it by its ID in the primer file, whichever of its sequences binds.

- **Each sequence is judged as an oligo of its own.** Every sequence the oligo stands for is searched for, and the Tm and the 3' check are worked out for each, at the run's oligo concentration (`--oligo-conc`), not at its share of it: a degenerate position never counts as a mismatch where one of its bases pairs. A site is the oligo's when one of its sequences is accepted there.
- **One row per product.** Several of its sequences (or several primers of one role, `assay-F_1`, `assay-F_2`) can make the same product; it is reported once, with the mismatches and the Tm of those that bind best (fewest primer mismatches, then fewest probe mismatches, then fewest primer bases unpaired at the 5' end), as for a product called from reads.
- **How many sequences.** The run's messages and `log.txt` give each degenerate oligo's Tm on a perfect match as a range, with the number of its sequences; the HTML report's run details list the degenerate oligos with that number.

Up to 2.x the report named the sequence found, by the oligo's ID and a number (`toxA-F_3`); since 3.0 it names the oligo (`toxA-F`). The sample's table of sites still names the sequence ([Primer FASTA Format](Primer-FASTA-Format#degenerate-bases)). Before 0.15.2, each pair of sequences that made a product gave a row of its own: up to 64 rows for one product of two primers with three degenerate bases each.

## The search for primer sites

Since 3.0 insilicoPCR finds primer and probe sites itself. 2.x searched with BLAST+ (`blastn-short`).

- **A primer is looked up by its last 5 bases**, on both strands of every sequence. With the default 3' rule a site is accepted only when those bases pair, so every site the rule can accept is looked at, whatever its other mismatches. With a 3' rule that takes mismatches (`--3p-penalty` above 0, or a window under 5), a primer is looked up by every 4 bases in a row it holds.
- **At each such place the primer is aligned from end to end** on the sequence, so as to differ least from it: 2 for a mismatch, 3 for each base of an indel. That one alignment gives the site's location, its mismatches, its 3' penalty, and the place the oligo lies at for its Tm. The template under the oligo may be longer or shorter than the oligo by at most 2 bases, or a tenth of the oligo's length when that is more (3 for a 30-mer, 4 for a 43-mer), whichever way the site is found: a place where the template under the oligo, or under any stretch of it from its start, is longer or shorter than the oligo by more than that is not a site.
- **The place is kept when the oligo can melt there at the minimum Tm.** A lower limit of the duplex's free energy tells it without working the Tm out, and it is proved from the Tm calculation, not fitted to examples: no site the rules accept is left out (a flagged one, since 3.1, is found within the reach given in [the flag line](#the-flag-line---3p-flag-penalty-since-31)) ([Architecture](Architecture#the-site-finder-cacanadainspectionfinder)).
- **A probe is looked for inside the products** of its assay's primers, at every base between them.
- A sequence is searched whole, whatever its length, and a circular one as a circle.

What this changes from 2.x:

- **Sites BLAST could not find are found.** BLAST needs 7 matching bases in a row somewhere in a site: a 20-base site with mismatches at bases 2, 8 and 15, melting at 56 °C, has none, and 2.x gave no product for it. In the [benchmark](Benchmark)'s 1,320 planted sites, the search finds every site the rule accepts and no other; BLAST, judged by the same rule, differed on 15.
- **The Tm is that of the oligo where it is aligned.** 2.x let the Tm calculation look for its own alignment, in a window around the BLAST hit that took in the bases beside the site: the oligo slid along its own site could be taken for the site, and a site's Tm moved by up to 2 °C with the bases beside it. On a perfect site the two Tms are the same number; on a site with one substitution they are the same in 98 of 100. The sites accepted differ for 1 in 1,000 of the sites of ordinary primers, and 4 in 1,000 for primers melting above 66 °C, most of them accepted now and rejected before.
- **An indel in the 3' window** is scored as an indel ([above](#weighted-3-end-check---3p-window---3p-penalty)); only runs with `--3p-penalty` above 0 can tell.
- **Gap characters** (`-`) in a sequence are left out, wherever they are; blastn refused a file whose first sequence line held nothing else.
- **BLAST's e-value (`-e`, `--evalue`) is removed**, from the command line and from the window: there is no such cut-off in the search. A command line that still gives one is told so, and does not run.
- **BLAST+ is no longer bundled, nor needed**: a run starts no `blastn` and makes no database of the primers (`primer_tmp.fasta.n*`).

**Comparing with 2.x.** 3.0 holds no BLAST: to see what the change of search does to your own samples, run a 2.x release on them beside it. The [benchmark](Benchmark) does so for its cases (`--app`). A run's settings say `Search for primer sites: the program's own` (in the run's messages, `log.txt` and the HTML report), where 2.x listed BLAST's e-value.
