#!/usr/bin/env python3
"""Dupas et al. 2019: the truth table and the primer file of the six Xylella fastidiosa assays.

    python3 -I validation/level2/xylella_dupas2019/build.py <work folder>

Reads source/table_1_strains.tsv (Table 1 of the paper: the mean Ct of each strain with each assay, or `na`),
source/table_3_primers.tsv (its Table 3) and assemblies.tsv (the assembly pinned for each strain that has one
under its name). Writes truth.tsv beside this script and primers.fasta into the work folder.
"""
import csv
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ANNEAL = 60                                    # 40 cycles of 15 s at 95 °C and 30 s at 60 °C
COLUMNS = ["XF", "XFF", "XFM", "XFMO", "XFP", "XFFSL"]     # the order of Table 1's Ct columns


def table(name):
    with open(os.path.join(HERE, name), encoding="utf-8") as handle:
        return [line.rstrip("\n").split("\t") for line in handle]


def main(work):
    oligos, sizes = {}, {}
    for row in table("source/table_3_primers.tsv"):
        match = re.fullmatch(r"(XF[A-Z]*)-([FRP])", row[0].strip())
        if not match:
            continue
        # a probe is printed with its dye and quencher: 'ROX- ACG...-BHQ2'
        sequence = re.sub(r"^(FAM|HEX|ROX|CY5)-\s*|-BHQ\d$", "", row[1].strip())
        assert re.fullmatch(r"[ACGT]+", sequence), row
        oligos[(match.group(1), match.group(2))] = sequence
        if len(row) > 2 and row[2].strip().isdigit():
            sizes[match.group(1)] = int(row[2])
    os.makedirs(work, exist_ok=True)
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for assay in COLUMNS:
            handle.write(">%s-F size=%d ta=%d\n%s\n>%s-R\n%s\n>%s-P\n%s\n" % (
                assay, sizes[assay], ANNEAL, oligos[(assay, "F")], assay, oligos[(assay, "R")], assay, oligos[(assay, "P")]))

    pinned = {row[0]: row[1] for row in table("assemblies.tsv")[1:]}
    rows, left_out = [], 0
    for row in table("source/table_1_strains.tsv")[2:]:
        if len(row) < 8:
            continue
        accession = pinned.get(row[0])
        if accession is None:
            left_out += 1
            continue
        for assay, cell in zip(COLUMNS, row[2:8]):
            # a footnote letter may follow the first value of a column ('nab')
            value = re.sub(r"^na[a-z]$", "na", cell.strip())
            call = "negative" if value == "na" else "positive"
            assert value == "na" or float(value) > 0, row
            rows.append([accession, assay, row[0], row[1], call, "" if value == "na" else value])
    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "strain", "nomenclature", "lab_call", "mean_ct"])
        writer.writerows(rows)
    positives = sum(1 for row in rows if row[4] == "positive")
    print("%d strains with an assembly, %d pairs (%d positive, %d negative); %d strains of Table 1 left out"
          % (len(rows) // len(COLUMNS), len(rows), positives, len(rows) - positives, left_out))


if __name__ == "__main__":
    main(sys.argv[1])
