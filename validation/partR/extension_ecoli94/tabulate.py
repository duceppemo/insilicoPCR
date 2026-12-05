#!/usr/bin/env python3
"""Part R, extension modes on the 77 E. coli read sets of 2 x 94 bases: each mode against the bench table,
and each product called from the reads against the product of the same pair in the assembly's run.

    python3 -I validation/partR/extension_ecoli94/tabulate.py --out <folder> \
        unreported=<results.json> target=<results.json> off=<results.json>

`unreported` (the default) is the committed record's run of all 196 read sets; only the 77 are read from it.
Writes extension_pairs.tsv and extension.md.
"""
import collections
import csv
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
LEVEL2 = os.path.join(HERE, "..", "..", "level2", "ecoli_beghain2018", "truth.tsv")
ASSEMBLY = os.path.join(HERE, "..", "..", "results", "2026-12-02_v3.0.0_ecoli_beghain2018", "pairs_assemblies_primary.tsv")


def read_tsv(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def main():
    out = sys.argv[sys.argv.index("--out") + 1]
    modes = [a.split("=", 1) for a in sys.argv[1:] if "=" in a]
    part = {row["run"]: row["part"] for row in read_tsv(os.path.join(HERE, "runs.tsv"))}
    truth = [row for row in read_tsv(LEVEL2) if row["sample"] in part]
    assembly = {(row["sample"], row["assay"]): row for row in read_tsv(ASSEMBLY)}

    rows = []
    for mode, path in modes:
        with open(path, encoding="utf-8") as handle:
            results = json.load(handle)
        calls = {(c["Sample"], c["Assay"]): c for c in results["calls"]}
        products = collections.defaultdict(list)
        for product in results["products"]:
            products[(product["Sample"], product["Assay"])].append(product)
        diagnostics = {(d["Sample"], d["Assay"]): d for d in results.get("fastq_diagnostics") or []}
        for row in truth:
            key = (row["sample"], row["assay"])
            call = calls[key]
            own = [p for p in products[key] if p["Pairing"] == "designed"]
            in_silico = {True: "positive", False: "negative", None: "no-answer"}[call["Positive"]]
            lab = row["lab_call"]
            if in_silico == "no-answer":
                outcome = "no-answer"
            elif lab == "positive":
                outcome = "agree-positive" if in_silico == "positive" else "missed"
            else:
                outcome = "agree-negative" if in_silico == "negative" else "extra"
            sizes = ",".join(str(s) for s in call.get("Sizes") or [])
            asm = assembly[key]
            rows.append({"mode": mode, "sample": row["sample"], "strain": row["strain"], "part": part[row["sample"]],
                         "assay": row["assay"], "lab_call": lab, "call": call["Call"], "group": call["Group"],
                         "in_silico": in_silico, "outcome": outcome, "sizes": sizes,
                         "source": ",".join(sorted(set(p["Source"] for p in own))),
                         "assembly_call": asm["call"], "assembly_sizes": asm["sizes"],
                         "same_size_as_assembly": "" if in_silico != "positive" else
                         ("yes" if sizes == asm["sizes"] else "no"),
                         "status": diagnostics.get(key, {}).get("Status", ""), "note": call.get("Note") or ""})
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "extension_pairs.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(rows[0]), delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)

    text = ["# Part R: the extension modes on the 77 E. coli read sets of 2 x 94 bases", "",
            "%d pairs of a strain and a reaction with a bench result." % len(truth), ""]
    for title, keep in (("All 77 read sets", lambda r: True), ("Part `settle`", lambda r: r["part"] == "settle"),
                        ("Part `judge`", lambda r: r["part"] == "judge")):
        text += ["## " + title, "",
                 "| Mode | Bench +: called | missed | no answer | Bench -: negative | extra | no answer |",
                 "|---|---|---|---|---|---|---|"]
        for mode, _ in modes:
            mine = [r for r in rows if r["mode"] == mode and keep(r)]
            n = lambda lab, outcome: sum(1 for r in mine if r["lab_call"] == lab and r["outcome"] == outcome)
            text.append("| %s | %d | %d | %d | %d | %d | %d |" % (
                mode, n("positive", "agree-positive"), n("positive", "missed"), n("positive", "no-answer"),
                n("negative", "agree-negative"), n("negative", "extra"), n("negative", "no-answer")))
        text.append("")
    text += ["## Where the products of the positive calls come from", "",
             "| Mode | Source | Positive calls | Same size as in the assembly | Sizes |", "|---|---|---|---|---|"]
    for mode, _ in modes:
        mine = [r for r in rows if r["mode"] == mode and r["in_silico"] == "positive"]
        for source in sorted(set(r["source"] for r in mine)):
            sub = [r for r in mine if r["source"] == source]
            sizes = collections.Counter((r["assay"], r["sizes"]) for r in sub)
            text.append("| %s | %s | %d | %d | %s |" % (
                mode, source, len(sub), sum(1 for r in sub if r["same_size_as_assembly"] == "yes"),
                "; ".join("%s %s bp x%d" % (a, s, c) for (a, s), c in sorted(sizes.items()))))
    text += ["", "## Calls by mode, for the pairs on which the modes differ", "",
             "| Strain | Reaction | Bench | " + " | ".join(m for m, _ in modes) + " | Assembly |",
             "|---|---|---|" + "---|" * (len(modes) + 1)]
    by_pair = collections.defaultdict(dict)
    for r in rows:
        by_pair[(r["strain"], r["assay"], r["lab_call"], r["assembly_call"] + " " + r["assembly_sizes"])][r["mode"]] = \
            (r["call"] + " " + r["sizes"]).strip()
    for (strain, assay, lab, asm), calls in sorted(by_pair.items()):
        if len(set(calls.values())) > 1:
            text.append("| %s | %s | %s | %s | %s |" % (strain, assay, "+" if lab == "positive" else "-",
                                                    " | ".join(calls.get(m, "") for m, _ in modes), asm.strip()))
    text.append("")
    with open(os.path.join(out, "extension.md"), "w", encoding="utf-8") as handle:
        handle.write("\n".join(text) + "\n")
    print("\n".join(text))


if __name__ == "__main__":
    main()
