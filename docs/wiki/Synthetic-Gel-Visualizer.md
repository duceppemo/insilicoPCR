# Synthetic Gel Visualizer

The synthetic gel visualizer displays consolidated PCR results as gel-like bands.

It is intended as a quick visual review tool for expected amplicon size patterns across samples and targets.

![Synthetic gel of five samples and two assays](https://raw.githubusercontent.com/duceppemo/insilicoPCR/master/docs/assets/gel/synthetic-gel.png)

Each lane is a sample and each band an amplicon of the consolidated report, coloured by assay, next to a size ladder. In this example (five FASTA files, two assays, exported with `--gel`), `isolate_01` to `isolate_03` give the `toxA` product at 312 bp, `isolate_04` gives it at 583 bp, a product of another size that the report lists like any other, and `isolate_05` gives no product: its lane is loaded but empty.

## What it uses

The visualizer reads consolidated report data produced by an insilicoPCR run.

It uses information such as:

- sample name
- target or assay name
- amplicon size
- report rows from the consolidated report

## When to use it

Use the synthetic gel visualizer to:

- inspect whether expected amplicon sizes are present
- compare band patterns across samples
- quickly spot unexpected amplicon sizes
- produce a gel-style image for review or discussion

## Opening the gel viewer

After a GUI run finishes, use the gel viewer button in the application.

The application can also open previous run folders or consolidated report TSV files when available.

A run of more than 100 samples is shown 100 samples (one gel) at a time: **Previous gel** and **Next gel** (or Page Up and Page Down) turn the pages, and a search that finds nothing on the gel shown turns to the first gel with a match. Every gel has the same tools: band selection, search, colours, zoom and saving (the current gel, as `gel_page_002.png` and so on). Before 0.15.2, such a run opened a simpler viewer, without selection or the band menu, that drew its bands differently. `--gel` pages a run the same way: one picture per 100 samples, `gel_page_001.png` and on (before 0.15.2, one picture of every lane, too large for a run of a few hundred samples).

**Color** draws the bands in black, as on a stained gel, **By assay** (each band in its assay's colour, with an assay legend; the `--gel` picture is drawn this way; **By gene** before 1.0) or **By size check**. By size check, each band shows what its size is for its assay, as the report's `SizeCheck` column says when the primer file declares sizes (see [Declaring product sizes](Primer-FASTA-Format#declaring-product-sizes-optional)): green for the target size, amber for another known product (`other=`), red for an unexpected size, and blue for an assay that declares no size ("Amplified", as the HTML report names it), with a legend of those shown (a long legend scrolls); the products that do not count for their assay are drawn apart, by assay and by size check (below). Coloured, products of one size that differ in what colours them, which run together on a gel and are drawn as one band in black, are drawn as one band each, 3 px apart, so that each can be told. Changing the colours lets go of the selection.

**A product its probe does not detect** (an assay with a probe whose probe has no accepted site in the product; `ProbeDetected` `no` in the report, since 3.0) has a band, since the primers make it. By assay and by size check it is drawn in a colour of its own, dark grey, apart from a detected product of the same size, and the legend lists **Probe not detected** when the gel has such a band. In black it is a band like the others. Its tooltip says the probe does not detect it, also when it runs in one band with other products, and searching `probe not detected` shows these bands.

**A product of one primer alone** (one primer on both strands, where its site repeats inverted; `Pairing` `one-primer` in the report) has a band, since a tube would give it. By assay and by size check it is drawn **hollow**: a grey outline and no fill, as its cell in the report's grid has a dashed outline, and the legend lists **One primer alone**, with a hollow swatch, when the gel has such a band (since 3.0, as the report no longer counts it as positive; before, it had its assay's colour, or by size check the colour of its size: green at the target size). A hollow band is two thin lines closed at their ends, the same whatever its size, and no taller than the place of a band: beside other bands of its size it keeps its own lines. Its hover text says "one primer", and the search finds by `one primer alone` every product of one primer alone, whatever its band's look. One its probe does not detect is dark grey, as any such product; one that is a minority product (held by under the share of the reads a call needs, `--read-min-fraction`) is still drawn as a product of one primer alone, as the report's grid has it.

**A minority product** (called from reads, or on a contig of the mini-assembly, with the reads that hold it under `--read-min-fraction` of those that could; `Minority` `yes` in the report, since 3.0) has a band too, since the sample's reads, or a contig built of them, hold the product. By assay and by size check it is drawn in a light grey, a faint band, apart from the same product where it counts, and the legend lists **Minority product** when the gel has such a band. In black it is a band like the others. Its tooltip gives the reads that hold it and those that could, and searching `minority product` shows these bands.

**A product the 3' rule alone refuses** (a flagged primer site, since 3.1: the site melts high enough, the 3' rule refuses it up to `--3p-flag-penalty`; `ThreePrimePenalty` in the report) has a band, since the Tm allows the product. By assay and by size check it is drawn in a greyish tan, apart from the products that count, and the legend lists **3' mismatch** when the gel has such a band: a reaction may make it late or weakly, or not at all. In black it is a band like the others. Its tooltip gives the 3' penalty, and searching `3' mismatch` shows these bands.

The hover text and band details give each product's size check (`Size check: unexpected`), and the search finds it: searching `unexpected` shows the products of a size the primer file does not declare, and Ctrl+A then selects those of the gel shown. On a run of several gels, the count says how many match on the gel shown and on all gels (`2 matches on this gel, 7 on all gels`), counting bands as the gel shown draws them, and a search with no match on the gel shown turns to the first gel with one. Nothing is left out: every product is drawn, whatever its size. Before 0.15.2 the gel did not read the size check: a product of the wrong size looked like any other band.

The hover text also says how each primer and the probe bind: their mismatches and indels (and those in the 3' window), unpaired 5' bases and Tm, as `report.tsv` gives them, the weakest site (the oligo whose site melts lowest), and what the call was made on (the assembly, or the reads that support it). For co-migrating products it gives each one's weakest site, and **Band details** each one's binding, contig, location and strand. A saved SVG keeps the same text as each band's title. The search finds a band by primer or probe ID too: `GamelRos-R` shows every product that primer made.

Opening the viewer writes nothing. **Save PNG...**, **Save SVG...** and **Save PDF...** save the gel shown as `--gel` draws it: the whole gel at its own size, whatever the zoom or the window's size, with the band colours shown and their legend, but without the hover and selection outlines or the fading of bands a search does not match (before 0.15.2, PNG and PDF were a snapshot of the window with those, SVG was not, and none had the legend). They offer `gel.png` (`.svg`, `.pdf`) beside the report, in the run's folder, the name `--gel` writes (`synthetic_gel_report.png` up to 2.x). Before 0.15.1 the viewer saved a PNG under the name `--gel` wrote each time it opened, replacing a `--gel` picture, and could not open a run in a folder it could not write to.

## Interpretation

Each displayed band represents a predicted PCR amplicon from the consolidated report.

The visualizer is not a replacement for reviewing the detailed reports. It is a visual summary of the report data.

Always confirm important results in the detailed or consolidated report tables.

For a view that names the positive samples and compares each product with the size the assay is designed to give, open the [HTML report](Reports#html-report) of the run (**View HTML Report**).

## Standard PCR vs qPCR mode

The gel visualizer depends on the consolidated report.

The gel shows exactly what the consolidated report contains. For an assay that defines a `-P` probe, a product its probe does not detect has a band too, in its own colour (above; up to 2.x it had none); probe-less assays produce bands from their primer pair alone (mixed runs are supported since version 0.8.0).

## Limitations

The synthetic gel is a visualization of predicted results. It does not simulate every physical property of a real electrophoresis gel.

It should be used for review and communication, not as the only source of interpretation.

## Recommended workflow

1. Run insilicoPCR.
2. Review the console/log output for errors.
3. Review detailed and consolidated reports.
4. Open the synthetic gel visualizer.
5. Use the gel view to compare amplicon patterns across samples.
6. Export or capture the gel view if needed for documentation.
