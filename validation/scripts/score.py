#!/usr/bin/env python3
"""Scores a run of insilicoPCR against a truth table, by the rules of validation/PROTOCOL.md.

    python3 -I validation/scripts/score.py --truth truth.tsv --results out/results.json --out record/
                                           [--label primary] [--primers-only]

The truth table is tab-separated with a header, and needs the columns `sample`, `assay` and `lab_call`
(`positive`, `negative` or `not-scored`); `lab_class` and `kind` are carried along when present.

Writes into the record folder:
  pairs[_label].tsv    one row for each pair of the truth table, with both calls and the sites' Tm
  tables[_label].md    the tables of the protocol
"""
import argparse
import csv
import json
import math
import os


def wilson(successes, total):
    """The 95% Wilson interval of a proportion, as text; '-' when there is nothing to count."""
    if total == 0:
        return "-"
    z = 1.959963984540054
    p = successes / total
    centre = (p + z * z / (2 * total)) / (1 + z * z / total)
    half = z * math.sqrt(p * (1 - p) / total + z * z / (4 * total * total)) / (1 + z * z / total)
    return "%.1f%% (%.1f to %.1f)" % (100 * p, 100 * max(0.0, centre - half), 100 * min(1.0, centre + half))


def ratio(successes, total):
    return "%d of %d, %s" % (successes, total, wilson(successes, total))


def read_truth(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def number(value):
    return "" if value is None else ("%.1f" % value)


def score(truth, results, primers_only):
    calls = {}
    for c in results["calls"]:
        if (c["Sample"], c["Assay"]) in calls:
            raise SystemExit("two calls for %s %s in the results" % (c["Sample"], c["Assay"]))
        calls[(c["Sample"], c["Assay"])] = c
    products = {}
    for product in results["products"]:
        products.setdefault((product["Sample"], product["Assay"]), []).append(product)
    rejected = {}
    for row in results["no_product"]:
        rejected.setdefault((row["Sample"], row["Assay"]), []).append(row)

    pairs = []
    seen = set()
    for row in truth:
        key = (row["sample"], row["assay"])
        if key in seen:
            raise SystemExit("two rows for %s %s in the truth table" % key)
        seen.add(key)
        if row["lab_call"] not in ("positive", "negative", "not-scored"):
            raise SystemExit("lab_call must be positive, negative or not-scored: " + row["lab_call"])
        call = calls.get(key)
        if call is None:
            raise SystemExit("no call for %s %s: was the sample or the assay left out of the run?" % key)
        own = [p for p in products.get(key, []) if p["Pairing"] == "designed"]
        if primers_only:
            in_silico = "positive" if own else ("negative" if call["Group"] in ("negative", "other-size") else "no-answer")
        elif call["Positive"] is True:
            in_silico = "positive"
        elif call["Positive"] is False:
            in_silico = "negative"
        else:
            in_silico = "no-answer"

        lab = row["lab_call"]
        if lab == "not-scored":
            outcome = "not-scored"
        elif in_silico == "no-answer":
            outcome = "no-answer"
        elif lab == "positive":
            outcome = "agree-positive" if in_silico == "positive" else "missed"
        elif lab == "negative":
            outcome = "agree-negative" if in_silico == "negative" else "extra"
        else:
            raise SystemExit("lab_call must be positive, negative or not-scored: " + lab)

        # The sites: from the product when there is one, and from no_product.tsv for an oligo without a site.
        tm = {"F": None, "R": None, "P": None}
        needed = None
        why = []
        if own:
            best = max(own, key=lambda p: min(v for v in (p["ForwardTm"], p["ReverseTm"]) if v is not None))
            tm["F"], tm["R"], tm["P"] = best["ForwardTm"], best["ReverseTm"], best.get("ProbeTm")
        for no in rejected.get(key, []):
            if not no["Oligo"]:                # a reason given for the assay as a whole, not for one oligo
                why.append("assay:other")
                continue
            role = no["Oligo"].rsplit("-", 1)[-1]
            needed = no["NeededTm"] if no["NeededTm"] is not None else needed
            if no["BestSiteTm"] is not None:
                tm[role] = no["BestSiteTm"]
                why.append(role + ":tm")
            elif "3' rule" in (no["Reason"] or ""):
                why.append(role + ":3prime")
            else:
                why.append(role + ":other")
        roles = ("F", "R") if primers_only else ("F", "R", "P")
        known = [tm[r] for r in roles if tm[r] is not None]
        pairs.append({
            "sample": row["sample"], "assay": row["assay"], "kind": row.get("kind", ""),
            "lab_class": row.get("lab_class", ""), "lab_call": lab,
            "call": call["Call"], "group": call["Group"], "in_silico": in_silico, "outcome": outcome,
            "sizes": ",".join(str(s) for s in (call.get("Sizes") or [])),
            "rejected": " ".join(sorted(why)),
            "forward_tm": number(tm["F"]), "reverse_tm": number(tm["R"]), "probe_tm": number(tm["P"]),
            "needed_tm": number(needed),
            "weakest_tm": number(min(known)) if known else "",
        })
    return pairs


def two_by_two(pairs):
    count = lambda outcome: sum(1 for p in pairs if p["outcome"] == outcome)
    lab_pos_no = sum(1 for p in pairs if p["outcome"] == "no-answer" and p["lab_call"] == "positive")
    lab_neg_no = sum(1 for p in pairs if p["outcome"] == "no-answer" and p["lab_call"] == "negative")
    lines = ["| | in silico positive | in silico negative | no answer |", "|---|---|---|---|",
             "| laboratory positive | %d | **%d** missed | %d |" % (count("agree-positive"), count("missed"), lab_pos_no),
             "| laboratory negative | **%d** extra | %d | %d |" % (count("extra"), count("agree-negative"), lab_neg_no),
             "",
             "- Inclusivity agreement: " + ratio(count("agree-positive"), count("agree-positive") + count("missed")),
             "- Exclusivity agreement: " + ratio(count("agree-negative"), count("agree-negative") + count("extra")),
             ""]
    return lines


def tables(pairs, title):
    out = ["# " + title, ""]
    scored = [p for p in pairs if p["outcome"] != "not-scored"]
    kinds = sorted(set(p["kind"] for p in pairs))
    out += ["## Every scored pair", ""] + two_by_two(scored)
    if len(kinds) > 1:
        for kind in kinds:
            out += ["## Kind: " + kind, ""] + two_by_two([p for p in scored if p["kind"] == kind])

    out += ["## By assay", "", "| Assay | Laboratory positive: agree / missed | Laboratory negative: agree / extra | No answer | Not scored |",
            "|---|---|---|---|---|"]
    for assay in sorted(set(p["assay"] for p in pairs)):
        mine = [p for p in pairs if p["assay"] == assay]
        n = lambda outcome: sum(1 for p in mine if p["outcome"] == outcome)
        out.append("| %s | %d / %d | %d / %d | %d | %d |" % (assay, n("agree-positive"), n("missed"), n("agree-negative"),
                                                           n("extra"), n("no-answer"), n("not-scored")))
    out.append("")

    classes = sorted(set(p["lab_class"] for p in pairs if p["lab_class"]))
    if classes:
        out += ["## By laboratory class", "", "| Laboratory class | in silico positive | in silico negative | no answer |",
                "|---|---|---|---|"]
        for lab_class in classes:
            mine = [p for p in pairs if p["lab_class"] == lab_class]
            n = lambda value: sum(1 for p in mine if p["in_silico"] == value)
            out.append("| %s | %d | %d | %d |" % (lab_class, n("positive"), n("negative"), n("no-answer")))
        out.append("")
        if "impaired" in classes:
            for as_call, label in (("negative", "failed"), ("positive", "working")):
                moved = [dict(p) for p in pairs]
                for p in moved:
                    if p["lab_class"] == "impaired" and p["in_silico"] == "no-answer":
                        p["lab_call"] = as_call
                        p["outcome"] = "no-answer"
                    elif p["lab_class"] == "impaired":
                        p["lab_call"] = as_call
                        p["outcome"] = {("positive", "positive"): "agree-positive", ("positive", "negative"): "missed",
                                        ("negative", "negative"): "agree-negative", ("negative", "positive"): "extra"}[
                            (as_call, p["in_silico"])]
                out += ["### With `impaired` taken as " + label, ""] + two_by_two([p for p in moved if p["outcome"] != "not-scored"])

    out += ["## Why the program gave no product or no detection", "",
            "What it rejected, for the pairs it called negative (`F`, `R`, `P`: forward primer, reverse primer, probe; "
            "`tm`: no site reaches the temperature needed; `3prime`: the best site fails the 3' rule).", "",
            "| Rejected | Laboratory positive (missed) | Laboratory negative (agree) | Not scored |", "|---|---|---|---|"]
    negatives = [p for p in pairs if p["in_silico"] == "negative"]
    for why in sorted(set(p["rejected"] for p in negatives)):
        mine = [p for p in negatives if p["rejected"] == why]
        n = lambda call: sum(1 for p in mine if p["lab_call"] == call)
        out.append("| %s | %d | %d | %d |" % (why or "(none listed)", n("positive"), n("negative"), n("not-scored")))
    out.append("")

    out += ["## The weakest site against the laboratory result", "",
            "The lowest Tm among the pair's oligo sites that the program reports, less the temperature a site needs "
            "(annealing temperature less the margin). A site rejected by the 3' rule has no Tm in the reports and is "
            "not in this table's figure: such pairs are counted in the last row.", ""]
    have_class = bool(classes)
    columns = classes if have_class else ["positive", "negative", "not-scored"]
    field = "lab_class" if have_class else "lab_call"
    out += ["| Weakest Tm less needed Tm | " + " | ".join(columns) + " |", "|---|" + "---|" * len(columns)]
    bins = [(None, -10), (-10, -5), (-5, -2), (-2, 0), (0, 2), (2, 5), (5, 10), (10, None)]

    def margin(p):
        if p["weakest_tm"] == "" or p["needed_tm"] == "" or "3prime" in p["rejected"]:
            return None
        return float(p["weakest_tm"]) - float(p["needed_tm"])

    for low, high in bins:
        label = ("below %d" % high) if low is None else (("%d or more" % low) if high is None else "%d to %d" % (low, high))
        cells = []
        for column in columns:
            cells.append(sum(1 for p in pairs if p[field] == column and margin(p) is not None
                             and (low is None or margin(p) >= low) and (high is None or margin(p) < high)))
        out.append("| %s | %s |" % (label, " | ".join(str(c) for c in cells)))
    out.append("| rejected by the 3' rule | %s |" % " | ".join(
        str(sum(1 for p in pairs if p[field] == column and "3prime" in p["rejected"])) for column in columns))
    out.append("| Tm not reported | %s |" % " | ".join(
        str(sum(1 for p in pairs if p[field] == column and margin(p) is None and "3prime" not in p["rejected"]))
        for column in columns))
    out.append("")
    return out


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--truth", required=True)
    parser.add_argument("--results", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--label", default="")
    parser.add_argument("--needed-tm", type=float, default=None,
                        help="the Tm a site needs (annealing temperature less the margin), for pairs whose "
                             "reports do not give it: those with a product")
    parser.add_argument("--primers-only", action="store_true",
                        help="a pair is positive when it has a product of its primer pair, whatever its probe says")
    args = parser.parse_args()

    with open(args.results, encoding="utf-8") as handle:
        results = json.load(handle)
    # /2 (3.2) adds ReadsCountedOn to each row; nothing scored here reads it.
    if results["schema"] not in ("insilicoPCR/results/1", "insilicoPCR/results/2"):
        raise SystemExit("unknown schema: " + results["schema"])
    truth = read_truth(args.truth)
    if not truth:
        raise SystemExit("the truth table has no row: " + args.truth)
    pairs = score(truth, results, args.primers_only)
    if args.needed_tm is not None:
        for p in pairs:
            if p["needed_tm"] == "":
                p["needed_tm"] = number(args.needed_tm)

    os.makedirs(args.out, exist_ok=True)
    suffix = ("_" + args.label) if args.label else ""
    fields = list(pairs[0])
    with open(os.path.join(args.out, "pairs%s.tsv" % suffix), "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fields, delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(pairs)
    title = "insilicoPCR %s%s" % (results["run"]["version"], (", " + args.label) if args.label else "")
    with open(os.path.join(args.out, "tables%s.md" % suffix), "w", encoding="utf-8") as handle:
        handle.write("\n".join(tables(pairs, title)) + "\n")
    print("\n".join(tables(pairs, title)))


if __name__ == "__main__":
    main()
