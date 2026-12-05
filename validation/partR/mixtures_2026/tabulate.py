#!/usr/bin/env python3
"""Part R, read mixtures: sets what the program says of each (sample, assay) against what the sample holds.

    python3 -I validation/partR/mixtures_2026/tabulate.py --results <out>/results.json --set E|B --out <folder>

Writes mixtures_<set>.tsv (one row for each sample and assay of truth.tsv) and mixtures_<set>.md (the tables).
Nothing is scored as right or wrong at a share: the protocol does not fix what the answer to 5% should be.
"""
import argparse
import csv
import json
import os
import statistics

HERE = os.path.dirname(os.path.abspath(__file__))
ORDER = ["100", "50", "30", "20", "10", "5", "2", "1", "0"]      # true share of the product, %


def read_tsv(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def answer(call):
    """The program's answer in four words."""
    if call["Positive"] is True:
        return "reported"
    if call["Group"] == "withheld":
        return "withheld:" + call["Call"]
    if call["Positive"] is False:
        return "negative"
    return "no-answer:" + call["Call"]


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--results", required=True)
    parser.add_argument("--set", required=True, choices=["E", "B"])
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    with open(args.results, encoding="utf-8") as handle:
        results = json.load(handle)
    calls = {(c["Sample"], c["Assay"]): c for c in results["calls"]}
    products, diagnostics = {}, {}
    for product in results["products"]:
        products.setdefault((product["Sample"], product["Assay"]), []).append(product)
    for row in results.get("fastq_diagnostics") or []:
        diagnostics[(row["Sample"], row["Assay"])] = row

    rows = []
    for truth in read_tsv(os.path.join(HERE, "truth.tsv")):
        if truth["set"] != args.set:
            continue
        key = (truth["sample"], truth["assay"])
        call = calls[key]
        own = [p for p in products.get(key, []) if p["Pairing"] == "designed"]
        best = max(own, key=lambda p: (p["ReadsSupporting"] or 0)) if own else None
        diagnostic = diagnostics.get(key, {})
        supporting = best["ReadsSupporting"] if best else None
        informative = best["ReadsInformative"] if best else None
        rows.append(dict(truth, call=call["Call"], group=call["Group"],
                         positive={True: "true", False: "false", None: "null"}[call["Positive"]],
                         answer=answer(call), sizes=",".join(str(s) for s in call.get("Sizes") or []),
                         source=best["Source"] if best else "",
                         reads_supporting="" if supporting is None else supporting,
                         reads_informative="" if informative is None else informative,
                         estimated_share=("%.1f" % (100.0 * supporting / informative)) if informative else "",
                         minority="" if best is None else str(best["Minority"]).lower(),
                         status=diagnostic.get("Status", ""),
                         reads_with_forward=diagnostic.get("ReadsWithForward", ""),
                         reads_with_reverse=diagnostic.get("ReadsWithReverse", ""),
                         read_detail=diagnostic.get("ReadDetail", ""), note=call.get("Note") or ""))
    os.makedirs(args.out, exist_ok=True)
    with open(os.path.join(args.out, "mixtures_%s.tsv" % args.set), "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(rows[0]), delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)

    out = ["# Part R, set %s: insilicoPCR %s on the mixtures" % (args.set, results["run"]["version"]), ""]

    def share_of(row):
        return row["true_share"]

    def both_primers(row):
        return str(row["reads_with_forward"]) not in ("", "0") and str(row["reads_with_reverse"]) not in ("", "0")

    def cell(row):
        text = row["answer"]
        if text == "negative" and row["present"] == "yes":
            text += " (F %s, R %s reads)" % (row["reads_with_forward"] or 0, row["reads_with_reverse"] or 0)
        if row["reads_informative"] != "":
            text += " %s/%s" % (row["reads_supporting"], row["reads_informative"])
        elif row["source"]:
            text += " (" + row["source"] + ")"
        return text

    for role in ("minor-only", "major-only"):
        mine = [r for r in rows if r["role"] == role]
        kinds = sorted(set(r["kind"] for r in mine))
        shares = [s for s in ORDER if any(share_of(r) == s for r in mine)] if role == "minor-only" else \
            [s for s in ["100", "99", "98", "95", "90", "80", "70", "50", "0"] if any(share_of(r) == s for r in mine)]
        for kind in kinds:
            sub = [r for r in mine if r["kind"] == kind]
            out += ["## %s, the other strain is `%s`" % (role, kind), "",
                    "Units (a pair and an assay) by the program's answer, at each true share of the product.", "",
                    "| True share, % | Units | Reported | Withheld | Negative, both primers in the reads | Negative, a primer in no read | No answer | Estimated share, % of informative reads: median (range), n |",
                    "|---|---|---|---|---|---|---|---|"]
            for share in shares:
                at = [r for r in sub if share_of(r) == share]
                if not at:
                    continue
                count = lambda start: sum(1 for r in at if r["answer"].startswith(start))
                estimates = [float(r["estimated_share"]) for r in at if r["estimated_share"] != ""]
                text = "-" if not estimates else "%.0f (%.0f to %.0f), %d" % (
                    statistics.median(estimates), min(estimates), max(estimates), len(estimates))
                seen = sum(1 for r in at if r["answer"] == "negative" and both_primers(r))
                out.append("| %s | %d | %d | %d | %d | %d | %d | %s |" % (
                    share, len(at), count("reported"), count("withheld"), seen, count("negative") - seen,
                    count("no-answer"), text))
            out += ["", "Each unit (`answer supporting/informative reads`; the part of the pair in brackets):", "",
                    "| Pair | Assay | " + " | ".join(shares) + " |", "|---|---|" + "---|" * len(shares)]
            for pair, assay in sorted(set((r["pair"], r["assay"]) for r in sub)):
                unit = {share_of(r): r for r in sub if r["pair"] == pair and r["assay"] == assay}
                part = next(iter(unit.values()))["part"]
                out.append("| %s (%s) | %s | %s |" % (pair, part, assay,
                                                    " | ".join(cell(unit[s]) if s in unit else "" for s in shares)))
            out.append("")

    for role, title in (("both", "Assays that both strains have"), ("neither", "Assays that neither strain has")):
        mine = [r for r in rows if r["role"] == role]
        if not mine:
            continue
        out += ["## " + title, "", "| Answer | Samples and assays |", "|---|---|"]
        for value in sorted(set(r["answer"] for r in mine)):
            out.append("| %s | %d |" % (value, sum(1 for r in mine if r["answer"] == value)))
        out.append("")

    reported = [r for r in rows if r["answer"] == "reported"]
    out += ["## Sizes of the reported products", "", "| Assay | Sizes | Samples |", "|---|---|---|"]
    for assay, sizes in sorted(set((r["assay"], r["sizes"]) for r in reported)):
        out.append("| %s | %s | %d |" % (assay, sizes, sum(1 for r in reported if (r["assay"], r["sizes"]) == (assay, sizes))))
    out.append("")

    false = [r for r in rows if r["present"] == "no" and (r["answer"] != "negative" or r["sizes"])]
    out += ["## Samples that do not hold the product: anything but a plain negative", ""]
    if false:
        out += ["| Sample | Assay | Call | Sizes | Note |", "|---|---|---|---|---|"]
        out += ["| %s | %s | %s | %s | %s |" % (r["sample"], r["assay"], r["call"], r["sizes"], r["note"]) for r in false]
    else:
        out.append("None: every one of the %d is called negative, with no product." % sum(1 for r in rows if r["present"] == "no"))
    out.append("")
    with open(os.path.join(args.out, "mixtures_%s.md" % args.set), "w", encoding="utf-8") as handle:
        handle.write("\n".join(out) + "\n")
    print("\n".join(out))


if __name__ == "__main__":
    main()
