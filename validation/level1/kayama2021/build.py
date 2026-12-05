#!/usr/bin/env python3
"""Kayama et al. 2021: the truth table, the templates and the primer file.

    python3 -I validation/level1/kayama2021/build.py fetch <source folder>
    java validation/level1/kayama2021/ReadResults.java <source folder> > validation/level1/kayama2021/source/gel_results.tsv
    python3 -I validation/level1/kayama2021/build.py build <source folder> <work folder>

`fetch` downloads the article's full text (Europe PMC), its Supplementary Information 1 (the journal) and the
pictures of Tables 4 and 7A (PubMed Central) into the source folder, and stops unless each is the file the data
set was built from (sha256 below; for the full text, of the primer table taken out of it).
`ReadResults.java` reads the gel results from the two pictures (see its notes).
`build` writes truth.tsv beside this script from source/gel_results.tsv, and into the work folder
primers.fasta (the 72 primer sets of Table 1, at the paper's 56 °C) and templates/T01.fasta ... T31.fasta (the
31 templates of Supplementary Table 1, one file each, as printed).
"""
import csv
import hashlib
import html
import os
import re
import sys
import urllib.request
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
ANNEAL = 56
FILES = {
    "fulltext.xml": "https://www.ebi.ac.uk/europepmc/webservices/rest/PMC8021588/fullTextXML",
    "MOESM1.docx": "https://static-content.springer.com/esm/art%3A10.1038%2Fs41598-021-86357-1/MediaObjects/"
                   "41598_2021_86357_MOESM1_ESM.docx",
    "Tab4.jpg": "https://pmc.ncbi.nlm.nih.gov/articles/instance/8021588/bin/41598_2021_86357_Tab4_HTML.jpg",
    "Tab7a.jpg": "https://pmc.ncbi.nlm.nih.gov/articles/instance/8021588/bin/41598_2021_86357_Tab7a_HTML.jpg",
}
SHA256 = {
    "MOESM1.docx": "1bcb8947fd8aa00bc0701be081709fee14b719123032cae5da1c7da7142f9642",
    "Tab4.jpg": "c351a86b5112e8037fa9fdb670a9908c934a5045e1a5c0a212e13b3ce7df269f",
    "Tab7a.jpg": "3e4235653b7b2b97a64a1b5f0fd366477373a48973f14e565ac87d3b1ffa03a1",
}
# sha256 of the primer table taken out of the full text (primer_table below, one "set name sequence" line each).
PRIMER_TABLE_SHA256 = "052cfc14fa39eeee178aeb0b9e27a899ad0f87d5a4608866405330fc504d6f98"


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def fetch(folder):
    os.makedirs(folder, exist_ok=True)
    for name, url in FILES.items():
        request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(request, timeout=300) as response:
            data = response.read()
        if name in SHA256 and sha256(data) != SHA256[name]:
            sys.exit("%s is not the file the data set was built from (sha256 differs)" % name)
        with open(os.path.join(folder, name), "wb") as handle:
            handle.write(data)
    primer_table(folder)
    print("fetched and checked: %s" % ", ".join(FILES))


def text(cell):
    return html.unescape(re.sub(r"\s+", " ", re.sub(r"<[^>]+>", "", cell))).strip()


def primer_table(folder):
    """Table 1 of the paper: (set, forward name, forward, reverse name, reverse) for the 72 sets."""
    with open(os.path.join(folder, "fulltext.xml"), encoding="utf-8") as handle:
        xml = handle.read()
    table = re.search(r"<table-wrap\b(?:(?!</table-wrap>).)*?<label>Table 1</label>.*?</table-wrap>", xml, re.S)
    rows = [[text(c) for c in re.findall(r"<t[hd][^>]*>(.*?)</t[hd]>", r, re.S)]
            for r in re.findall(r"<tr.*?</tr>", table.group(0), re.S)]
    lines = []
    sets = []
    for row in rows[1:]:
        if len(row) == 3:
            sets.append([int(row[0]), row[1], row[2].upper()])
            lines.append("%s %s %s" % tuple(row))
        elif len(row) == 2 and sets:
            sets[-1] += [row[0], row[1].upper()]
            lines.append("%s %s" % tuple(row))
    digest = sha256("".join(line + "\n" for line in lines).encode("utf-8"))
    if digest != PRIMER_TABLE_SHA256:
        sys.exit("Table 1 of the full text is not the one the data set was built from (sha256 %s)" % digest)
    if [s[0] for s in sets] != list(range(1, 73)) or any(len(s) != 5 for s in sets):
        sys.exit("Table 1 does not hold 72 primer sets of two primers each")
    for s in sets:
        if not re.fullmatch(r"[ACGT]+", s[2]) or not re.fullmatch(r"[ACGT]+", s[4]):
            sys.exit("set %d: a primer holds other letters than A, C, G and T" % s[0])
    return sets


def templates(folder):
    """Supplementary Table 1: (number, phylum, sequence, accession, range) for the 31 templates."""
    document = zipfile.ZipFile(os.path.join(folder, "MOESM1.docx")).read("word/document.xml").decode("utf-8")
    table = re.findall(r"<w:tbl>.*?</w:tbl>", document, re.S)[0]
    found = []
    for row in re.findall(r"<w:tr[ >].*?</w:tr>", table, re.S)[1:]:
        cells = [html.unescape(re.sub(r"<[^>]+>", "", c)).strip() for c in re.findall(r"<w:tc>.*?</w:tc>", row, re.S)]
        sequence = cells[2].upper()
        if len(sequence) != int(cells[3]):
            sys.exit("template %s: %d bases, the table says %s" % (cells[0], len(sequence), cells[3]))
        found.append((int(cells[0]), cells[1], sequence, cells[4], re.sub(r"\s+", "", cells[5])))
    if [t[0] for t in found] != list(range(1, 32)):
        sys.exit("Supplementary Table 1 does not hold templates 1 to 31")
    return found


def build(folder, work):
    sets = primer_table(folder)
    found = templates(folder)
    os.makedirs(os.path.join(work, "templates"), exist_ok=True)
    with open(os.path.join(work, "primers.fasta"), "w") as handle:
        for number, _, forward, _, reverse in sets:
            handle.write(">set%02d-F ta=%d\n%s\n>set%02d-R\n%s\n" % (number, ANNEAL, forward, number, reverse))
    for number, phylum, sequence, accession, span in found:
        with open(os.path.join(work, "templates", "T%02d.fasta" % number), "w") as handle:
            handle.write(">T%02d %s %s:%s\n%s\n" % (number, phylum.replace(" ", "_"), accession, span, sequence))
    with open(os.path.join(HERE, "source", "gel_results.tsv"), encoding="utf-8") as handle:
        grid = [line.rstrip("\n").split("\t") for line in handle]
    if len(grid) != 73 or any(len(row) != 32 for row in grid):
        sys.exit("source/gel_results.tsv is not 72 sets by 31 templates")
    phyla = {number: phylum for number, phylum, _, _, _ in found}
    rows = []
    for row in grid[1:]:
        for template in range(1, 32):
            call = {"1": "positive", "0": "negative"}[row[template]]
            rows.append(["T%02d" % template, "set%02d" % int(row[0]), phyla[template], call])
    with open(os.path.join(HERE, "truth.tsv"), "w", encoding="utf-8", newline="") as handle:
        writer = csv.writer(handle, delimiter="\t", lineterminator="\n")
        writer.writerow(["sample", "assay", "phylum", "lab_call"])
        writer.writerows(rows)
    positives = sum(1 for row in rows if row[3] == "positive")
    print("%d sets, %d templates, %d pairs (%d positive, %d negative)" % (
        len(sets), len(found), len(rows), positives, len(rows) - positives))


if __name__ == "__main__":
    if len(sys.argv) >= 3 and sys.argv[1] == "fetch":
        fetch(sys.argv[2])
    elif len(sys.argv) >= 4 and sys.argv[1] == "build":
        build(sys.argv[2], sys.argv[3])
    else:
        sys.exit(__doc__)
