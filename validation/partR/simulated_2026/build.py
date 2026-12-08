#!/usr/bin/env python3
"""Part R, simulated_2026: reads simulated from designed versions of two E. coli genomes (Phase 0, parts B and C).

    python3 -I build.py design WORK     # the designed genomes, primers and truth (no reads)
    python3 -I build.py reads WORK      # the read pools and the mixtures, with mixtures.sha256
    python3 -I build.py holders WORK    # where each product lies, and the read pairs of each sample holding it

Genomes: E. coli K-12 MG1655 (U00096.3) for the settle part, E. coli O157:H7 Sakai (BA000007.3) for the judge part,
fetched from NCBI into WORK/genomes and checked against the sha256 in SOURCE.md. Everything is drawn from seeded
random generators: the same WORK is rebuilt byte for byte.

Part B (versions): four assays, each a 150-bp product of the native genome at its own locus. The `variant` genome
carries at the middle of each product an insertion of 50, 200 or 1,000 bp of random sequence, or a deletion of
60 bp. Samples: the variant's read pairs at 100, 70, 50, 30, 20, 10, 5, 2 and 1% of a sample, the rest from the
native genome, and the native genome alone; 2 x 150, 60 times the genome in all.

Part C (long products): four assays at their own loci, products of 300, 1,000 and 4,000 bp, and a second 1,000-bp
assay whose two primers also have a chance site 150 bp apart, planted in both genomes of part C (not in part B)
with one mismatch in each primer. The `lacking` genome has the spans of the four products deleted (the chance site stays). Samples: the native genome's
read pairs at the shares above, the rest from the lacking genome, and the lacking genome alone; 2 x 100 and
2 x 150, 60 times the genome in all.

Reads: the model of the benchmark's ReadSimulator (src/test/.../benchmark/ReadSimulator.java): fragments drawn
evenly along the genome, from either strand, a read from each end, 0.2% substitutions, quality I. Fragments of
250 +- 25 bp for 2 x 150, 170 +- 17 bp for 2 x 100: the mates of most pairs overlap, so a merged pair holds
a short product whole.

`holders` writes WORK/products.tsv (each product of each assay, and the chance product, in each designed genome:
its size and start) and WORK/holders.tsv (for each sample, product and source genome: the read pairs whose fragment
spans the product, and those of them that hold it whole: in one read, or in two mates that overlap by at least
MIN_OVERLAP bases). It replays the draws of each pool with the generator that wrote it, and checks every read pair
it regenerates against the pool file.
"""
import gzip
import hashlib
import os
import random
import sys

GENOMES = {"settle": ("U00096.3", "28a7167d8bab60570cd6e3ddacdde75d5c51db60e1009fb8c241f1da446b6152"),
           "judge": ("BA000007.3", "2293b793005069f028a4573e84f7883a89bbb6e9e6c28563b4c103ed88ca1786")}
SEED = 20261207
SHARES = [100, 70, 50, 30, 20, 10, 5, 2, 1]
DEPTH = 60
ERROR = 0.002
PROFILES = {"2x150": (150, 250, 25), "2x100": (100, 170, 17)}   # fragments short enough for the mates to overlap
PRIMER = 22
TA = 58
# (assay, product length, change in the variant: +n inserted, -n deleted)
VERSIONS = [("V_ins50", 150, 50), ("V_ins200", 150, 200), ("V_ins1000", 150, 1000), ("V_del60", 150, -60)]
LONG = [("L300", 300), ("L1000", 1000), ("L4000", 4000), ("L1000c", 1000)]
CHANCE_GAP = 150
# Loci passed over because the design check (insilicoPCR 3.1.2 on the designed genomes) found another product of
# their primers in the native genome: (part, assay) -> 0-based starts.
SKIP = {("settle", "V_ins200"): {929108 - 1}}
SIZES = dict([(a, n) for a, n, _ in VERSIONS] + LONG)   # size= of each assay: its native product
CHANCE_MISMATCHES = 1   # at 2, the settle genome's site melts under the Tm needed (design check)
COMPLEMENT = str.maketrans("ACGTN", "TGCAN")


def rc(seq):
    return seq.translate(COMPLEMENT)[::-1]


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as handle:
        for block in iter(lambda: handle.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def genome(work, accession, want):
    path = os.path.join(work, "genomes", accession + ".fasta")
    if not os.path.exists(path):
        import urllib.request
        os.makedirs(os.path.dirname(path), exist_ok=True)
        url = ("https://eutils.ncbi.nlm.nih.gov/entrez/eutils/efetch.fcgi?db=nuccore&id=%s&rettype=fasta"
               "&retmode=text" % accession)
        with urllib.request.urlopen(url, timeout=600) as response, open(path + ".part", "wb") as out:
            out.write(response.read())
        os.replace(path + ".part", path)
    if sha256(path) != want:
        sys.exit("%s: sha256 differs from SOURCE.md" % path)
    with open(path, encoding="ascii") as handle:
        return "".join(line.strip() for line in handle if not line.startswith(">")).upper()


def good_primer(oligo, seq):
    gc = sum(b in "GC" for b in oligo) / len(oligo)
    if not 0.5 <= gc <= 0.6 or oligo[-1] not in "GC" or "N" in oligo:
        return False
    if any(b * 5 in oligo for b in "ACGT"):
        return False
    tail = oligo[-14:]
    return seq.count(tail) + seq.count(rc(tail)) == 1


def design_locus(seq, start, length, taken, skip=()):
    """The first product of `length` from `start` on whose two primers are good: (begin, forward, reverse).
    A locus in `skip` (0-based starts) is passed over: its design check found another product of its primers."""
    pos = start
    while pos + length < len(seq):
        if pos not in skip and not any(pos < end + 5000 and begin < pos + length + 5000 for begin, end in taken):
            forward, reverse = seq[pos:pos + PRIMER], rc(seq[pos + length - PRIMER:pos + length])
            if "N" not in seq[pos:pos + length] and good_primer(forward, seq) and good_primer(reverse, seq):
                taken.append((pos, pos + length))
                return pos, forward, reverse
        pos += 37
    sys.exit("no locus found from %d" % start)


def mutate(rng, oligo, n):
    """`oligo` with n substitutions, none in its first 4 or last 8 bases (a chance site the rules may accept)."""
    bases = list(oligo)
    for i in rng.sample(range(4, len(oligo) - 8), n):
        bases[i] = rng.choice([b for b in "ACGT" if b != bases[i]])
    return "".join(bases)


def design(work):
    os.makedirs(os.path.join(work, "design"), exist_ok=True)
    truth = [["part", "genome", "assay", "kind", "native_size", "changed_size", "native_start", "note"]]
    for part, (accession, want) in GENOMES.items():
        seq = genome(work, accession, want)
        rng = random.Random("%d-%s-design" % (SEED, part))
        taken = []
        primers = []
        # Part B: the versions.
        variant = seq
        edits = []
        for i, (assay, length, change) in enumerate(VERSIONS):
            begin, forward, reverse = design_locus(seq, int(len(seq) * (0.1 + 0.1 * i)), length, taken,
                                                   SKIP.get((part, assay), ()))
            primers.append((assay, forward, reverse))
            middle = begin + length // 2
            if change > 0:
                edits.append((middle, middle, "".join(rng.choice("ACGT") for _ in range(change))))
            else:
                edits.append((middle + change // 2, middle - change // 2, ""))
            truth.append([part, accession, assay, "versions", length, length + change, begin + 1,
                          "insertion" if change > 0 else "deletion"])
        for begin, end, insert in sorted(edits, reverse=True):
            variant = variant[:begin] + insert + variant[end:]
        # Part C: the long products, and the chance site of L1000c planted in both genomes of part C.
        native, lacking_cuts = seq, []
        long_primers = []
        for i, (assay, length) in enumerate(LONG):
            begin, forward, reverse = design_locus(seq, int(len(seq) * (0.5 + 0.1 * i)), length, taken,
                                                   SKIP.get((part, assay), ()))
            long_primers.append((assay, forward, reverse))
            lacking_cuts.append((begin, begin + length))
            truth.append([part, accession, assay, "long", length, 0, begin + 1, "deleted in the lacking genome"])
        assay, forward, reverse = long_primers[-1]
        chance = (mutate(rng, forward, CHANCE_MISMATCHES) + "".join(rng.choice("ACGT") for _ in range(CHANCE_GAP - 2 * PRIMER))
                  + rc(mutate(rng, reverse, CHANCE_MISMATCHES)))
        at = int(len(seq) * 0.95)
        truth.append([part, accession, assay + "_chance", "chance", CHANCE_GAP, CHANCE_GAP, at + 1,
                      "planted in native_C and lacking_C only (in lacking_C at %d), %d mismatch in each primer, none in its first 4 or last 8 bases"
                      % (at + 1 - sum(end - begin for begin, end in lacking_cuts if end <= at), CHANCE_MISMATCHES)])
        lacking = seq
        for begin, end in sorted(lacking_cuts, reverse=True):
            lacking = lacking[:begin] + lacking[end:]
        native = native[:at] + chance + native[at:]
        shift = sum(end - begin for begin, end in lacking_cuts if end <= at)
        lacking = lacking[:at - shift] + chance + lacking[at - shift:]
        primers += long_primers
        for name, body in (("native_B", seq), ("variant_B", variant), ("native_C", native), ("lacking_C", lacking)):
            with open(os.path.join(work, "design", "%s_%s.fasta" % (part, name)), "w") as out:
                out.write(">%s_%s %s\n" % (part, name, accession))
                for i in range(0, len(body), 80):
                    out.write(body[i:i + 80] + "\n")
        with open(os.path.join(work, "design", "%s_primers.fasta" % part), "w") as out:
            for assay, forward, reverse in primers:
                out.write(">%s-F size=%d ta=%d\n%s\n>%s-R\n%s\n" % (assay, SIZES[assay], TA, forward, assay, reverse))
    with open(os.path.join(work, "design", "design_truth.tsv"), "w") as out:
        for row in truth:
            out.write("\t".join(map(str, row)) + "\n")
    print("design written to", os.path.join(work, "design"))


def fasta_one(path):
    with open(path, encoding="ascii") as handle:
        return "".join(line.strip() for line in handle if not line.startswith(">"))


def draws(seq, profile, rng):
    """The read pairs of `seq` at DEPTH, in the order drawn (a fixed random order): (start, length, mates)."""
    read_length, mean, sd = PROFILES[profile]
    pairs = round(DEPTH * len(seq) / (2 * read_length))
    for _ in range(pairs):
        length = max(read_length, min(len(seq), round(mean + rng.gauss(0, 1) * sd)))
        start = rng.randrange(len(seq) - length + 1)
        fragment = seq[start:start + length]
        if rng.random() < 0.5:
            fragment = rc(fragment)
        mates = []
        for bases in (fragment[:read_length], rc(fragment)[:read_length]):
            bases = list(bases)
            for i in range(len(bases)):
                if rng.random() < ERROR:
                    bases[i] = rng.choice([b for b in "ACGT" if b != bases[i]])
            mates.append("".join(bases))
        yield start, length, mates


def pool_rng(part, name, profile):
    return random.Random("%d-%s-%s-%s" % (SEED, part, name, profile))


def pool(path, seq, profile, rng):
    """Read pairs of `seq` at DEPTH, in the order drawn: written as interleaved records."""
    pairs = 0
    with gzip.open(path, "wt", compresslevel=1) as out:
        for _, _, mates in draws(seq, profile, rng):
            out.write(mates[0] + "\t" + mates[1] + "\n")
            pairs += 1
    return pairs


def reads(work):
    os.makedirs(os.path.join(work, "pools"), exist_ok=True)
    os.makedirs(os.path.join(work, "samples"), exist_ok=True)
    design_rows = [["sample", "part", "set", "profile", "share_of", "share", "pairs_a", "pairs_b"]]
    for part in GENOMES:
        for set_name, a, b, profiles in (("B", "variant_B", "native_B", ["2x150"]),
                                         ("C", "native_C", "lacking_C", ["2x150", "2x100"])):
            for profile in profiles:
                made = {}
                for name in (a, b):
                    path = os.path.join(work, "pools", "%s_%s_%s.tsv.gz" % (part, name, profile))
                    seq = fasta_one(os.path.join(work, "design", "%s_%s.fasta" % (part, name)))
                    if not os.path.exists(path):
                        pool(path + ".part.gz", seq, profile, pool_rng(part, name, profile))
                        os.replace(path + ".part.gz", path)
                    with gzip.open(path, "rt") as handle:
                        made[name] = handle.read().splitlines()
                total = round(DEPTH * len(fasta_one(os.path.join(work, "design", "%s_%s.fasta" % (part, b))))
                              / (2 * PROFILES[profile][0]))
                for share in SHARES + [0]:
                    n_a = round(total * share / 100)
                    n_b = total - n_a
                    if n_a > len(made[a]) or n_b > len(made[b]):
                        sys.exit("pool too small for %s %s %d%%" % (part, profile, share))
                    sample = "%s_%s_%s_%s%03d" % (set_name, part, profile, a.split("_")[0], share)
                    records = [("a", r) for r in made[a][:n_a]] + [("b", r) for r in made[b][:n_b]]
                    random.Random("%d-%s-shuffle" % (SEED, sample)).shuffle(records)
                    write_sample(work, sample, records)
                    design_rows.append([sample, part, set_name, profile, a, share, n_a, n_b])
    with open(os.path.join(work, "samples", "design.tsv"), "w") as out:
        for row in design_rows:
            out.write("\t".join(map(str, row)) + "\n")
    with open(os.path.join(work, "mixtures.sha256"), "w") as out:
        for name in sorted(os.listdir(os.path.join(work, "samples"))):
            if name.endswith(".fastq.gz"):
                digest = hashlib.sha256()
                with gzip.open(os.path.join(work, "samples", name), "rb") as handle:
                    for block in iter(lambda: handle.read(1 << 20), b""):
                        digest.update(block)
                out.write("%s  %s (content)\n" % (digest.hexdigest(), name))
    print(len(design_rows) - 1, "samples written")


MIN_OVERLAP = 12   # mates that overlap by fewer bases are taken as not merged


def find_all(seq, word):
    found, at = [], seq.find(word)
    while at >= 0:
        found.append(at)
        at = seq.find(word, at + 1)
    return found


def products(work, part):
    """{genome name: [(unit, size, start0)]}: every product of each assay's two primers, exactly matched, on the
    forward strand of the designed genome, and the chance product (found by its sequence)."""
    oligos, order = {}, []
    with open(os.path.join(work, "design", "%s_primers.fasta" % part)) as handle:
        lines = [line.strip() for line in handle]
    for header, oligo in zip(lines[0::2], lines[1::2]):
        assay, role = header[1:].split()[0].rsplit("-", 1)
        oligos.setdefault(assay, {})[role] = oligo
        if assay not in order:
            order.append(assay)
    genomes = {name: fasta_one(os.path.join(work, "design", "%s_%s.fasta" % (part, name)))
               for name in ("native_B", "variant_B", "native_C", "lacking_C")}
    with open(os.path.join(work, "design", "design_truth.tsv")) as handle:
        rows = [line.rstrip("\n").split("\t") for line in handle][1:]
    chance_at = [int(r[6]) - 1 for r in rows if r[0] == part and r[3] == "chance"][0]
    chance = genomes["native_C"][chance_at:chance_at + CHANCE_GAP]
    out = {}
    for name, seq in genomes.items():
        found = []
        for assay in order:
            forward, reverse = oligos[assay]["F"], rc(oligos[assay]["R"])
            for begin in find_all(seq, forward):
                ends = [e for e in find_all(seq, reverse) if e >= begin and e + len(reverse) - begin <= 6000]
                for end in ends:
                    found.append((assay, end + len(reverse) - begin, begin))
            if find_all(seq, rc(oligos[assay]["F"])) or find_all(seq, oligos[assay]["R"]):
                sys.exit("%s %s: a primer of %s on the reverse strand" % (part, name, assay))
        chance_sites = find_all(seq, chance)
        found += [("L1000c_chance", CHANCE_GAP, at) for at in chance_sites]
        # Each assay's product once (the long ones none in lacking_C), the chance product once in part C only.
        want = {assay: 0 if name == "lacking_C" and assay.startswith("L") else 1 for assay in order}
        want["L1000c_chance"] = 1 if name.endswith("_C") else 0
        got = {unit: sum(1 for u, _, _ in found if u == unit) for unit in want}
        if got != want:
            sys.exit("%s %s: products found %s, designed %s" % (part, name, got, want))
        out[name] = found
    return out


def holders(work):
    rows = [["sample", "part", "set", "profile", "unit", "size", "source", "genome", "pairs_spanning",
             "pairs_holding"]]
    places = [["part", "genome", "unit", "size", "start"]]
    with open(os.path.join(work, "samples", "design.tsv")) as handle:
        design_rows = [line.rstrip("\n").split("\t") for line in handle][1:]
    for part in GENOMES:
        found = products(work, part)
        for name in ("native_B", "variant_B", "native_C", "lacking_C"):
            for unit, size, start in found[name]:
                places.append([part, name, unit, size, start + 1])
        for set_name, a, b, profiles in (("B", "variant_B", "native_B", ["2x150"]),
                                         ("C", "native_C", "lacking_C", ["2x150", "2x100"])):
            for profile in profiles:
                read_length = PROFILES[profile][0]
                hits = {}     # (genome, unit, size) -> ([pair index spanning], [pair index holding])
                for name in (a, b):
                    seq = fasta_one(os.path.join(work, "design", "%s_%s.fasta" % (part, name)))
                    path = os.path.join(work, "pools", "%s_%s_%s.tsv.gz" % (part, name, profile))
                    for unit, size, start in found[name]:
                        hits[(name, unit, size)] = ([], [])
                    with gzip.open(path, "rt") as handle:
                        for index, (begin, length, mates) in enumerate(draws(seq, profile,
                                                                             pool_rng(part, name, profile))):
                            if handle.readline() != mates[0] + "\t" + mates[1] + "\n":
                                sys.exit("%s: pair %d differs from the draws that should have made it" % (path, index))
                            for unit, size, start in found[name]:
                                if begin <= start and start + size <= begin + length:
                                    hits[(name, unit, size)][0].append(index)
                                    in_one = (start + size <= begin + read_length
                                              or start >= begin + length - read_length)
                                    if in_one or length <= 2 * read_length - MIN_OVERLAP:
                                        hits[(name, unit, size)][1].append(index)
                        if handle.readline():
                            sys.exit("%s holds more pairs than the draws" % path)
                for row in design_rows:
                    sample, row_part, row_set, row_profile, share_of, share, n_a, n_b = row
                    if (row_part, row_set, row_profile) != (part, set_name, profile):
                        continue
                    for name, n, source in ((a, int(n_a), "a"), (b, int(n_b), "b")):
                        for (genome, unit, size), (spanning, holding) in sorted(hits.items()):
                            if genome == name:
                                rows.append([sample, part, set_name, profile, unit, size, source, name,
                                             sum(1 for i in spanning if i < n), sum(1 for i in holding if i < n)])
    for name, table in (("products.tsv", places), ("holders.tsv", rows)):
        with open(os.path.join(work, name), "w") as out:
            for row in table:
                out.write("\t".join(map(str, row)) + "\n")
    print(len(rows) - 1, "rows written to", os.path.join(work, "holders.tsv"))


def write_sample(work, sample, records):
    paths = [os.path.join(work, "samples", "%s_R%d.fastq.gz" % (sample, m)) for m in (1, 2)]
    with gzip.open(paths[0] + ".part", "wt", compresslevel=1) as r1, \
            gzip.open(paths[1] + ".part", "wt", compresslevel=1) as r2:
        for number, (source, record) in enumerate(records, 1):
            first, second = record.split("\t")
            name = "@%s.%d.%s" % (sample, number, source)
            r1.write("%s 1:N:0:1\n%s\n+\n%s\n" % (name, first, "I" * len(first)))
            r2.write("%s 2:N:0:1\n%s\n+\n%s\n" % (name, second, "I" * len(second)))
    for path in paths:
        os.replace(path + ".part", path)


if __name__ == "__main__":
    if len(sys.argv) != 3 or sys.argv[1] not in ("design", "reads", "holders"):
        sys.exit(__doc__)
    {"design": design, "reads": reads, "holders": holders}[sys.argv[1]](sys.argv[2])
