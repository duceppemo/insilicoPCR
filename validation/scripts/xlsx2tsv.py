"""Minimal xlsx reader (standard library only): writes each sheet as a TSV file."""
import sys, zipfile, re, os
import xml.etree.ElementTree as ET
NS = {"m": "http://schemas.openxmlformats.org/spreadsheetml/2006/main",
      "r": "http://schemas.openxmlformats.org/officeDocument/2006/relationships",
      "p": "http://schemas.openxmlformats.org/package/2006/relationships"}

def col(ref):
    n = 0
    for ch in re.match(r"[A-Z]+", ref).group(0):
        n = n * 26 + ord(ch) - 64
    return n - 1

def main(path, outdir):
    z = zipfile.ZipFile(path)
    shared = []
    if "xl/sharedStrings.xml" in z.namelist():
        for si in ET.fromstring(z.read("xl/sharedStrings.xml")).findall("m:si", NS):
            shared.append("".join(t.text or "" for t in si.iter("{%s}t" % NS["m"])))
    wb = ET.fromstring(z.read("xl/workbook.xml"))
    rels = {r.get("Id"): r.get("Target") for r in ET.fromstring(z.read("xl/_rels/workbook.xml.rels")).findall("p:Relationship", NS)}
    os.makedirs(outdir, exist_ok=True)
    for i, sh in enumerate(wb.find("m:sheets", NS).findall("m:sheet", NS), 1):
        target = rels[sh.get("{%s}id" % NS["r"])]
        target = target.lstrip("/") if target.startswith("/") else "xl/" + target
        rows = []
        for row in ET.fromstring(z.read(target)).iter("{%s}row" % NS["m"]):
            cells = {}
            for c in row.findall("m:c", NS):
                v = c.find("m:v", NS)
                t = c.get("t")
                if t == "s" and v is not None:
                    val = shared[int(v.text)]
                elif t == "inlineStr":
                    val = "".join(x.text or "" for x in c.iter("{%s}t" % NS["m"]))
                else:
                    val = v.text if v is not None else ""
                cells[col(c.get("r"))] = val.replace("\t", " ").replace("\n", " ").replace("\r", " ")
            width = max(cells) + 1 if cells else 0
            rows.append([cells.get(k, "") for k in range(width)])
        name = "%d_%s.tsv" % (i, re.sub(r"[^A-Za-z0-9]+", "_", sh.get("name")))
        with open(os.path.join(outdir, name), "w") as out:
            for r in rows:
                out.write("\t".join(r) + "\n")
        print(name, len(rows), "rows")

main(sys.argv[1], sys.argv[2])
