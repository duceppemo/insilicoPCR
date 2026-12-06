# Validation

The tests and the [benchmark](../docs/wiki/Benchmark.md) check that insilicoPCR does what its documentation
says. This folder checks something else: that what it says agrees with **laboratory results**.

[`PROTOCOL.md`](PROTOCOL.md) states what is run and how a result is scored. It was committed before the first
run. Read it first.
[`SUMMARY.md`](SUMMARY.md) reads the records side by side.

## Data sets

| Level | Folder | Source | Laboratory results | Record |
|---|---|---|---|---|
| 1 | `level1/knight2025` | Knight et al. 2025, [doi:10.1038/s41598-025-98444-8](https://doi.org/10.1038/s41598-025-98444-8) | 223 changed templates of 15 SARS-CoV-2 real-time assays, Ct at four amounts of template | [3.0.0](results/2026-12-02_v3.0.0_knight2025/README.md) |
| 1 | `level1/doring2019` | Döring et al. 2019, [doi:10.1038/s41598-019-47173-w](https://doi.org/10.1038/s41598-019-47173-w) | 20 forward primers on 47 immunoglobulin gene templates: band or no band on a gel | [3.0.0](results/2026-12-02_v3.0.0_doring2019/README.md) |
| 1 | `level1/ednassay_kronenberger2022` | Kronenberger et al. 2022, [doi:10.1111/1755-0998.13681](https://doi.org/10.1111/1755-0998.13681) | Ten assays on synthetic templates of related species: amplified or not, primers alone and with the probe | [3.0.0](results/2026-12-02_v3.0.0_ednassay_kronenberger2022/README.md) |
| 1 | `level1/kayama2021` | Kayama et al. 2021, [doi:10.1038/s41598-021-86357-1](https://doi.org/10.1038/s41598-021-86357-1) | 72 primer sets on 31 synthetic 16S rRNA templates: band or no band on a gel. Held to judge the call for products the 3' rule alone refuses (protocol, 2026-12-05) | [3.1.0 and 3.0.0](results/2026-12-05_v3.1.0_kayama2021/README.md): too few `three-prime` pairs (7) to judge the call |
| 2 | `level2/xylella_dupas2019` | Dupas et al. 2019, [doi:10.3389/fpls.2019.01732](https://doi.org/10.3389/fpls.2019.01732) | Six real-time assays on 19 sequenced strains | [3.0.0](results/2026-12-02_v3.0.0_xylella_dupas2019/README.md) |
| 2 | `level2/mtbc_huard2003` | Huard et al. 2003, [doi:10.1128/JCM.41.4.1637-1650.2003](https://doi.org/10.1128/JCM.41.4.1637-1650.2003) | Fourteen typing PCRs on ten sequenced strains | [3.0.0](results/2026-12-02_v3.0.0_mtbc_huard2003/README.md) |
| 2 | `level2/bruceladder_lopezgoni2008` | López-Goñi et al. 2008, [doi:10.1128/JCM.00837-08](https://doi.org/10.1128/JCM.00837-08) | The eight primer pairs of the multiplex on 23 sequenced reference strains, bands by species | [3.0.0](results/2026-12-02_v3.0.0_bruceladder_lopezgoni2008/README.md) |
| 2 | `level2/ecoli_beghain2018` | Beghain et al. 2018, [doi:10.1099/mgen.0.000192](https://doi.org/10.1099/mgen.0.000192) | The phylogroup PCRs on 196 strains, from their reads and from assemblies of those reads | [3.0.0](results/2026-12-02_v3.0.0_ecoli_beghain2018/README.md) |
| 3 | `level3/brucella_hoover2026` | Hoover et al. 2026, [doi:10.1128/spectrum.02974-25](https://doi.org/10.1128/spectrum.02974-25) | Four real-time assays on genomes of known species: 31 control genomes, then 1,794 RefSeq genomes | [3.0.0](results/2026-12-02_v3.0.0_brucella_hoover2026/README.md), [3.0.0, RefSeq](results/2026-12-02_v3.0.0_brucella_hoover2026_refseq/README.md) |
| R | `partR/mixtures_2026` | Made here from public read sets | Two read sets mixed at known shares, 50 to 1%: 14 pairs of strains, not scored as the levels are | [3.0.0](results/2026-12-03_v3.0.0_partR_mixtures_2026/README.md) |
| R | `partR/extension_ecoli94` | The 77 read sets of 2 × 94 bases of Beghain et al. 2018 | The bench table, for each mode of read extension | [3.0.0](results/2026-12-03_v3.0.0_partR_extension_ecoli94/README.md) |
| – | `results/2026-12-03_v3.0.0_three_prime_sites` | The stored records | The Tm of the sites that the 3' rule refuses, measured on the sequences | [3.0.0](results/2026-12-03_v3.0.0_three_prime_sites/README.md) |

The levels are described in the protocol. At level 3 the expected result is what the assay is published to
detect in a genome of that species, not a bench result for that genome.

## Layout

| Path | What it holds |
|---|---|
| `PROTOCOL.md` | The rules, fixed beforehand |
| `scripts/` | What every data set shares: scoring, the tables, scoring every record again (`rescore_all.sh`) |
| `level<N>/<data set>/` | The source, the truth table, and the script that builds the inputs from the source's files |
| `results/<date>_v<version>_<data set>/` | One record for each run: never rewritten |

The scripts need Python 3.9 or later and nothing else (run them with `python3 -I`); the few `.java` ones need a JDK: `level1/kayama2021/ReadResults.java` any of 11 or later, `scripts/SiteScan.java` and `scripts/SiteTm.java` the one the release bundles, with its jar.

Genomes, reads and the program's output folders are not kept here. Each data set's notes say where its files
come from, and each record keeps what is needed to score it again.
