# Installation

insilicoPCR is distributed as portable ZIP archives for Linux and Windows, and as a [Bioconda](https://bioconda.github.io/) package for Linux.

The portable releases are the recommended installation method for end users because they include the application and its required runtime tools. The Bioconda package suits those who manage their tools with conda (see [With conda](#with-conda-bioconda)).

## System requirements

| | Linux | Windows |
|---|---|---|
| System | 64-bit x86 (x86-64): Rocky Linux/RHEL 8 and later, Debian 10 and later, Ubuntu 20.04 and later (the systems 2.x ran on, whose BLAST+ needed glibc 2.28; 3.0 bundles no BLAST+, and older systems may run it, untested) | 64-bit Windows 10 or 11 (x64) |
| Window | GTK 3 (installed with any desktop); the command line needs no display | |
| Disk | about 265 MB to download, 450 MB extracted, and room for the results (FASTQ mode keeps its baited reads, a few percent of the input) | about 260 MB to download, a similar size extracted |

macOS and ARM processors are not supported: the bundled Java and JavaFX are built for x86-64.

Memory: FASTA input needs little. FASTQ input runs the BBTools programs in three quarters of the memory the computer has free, shared by the samples processed at once; a sample that runs out of its share is run again alone with all of it. See [Threads and memory in FASTQ mode](Command-line-Interface#threads-and-memory-in-fastq-mode).

## Download

Download the latest release from:

https://github.com/duceppemo/insilicoPCR/releases

Choose the archive for your operating system:

| Operating system | Archive |
|---|---|
| Linux | `insilicoPCR-<version>-linux-x64.zip` |
| Windows | `insilicoPCR-<version>-windows-x64.zip` |

## Extract

Extract the ZIP archive to a writable folder.

Do not run the program directly from inside the compressed ZIP archive.

Keep the extracted folder intact. The launcher expects the bundled runtime files to stay beside the application.

## Linux

Open a terminal in the extracted folder and run:

```bash
chmod +x run-insilicoPCR.sh
./run-insilicoPCR.sh
```

Starting from the terminal is recommended because startup messages and errors are displayed directly in the console.

## Windows

Open the extracted folder and double-click:

```text
run-insilicoPCR.bat
```

You can also run it from PowerShell:

```powershell
.\run-insilicoPCR.bat
```

## Included software

Each portable release includes:

- insilicoPCR
- OpenJDK 25 (LTS) runtime
- JavaFX 27.0.1 runtime
- BBTools/BBMap 40.06 (BBDuk, BBMerge and Tadpole, used in FASTQ mode)
- platform launcher script

No separate Java, JavaFX or BBMap installation is required (up to 2.x the ZIPs also held NCBI BLAST+; since 3.0 insilicoPCR finds primer sites itself). Their versions are in `VERSIONS.txt` (Linux ZIP since 0.15.3, Windows ZIP since 2.1), and each run writes them in `log.txt` and in the HTML report's run details (`Tools:`). Their licenses are in `THIRD-PARTY-NOTICES.md` and `third_party/`.

## Launcher options

The launcher passes its arguments to insilicoPCR: without any, it opens the window; with them, it runs on the command line.

```bash
./run-insilicoPCR.sh --version
./run-insilicoPCR.sh --help
./run-insilicoPCR.sh -i assemblies/ -p primers.fasta -o results/
```

See [Command-line Interface](Command-line-Interface) for every option.

## With conda (Bioconda)

On Linux x64, conda installs insilicoPCR with Java and BBTools from the bioconda and conda-forge channels:

```bash
conda create -n insilicopcr -c conda-forge -c bioconda insilicopcr
conda activate insilicopcr
insilicoPCR --version
insilicoPCR -i assemblies/ -p primers.fasta -o results/
```

`insilicoPCR` (or `insilicopcr`) takes the same options as the launcher of a ZIP and, without any, opens the window. The package is made from the ZIP without a runtime (below); Bioconda's package is updated after each release, and an update that changes the recipe waits for a review by Bioconda's maintainers: the package can be behind the latest release, by more than one. `conda search -c bioconda insilicopcr` lists the versions it has, and `insilicoPCR --version` says which is installed. When it is behind, the latest release runs in a conda environment from the ZIP without a runtime (below). conda chooses the newest Java (25 or later) and BBTools (40.x) the channels have (the package of 2.x also installs BLAST+, which 3.0 does not use); `log.txt` names those a run used. BBTools 40.06 changed how Tadpole assembles by default: since 3.1.1 the program keeps the assembly of 40.05 with it, but a release before 3.1.1 given 40.06 assembles the reads its new way (a few more products on contigs). To run an older release as it was tested, pin BBTools: add `'bbmap=40.05'` to the environment. If conda says the package is not available, its copy of the channel index may be older than the package: `conda clean --index-cache`, then create the environment again.

## Without the bundled programs (package managers, containers)

Since 1.0.1, each release also has `insilicoPCR-<version>-linux-x64-no-runtime.zip` (about 9 MB): insilicoPCR and its libraries, without Java and BBTools. The Bioconda package is made from it. It is for an environment that provides those programs already, such as a conda environment or a container:

| Program | Version | Found as |
|---|---|---|
| Java | 25 or later | `JAVA_HOME`, or `java` on `PATH` |
| BBTools | 40.04 to 40.06 tested; with 40.06, since 3.1.1, the program gives Tadpole `assemblydefaults=f` to assemble as up to 40.05 (and says so in `log.txt`'s `Tools:` line). A later 40.x is not tested | `bbduk.sh` on `PATH`; its classes in `bbtools.jar` or `current/` beside it, links followed |

```bash
conda create -n insilicopcr -c conda-forge -c bioconda 'openjdk=25' 'bbmap=40.06'
conda activate insilicopcr
unzip insilicoPCR-<version>-linux-x64-no-runtime.zip
insilicoPCR-<version>-linux-x64-no-runtime/run-insilicoPCR.sh --version
```

insilicoPCR takes the programs on `PATH` only when there is no `runtime` folder beside it: a portable ZIP always runs its own. Each run writes the programs it used, with their versions, in `log.txt` (`BBTools Location`, `Tools:`). Results with the versions above are those of the portable ZIP for the products and calls; BBMerge 40.06 merges a few pairs of reads of different lengths otherwise than 40.04 and 40.05, so a count of reads or the read a call names may differ by a read or two. Other versions of BBTools may give other results for reads. The JavaFX libraries in this ZIP are those for Linux x64.
