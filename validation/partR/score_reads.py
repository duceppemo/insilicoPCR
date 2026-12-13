#!/usr/bin/env python3
"""Part R: score runs on the read data of the rework (shares_2026, simulated_2026, extension_ecoli94), as the
protocol's addition of 2026-12-08 (revised 2026-12-11) says.

    python3 -I validation/partR/score_reads.py --out <folder> LABEL=PART:RUN_FOLDER [...] \
        [--compare NEW=BASE ...]
    python3 -I validation/partR/score_reads.py --self-test

PART is A (shares_2026), B or C (simulated_2026) or ext94 (extension_ecoli94). Each run folder is a run of
insilicoPCR 3.x (its results.json and log.txt). Writes units.tsv (one row per unit and run), apart.tsv (products
of one primer or of two assays), and summary.md.

The unit is an assay and a product size. Products are read from `products` of results.json, the same rows as
report.tsv. A size within 10 bp of a unit's is that unit's. Products of one assay in one sample at a size the
sample does not hold are one unit where their sizes, over every run given, are within 10 bp of each other.
"""
import collections
import csv
import json
import math
import statistics
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
VALIDATION = os.path.dirname(HERE)
SHARES = os.path.join(HERE, "shares_2026")
SIM = os.path.join(HERE, "simulated_2026")
EXT = os.path.join(HERE, "extension_ecoli94")
BEGHAIN = os.path.join(VALIDATION, "level2", "ecoli_beghain2018")
ASSEMBLY = os.path.join(VALIDATION, "results", "2026-12-02_v3.0.0_ecoli_beghain2018",
                        "pairs_assemblies_primary.tsv")

WITHIN = 10
WITHHELD_STATUSES = {"WEAK_READ_SUPPORT", "EXTENSION_NOT_SUPPORTED_BY_PAIRS", "EXTENSION_THROUGH_UNRESOLVED_REPEAT"}
# Units known beforehand (protocol): left out of the rule and the tables, and listed.
LEFT_OUT = {("B02-D010", "BM_10")}
# extension_ecoli94: a unit is an assay at its bench size. Where the bench band is not the declared size: IAI42 arpA,
# a band of about 1.2 kb, an IS1 in the product (Sanger), 1,177 bp from the reads (400 + 768 + 9; the level 2 record
# of 2026-12-02, its correction 1).
BENCH_SIZES = {("ERR1949056", "arpA"): 1177}
# The two near-calls of set E (maintainer's answer of 2026-12-11): pair, assay, size, whose reads ("minor"/"major").
NEAR_CALLS = [("E12", "yjaA", 2918, "major"), ("E04", "chuA", 288, "minor")]


# ---------------------------------------------------------------------------------------------------- reading
def read_tsv(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def declared_sizes(primer_file):
    """{assay: size} from size= on a primer's header."""
    sizes = {}
    with open(primer_file, encoding="utf-8") as handle:
        for line in handle:
            if line.startswith(">"):
                name, *attributes = line[1:].split()
                assay = re.sub(r"-[FRP]$", "", name)
                for attribute in attributes:
                    if attribute.startswith("size="):
                        sizes[assay] = int(attribute[5:])
    return sizes


def sizes_in(text):
    """The product sizes a text names: every "N bp" and "N,M bp", except "up to N bp" (what reads could hold)."""
    found = []
    for match in re.finditer(r"(?<![\w.])(\d+(?:,\d+)*) bp", text or ""):
        if text[max(0, match.start() - 6):match.start()] == "up to ":
            continue
        found += [int(x) for x in match.group(1).split(",")]
    return found


def withheld_sizes(diagnostic):
    """Sizes that a diagnostics row names as a product not reported, whatever its status: a clause saying "not
    reported" or "too few to report", and a product of the reads followed by "a read-level call needs" (too few
    reads: FastqDiagnostics.describe). Not the clauses of a product without its probe's site ("not detected")."""
    if diagnostic is None:
        return []
    clauses = (diagnostic["ReadDetail"] or "").split("; ")
    sizes = []
    for i, clause in enumerate(clauses):
        too_few = i + 1 < len(clauses) and clauses[i + 1].startswith("a read-level call needs")
        if "not reported" in clause or "too few to report" in clause or too_few:
            sizes += sizes_in(clause)
    return sizes


def names_declared_in_words(detail):
    return bool(re.search(r"declared size|size=", detail or ""))


def near(a, b):
    return abs(a - b) <= WITHIN


def nearest_rank(values, p):
    ordered = sorted(values)
    return ordered[max(0, math.ceil(p / 100 * len(ordered)) - 1)]


def fmt(x, digits=1):
    if x is None:
        return ""
    if isinstance(x, float):
        return f"{x:.{digits}f}"
    return str(x)


# ---------------------------------------------------------------------------------------------------- truth
class Unit:
    """One assay and product size in one sample, with its truth."""

    def __init__(self, part, sample, assay, size, true_share, **extra):
        self.part, self.sample, self.assay, self.size = part, sample, assay, size
        self.true_share = true_share  # by the design or truth.tsv; for ext94 100 (bench +) or 0 (bench -)
        self.role = extra.get("role", "")
        self.group = extra.get("group", "")          # set and series (A), profile (B, C)
        self.held_share = extra.get("held_share")    # part B: the share among pairs holding a version whole
        self.base_share = extra.get("base_share")    # part A: share of bases, and of the depth (bases.tsv)
        self.depth_share = extra.get("depth_share")
        self.near_call = extra.get("near_call", False)
        self.left_out = extra.get("left_out", False)
        self.asm_holds = extra.get("asm_holds", False)  # ext94: the strain's SKESA assembly holds it (3.0.0)
        self.scored = extra.get("scored", True)          # ext94: an assay without a bench result is not scored
        self.from_truth = extra.get("from_truth", True)
        self.members = extra.get("members")              # a unit at other sizes: the sizes of its cluster
        self.bench_positive = extra.get("bench_positive", False)  # ext94: other size, the bench positive

    def matches(self, size):
        """A product size is this unit's: within 10 bp of a truth unit, or one of an other-size unit's sizes."""
        return size in self.members if self.members is not None else near(size, self.size)

    def near_any(self, size):
        """For a reason: within 10 bp of the unit's size, or of any size of its cluster."""
        return any(near(size, m) for m in (self.members or [self.size]))

    def key(self):
        return (self.sample, self.assay, self.size)


def group_a(design_row):
    """Set and series; a strain alone (series T at 0 or 100%) is its own group."""
    alone = design_row["series"] == "T" and design_row["share_minor"] in ("0", "100")
    return design_row["set"] + "/" + ("alone" if alone else design_row["series"])


def truth_a(samples, sizes):
    design = {row["sample"]: row for row in read_tsv(os.path.join(SHARES, "design.tsv"))}
    bases = {row["sample"]: row for row in read_tsv(os.path.join(SHARES, "bases.tsv"))}
    units = []
    for row in read_tsv(os.path.join(SHARES, "truth.tsv")):
        if row["sample"] not in samples:
            continue
        share = float(row["true_share"])
        role = row["role"]
        b = bases.get(row["sample"])
        base_share = depth_share = None
        if b:
            by_role = {"minor-only": lambda v: v, "major-only": lambda v: 100 - v,
                       "both": lambda v: 100.0, "neither": lambda v: 0.0}[role]
            base_share = by_role(float(b["base_share_minor"]))
            depth_share = by_role(float(b["depth_share_minor"]))
        units.append(Unit("A", row["sample"], row["assay"], sizes[row["assay"]], share, role=role,
                          group=group_a(design[row["sample"]]), base_share=base_share, depth_share=depth_share,
                          left_out=(row["sample"], row["assay"]) in LEFT_OUT or row["scored"] != "yes"))
    for pair, assay, size, whose in NEAR_CALLS:
        for sample in samples:
            d = design[sample]
            if d["pair"] != pair or int(d[whose + "_pairs"]) == 0:
                continue
            same = [u for u in units if u.sample == sample and u.assay == assay and near(u.size, size)]
            for u in same:
                u.near_call = True
            if not same:
                units.append(Unit("A", sample, assay, size, 0.0, role="near-call", near_call=True,
                                  group=group_a(d)))
    return units


def truth_b_c(part, samples, sizes):
    design = {row["sample"]: row for row in read_tsv(os.path.join(SIM, "design.tsv"))}
    designs = [row for row in read_tsv(os.path.join(SIM, "truth_design.tsv"))]
    holders = collections.defaultdict(dict)  # (sample, assay) -> {size: pairs_holding}
    for row in read_tsv(os.path.join(SIM, "holders.tsv")):
        holders[(row["sample"], row["unit"])][int(row["size"])] = \
            holders[(row["sample"], row["unit"])].get(int(row["size"]), 0) + int(row["pairs_holding"])
    held_ever = collections.Counter()  # (part, assay, size) -> pairs holding it whole, over the part's samples
    for (sample, assay), by_size in holders.items():
        for size, n in by_size.items():
            held_ever[(design[sample]["part"], assay, size)] += n
    units = []
    for sample in sorted(samples):
        d = design[sample]
        share = float(d["share"])
        group = d["profile"]
        rows = [r for r in designs if r["part"] == d["part"]]
        for r in rows:
            assay, kind = r["assay"], r["kind"]
            if kind == "chance":
                units.append(Unit(part, sample, "L1000c", int(r["native_size"]), 100.0 if part == "C" else 0.0,
                                  role="chance", group=group))
            elif kind == "versions" and part == "B":
                native, changed = int(r["native_size"]), int(r["changed_size"])
                held = holders.get((sample, assay), {})
                total = held.get(native, 0) + held.get(changed, 0)
                if not held_ever[(d["part"], assay, changed)]:
                    total = 0  # protocol: scored for being reported and for "0 of N", not for a share
                units.append(Unit(part, sample, assay, changed, share, role="changed", group=group,
                                  held_share=100.0 * held.get(changed, 0) / total if total else None))
                units.append(Unit(part, sample, assay, native, 100.0 - share, role="native", group=group,
                                  held_share=100.0 * held.get(native, 0) / total if total else None))
            elif kind == "versions":  # part C: both genomes hold the native version
                units.append(Unit(part, sample, assay, int(r["native_size"]), 100.0, role="both", group=group))
            else:  # long: both genomes of part B hold it; in part C only native_C
                units.append(Unit(part, sample, assay, sizes[assay], 100.0 if part == "B" else share,
                                  role="long", group=group))
    return units


def truth_ext94(samples, sizes):
    part = {row["run"]: row["part"] for row in read_tsv(os.path.join(EXT, "runs.tsv"))}
    assembly = {(r["sample"], r["assay"]): r for r in read_tsv(ASSEMBLY)}
    units = []
    for row in read_tsv(os.path.join(BEGHAIN, "truth.tsv")):
        if row["sample"] not in samples:
            continue
        size = BENCH_SIZES.get((row["sample"], row["assay"]), sizes[row["assay"]])
        asm = assembly.get((row["sample"], row["assay"]))
        asm_sizes = [int(s) for s in re.findall(r"\d+", asm["sizes"])] if asm else []
        units.append(Unit("ext94", row["sample"], row["assay"], size,
                          100.0 if row["lab_call"] == "positive" else 0.0, role="bench " + row["lab_call"],
                          group=part[row["sample"]], asm_holds=any(near(s, size) for s in asm_sizes)))
    return units


# ---------------------------------------------------------------------------------------------------- one run
class Run:
    def __init__(self, label, part, folder):
        self.label, self.part, self.folder = label, part, folder
        with open(os.path.join(folder, "results.json"), encoding="utf-8") as handle:
            results = json.load(handle)
        self.version = results["run"]["version"]
        self.settings = results["run"]["settings"]
        self.primer_file = self.settings["Primer file"]
        # The mode the run used, as its settings name it ("unreported: for assays ..."), and whether it was the default.
        setting = next((v for k, v in self.settings.items() if "--read-extension" in k), "")
        given = re.search(r"--read-extension[ =](\S+)", " ".join(self._command()))
        self.mode = setting.split(":")[0].strip() or "?"
        self.mode_given = given is not None
        self.samples = {s["Sample"]: s for s in results["samples"]}
        self.calls = {(c["Sample"], c["Assay"]): c for c in results["calls"]}
        self.products = collections.defaultdict(list)  # sample -> rows
        for p in results["products"]:
            self.products[p["Sample"]].append(p)
        self.no_product = collections.defaultdict(list)  # (sample, assay) -> rows
        for r in results.get("no_product") or []:
            self.no_product[(r["Sample"], r["Assay"])].append(r)
        self.diagnostics = {(d["Sample"], d["Assay"]): d for d in results.get("fastq_diagnostics") or []}
        self.seconds = None
        log = os.path.join(folder, "log.txt")
        if os.path.exists(log):
            with open(log, encoding="utf-8", errors="replace") as handle:
                done = re.findall(r"Done in (\d+) seconds", handle.read())
            self.seconds = int(done[-1]) if done else None

    def _command(self):
        path = os.path.join(self.folder, "run.json")
        if not os.path.exists(path):
            return []
        with open(path, encoding="utf-8") as handle:
            return json.load(handle).get("command") or []

    def failed(self, sample):
        return self.samples.get(sample, {}).get("Status") != "analysed"

    def designed(self, sample, assay):
        return [p for p in self.products[sample] if p["Assay"] == assay and p["Pairing"] == "designed"]

    def own(self, sample, assay):
        """Rows under the assay's name, alone or joined in two-assays, of any pairing."""
        return [p for p in self.products[sample] if assay in p["Assay"].split("+")]


def counts(row):
    """A row counts as samples.tsv Detected counts a product."""
    return row["ProbeDetected"] in (None, True) and not row["Minority"] and row["ThreePrimePenalty"] is None


def classify(run, unit, declared):
    """(class, detail) of a unit in a run: reported, withheld, withheld (3'), probe not detected, not seen, failed.

    A unit with rows of the designed pair at its size is classed by them: a counting row makes it reported;
    otherwise a minority row withheld, then a row with ThreePrimePenalty withheld (3'), then probe not detected (the
    protocol does not order rows of mixed kinds at one size; this order is fixed here). A unit without such rows is
    withheld when fastq_diagnostics names a product of its size as not reported, otherwise not seen."""
    if run.failed(unit.sample):
        return "failed", run.samples.get(unit.sample, {}).get("Reason") or "not in the run"
    rows = [p for p in run.designed(unit.sample, unit.assay) if unit.matches(p["AmpliconSize"])]
    if any(counts(p) for p in rows):
        return "reported", ",".join(sorted({p["Source"] for p in rows if counts(p)}))
    if any(p["Minority"] for p in rows):
        return "withheld", "minority"
    if any(p["ThreePrimePenalty"] is not None for p in rows):
        return "withheld (3')", ""
    if any(p["ProbeDetected"] is False for p in rows):
        return "probe not detected", ""
    diagnostic = run.diagnostics.get((unit.sample, unit.assay))
    if any(unit.matches(s) for s in withheld_sizes(diagnostic)):
        return "withheld", diagnostic["Status"]
    if declared is not None and near(unit.size, declared):
        call = run.calls.get((unit.sample, unit.assay))
        return "not seen", (call["Group"] + "/" + call["Call"]) if call else "no call"
    return "not seen", ""


def reason(run, unit, declared):
    """The build's reason for a unit it does not report, as the protocol lists them; empty for none."""
    reasons = []
    if any(unit.near_any(p["AmpliconSize"]) for p in run.own(unit.sample, unit.assay)):
        reasons.append("report row")
    diagnostic = run.diagnostics.get((unit.sample, unit.assay))
    no_product = run.no_product.get((unit.sample, unit.assay))
    is_declared = declared is not None and near(unit.size, declared)
    if is_declared and diagnostic:
        reasons.append("diagnostics " + diagnostic["Status"])
    if is_declared and no_product:
        reasons.append("no_product")
    if diagnostic:
        detail = diagnostic["ReadDetail"] or ""
        if any(unit.near_any(s) for s in sizes_in(detail)):
            reasons.append("ReadDetail names the size")
        elif is_declared and names_declared_in_words(detail):
            reasons.append("ReadDetail names the declared size")
    if no_product and not run.own(unit.sample, unit.assay) and not is_declared:
        reasons.append("no_product (assay without a row)")
    return "; ".join(reasons)


def share_of(run, unit):
    """(share %, supporting, informative, support text) from the designed row at the unit's size that the probe
    detects (or no probe) with the most ReadsSupporting; share None for a row without counts or no row."""
    rows = [p for p in run.designed(unit.sample, unit.assay)
            if unit.matches(p["AmpliconSize"]) and p["ProbeDetected"] in (None, True)]
    if not rows:
        return None, None, None, "no row"
    counted = [p for p in rows if p["ReadsSupporting"] is not None and p["ReadsInformative"]]
    if counted:
        best = max(counted, key=lambda p: p["ReadsSupporting"])
        return (100.0 * best["ReadsSupporting"] / best["ReadsInformative"], best["ReadsSupporting"],
                best["ReadsInformative"], best["Source"])
    return None, None, None, "no counts: " + "; ".join(support_text(p) for p in rows)


def support_text(row):
    """What 3.1.2 reports of a product without counts: the extended reads that close it, or the contig's depth."""
    description = row["ContigDescription"] or ""
    m = re.search(r"(\d+) of (\d+) forward-seeded and (\d+) of (\d+) reverse-seeded reads", description)
    w = re.search(r"held by at least (\d+) read pairs", description)
    if m:
        f, fs, r, rs = (int(x) for x in m.groups())
        return (f"{row['Source']} F {f}/{fs} R {r}/{rs}" + (f" window>={w.group(1)} pairs" if w else "")
                + f" closing {100.0 * (f + r) / (fs + rs):.0f}%")
    cov = re.search(r"cov=([\d.]+)", row["Contig"] or "")
    return f"{row['Source']} cov={cov.group(1)}" if cov else row["Source"]


# ---------------------------------------------------------------------------------------------------- scoring
def build_units(runs):
    """Truth units of every sample of the runs, and one unit for each cluster of other sizes (within 10 bp)."""
    by_part = collections.defaultdict(set)
    sizes = {}
    for run in runs:
        by_part[run.part] |= set(run.samples)
        for assay, size in declared_sizes(run.primer_file).items():  # part A: two primer files
            assert sizes.setdefault(run.part, {}).setdefault(assay, size) == size, (run.label, assay)
    units = []
    for part, samples in by_part.items():
        if part == "A":
            units += truth_a(samples, sizes[part])
        elif part in ("B", "C"):
            units += truth_b_c(part, samples, sizes[part])
        elif part == "ext94":
            units += truth_ext94(samples, sizes[part])
        else:
            sys.exit(f"unknown part {part}")
    known = collections.defaultdict(list)
    for u in units:
        known[(u.part, u.sample, u.assay)].append(u)
    others = collections.defaultdict(set)
    for run in runs:
        for sample, rows in run.products.items():
            for p in rows:
                if p["Pairing"] != "designed":
                    continue
                if not any(near(p["AmpliconSize"], u.size) for u in known[(run.part, sample, p["Assay"])]):
                    others[(run.part, sample, p["Assay"])].add(p["AmpliconSize"])
        for (sample, assay), d in run.diagnostics.items():
            for s in sizes_in(d["ReadDetail"]):
                if not any(near(s, u.size) for u in known[(run.part, sample, assay)]):
                    others[(run.part, sample, assay)].add(s)
    for (part, sample, assay), found in others.items():
        cluster = []
        for s in sorted(found) + [None]:
            if cluster and (s is None or s - cluster[-1] > WITHIN):
                template = known[(part, sample, assay)] or [u for u in units if u.part == part and u.sample == sample]
                group = template[0].group if template else ""
                # ext94: an assay without a bench result in the sample is not scored, at any size; one the bench
                # gives positive gives no wrong call at any size (the bench band can be of another size)
                scored = part != "ext94" or bool(known[(part, sample, assay)])
                bench_positive = part == "ext94" and any(u.true_share > 0 for u in known[(part, sample, assay)])
                units.append(Unit(part, sample, assay, cluster[0], 0.0, members=set(cluster),
                                  role="other size" + (f" {cluster[0]}-{cluster[-1]}" if len(cluster) > 1 else ""),
                                  group=group, scored=scored, from_truth=False, bench_positive=bench_positive))
                cluster = []
            if s is not None:
                cluster.append(s)
    return units, sizes


def score(runs, units, sizes):
    rows = []
    for run in runs:
        declared = sizes[run.part]
        for u in units:
            if u.part != run.part or u.sample not in run.samples:
                continue
            cls, detail = classify(run, u, declared.get(u.assay))
            why = reason(run, u, declared.get(u.assay)) if cls != "reported" else ""
            share, supporting, informative, support = share_of(run, u)
            present = u.true_share > 0
            wrong = cls == "reported" and not present and u.scored and not u.left_out and not u.bench_positive
            ext_truth = wrong and u.part == "ext94" and u.asm_holds  # cause truth, does not count for the rule
            unexplained = (cls not in ("reported", "failed") and (present or u.near_call) and not why
                           and u.scored and not u.left_out)
            rows.append({
                "run": run.label, "part": run.part, "mode": run.mode, "version": run.version, "sample": u.sample,
                "group": u.group, "assay": u.assay, "size": u.size, "declared": declared.get(u.assay, ""),
                "role": u.role, "true_share": u.true_share, "held_share": u.held_share,
                "base_share": u.base_share, "depth_share": u.depth_share, "class": cls, "detail": detail,
                "reason": why, "reported_share": share, "supporting": supporting, "informative": informative,
                "support": support, "wrong_call": wrong and not ext_truth, "wrong_call_truth": ext_truth,
                "unexplained": unexplained, "near_call": u.near_call, "left_out": u.left_out, "scored": u.scored,
                "from_truth": u.from_truth, "bench_positive": u.bench_positive,
            })
    return rows


def apart(runs):
    """Products of one primer alone or of two assays: never units, listed apart."""
    out = []
    for run in runs:
        for sample, rows in run.products.items():
            for p in rows:
                if p["Pairing"] != "designed":
                    out.append({"run": run.label, "sample": sample, "assay": p["Assay"], "size": p["AmpliconSize"],
                                "pairing": p["Pairing"], "source": p["Source"],
                                "counts": "yes" if counts(p) else "no"})
    return out


def agreement(runs, units, sizes):
    """For the declared size: a unit reported by the products iff the call is Positive true."""
    out = []
    for run in runs:
        declared = sizes[run.part]
        for u in units:
            if u.part != run.part or u.sample not in run.samples or run.failed(u.sample):
                continue
            if declared.get(u.assay) is None or not near(u.size, declared[u.assay]):
                continue
            call = run.calls.get((u.sample, u.assay))
            reported = classify(run, u, declared[u.assay])[0] == "reported"
            if call is None:
                out.append((run.label, u.sample, u.assay, u.size, reported, "no call", ""))
            elif reported != (call["Positive"] is True):
                out.append((run.label, u.sample, u.assay, u.size, reported, call["Group"], call["Call"]))
    return out


def compare(rows, runs, new, base):
    """What NEW adds against BASE on the same units: wrong calls, unexplained units, true products lost, and the
    samples either build failed on (or that one of them lacks)."""
    by = collections.defaultdict(dict)
    for r in rows:
        by[r["run"]][(r["sample"], r["assay"], r["size"])] = r
    added_wrong, newly_unexplained, lost = [], [], []
    failed = collections.defaultdict(set)  # sample -> what failed
    for label, other in ((new, base), (base, new)):
        for s, info in runs[label].samples.items():
            if runs[label].failed(s):
                failed[s].add(f"{label}: {info.get('Reason') or info.get('Status')}")
        for s in set(runs[other].samples) - set(runs[label].samples):
            failed[s].add(f"{label}: not in the run")
    for key, n in by[new].items():
        b = by[base].get(key)
        if n["class"] == "failed":
            continue
        if n["wrong_call"] and not (b and b["wrong_call"]):
            added_wrong.append(n)
        if n["unexplained"] and b and (b["class"] == "reported" or b["reason"]):
            newly_unexplained.append(n)
        if b and b["class"] == "reported" and n["class"] != "reported" and n["true_share"] > 0 and n["scored"]:
            lost.append(n)
    failed_rows = [{"sample": s, "detail": "; ".join(sorted(why))} for s, why in sorted(failed.items())]
    return added_wrong, newly_unexplained, lost, failed_rows


def totals(runs, rows):
    """For each build and mode: the rule's numbers summed over its runs, each unit once (series T lies within the
    whole set), and the seconds of the runs no other run of the build and mode contains."""
    out = []
    builds = collections.defaultdict(list)
    for run in runs:
        builds[(run.version, run.mode)].append(run)
    for (version, mode), group in builds.items():
        labels = {run.label for run in group}
        units = {}
        for r in rows:
            if r["run"] in labels:
                units.setdefault((r["part"], r["sample"], r["assay"], r["size"]), r)
        whole = [run for run in group if not any(o is not run and o.part == run.part and set(run.samples) < set(o.samples)
                                                 for o in group)]
        seconds = [run.seconds for run in whole]
        by_part = collections.Counter(r["part"] for r in units.values() if r["unexplained"])
        out.append({"version": version, "mode": mode, "runs": ", ".join(sorted(r.label for r in whole)),
                    "parts": ", ".join(sorted({run.part for run in group})),
                    "wrong": sum(r["wrong_call"] for r in units.values()),
                    "unexplained": sum(by_part.values()),
                    "by_part": ", ".join(f"{k} {v}" for k, v in sorted(by_part.items())),
                    "failed": sum(r["class"] == "failed" for r in units.values()),
                    "seconds": None if None in seconds else sum(seconds)})
    return out


# ---------------------------------------------------------------------------------------------------- writing
COLUMNS = ["run", "part", "mode", "version", "sample", "group", "assay", "size", "declared", "role", "true_share",
           "held_share", "base_share", "depth_share", "class", "detail", "reason", "reported_share", "supporting",
           "informative", "support", "wrong_call", "wrong_call_truth", "unexplained", "near_call", "left_out",
           "scored", "from_truth", "bench_positive"]


def write_tsv(path, rows, columns):
    with open(path, "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(columns)
        for r in rows:
            writer.writerow([fmt(r[c], 2) if isinstance(r[c], float) else
                             ("yes" if r[c] is True else "no" if r[c] is False else ("" if r[c] is None else r[c]))
                             for c in columns])


def share_table(rows, key, truth="true_share"):
    """Reported less true at each group: n, with a share, without counts, without a row, mean, range, p10, p90."""
    groups = collections.defaultdict(list)
    for r in rows:
        if r["left_out"] or not r["from_truth"]:
            continue
        groups[key(r)].append(r)
    lines = ["| group | units | share | median N | 0 of N | no counts | no row | mean | min | p10 | p90 | max |",
             "|---|---|---|---|---|---|---|---|---|---|---|---|"]
    for g in sorted(groups, key=lambda x: tuple(str(v).zfill(8) if isinstance(v, (int, float)) else v for v in x)):
        rs = groups[g]
        with_share = [r for r in rs if r["reported_share"] is not None and r[truth] is not None]
        diffs = [r["reported_share"] - r[truth] for r in with_share]
        zero = sum(1 for r in rs if r["supporting"] == 0 and r["informative"])
        no_counts = sum(1 for r in rs if r["support"].startswith("no counts"))
        no_row = sum(1 for r in rs if r["support"] == "no row")
        stats = [sum(diffs) / len(diffs), min(diffs), nearest_rank(diffs, 10), nearest_rank(diffs, 90),
                 max(diffs)] if diffs else [None] * 5
        informative = sorted(r["informative"] for r in with_share)
        median = statistics.median(informative) if informative else None
        lines.append("| " + " / ".join(fmt(x) for x in g) + f" | {len(rs)} | {len(with_share)} | {fmt(median)} | {zero} | "
                     f"{no_counts} | {no_row} | " + " | ".join(fmt(x) for x in stats) + " |")
    return lines


def call_table(rows, key):
    classes = ["reported", "withheld", "withheld (3')", "probe not detected", "not seen", "failed"]
    groups = collections.defaultdict(collections.Counter)
    for r in rows:
        if r["left_out"] or not r["scored"]:
            continue
        groups[key(r)][r["class"]] += 1
        groups[key(r)]["wrong"] += r["wrong_call"]
        groups[key(r)]["unexplained"] += r["unexplained"]
    lines = ["| group | " + " | ".join(classes) + " | wrong calls | unexplained |",
             "|---" * (len(classes) + 3) + "|"]
    for g in sorted(groups, key=lambda x: tuple(str(v).zfill(8) if isinstance(v, (int, float)) else v for v in x)):
        c = groups[g]
        lines.append("| " + " / ".join(fmt(x) for x in g) + " | " + " | ".join(str(c[k]) for k in classes)
                     + f" | {c['wrong']} | {c['unexplained']} |")
    return lines


def listing(title, rows, columns):
    lines = [f"**{title}**: {len(rows)}", ""]
    if rows:
        lines += ["| " + " | ".join(columns) + " |", "|---" * len(columns) + "|"]
        for r in rows:
            lines.append("| " + " | ".join(fmt(r[c]) if not isinstance(r[c], bool) else str(r[c]) for c in columns)
                         + " |")
        lines.append("")
    return lines


def summary(runs, rows, apart_rows, disagreements, comparisons):
    out = ["# Part R scoring", "",
           "| run | part | version | mode | option given | samples | failed | seconds | primer file |",
           "|---|---|---|---|---|---|---|---|---|"]
    for run in runs:
        failed = sum(run.failed(s) for s in run.samples)
        out.append(f"| {run.label} | {run.part} | {run.version} | {run.mode} | {'yes' if run.mode_given else 'no'} | "
                   f"{len(run.samples)} | {failed} | {fmt(run.seconds) or 'no Done line in log.txt'} | "
                   f"{os.path.basename(run.primer_file)} |")
    out += ["", "## Totals by build and mode", "",
            "Each unit counted once over the runs of a build and mode (wrong calls with cause `truth` not counted); "
            "seconds summed over the runs that no other run of the same part contains.", "",
            "| version | mode | parts | runs timed | wrong calls | unexplained | by part | failed units | seconds |",
            "|---|---|---|---|---|---|---|---|---|"]
    for t in totals(runs, rows):
        out.append(f"| {t['version']} | {t['mode']} | {t['parts']} | {t['runs']} | {t['wrong']} | {t['unexplained']} | "
                   f"{t['by_part']} | {t['failed']} | {fmt(t['seconds'])} |")
    out.append("")
    for run in runs:
        rs = [r for r in rows if r["run"] == run.label]
        out += [f"## {run.label}", ""]
        if run.part == "A":
            out += ["Share, reported less true (share of read pairs), by set/series/true share:", ""]
            out += share_table(rs, lambda r: (r["group"], r["true_share"])) + [""]
            out += ["Share, reported less the share of bases (bases.tsv), by set/series/true share:", ""]
            out += share_table(rs, lambda r: (r["group"], r["true_share"]), truth="base_share") + [""]
            out += ["Share, reported less the share of the depth (bases.tsv), by set/series/true share:", ""]
            out += share_table(rs, lambda r: (r["group"], r["true_share"]), truth="depth_share") + [""]
        if run.part == "B":
            out += ["Share, reported less held (pairs holding a version whole), by assay/version/size/design share "
                    "(none for an assay whose other version no read pair holds whole):", ""]
            out += share_table([r for r in rs if r["held_share"] is not None],
                               lambda r: (r["assay"], r["role"], r["size"], r["true_share"]), truth="held_share") + [""]
            out += ["Share, reported less design share, by assay/role/size/design share:", ""]
            out += share_table(rs, lambda r: (r["assay"], r["role"], r["size"], r["true_share"])) + [""]
        if run.part == "C":
            out += ["Share, reported less true, by profile/role/true share:", ""]
            out += share_table(rs, lambda r: (r["group"], r["role"], r["true_share"])) + [""]
        key = (lambda r: (r["group"], r["true_share"])) if run.part != "B" else \
            (lambda r: (r["role"], r["true_share"]))
        out += ["Units by class, at each true share:", ""] + call_table(rs, key) + [""]
        ext = [r for r in rs if r["class"] == "reported" and r["support"].startswith("no counts")]
        out += [f"Reported units without counts: {len(ext)} "
                f"({sum('extension' in r['support'] for r in ext)} from extension, "
                f"{sum('mini-assembly' in r['support'] for r in ext)} from the mini-assembly)", ""]
        cols = ["sample", "assay", "size", "role", "true_share", "class", "detail", "support"]
        out += listing("Wrong calls", [r for r in rs if r["wrong_call"]], cols)
        out += listing("Wrong calls the SKESA assembly also holds (cause truth, not in the rule)",
                       [r for r in rs if r["wrong_call_truth"]], cols)
        out += listing("Unexplained units", [r for r in rs if r["unexplained"]],
                       ["sample", "assay", "size", "role", "true_share", "class", "detail"])
        out += listing("Withheld or not counted at true share 0",
                       [r for r in rs if r["true_share"] == 0 and r["class"] in
                        ("withheld", "withheld (3')", "probe not detected") and r["scored"]],
                       ["sample", "assay", "size", "role", "class", "detail", "reason"])
        out += listing("Near-call units", [r for r in rs if r["near_call"]],
                       ["sample", "assay", "size", "role", "true_share", "class", "detail", "reason"])
        if run.part == "ext94":
            out += listing("Units of assays without a bench result in the sample (not scored)",
                           [r for r in rs if not r["scored"]], ["sample", "assay", "size", "class", "detail"])
            out += listing("Other sizes of an assay the bench gives positive in the sample (no wrong call)",
                           [r for r in rs if r["bench_positive"]], ["sample", "assay", "size", "class", "detail"])
        out += listing("Left out beforehand", [r for r in rs if r["left_out"]],
                       ["sample", "assay", "size", "class", "detail"])
        out += listing("Products of one primer or of two assays",
                       [a for a in apart_rows if a["run"] == run.label],
                       ["sample", "assay", "size", "pairing", "source", "counts"])
    out += ["## Products and calls at the declared size", "",
            f"Units where the products and the call disagree: {len(disagreements)}", ""]
    for d in disagreements:
        out.append(f"- {d}")
    for (new, base), (added, unexplained, lost, failed) in comparisons.items():
        cols = ["sample", "assay", "size", "true_share", "class", "detail"]
        out += ["", f"## {new} against {base}", ""]
        out += listing("Wrong calls added", added, cols)
        out += listing("Units left unexplained that the base reports or explains", unexplained, cols)
        out += listing("True products lost", lost, cols)
        out += listing("Samples failed or missing in either run", failed, ["sample", "detail"])
    return out


# ---------------------------------------------------------------------------------------------------- self test
def self_test():
    assert sizes_in("could hold amplicons up to 170 bp; reads extended hold a product of 1000 bp") == [1000]
    assert sizes_in("hold a product of 399,400 bp (3 of 5)") == [399, 400]
    assert sizes_in("complete amplicon in 2 of 9 informative read(s) (22.2%), size(s) 288 bp, a minority") == [288]
    assert sizes_in("too few to report: 1000 bp in 3 of 28 forward-seeded, 300 bp in 1 of 4") == [1000, 300]
    weak = {"Status": "WEAK_READ_SUPPORT", "ReadDetail": "complete amplicon in 1 of 30 informative read(s) (3%), "
            "size(s) 288 bp; a read-level call needs at least 2 reads or read pairs and 30% of informative reads"}
    assert withheld_sizes(weak) == [288]
    closed = {"Status": "NOT_CLOSED_BY_EXTENSION", "ReadDetail": "no complete amplicon in the reads, which could "
              "hold amplicons up to 170 bp; extending 5 forward-seeded and 3 reverse-seeded read(s) through the reads "
              "baited in rounds, by up to 900 bases each way, gave no product held by at least 2 extended reads "
              "seeded from one primer; too few to report: 2918 bp in 1 of 5 forward-seeded and 0 of 3 reverse-seeded"
              " reads"}
    assert withheld_sizes(closed) == [2918]
    called = {"Status": "CALLED_BY_EXTENSION", "ReadDetail": "reads extended through the reads baited in rounds "
              "hold a product of 1000 bp (26 of 28 forward-seeded and 24 of 62 reverse-seeded reads)"}
    assert withheld_sizes(called) == []
    also = {"Status": "MINORITY_PRODUCT", "ReadDetail": "complete amplicon in 3 of 40 informative read(s) (7.5%), "
            "size(s) 150 bp, a minority product: a read-level call needs at least 2 reads or read pairs and 30% of "
            "informative reads; also complete amplicon in 1 of 40 informative read(s) (3%), size(s) 200 bp, not "
            "reported"}
    assert withheld_sizes(also) == [200]
    assert names_declared_in_words("a longer product was not looked for (--read-extension target looks for the "
                                   "declared size)")
    assert nearest_rank([5, 1, 3, 2, 4], 10) == 1 and nearest_rank([5, 1, 3, 2, 4], 90) == 5
    assert nearest_rank(list(range(1, 21)), 10) == 2 and nearest_rank(list(range(1, 21)), 90) == 18

    class Fake(Run):
        def __init__(self, products, diagnostics=(), no_product=(), status="analysed"):
            self.samples = {"s": {"Sample": "s", "Status": status, "Reason": None}}
            self.products = {"s": list(products)}
            self.diagnostics = {(d["Sample"], d["Assay"]): d for d in diagnostics}
            self.no_product = collections.defaultdict(list)
            for r in no_product:
                self.no_product[(r["Sample"], r["Assay"])].append(r)
            self.calls = {("s", "X"): {"Group": "negative", "Call": "none", "Positive": False}}

    def row(size, **kw):
        base = {"Sample": "s", "Assay": "X", "AmpliconSize": size, "Pairing": "designed", "Source": "reads",
                "ProbeDetected": None, "Minority": False, "ThreePrimePenalty": None, "ReadsSupporting": 5,
                "ReadsInformative": 10, "ContigDescription": None, "Contig": ""}
        base.update(kw)
        return base

    u = Unit("A", "s", "X", 288, 50.0)
    assert classify(Fake([row(290)]), u, 288)[0] == "reported"
    assert share_of(Fake([row(290), row(288, ReadsSupporting=7)]), u)[0] == 70.0
    assert classify(Fake([row(288, Minority=True)]), u, 288) == ("withheld", "minority")
    assert classify(Fake([row(288, ThreePrimePenalty=2)]), u, 288)[0] == "withheld (3')"
    assert classify(Fake([row(288, ProbeDetected=False)]), u, 288)[0] == "probe not detected"
    assert classify(Fake([row(400)]), u, 288) == ("not seen", "negative/none")
    assert classify(Fake([], status="failed"), u, 288)[0] == "failed"
    assert classify(Fake([], [weak | {"Sample": "s", "Assay": "X"}]), u, 288) == ("withheld", "WEAK_READ_SUPPORT")
    # reasons: a product of another size is not a reason; another assay's row is not; two-assays under its name is
    assert reason(Fake([row(400)]), u, 288) == ""
    assert reason(Fake([row(288, Assay="Y")]), u, 288) == ""
    assert reason(Fake([row(286, Assay="X+Y", Pairing="two-assays")]), u, 288) == "report row"
    other = Unit("A", "s", "X", 2918, 0.0)
    nop = [{"Sample": "s", "Assay": "X", "Oligo": "X-F"}]
    assert reason(Fake([], no_product=nop), other, 288) == "no_product (assay without a row)"
    assert reason(Fake([row(288)], no_product=nop), other, 288) == ""
    assert reason(Fake([], [closed | {"Sample": "s", "Assay": "X"}]), other, 288) == "ReadDetail names the size"
    assert reason(Fake([], no_product=nop), u, 288) == "no_product"
    ext = row(1000, Source="extension", ReadsSupporting=None, ReadsInformative=None,
              ContigDescription="FASTQ read-extension call: no read holds the product; 29 of 150 forward-seeded and "
              "56 of 150 reverse-seeded reads, extended through the reads baited in rounds (k=31), hold it; every "
              "350-base window held by at least 17 read pairs")
    s = share_of(Fake([ext]), Unit("C", "s", "X", 1000, 50.0))
    assert s[0] is None and s[3] == "no counts: extension F 29/150 R 56/150 window>=17 pairs closing 28%", s
    # a weak read product beside an extension call is withheld; a product without its probe's site is not
    beside = {"Status": "CALLED_BY_EXTENSION", "ReadDetail": "complete amplicon in 1 of 30 informative read(s) (3%), "
              "size(s) 288 bp; a read-level call needs at least 2 reads or read pairs and 30% of informative reads; "
              "reads extended through the reads baited in rounds hold a product of 1000 bp (26 of 28 forward-seeded "
              "and 24 of 62 reverse-seeded reads)"}
    assert withheld_sizes(beside) == [288]
    no_probe = {"Status": "WEAK_READ_SUPPORT", "ReadDetail": weak["ReadDetail"] + "; reads hold a product of 131 bp "
                "(5 of 5 informative read(s) (100%)), without an accepted site of its probe: not detected"}
    assert withheld_sizes(no_probe) == [288]
    assert classify(Fake([row(131, ProbeDetected=False)], [no_probe | {"Sample": "s", "Assay": "X"}]),
                    Unit("A", "s", "X", 131, 0.0), 288) == ("probe not detected", "")
    # units at other sizes: a product is the unit's only if its size is in the cluster (none near a truth unit)
    chained = Unit("A", "s", "X", 200, 0.0, members={200, 209, 218})
    assert classify(Fake([row(218)]), chained, 288)[0] == "reported"
    assert classify(Fake([row(227)]), chained, 288)[0] == "not seen"
    assert BENCH_SIZES[("ERR1949056", "arpA")] == 1177
    print("self-test passed")


def main(argv):
    if "--self-test" in argv:
        self_test()
        return
    out = argv[argv.index("--out") + 1]
    specs = [a for a in argv if "=" in a and ":" in a.split("=", 1)[1]]
    compares = [a.split("=", 1) for i, a in enumerate(argv) if i > 0 and argv[i - 1] == "--compare"]
    runs = []
    for spec in specs:
        label, rest = spec.split("=", 1)
        part, folder = rest.split(":", 1)
        if part not in ("A", "B", "C", "ext94"):
            sys.exit(f"unknown part {part!r} in {spec}")
        if any(run.label == label for run in runs):
            sys.exit(f"run label given twice: {label}")
        if not os.path.isfile(os.path.join(folder, "results.json")):
            sys.exit(f"no results.json in {folder} (a run that did not finish is reported as failed by hand)")
        runs.append(Run(label, part, folder))
    by_label = {run.label: run for run in runs}
    for new, base in compares:
        for label in (new, base):
            if label not in by_label:
                sys.exit(f"--compare names no run: {label}")
        if by_label[new].part != by_label[base].part:
            sys.exit(f"--compare {new}={base}: runs of different parts")
    units, sizes = build_units(runs)
    rows = score(runs, units, sizes)
    apart_rows = apart(runs)
    disagreements = agreement(runs, units, sizes)
    comparisons = {(new, base): compare(rows, by_label, new, base) for new, base in compares}
    os.makedirs(out, exist_ok=True)
    write_tsv(os.path.join(out, "units.tsv"), rows, COLUMNS)
    write_tsv(os.path.join(out, "apart.tsv"), apart_rows, ["run", "sample", "assay", "size", "pairing", "source",
                                                           "counts"])
    with open(os.path.join(out, "summary.md"), "w", encoding="utf-8") as handle:
        handle.write("\n".join(summary(runs, rows, apart_rows, disagreements, comparisons)) + "\n")
    print(f"{len(rows)} unit rows from {len(runs)} runs written to {out}")


if __name__ == "__main__":
    main(sys.argv)
