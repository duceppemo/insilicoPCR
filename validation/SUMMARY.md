# What the records say together: insilicoPCR 3.0.0

Written 2026-12-03 and rewritten the same day after a review by five readers, whose corrections are also at
the end of each record. This page adds no run. The rules are in [`PROTOCOL.md`](PROTOCOL.md); each figure
comes from the record linked beside it. The data sets are not pooled: they differ in what a laboratory
"positive" is, and level 3 is not a laboratory result at all.

## Levels 1 and 2: against the bench

Defaults of 3.0.0, each assay at its published annealing temperature. Agreement with its 95% interval.

| Level | Data set | Bench positive, called positive | Bench negative, called negative | Extra calls | No answer |
|---|---|---|---|---|---|
| 1 | [Knight 2025](results/2026-12-02_v3.0.0_knight2025/README.md): changed templates, real-time | 136 of 168, 81.0% (74.3 to 86.2) | 8 of 8 (67.6 to 100) | 0 | 0 |
| 1 | [Döring 2019](results/2026-12-02_v3.0.0_doring2019/README.md): primers on gene templates, gel | 139 of 365, 38.1% (33.2 to 43.2) | 464 of 464 (99.2 to 100) | 0 | 0 |
| 1 | [eDNAssay](results/2026-12-02_v3.0.0_ednassay_kronenberger2022/README.md): primers alone, 45 cycles | 43 of 124, 34.7% (26.9 to 43.4) | 137 of 138, 99.3% (96.0 to 99.9) | 1 | 0 |
| 2 | [Xylella](results/2026-12-02_v3.0.0_xylella_dupas2019/README.md): assemblies | 45 of 45 (92.1 to 100) | 69 of 69 (94.7 to 100) | 0 | 0 |
| 2 | [MTBC](results/2026-12-02_v3.0.0_mtbc_huard2003/README.md): assemblies | 74 of 81, 91.4% (83.2 to 95.8) | 44 of 44 (92.0 to 100) | 0 | 6 |
| 2 | [Bruce-ladder](results/2026-12-02_v3.0.0_bruceladder_lopezgoni2008/README.md): assemblies, pattern by species | 121 of 122, 99.2% (95.5 to 99.9) | 51 of 52, 98.1% (89.9 to 99.7) | 1 | 10 |
| 2 | [E. coli](results/2026-12-02_v3.0.0_ecoli_beghain2018/README.md): reads | 444 of 451, 98.4% (96.8 to 99.2) | 335 of 335 (98.9 to 100) | 0 | 15 |
| 2 | E. coli: assemblies of the same reads | 446 of 455, 98.0% (96.3 to 99.0) | 345 of 345 (98.9 to 100) | 0 | 1 |

What these rows are worth, one by one:

- **Knight** counts 15 unchanged templates that match by construction; on the changed templates it is 122 of
  153 (79.7%). Its classes turn on the choice of control for 80 templates (76 to 84% by one cycle either
  way), and 28 of its 32 misses are in three assays. The 62 templates that are late or lost at a low amount
  are in neither column.
- **Döring** is 20 primers against one reverse primer on plasmid templates, 25 cycles, a band on a gel.
- **eDNAssay** counts any signal in one well of three within 45 cycles. With their probes the assays are not
  scored here: the probes carry a minor-groove binder, which the program does not model.
- **Xylella** holds no near-miss between a primer pair and a strain; the assays were designed on these genomes.
- **MTBC**: all seven misses are one primer (*rpoB*), which a misprint in the paper would explain as well.
  Four of the six pairs without an answer are bench negatives that lose it to a chance match at a contig end.
- **Bruce-ladder** gives each strain the pattern the paper prints for its species, which is weaker than a
  result for the strain.
- **E. coli** is the only data set run from reads; 63 further negatives implied by the typing scheme agree
  and are not counted.

## Level 3: not a bench result, and not independent

| Data set | Expected positive, called | Expected negative, called negative | Extra | No answer |
|---|---|---|---|---|
| [Hoover, 31 control genomes](results/2026-12-02_v3.0.0_brucella_hoover2026/README.md) | 11 of 11 | 21 of 21 | 0 | 0 |
| [Hoover, RefSeq](results/2026-12-02_v3.0.0_brucella_hoover2026_refseq/README.md), as first scored | 2,601 of 2,618 | 2,857 of 2,864 | 7 | 2 |
| the same, with five left-out genomes scored by their label | 2,607 of 2,626 | 2,866 of 2,875 | 9 | 3 |

The paper chose and checked these assays with an earlier version of this program on RefSeq genomes, and one
of its authors maintains the program. These rows say that 3.0.0 repeats that screen. They say nothing about
the bench, and they are not to be read beside the table above.

## What can be said

**1. A positive call was almost always a bench positive.** At levels 1 and 2 there are two positive calls
without one. One is a draft assembly holding a contig of another strain (Bruce-ladder, B3196). The other is
a pair whose two primer sites pass the rule with no 3' mismatch and gave no signal in 45 cycles (eDNAssay,
HYPO on *Notropis jemezanus*): the one `rule-lenient` pair of the round. The bench negatives of levels 1 and
2 are, for the most part, far from the line (below).

**2. On strains an assay was made for or against, the calls agree with the bench**, at 91 to 100% of the
bench positives and all but one of the bench negatives. This is agreement on cases that are mostly easy: the
level 2 sets hold few pairs near the limit of the rule (eight in E. coli, seven in MTBC, one in
Bruce-ladder), and those are the ones missed.

**3. Near the limit, the program is stricter than the bench.** On templates that differ from the primers on
purpose it misses 19% (Knight), 62% (Döring) and 65% (eDNAssay, primers alone) of what the bench detects.
The causes differ by data set: the 3' rule first in Knight (22 of 32) and eDNAssay (64 of 81), the Tm first
in Döring (about 116 of 226, against 60 for the 3' rule, about 49 left unexplained).

**4. The Tm rule orders Knight's reactions, and not Döring's.** The weakest site of a pair, less the Tm it
needs, for the pairs the 3' rule does not refuse:

| Weakest Tm less needed | Knight: works / impaired / failed | eDNAssay: amplified / not | Döring: band / none |
|---|---|---|---|
| 5 or more under | 1 / 6 / 7 | 7 / 6 | 133 / 285 |
| 0 to 5 under | 7 / 21 / 0 | 10 / 0 | 13 / 0 |
| at or over | 136 / 6 / 0 | 43 / 1 | 139 / 0 |

In Knight nothing fails above the line and little works far below it. In Döring 133 pairs give a band with a
site more than 5 °C under what is needed, 120 of them more than 10 °C under, which is also where 284 of the
285 pairs without a band are: on those templates the Tm does not tell the two apart.

**5. The search loses no primer site where that was checked**: for Knight (both primers) and Döring (the
forward primers), every position of every template was scored outside the program with its own Tm code, and
the pairs with acceptable sites are exactly the pairs with a product. That check was not made for the other
data sets, nor for reads. No pair of the round was shown to be a `defect`; two behaviours cost answers
without being one (a chance match at a contig end, and products the reads hold that the pair check
withholds).

**6. From reads the program gives the same calls as from assemblies, and fewer answers.** On the 196 E. coli
strains the two inputs agree on 786 of 801 pairs; from reads 15 have no answer, against one. Three of those
are products that are there; eight are bench negatives in which one to five reads hold the product. In two
strains the reads show what the assembly hides: an insertion in the locus (IAI42 *arpA*, confirmed by the
paper; IAI15 and IAI17 *yjaA*).

## The 3' rule

The reports of 3.0.0 give no Tm for a site that the 3' rule refuses, so the records could not tell a site
that only the 3' rule refuses from one that is also far under the Tm. That Tm is now measured on the
sequences ([record](results/2026-12-03_v3.0.0_three_prime_sites/README.md)). Pairs called negative whose
refused sites all reach the Tm needed, so that the 3' rule alone refuses them, at levels 1 and 2:

| 3' penalty | Bench amplifies | Bench does not | Knight (real-time) |
|---|---|---|---|
| 1 to 3 | 69 (Döring 47, eDNAssay 19, E. coli 2, Bruce-ladder 1) | 2 (Döring 1, MTBC 1) | 22 work, 18 impaired, 1 failed |
| 4 | 12 (Döring 5, eDNAssay 7) | 9 (eDNAssay 6, E. coli 2, MTBC 1) | 1 works, 1 impaired |
| 5 or more | 3 (Döring 2, eDNAssay 1) | 30 (Bruce-ladder 22, MTBC 3, eDNAssay 3, Döring 2) | 3 impaired |

- At a penalty of 1 to 3, with the Tm reached, the bench gave a product in 69 of 71 end-point cases. In
  Knight, the one data set with a Ct, about half of such templates work and about half are late or lost at a
  low amount.
- At 5 or more it gave none in 30 of 33; 22 of the 30 are one primer, made to tell a vaccine strain apart.
- Most pairs that the reports list with a 3' refusal are not in this table: their refused site is also under
  the Tm (188 of 190 in E. coli, all 21 in Xylella, 98 of 101 Döring pairs without a band).
- The Hoover species assays have 2,800 pairs of this kind at a penalty of 2 or 3 where the assays are
  expected to stay negative, with the refused site at 59.0, 61.8 and 57.2 °C where 57 is needed. That is an
  expectation by species, checked with this program by the paper; the bench behind it is the paper's
  statement of no cross-reaction when read with its Ct cut-offs.
- Whether a late reaction is a positive depends on how an assay is read, and the program has one answer.

## Reads: shares and extension (part R)

From [the mixtures](results/2026-12-03_v3.0.0_partR_mixtures_2026/README.md) and
[the extension modes](results/2026-12-03_v3.0.0_partR_extension_ecoli94/README.md), with their corrections:

- In set E no product is reported in a sample that does not hold it, on strains chosen because 3.0.0 calls
  them as the bench does. In set B two read sets taken as pure were not, and nothing can be said there.
- At about 57 times the genome in all, the lowest share of a strain at which its product is reported is 20%
  (4 of 11 units), and 10% is at best withheld. Share and depth are one variable in this design.
- Products that are there are withheld by the check against read pairs: 2 of 34 in pure samples at that
  depth, and the 400-bp product at a true 50% in all three pairs that test it.
- Where the share is estimated from reads, the three clean *Brucella* pairs read 78% for a pure sample and
  32% at a true 50%; with the limit at 30%, a product in half of a sample can be withheld as `minority`.
- A product built by extension carries no share: in one pair (one of the three with an impure read set) the
  same product is `inconclusive` at 50% and a plain positive at 5%.
- `--read-extension target` gives the calls of the default on all 316 pairs, by construction here; `off`
  gives no wrong call and loses 28 answers. Extension built a product for two bench-negative pairs, which
  only the check against read pairs kept back.
- The two parts set apart beforehand (`settle`, `judge`) share a read set, and the cases described are in
  the `judge` part: a rework of the share estimate needs new data to be judged on.

## What the round does not show

- **Nothing quantitative.** The program answers yes or no.
- **Probes with a minor-groove binder or locked bases** are not modelled (eDNAssay, and very likely one
  Knight assay).
- **Multiplex effects, polymerases, additives, touch-down programmes**: one rule for all.
- **The limit of the rule on real strains**: level 2 holds few pairs near it.
- **Independent data for the Hoover assays**: none here.
- **Small shares in deep read sets**, and long reads.
- The round **proposes no change to a default** (protocol). The questions it leaves for the program: how a
  3' mismatch should count, and whether "late" needs its own answer; a Tm for sites the 3' rule refuses, in
  the reports; the share of a product in reads, and a share for products built by extension; the check
  against read pairs at moderate depth; primers named at contig ends on a dozen bases.
