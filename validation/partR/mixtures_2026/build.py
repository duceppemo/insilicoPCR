#!/usr/bin/env python3
"""Part R, read mixtures at known shares: the design, what each mixture holds, and the mixtures themselves.

    python3 -I validation/partR/mixtures_2026/build.py
        writes design.tsv and truth.tsv beside this script (no reads needed)

    python3 -I validation/partR/mixtures_2026/build.py <work folder> --ecoli-reads <folder> --brucella-reads <folder>
                                                       [--jobs 8] [--only E|B]
        also writes the mixtures: <work>/E/input and <work>/B/input (<sample>_1.fastq.gz, <sample>_2.fastq.gz),
        the two primer files, and <work>/mixtures.sha256 (of each file's content, uncompressed)

Reads pairs.tsv (the strain pairs), sources.tsv (the read sets, with their number of read pairs), the bench
table of level2/ecoli_beghain2018 and the committed record of that data set (what rejects an assay in a strain
that does not have it).

Sampling. Every read set gets one fixed order of its read pairs: the list 0..N-1 shuffled by
random.Random("<SEED>:<run>"). "n pairs of a run" is always the first n of that order, so the 1% of a strain is
within its 2%, and so on. A mixture of total T at a share s holds round(T*s/100) pairs of the minor and the rest
of the major, written in an order shuffled by random.Random("<SEED>:<sample>").
"""
import argparse
import array
import csv
import gzip
import hashlib
import multiprocessing
import os
import random
import shutil

HERE = os.path.dirname(os.path.abspath(__file__))
SEED = 20261202
SHARES = [50, 30, 20, 10, 5, 2, 1]                 # % of the read pairs that are the minor's
ASSAYS = {"E": ["arpA", "chuA", "yjaA", "TspE4C2"], "B": ["Bru_genus", "BA", "BM_10", "BS"]}
BRUCELLA = {"Brucella abortus": {"Bru_genus", "BA"}, "Brucella melitensis": {"Bru_genus", "BM_10"},
            "Brucella suis": {"Bru_genus", "BS"}}
CASE = "SRR642185"                                 # run whole, described, not scored
ECOLI = os.path.join(HERE, "..", "..", "level2", "ecoli_beghain2018", "truth.tsv")
RECORD = os.path.join(HERE, "..", "..", "results", "2026-12-02_v3.0.0_ecoli_beghain2018")


def read_tsv(path):
    with open(path, encoding="utf-8", newline="") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def write_tsv(path, fields, rows):
    with open(path, "w", encoding="utf-8", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=fields, delimiter="\t", lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def pure_name(run, cut):
    return "pure-%s%s" % (run, ("-cut%s" % cut) if cut else "")


def kind_of(rejected):
    """How a strain without the product rejects the assay, from the record's run on its assembly."""
    oligos = rejected.split()
    if len(oligos) >= 2:
        return "none-accepted"                     # neither primer has a site the rules accept
    return "one-refused-" + oligos[0].split(":")[1]      # the other primer has one: 3prime or tm


def design():
    sources = {row["run"]: row for row in read_tsv(os.path.join(HERE, "sources.tsv"))}
    pairs = read_tsv(os.path.join(HERE, "pairs.tsv"))
    bench = {}
    for row in read_tsv(ECOLI):
        bench[(row["sample"], row["assay"])] = row["lab_call"] == "positive"
    rejected = {}
    for label in ("assemblies", "reads"):
        for row in read_tsv(os.path.join(RECORD, "pairs_%s_primary.tsv" % label)):
            rejected[(label, row["sample"], row["assay"])] = row["rejected"]
            assert row["assay"] not in ASSAYS["E"] or row["sample"] not in sources or row["outcome"].startswith("agree"), row

    def has(run, assay, set_name):
        if set_name == "E":
            return bench[(run, assay)]
        return assay in BRUCELLA[sources[run]["strain_or_species"]]

    samples, truth, done = [], [], set()

    def add(sample, pair, share, major, minor, n_major, n_minor):
        set_name = pair["set"]
        samples.append({"sample": sample, "set": set_name, "pair": pair["pair"], "part": pair["part"],
                        "share_minor": share, "total_pairs": n_major + n_minor,
                        "major_run": major or "", "major_pairs": n_major, "major_cut": pair["major_cut"] if major else "",
                        "minor_run": minor or "", "minor_pairs": n_minor, "minor_cut": pair["minor_cut"] if minor else ""})
        for assay in ASSAYS[set_name]:
            in_major = bool(major) and has(major, assay, set_name)
            in_minor = bool(minor) and has(minor, assay, set_name)
            true_share = (n_major * in_major + n_minor * in_minor) * 100.0 / (n_major + n_minor)
            # the assay's place in the pair, whatever the sample: from the two strains of the pair
            pair_major, pair_minor = has(pair["major_run"], assay, set_name), has(pair["minor_run"], assay, set_name)
            role = {(True, True): "both", (False, True): "minor-only", (True, False): "major-only",
                    (False, False): "neither"}[(pair_major, pair_minor)]
            kind, by_assembly, by_reads = "", "", ""
            if role in ("minor-only", "major-only"):
                without = pair["major_run"] if role == "minor-only" else pair["minor_run"]
                if set_name == "E":
                    by_assembly = rejected[("assemblies", without, assay)]
                    by_reads = rejected[("reads", without, assay)]
                    kind = kind_of(by_assembly)
                else:
                    kind = "other-species"         # level 3 record: refused by the 3' rule alone
            truth.append({"sample": sample, "assay": assay, "set": set_name, "pair": pair["pair"], "part": pair["part"],
                          "share_minor": share, "role": role, "kind": kind,
                          "true_share": ("%.1f" % true_share).rstrip("0").rstrip("."),
                          "present": "yes" if true_share > 0 else "no",
                          "without_rejected_assembly": by_assembly, "without_rejected_reads": by_reads})

    for pair in pairs:
        total = int(pair["total_pairs"])
        for run, cut in ((pair["major_run"], pair["major_cut"]), (pair["minor_run"], pair["minor_cut"])):
            assert int(sources[run]["pairs"]) >= total, run
            name = pure_name(run, cut)
            if name not in done:                   # a pure set is written once, with the first pair that uses it
                done.add(name)
                as_major = run == pair["major_run"]
                add(name, pair, 0 if as_major else 100, run if as_major else None, None if as_major else run,
                    total if as_major else 0, 0 if as_major else total)
        for share in SHARES:
            n_minor = round(total * share / 100)
            add("%s-minor%02d" % (pair["pair"], share), pair, share, pair["major_run"], pair["minor_run"],
                total - n_minor, n_minor)
    return sources, pairs, samples, truth


def load(path_1, path_2, run, n_pairs, keep, cut):
    """The first `keep` read pairs of the run's fixed order, as a list in that order."""
    order = list(range(n_pairs))
    random.Random("%d:%s" % (SEED, run)).shuffle(order)
    rank = array.array("I", bytes(4 * n_pairs))
    for position, index in enumerate(order):
        rank[index] = position
    del order
    kept = [None] * keep
    index = 0
    with gzip.open(path_1, "rb") as one, gzip.open(path_2, "rb") as two:
        while True:
            record_1 = [one.readline() for _ in range(4)]
            record_2 = [two.readline() for _ in range(4)]
            if not record_1[0]:
                assert not record_2[0], "the two files of %s differ in length" % run
                break
            if rank[index] < keep:
                if cut:
                    for record in (record_1, record_2):
                        record[1] = record[1].rstrip(b"\n")[:cut] + b"\n"
                        record[3] = record[3].rstrip(b"\n")[:cut] + b"\n"
                kept[rank[index]] = (b"".join(record_1), b"".join(record_2))
            index += 1
    assert index == n_pairs, "%s: %d read pairs, sources.tsv says %d" % (run, index, n_pairs)
    return kept


def write(folder, sample, records):
    order = list(range(len(records)))
    random.Random("%d:%s" % (SEED, sample)).shuffle(order)
    sums = []
    for mate in (0, 1):
        name = "%s_%d.fastq.gz" % (sample, mate + 1)
        digest = hashlib.sha256()
        with open(os.path.join(folder, name), "wb") as raw, \
                gzip.GzipFile(filename="", mode="wb", fileobj=raw, compresslevel=1, mtime=0) as handle:
            for start in range(0, len(order), 20000):
                block = b"".join(records[i][mate] for i in order[start:start + 20000])
                digest.update(block)
                handle.write(block)
        sums.append("%s  %s (uncompressed)" % (digest.hexdigest(), name))
    return sums


def build_pair(job):
    pair, mine, folder, files = job
    total = int(pair["total_pairs"])
    cut = {"major": int(pair["major_cut"] or 0), "minor": int(pair["minor_cut"] or 0)}
    reads = {}
    for side in ("major", "minor"):
        run = pair[side + "_run"]
        reads[side] = load(files[run][0], files[run][1], run, files[run][2], total, cut[side])
    sums = []
    for sample in mine:
        records = reads["major"][:int(sample["major_pairs"])] if sample["major_run"] else []
        records = records + (reads["minor"][:int(sample["minor_pairs"])] if sample["minor_run"] else [])
        assert len(records) == int(sample["total_pairs"]), sample
        sums += write(folder, sample["sample"], records)
    return sums


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("work", nargs="?")
    parser.add_argument("--ecoli-reads")
    parser.add_argument("--brucella-reads")
    parser.add_argument("--jobs", type=int, default=8)
    parser.add_argument("--only", choices=["E", "B"])
    args = parser.parse_args()

    sources, pairs, samples, truth = design()
    write_tsv(os.path.join(HERE, "design.tsv"), list(samples[0]), samples)
    write_tsv(os.path.join(HERE, "truth.tsv"), list(truth[0]), truth)
    print(len(samples), "samples,", len(truth), "pairs of a sample and an assay")
    if not args.work:
        return

    folders = {"E": args.ecoli_reads, "B": args.brucella_reads}
    files = {run: (os.path.join(folders[row["set"]], run + "_1.fastq.gz"),
                   os.path.join(folders[row["set"]], run + "_2.fastq.gz"), int(row["pairs"]))
             for run, row in sources.items() if folders[row["set"]]}
    jobs = []
    for set_name in ("E", "B"):
        if args.only and args.only != set_name or not folders[set_name]:
            continue
        folder = os.path.join(args.work, set_name, "input")
        os.makedirs(folder, exist_ok=True)
        shutil.copy(os.path.join(HERE, "primers_%s.fasta" % {"E": "ecoli", "B": "brucella"}[set_name]),
                    os.path.join(args.work, set_name, "primers.fasta"))
        for pair in pairs:
            if pair["set"] == set_name:
                jobs.append((pair, [s for s in samples if s["pair"] == pair["pair"]], folder, files))
        if set_name == "B":                        # the described case, whole
            for mate in ("1", "2"):
                link = os.path.join(folder, "case-%s_%s.fastq.gz" % (CASE, mate))
                if not os.path.lexists(link):
                    os.symlink(os.path.join(folders["B"], "%s_%s.fastq.gz" % (CASE, mate)), link)
    with multiprocessing.Pool(args.jobs) as pool:
        sums = [line for lines in pool.map(build_pair, jobs, chunksize=1) for line in lines]
    with open(os.path.join(args.work, "mixtures%s.sha256" % ("_" + args.only if args.only else "")), "w") as handle:
        handle.write("\n".join(sorted(sums, key=lambda line: line.split()[1])) + "\n")
    print(len(sums), "files written")


if __name__ == "__main__":
    main()
