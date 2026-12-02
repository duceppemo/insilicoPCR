# Validation

The tests and the [benchmark](../docs/wiki/Benchmark.md) check that insilicoPCR does what its documentation
says. This folder checks something else: that what it says agrees with **laboratory results**.

[`PROTOCOL.md`](PROTOCOL.md) states what is run and how a result is scored. It was committed before the first
run. Read it first.

## Data sets

| Level | Folder | Source | Truth |
|---|---|---|---|
| 1 | `level1/knight2025` | Knight et al. 2025, Sci Rep, [doi:10.1038/s41598-025-98444-8](https://doi.org/10.1038/s41598-025-98444-8) | 228 changed templates of 15 public SARS-CoV-2 assays, Ct at four amounts of template |

Others are added as they are built; the levels are described in the protocol.

## Layout

| Path | What it holds |
|---|---|
| `PROTOCOL.md` | The rules, fixed beforehand |
| `scripts/` | What every data set shares: running the program, scoring, the tables |
| `level<N>/<data set>/` | The source, the truth table, and the script that builds the inputs from the source's files |
| `results/<date>_v<version>_<data set>/` | One record for each run: never rewritten |

The scripts need Python 3.9 or later and nothing else. Run them with `python3 -I`.

Genomes, reads and the program's output folders are not kept here. Each data set's notes say where its files
come from, and each record keeps what is needed to score it again.
