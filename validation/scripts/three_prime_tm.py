#!/usr/bin/env python3
"""The Tm of the sites that the 3' rule refuses, which the reports of 3.0.0 do not give.

    python3 -I validation/scripts/three_prime_tm.py --results results.json[.gz] --primers primers.fasta \\
        --sequences <folder of the FASTA files that were run> --out sites.tsv

For each row of the no-product report whose reason is the 3' rule, cuts the reported best site out of the
sample's sequence with three bases on either side, in the oligo's sense, and writes
`sample, assay, oligo, penalty, needed_tm, oligo_sequence, stretch`. SiteTm.java then gives the Tm:

    cut -f1-3,6,7 sites.tsv | awk -F'\\t' 'NR>1{print $1"|"$2"|"$3"\\t"$4"\\t"$5}' | java -cp <jar>:<classes> SiteTm 3 0.8 250
"""
import argparse
import csv
import gzip
import json
import os
import re

COMPLEMENT = str.maketrans("ACGTRYKMSWBDHVN", "TGCAYRMKSWVHDBN")
PENALTY = re.compile(r"3' penalty of (\d+)")
SITE = re.compile(r"^(.+):(\d+)-(\d+)\(([+-])\)$")
FLANK = 3


def read_fasta(path):
    records, name = {}, None
    opener = gzip.open if path.endswith(".gz") else open
    with opener(path, "rt") as handle:
        for line in handle:
            if line.startswith(">"):
                name = line[1:].split()[0]
                records[name] = []
            else:
                records[name].append(line.strip())
    return {k: "".join(v).upper() for k, v in records.items()}


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--results", required=True)
    parser.add_argument("--primers", required=True)
    parser.add_argument("--sequences", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    opener = gzip.open if args.results.endswith(".gz") else open
    with opener(args.results, "rt", encoding="utf-8") as handle:
        results = json.load(handle)
    oligos = {}
    with open(args.primers) as handle:
        lines = [line.strip() for line in handle if line.strip()]
    for header, sequence in zip(lines[0::2], lines[1::2]):
        oligos[header[1:].split()[0]] = sequence.upper()
    files = {s["Sample"]: s["Files"][0] for s in results["samples"]}

    rows = []
    by_sample = {}
    for row in results["no_product"]:
        match = PENALTY.search(row["Reason"] or "")
        if match and row["BestSite"]:
            by_sample.setdefault(row["Sample"], []).append((row, int(match.group(1))))
    for sample in sorted(by_sample):
        contigs = read_fasta(os.path.join(args.sequences, files[sample]))
        for row, penalty in by_sample[sample]:
            contig, start, end, strand = SITE.match(row["BestSite"]).groups()
            sequence = contigs[contig]
            stretch = sequence[max(0, int(start) - 1 - FLANK):int(end) + FLANK]
            if strand == "-":
                stretch = stretch.translate(COMPLEMENT)[::-1]
            rows.append([sample, row["Assay"], row["Oligo"], penalty, row["NeededTm"], oligos[row["Oligo"]], stretch])
    with open(args.out, "w", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "oligo", "penalty", "needed_tm", "oligo_sequence", "stretch"])
        writer.writerows(rows)
    print(len(rows), "sites")


if __name__ == "__main__":
    main()
