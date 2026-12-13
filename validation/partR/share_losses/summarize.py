#!/usr/bin/env python3
"""Part R, rework of reads, step 1 of Change 1: the tables of ShareLosses.java, as markdown.

    python3 -I validation/partR/share_losses/summarize.py OUT LABEL [LABEL ...]

OUT holds <label>_products.tsv, <label>_reads.tsv and <label>_check.tsv for each label (ShareLosses.java); a missing
table stops the script. A label starting with A_ is part A: its products are compared with shares_2026/truth.tsv.
Written to standard output, by label:

- any difference ShareLosses found between its counts and the build's (<label>_check.tsv), first;
- the informative read pairs of every read-level product that do not hold it, by class;
- each such read pair as a VERSION or an ERROR:
  - a version: it holds another product of the assay ("other product", "other product, no probe"), or the other
    primer's site at another size ("far primer elsewhere"), or the bases of the site that makes it a loss (the far
    primer's, whether the rules reject it or the search does not propose it, or the probe's; as the read shows
    them, either strand) are shown by another lost read pair of the same product too (a recurring site);
  - an error: those bases are shown by no other lost read pair of the product (a single site: a sequencing error,
    most likely; at a low share, one read pair of a real version looks the same), or the read has no bases there
    (no room for the far primer, no probe site proposed), or it ends before the far primer;
  - "sites accepted" (both sites accepted at the product's size, yet no product) is neither, and counted apart;
- the share as the build gives it, and with the errors taken out of the informative read pairs; for part A, both
  against the true share, with the lost read pairs of each group;
- by assay, the same.
"""
import collections
import csv
import os
import re
import statistics
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
CLASSES = ["other product", "probe not accepted", "other product, no probe", "sites accepted",
           "far primer off the read", "far primer rejected", "far primer elsewhere", "read ends inside",
           "far primer not found"]
OTHER_PRODUCT = {"other product", "other product, no probe"}
READ_ENDS = {"far primer off the read", "read ends inside"}
# The site that makes the read a loss, for the recurrence: the far primer's (rejected or not proposed) or the probe's.
SITE_OF = {"far primer rejected": "far", "far primer not found": "far", "probe not accepted": "probe"}
COMPLEMENT = str.maketrans("ACGTN-", "TGCAN-")


def rows(path):
    if not os.path.isfile(path):
        sys.exit(f"missing table: {path}")
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def pct(n, d):
    return "" if d == 0 else f"{100 * n / d:.1f}"


def bases(detail):
    """The bases of the site a lost read shows, of its two strands the first in alphabetical order; None when the
    detail holds none ("no room", "no probe site proposed")."""
    m = re.search(r"\(([ACGTN]+)\)$", detail)
    if m:
        seq = m.group(1)
    elif " on " in detail:
        seq = detail.rsplit(" on ", 1)[1]
    else:
        return None
    return min(seq, seq.translate(COMPLEMENT)[::-1])


def kinds(reads):
    """Each lost read pair, by (sample, assay, size, fragment): (kind, what decided it). Kinds: version, error,
    apart."""
    def key(r):
        b = bases(r["detail"])
        return None if b is None else (r["sample"], r["assay"], r["size"], SITE_OF[r["class"]], b)

    seen = collections.Counter(key(r) for r in reads if r["class"] in SITE_OF)
    out = {}
    for r in reads:
        fragment = (r["sample"], r["assay"], r["size"], r["fragment"])
        cls = r["class"]
        if cls in OTHER_PRODUCT:
            out[fragment] = ("version", "other product")
        elif cls == "far primer elsewhere":
            out[fragment] = ("version", "far primer elsewhere")
        elif cls in READ_ENDS:
            out[fragment] = ("error", "read ends")
        elif cls in SITE_OF:
            k = key(r)
            if k is None:
                out[fragment] = ("error", "no bases")
            else:
                out[fragment] = ("version", "recurring site") if seen[k] > 1 else ("error", "single site")
        else:
            out[fragment] = ("apart", cls)
    return out


def truth_a():
    return {(r["sample"], r["assay"]): float(r["true_share"])
            for r in rows(os.path.join(HERE, "..", "shares_2026", "truth.tsv"))}


def main(out, labels):
    data = {label: (rows(os.path.join(out, f"{label}_products.tsv")), rows(os.path.join(out, f"{label}_reads.tsv")),
                    rows(os.path.join(out, f"{label}_check.tsv"))) for label in labels}
    truth = truth_a() if any(label.startswith("A_") for label in labels) else {}

    print("## Differences from the build's counts\n")
    print("Rows of `<run>_check.tsv`: where the counts worked out by ShareLosses.java differ from the build's own, a")
    print("row of `report.tsv` with read counts is not one of its products, or a product that 2 reads or more hold has")
    print("no row there with its counts. None means every count below is the build's.\n")
    print("| run | differences |")
    print("|---|---|")
    for label, (_, _, check) in data.items():
        print(f"| {label} | {len(check)} |")
    for label, (_, _, check) in data.items():
        for c in check:
            print(f"- {label} {c['sample']} {c['assay']} {c['size']}: {c['problem']}")

    print("\n## Lost read pairs by class\n")
    print("Products called from reads (any number of reads, as the build counts them; a product of one read has no")
    print("row in `report.tsv`); their supporting and informative read pairs, and the informative ones that do not")
    print("hold the product, by class (ShareLosses.java).\n")
    print("| run | products | supporting | informative | lost | " + " | ".join(CLASSES) + " |")
    print("|---|" + "---|" * (4 + len(CLASSES)))
    for label, (products, _, _) in data.items():
        sup = sum(int(p["supporting"]) for p in products)
        inf = sum(int(p["informative"]) for p in products)
        cells = [str(sum(int(p[c]) for p in products)) for c in CLASSES]
        print(f"| {label} | {len(products)} | {sup} | {inf} | {inf - sup} | " + " | ".join(cells) + " |")

    print("\n## Version or error\n")
    print("| run | lost | version | other product | far primer elsewhere | recurring site | error | single site "
          "| no bases | read ends | apart |")
    print("|---|---|---|---|---|---|---|---|---|---|---|")
    per_product = {}
    lost_by_product = {}
    for label, (products, reads, _) in data.items():
        k = kinds(reads)
        n = collections.Counter(k.values())
        kind = collections.Counter(v[0] for v in k.values())
        print(f"| {label} | {len(k)} | {kind['version']} | {n[('version', 'other product')]} "
              f"| {n[('version', 'far primer elsewhere')]} | {n[('version', 'recurring site')]} | {kind['error']} "
              f"| {n[('error', 'single site')]} | {n[('error', 'no bases')]} | {n[('error', 'read ends')]} "
              f"| {kind['apart']} |")
        for (s, a, z, _), (kd, _) in k.items():
            lost_by_product.setdefault((label, s, a, z), collections.Counter())[kd] += 1
        for p in products:
            c = lost_by_product.get((label, p["sample"], p["assay"], p["size"]), collections.Counter())
            per_product[(label, p["sample"], p["assay"], p["size"])] = c

    print("\n## The share without the errors\n")
    print("Mean over products, in points of %: the share as the build gives it (supporting over informative), and")
    print("with the errors taken out of the informative read pairs; the lost read pairs of the group, as versions and")
    print("errors. Part A: against `truth.tsv` (true share), by true share: the mean difference, and the mean absolute")
    print("difference.\n")
    print("| run | true share | products | lost | versions | errors | share now | without errors | now - truth "
          "| without errors - truth | abs now | abs without errors |")
    print("|---|---|---|---|---|---|---|---|---|---|---|---|")
    by_assay = collections.defaultdict(list)
    for label, (products, _, _) in data.items():
        if label.startswith("A_"):
            pairs = collections.Counter((p["sample"], p["assay"]) for p in products)
            twice = [k for k, v in pairs.items() if v > 1]
            if twice:
                sys.exit(f"{label}: two products of one assay in a sample, one true share for both: {twice}")
        groups = collections.defaultdict(list)
        for p in products:
            sup, inf = int(p["supporting"]), int(p["informative"])
            c = per_product[(label, p["sample"], p["assay"], p["size"])]
            if inf == 0:
                continue
            now, fixed = 100 * sup / inf, 100 * sup / (inf - c["error"])
            true = truth.get((p["sample"], p["assay"])) if label.startswith("A_") else None
            groups["all" if true is None else f"{true:g}"].append((now, fixed, true, c))
            by_assay[(label, p["assay"])].append((now, fixed, true, inf, c["error"]))
        for group in sorted(groups, key=lambda g: (g == "all", -float(g) if g != "all" else 0)):
            vals = groups[group]
            lost = sum(sum(v[3].values()) for v in vals)
            ver = sum(v[3]["version"] for v in vals)
            err = sum(v[3]["error"] for v in vals)
            now = statistics.mean(v[0] for v in vals)
            fixed = statistics.mean(v[1] for v in vals)
            head = f"| {label} | {group} | {len(vals)} | {lost} | {ver} | {err} | {now:.1f} | {fixed:.1f} |"
            if vals[0][2] is None:
                print(head + " | | | |")
            else:
                d0 = statistics.mean(v[0] - v[2] for v in vals)
                d1 = statistics.mean(v[1] - v[2] for v in vals)
                a0 = statistics.mean(abs(v[0] - v[2]) for v in vals)
                a1 = statistics.mean(abs(v[1] - v[2]) for v in vals)
                print(head + f" {d0:+.1f} | {d1:+.1f} | {a0:.1f} | {a1:.1f} |")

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
