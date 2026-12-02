#!/usr/bin/env python3
"""Döring et al. 2019: the truth table, the templates and the primer file.

    python3 -I validation/level1/doring2019/build.py <work folder> <Homo_sapiens_IGH_functional_exon_exp.fasta>

Reads source/feature_matrix.csv (the authors' table of primer and template pairs with the gel result) and the
template sequences the authors' package ships (leader and V region of each IGHV allele; not kept here, see
SOURCE.md). Writes truth.tsv beside this script, and into the work folder templates/<sample>.fasta and
primers.fasta.
"""
import csv
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REVERSE = "GGTTGGGGCGGATGCACTCC"                  # the IgM constant-region primer of every reaction
ANNEAL = {"openPrimeR2017": 55, "Tiller2008_1st": 57}    # Set 1 and Set 2 of the paper
# What lies between the V region and the reverse primer in the clones (D, J, the start of the constant region)
# is not published. A fixed stretch stands in for it: it holds no site of any primer.
SPACER = "GACTACTGGGGCCAGGGAACCCTGGTCACCGTCTCCTCAGGGAGTGCATCCGCCCCAACCCTTTTCCCCCTCGTCTCCTGTGAGAATTCC"[:60]
COMPLEMENT = str.maketrans("ACGTRYKMSWBDHVN", "TGCAYRMKSWVHDBN")
IUPAC = {"A": "A", "C": "C", "G": "G", "T": "T", "R": "AG", "Y": "CT", "K": "GT", "M": "AC", "S": "CG",
         "W": "AT", "B": "CGT", "D": "AGT", "H": "ACT", "V": "ACG", "N": "ACGT"}


def revcomp(sequence):
    return sequence.translate(COMPLEMENT)[::-1]


def fewest_mismatches(primer, template):
    """The fewest substitutions between the primer and any stretch of the template, same strand, no indel."""
    best = len(primer)
    for start in range(len(template) - len(primer) + 1):
        count = 0
        for p, t in zip(primer, template[start:start + len(primer)]):
            if t not in IUPAC[p]:
                count += 1
                if count >= best:
                    break
        best = min(best, count)
    return best


def assay_name(primer):
    """'Opt5_10_IGHV|13|1:24|24_fw' is 'Opt5_10'; 'Tiller2008|5_L_VH_4_6|3_fw' is 'Tiller_VH_4_6'."""
    if primer.startswith("Tiller"):
        return "Tiller_" + primer.split("|")[1].replace("5_L_", "")
    return re.match(r"(Opt5_\d+)", primer).group(1)


def main(work, fasta):
    alleles = {}
    name = None
    for line in open(fasta, encoding="utf-8"):
        line = line.strip()
        if line.startswith(">"):
            name = line.split("|")[1]
            alleles[name] = ""
        elif name:
            alleles[name] += line.upper().replace(".", "")

    with open(os.path.join(HERE, "source", "feature_matrix.csv"), encoding="utf-8", newline="") as handle:
        matrix = list(csv.DictReader(handle))

    primers = {}
    for row in matrix:
        primers[assay_name(row["Primer"])] = (row["Primer_Sequence"].upper(), ANNEAL[row["Run"]], row["Primer"])
    os.makedirs(os.path.join(work, "templates"), exist_ok=True)
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for assay, (sequence, anneal, _) in sorted(primers.items()):
            handle.write(">%s-F ta=%d\n%s\n>%s-R\n%s\n" % (assay, anneal, sequence, assay, REVERSE))

    samples = {}
    for allele in sorted(set(row["Template"] for row in matrix)):
        sample = re.sub(r"[^A-Za-z0-9]+", "_", allele)
        samples[allele] = sample
        sequence = alleles[allele] + SPACER + revcomp(REVERSE)
        with open(os.path.join(work, "templates", sample + ".fasta"), "w") as handle:
            handle.write(">%s %s leader and V region, a stand-in stretch, the reverse primer's site\n%s\n" % (sample, allele, sequence))

    rows = []
    differ = 0
    for row in matrix:
        assay = assay_name(row["Primer"])
        mine = fewest_mismatches(primers[assay][0], alleles[row["Template"]])
        theirs = int(row["Number_of_mismatches"])
        differ += mine != theirs
        rows.append([samples[row["Template"]], assay, row["Template"], row["Run"],
                     "positive" if row["Experimental_Coverage"] == "Amplified" else "negative",
                     theirs, mine, row["Position_3terminus"]])
    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "template", "kind", "lab_call", "mismatches_in_source",
                         "mismatches_counted_here", "nearest_mismatch_to_3prime_in_source"])
        writer.writerows(rows)
    positives = sum(1 for row in rows if row[4] == "positive")
    print("%d pairs (%d amplified, %d not), %d templates, %d primers; mismatch count differs from the source's in %d pairs"
          % (len(rows), positives, len(rows) - positives, len(samples), len(primers), differ))
    for assay, (sequence, _, _) in sorted(primers.items()):
        stray = [a for a in sorted(samples) if fewest_mismatches(sequence, SPACER + revcomp(REVERSE)) <= len(sequence) // 3]
        assert not stray, assay


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
