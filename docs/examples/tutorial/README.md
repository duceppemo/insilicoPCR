# Tutorial example files

The primer file and the reports of the [tutorial](https://github.com/duceppemo/insilicoPCR/wiki/Tutorial-Mixed-PCR-qPCR), from a run of insilicoPCR 3.1.1 on its four public samples with default settings.

| File | What it is |
|---|---|
| [`listeria_assays.fasta`](listeria_assays.fasta) | The two *hly* assays, with their product sizes and published annealing temperatures declared (`size=`, `ta=`) |
| [`report.tsv`](report.tsv) | Consolidated report: one row per amplicon |
| [`results.json`](results.json) | The same results as one document, for a program to read: the tables of `report.tsv`, `samples.tsv`, `no_product.tsv` and `fastq_diagnostics.tsv` with their values typed, and the call of each sample for each assay |
| [`samples.tsv`](samples.tsv) | Every sample of the run, with its number of products and how many are detected: the two *L. innocua* samples have `0` |
| [`no_product.tsv`](no_product.tsv) | Every sample and assay without a product (the two *L. innocua* samples), with each primer that has no acceptable site, its best site and that site's Tm |
| [`fastq_diagnostics.tsv`](fastq_diagnostics.tsv) | For the read sets: assays missed although their primers are in the reads. Only its header in this run (without `ta=55` on `hly702-F`, it lists `hly702` on `SRR17090570`) |
| [`report.html`](report.html) | HTML report. Download it and open it in a web browser; GitHub only shows its source |
