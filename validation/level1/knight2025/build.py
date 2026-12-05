#!/usr/bin/env python3
"""Knight et al. 2025: the truth table, the templates and the primer file, from the paper's own files.

    python3 -I validation/level1/knight2025/build.py <work folder>

Reads source/template_details.tsv, source/experiment_results.tsv (the two sheets of the paper's
Supplementary File 1) and oligos.tsv (its Table 1). Writes truth.tsv beside this script, and into the
work folder templates/<sample>.fasta (one template each) and primers.fasta (every assay at ta=55).

The laboratory class of a template follows validation/PROTOCOL.md: failed, impaired or works.
"""
import csv
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
AMOUNTS = ["50", "500", "5000", "50000"]          # copies per reaction, the sheet's four columns
LATE = 5.0                                        # cycles: the protocol's limit for "works"
ANNEAL = 55                                       # the paper's annealing and extension temperature
COMPLEMENT = str.maketrans("ACGTRYKMSWBDHVN", "TGCAYRMKSWVHDBN")
IUPAC = {"A": "A", "C": "C", "G": "G", "T": "T", "R": "AG", "Y": "CT", "K": "GT", "M": "AC", "S": "CG",
         "W": "AT", "B": "CGT", "D": "AGT", "H": "ACT", "V": "ACG", "N": "ACGT"}


def revcomp(sequence):
    return sequence.translate(COMPLEMENT)[::-1]


def read_tsv(name):
    with open(os.path.join(HERE, name), encoding="utf-8", newline="") as handle:
        return list(csv.reader(handle, delimiter="\t"))


def differences(oligo, site):
    """Differences between an oligo and the bases printed for its site, both 5' to 3' of the oligo.
    Substitutions are counted base by base; a '-' is a deleted base. None when the lengths differ.
    For information only: the program finds the differences itself."""
    if len(site) != len(oligo):
        return None
    return sum(1 for o, s in zip(oligo, site) if s == "-" or s.upper() not in IUPAC[o])


def split_template(text):
    """The printed template as (parts, regions): [..] are the primers' sites, (..) the probe's."""
    match = re.fullmatch(r"([^\[\]()]*)\[([^\[\]()]+)\]([^\[\]()]*)\(([^\[\]()]+)\)([^\[\]()]*)\[([^\[\]()]+)\]([^\[\]()]*)",
                         text)
    if not match:
        raise ValueError("template not of the form x[F]x(P)x[R]x: " + text)
    return match.groups()


def ct(value):
    """A Ct, or None for 'ND' and for an empty cell.

    The FDA series of the sheet never write ND and leave nine cells empty, all at the two lowest amounts,
    in rows whose other amounts are late: an empty cell is read as not detected."""
    value = value.strip()
    if value in ("", "ND"):
        return None
    return float(value)


def classify(cts, control):
    """failed, impaired or works for one experiment (PROTOCOL.md, 'One scored pair')."""
    if cts[-1] is None:
        return "failed"
    for value, reference in zip(cts, control):
        if value is None or value - reference > LATE:
            return "impaired"
    return "works"


def main(work):
    oligos = {}
    by_sheet_name = {}
    for row in read_tsv("oligos.tsv")[1:]:
        assay, sheet_names, forward, reverse, probe = row[:5]
        oligos[assay] = (forward, reverse, probe)
        for name in sheet_names.split(";"):
            by_sheet_name[name] = assay

    # The controls: one row for each experiment that ran one.
    results = read_tsv("source/experiment_results.tsv")[1:]
    controls = {}                                  # (assay, study) -> list of Ct lists
    for study, sheet_assay, template, *values in results:
        if template.startswith("Positive Control"):
            controls.setdefault((by_sheet_name[sheet_assay], study), []).append([ct(v) for v in values[:4]])

    def mean(lists):
        return [sum(column) / len(column) for column in zip(*lists)]

    def control_for(assay, study):
        """The unchanged template of the same experiment; of the assay's other experiments when it ran none."""
        own = controls.get((assay, study))
        if own:
            return mean(own), "same experiment"
        others = [c for (a, _), runs in sorted(controls.items()) if a == assay for c in runs]
        return mean(others), "mean of the assay's %d control runs" % len(others)

    experiments = {}                               # (assay, template id) -> list of (study, cts)
    for study, sheet_assay, template, *values in results:
        if not template.startswith("Positive Control"):
            experiments.setdefault((by_sheet_name[sheet_assay], template), []).append(
                (study, [ct(v) for v in values[:4]]))

    os.makedirs(os.path.join(work, "templates"), exist_ok=True)
    rows = []
    seen = set()
    counter = {}
    first_template = {}
    for sheet_assay, template_id, printed, *features in read_tsv("source/template_details.tsv")[1:]:
        assay = by_sheet_name[sheet_assay]
        if (assay, template_id) in seen:           # five templates are listed twice, identically
            continue
        seen.add((assay, template_id))
        forward, reverse, probe = oligos[assay]
        parts = split_template(printed)
        first_template.setdefault(assay, parts)
        _, site_f, _, site_p, _, site_r, _ = parts
        sequence = re.sub(r"[\[\]()\-]", "", printed).upper()
        d_f = differences(forward, site_f)
        d_r = differences(reverse, revcomp(site_r.upper()))
        d_p = min((d for d in (differences(probe, site_p), differences(probe, revcomp(site_p.upper())))
                   if d is not None), default=None)

        classes = []
        details = []
        for study, cts in experiments[(assay, template_id)]:
            reference, which = control_for(assay, study)
            classes.append(classify(cts, reference))
            late = ["ND" if value is None else "%+.1f" % (value - ref) for value, ref in zip(cts, reference)]
            details.append("%s: %s (%s)" % (study, " ".join(late), which))
        lab_class = classes[0] if len(set(classes)) == 1 else "impaired"
        call = {"works": "positive", "failed": "negative", "impaired": "not-scored"}[lab_class]

        counter[assay] = counter.get(assay, 0) + 1
        sample = "%s_%03d" % (assay, counter[assay])
        with open(os.path.join(work, "templates", sample + ".fasta"), "w") as handle:
            handle.write(">%s %s %s\n%s\n" % (sample, assay, template_id.replace(" ", "_"), sequence))
        rows.append([sample, assay, template_id, "changed", lab_class, call, "; ".join(classes),
                     " | ".join(details), "" if d_f is None else d_f, "" if d_r is None else d_r,
                     "" if d_p is None else d_p, str("-" in printed).lower(), printed])

    # The unchanged template of each assay: a printed template with each site replaced by its oligo.
    for assay, (forward, reverse, probe) in oligos.items():
        left, _, middle_1, site_p, middle_2, _, right = first_template[assay]
        # the strand the probe lies on: the one whose printed bases agree best with it
        printed_site = site_p.replace("-", "").upper()
        probe_on_plus = (sum(a == b for a, b in zip(printed_site, probe))
                         >= sum(a == b for a, b in zip(printed_site, revcomp(probe))))
        placed_probe = probe if probe_on_plus else revcomp(probe)
        # a degenerate base of an oligo is written as its first base
        plain = lambda text: "".join(IUPAC[base][0] for base in text)
        sequence = (re.sub(r"-", "", left) + plain(forward) + re.sub(r"-", "", middle_1) + plain(placed_probe)
                    + re.sub(r"-", "", middle_2) + revcomp(plain(reverse)) + re.sub(r"-", "", right)).upper()
        sample = assay + "_control"
        with open(os.path.join(work, "templates", sample + ".fasta"), "w") as handle:
            handle.write(">%s %s unchanged\n%s\n" % (sample, assay, sequence))
        runs = [c for (a, _), lists in sorted(controls.items()) if a == assay for c in lists]
        rows.append([sample, assay, "Positive Control (Perfect Match)", "control", "works", "positive",
                     "; ".join(["works"] * len(runs)), "%d control runs, detected at every amount" % len(runs),
                     0, 0, 0, "false", ""])
        assert all(value is not None for run in runs for value in run), assay

    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "template_id", "kind", "lab_class", "lab_call", "class_by_experiment",
                         "cycles_late_at_50_500_5000_50000", "printed_diff_forward", "printed_diff_reverse",
                         "printed_diff_probe", "has_deletion", "printed_template"])
        writer.writerows(rows)

    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for assay, (forward, reverse, probe) in oligos.items():
            handle.write(">%s-F ta=%d\n%s\n>%s-R\n%s\n>%s-P\n%s\n" % (assay, ANNEAL, forward, assay, reverse, assay, probe))
    with open(os.path.join(work, "primers_only.fasta"), "w") as handle:
        for assay, (forward, reverse, probe) in oligos.items():
            handle.write(">%s-F ta=%d\n%s\n>%s-R\n%s\n" % (assay, ANNEAL, forward, assay, reverse))

    counts = {}
    for row in rows:
        counts[(row[3], row[4])] = counts.get((row[3], row[4]), 0) + 1
    print(len(rows), "templates:", ", ".join("%s %s %d" % (k[0], k[1], v) for k, v in sorted(counts.items())))


if __name__ == "__main__":
    main(sys.argv[1])
