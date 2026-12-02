#!/usr/bin/env python3
"""Hoover et al. 2026 on the RefSeq panel of the genus: the expected results (level 3).

    python3 -I validation/level3/brucella_hoover2026/build_refseq.py <work folder> <folder of the genomes>

Reads refseq_panel.tsv (every RefSeq assembly of the genus and of its close relatives, with its species label,
as pinned in primer-finder's validation) and mislabelled_in_brucellaid.txt. Writes expected_refseq.tsv beside
this script; into the work folder, links to the genomes (primers.fasta is written by build.py).
"""
import csv
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ASSAYS = ["Bru_genus", "BA", "BM_10", "BS"]
TESTED = {"abortus", "suis", "melitensis", "canis", "ceti", "ovis", "microti", "neotomae"}   # run at the bench
OWN = {"BA": "abortus", "BM_10": "melitensis", "BS": "suis"}


def main(work, genomes):
    doubted = {re.sub(r"^GC[AF]_", "", line.strip()).split(".")[0]
               for line in open(os.path.join(HERE, "mislabelled_in_brucellaid.txt"), encoding="utf-8") if line.strip()}
    os.makedirs(os.path.join(work, "refseq"), exist_ok=True)
    rows, count = [], {}
    with open(os.path.join(HERE, "refseq_panel.tsv"), encoding="utf-8", newline="") as handle:
        for row in csv.DictReader(handle, delimiter="\t"):
            accession = row["accession"]
            source = os.path.join(genomes, accession + ".fasta")
            if not os.path.exists(source):
                raise SystemExit("no file for " + accession)
            link = os.path.join(work, "refseq", accession + ".fasta")
            if not os.path.lexists(link):
                os.symlink(os.path.abspath(source), link)
            species = row["species"]
            if accession[4:].split(".")[0] in doubted:
                why = "left out beforehand: its label is doubted in BrucellaID's curation (distance and MLST)"
            elif row["group"] not in TESTED:
                why = "the paper ran no strain of this species at the bench"
            else:
                why = ""
            for assay in ASSAYS:
                if why:
                    expected = "not-scored"
                elif assay == "Bru_genus":
                    expected = "positive"
                else:
                    expected = "positive" if OWN[assay] == species else "negative"
                rows.append([accession, assay, row["group"] if not why else row["group"] + " (not scored)", row["organism"],
                             row["level"], row["revised"], row["note"], expected, why])
                count[expected] = count.get(expected, 0) + 1
    with open(os.path.join(HERE, "expected_refseq.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "kind", "organism", "level", "label_revised_by_the_paper", "note", "lab_call", "why_not_scored"])
        writer.writerows(rows)
    print(len(rows) // len(ASSAYS), "genomes;", count)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
