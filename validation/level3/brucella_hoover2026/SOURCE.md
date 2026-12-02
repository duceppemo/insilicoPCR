# Hoover et al. 2026 on genomes of known species (level 3)

> Hoover E., Chmara J., Duceppe M., Charron P., Lloyd D., Huang H., Surujballi O., Thanthrige-Don N.,
> Arnold K., Hazelwood J., Kang M. (2026) *Two novel real-time PCR assays for Brucella detection: a
> species-specific multiplex and a genus-level singleplex developed via large-scale whole genome sequencing data
> analysis.* Microbiology Spectrum 14:e02974-25.
> [doi:10.1128/spectrum.02974-25](https://doi.org/10.1128/spectrum.02974-25).

**This is level 3 of the [protocol](../../PROTOCOL.md): no genome here has a laboratory result of its own.**
The paper ran its four assays on 235 *Brucella* isolates and 192 other bacteria and reports no wrong result,
but prints neither a result for each isolate nor their accessions. What is known of a genome here is its
species; what is expected of it is what the paper reports for the species it ran at the bench:

- the genus assay (`Bru_genus`) detects each classical species the paper ran: *B. abortus*, *B. suis*,
  *B. melitensis*, *B. canis*, *B. ceti*, *B. ovis*, *B. microti*, *B. neotomae*;
- each species assay (`BA`, `BM_10`, `BS`) detects its own species and none of the others.

A genome of a species the paper did not run has **no expected result** and is not scored; what the program
gives for it is in the record, as a description.

## The genomes

`controls_from_brucellaid.tsv`: one genome for each species of the genus (31), type strains where there is
one, as curated for [BrucellaID](https://github.com/duceppemo/BrucellaID) (`curation/pcr_evidence`), where
each genome's species was checked by distance and MLST. Eight are of species the paper ran.

## The reaction

40 cycles of 3 s at 95 °C and 30 s at **62 °C**; primers 500 nM, probes 250 nM. The assays are given `ta=62`;
the second run of the protocol uses `--oligo-conc 500`.
