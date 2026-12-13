#!/usr/bin/env python3
"""Part R, rework of reads: the input folders of the SETTLE samples (links), never a judge sample.

    python3 -I validation/partR/settle_inputs.py WORK SHARES_INPUT SIM_SAMPLES EXT94_READS

WORK          the folder of the settle runs; input/<part> is made in it (it must not exist yet)
SHARES_INPUT  the samples of partR/shares_2026 (<sample>_1.fastq.gz, <sample>_2.fastq.gz), as its build.py writes
SIM_SAMPLES   the samples of partR/simulated_2026 (<sample>_R1.fastq.gz, <sample>_R2.fastq.gz), as its build.py writes
EXT94_READS   the read sets of partR/extension_ecoli94 (<run>_1.fastq.gz, <run>_2.fastq.gz)

Parts: A_E, A_B (set E and set B of shares_2026), A_E_T, A_B_T (their series T), S_B, S_C (parts B and C of
simulated_2026), ext94 (the settle half of extension_ecoli94). run_settle.sh runs them.
"""
import csv
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def rows(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def main(work, shares, sim, ext):
    design_a = rows(os.path.join(HERE, "shares_2026", "design.tsv"))
    design_s = rows(os.path.join(HERE, "simulated_2026", "design.tsv"))
    runs = rows(os.path.join(HERE, "extension_ecoli94", "runs.tsv"))
    judge = ({r["sample"] for r in design_a if r["part"] == "judge"}
             | {r["sample"] for r in design_s if r["part"] == "judge"}
             | {r["run"] for r in runs if r["part"] == "judge"})

    folders = {}  # part -> (source folder, sample names)
    for s in ("E", "B"):
        settle = [r for r in design_a if r["set"] == s and r["part"] == "settle"]
        folders["A_" + s] = (shares, [r["sample"] for r in settle], "_{}")
        folders["A_" + s + "_T"] = (shares, [r["sample"] for r in settle if r["series"] == "T"], "_{}")
    for s in ("B", "C"):
        folders["S_" + s] = (sim, [r["sample"] for r in design_s if r["set"] == s and r["part"] == "settle"], "_R{}")
    folders["ext94"] = (ext, [r["run"] for r in runs if r["part"] == "settle"], "_{}")

    # Everything is checked before the first link: no judge sample, every file there, no folder made yet.
    plan = {}
    for part, (source_dir, samples, mate) in folders.items():
        assert samples, part
        leaked = sorted(set(samples) & judge)
        if leaked:
            sys.exit(f"judge sample in {part}: {leaked}")
        names = [f"{x}{mate.format(m)}.fastq.gz" for x in samples for m in (1, 2)]
        for name in names:
            if not os.path.isfile(os.path.join(source_dir, name)):
                sys.exit(f"missing: {os.path.join(source_dir, name)}")
        folder = os.path.join(work, "input", part)
        if os.path.exists(folder):
            sys.exit(f"exists already: {folder}")
        plan[folder] = (os.path.abspath(source_dir), names)
    for folder, (source_dir, names) in plan.items():
        os.makedirs(folder)
        for name in names:
            os.symlink(os.path.join(source_dir, name), os.path.join(folder, name))
        print(folder, len(names), "files")
    print("checked: no judge sample in", os.path.join(work, "input"))


if __name__ == "__main__":
    if len(sys.argv) != 5:
        sys.exit(__doc__)
    main(*sys.argv[1:])
