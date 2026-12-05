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

## Added 2026-12-03, after a review

- **These data are not independent of the program.** The paper's Methods: "All primers and probes were further
  assessed using in_silico_PCR v0.5 (https://github.com/duceppemo/insilicoPCR) employing 1,160 genome
  assemblies of classical Brucella species and 194 assemblies of closely related non-Brucella species from the
  NCBI RefSeq database". One of the paper's authors maintains the program. The 31 control genomes are among
  the 46 that BrucellaID's curation ran with insilicoPCR 0.10.1 and these assays on 2026-11-06, and the RefSeq
  panel was screened with them by primer-finder. An agreement here says that 3.0.0 repeats those results.
- **The RefSeq panel** (`build_refseq.py`, `refseq_panel.tsv`, `expected_refseq.tsv`) was not described above.
  `mislabelled_in_brucellaid.txt` is every accession that BrucellaID's `curation/mislabelled_records.md`
  mentions, whatever the document concludes about it: some it clears. The record gives the figures with and
  without them.
- The primer file declares no `size=`; the paper's Table 1 prints 93, 75, 147 and 102 bp.
- Crossref lists the article under CC BY 4.0.

## Added 2026-12-05: source and terms

- The article is under CC BY 4.0 (Crossref, checked 2026-12-05). The genomes and their labels are NCBI's public
  records; the curation they are checked against is BrucellaID's, a repository of this project's maintainer.
