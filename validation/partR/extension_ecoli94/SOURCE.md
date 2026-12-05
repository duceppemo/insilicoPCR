# Part R: products longer than a read, on the *E. coli* read sets of 2 × 94 bases

The other half of part R of the [protocol](../../PROTOCOL.md): the extension of reads. Written 2026-12-02,
before the runs below.

## The data

The 77 read sets of [`level2/ecoli_beghain2018`](../../level2/ecoli_beghain2018/SOURCE.md) whose reads are
94 bases long (`runs.tsv`). A merged pair of such reads cannot hold the quadruplex products (152, 211, 288
and 400 bp) nor those of the group reactions (219 and 301 bp) unless the two reads barely overlap, so a product
has to come from the mini-assembly or from the extension of reads. The truth is the bench table of that data
set, and the product's sequence is known from the SKESA assembly of the same reads (its record).

**All 77 are kept**, the ones on which the default left a pair without an answer included.

## What is run

The record of 3.0.0 on that data set already holds the default mode (`--read-extension unreported`: assays
found in no contig and in no read). The two other modes are run here on the 77 read sets, with the primer
file of that data set and every other setting at its default:

```bash
$APP/run-insilicoPCR.sh -i $WORK/reads94 -p $ECOLI/primers.fasta -o $WORK/out_target -t 12 --read-extension target
$APP/run-insilicoPCR.sh -i $WORK/reads94 -p $ECOLI/primers.fasta -o $WORK/out_off    -t 12 --read-extension off
```

- `target`: those, and assays that declare `size=` and show no product of that size yet.
- `off`: no extension.

## What is tabulated

For each mode, with `scripts/score.py` against the bench table: bench `+` called, missed, without an answer;
bench `−` called negative, extra, without an answer; and the sizes of the products. Each product called from
the reads is compared with the product of the same pair in the assembly's run.

## Settled on one part, judged on the other

A rework of the extension default is settled on the `settle` half and judged on the `judge` half
(`runs.tsv`: the runs in the order of their accession, alternately). This run of 3.0.0 tunes nothing and
reports both.

## Added 2026-12-03, after a review

- The product of the group C reaction is 220 bp in these genomes (published as 219), and the tables are made
  by `tabulate.py`, not by `scripts/score.py`.
- The one product that extension gives is compared with the assembly by size, not by sequence.

## Added 2026-12-05: source and terms

- No paper. The read sets are those of `level2/ecoli_beghain2018`, public at the ENA; only their accessions are
  kept here.
