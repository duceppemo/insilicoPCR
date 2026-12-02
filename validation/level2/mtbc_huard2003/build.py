#!/usr/bin/env python3
"""Huard et al. 2003: the truth table and the primer file of the M. tuberculosis complex typing PCRs.

    python3 -I validation/level2/mtbc_huard2003/build.py <work folder>

Reads source/table_1_primers.tsv and source/table_2_strains.tsv (Tables 1 and 2 of the paper) and
assemblies.tsv (the assembly of each strain of Table 2 that has one under its name). Writes truth.tsv beside
this script and primers.fasta into the work folder.
"""
import csv
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ANNEAL = {"1": 60, "2": 65}                    # program 1 and program 2 of the paper
# The columns of Table 2, in order, and the first primer of each pair in Table 1.
LOCI = [("16S", "16SRNAF"), ("rpoB", "rpoBF"), ("Rv0577", "Rv0577F"), ("IS1081", "1081F"), ("MPB70", "MB1"),
        ("IS1561", "IS1561F"), ("RD1", "Rv3877/8F"), ("RD4", "Rv1510F"), ("RD12", "Rv3120F"),
        ("RD13", "Rv1257cF"), ("RD7", "Rv1970F"), ("RD8", "RD8-5′jnF"), ("RD9", "Rv2073cF"), ("RD10", "RD10iF")]


def table(name):
    with open(os.path.join(HERE, name), encoding="utf-8") as handle:
        return [line.rstrip("\n").split("\t") for line in handle]


def bases(cell):
    """'5′ ACG GTG ... 3′' as ACGGTG..."""
    sequence = re.sub(r"[^ACGT]", "", cell.replace("5′", "").replace("3′", ""))
    return sequence


def main(work):
    primers = table("source/table_1_primers.tsv")
    by_name = {row[1]: index for index, row in enumerate(primers) if len(row) > 2}
    os.makedirs(work, exist_ok=True)
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for assay, first in LOCI:
            forward, reverse = primers[by_name[first]], primers[by_name[first] + 1]
            size = int(re.sub(r"[^0-9]", "", forward[4]))
            handle.write(">%s-F size=%d ta=%d\n%s\n>%s-R\n%s\n" % (
                assay, size, ANNEAL[forward[5].strip()], bases(forward[2]), assay, bases(reverse[2])))

    pinned = {row[0]: row[1] for row in table("assemblies.tsv")[1:]}
    rows = []
    for row in table("source/table_2_strains.tsv")[2:]:
        accession = pinned.get(row[0].strip())
        if accession is None or len(row) < 6:
            continue
        cells = row[5:] + [""] * (len(LOCI) - len(row[5:]))
        for (assay, _), cell in zip(LOCI, cells):
            sign = cell.strip()[:1]
            if sign == "+":
                rows.append([accession, assay, row[0], row[2], "positive"])
            elif sign in ("−", "-"):
                rows.append([accession, assay, row[0], row[2], "negative"])
            # an empty cell: the reaction was not run on this strain
    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "strain", "organism", "lab_call"])
        writer.writerows(rows)
    positives = sum(1 for row in rows if row[4] == "positive")
    print("%d strains, %d pairs (%d positive, %d negative)" % (len(set(r[0] for r in rows)), len(rows), positives, len(rows) - positives))


if __name__ == "__main__":
    main(sys.argv[1])
