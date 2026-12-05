# insilicoPCR 3.0.0 on read mixtures at known shares (part R)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-03. Data set: [`partR/mixtures_2026`](../../partR/mixtures_2026/SOURCE.md), committed in `a75b0f9`
before any mixture was run. Rules: [`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

Two real read sets are mixed read pair by read pair, so that a product is held by a known share of the
genomes in the sample: 50, 30, 20, 10, 5, 2 and 1%, and each set alone. Fourteen pairs of strains, 124
samples of 1,000,000 read pairs (500,000 for two pairs), about 57 times the genome of *E. coli* and 60 times
that of *Brucella* (30 for the two smaller pairs).

This part is **not scored** as the levels are: the protocol does not fix what the program should say of a
product in 10% of a sample. The record gives what it says at each share.

## What was run

```bash
python3 -I validation/partR/mixtures_2026/build.py $WORK            # the 124 samples, seed 20261202
$APP/run-insilicoPCR.sh -i $WORK/E/mixtures -p validation/partR/mixtures_2026/primers_ecoli.fasta    -o $WORK/E/out_primary -t 12
$APP/run-insilicoPCR.sh -i $WORK/B/mixtures -p validation/partR/mixtures_2026/primers_brucella.fasta -o $WORK/B/out_primary -t 12
python3 -I validation/partR/mixtures_2026/tabulate.py $WORK         # mixtures_E.*, mixtures_B.*
```

Defaults, with `ta=59` (*E. coli*) and `ta=62` (*Brucella*). 46 and 19 minutes. `mixtures.sha256` gives the
checksum of every file that was run. The copies of the program's output kept here (`results_*.json.gz`) have
their three local paths (`Input`, `Primer file`, `Output folder`) emptied.

## What the tables hold

`mixtures_E.md` and `mixtures_B.md`: for each pair and assay, the answer at each share (`reported`,
`withheld` with the call, or negative), where the product came from (a read, the mini-assembly, extension),
and the reads that hold it among those that could (`supporting/informative`). `mixtures_*.tsv`: one row for
each sample and assay, with the program's note.

Three kinds of pair in set E, by what the strain **without** the product shows in its assembly:
no primer site accepted (*chuA*, *yjaA*); one primer refused by the 3' rule (TspE4.C2); one primer under the
Tm (*arpA*). In set B every strain has the locus, and the species differ by a base at a primer's 3' end.

## Result

### No product is reported in a sample that does not hold it

- Set E: 58 samples and assays without the product, 58 plain negatives.
- Set B: 62 such, 54 plain negatives and 8 withheld (`inconclusive` or `minority`), none reported. All 8
  trace to two read sets taken as pure, in which a few reads hold the product of another species:
  `SRR651210` (*B. suis*: BA in 3 of 11 reads) and `SRR867711` (*B. suis*: BA in 1 of 13). They are public
  read sets and nothing says where those reads come from; the units they touch (BA in pairs B1 and B2, the
  "neither" assay of B6) are to be read with that in mind.
- Every reported product has its published size.

### Set E: the answer follows depth more than share

Units whose product only the minor strain holds (reported / withheld / negative):

| Share of the minor, % | No site accepted in the other strain (5) | One primer refused by the 3' rule (3) | One primer under the Tm, *arpA* (3) |
|---|---|---|---|
| 100 | 5 / 0 / 0 | 3 / 0 / 0 | 3 / 0 / 0 |
| 50 | 5 / 0 / 0 | 3 / 0 / 0 | 0 / 3 / 0 |
| 30 | 3 / 1 / 1 | 3 / 0 / 0 | 0 / 2 / 1 |
| 20 | 2 / 2 / 1 | 2 / 1 / 0 | 0 / 2 / 1 |
| 10 | 0 / 3 / 2 | 0 / 2 / 1 | 0 / 2 / 1 |
| 5, 2, 1 | 0 / 0 / 5 | 0 / 0 / 3 | 0 / 0 / 3 |

- A product is reported down to 20% (about 11 times the genome), withheld down to 10%, and not seen at 5%
  and under, where the minor strain has under three times its genome and often no read with a primer.
- **The share itself is hardly estimated in this set.** Reads of 2 × 144 bases seldom hold a product of 152
  to 400 bp whole: 136 of the 149 reported products come from the mini-assembly, which gives no count of
  reads, and the counts that exist are of one to four reads.
- **Products that are there are withheld at 57 times the genome.** Two of the 34 products of the pure sets
  (`ERR1948962` *arpA*, `ERR1949069` *chuA*: both called from the full read set in the level 2 record), 13 of
  the 54 that both strains hold, and *arpA* (400 bp) at a true 50% in all three pairs. The note is the same
  each time: an extended product, "too few read pairs to verify it: the median 100-base window is held by 5,
  10 needed".

### Set B: the share is estimated, and it runs low

Reads that hold the product among those that could, pooled over the units that have a count:

| True share of the product, % | Units whose product the minor holds | Units whose product the major holds |
|---|---|---|
| 100 | 63 of 78 (81%) | 85 of 97 (88%) |
| 90 to 99 | | 424 of 499 (85%) |
| 80 | | 90 of 123 (73%) |
| 70 | | 80 of 124 (65%) |
| 50 | 25 of 82 (30%) | 54 of 110 (49%) |
| 30 | 17 of 78 (22%) | |
| 20 | 9 of 49 (18%) | |
| 10 | 6 of 54 (11%) | |

- A pure sample reads 81 to 88%, not 100: some of the reads counted as able to hold the product do not.
- With a limit at 30% of informative reads (`--read-min-fraction`), a product at a true 50% is withheld in
  4 of the 6 minor units and in 2 of the 6 major units, as `minority`, `inconclusive` or `unconfirmed`.
- The cleanest series is BS in pair B4: 21 of 26 reads alone, then 12 of 33, 10 of 39, 6 of 36 and 3 of 40
  at 50, 30, 20 and 10%.
- Units by answer, minor's product (reported / withheld / negative): 100%: 6/0/0; 50%: 2/4/0; 30%: 2/4/0;
  20%: 1/5/0; 10%: 1/4/1; 5%: 1/3/2; 2%: 0/2/4; 1%: 0/1/5.

### The answer does not always follow the share

- **Pair B6, BM_10 (147 bp).** At 50% the call is `inconclusive`: one read holds the product whole, a call
  needs two, and "the reads were not extended for it". At 30, 20, 10 and 5% no read holds it whole, the reads
  are extended, and the product is reported as `amplified`: a plain positive, with no word that it is in a
  small part of the sample ("0 of 38 forward-seeded and 3 of 3 reverse-seeded reads" at 5%). At 2% it is
  negative. So a product in 5% of the genomes is reported and the same product in 50% is not.
- Pair B5, the same assay, is `unconfirmed` from 50 to 10%.
- Pair E4, *arpA*: reported by extension with the major strain at 90 and 80%, `unconfirmed` at 70% ("held by
  9, 10 needed").

These are the program doing what its rules say: the share is only estimated from reads that hold a product
whole, a product built by extension carries no share, and one whole read stops the extension.

### The described case

`SRR642185`, run whole and not scored: Bru_genus and BS (5 of 6 reads) reported, BA `minority` (3 of 17),
BM_10 negative.

## Settle and judge

Fixed in the definition: pairs E1 to E3, B1, B3 and B5 are the part on which a rework of the share estimate
may be settled; E4 to E8, B2, B4 and B6 are the part it is judged on. Nothing was tuned for this record.

## What this record does not say

- The species of the *Brucella* read sets is a classification (Mash distance and MLST), not a bench result.
- The shares are shares of read pairs; the two strains of a pair are taken to have the locus once, at the
  depth of the rest of their genome.
- At this depth, 5% of a sample is under three times a genome. What the program says of a small share in a
  deep read set is not tested here.
- Fourteen pairs, three assays in set B: a few units carry each line of the tables.

## Corrections of 2026-12-03 (review)

The cells of the stored tables recount exactly. Several sentences above do not stand.

1. **Two of the "pure" *Brucella* read sets were already known to hold another species' product.**
   BrucellaID's own table from insilicoPCR 0.10.1 records the *B. abortus* product in SRR651210 (3 of 11
   reads) and SRR867711. They should not have been taken as pure. The true share is therefore wrong for every
   unit of pairs **B1, B2 and B6**, and B4 is the only clean pair of set B in the `judge` part. Without those
   three pairs, the minor's product reads 78% alone and 32, 18, 17 and 8% at a true 50, 30, 20 and 10%.
   The definition gives no rule for how the read sets of set B were chosen.
2. **The two smaller pairs are not at 30 times the genome**: B3 is at about 70 and B4 at about 80, their reads
   being longer.
3. **"The answer follows depth more than share" cannot be shown here.** The total is fixed, so the share of
   the minor and its depth are one variable in this design. And "reported down to 20%" is the lowest share at
   which anything is reported: at 20%, 4 of the 11 units of set E are reported, 5 withheld and 2 negative.
4. **Set E, the counts of reads.** 52 of the 136 products of the mini-assembly do carry a count, and the
   counts go up to 6 of 6. The notes of the withheld products are not all alike: "held by" runs from 0 to 9,
   three are a single whole read, and one is refused as a repeat.
5. **Set B, "a pure sample reads 81 to 88%"** is the read sets of 251 and 301 bases (99 of 121, and the impure
   SRR651210 among them); the sets of 100 bases read 44 of 46. The table above stops at 10%: at 5 and 2% the
   one unit with a count reads 21 and 14%, above the true share. Of the four units withheld at a true 50%,
   two are withheld for the 30% limit and two for another reason.
6. **The two parts leak.** ERR471315 is the minor of B2 (`judge`) and the major of B5 (`settle`), and the
   oddities this page describes (B6, E4, B4) are in `judge` pairs. A rework prompted by them would be settled
   on data meant to judge it.
7. The strains of set E were chosen among those the level 2 record calls as the bench does, from reads and
   from their assembly. "No product where there is none" is on strains chosen that way.
8. The commands above are shortened: the folders are `E/input` and `B/input`, and `tabulate.py` takes
   `--results … --set E|B --out …`.

## Added 2026-12-05

Before the repository's `validation` branch was published, its history was rewritten to empty the local
paths in the results stored by its first commits; nothing else in them changed, and `a81e924` (the protocol)
keeps its name. The commit named above as `a75b0f9` is now `9aadcde`.
