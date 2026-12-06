#!/usr/bin/env python3
"""The cause of each disagreement of a Kayama 2021 run, by the rule the maintainer chose on 2026-12-06, after the run.

    python3 -I causes.py --pairs pairs_<run>.tsv --results results_<run>.json.gz --scan site_scan_<setting>.tsv.gz \\
                         --truth ../../level1/kayama2021/truth.tsv --needed-tm 51 --out disagreements_<run>.tsv

The rule, in this order (README.md says why):
  - an extra pair (a product the gel does not show): `unexplained`;
  - a missed pair of set 34 or set 51 on a template where the gel results of the two differ (one primer pair under
    two names: PROTOCOL.md, second addition of 2026-12-05): `truth`;
  - a missed pair each of whose primers has a window on the template that reaches the Tm needed, by the
    exhaustive scan (site_scan_<setting>.tsv.gz, its Tms to 0.001 °C: any placement without a gap, whatever its 3'
    end, at the run's primer concentration): `rule-strict`;
  - any other missed pair: `unexplained` (no window of one of its primers reaches the Tm needed: that a site of
    the pair made the band cannot be shown).
"""
import argparse
import csv
import gzip
import json


def opened(path):
    return gzip.open(path, "rt", encoding="utf-8") if path.endswith(".gz") else open(path, encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    for name in ("--pairs", "--results", "--scan", "--truth", "--out"):
        parser.add_argument(name, required=True)
    parser.add_argument("--needed-tm", type=float, required=True)
    args = parser.parse_args()

    scan = {}
    with opened(args.scan) as handle:
        for line in handle:
            sample, oligo, any_window, paired_end = line.rstrip("\n").split("\t")
            scan[(sample, oligo)] = (float(any_window), float(paired_end))
    with opened(args.truth) as handle:
        gel = {(r["sample"], r["assay"]): r["lab_call"] for r in csv.DictReader(handle, delimiter="\t")}
    with opened(args.results) as handle:
        results = json.load(handle)
    reasons = {}
    for row in results["no_product"]:
        reasons.setdefault((row["Sample"], row["Assay"]), []).append("%s: %s" % (row["Oligo"], row["Reason"]))
    with opened(args.pairs) as handle:
        pairs = list(csv.DictReader(handle, delimiter="\t"))

    rows = []
    for p in pairs:
        if p["outcome"] not in ("missed", "extra"):
            continue
        key = (p["sample"], p["assay"])
        windows = {role: scan[(key[0], "%s-%s" % (key[1], role))] for role in ("F", "R")}
        weakest = min(windows, key=lambda role: windows[role][0])
        described = "; ".join("%s best window %.1f °C, with its last 5 bases paired %s" % (
            role, windows[role][0], "none" if windows[role][1] < -900 else "%.1f °C" % windows[role][1])
            for role in ("F", "R"))
        twin = {"set34": "set51", "set51": "set34"}.get(key[1])
        if p["outcome"] == "extra":
            cause = "unexplained"
            note = "both primers pair perfectly; no band"
        elif twin and gel[(key[0], twin)] != gel[key]:
            cause = "truth"
            note = "%s, the same primer pair, is %s on this template" % (twin, gel[(key[0], twin)])
        elif all(windows[role][0] >= args.needed_tm for role in windows):
            cause = "rule-strict"
            note = "every primer has a window reaching %.0f °C" % args.needed_tm
        else:
            cause = "unexplained"
            note = "no window of %s reaches %.0f °C (best %.1f °C)" % (
                weakest, args.needed_tm, windows[weakest][0])
        rows.append({"sample": key[0], "assay": key[1], "outcome": p["outcome"], "call": p["call"], "cause": cause,
                     "rejected": p["rejected"], "site_scan": described,
                     "program_reason": " | ".join(reasons.get(key, [])), "note": note})
    with open(args.out, "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=["sample", "assay", "outcome", "call", "cause", "rejected",
                                                    "site_scan", "program_reason", "note"],
                                delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    counts = {}
    for row in rows:
        counts[(row["outcome"], row["cause"])] = counts.get((row["outcome"], row["cause"]), 0) + 1
    print(", ".join("%s %s: %d" % (o, c, n) for (o, c), n in sorted(counts.items())))


if __name__ == "__main__":
    main()
