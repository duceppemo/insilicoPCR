#!/usr/bin/env python3
"""Hoover et al. 2026 on genomes of known species: the expected results and the primer file (level 3).

    python3 -I validation/level3/brucella_hoover2026/build.py <work folder> <folder of the assemblies>

Reads controls_from_brucellaid.tsv (one genome for each species of the genus, as curated in BrucellaID) and
writes expected.tsv beside this script; into the work folder, primers.fasta and links to the assemblies named
by their accession.
"""
import csv
import glob
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ANNEAL = 62          # 40 cycles of 3 s at 95 °C and 30 s at 62 °C
OLIGOS = [  # Table 1 of the paper, dye and quencher left out
    ("Bru_genus", "CGCGCATGATACCACTTCT", "GTGTTCGCGCATGTTGAAG", "AGGTGCGGTCGATAAACTTCTGGAAC"),
    ("BA", "CATACAACCGCCATGGGT", "CTCTCGCGCCGTATCAG", "ACAGACGGTCGGCCATTCCA"),
    ("BM_10", "ATGGTCGGCAACGAGTG", "GCGGCGAAGGAACAAGT", "CTGCCTGTTTGGCCTGATAGT"),
    ("BS", "CCATAAAGCGCAAAGATCACAA", "AACCCTGTCGTCATGAAGTG", "CACCGTAGAGAATGCCCACTGCAT"),
]
# The species the paper ran at the bench (its Table S1), and what each assay gave there: the genus assay every
# classical Brucella, each species assay its own species alone. A species the paper did not run has no
# expected result.
TESTED = {"abortus", "suis", "melitensis", "canis", "ceti", "ovis", "microti", "neotomae"}
OWN = {"BA": "abortus", "BM_10": "melitensis", "BS": "suis"}


def main(work, assemblies):
    os.makedirs(os.path.join(work, "assemblies"), exist_ok=True)
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for name, forward, reverse, probe in OLIGOS:
            handle.write(">%s-F ta=%d\n%s\n>%s-R\n%s\n>%s-P\n%s\n" % (name, ANNEAL, forward, name, reverse, name, probe))
    rows = []
    with open(os.path.join(HERE, "controls_from_brucellaid.tsv"), encoding="utf-8", newline="") as handle:
        for row in csv.DictReader(handle, delimiter="\t"):
            accession = row["id"]
            found = glob.glob(os.path.join(assemblies, accession + "_*")) + glob.glob(os.path.join(assemblies, accession + ".*"))
            if len(found) != 1:
                raise SystemExit("%d files for %s" % (len(found), accession))
            link = os.path.join(work, "assemblies", accession + (".fasta.gz" if found[0].endswith(".gz") else ".fasta"))
            if not os.path.exists(link):
                os.symlink(os.path.abspath(found[0]), link)
            species = re.sub(r"^control: Brucella ", "", row["evidence_says"]).split(" (")[0]
            for name, _, _, _ in OLIGOS:
                if species not in TESTED:
                    expected, why = "not-scored", "the paper ran no strain of this species"
                elif name == "Bru_genus":
                    expected, why = "positive", "a classical species the paper ran"
                else:
                    expected = "positive" if OWN[name] == species else "negative"
                    why = "the assay of this species" if expected == "positive" else "the assay of another species"
                rows.append([accession, name, species, row["ncbi_label"], expected, why])
    with open(os.path.join(HERE, "expected.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "kind", "ncbi_label", "lab_call", "why"])
        writer.writerows(rows)
    count = {}
    for row in rows:
        count[row[4]] = count.get(row[4], 0) + 1
    print(len(rows) // len(OLIGOS), "genomes;", count)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
