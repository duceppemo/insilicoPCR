# insilicoPCR

<p align="center">
  <img src="docs/assets/banner.svg" alt="insilicoPCR banner" width="100%">
</p>

<p align="center">
  <strong>Portable in silico PCR and qPCR for genome assemblies (FASTA) and sequencing reads (FASTQ)</strong>
</p>

<p align="center">
  <a href="../../actions"><img alt="Build" src="https://img.shields.io/github/actions/workflow/status/duceppemo/insilicoPCR/ci-portable-release.yml?branch=master&label=build"></a>
  <a href="https://codecov.io/gh/duceppemo/insilicoPCR"><img alt="Coverage" src="https://codecov.io/gh/duceppemo/insilicoPCR/graph/badge.svg"></a>
  <a href="../../releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/duceppemo/insilicoPCR?display_name=tag"></a>
  <a href="https://doi.org/10.5281/zenodo.23924905"><img alt="DOI" src="https://zenodo.org/badge/DOI/10.5281/zenodo.23924905.svg"></a>
  <a href="../../wiki"><img alt="Wiki" src="https://img.shields.io/badge/docs-Wiki-0ea5e9"></a>
  <img alt="Java" src="https://img.shields.io/badge/Java-25-blue">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Windows%20%7C%20Linux-14b8a6">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/github/license/duceppemo/insilicoPCR"></a>
</p>

---

## Overview

**insilicoPCR** is a desktop and command-line application that tests PCR and qPCR assays *in silico* against **genome assemblies (FASTA)** and **sequencing reads (FASTQ)**. It reports the amplicons that could form in a real reaction: primer sites that melt at the annealing temperature, convergent on opposite strands, within a product size limit, and free of destabilizing 3'-end mismatches (since 3.1, with `--3p-flag-penalty`, a product that only a 3'-end mismatch keeps from counting can be listed apart, as a 3' mismatch). Use it to validate an assay design against reference genomes, to check **inclusivity** across target strains and **exclusivity** against near neighbours, to predict amplicon sizes, and to find out why an assay fails on particular isolates.

*Keywords: in silico PCR · virtual PCR · electronic PCR (e-PCR) · qPCR · TaqMan probe · primer specificity · assay validation · inclusivity / exclusivity testing · amplicon prediction · primer mismatch analysis · BBMap · molecular diagnostics · food safety · genomics*

<p align="center">
  <img src="docs/assets/workflow.svg" alt="insilicoPCR workflow" width="100%">
</p>

## Features

- **Assemblies and reads.** FASTA genomes are searched directly; short reads in FASTQ (Illumina and the like; single or paired, gzipped or not) are baited and mini-assembled first, and a product the mini-assembly misses is called from the reads themselves, even one longer than a read. Long reads (Nanopore, PacBio) are not analysed: give their assembly.
- **PCR and qPCR in one primer file.** An assay with a probe is detected only when the probe sits inside the amplicon; a product without it is still reported, marked as not detected. Degenerate (IUPAC) primers are searched as every sequence they stand for, and reported under their own name.
- **Realistic amplicon calling.** Each primer and probe site is judged by its Tm on the template (Primer3's thermodynamic alignment, built in), the same rule for every assay. Primers must face each other on one contig, within a size limit, with a weighted 3'-end mismatch check that knows a terminal G/C mismatch is worse than an A/T one. Every product a tube would make is found: of one primer alone at an inverted repeat, of two assays sharing a multiplex reaction (`mix=`), and across the origin of a circular plasmid or chromosome.
- **Sequence rules and one Tm.** A product is reported when its primer sites melt at the annealing temperature (`--anneal-temp`, default 60 °C, or an assay's own `ta=` in the primer file) less `--tm-margin` (default 5 °C) or above, face each other and lie within the size limits. Nothing models primer dimers, hairpins, efficiency or multiplex competition. The cases where it can miss a product are on [Limitations](https://github.com/duceppemo/insilicoPCR/wiki/Limitations).
- **Every product is reported, whatever its size**, as a real PCR would amplify it. Declare the size an assay is designed to give and each product is labelled `target`, `other` or `unexpected`.
- **Faulty input is named, not skipped.** Every file is checked before the run: an empty library, a download cut short or a malformed read leaves its sample out with a warning, and the other samples are run.
- **Reports you can read.** A self-contained HTML report, a TSV table with each site's Tm and mismatches, a table of the assays that gave no product and why, and a synthetic gel whose bands, on hover, say how each primer and probe binds and what the product was called on.
- **Nothing to install.** One portable ZIP for Windows or Linux holds the desktop app, the command line, Java and BBTools. On Linux, conda installs it too, from Bioconda.
- **Works with [primer-finder](https://github.com/duceppemo/primer-finder)**, which designs selective (q)PCR assays and writes primer files in this format.

### Which samples are positive?

The HTML report answers it at a glance: one row per sample, one column per assay, the product size in each cell.

<p align="center">
  <img src="docs/assets/report/html-report-grid.png" alt="HTML report of five samples and two assays: summary tiles, a sample-by-assay grid with the product size in each cell, and a card per assay naming the positive samples" width="640">
</p>

Here both assays declare their product size. Green cells are products of that size; `isolate_04` gives the `toxA` product at 583 bp, which is reported and marked as an unexpected size instead of being counted as positive.

### The same results as a gel

<p align="center">
  <img src="docs/assets/gel/synthetic-gel.png" alt="Synthetic gel of five samples and two assays: a size ladder, then one lane per sample with a band per amplicon, coloured by assay" width="640">
</p>

### Desktop app or command line

<p align="center">
  <img src="docs/assets/gui/main-window.png" alt="The insilicoPCR window after a run: input, primer and output paths, threads and annealing temperature, the settings buttons, the run log, and the buttons to view the gel image and the HTML report" width="640">
</p>

## Quick Start

**1. Download** the portable ZIP for your system from the [Releases](https://github.com/duceppemo/insilicoPCR/releases) page and extract it. Nothing else needs to be installed.

Or, on Linux, install it with conda, then run `insilicoPCR` in place of the launcher (with no option, it opens the window). Bioconda's package can be behind the latest release: `insilicoPCR --version` says which one you have ([Installation](https://github.com/duceppemo/insilicoPCR/wiki/Installation#with-conda-bioconda)).

```bash
conda create -n insilicopcr -c conda-forge -c bioconda insilicopcr
conda activate insilicopcr
```

**2. Write a primer file.** It is a FASTA file in which each ID ends in `-F` (forward), `-R` (reverse) or `-P` (probe, qPCR assays only); the text before the suffix names the assay. `size=` is optional and declares the expected product size:

```fasta
>toxA-F size=312
ATGCGTACGTTAGCTAGCTA
>toxA-R
TCGATCGATACGCGTACGTA
```

An assay published at an annealing temperature other than the run's (`--anneal-temp`, default 60 °C) can give it with `ta=` on the same header, such as `>toxA-F size=312 ta=55`.

**3. Run it.** Start the desktop app with `./run-insilicoPCR.sh` on Linux, or by double-clicking `run-insilicoPCR.bat` on Windows. Choose the input (a FASTA/FASTQ file or a folder of them), the primer file and an output folder, then click **Run**.

Or use the command line, from the extracted folder:

```bash
./runtime/linux/jdk/bin/java -jar insilicoPCR.jar -i genomes/ -p primers.fasta -o results/
```

**4. Read the results.** Open `results/report.html` in a web browser (in the desktop app: **View HTML Report**). For a script, the same results are in `results.json`. `report.tsv` has one row per amplicon, `samples.tsv` lists every sample with its number of products, and `no_product.tsv` says why an assay gave no product in a sample.

Next steps: the [tutorial](https://github.com/duceppemo/insilicoPCR/wiki/Tutorial-Mixed-PCR-qPCR) runs two assays on public *Listeria* genomes and reads, and the [command-line reference](https://github.com/duceppemo/insilicoPCR/wiki/Command-line-Interface) lists every option.

## Documentation

Everything else is in the [Wiki](https://github.com/duceppemo/insilicoPCR/wiki):

| To do this | Read |
|---|---|
| Install and run a first analysis | [Installation](https://github.com/duceppemo/insilicoPCR/wiki/Installation) · [First Analysis](https://github.com/duceppemo/insilicoPCR/wiki/First-Analysis) · [Tutorial](https://github.com/duceppemo/insilicoPCR/wiki/Tutorial-Mixed-PCR-qPCR) |
| Use the desktop app or the command line | [GUI Overview](https://github.com/duceppemo/insilicoPCR/wiki/GUI-Overview) · [Command-line Interface](https://github.com/duceppemo/insilicoPCR/wiki/Command-line-Interface) (all options) |
| Write primer files | [Primer FASTA Format](https://github.com/duceppemo/insilicoPCR/wiki/Primer-FASTA-Format) · [Standard PCR vs qPCR](https://github.com/duceppemo/insilicoPCR/wiki/Standard-PCR-vs-qPCR) |
| Understand a call | [Amplicon Calling](https://github.com/duceppemo/insilicoPCR/wiki/Amplicon-Calling) · [Reports](https://github.com/duceppemo/insilicoPCR/wiki/Reports) · [Limitations](https://github.com/duceppemo/insilicoPCR/wiki/Limitations) · [Synthetic Gel Visualizer](https://github.com/duceppemo/insilicoPCR/wiki/Synthetic-Gel-Visualizer) |
| Fix a problem | [Troubleshooting](https://github.com/duceppemo/insilicoPCR/wiki/Troubleshooting) · [FAQ](https://github.com/duceppemo/insilicoPCR/wiki/FAQ) |
| Build or contribute | [Developer Guide](https://github.com/duceppemo/insilicoPCR/wiki/Developer-Guide) · [Build System](https://github.com/duceppemo/insilicoPCR/wiki/Build-System) · [Architecture](https://github.com/duceppemo/insilicoPCR/wiki/Architecture) · [Release Pipeline](https://github.com/duceppemo/insilicoPCR/wiki/Release-Pipeline) |

The Wiki pages are kept in this repository under [`docs/wiki/`](docs/wiki/).

## Citation

If you use insilicoPCR in published work, please cite it via the repository DOI (see the Zenodo badge above, or [`CITATION.cff`](CITATION.cff)):

```bibtex
@software{insilicopcr,
  title  = {insilicoPCR},
  author = {Duceppe, Marc-Olivier},
  url    = {https://github.com/duceppemo/insilicoPCR},
  year   = {2026}
}
```

Please also cite the underlying tools: Primer3, whose thermodynamic alignment gives the Tm, and BBMap (BBDuk/BBMerge/Tadpole). Up to 2.x, also NCBI BLAST+.

## License

Copyright (C) 2026 His Majesty the King in Right of Canada, as represented by the Canadian Food Inspection
Agency.

insilicoPCR is free software: you can redistribute it and/or modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either version 3 of the License, or (at your
option) any later version. It is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See
[LICENSE](LICENSE) for the full text.

Releases up to 1.x were published under the MIT License, and stay under it.
