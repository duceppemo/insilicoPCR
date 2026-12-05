#!/usr/bin/env python3
"""Huard et al. 2003: the truth table and the primer file of the M. tuberculosis complex typing PCRs.

    python3 -I validation/level2/mtbc_huard2003/build.py <work folder> [saved article page]

Takes Tables 1 and 2 of the paper from the article's page at PubMed Central (fetched, or a copy of the page
saved before) and checks them against the sha256 they had when the data set was built: the tables are not
under an open licence and are not kept in the repository (since 2026-12-05). Reads assemblies.tsv (the
assembly of each strain of Table 2 that has one under its name). Writes truth.tsv beside this script, and
primers.fasta and the two tables as tab-separated text into the work folder.
"""
import csv
import hashlib
import html
import os
import re
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
ANNEAL = {"1": 60, "2": 65}                    # program 1 and program 2 of the paper
# The columns of Table 2, in order, and the first primer of each pair in Table 1.
LOCI = [("16S", "16SRNAF"), ("rpoB", "rpoBF"), ("Rv0577", "Rv0577F"), ("IS1081", "1081F"), ("MPB70", "MB1"),
        ("IS1561", "IS1561F"), ("RD1", "Rv3877/8F"), ("RD4", "Rv1510F"), ("RD12", "Rv3120F"),
        ("RD13", "Rv1257cF"), ("RD7", "Rv1970F"), ("RD8", "RD8-5′jnF"), ("RD9", "Rv2073cF"), ("RD10", "RD10iF")]


ARTICLE = "https://pmc.ncbi.nlm.nih.gov/articles/PMC153936/"
# sha256 of Tables 1 and 2 as tab-separated text (cells without markup, spaces collapsed), as built on 2026-12-02.
TABLE_SHA256 = {1: "035a8082292e18148c285be909fe06d35b6b84fee8d3ebe408e68f083d57ee9b",
                2: "42643d2df849ddf1fc6157803062a5bdf5c384758d6e223cb0c1ba4776182108"}
TABLE_FILE = {1: "table_1_primers.tsv", 2: "table_2_strains.tsv"}


def table(name):
    with open(os.path.join(HERE, name), encoding="utf-8") as handle:
        return [line.rstrip("\n").split("\t") for line in handle]


def article(saved):
    if saved:
        with open(saved, encoding="utf-8") as handle:
            return handle.read()
    request = urllib.request.Request(ARTICLE, headers={"User-Agent": "Mozilla/5.0"})
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read().decode("utf-8")


def paper_tables(page, work):
    """Tables 1 and 2 of the page as lists of rows, after checking each against its sha256."""
    found = re.findall(r"<table\b.*?</table>", page, re.S)
    tables = {}
    for number in (1, 2):
        if len(found) < number:
            sys.exit("the article page holds %d table(s), not the paper's Table %d" % (len(found), number))
        lines = []
        for row in re.findall(r"<tr\b.*?</tr>", found[number - 1], re.S):
            cells = re.findall(r"<t[hd]\b[^>]*>(.*?)</t[hd]>", row, re.S)
            lines.append("\t".join(re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", "", cell))).strip()
                                   for cell in cells))
        text = "".join(line + "\n" for line in lines)
        if hashlib.sha256(text.encode("utf-8")).hexdigest() != TABLE_SHA256[number]:
            sys.exit("Table %d of the article page is not the one the data set was built from (sha256 differs)"
                     % number)
        with open(os.path.join(work, TABLE_FILE[number]), "w", encoding="utf-8", newline="") as handle:
            handle.write(text)
        tables[number] = [line.split("\t") for line in lines]
    return tables


def bases(cell):
    """'5′ ACG GTG ... 3′' as ACGGTG..."""
    sequence = re.sub(r"[^ACGT]", "", cell.replace("5′", "").replace("3′", ""))
    return sequence


def main(work, saved=None):
    os.makedirs(work, exist_ok=True)
    tables = paper_tables(article(saved), work)
    primers = tables[1]
    by_name = {row[1]: index for index, row in enumerate(primers) if len(row) > 2}
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for assay, first in LOCI:
            forward, reverse = primers[by_name[first]], primers[by_name[first] + 1]
            size = int(re.sub(r"[^0-9]", "", forward[4]))
            handle.write(">%s-F size=%d ta=%d\n%s\n>%s-R\n%s\n" % (
                assay, size, ANNEAL[forward[5].strip()], bases(forward[2]), assay, bases(reverse[2])))

    pinned = {row[0]: row[1] for row in table("assemblies.tsv")[1:]}
    rows = []
    for row in tables[2][2:]:
        accession = pinned.get(row[0].strip())
        if accession is None or len(row) < 6:
            continue
        cells = row[5:] + [""] * (len(LOCI) - len(row[5:]))
        for (assay, _), cell in zip(LOCI, cells):
            sign = cell.strip()[:1]
            if sign == "+":
                rows.append([accession, assay, row[0], row[2], "positive"])
            elif sign in ("−", "-"):
                rows.append([accession, assay, row[0], row[2], "negative"])
            # an empty cell: the reaction was not run on this strain
    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "strain", "organism", "lab_call"])
        writer.writerows(rows)
    positives = sum(1 for row in rows if row[4] == "positive")
    print("%d strains, %d pairs (%d positive, %d negative)" % (len(set(r[0] for r in rows)), len(rows), positives, len(rows) - positives))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else None)
