#!/usr/bin/env python3
"""Beghain et al. 2018: the truth table and the primer file of the E. coli phylogroup PCRs.

    python3 -I validation/level2/ecoli_beghain2018/build.py <work folder>

Reads source/table_s2_strains.tsv (Table S2 of the paper: the PCR results of each strain, done at the bench),
source/table_s1_primers.tsv (its Table S1) and source/PRJEB20550_runs.tsv (the read sets of the study in the
ENA). Writes truth.tsv and runs.tsv beside this script, and primers.fasta into the work folder.
"""
import csv
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
QUADRUPLEX = ["arpA", "chuA", "yjaA", "TspE4C2"]          # the order of the signs in Table S2
# Clermont et al. 2013: 59 °C for the quadruplex and the group C reaction, 57 °C for the group E reaction.
ASSAYS = [  # name, forward, reverse, size, ta, reaction
    ("arpA", "arpA_F", "arpA_R", 400, 59, "quadruplex"),
    ("chuA", "chuA_F", "chuA_R", 288, 59, "quadruplex"),
    ("yjaA", "yjaA_F", "yjaA_R", 211, 59, "quadruplex"),
    ("TspE4C2", "TspE4.C2_F", "TspE4.C2_R", 152, 59, "quadruplex"),
    ("GpC", "Gp.C_F", "Gp.C_R", 219, 59, None),
    ("GpE", "Gp.E_F", "Gp.E_R", 301, 57, None),
]


def rows(name):
    with open(os.path.join(HERE, "source", name), encoding="utf-8", newline="") as handle:
        return list(csv.reader(handle, delimiter="\t"))


def key(name):
    """A strain's name without spaces, signs and leading zeros of its number: 'NILS 1' is 'NILS01'."""
    text = re.sub(r"[^A-Z0-9]", "", name.upper())
    match = re.fullmatch(r"([A-Z]+)0*(\d+)", text)
    return match.group(1) + match.group(2) if match else text


def main(work):
    primers = {row[0]: row[1] for row in rows("table_s1_primers.tsv")[3:] if len(row) > 1 and row[1]}
    os.makedirs(work, exist_ok=True)
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for name, forward, reverse, size, ta, reaction in ASSAYS:
            mix = " mix=%s" % reaction if reaction else ""
            handle.write(">%s-F size=%d ta=%d%s\n%s\n>%s-R\n%s\n" % (name, size, ta, mix, primers[forward], name, primers[reverse]))

    runs = {}
    for row in csv.DictReader(open(os.path.join(HERE, "source", "PRJEB20550_runs.tsv"), encoding="utf-8"), delimiter="\t"):
        title = re.sub(r"^(Escherichia (coli|sp\.)|Citrobacter sp\.) ", "", row["sample_title"])
        runs.setdefault(key(title), []).append((row["run_accession"], title))

    truth, kept, left_out = [], [], []
    for row in rows("table_s2_strains.tsv")[4:]:
        if not row or not row[0] or row[0][0] in "*†‡§|#":
            continue
        strain = row[0].replace("#", "").strip()
        signs = re.findall(r"[+-]", row[3])
        if len(signs) != 4:
            left_out.append((strain, "no bench quadruplex result in Table S2"))
            continue
        found = runs.get(key(strain), [])
        if len(found) != 1:
            with_x = runs.get(key(strain) + "X", [])
            left_out.append((strain, "its read set in PRJEB20550 is named '%s': the x is not explained" % with_x[0][1]
                             if with_x else "no read set under its name in PRJEB20550"))
            continue
        run = found[0][0]
        kept.append((run, strain, found[0][1]))
        for assay, sign in zip(QUADRUPLEX, signs):
            truth.append([run, assay, strain, "quadruplex", "positive" if sign == "+" else "negative"])
        # The group C and group E reactions: Table S2 prints the positives only, so only they are scored.
        for assay, mark in (("GpC", "Gp.C+"), ("GpE", "Gp.E+")):
            if mark in row[4]:
                truth.append([run, assay, strain, "group-specific", "positive"])

    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "strain", "kind", "lab_call"])
        writer.writerows(truth)
    with open(os.path.join(HERE, "runs.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["run", "strain", "ena_sample_title"])
        writer.writerows(sorted(kept))
    with open(os.path.join(HERE, "left_out.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["strain", "why"])
        writer.writerows(left_out)
    positives = sum(1 for row in truth if row[4] == "positive")
    print("%d strains, %d pairs (%d positive, %d negative); %d strains left out" % (
        len(kept), len(truth), positives, len(truth) - positives, len(left_out)))


if __name__ == "__main__":
    main(sys.argv[1])
