# insilicoPCR 3.0.0, the modes of read extension on short reads (part R)

> **Corrections of 2026-12-03.** A review of the records found statements below that need correcting. They are
> listed at the end of this page; the text and the tables above them are left as first written.

2026-12-03. Data set: [`partR/extension_ecoli94`](../../partR/extension_ecoli94/SOURCE.md), committed in
`a75b0f9` before the runs. Rules: [`PROTOCOL.md`](../../PROTOCOL.md) as committed in `a81e924`.

The 77 *E. coli* read sets of 2 × 94 bases of [`level2/ecoli_beghain2018`](../../level2/ecoli_beghain2018/SOURCE.md):
316 pairs of a strain and a reaction with a bench result, whose products (152 to 400 bp) are all longer than
a read. Each product's sequence is known from the assembly of the same reads.

## What was run

```bash
$APP/run-insilicoPCR.sh -i $WORK/ext/reads -p $ECOLI/primers.fasta -o $WORK/ext/out_target -t 12 --read-extension target
$APP/run-insilicoPCR.sh -i $WORK/ext/reads -p $ECOLI/primers.fasta -o $WORK/ext/out_off    -t 12 --read-extension off
python3 -I validation/partR/extension_ecoli94/tabulate.py $WORK     # extension.md, extension_pairs.tsv
```

The default mode, `unreported`, is the primary run of the
[level 2 record](../2026-12-02_v3.0.0_ecoli_beghain2018/README.md), cut down to these 77 read sets. `target`
took 26 minutes and `off` 9, on 12 threads. The copies of the program's output kept here have their three
local paths emptied.

## Result

| Mode | Bench `+`: called / missed / no answer | Bench `−`: negative / extra / no answer |
|---|---|---|
| `unreported` (default) | 176 / 0 / 4 | 134 / 0 / 2 |
| `target` | 176 / 0 / 4 | 134 / 0 / 2 |
| `off` | 175 / 0 / 5 | 107 / 0 / 29 |

- **`target` and the default give the same call and the same sizes on all 316 pairs.**
- **`off` gives no wrong call, and fewer answers.** 34 pairs become `unchecked`: 27 that were plain
  negatives, 6 that were already without an answer, and one positive (ECOR04 *arpA*, 400 bp, the only product
  of the three runs that came from extension).
- **175 of the 176 positive calls come from the mini-assembly in every mode**, and every called product has
  the size it has in the assembly of the same reads. On these read sets extension is what lets the program
  say *no*: it adds one positive call.
- The two halves fixed beforehand (`settle`, `judge`: alternating by accession) show the same pattern
  (`extension.md`).

## What this record does not say

- Whether the default should go on past a product without its probe, or look for a longer product than the
  declared one: no assay here has a probe, and no strain called here has a product of another size. (IAI42,
  whose *arpA* product is 1,177 bp, is in the read sets of 2 × 94 bases and stays `unconfirmed` in the default
  and in `target`.)
- The cost of extension on deeper or longer reads: here `target` took three times as long as `off`.

## Corrections of 2026-12-03 (review)

1. **Extension built a product for two bench-negative pairs**, and only the check against read pairs kept
   them from being reported: *arpA* in IAI66, 400 bp, the expected size, from 2 of 2 reverse-seeded reads; and
   *yjaA* in IAI15, 2,918 bp. The page did not say so.
2. `off` loses **28** answers, not 34: six of the 34 `unchecked` pairs had no answer in the default either.
3. One product in the three runs comes from extension, and it was compared with the assembly by its size
   only, not by its sequence as the definition promised. `target` equals the default by construction on
   assays that declare their size and show no other.
4. The commands above are shortened: the reads are in `reads94`, and `tabulate.py` takes
   `--out … unreported=… target=… off=…`.

## Added 2026-12-05

Before the repository's `validation` branch was published, its history was rewritten to empty the local
paths in the results stored by its first commits; nothing else in them changed, and `a81e924` (the protocol)
keeps its name. The commit named above as `a75b0f9` is now `9aadcde`.
