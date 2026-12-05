# Huard et al. 2003: typing PCRs of the Mycobacterium tuberculosis complex on sequenced strains

> Huard R.C., Lazzarini L.C.O., Butler W.R., van Soolingen D., Ho J.L. (2003) *PCR-based method to
> differentiate the subspecies of the Mycobacterium tuberculosis complex on the basis of genomic deletions.*
> Journal of Clinical Microbiology 41:1637-1650.
> [doi:10.1128/JCM.41.4.1637-1650.2003](https://doi.org/10.1128/JCM.41.4.1637-1650.2003). Free at PubMed
> Central (PMC153936).

Table 2 of the paper gives a `+` or a `−` for 14 PCRs on each of 71 strains of the complex and 44 other
mycobacteria: seven of the reactions lie in regions that some members of the complex have lost (RD1, RD4, RD7,
RD8, RD9, RD10, RD12, RD13), so a negative is a deletion inside one species complex. It is a level 2 data set
([protocol](../../PROTOCOL.md)), and a conventional PCR with products of 238 to 1,116 bp.

## What was taken, and from where

| File here | From |
|---|---|
| `source/table_1_primers.tsv` | Table 1: primers, product sizes and the cycling program of each |
| `source/table_2_strains.tsv` | Table 2: the result of each PCR on each strain |
| `assemblies.tsv` | The assembly of each strain of Table 2 that NCBI files under the same name, checked 2026-12-02 |

Both tables are from the article's page at PubMed Central, as tab-separated text.

## The reaction

25 cycles of 1 min at 94 °C, 1 min at **60 °C** (program 1) or **65 °C** (program 2: MPB70, RD10, RD13), and
1 min at 72 °C. A reaction is read on a gel.

## Which strains

Ten strains of Table 2 have an assembly under their own name: three *M. tuberculosis* (H37Rv as ATCC 27294,
H37Ra as ATCC 25177, CDC1551), *M. africanum* ATCC 25420, two *M. microti* (ATCC 19422, ATCC 35782), *M. bovis*
ATCC 19210, and three mycobacteria outside the complex (*M. avium* ATCC 25291, *M. intracellulare* ATCC 13950,
*M. smegmatis* mc² 155). Four of the ten assemblies are drafts of 188 to 745 contigs.

**Whether an assembly is of the very culture that was tested is not known**: these are reference strains kept
in many laboratories, and the genomes come from other groups than the paper's.

## What is scored

131 pairs: 83 `+` and 48 `−`. An empty cell of Table 2 is a reaction that was not run, and is not a pair.

## Added 2026-12-03, after a review

- "Seven of the reactions" above lists eight.
- *M. caprae* CIP 105776 has an assembly under its other name (ATCC BAA-824) and is left out by the rule of
  the same name; H37Rv is taken for ATCC 27294 through the table's own column.
- The tables in `source/` are the paper's Tables 1 and 2. The article is free to read at PubMed Central; it
  is not under an open licence.

## Added 2026-12-05: source and terms

- The article is under ASM's terms (Crossref: a non-commercial text and data mining licence), not an open
  licence. **The two tables that were in `source/` (copies of Tables 1 and 2) are no longer in the
  repository**, and were taken out of its history before it was published. `build.py` now takes them from
  the article's page at PubMed Central (or from a copy of that page given as its second argument) and stops
  unless each is, to the byte, the table the data set was built from (sha256 in the script). Built that way
  on 2026-12-05, `truth.tsv` is unchanged and `primers.fasta` is the one the runs used.
