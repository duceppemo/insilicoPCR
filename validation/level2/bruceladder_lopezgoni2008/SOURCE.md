# López-Goñi et al. 2008: the Bruce-ladder multiplex PCR on sequenced reference strains

> López-Goñi I., García-Yoldi D., Marín C.M., de Miguel M.J., Muñoz P.M., Blasco J.M., Jacques I., Grayon M.,
> Cloeckaert A., Ferreira A.C., Cardoso R., Corrêa de Sá M.I., Walravens K., Albert D., Garin-Bastuji B. (2008)
> *Evaluation of a multiplex PCR assay (Bruce-ladder) for molecular typing of all Brucella species, including
> the vaccine strains.* Journal of Clinical Microbiology 46:3484-3487.
> [doi:10.1128/JCM.00837-08](https://doi.org/10.1128/JCM.00837-08). Free at PubMed Central (PMC2566117).

Eight primer pairs in one tube give each *Brucella* species, and each of the vaccine strains S19, RB51 and
Rev.1, its own ladder of bands. Seven laboratories ran it on 625 strains. It is a level 2 data set
([protocol](../../PROTOCOL.md)), and the one with products that change size (an insertion sequence makes one
band 870 bp longer in marine strains, and another 842 bp longer in RB51) and with a band that one base
decides (Rev.1).

## Where the truth comes from, and how far it goes

**The paper prints no result strain by strain.** What it prints:

- the list of the 625 strains (supplemental material: species, biovar, strain, origin);
- the ladder of each species and vaccine strain (Figure 1), and what removes or changes each band (Table 1);
- that "all the strains and biovars from the same *Brucella* species gave the same profile", with one
  exception it names: nine of the 21 *B. canis* strains gave the profile of *B. suis*.

So the result of a strain here is **the ladder of its species** (`patterns.tsv`, read off Figure 1 and checked
against Table 1), which the paper says every strain of the list gave. That is one step further from the bench
than a printed table of results, and the record says so.

| File here | From |
|---|---|
| `primers.tsv` | Table 1 of the paper: the eight pairs, their product, and what removes or changes it |
| `patterns.tsv` | Figure 1: the bands of each lane |
| `strains.tsv` | The supplemental list: the strains that have an assembly under their name |
| `assemblies.tsv` | NCBI, checked 2026-12-02: one assembly for each |

## The reaction

From the supplemental protocol: 25 µl with 6.25 pmol of each primer (**0.25 µM**), **3.0 mM Mg2+**, dNTP at
400 µM each (**1.6 mM** in all); 25 cycles of 35 s at 95 °C, 45 s at **64 °C** and 3 min at 72 °C.

So the eight pairs are given `ta=64` and `mix=bruceladder` (one tube). The primer and Mg2+ concentrations are
the program's defaults; the second run of the protocol uses `--dntp 1.6`.

**Sizes.** Each pair declares its published size. The two pairs whose band changes size declare both
(`size=450,1320`, `size=1682,2524`): either is that pair's product. Which of the two a strain gives is in
`truth.tsv` (`band_bp`) and is checked in the record.

## Which strains

The 23 strains of the list that NCBI has an assembly for under the same name: the reference strain of each
biovar of *B. abortus* (seven), *B. melitensis* (three) and *B. suis* (four of five), *B. abortus* 2308, the
reference strains of *B. ovis*, *B. canis* and *B. neotomae*, one strain each of *B. ceti* and
*B. pinnipedialis*, and the three vaccine strains. `strains.tsv` gives the name each has at NCBI where it
differs (63/290 is ATCC 25840, Thomsen is ATCC 23445: the supplement gives both names).

Where several assemblies carry a strain's name, the most complete is taken, then the most recent
(`assemblies.tsv`). None of the 23 is on the list of mislabelled *Brucella* records of
[BrucellaID](https://github.com/duceppemo/BrucellaID).

**These are reference strains kept in many laboratories.** The copy that was sequenced is not the copy that
was typed, and for a vaccine strain the difference can matter.

## What is scored

23 strains by 8 pairs, 184 pairs: 131 with a band, 53 without.

## Added 2026-12-03, after a review

- **The supplement** (strain list and protocol) is the journal's supplemental file, supplied by the
  maintainer as a `.doc`; it is not in the repository. Its *B. suis* biovar 5 strain is ELT80, for which no
  assembly was taken: that is the fifth biovar of "four of five". Strain 513 and *B. ceti* M644/93/1, which
  have assemblies, are not in its list.
- **A strain's truth is the pattern of its species**, read from the paper's Figure 1. The protocol calls that
  level 3. The data set stays where it is, and its record says so.
- `primers.tsv`, `patterns.tsv` and `strains.tsv` are typed from the paper and its supplement, which are not
  under an open licence.

## Added 2026-12-05: source and terms

- The article is under ASM's terms (Crossref: a non-commercial text and data mining licence), not an open
  licence. Nothing of it is kept here as published: `primers.tsv`, `patterns.tsv` and `strains.tsv` are the
  facts this data set needs (sequences, sizes, bands, strain names), typed in this repository's own layout.
