#!/usr/bin/env python3
"""Part R, shares_2026, set E: choose the E. coli strains and form the pairs, by the rules of SOURCE.md.

Reads only what the level 2 data set holds (its truth.tsv, Table S2, the run table) and the work folder of that
data set (assemblies, read sets, and the run of insilicoPCR 3.0.0 on the assemblies, used only to find where a
bench-positive product lies in its strain's assembly). The purity check is BBDuk on 31-mers, not insilicoPCR.

    python3 -I select_ecoli.py --work WORK --bbduk BBDUK_SH --out OUT_DIR

WORK is the level 2 work folder (assemblies/, reads/, out_assemblies/report.tsv). Writes, in OUT_DIR:
candidates_E.tsv (every read set of the study and why it is kept or refused), purity_E.tsv (every check the pairing looks at),
pairs_E.tsv (the pairs, their part and the assays each is about), sources_E.tsv (what build.py needs of each read set
used; sources.tsv is sources_E.tsv then the rows of sources_B.tsv). Deterministic: no random choice. A purity_E.tsv
already in OUT_DIR is taken as BBDuk's counts for the checks it lists (the same reads, the same 31-mers): delete it to
count again. It is rewritten with the checks the pairing looks at, in the order it looks at them.
"""
import argparse
import csv
import gzip
import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
LEVEL2 = os.path.join(HERE, "..", "..", "level2", "ecoli_beghain2018")
ASSAYS = ["arpA", "chuA", "yjaA", "TspE4C2"]
K = 31
MIN_DEPTH = 60          # rule (c)
MAJOR_DEPTH = 270       # amendment of 2026-12-06: the major of series (ii) gives 270x at 10%
MINOR_LENGTH = 144      # minors: the 2 x 144 read sets
MAJOR_LENGTH = 147      # majors: the 2 x 147 read sets, cut to 144 bases when mixed
MIN_PAIRS = 1_000_000   # series (i) takes 1,000,000 read pairs of a strain alone
PAIRS_PER_PART = 6


def tsv(path, skip=0):
    with open(path, newline="", encoding="utf-8") as handle:
        rows = list(csv.reader(handle, delimiter="\t"))
    return rows[skip:]


def read_fasta(path):
    seqs, name, parts = {}, None, []
    with open(path, encoding="utf-8") as handle:
        for line in handle:
            line = line.rstrip("\n")
            if line.startswith(">"):
                if name is not None:
                    seqs[name] = "".join(parts)
                name, parts = line[1:].split()[0], []
            else:
                parts.append(line.strip().upper())
    if name is not None:
        seqs[name] = "".join(parts)
    return seqs


COMPLEMENT = str.maketrans("ACGT", "TGCA")


def canonical_kmers(seq):
    out = set()
    for i in range(len(seq) - K + 1):
        kmer = seq[i:i + K]
        if set(kmer) <= set("ACGT"):
            rc = kmer.translate(COMPLEMENT)[::-1]
            out.add(min(kmer, rc))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    ap.add_argument("--bbduk", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--threads", type=int, default=16)
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)

    # The bench: the four quadruplex reactions of each run (level 2 truth.tsv).
    bench = {}
    strain_of = {}
    for run, assay, strain, kind, call in tsv(os.path.join(LEVEL2, "truth.tsv"), 1):
        if kind == "quadruplex":
            bench.setdefault(run, {})[assay] = call == "positive"
            strain_of[run] = strain
    # Table S2: the phylogroup at the bench (column 6) and by Mash (column 10).
    groups = {}
    for row in tsv(os.path.join(LEVEL2, "source", "table_s2_strains.tsv"), 4):
        if len(row) >= 10 and row[0].strip():
            groups[row[0].replace("#", "").strip()] = (row[5].strip(), row[9].strip())
    # The run table: read pairs and bases.
    runs = {}
    md5 = {}
    for row in tsv(os.path.join(LEVEL2, "source", "PRJEB20550_runs.tsv"), 1):
        runs[row[0]] = (int(row[6]), int(row[7]))
        md5[row[0]] = row[9]
    # Where each bench-positive product lies in its strain's assembly (insilicoPCR 3.0.0 on the assemblies).
    located = {}
    for row in csv.DictReader(open(os.path.join(args.work, "out_assemblies", "report.tsv"), encoding="utf-8"),
                              delimiter="\t"):
        located.setdefault((row["Sample"], row["Assay"]), []).append(row)

    assemblies = {}

    def assembly(run):
        if run not in assemblies:
            assemblies[run] = read_fasta(os.path.join(args.work, "assemblies", run + ".fasta"))
        return assemblies[run]

    candidates = []
    rows_out = []
    for run in sorted(bench):
        pairs, bases = runs[run]
        length = round(bases / pairs / 2)
        genome = sum(len(s) for s in assembly(run).values())
        depth = bases / genome
        strain = strain_of[run]
        bench_group, mash_group = groups.get(strain, ("", ""))
        why = ""
        role = ""
        if length == MINOR_LENGTH:
            role = "minor"
        elif length == MAJOR_LENGTH:
            role = "major"
        if not role:
            why = "reads of 2 x %d (minors are 2 x %d, majors 2 x %d)" % (length, MINOR_LENGTH, MAJOR_LENGTH)
        elif not bench_group or bench_group != mash_group:
            why = "phylogroup at the bench (%s) and by Mash (%s) differ" % (bench_group or "-", mash_group or "-")
        elif depth < MIN_DEPTH:
            why = "depth %.0fx, under %dx" % (depth, MIN_DEPTH)
        elif pairs < MIN_PAIRS:
            why = "%d read pairs, under %d" % (pairs, MIN_PAIRS)
        elif role == "major" and depth < MAJOR_DEPTH:
            why = "depth %.0fx, under the %dx a major needs" % (depth, MAJOR_DEPTH)
        else:
            for assay in ASSAYS:
                if bench[run][assay] and len(located.get((run, assay), [])) != 1:
                    why = "%s: positive at the bench, %d products in its assembly" % (
                        assay, len(located.get((run, assay), [])))
                    break
        rows_out.append([run, strain, role, length, pairs, round(depth), bench_group, mash_group,
                         "".join("+" if bench[run][a] else "-" for a in ASSAYS), "kept" if not why else "refused",
                         why])
        if not why:
            candidates.append(run)
    with open(os.path.join(args.out, "candidates_E.tsv"), "w", encoding="utf-8") as handle:
        handle.write("run\tstrain\trole\tread_length\tread_pairs\tdepth\tgroup_bench\tgroup_mash\t"
                     "quadruplex_%s\tstatus\twhy\n" % "_".join(ASSAYS))
        for row in rows_out:
            handle.write("\t".join(map(str, row)) + "\n")

    def product(run, assay):
        row = located[(run, assay)][0]
        start, end = (int(x) for x in row["GenomeLocation"].split("-"))
        return assembly(run)[row["Contig"]][start - 1:end]

    other_kmers = {}

    def kmers_of_assembly(run):
        if run not in other_kmers:
            out = set()
            for seq in assembly(run).values():
                out |= canonical_kmers(seq)
            other_kmers[run] = out
        return other_kmers[run]

    checked = {}
    consulted = []                     # the checks the pairing below looks at, in that order
    cache = os.path.join(args.out, "purity_E.tsv")
    if os.path.exists(cache):          # BBDuk's counts of an earlier run: the same reads, the same 31-mers
        for holder, other, assay, n, hits in tsv(cache, 1):
            checked[(holder, other, assay)] = (int(n), int(hits))

    def pure(holder, other, assay):
        """(distinguishing 31-mers, BBDuk's count of reads of `other` holding two of them: both reads of a pair are
        flagged when either holds them, so it is twice the read pairs); -1 when there are none to look for."""
        key = (holder, other, assay)
        if key not in consulted:
            consulted.append(key)
        if key in checked:
            return checked[key]
        distinguishing = canonical_kmers(product(holder, assay)) - kmers_of_assembly(other)
        if not distinguishing:
            checked[key] = (0, -1)
        else:
            with tempfile.TemporaryDirectory() as tmp:
                ref = os.path.join(tmp, "kmers.fa")
                with open(ref, "w") as handle:
                    for i, kmer in enumerate(sorted(distinguishing)):
                        handle.write(">k%d\n%s\n" % (i, kmer))
                reads = os.path.join(args.work, "reads", other)
                stats = os.path.join(tmp, "stats.txt")
                result = subprocess.run(
                    [args.bbduk, "in=%s_1.fastq.gz" % reads, "in2=%s_2.fastq.gz" % reads, "ref=" + ref,
                     "k=%d" % K, "mm=f", "rcomp=t", "minkmerhits=2", "stats=" + stats, "threads=%d" % args.threads,
                     "-Xmx8g"], capture_output=True, text=True)
                if result.returncode != 0:
                    sys.exit("bbduk failed on %s:\n%s" % (other, result.stderr[-2000:]))
                matched = None
                for line in result.stderr.splitlines():
                    if line.startswith("Contaminants:"):
                        matched = int(line.split()[1])   # reads: twice the read pairs (both mates flagged)
                if matched is None:
                    sys.exit("bbduk printed no count of matched reads for %s" % other)
            checked[key] = (len(distinguishing), matched)
        return checked[key]

    minors = [r for r in candidates if rows_out[[x[0] for x in rows_out].index(r)][2] == "minor"]
    majors = [r for r in candidates if rows_out[[x[0] for x in rows_out].index(r)][2] == "major"]
    used = set()
    pairs_out = []
    parts = ["settle", "judge"]
    count = {"settle": 0, "judge": 0}
    for minor in minors:
        if all(n >= PAIRS_PER_PART for n in count.values()):
            break
        for major in majors:
            if major in used:
                continue
            minor_only = [a for a in ASSAYS if bench[minor][a] and not bench[major][a]]
            major_only = [a for a in ASSAYS if bench[major][a] and not bench[minor][a]]
            if not minor_only:
                continue
            about, refused = [], []
            for assay in minor_only:
                n, hits = pure(minor, major, assay)
                (about if hits == 0 else refused).append((assay, "minor-only", n, hits))
            if refused:
                continue          # rule (b): the major's reads hold a product of the minor's
            for assay in major_only:
                n, hits = pure(major, minor, assay)
                (about if hits == 0 else refused).append((assay, "major-only", n, hits))
            if refused:
                continue          # rule (b): the minor's reads hold a product of this major's
            part = parts[len(pairs_out) % 2]
            if count[part] >= PAIRS_PER_PART:
                continue
            count[part] += 1
            used.add(major)
            pairs_out.append(["E%02d" % (len(pairs_out) + 1), part, minor, strain_of[minor], major,
                              strain_of[major],
                              ",".join("%s(%s)" % (a, k) for a, k, _, _ in about)])
            break
    with open(os.path.join(args.out, "purity_E.tsv"), "w", encoding="utf-8") as handle:
        handle.write("holder\tother\tassay\tdistinguishing_31mers\treads_of_other_with_two\n")
        for key in consulted:
            handle.write("\t".join(map(str, key + checked[key])) + "\n")
    with open(os.path.join(args.out, "pairs_E.tsv"), "w", encoding="utf-8") as handle:
        handle.write("pair\tpart\tminor_run\tminor_strain\tmajor_run\tmajor_strain\tabout\n")
        for row in pairs_out:
            handle.write("\t".join(row) + "\n")
    # What build.py needs of each read set used: read pairs, read length (the run table's mean: 144 for the minors;
    # 147 for the majors, whose first reads are 144 bases and second 150, so the cut is 144), the genome (its
    # assembly's length), the depth and ENA's md5.
    with open(os.path.join(args.out, "sources_E.tsv"), "w", encoding="utf-8") as handle:
        handle.write("run\tset\tstrain_or_species\trole\tpairs\tread_length\tgenome\tdepth\tfastq_md5\n")
        for row in pairs_out:
            for run, role in ((row[2], "minor"), (row[4], "major")):
                pairs, bases = runs[run]
                genome = sum(len(s) for s in assembly(run).values())
                handle.write("\t".join(map(str, (run, "E", strain_of[run], role, pairs, round(bases / pairs / 2),
                                                  genome, round(bases / genome), md5[run]))) + "\n")
    print("%d candidates (%d minors, %d majors); %d pairs: %s" % (
        len(candidates), len(minors), len(majors), len(pairs_out), count))


if __name__ == "__main__":
    main()
