#!/usr/bin/env python3
"""Part R, shares_2026, set B: choose the Brucella read sets and form the pairs, by the rules of SOURCE.md.

    python3 -I select_brucella.py --work WORK --app RUN_INSILICOPCR_SH --brucellaid BRUCELLAID --skesa SKESA \\
        --bbduk BBDUK_SH --out OUT_DIR

Candidates: the paired Illumina WGS read sets of ENA under B. abortus, B. melitensis and B. suis, with reads of
at least 240 bases on average and at least 60 times the genome (3.3 Mb), in run accession order. The query is made
once and kept as ena_snapshot_B.tsv in OUT_DIR (later runs read the snapshot). Each candidate is looked at only when
a pair needs it, in this order, each step kept in WORK/<run>/ so a run can be resumed:

1. its two FASTQ files from ENA, checked against ENA's md5;
2. BrucellaID (Mash distance to 429 references, MLST): the species must be the one the read set is filed under
   (rule a);
3. its SKESA assembly, and insilicoPCR on that assembly (the Hoover panel at ta=62), used only to find where the
   product of its own species' assay lies: exactly one, and no product of another species' assay;
4. the purity check with the strain it is paired with (BBDuk, 31-mers; rule b).

Pairs (minor, major), filled kind by kind, the settle pair of a kind before its judge pair:
B. suis in B. abortus, B. suis in B. melitensis, B. abortus in B. melitensis, B. melitensis in B. abortus.
A major has at least 270 times its genome (amendment of 2026-12-06), and enough read pairs for series D at 10% with
its minor once both are cut to the pair's shorter read (build.py); a major short of them for one minor can still be
paired with another, and candidates_B.tsv says for which minors it was short. Writes candidates_B.tsv, purity_B.tsv
and pairs_B.tsv in OUT_DIR, sources_B.tsv (what build.py needs of each read set used), and purity_third_B.tsv: for the record, each read set of a pair checked for the product
of the third species.
"""
import argparse
import csv
import gzip
import hashlib
import json
import os
import subprocess
import sys
import tempfile
import urllib.parse
import urllib.request

GENOME = 3.3e6
MIN_LENGTH = 240
MIN_DEPTH = 60
MAJOR_DEPTH = 270             # before the cut; the pair's own need is checked at its cut (DEPTH_D, LOWEST_D)
DEPTH_D = 30                  # build.py: series D, the minor at 30 times its genome
LOWEST_D = 10                 # build.py: series D's lowest share of the minor, in %
MIN_PAIRS_BASES = 1_000_000   # series (i): 1,000,000 read pairs of a strain alone
K = 31
TAXA = {"Brucella abortus": 235, "Brucella melitensis": 29459, "Brucella suis": 29461}
ASSAY = {"Brucella abortus": "BA", "Brucella melitensis": "BM_10", "Brucella suis": "BS"}
KINDS = [("Brucella suis", "Brucella abortus"), ("Brucella suis", "Brucella melitensis"),
         ("Brucella abortus", "Brucella melitensis"), ("Brucella melitensis", "Brucella abortus")]
PARTS = ["settle", "judge"]
HERE = os.path.dirname(os.path.abspath(__file__))
PRIMERS = os.path.join(HERE, "..", "mixtures_2026", "primers_brucella.fasta")
FIELDS = ["run_accession", "scientific_name", "instrument_model", "read_count", "base_count", "fastq_ftp",
          "fastq_md5", "fastq_bytes", "first_public"]


def log(*words):
    print(*words, file=sys.stderr, flush=True)


def snapshot(out):
    path = os.path.join(out, "ena_snapshot_B.tsv")
    if not os.path.exists(path):
        rows = []
        for name, tax in TAXA.items():
            query = ('tax_eq(%d) AND library_strategy="WGS" AND library_layout="PAIRED" '
                     'AND instrument_platform="ILLUMINA"' % tax)
            url = "https://www.ebi.ac.uk/ena/portal/api/search?" + urllib.parse.urlencode(
                {"result": "read_run", "query": query, "fields": ",".join(FIELDS), "format": "json", "limit": 0})
            with urllib.request.urlopen(url, timeout=600) as response:
                for row in json.load(response):
                    row["filed_under"] = name
                    rows.append(row)
        with open(path + ".part", "w", encoding="utf-8") as handle:
            handle.write("\t".join(FIELDS + ["filed_under"]) + "\n")
            for row in sorted(rows, key=lambda r: r["run_accession"]):
                handle.write("\t".join(str(row.get(f, "")) for f in FIELDS + ["filed_under"]) + "\n")
        os.replace(path + ".part", path)
    with open(path, encoding="utf-8") as handle:
        return list(csv.DictReader(handle, delimiter="\t"))


def accession_order(row):
    """A run accession's place in run accession order: its letters, then its number as a number."""
    accession = row["run_accession"]
    digits = accession.lstrip("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
    return accession[:len(accession) - len(digits)], int(digits)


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
            out.add(min(kmer, kmer.translate(COMPLEMENT)[::-1]))
    return out


def md5(path):
    digest = hashlib.md5()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


class Candidates:
    def __init__(self, args):
        self.args = args
        self.status = {}     # run -> (kept?, why, details)
        self.kmers = {}

    def folder(self, run):
        path = os.path.join(self.args.work, run)
        os.makedirs(path, exist_ok=True)
        return path

    def reads(self, run):
        return [os.path.join(self.folder(run), "%s_%d.fastq.gz" % (run, i)) for i in (1, 2)]

    def fetch(self, row):
        run = row["run_accession"]
        urls, sums = row["fastq_ftp"].split(";"), row["fastq_md5"].split(";")
        if len(urls) != 2:
            return "ENA lists %d FASTQ files, not two" % len(urls)
        for url, want, path in zip(urls, sums, self.reads(run)):
            if os.path.exists(path) and os.path.exists(path + ".md5ok"):
                with open(path + ".md5ok") as handle:
                    if handle.read().strip() == want:
                        continue
            log("  fetching", os.path.basename(path))
            # A failed download says nothing of the read set: resume it, then stop the run if it never completes.
            # ENA often closes a long transfer partway, so each attempt goes on from the bytes already there
            # (-C -); a whole file whose md5 is not ENA's is thrown away and fetched again.
            for _ in range(50):
                result = subprocess.run(["curl", "-sS", "-L", "-C", "-", "--retry", "10", "--retry-all-errors",
                                         "--retry-delay", "20", "-o", path + ".part", "https://" + url])
                if result.returncode == 0:
                    if md5(path + ".part") == want:
                        break
                    os.remove(path + ".part")
                elif result.returncode == 33:      # the server cannot resume: start again
                    os.remove(path + ".part")
            else:
                sys.exit("%s: could not download %s with ENA's md5 in 50 attempts" % (run, url))
            os.replace(path + ".part", path)
            open(path + ".md5ok", "w").write(want + "\n")
        return ""

    def classify(self, run):
        out = os.path.join(self.folder(run), "brucellaid")
        table = os.path.join(out, "brucellaid.tsv")
        if not os.path.exists(table):
            r1, r2 = self.reads(run)
            result = subprocess.run([self.args.brucellaid, "-r1", r1, "-r2", r2, "-s", run, "-o", out, "--no-html",
                                     "-t", str(self.args.threads)], capture_output=True, text=True)
            if result.returncode != 0 or not os.path.exists(table):
                return None, "BrucellaID failed: " + result.stderr[-300:].replace("\n", " ")
        with open(table, encoding="utf-8") as handle:
            rows = list(csv.DictReader((l for l in handle if not l.startswith("#")), delimiter="\t"))
        return rows[0], ""

    def assemble(self, run):
        path = os.path.join(self.folder(run), "assembly.fasta")
        if not os.path.exists(path):
            r1, r2 = self.reads(run)
            result = subprocess.run([self.args.skesa, "--reads", "%s,%s" % (r1, r2), "--cores", str(self.args.threads),
                                     "--memory", "32", "--contigs_out", path + ".part"],
                                    capture_output=True, text=True)
            if result.returncode != 0 or not os.path.getsize(path + ".part"):
                return "SKESA failed"
            os.replace(path + ".part", path)
        return ""

    def locate(self, run):
        out = os.path.join(self.folder(run), "insilicopcr_assembly")
        report = os.path.join(out, "report.tsv")
        if not os.path.exists(report):
            subprocess.run(["rm", "-rf", out])
            result = subprocess.run([self.args.app, "-i", os.path.join(self.folder(run), "assembly.fasta"),
                                     "-p", PRIMERS, "-o", out, "-t", str(self.args.threads)],
                                    capture_output=True, text=True)
            if result.returncode not in (0,) or not os.path.exists(report):
                return None, "insilicoPCR failed on the assembly (exit %d)" % result.returncode
        with open(report, encoding="utf-8") as handle:
            return list(csv.DictReader(handle, delimiter="\t")), ""

    def check(self, row, major):
        """'' when the run is usable in its role, else why not. Each step is done once."""
        run = row["run_accession"]
        if run in self.status:
            return self.status[run][1]
        species = row["filed_under"]
        pairs, bases = int(row["read_count"]), int(row["base_count"])
        details = {"species": species, "length": round(bases / pairs / 2), "depth": round(bases / GENOME),
                   "pairs": pairs}
        why = ""
        if pairs < MIN_PAIRS_BASES:
            why = "%d read pairs, under %d" % (pairs, MIN_PAIRS_BASES)
        if not why:
            log("candidate", run, species, details)
            why = self.fetch(row)
        if not why:
            called, why = self.classify(run)
            if called is not None:
                details["brucellaid"] = called.get("Species", "")
                details["mash_distance"] = called.get("MashDistance", "")
                details["st"] = called.get("SequenceType", "")
                if called.get("Species", "") != species:
                    note = (called.get("Notes") or "")[:120]
                    why = "BrucellaID calls it %s%s" % (called.get("Species") or "nothing",
                                                        " (%s)" % note if note else "")
        if not why:
            why = self.assemble(run)
        if not why:
            sequences = read_fasta(os.path.join(self.folder(run), "assembly.fasta"))
            details["genome"] = sum(len(s) for s in sequences.values())
            details["depth"] = round(bases / details["genome"])
            if details["depth"] < MIN_DEPTH:
                why = "depth %dx, under %dx" % (details["depth"], MIN_DEPTH)
        if not why:
            products, why = self.locate(run)
            if products is not None:
                own = [p for p in products if p["Assay"] == ASSAY[species]]
                others = sorted({p["Assay"] for p in products if p["Assay"] in ASSAY.values()} - {ASSAY[species]})
                if len(own) != 1:
                    why = "%d products of %s in its assembly" % (len(own), ASSAY[species])
                elif others:
                    why = "its assembly also gives a product of %s" % ",".join(others)
                else:
                    p = own[0]
                    start, end = (int(x) for x in p["GenomeLocation"].split("-"))
                    details["product"] = sequences[p["Contig"]][start - 1:end]
                    self.kmers[run] = set()
                    for seq in sequences.values():
                        self.kmers[run] |= canonical_kmers(seq)
        self.status[run] = (not why, why, details)
        return why

    def longest(self, run):
        """The longest read among the first 10,000 of the run's first file: build.py cuts a pair to the shorter of
        its two runs' (sources.tsv read_length)."""
        if "longest" not in self.status[run][2]:
            longest = 0
            with gzip.open(self.reads(run)[0], "rt") as handle:
                for i, line in enumerate(handle):
                    if i == 40000:
                        break
                    if i % 4 == 1:
                        longest = max(longest, len(line.strip()))
            self.status[run][2]["longest"] = longest
        return self.status[run][2]["longest"]

    def purity(self, holder, other):
        """(distinguishing 31-mers of holder's product, BBDuk's count of reads of other holding two of them: it flags
        both reads of a pair when either holds them, so the count is twice the read pairs;
        -1 when there are none to look for)."""
        product = self.status[holder][2]["product"]
        distinguishing = canonical_kmers(product) - self.kmers[other]
        if not distinguishing:
            return 0, -1
        with tempfile.TemporaryDirectory() as tmp:
            ref = os.path.join(tmp, "kmers.fa")
            with open(ref, "w") as handle:
                for i, kmer in enumerate(sorted(distinguishing)):
                    handle.write(">k%d\n%s\n" % (i, kmer))
            r1, r2 = self.reads(other)
            result = subprocess.run([self.args.bbduk, "in=" + r1, "in2=" + r2, "ref=" + ref, "k=%d" % K, "mm=f",
                                     "rcomp=t", "minkmerhits=2", "threads=%d" % self.args.threads, "-Xmx8g"],
                                    capture_output=True, text=True)
            if result.returncode != 0:
                sys.exit("bbduk failed on %s:\n%s" % (other, result.stderr[-2000:]))
            for line in result.stderr.splitlines():
                if line.startswith("Contaminants:"):
                    return len(distinguishing), int(line.split()[1])
        sys.exit("bbduk printed no count of matched reads for %s" % other)


def main():
    ap = argparse.ArgumentParser()
    for name in ("work", "app", "brucellaid", "skesa", "bbduk", "out"):
        ap.add_argument("--" + name, required=True)
    ap.add_argument("--threads", type=int, default=16)
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    os.makedirs(args.work, exist_ok=True)

    rows = snapshot(args.out)
    pool = {}
    for row in rows:
        pairs, bases = int(row["read_count"] or 0), int(row["base_count"] or 0)
        if pairs and bases / pairs / 2 >= MIN_LENGTH and bases / GENOME >= MIN_DEPTH:
            pool.setdefault(row["filed_under"], []).append(row)
    for runs in pool.values():         # run accession order: by prefix, then by number (SRR5207304 before SRR23826889)
        runs.sort(key=accession_order)
    cands = Candidates(args)
    used = set()
    too_few = {}     # major -> the minors it holds too few read pairs for (series D at the pair's cut)
    pairs_out, purity_rows = [], []
    for minor_species, major_species in KINDS:
        for part in PARTS:
            done = False
            for minor in pool[minor_species]:
                if done:
                    break
                if minor["run_accession"] in used or cands.check(minor, False):
                    continue
                for major in pool[major_species]:
                    if major["run_accession"] in used or int(major["base_count"]) / GENOME < MAJOR_DEPTH:
                        continue
                    if cands.check(major, True):
                        continue
                    if cands.status[major["run_accession"]][2]["depth"] < MAJOR_DEPTH:
                        # not a major; it may still be a minor of a later kind
                        note = "any minor (depth %dx, under %dx)" % (cands.status[major["run_accession"]][2]["depth"],
                                                                     MAJOR_DEPTH)
                        if note not in too_few.get(major["run_accession"], []):
                            too_few.setdefault(major["run_accession"], []).append(note)
                        continue
                    m, j = minor["run_accession"], major["run_accession"]
                    # Series D at its lowest share takes the minor at DEPTH_D times its genome, at the pair's cut,
                    # and (100 - share) / share times as many pairs of the major (as build.py does).
                    cut = min(cands.longest(m), cands.longest(j))
                    n_minor = round(DEPTH_D * cands.status[m][2]["genome"] / (2 * cut))
                    n_major = round(n_minor * (100 - LOWEST_D) / LOWEST_D)
                    if n_major > int(major["read_count"]):
                        too_few.setdefault(j, []).append("%s (cut %d: %d pairs needed)" % (m, cut, n_major))
                        log("  ", j, "holds too few pairs for", m, "at cut", cut)
                        continue
                    n1, hits1 = cands.purity(m, j)      # the minor's product in the major's reads
                    n2, hits2 = cands.purity(j, m)      # the major's product in the minor's reads
                    purity_rows.append([m, j, ASSAY[minor_species], n1, hits1])
                    purity_rows.append([j, m, ASSAY[major_species], n2, hits2])
                    if hits2 != 0:
                        cands.status[m] = (False, "its reads hold %s: %s" % (
                            ASSAY[major_species], "no distinguishing 31-mer" if hits2 < 0 else "%d reads" % hits2),
                            cands.status[m][2])
                        break                            # the minor is not used; try the next minor
                    if hits1 != 0:
                        cands.status[j] = (False, "its reads hold %s: %s" % (
                            ASSAY[minor_species], "no distinguishing 31-mer" if hits1 < 0 else "%d reads" % hits1),
                            cands.status[j][2])
                        continue
                    used.update((m, j))
                    pairs_out.append(["B%02d" % (len(pairs_out) + 1), part, m, minor_species, j, major_species,
                                      "%s(minor-only),%s(major-only)" % (ASSAY[minor_species], ASSAY[major_species])])
                    log("pair", pairs_out[-1])
                    done = True
                    break
            if not done:
                log("NO PAIR for", minor_species, "in", major_species, part)
    # For the record, not a rule: each read set of a pair against the product of the third species, which neither
    # strain holds (rule b looks only at the pair's own products). The third species' product is taken from the
    # first strain of that species in the pairs.
    third_rows = []
    for name, part, m, minor_species, j, major_species, about in pairs_out:
        third = (set(ASSAY) - {minor_species, major_species}).pop()
        holder = next(run for row in pairs_out for run, sp in ((row[2], row[3]), (row[4], row[5])) if sp == third)
        for run in (m, j):
            n, hits = cands.purity(holder, run)
            third_rows.append([name, run, ASSAY[third], holder, n, hits])
    with open(os.path.join(args.out, "purity_third_B.tsv"), "w", encoding="utf-8") as handle:
        handle.write("pair\trun\tassay\tproduct_from\tdistinguishing_31mers\treads_with_two\n")
        for row in third_rows:
            handle.write("\t".join(map(str, row)) + "\n")
    with open(os.path.join(args.out, "candidates_B.tsv"), "w", encoding="utf-8") as handle:
        handle.write("run\tfiled_under\tread_length\tread_pairs\tdepth\tbrucellaid\tmash_distance\tST\tstatus\twhy\t"
                     "too_few_pairs_for\n")
        for run, (kept, why, d) in cands.status.items():
            handle.write("\t".join(str(x) for x in (run, d["species"], d["length"], d["pairs"], d["depth"],
                                                     d.get("brucellaid", ""), d.get("mash_distance", ""),
                                                     d.get("st", ""), "kept" if kept else "refused", why,
                                                     ", ".join(too_few.get(run, [])))) + "\n")
    with open(os.path.join(args.out, "purity_B.tsv"), "w", encoding="utf-8") as handle:
        handle.write("holder\tother\tassay\tdistinguishing_31mers\treads_of_other_with_two\n")
        for row in purity_rows:
            handle.write("\t".join(map(str, row)) + "\n")
    with open(os.path.join(args.out, "pairs_B.tsv"), "w", encoding="utf-8") as handle:
        handle.write("pair\tpart\tminor_run\tminor_species\tmajor_run\tmajor_species\tabout\n")
        for row in pairs_out:
            handle.write("\t".join(row) + "\n")
    # What build.py needs of each read set used: read pairs, the longest of its first 10,000 reads (the cut is the
    # shorter of a pair's two), the genome (its assembly's length), the depth and ENA's md5.
    snap = {row["run_accession"]: row for row in rows}
    with open(os.path.join(args.out, "sources_B.tsv"), "w", encoding="utf-8") as handle:
        handle.write("run\tset\tstrain_or_species\trole\tpairs\tread_length\tgenome\tdepth\tfastq_md5\n")
        for row in pairs_out:
            for run, species, role in ((row[2], row[3], "minor"), (row[4], row[5], "major")):
                genome = cands.status[run][2]["genome"]
                handle.write("\t".join(map(str, (run, "B", species, role, snap[run]["read_count"],
                                                  cands.longest(run), genome,
                                                  round(int(snap[run]["base_count"]) / genome),
                                                  snap[run]["fastq_md5"]))) + "\n")
    print("%d candidates looked at; %d pairs" % (len(cands.status), len(pairs_out)))


if __name__ == "__main__":
    main()
