#!/usr/bin/env python3
"""López-Goñi et al. 2008: the truth table and the primer file of the Bruce-ladder multiplex PCR.

    python3 -I validation/level2/bruceladder_lopezgoni2008/build.py <work folder>

Reads primers.tsv (Table 1 of the paper), patterns.tsv (the bands of each species and vaccine strain, Figure 1),
strains.tsv (the strains of the paper's list that have an assembly under their name) and assemblies.tsv.
Writes truth.tsv beside this script and primers.fasta into the work folder.
"""
import csv
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ANNEAL = 64                                    # 25 cycles: 35 s at 95 °C, 45 s at 64 °C, 3 min at 72 °C


def table(name):
    with open(os.path.join(HERE, name), encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def main(work):
    primers = table("primers.tsv")
    os.makedirs(work, exist_ok=True)
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for row in primers:
            # a band the paper gives at two sizes declares both: either is the pair's product
            sizes = row["size"] + ("," + row["other_size"] if row["other_size"] else "")
            handle.write(">%s-F size=%s ta=%d mix=bruceladder\n%s\n>%s-R\n%s\n" % (
                row["assay"], sizes, ANNEAL, row["forward"], row["assay"], row["reverse"]))

    bands = {row["kind"]: set(int(b) for b in row["bands"].split(",")) for row in table("patterns.tsv")}
    accession = {row["strain"]: row["accession"] for row in table("assemblies.tsv")}
    rows = []
    for strain in table("strains.tsv"):
        mine = bands[strain["kind"]]
        for row in primers:
            possible = [int(row["size"])] + ([int(row["other_size"])] if row["other_size"] else [])
            seen = [size for size in possible if size in mine]
            assert len(seen) <= 1
            rows.append([accession[strain["strain_in_supplement"]], row["assay"], strain["strain_in_supplement"],
                         strain["kind"], "positive" if seen else "negative", seen[0] if seen else ""])
    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "strain", "kind", "lab_call", "band_bp"])
        writer.writerows(rows)
    positives = sum(1 for row in rows if row[4] == "positive")
    print("%d strains, %d pairs (%d with a band, %d without)" % (len(rows) // len(primers), len(rows), positives, len(rows) - positives))


if __name__ == "__main__":
    main(sys.argv[1])
