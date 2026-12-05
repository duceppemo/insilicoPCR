#!/usr/bin/env python3
"""Kronenberger et al. 2022 (eDNAssay): the truth tables, the templates and the primer files.

    python3 -I validation/level1/ednassay_kronenberger2022/build.py <work folder> \
        <SYBR_training_data.csv> <TaqMan_training_data.csv> <genbank.fasta>

The two CSV files are the authors' (see SOURCE.md); genbank.fasta holds the GenBank records named in them
(accessions.txt). Writes truth_sybr.tsv and truth_taqman.tsv beside this script; into the work folder,
templates/<sample>.fasta, primers_only.fasta and primers_probes.fasta.
"""
import csv
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ANNEAL = 60          # 45 cycles of 15 s at 95 °C and 1 min at 60 °C, both chemistries
CALL = {"Amp": "positive", "NoAmp": "negative"}


def main(work, sybr_csv, taqman_csv, fasta):
    oligos = {}
    with open(os.path.join(HERE, "oligos.tsv"), encoding="utf-8", newline="") as handle:
        for row in csv.DictReader(handle, delimiter="\t"):
            oligos.setdefault(row["assay"], {})[row["role"]] = row["sequence"]
    os.makedirs(os.path.join(work, "templates"), exist_ok=True)
    with open(os.path.join(work, "primers_only.fasta"), "w") as only, \
            open(os.path.join(work, "primers_probes.fasta"), "w") as full:
        for assay, o in sorted(oligos.items()):
            pair = ">%s-F ta=%d\n%s\n>%s-R\n%s\n" % (assay, ANNEAL, o["F"], assay, o["R"])
            only.write(pair)
            full.write(pair + ">%s-P\n%s\n" % (assay, o["P"]))

    records, name = {}, None
    for line in open(fasta, encoding="utf-8"):
        line = line.strip()
        if line.startswith(">"):
            name = line[1:].split()[0]
            records[name] = []
        elif name:
            records[name].append(line.upper())
    sample = {accession: accession.replace(".", "_") for accession in records}
    for accession, lines in records.items():
        with open(os.path.join(work, "templates", sample[accession] + ".fasta"), "w") as handle:
            handle.write(">%s %s\n%s\n" % (sample[accession], accession, "".join(lines)))

    def read(path):
        with open(path, encoding="utf-8", newline="") as handle:
            return list(csv.DictReader(handle))

    sybr = read(sybr_csv)
    amplified_with_primers = {(row["Assay"], row["Name"].split()[0]) for row in sybr if row["Results"] == "Amp"}
    in_sybr = {(row["Assay"], row["Name"].split()[0]) for row in sybr}

    def write(name, rows):
        with open(os.path.join(HERE, name), "w", encoding="utf-8", newline="") as handle:
            writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
            writer.writerow(["sample", "assay", "accession", "taxon", "kind", "lab_call", "primer_mismatches_in_source",
                             "probe_mismatches_in_source"])
            writer.writerows(rows)
        positives = sum(1 for row in rows if row[5] == "positive")
        print("%s: %d pairs (%d amplified, %d not)" % (name, len(rows), positives, len(rows) - positives))

    write("truth_sybr.tsv", [[sample[row["Name"].split()[0]], row["Assay"], row["Name"].split()[0], row["Taxon"], "primers",
                              CALL[row["Results"]], row["FRmm_total"], ""] for row in sybr])
    # With the probe, only the templates that were run: those that amplified with the primers, and those the
    # primer table does not hold. A template that did not amplify with the primers was not run again.
    taqman = []
    for row in read(taqman_csv):
        key = (row["Assay"], row["Name"].split()[0])
        if key in in_sybr and key not in amplified_with_primers:
            continue
        taqman.append([sample[key[1]], row["Assay"], key[1], row["Taxon"], "probe", CALL[row["Results"]],
                       row["FRmm_total"], row["Pmm_total"]])
    write("truth_taqman.tsv", taqman)


if __name__ == "__main__":
    main(*sys.argv[1:5])
