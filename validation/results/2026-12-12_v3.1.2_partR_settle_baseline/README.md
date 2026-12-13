# insilicoPCR 3.1.2 on the settle parts of the rework of reads (part R)

2026-12-12. The baseline against which every build of the rework of reads is settled: release 3.1.2 run on the
**settle parts only** of the data fixed by [`PROTOCOL.md`](../../PROTOCOL.md) (additions of 2026-12-07 and
2026-12-08, revised 2026-12-11; data committed in PR #194, `fab4861`). No judge part has been run by any build.

The rework itself is planned in the addition of 2026-12-12 of the protocol. This record is not scored against any
rule: the rule is judged on the judge parts, after the declaration commit.

## What was run

Release 3.1.2, unpacked from `insilicoPCR-3.1.2-linux-x64.zip` (sha256 `8c456dbe9c20777e9a089492bbc8410d7b366a56f769f631beca4aa671c4cf0c`,
the digest GitHub gives for the release asset). Defaults (no `--read-extension` option: `unreported`), with the
modes the protocol compares on part C, on series T of part A and on `extension_ecoli94`. 8 threads, `nice -n 10`,
one run at a time.

```bash
python3 -I validation/partR/settle_inputs.py $WORK $SHARES_INPUT $SIM_SAMPLES $EXT94_READS
export ECOLI94_PRIMERS=...   # the primers.fasta of level2/ecoli_beghain2018/build.py, sha256 70caa272...
validation/partR/run_settle.sh $APP $WORK 3.1.2 default A_E A_B S_B S_C ext94
validation/partR/run_settle.sh $APP $WORK 3.1.2 target  S_C ext94 A_E_T A_B_T
validation/partR/run_settle.sh $APP $WORK 3.1.2 off     S_C ext94
python3 -I validation/partR/score_reads.py --out $SCORE \
    A_E_default=A:$WORK/runs/3.1.2/A_E_default A_B_default=A:$WORK/runs/3.1.2/A_B_default \
    A_E_T_target=A:$WORK/runs/3.1.2/A_E_T_target A_B_T_target=A:$WORK/runs/3.1.2/A_B_T_target \
    S_B_default=B:$WORK/runs/3.1.2/S_B_default S_C_default=C:$WORK/runs/3.1.2/S_C_default \
    S_C_target=C:$WORK/runs/3.1.2/S_C_target S_C_off=C:$WORK/runs/3.1.2/S_C_off \
    ext94_default=ext94:$WORK/runs/3.1.2/ext94_default ext94_target=ext94:$WORK/runs/3.1.2/ext94_target \
    ext94_off=ext94:$WORK/runs/3.1.2/ext94_off \
    --compare A_E_T_target=A_E_default --compare A_B_T_target=A_B_default \
    --compare S_C_target=S_C_default --compare ext94_target=ext94_default
```

The runs were made by an earlier copy of the two scripts with the paths written in; the scripts here take them as
arguments and give the same input folders (checked link by link) and the same commands. Every run ended with exit 0
and no sample failed.

| run | part | samples | mode | seconds |
|---|---|---|---|---|
| A_E_default | A, set E | 96 | default | 2,721 |
| A_B_default | A, set B | 64 | default | 2,083 |
| A_E_T_target | A, set E, series T | 60 | target | 1,543 |
| A_B_T_target | A, set B, series T | 40 | target | 1,544 |
| S_B_default | B | 10 | default | 276 |
| S_C_default | C | 20 | default | 851 |
| S_C_target | C | 20 | target | 1,119 |
| S_C_off | C | 20 | off | 129 |
| ext94_default | `extension_ecoli94` settle | 39 | default | 600 |
| ext94_target | `extension_ecoli94` settle | 39 | target | 608 |
| ext94_off | `extension_ecoli94` settle | 39 | off | 210 |

Series T of part A was run only with `target`: its default run is part of `A_E_default` and `A_B_default`.
Part B was not run with `target` or `off`.

## Files

- `summary.md`: the tables of `score_reads.py` for each run (shares at each true share, units by class,
  wrong calls, unexplained units, units without counts), and each `--compare`.
- `units.tsv.gz`: one row per unit and run; `apart.tsv`: products of one primer or of two assays.
- `results_<run>.json.gz`: each run's `results.json`, with its three local paths (`Input`, `Primer file`,
  `Output folder`) emptied. `score_reads.py` reads the primer file from `Primer file`, so it scores the run folders,
  not these copies.

## Result

- **No wrong call** in any run, and none that the SKESA assembly also holds. The products and the call agree at
  every declared size.
- **Unexplained units**: 16 in part B (the changed versions of 200, 350 and 1,150 bp, hidden by the 150-bp
  version of their assay at low shares, the 1,150-bp one at every share) and, in part C, the 1,000-bp product of
  `L1000c` behind its 150-bp chance product: 16 at the default, 7 with `target`, 16 with `off`. None in part A or
  `extension_ecoli94`.
- **The share** (read pairs, `truth.tsv`): *E. coli* shares rest on 1 to 3 informative reads (median 2), and a
  product at 10% reads 100% when the other strain lacks the gene, since its reads carry no primer there and never
  count; *Brucella* shares run 5 to 16 points low on average, down to 42 points low; the native version of part B
  reads 11 to 25 points low against the design share; in part C a product every read pair holds reads 96 to 97% on
  average, down to 75%.
- **Products without counts** (`ReadsSupporting` empty): set E of part A 137 (55 extended, 82 from the
  mini-assembly), part B 46, part C 21, `extension_ecoli94` 95.
- **`target` against the default**: no wrong call added, no unexplained unit added, no true product lost, on part
  C, series T of part A and `extension_ecoli94`; part C 16 unexplained units to 7, at 31% more run time (851 to
  1,119 s); the others unchanged.
