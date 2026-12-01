# insilicoPCR Wiki

Welcome to the insilicoPCR Wiki.

This is the detailed documentation for users and developers. The repository README is intentionally compact; the Wiki should be the main manual for installing, running, troubleshooting, and developing the application.

> This `docs/wiki/` directory is a source-controlled mirror of the GitHub Wiki content. After editing pages here, publish them with `scripts/docs/publish-wiki.sh` (see [Publishing to GitHub Wiki](Publishing-to-GitHub-Wiki)).

## Getting Started

- [Installation](Installation)
- [Portable Releases](Portable-Releases)
- [First Analysis](First-Analysis)
- [Tutorial: Mixed PCR + qPCR](Tutorial-Mixed-PCR-qPCR)

## User Guide

- [User Guide](User-Guide)
- [GUI Overview](GUI-Overview)
- [Running Analyses](Running-Analyses)
- [Primer FASTA Format](Primer-FASTA-Format)
- [Standard PCR vs qPCR](Standard-PCR-vs-qPCR)
- [Amplicon Calling](Amplicon-Calling)
- [Reports](Reports)
- [Limitations](Limitations)
- [Synthetic Gel Visualizer](Synthetic-Gel-Visualizer)
- [Command-line Interface](Command-line-Interface)
- [Troubleshooting](Troubleshooting)
- [FAQ](FAQ)

## Developer Guide

- [Developer Guide](Developer-Guide)
- [Architecture](Architecture)
- [Runtime Layout](Runtime-Layout)
- [Build System](Build-System)
- [Release Pipeline](Release-Pipeline)
- [Contributing](Contributing)

## What insilicoPCR does

insilicoPCR performs in silico PCR analysis against genome assemblies and sequencing reads.

Supported input types include:

- genome assemblies: `.fasta`, `.fa`, `.fna`, `.ffn`, `.fsa`, plain or (since 0.12.1) gzipped
- sequencing reads: `.fastq`, `.fq`, plain or gzipped (`.fastq.gz`, `.fq.gz`): short reads (Illumina, MGI, Element, Ion Torrent), single or paired. Long reads (Nanopore, PacBio) are not analysed since 3.0: give their assembly
- directories containing multiple FASTA or FASTQ files

The application supports both:

- a JavaFX graphical desktop interface
- a command-line interface for batch runs and pipelines

Reported amplicons are restricted to primer pairs that could plausibly amplify in a real reaction: primer sites whose Tm on the template reaches the annealing temperature less a margin (since 2.0; a probe site that does decides whether a qPCR assay detects the product), convergent orientation on opposite strands, a configurable product size limit, and a weighted 3'-end mismatch check. See [Amplicon Calling](Amplicon-Calling).

Every such product is reported, whatever its size, as a real PCR would amplify it. Results come as a TSV table and as a self-contained [HTML report](Reports#html-report) whose sample-by-assay grid shows which samples are positive for which assay. When the primer file [declares the product size](Primer-FASTA-Format#declaring-product-sizes-optional) an assay is designed to give, products of that size are told apart from products of any other size.

Portable releases include Java, JavaFX and BBMap, so end users do not need to install these tools separately. On Linux, conda installs insilicoPCR with them from Bioconda (see [Installation](Installation#with-conda-bioconda)).

## Works with primer-finder

[primer-finder](https://github.com/duceppemo/primer-finder) finds the sequences that tell one group of genomes from another, designs selective (q)PCR assays on them, and writes primer FASTA files in exactly the format insilicoPCR reads. Its `design --insilico-pcr` option also runs insilicoPCR against both genome groups and reports which assays amplify every target genome and none of the others. primer-finder 1.14.0 and newer require insilicoPCR 2.1.0 or newer; primer-finder 1.13.0 is the release for insilicoPCR 0.12.0 to 0.14.0.
