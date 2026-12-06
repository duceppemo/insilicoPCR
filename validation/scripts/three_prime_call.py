#!/usr/bin/env python3
"""The figures of the `three-prime` call, as PROTOCOL.md's two additions of 2026-12-05 ask for them.

    python3 -I validation/scripts/three_prime_call.py --truth truth.tsv --results out/results.json \\
                                                      --primers primers.fasta --out record/ [--label primary]

For a run of a build that has the call (3.1.0 or later), with the flag line on (`--3p-flag-penalty` above
`--3p-penalty`: the script stops otherwise), on a data set whose truth table has the columns `sample`, `assay` and
`lab_call` (`positive` or `negative`). Every pair of the truth table must have a call. `--primers` is the primer file
of the run: assays that share a primer sequence are put in one group. A primer's role is read as the program reads
it: the letter after the last dash, alone or before an underscore (`a-F`, `a-F_2`).

The kinds of pair:
  three-prime         called `three-prime`; its 3' penalty is the highest `ThreePrimePenalty` of the products that
                      make that call (of both primers, detected by the probe when the assay has one, not minority).
  refused-above-line  called `none`, every forward and reverse primer of the pair with a row in `no_product.tsv`
                      refused by the 3' rule alone (its site reaching the Tm needed), and at least one of them above
                      the flag line; its 3' penalty is the highest of those above the line. A primer's row counts when
                      its reason says the 3' rule alone refuses its best site above the line ("... and the flag line N
                      (--3p-flag-penalty) ...; it melts at X °C, so the 3' rule alone refuses it"), or that its only
                      accepted sites are flagged ones ("its only accepted sites fail the 3' rule, kept by the flag
                      line ..." or "its only sites fail the 3' rule, kept by the flag line ...": they reach the Tm, the
                      3' rule alone refuses them). A pair with a row of the probe, or of the assay as a whole, is not of
                      this kind. Not counted either: a site whose 3' end runs past the end of the sequence ("not flagged:
                      its 3' end runs past the end"), and an assay that declares 3p=strict (neither is above the line).

Writes into the record folder:
  three_prime[_label].md          the tables
  three_prime_pairs[_label].tsv   one row for each pair: its call, its group of assays, its 3' penalty, its kind
"""
import argparse
import csv
import gzip
import json
import math
import os
import re

# A reason of no_product.tsv that says the 3' rule alone refuses the site (its Tm reached), and that the site is
# above the flag line: NoProduct.flagLine and NoProduct.threePrimeAlone, 3.1.0.
ALONE = "so the 3' rule alone refuses it"
ONLY_FLAGGED = re.compile(r"its only (accepted )?sites fail the 3' rule, kept by the flag line \d+ \(--3p-flag-penalty\)")
FLAG_SETTING = "3' flag line (--3p-flag-penalty)"
ROLE = re.compile(r"^(.+)-([FRP])(_[^-]*)?$")


def role_of(oligo):
    """(assay, role letter) as PrimerId reads an ID, or (the ID, None) when it does not follow the convention."""
    match = ROLE.match(oligo or "")
    return (match.group(1), match.group(2)) if match else (oligo, None)
ABOVE_LINE = re.compile(r"with a 3' penalty of (\d+), more than \d+ \(--3p-penalty\) and the flag line \d+ "
                        r"\(--3p-flag-penalty\)")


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


def primer_groups(path):
    """Assay -> group name: assays joined, directly or through others, by a primer of the same sequence."""
    sequences = {}
    name = None
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.strip()
            if line.startswith(">"):
                name = line[1:].split()[0]
            elif line and name is not None:
                sequences[name] = sequences.get(name, "") + line.upper()
    parent = {}

    def find(x):
        parent.setdefault(x, x)
        while parent[x] != x:
            parent[x] = parent[parent[x]]
            x = parent[x]
        return x

    by_sequence = {}
    for oligo, sequence in sequences.items():
        assay, role = role_of(oligo)
        find(assay)
        if role in ("F", "R"):
            by_sequence.setdefault(sequence, []).append(assay)
    for assays in by_sequence.values():
        for other in assays[1:]:
            parent[find(other)] = find(assays[0])
    members = {}
    for assay in parent:
        members.setdefault(find(assay), []).append(assay)
    return {assay: "+".join(sorted(group)) for group in members.values() for assay in group}


def classify(truth, results, groups):
    calls = {(c["Sample"], c["Assay"]): c for c in results["calls"]}
    products = {}
    for product in results["products"]:
        products.setdefault((product["Sample"], product["Assay"]), []).append(product)
    rejected = {}
    for row in results["no_product"]:
        rejected.setdefault((row["Sample"], row["Assay"]), []).append(row)
    pairs = []
    for row in truth:
        key = (row["sample"], row["assay"])
        if row["lab_call"] not in ("positive", "negative"):
            raise SystemExit("lab_call must be positive or negative: %s %s" % key)
        call = calls.get(key)
        if call is None:
            raise SystemExit("no call for %s %s" % key)
        penalty = ""
        kind = ""
        if call["Call"] == "three-prime":
            flagged = [p["ThreePrimePenalty"] for p in products.get(key, [])
                       if p.get("ThreePrimePenalty") is not None and p["Pairing"] == "designed"
                       and p.get("ProbeDetected") is not False and not p.get("Minority")]
            if not flagged:
                raise SystemExit("%s %s is called three-prime and has no flagged product of its pair" % key)
            penalty = max(flagged)
            kind = "three-prime"
        elif call["Call"] == "none":
            # Refused above the flag line: every primer of the pair with a row is refused by the 3' rule alone,
            # at a penalty above the line; the pair's penalty is the highest.
            rows = [r for r in rejected.get(key, []) if role_of(r["Oligo"])[1] in ("F", "R")]
            others = [r for r in rejected.get(key, []) if r not in rows]
            above = [ABOVE_LINE.search(r["Reason"] or "") for r in rows]
            alone = [bool(a) and ALONE in r["Reason"] or bool(ONLY_FLAGGED.search(r["Reason"] or ""))
                     for r, a in zip(rows, above)]
            if rows and not others and all(alone) and any(above):
                penalty = max(int(m.group(1)) for m in above if m)
                kind = "refused-above-line"
        pairs.append({"sample": key[0], "assay": key[1], "group_of_assays": groups.get(key[1], key[1]),
                      "lab_call": row["lab_call"], "call": call["Call"], "group": call["Group"],
                      "positive": "" if call["Positive"] is None else str(call["Positive"]).lower(),
                      "kind": kind, "penalty": penalty})
    return pairs


def two_by_two(pairs, three_prime_as):
    """Agree/missed/extra/no answer, with `three-prime` taken as no answer, positive or negative."""
    counts = {"lab+ in+": 0, "lab+ in-": 0, "lab+ none": 0, "lab- in+": 0, "lab- in-": 0, "lab- none": 0}
    for p in pairs:
        answer = p["positive"]
        if p["call"] == "three-prime" and three_prime_as is not None:
            answer = three_prime_as
        side = "in+" if answer == "true" else "in-" if answer == "false" else "none"
        counts[("lab+ " if p["lab_call"] == "positive" else "lab- ") + side] += 1
    return counts


def amplified(rows):
    return ratio(sum(1 for p in rows if p["lab_call"] == "positive"), len(rows))


def section(lines, title, rows, groups_of):
    lines.append("### " + title)
    lines.append("")
    if not rows:
        lines.append("None.")
        lines.append("")
        return
    lines.append("Amplified on the gel: **%s**; groups of assays: %d, assays: %d." % (
        amplified(rows), len({p["group_of_assays"] for p in rows}), len({p["assay"] for p in rows})))
    lines.append("")
    lines.append("| 3' penalty of the pair | Pairs | Amplified on the gel | Groups of assays | Assays |")
    lines.append("|---|---|---|---|---|")
    for penalty in sorted({p["penalty"] for p in rows}):
        these = [p for p in rows if p["penalty"] == penalty]
        lines.append("| %s | %d | %s | %d | %d |" % (penalty, len(these), amplified(these),
                                                    len({p["group_of_assays"] for p in these}),
                                                    len({p["assay"] for p in these})))
    lines.append("")
    lines.append("By group of assays (assays sharing a primer):")
    lines.append("")
    lines.append("| Group of assays | Pairs | Amplified on the gel | Its pairs (assay, sample, penalty, gel) |")
    lines.append("|---|---|---|---|")
    for group in sorted({p["group_of_assays"] for p in rows}):
        these = [p for p in rows if p["group_of_assays"] == group]
        lines.append("| %s | %d | %d | %s |" % (group, len(these), sum(1 for p in these if p["lab_call"] == "positive"),
                                              ", ".join("%s %s %s %s" % (p["assay"], p["sample"], p["penalty"],
                                                                          "+" if p["lab_call"] == "positive" else "-")
                                                        for p in these)))
    lines.append("")
    groups_of.update(p["group_of_assays"] for p in rows)


def report(pairs, title, flag_line):
    lines = ["# " + title, "", "The run's flag line: %s." % flag_line, ""]
    lines.append("Every pair by the program's group and call, against the gel:")
    lines.append("")
    lines.append("| Group | Call | Gel positive | Gel negative |")
    lines.append("|---|---|---|---|")
    for group, call in sorted({(p["group"], p["call"]) for p in pairs}):
        these = [p for p in pairs if p["group"] == group and p["call"] == call]
        lines.append("| %s | %s | %d | %d |" % (group, call, sum(1 for p in these if p["lab_call"] == "positive"),
                                              sum(1 for p in these if p["lab_call"] == "negative")))
    lines.append("")
    lines.append("## The table, with `three-prime` as no answer, as positive and as negative")
    lines.append("")
    lines.append("| `three-prime` taken as | Gel + / in silico + | Gel + / in silico - | Gel + / no answer | "
                 "Gel - / in silico + | Gel - / in silico - | Gel - / no answer | Inclusivity | Exclusivity |")
    lines.append("|---|---|---|---|---|---|---|---|---|")
    for label, value in (("no answer", None), ("positive", "true"), ("negative", "false")):
        c = two_by_two(pairs, value)
        lines.append("| %s | %d | %d | %d | %d | %d | %d | %s | %s |" % (
            label, c["lab+ in+"], c["lab+ in-"], c["lab+ none"], c["lab- in+"], c["lab- in-"], c["lab- none"],
            ratio(c["lab+ in+"], c["lab+ in+"] + c["lab+ in-"]), ratio(c["lab- in-"], c["lab- in-"] + c["lab- in+"])))
    lines.append("")
    lines.append("## The products the 3' rule alone refuses")
    lines.append("")
    three_prime = [p for p in pairs if p["kind"] == "three-prime"]
    groups = set()
    section(lines, "Pairs called `three-prime` (flagged: a 3' penalty above `--3p-penalty`, at most the flag line)",
            three_prime, groups)
    section(lines, "Pairs called `none` that the 3' rule alone refuses, above the flag line",
            [p for p in pairs if p["kind"] == "refused-above-line"], set())
    one_primer = [p for p in pairs if p["call"] == "one-primer"]
    lines.append("### Pairs with a product of one primer alone (`one-primer`, no answer)")
    lines.append("")
    lines.append("Amplified on the gel: %s." % amplified(one_primer) if one_primer else "None.")
    lines.append("")
    lines.append("## Enough to judge?")
    lines.append("")
    groups_with = {p["group_of_assays"] for p in three_prime}
    enough = len(three_prime) >= 30 and len(groups_with) >= 5
    lines.append("%d pairs called `three-prime`, of %d groups of assays: %s (the protocol's minimum: 30 pairs, of 5 "
                 "groups; it applies to the primary run)." % (
                     len(three_prime), len(groups_with), "at least the minimum" if enough else "**under the minimum**"))
    lines.append("")
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--truth", required=True)
    parser.add_argument("--results", required=True)
    parser.add_argument("--primers", required=True)
    parser.add_argument("--out", required=True)
    parser.add_argument("--label", default="")
    args = parser.parse_args()
    with open(args.truth, encoding="utf-8", newline="") as handle:
        truth = list(csv.DictReader(handle, delimiter="\t"))
    with (gzip.open(args.results, "rt", encoding="utf-8") if args.results.endswith(".gz")
          else open(args.results, encoding="utf-8")) as handle:
        results = json.load(handle)
    settings = results["run"]["settings"]
    flag_line = settings.get(FLAG_SETTING, "")
    if not re.match(r"[1-9]", flag_line):
        raise SystemExit("the run's flag line is off (%s: %r): the call cannot be judged on it"
                         % (FLAG_SETTING, flag_line))
    given = settings.get("Primer file", "")
    if given and os.path.basename(given) != os.path.basename(args.primers):
        raise SystemExit("--primers is %s, the run's primer file %s" % (args.primers, given))
    pairs = classify(truth, results, primer_groups(args.primers))
    suffix = "_" + args.label if args.label else ""
    os.makedirs(args.out, exist_ok=True)
    with open(os.path.join(args.out, "three_prime_pairs%s.tsv" % suffix), "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=list(pairs[0]), delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(pairs)
    title = "The `three-prime` call, %s run (%s)" % (args.label or "the", results["run"]["version"])
    with open(os.path.join(args.out, "three_prime%s.md" % suffix), "w", encoding="utf-8") as handle:
        handle.write(report(pairs, title, flag_line.split(":")[0]))
    print("%d pairs; %d three-prime, %d refused above the flag line" % (
        len(pairs), sum(1 for p in pairs if p["kind"] == "three-prime"),
        sum(1 for p in pairs if p["kind"] == "refused-above-line")))


if __name__ == "__main__":
    main()
