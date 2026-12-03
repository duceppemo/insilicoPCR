# insilicoPCR 3.0.0 on Beghain et al. 2018 (level 2, reads and assemblies)

2026-12-02. Data set: [`level2/ecoli_beghain2018`](../../level2/ecoli_beghain2018/SOURCE.md). Rules:
[`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

The quadruplex PCR of Clermont et al. 2013 (*arpA*, *chuA*, *yjaA*, TspE4.C2) and its two group-specific
reactions on 196 *Escherichia* strains whose bench result is printed and whose reads are public: 801 pairs,
456 `+` and 345 `−` at the bench. It is the only data set of this round run **from reads**, and the same reads
were also assembled, so the two inputs can be compared pair by pair.

## What was run

```bash
python3 -I validation/level2/ecoli_beghain2018/build.py $WORK          # truth.tsv, runs.tsv, primers.fasta
# the 392 files of runs.tsv from the ENA, each checked against its md5
$APP/run-insilicoPCR.sh -i $WORK/wanted_reads -p $WORK/primers.fasta -o $WORK/out_reads -t 28
skesa --reads ${run}_1.fastq.gz,${run}_2.fastq.gz --cores 8 --memory 32 --contigs_out assemblies/${run}.fasta
$APP/run-insilicoPCR.sh -i $WORK/assemblies -p $WORK/primers.fasta -o $WORK/out_assemblies -t 16
$APP/run-insilicoPCR.sh -i $WORK/assemblies   -p $WORK/primers.fasta -o $WORK/out_assemblies_conc1000 -t 16 --oligo-conc 1000
$APP/run-insilicoPCR.sh -i $WORK/wanted_reads -p $WORK/primers.fasta -o $WORK/out_reads_conc1000 -t 48 --oligo-conc 1000
python3 -I validation/scripts/score.py --truth validation/level2/ecoli_beghain2018/truth.tsv \
    --results $WORK/out_reads/results.json --out $RECORD --label reads_primary      # and the three others
```

SKESA 2.5.1 with its defaults; every one of the 196 read sets assembled (34 to 906 contigs, median 124;
`assemblies.sha256`). The reads are 2 × 94 bases (77 sets), 2 × 144 (116) or 2 × 244 (3); the 392 files hold
97 GB. A run from the reads took 3 h 11 min (28 threads) and 2 h 41 min (48 threads); a run on the assemblies
took 11 seconds.

## Result

**Primary runs (defaults, `ta=59`, and `ta=57` for the group E reaction):**

| Input | `+` at the bench called positive | `−` at the bench called negative | Extra calls | No answer |
|---|---|---|---|---|
| Reads | 444 of 451, 98.4% (96.8 to 99.2) | 335 of 335 (98.9 to 100) | 0 | 15 (5 `+`, 10 `−`) |
| Assemblies of the same reads | 446 of 455, 98.0% (96.3 to 99.0) | 345 of 345 (98.9 to 100) | 0 | 1 (`+`) |

**With the paper's primer concentration (`--oligo-conc 1000`):**

| Input | `+` called positive | `−` called negative | Extra calls | No answer |
|---|---|---|---|---|
| Reads | 445 of 451, 98.7% (97.1 to 99.4) | 335 of 335 | 0 | 15 |
| Assemblies | 447 of 455, 98.2% (96.6 to 99.1) | 343 of 343 | 0 | 3 (1 `+`, 2 `−`) |

- No run gives a positive call where the bench has none.
- Every positive call has the published size (400, 288, 211, 152 and 301 bp; 220 bp for the group C
  reaction, published as 219).
- Reads and assemblies give the same answer on 786 of the 801 pairs. Fourteen of the fifteen others are pairs
  the reads leave without an answer; the last is one the assembly misses and the reads call (below).
- The two bench-negative pairs that lose their answer at 1,000 nM are *arpA* on IAI47 and NILS58: a 108-bp
  product made by one primer on both strands appears (`one-primer`), which is neither a yes nor a no.

The tables are in `tables_*.md`, every pair in `pairs_*.tsv`, the program's output in `results_*.json.gz`, and
what the reads showed for each pair in `fastq_diagnostics_reads_primary.tsv.gz`.

## The differing pairs

`disagreements.tsv` gives each one its cause, for the two primary runs.

### Missed with both inputs: eight pairs, the acceptance rule (`rule-strict`)

| Reaction | Strains | What rejected the site |
|---|---|---|
| TspE4.C2 | ECOR50, NILS42, NILS51, NILS52, NILS56 | the forward primer has one mismatch and melts at 51.1 °C where 54 is needed |
| *arpA* | IAI24, NILS38 | the reverse primer has two mismatches, one in its last five bases: the 3' rule (penalty 1) |
| group E | IAI24 | the reverse primer has one mismatch and melts at 51.1 °C where 52 is needed |

The bench gives a band in each. The group E pair is called at 1,000 nM, the concentration of the paper; the
seven others are not. (ECOR50 is one of the five: from its reads the program gives no answer, see below.)

### Assemblies only: two pairs, the assembly (`sequence`)

- **NILS37, *arpA*, missed.** The contig ends eight bases into the reverse primer's site. The reads of the
  same strain give the 400-bp product.
- **IAI42, *arpA*, no answer.** The two primers lie on two contigs (`across-ends`). From the reads, extension
  gives a product of **1,177 bp**, which the program does not report: read pairs are thin over part of it.
  The locus is longer than 400 bp in this strain; the bench table prints a `+`, and not the size of the band.

### Reads only: fourteen pairs without an answer

In each, the program found something in the reads and did not report it, by its rules for a call from reads.

| What the reads hold | Pairs | Bench | Assembly of the same reads | Cause |
|---|---|---|---|---|
| The product, built by extension or held by one read, with too few read pairs or reads behind it | 3 | `+` | the product, on one contig | `rule-strict` |
| The same, where a primer's site is under the Tm needed (ECOR50, above) | 1 | `+` | missed | `rule-strict` |
| The product of the published size in **a few reads** (one to five) | 8 | `−` | no accepted site, no product | `sequence` |
| A product of 2,918 bp from the *yjaA* forward primer (IAI15, IAI17) | 2 | `−` | no accepted forward site | `sequence` |

- **The eight bench-negative pairs** are read sets in which the bulk of the reads, and their assembly, show
  no site that the rules accept, and a handful of reads carry the product whole. A few reads of another
  strain in a read set would look like this, but nothing published says so: it is a reading, not a finding. The program gives no answer, and the bench says no.
- **The three bench-positive pairs** (IAI46 TspE4.C2, IAI06 and NILS82 *yjaA*) are the cost of the same
  caution: the product is in the reads and in their assembly, and the program withholds it.
- **The 2,918-bp product** has no 211-bp band behind it either way. Most of it is a repeat in IAI17's reads.

## What this record does not say

- Whether the reads are of the very culture that was typed is not stated in the paper (see `SOURCE.md`).
- A bench `+` is a band on a gel whose size the table does not print.
- Of the 345 bench negatives, the run on the assemblies rejects 103 by the Tm alone (102 of them more than
  10 °C under what is needed), 52 by the Tm of one primer and the 3' rule on the other, and **190 by the 3'
  rule alone** (a penalty of 1 to 5 on the best site, 96 of them TspE4.C2 at a penalty of 4 with four
  mismatches). The reports give no Tm for a site that fails the 3' rule, so this record cannot say how many
  of the 190 the Tm would also refuse.
- The data set holds few near-misses (eight bench positives have a primer site the rules reject). It says
  the program reproduces a well-working typing PCR from reads and from assemblies, and little about where
  the limit of its rule should lie.
- The group C and group E reactions are scored on their printed positives only (17 pairs).

## Added 2026-12-02: local paths blanked

In the copies of the program's output kept here (`results_*.json.gz`), the three fields that named folders
of the computer the run was made on (`Input`, `Primer file`, `Output folder`) are emptied. Nothing else in
them is changed; the commands above say what each one was.
