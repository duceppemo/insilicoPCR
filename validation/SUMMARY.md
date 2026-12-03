# What the records say together: insilicoPCR 3.0.0

2026-12-03. This page reads the records of [`results/`](results/) side by side. It adds no run. The rules
are in [`PROTOCOL.md`](PROTOCOL.md); each figure below comes from the record linked beside it, where the
pairs behind it are listed. The data sets are not pooled: they differ in what a laboratory "positive" is.

## The figures

Defaults of 3.0.0, with each assay at its published annealing temperature (`ta=`).

| Level | Data set | Laboratory positive, called positive | Laboratory negative, called negative | Extra calls | No answer |
|---|---|---|---|---|---|
| 1 | [Knight 2025](results/2026-12-02_v3.0.0_knight2025/README.md): changed templates, real-time | 136 of 168 | 8 of 8 | 0 | 0 |
| 1 | [Döring 2019](results/2026-12-02_v3.0.0_doring2019/README.md): primers on gene templates, gel | 139 of 365 | 464 of 464 | 0 | 0 |
| 1 | [eDNAssay](results/2026-12-02_v3.0.0_ednassay_kronenberger2022/README.md): primers alone, 45 cycles | 43 of 124 | 137 of 138 | 1 | 0 |
| 2 | [Xylella](results/2026-12-02_v3.0.0_xylella_dupas2019/README.md): assemblies | 45 of 45 | 69 of 69 | 0 | 0 |
| 2 | [MTBC](results/2026-12-02_v3.0.0_mtbc_huard2003/README.md): assemblies | 74 of 81 | 44 of 44 | 0 | 6 |
| 2 | [Bruce-ladder](results/2026-12-02_v3.0.0_bruceladder_lopezgoni2008/README.md): assemblies | 121 of 122 | 51 of 52 | 1 | 10 |
| 2 | [E. coli](results/2026-12-02_v3.0.0_ecoli_beghain2018/README.md): reads | 444 of 451 | 335 of 335 | 0 | 15 |
| 2 | E. coli: assemblies of the same reads | 446 of 455 | 345 of 345 | 0 | 1 |
| 3 | [Hoover, control genomes](results/2026-12-02_v3.0.0_brucella_hoover2026/README.md) | 11 of 11 | 21 of 21 | 0 | 0 |
| 3 | [Hoover, RefSeq](results/2026-12-02_v3.0.0_brucella_hoover2026_refseq/README.md) | 2,601 of 2,618 | 2,857 of 2,864 | 7 | 2 |

At level 3 the "laboratory" column is what the assay is published to detect in a genome of that species.
Knight's 62 `impaired` templates (detected, but late) are in neither column. The eDNAssay assays with
their probes are left out of this table: their probes carry a minor-groove binder, which the program does
not model ([record](results/2026-12-02_v3.0.0_ednassay_kronenberger2022/README.md)).

## What can be said

**1. When the program says yes, the bench says yes.** Over all the records there are nine positive calls
without a laboratory positive behind them. Seven are RefSeq genomes filed under the wrong species, each
confirmed by its distance to reference genomes. One is a draft assembly that holds contigs of a region its
species has lost. One is a pair whose two primer sites pass the rule with no 3' mismatch and gave no signal
in 45 cycles (eDNAssay, HYPO on *Notropis jemezanus*): the only `rule-lenient` pair of the round.

**2. On strains an assay was made for, or made to exclude, the calls agree with the bench.** At level 2,
between 91% and 100% of the bench positives are called, and every bench negative but the one above. The
misses are few. One is an assembly cut inside a primer site. Each of the others has a site that the rule
refuses by a small margin: one primer with two central mismatches (MTBC *rpoB*, seven strains), one mismatch
under a primer (E. coli TspE4.C2, five strains, and the group E reaction, one), a mismatch near a 3' end
(three pairs).

**3. Near the limit, the rule is stricter than the bench.** The level 1 data sets are built from templates
that differ from the primers on purpose. There the program misses 19% (Knight), 62% (Döring) and 65%
(eDNAssay, primers alone) of what the bench detects. Where a cause could be shown it is the acceptance
rule: the 3' rule first (23, 60 and 64 pairs), the Tm second (7, 66 and 17). In Döring, 99 missed pairs
have 8 to 12 mismatches and are left `unexplained`. What "detects" means matters: a band on a gel after
many cycles, or any signal in one well of three within 45 cycles, is the most generous reading there is.

**4. No product was lost by the search.** For Knight and Döring, every position of every template was
scored with the program's own Tm code, outside the program: both primers have an acceptable site for
exactly the pairs on which the program reports a product. No pair of the round is a `defect`.

**5. Reads and assemblies give the same call.** On the 196 E. coli strains the two inputs agree on 786 of
801 pairs. From reads the program more often gives no answer: it withholds a product that too few reads or
read pairs support. Three of those are real, and eight are bench negatives in which a few reads hold the
product while the rest of the reads, and their assembly, do not.

## The 3' rule, across the records

`scripts/three_prime_table.py` counts, in each record, the pairs the program calls negative for the 3'
rule alone (no site under the Tm), by the penalty of the refused site and by the laboratory result:

| Record | Laboratory result | Penalty 1 | Penalty 2 | Penalty 3 | Penalty 4 | Penalty 5 or more |
|---|---|---|---|---|---|---|
| knight2025, primary | failed | 0 | 1 | 0 | 0 | 0 |
| knight2025, primary | impaired | 7 | 8 | 5 | 1 | 6 |
| knight2025, primary | works | 8 | 10 | 4 | 1 | 0 |
| doring2019, primary | negative | 1 | 5 | 5 | 15 | 75 |
| doring2019, primary | positive | 28 | 17 | 20 | 6 | 7 |
| ednassay_kronenberger2022, sybr | negative | 2 | 0 | 19 | 49 | 20 |
| ednassay_kronenberger2022, sybr | positive | 19 | 4 | 16 | 12 | 1 |
| xylella_dupas2019, primary | negative | 0 | 0 | 0 | 7 | 14 |
| mtbc_huard2003, primary | negative | 3 | 1 | 2 | 4 | 9 |
| bruceladder_lopezgoni2008, primary | negative | 0 | 0 | 0 | 0 | 38 |
| bruceladder_lopezgoni2008, primary | positive | 0 | 1 | 0 | 0 | 0 |
| ecoli_beghain2018, assemblies_primary | negative | 0 | 9 | 26 | 98 | 57 |
| ecoli_beghain2018, assemblies_primary | positive | 2 | 0 | 0 | 0 | 0 |
| brucella_hoover2026, primary | negative | 0 | 14 | 6 | 1 | 0 |
| brucella_hoover2026, primary | not-scored | 1 | 19 | 11 | 7 | 3 |
| brucella_hoover2026_refseq, refseq | negative | 0 | 1606 | 1194 | 55 | 0 |
| brucella_hoover2026_refseq, refseq | not-scored | 57 | 369 | 118 | 137 | 34 |
| brucella_hoover2026_refseq, refseq | positive | 0 | 10 | 4 | 0 | 0 |

- **At a penalty of 1, the bench almost always amplifies**: 28 of 29 in Döring, 19 of 21 in eDNAssay, both
  E. coli pairs; in Knight, 8 work and 7 are impaired.
- **At 5 or more, it almost never does** on a gel (Döring 7 of 82, Bruce-ladder 0 of 38), and Knight has
  no working template there.
- **At 2 to 4 the records disagree with each other.** Level 1 mostly amplifies (Döring 43 of 68). But the
  three Hoover species assays rest on exactly such sites: all 2,855 pairs of an assay and a genome of another species pass the
  Tm and are refused by the 3' rule alone, at a penalty of 2 to 4, and the paper reports no cross-reaction
  when the assays are read with their Ct cut-offs. That side of the comparison is level 3.
- So a 3' mismatch mostly makes a reaction **late**, and an assay read with a cut-off calls late negative.
  One threshold on the penalty cannot serve both readings.
- The reports give no Tm for a site that the 3' rule refuses, so the records cannot say how many of these
  sites the Tm would also have refused.

## Reads: shares and extension (part R)

From [the mixtures](results/2026-12-03_v3.0.0_partR_mixtures_2026/README.md) and
[the extension modes](results/2026-12-03_v3.0.0_partR_extension_ecoli94/README.md):

- No product is reported in a sample that does not hold it.
- At about 57 times the genome, a product in 20% of the sample is reported, one in 10% is withheld, and one
  in 5% or less is not seen. That is depth as much as share.
- The pair check withholds products that are there: two of 34 in pure samples at that depth, and the 400-bp
  product at a true 50% in all three pairs that test it.
- Where the share is estimated from reads (the *Brucella* mixtures), it runs low: 81 to 88% for a pure
  sample, 30 to 49% at a true 50%. With the limit at 30%, a product in half of a sample can be withheld as `minority`.
- A product built by extension carries no share: in one pair the same product is `inconclusive` at 50% and
  a plain positive at 5%.
- `--read-extension target` gives the calls of the default on all 316 pairs; `off` gives no wrong call and
  loses 34 answers.

## What the round does not show

- **Nothing quantitative.** The program answers yes or no; "late" is not an answer it has.
- **Probes with a minor-groove binder or locked bases** are not modelled, and assays that rely on them are
  called too weak (eDNAssay).
- **Multiplex effects, polymerases, additives, touch-down programmes**: one rule for all.
- **The limit itself is thinly covered at level 2**: strains mostly meet their own assay or a distant one.
- **Small shares in deep read sets**, and long reads, are not tested.
- The round **proposes no change to a default** (protocol). The questions it leaves for the program are:
  how a 3' mismatch should count, and whether "late" needs its own answer; the Tm of a site the 3' rule
  refuses, which the reports do not give; the share of a product in reads, and a share for products built
  by extension; the pair check at moderate depth.
