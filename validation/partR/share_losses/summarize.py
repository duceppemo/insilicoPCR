#!/usr/bin/env python3
"""Part R, rework of reads, step 1 of Change 1: the tables of ShareLosses.java, as markdown.

    python3 -I validation/partR/share_losses/summarize.py OUT LABEL [LABEL ...]

OUT holds <label>_products.tsv and <label>_reads.tsv for each label (ShareLosses.java). A label starting with A_ is
part A: its products are compared with shares_2026/truth.tsv. Written to standard output, by label:

- the informative read pairs of every read-level product that do not hold it, by class;
- each such read pair as a VERSION or an ERROR. A version: it holds another product of the assay, or the other
  primer's site at another size (accepted or not), or the site's bases that make it a loss (the far primer's or the
  probe's, as the read shows them, either strand) are shown by another lost read pair of the same product too. An error: those bases are shown by no other read pair (a
  sequencing error, most likely; at a low share, one read pair of a real version looks the same), or the read
  ends before the far primer;
- the share as the build gives it, and with the errors taken out of the informative read pairs; for part A, both
  against the true share;
- by assay, the same.
"""
import collections
import csv
import os
import re
import statistics
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
CLASSES = ["other product", "probe not accepted", "other product, no probe", "far primer rejected",
           "far primer off the read", "far primer elsewhere", "read ends inside", "far primer not found",
           "sites accepted"]
ALWAYS_VERSION = {"other product", "other product, no probe", "far primer elsewhere"}
READ_ENDS = {"far primer off the read", "read ends inside"}
COMPLEMENT = str.maketrans("ACGTN-", "TGCAN-")


def rows(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def pct(n, d):
    return "" if d == 0 else f"{100 * n / d:.1f}"


def bases(detail):
    """The bases of the site a lost read shows: the last word of the detail (ShareLosses.Candidate.describe), or
    the bases in brackets of an ungapped match; of its two strands, the first in alphabetical order."""
    m = re.search(r"\(([ACGTN]+)\)$", detail)
    seq = m.group(1) if m else detail.rsplit(" ", 1)[-1]
    return min(seq, seq.translate(COMPLEMENT)[::-1])


def kinds(reads):
    """Each lost read pair (label, sample, assay, size, fragment) as 'version' or 'error'."""
    seen = collections.Counter((r["sample"], r["assay"], r["size"], r["class"], bases(r["detail"]))
                               for r in reads if r["class"] not in ALWAYS_VERSION | READ_ENDS)
    out = {}
    for r in reads:
        key = (r["sample"], r["assay"], r["size"], r["fragment"])
        if r["class"] in ALWAYS_VERSION:
            out[key] = ("version", r["class"])
        elif r["class"] in READ_ENDS:
            out[key] = ("error", r["class"])
        else:
            n = seen[(r["sample"], r["assay"], r["size"], r["class"], bases(r["detail"]))]
            out[key] = ("version" if n > 1 else "error", r["class"])
    return out


def truth_a():
    return {(r["sample"], r["assay"]): float(r["true_share"])
            for r in rows(os.path.join(HERE, "..", "shares_2026", "truth.tsv"))}


def main(out, labels):
    data = {label: (rows(os.path.join(out, f"{label}_products.tsv")), rows(os.path.join(out, f"{label}_reads.tsv")))
            for label in labels}
    truth = truth_a() if any(label.startswith("A_") for label in labels) else {}

    print("## Lost read pairs by class\n")
    print("Products called from reads; their supporting and informative read pairs, and the informative ones that")
    print("do not hold the product, by class (ShareLosses.java).\n")
    print("| run | products | supporting | informative | lost | " + " | ".join(CLASSES) + " |")
    print("|---|" + "---|" * (4 + len(CLASSES)))
    for label, (products, _) in data.items():
        sup = sum(int(p["supporting"]) for p in products)
        inf = sum(int(p["informative"]) for p in products)
        cells = [str(sum(int(p[c]) for p in products)) for c in CLASSES]
        print(f"| {label} | {len(products)} | {sup} | {inf} | {inf - sup} | " + " | ".join(cells) + " |")

    print("\n## Version or error\n")
    print("| run | lost | version | of which other product | error | of which single site bases | of which read ends |")
    print("|---|---|---|---|---|---|---|")
    per_product = {}
    for label, (products, reads) in data.items():
        k = kinds(reads)
        version = [c for kind, c in k.values() if kind == "version"]
        error = [c for kind, c in k.values() if kind == "error"]
        print(f"| {label} | {len(k)} | {len(version)} | {sum(c in ALWAYS_VERSION for c in version)} | {len(error)} "
              f"| {sum(c not in READ_ENDS for c in error)} | {sum(c in READ_ENDS for c in error)} |")
        errors = collections.Counter((s, a, z) for (s, a, z, _), (kind, _) in k.items() if kind == "error")
        for p in products:
            per_product[(label, p["sample"], p["assay"], p["size"])] = errors[(p["sample"], p["assay"], p["size"])]

    print("\n## The share without the errors\n")
    print("Mean over products, in points of %: the share as the build gives it (supporting over informative), and")
    print("with the errors taken out of the informative read pairs. Part A: against `truth.tsv` (true share), the")
    print("mean difference and the mean absolute difference, by true share.\n")
    print("| run | true share | products | share now | without errors | now - truth | without errors - truth "
          "| abs now | abs without errors |")
    print("|---|---|---|---|---|---|---|---|---|")
    by_assay = collections.defaultdict(list)
    for label, (products, _) in data.items():
        groups = collections.defaultdict(list)
        for p in products:
            sup, inf = int(p["supporting"]), int(p["informative"])
            err = per_product[(label, p["sample"], p["assay"], p["size"])]
            if inf == 0:
                continue
            now, fixed = 100 * sup / inf, 100 * sup / (inf - err)
            true = truth.get((p["sample"], p["assay"])) if label.startswith("A_") else None
            groups["all" if true is None else f"{true:g}"].append((now, fixed, true))
            by_assay[(label, p["assay"])].append((now, fixed, true, inf, err))
        for group in sorted(groups, key=lambda g: (g == "all", -float(g) if g != "all" else 0)):
            vals = groups[group]
            now = statistics.mean(v[0] for v in vals)
            fixed = statistics.mean(v[1] for v in vals)
            if vals[0][2] is None:
                print(f"| {label} | {group} | {len(vals)} | {now:.1f} | {fixed:.1f} | | | | |")
            else:
                d0 = statistics.mean(v[0] - v[2] for v in vals)
                d1 = statistics.mean(v[1] - v[2] for v in vals)
                a0 = statistics.mean(abs(v[0] - v[2]) for v in vals)
                a1 = statistics.mean(abs(v[1] - v[2]) for v in vals)
                print(f"| {label} | {group} | {len(vals)} | {now:.1f} | {fixed:.1f} | {d0:+.1f} | {d1:+.1f} "
                      f"| {a0:.1f} | {a1:.1f} |")

    print("\n## By assay\n")
    print("| run | assay | products | informative | errors | share now | without errors |")
    print("|---|---|---|---|---|---|---|")
    for (label, assay), vals in sorted(by_assay.items()):
        inf = sum(v[3] for v in vals)
        err = sum(v[4] for v in vals)
        print(f"| {label} | {assay} | {len(vals)} | {inf} | {err} ({pct(err, inf)}%) "
              f"| {statistics.mean(v[0] for v in vals):.1f} | {statistics.mean(v[1] for v in vals):.1f} |")


if __name__ == "__main__":
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2:])
