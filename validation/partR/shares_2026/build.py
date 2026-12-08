#!/usr/bin/env python3
"""Part R, shares_2026: the mixtures of real read sets at known shares (Phase 0, part A).

    python3 -I build.py                       # design.tsv and truth.tsv beside this script, from pairs_*.tsv
    python3 -I build.py WORK --ecoli-reads DIR --brucella-reads DIR [--jobs 4]
                                              # also the mixtures, in WORK/input, and WORK/mixtures.sha256

Reads pairs_E.tsv and pairs_B.tsv (written by select_ecoli.py and select_brucella.py, kept here) and
sources.tsv (each read set: read pairs, read length, genome length from its assembly).

Two series for each pair (SOURCE.md):
- T, total fixed: 1,000,000 read pairs, the minor at 100, 70, 50, 30, 20, 10, 5, 2 and 1%, and the major alone;
- D, the minor's depth fixed: the minor at 30 times its genome, the major added to make 70, 50, 30, 20 and 10%,
  and the minor alone at that depth.

Sampling as in mixtures_2026: each read set has one fixed order of its read pairs, random.Random("<SEED>:<run>"),
"n pairs of a run" is the first n of it, so no read is used twice in a sample. A sample's pairs are written in an
order shuffled by random.Random("<SEED>:<sample>"). Both read sets of a pair are cut to the shorter of their two
longest reads. The shares are shares of read pairs; where reads were trimmed to uneven lengths (set B) a share of
bases differs, and where the two genomes differ in length a share of the locus's coverage differs too, so the
build also writes WORK/bases.tsv: the bases of each sample from each strain, the minor's share of the bases, its
depth, and its share of the depth (its depth over the sum of the two strains' depths, the genome being the
assembly's length).
"""
import argparse
import array
import csv
import gzip
import hashlib
import multiprocessing
import os
import random

HERE = os.path.dirname(os.path.abspath(__file__))
SEED = 20261207
TOTAL = 1_000_000
SHARES_T = [100, 70, 50, 30, 20, 10, 5, 2, 1, 0]
SHARES_D = [100, 70, 50, 30, 20, 10]
DEPTH_D = 30
ASSAYS = {"E": ["arpA", "chuA", "yjaA", "TspE4C2"], "B": ["Bru_genus", "BA", "BM_10", "BS"]}
BRUCELLA = {"Brucella abortus": {"Bru_genus", "BA"}, "Brucella melitensis": {"Bru_genus", "BM_10"},
            "Brucella suis": {"Bru_genus", "BS"}}
ECOLI = os.path.join(HERE, "..", "..", "level2", "ecoli_beghain2018", "truth.tsv")
# Units left out of the scoring before any run, and why (SOURCE.md, "The third species").
NOT_SCORED = {("B02-D010", "BM_10"): "the major's reads hold 2 read pairs of the BM_10 product (purity_third_B.tsv)"}


def read_tsv(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def write_tsv(path, fields, rows):
    with open(path, "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fields, delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def pairs():
    out = []
    for set_name in ("E", "B"):
        for row in read_tsv(os.path.join(HERE, "pairs_%s.tsv" % set_name)):
            row["set"] = set_name
            out.append(row)
    return out


def design():
    sources = {row["run"]: row for row in read_tsv(os.path.join(HERE, "sources.tsv"))}
    bench = {(r["sample"], r["assay"]): r["lab_call"] == "positive" for r in read_tsv(ECOLI)}

    def has(run, assay, set_name, species):
        if set_name == "E":
            return bench[(run, assay)]
        return assay in BRUCELLA[species]

    samples, truth = [], []
    for pair in pairs():
        set_name = pair["set"]
        minor, major = pair["minor_run"], pair["major_run"]
        species = {minor: pair.get("minor_species", ""), major: pair.get("major_species", "")}
        cut = min(int(sources[minor]["read_length"]), int(sources[major]["read_length"]))
        n_minor_d = round(DEPTH_D * int(sources[minor]["genome"]) / (2 * cut))
        plans = [("T", s, round(TOTAL * s / 100), TOTAL - round(TOTAL * s / 100)) for s in SHARES_T]
        plans += [("D", s, n_minor_d, round(n_minor_d * (100 - s) / s)) for s in SHARES_D]
        for series, share, n_minor, n_major in plans:
            for run, n in ((minor, n_minor), (major, n_major)):
                if n > int(sources[run]["pairs"]):
                    raise SystemExit("%s %s%d: %d pairs of %s wanted, it has %s" % (
                        pair["pair"], series, share, n, run, sources[run]["pairs"]))
            sample = "%s-%s%03d" % (pair["pair"], series, share)
            samples.append({"sample": sample, "set": set_name, "pair": pair["pair"], "part": pair["part"],
                            "series": series, "share_minor": share, "minor_run": minor, "minor_pairs": n_minor,
                            "major_run": major, "major_pairs": n_major, "cut": cut})
            for assay in ASSAYS[set_name]:
                in_minor, in_major = has(minor, assay, set_name, species[minor]), has(major, assay, set_name,
                                                                                       species[major])
                role = {(True, True): "both", (True, False): "minor-only", (False, True): "major-only",
                        (False, False): "neither"}[(in_minor, in_major)]
                share_true = (n_minor * in_minor + n_major * in_major) * 100.0 / (n_minor + n_major)
                truth.append({"sample": sample, "assay": assay, "set": set_name, "pair": pair["pair"],
                              "part": pair["part"], "series": series, "share_minor": share, "role": role,
                              "true_share": ("%.2f" % share_true).rstrip("0").rstrip("."),
                              "present": "yes" if share_true > 0 else "no",
                              "scored": "no: " + NOT_SCORED[(sample, assay)] if (sample, assay) in NOT_SCORED
                              else "yes"})
    write_tsv(os.path.join(HERE, "design.tsv"), list(samples[0]), samples)
    write_tsv(os.path.join(HERE, "truth.tsv"), list(truth[0]), truth)
    return sources, samples


def load(paths, run, n_pairs, keep, cut):
    """The first `keep` read pairs of the run's fixed order, cut to `cut` bases, in that order."""
    order = list(range(n_pairs))
    random.Random("%d:%s" % (SEED, run)).shuffle(order)
    rank = array.array("I", bytes(4 * n_pairs))
    for position, index in enumerate(order):
        rank[index] = position
    del order
    kept = [None] * keep
    index = 0
    with gzip.open(paths[0], "rb") as one, gzip.open(paths[1], "rb") as two:
        while True:
            first = [one.readline() for _ in range(4)]
            second = [two.readline() for _ in range(4)]
            if not first[0]:
                assert not second[0], "the two files of %s differ in length" % run
                break
            if rank[index] < keep:
                for record in (first, second):
                    record[1] = record[1].rstrip(b"\n")[:cut] + b"\n"
                    record[3] = record[3].rstrip(b"\n")[:cut] + b"\n"
                kept[rank[index]] = (b"".join(first), b"".join(second))
            index += 1
    assert index == n_pairs, "%s: %d read pairs, sources.tsv says %d" % (run, index, n_pairs)
    return kept


def build_pair(job):
    work, pair, rows, sources, folders = job
    folder = os.path.join(work, "input")
    need = {}
    for row in rows:
        for role in ("minor", "major"):
            run = row[role + "_run"]
            need[run] = max(need.get(run, 0), int(row[role + "_pairs"]))
    cut = int(rows[0]["cut"])
    reads = {}
    for run, keep in need.items():
        base = os.path.join(folders[sources[run]["set"]], run)
        if not os.path.exists(base + "_1.fastq.gz"):
            base = os.path.join(folders[sources[run]["set"]], run, run)
        reads[run] = load((base + "_1.fastq.gz", base + "_2.fastq.gz"), run, int(sources[run]["pairs"]), keep, cut)
    sums, bases = [], []
    prefix = {}
    for run, kept in reads.items():         # bases of the first n pairs of each run, after the cut
        total, sums_of = 0, [0]
        for first, second in kept:
            total += len(first.split(b"\n")[1]) + len(second.split(b"\n")[1])
            sums_of.append(total)
        prefix[run] = sums_of
    for row in rows:
        minor_bases = prefix[row["minor_run"]][int(row["minor_pairs"])]
        major_bases = prefix[row["major_run"]][int(row["major_pairs"])]
        minor_depth = minor_bases / int(sources[row["minor_run"]]["genome"])
        major_depth = major_bases / int(sources[row["major_run"]]["genome"])
        bases.append("%s\t%d\t%d\t%.4f\t%.2f\t%.4f" % (
            row["sample"], minor_bases, major_bases, 100.0 * minor_bases / (minor_bases + major_bases),
            minor_depth, 100.0 * minor_depth / (minor_depth + major_depth)))
        records = (reads[row["minor_run"]][:int(row["minor_pairs"])]
                   + reads[row["major_run"]][:int(row["major_pairs"])])
        order = list(range(len(records)))
        random.Random("%d:%s" % (SEED, row["sample"])).shuffle(order)
        for mate in (0, 1):
            name = "%s_%d.fastq.gz" % (row["sample"], mate + 1)
            digest = hashlib.sha256()
            with open(os.path.join(folder, name + ".part"), "wb") as raw, \
                    gzip.GzipFile(filename="", mode="wb", fileobj=raw, compresslevel=1, mtime=0) as handle:
                for start in range(0, len(order), 20000):
                    block = b"".join(records[i][mate] for i in order[start:start + 20000])
                    digest.update(block)
                    handle.write(block)
            os.replace(os.path.join(folder, name + ".part"), os.path.join(folder, name))
            sums.append("%s  %s (uncompressed)" % (digest.hexdigest(), name))
    return sums, bases


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("work", nargs="?")
    ap.add_argument("--ecoli-reads")
    ap.add_argument("--brucella-reads")
    ap.add_argument("--jobs", type=int, default=4)
    args = ap.parse_args()
    sources, samples = design()
    print("%d samples designed" % len(samples))
    if not args.work:
        return
    os.makedirs(os.path.join(args.work, "input"), exist_ok=True)
    folders = {"E": args.ecoli_reads, "B": args.brucella_reads}
    by_pair = {}
    for row in samples:
        by_pair.setdefault(row["pair"], []).append(row)
    jobs = [(args.work, pair, rows, sources, folders) for pair, rows in by_pair.items()]
    sums, bases = [], []
    with multiprocessing.Pool(args.jobs) as workers:
        for pair_sums, pair_bases in workers.imap(build_pair, jobs):
            sums += pair_sums
            bases += pair_bases
    with open(os.path.join(args.work, "mixtures.sha256"), "w", encoding="utf-8") as handle:
        handle.write("\n".join(sorted(sums, key=lambda s: s.split()[1])) + "\n")
    with open(os.path.join(args.work, "bases.tsv"), "w", encoding="utf-8") as handle:
        handle.write("sample\tminor_bases\tmajor_bases\tbase_share_minor\tminor_depth\tdepth_share_minor\n")
        handle.write("\n".join(sorted(bases)) + "\n")
    print("%d samples written to %s" % (len(samples), os.path.join(args.work, "input")))


if __name__ == "__main__":
    main()
