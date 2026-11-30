package ca.canada.inspection.report;

import java.nio.file.Path;

/**
 * The names of the files a run writes in its output folder (since 3.0): one run, one folder, each file under one
 * name. Up to 2.x a folder held run after run, {@code report.tsv} then {@code report(1).tsv}, in
 * {@code consolidated_report/}, and a script had to find which was the latest.
 */
public final class RunFiles {
    private RunFiles() {
    }

    /** The results as one document, for a program to read: the contract ({@link ResultsFile}). */
    public static final String RESULTS = "results.json";
    /** The manifest of the run: what it was run on, with what, and the files it wrote. */
    public static final String MANIFEST = "run.json";
    /** One row per product. */
    public static final String REPORT = "report.tsv";
    /** Every sample, analysed or not. */
    public static final String SAMPLES = "samples.tsv";
    /** The assays without a product, and why. */
    public static final String NO_PRODUCT = "no_product.tsv";
    /** FASTQ input only: what the reads show of the assays not reported. */
    public static final String FASTQ_DIAGNOSTICS = "fastq_diagnostics.tsv";
    /** The report as a page. */
    public static final String HTML = "report.html";
    /** The synthetic gel ({@code --gel}); a run of several gels writes {@code gel_page_001.png} and on. */
    public static final String GEL = "gel.png";
    /** The record of the run, then every message it gave. */
    public static final String LOG = "log.txt";
    /** The folder of the samples' accepted primer and probe sites, {@code sites/<sample>.tsv}. */
    public static final String SITES = "sites";
    /** The folder of a run's working files, removed when it ends unless they are kept ({@code --keep-work}). */
    public static final String WORK = "work";

    /** The file named {@code name} of the run that wrote {@code report}: beside it. */
    public static Path beside(Path report, String name) {
        return report.resolveSibling(name);
    }
}
