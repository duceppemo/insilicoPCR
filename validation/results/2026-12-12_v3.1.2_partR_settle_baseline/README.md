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

The runs were made by an earlier copy of the two scripts with the paths written in, into `runs/<run>`, and moved to
`runs/3.1.2/<run>` afterwards (so the copies' `Output folder`, emptied here, named the first place); the scripts here
take the paths as arguments and give the same input folders (checked link by link) and the same options. Every run
ended with exit 0 and no sample failed. The scoring above is that of `score_reads.py` as committed with this record,
after the five-reviewer round.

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
- **Unexplained units**: 32 at the default, all in parts B and C (summary.md, "Totals by build and mode"). Part B,
  16: the changed versions of 200 and 350 bp at design shares of 1 to 10%, and of 1,150 bp at 1 to 70% (reported
  at 100%); in each, the report holds only the 150-bp version of the assay and nothing names the other. Part C,
  16 at the default, 7 with `target`, 16 with `off`: the 1,000-bp product of `L1000c`, whose 150-bp chance product
  is reported in every sample. None in part A or `extension_ecoli94`.
- **The share** (part A against `truth.tsv`, the read pairs of the sample):
  - *E. coli* (set E): 80 units with a share; their informative reads number 1 to 10, median 2, and 76 of the 80
    rest on 1 to 3. A product held by one strain only reads 100% of the locus (at 10% of the sample, 90 points
    high), since the other strain's reads carry no primer there and are never counted.
  - *Brucella* (set B): every strain holds the locus. By assay, from 3.6 (BA) to 13.9 (`Bru_genus`) points low on
    average, down to 42 points low; at a true share of 100%, 14 points low on average.
  - Part B, the native version against the design share: 11 to 25 points low on average at 30 to 95%, 8 to 9 at
    98 and 99%, 0 at 100%. Against the share among the read pairs that hold a version whole (`holders.tsv`): the
    native version of `V_ins50` 20 points low on average, that of `V_del60` 2 points high; `V_ins200` and
    `V_ins1000` get no such share (no read pair holds their changed version whole).
  - Part C: the products both genomes hold read 96.6% on average, down to 75%.
- **Reported products without counts** (`ReadsSupporting` empty): set E of part A 137 (55 extended, 82 from the
  mini-assembly; 80 in series T with `target`), part B 46, part C 21 at the default (26 with `target`, 5 with
  `off`), `extension_ecoli94` 95 in each mode (all from the mini-assembly); none in set B.
- **Withheld at a true share of 0** (no wrong call, listed): B03-D010, BS at 85 bp (a minority product), and in
  `extension_ecoli94`, *arpA* in ERR1949064 and ERR1949078 at the default and with `target` (not closed by
  extension; not confirmed by read pairs).
- **`target` against the default**: no wrong call added, no unexplained unit added, no true product lost, on part
  C, series T of part A and `extension_ecoli94`; part C 16 unexplained units to 7, at 31% more run time (851 to
  1,119 s); the others unchanged.
- **`extension_ecoli94`**: IAI42 *arpA* (ERR1949056) is scored at its bench band of about 1.2 kb (1,177 bp from the
  reads, an IS*1* in the product; the level 2 record of 2026-12-02), not at the declared 400 bp; 3.1.2 withholds it
  (not confirmed by read pairs) at the default and with `target`, and gives no product with `off`. Five units of
  assays without a bench result in the sample (GpC) are listed, not scored.
