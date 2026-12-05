#!/usr/bin/env python3
"""The 3' penalty of the sites the 3' rule refuses, against the laboratory result, from the stored records.

    python3 -I validation/scripts/three_prime_table.py validation/results [folder of sites_<record>.tsv.gz]

For each record listed below, takes the pairs that the program calls negative and for which the only reasons
it lists are sites refused by the 3' rule (no site under the Tm, no other reason). The pair's penalty is the
highest among its refused primers. Prints one table: pairs by penalty and by laboratory result.

With the folder of the sites' own Tm (scripts/three_prime_tm.py and SiteTm.java), prints two more: the pairs
whose refused sites all reach the Tm the assay needs, where the 3' rule is all that refuses the product, and
the pairs with a refused site under it.
"""
import collections
import csv
import gzip
import json
import os
import re
import sys

RECORDS = [  # record folder, label of the run
    ("2026-12-02_v3.0.0_knight2025", "primary"),
    ("2026-12-02_v3.0.0_doring2019", "primary"),
    ("2026-12-02_v3.0.0_ednassay_kronenberger2022", "sybr"),
    ("2026-12-02_v3.0.0_xylella_dupas2019", "primary"),
    ("2026-12-02_v3.0.0_mtbc_huard2003", "primary"),
    ("2026-12-02_v3.0.0_bruceladder_lopezgoni2008", "primary"),
    ("2026-12-02_v3.0.0_ecoli_beghain2018", "assemblies_primary"),
    ("2026-12-02_v3.0.0_brucella_hoover2026", "primary"),
    ("2026-12-02_v3.0.0_brucella_hoover2026_refseq", "refseq"),
]
PENALTY = re.compile(r"3' penalty of (\d+)")
BINS = ["1", "2", "3", "4", "5 or more"]


def table(root, sites, keep):
    print("| Record | Laboratory result | " + " | ".join("Penalty " + b for b in BINS) + " |")
    print("|---|---|" + "---|" * len(BINS))
    for folder, label in RECORDS:
        base = os.path.join(root, folder)
        name = folder.split("_", 2)[2]
        with gzip.open(os.path.join(base, "results_%s.json.gz" % label), "rt", encoding="utf-8") as handle:
            results = json.load(handle)
        reasons = collections.defaultdict(list)
        for row in results["no_product"]:
            reasons[(row["Sample"], row["Assay"])].append(row)
        reaches = {}
        if sites:
            with gzip.open(os.path.join(sites, "sites_%s.tsv.gz" % name), "rt", encoding="utf-8", newline="") as handle:
                for site in csv.DictReader(handle, delimiter="\t"):
                    key = (site["sample"], site["assay"])
                    reaches[key] = reaches.get(key, True) and float(site["site_tm"]) >= float(site["needed_tm"])
        counts = collections.defaultdict(collections.Counter)
        path = os.path.join(base, "pairs_%s.tsv" % label)
        opened = open(path, encoding="utf-8", newline="") if os.path.exists(path) else gzip.open(
            path + ".gz", "rt", encoding="utf-8", newline="")
        with opened as handle:
            for pair in csv.DictReader(handle, delimiter="\t"):
                if pair["in_silico"] != "negative":
                    continue
                key = (pair["sample"], pair["assay"])
                rows = reasons.get(key, [])
                found = [PENALTY.search(r["Reason"] or "") for r in rows if r["Oligo"] and not r["Oligo"].endswith("-P")]
                if not rows or len(found) != len(rows) or not all(found):
                    continue                      # a Tm rejection, a probe, or a reason for the assay as a whole
                if keep is not None and reaches[key] != keep:
                    continue
                penalty = max(int(m.group(1)) for m in found)
                lab = pair["lab_class"] or pair["lab_call"]
                counts[lab][BINS[min(penalty, 5) - 1]] += 1
        for lab in sorted(counts):
            print("| %s, %s | %s | %s |" % (name, label, lab, " | ".join(str(counts[lab][b]) for b in BINS)))


def main(root, sites=None):
    table(root, None, None)
    if sites:
        print("\nPairs whose refused sites all reach the Tm needed:\n")
        table(root, sites, True)
        print("\nPairs with a refused site under the Tm needed:\n")
        table(root, sites, False)


if __name__ == "__main__":
    main(*sys.argv[1:3])
