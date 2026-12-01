package ca.canada.inspection.pipeline;

import ca.canada.inspection.gel.GelImageWriter;
import ca.canada.inspection.gel.SyntheticGelImage;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadEvidence;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.SplitAcrossContigs;
import ca.canada.inspection.report.ConsolidatedReport;
import ca.canada.inspection.report.HtmlReport;
import ca.canada.inspection.util.SequenceFileUtils;
import ca.canada.inspection.util.Version;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;

/**
 * The last step of a run: writes {@code report.tsv}, the FASTQ diagnostics, the HTML report,
 * the {@code --gel} image and the record in {@code log.txt}, from the hits and the calls of the steps
 * before it.
 */
public final class ReportGenerator {
    private ReportGenerator() {
    }

    /**
     * @param readEvidence what the read-level search found, per FASTQ sample; empty without one
     * @param extension    what extending reads found; {@link ReadExtensionStage.Result#NONE} when not run
     * @param oligoTms     each oligo's Tm on a perfect match, as the run's log gave them
     *                     ({@link ca.canada.inspection.pcr.TmGate#oligoLines})
     */
    public static RunResult write(PipelineContext context, Map<String, ReadEvidence> readEvidence,
                                  ReadExtensionStage.Result extension, List<String> oligoTms) {
        RunMonitor monitor = context.monitor();
        // The run's rows, made once: the report file, the HTML report and the gel all show these.
        Map<String, Map<String, String>> readsReportedUnder = new HashMap<>();
        Map<String, java.util.Set<String>> readsWithoutProbe = new HashMap<>();
        // By sample, then assay: the rows that stand for a product the assay shares with another of its reaction.
        Map<String, Map<String, List<Products.Shared>>> listedUnder = new HashMap<>();
        List<ReportRow> rows = withReadSupport(Products.ofRun(context.samples(), context.primers(),
                context.config().ampliconOptions(),
                extraRows(context, readEvidence, extension, readsReportedUnder, readsWithoutProbe, listedUnder)),
                readEvidence);
        // Those of the contigs, with those of the reads.
        context.samples().forEach((name, sample) -> Products.listedUnderAnother(sample, context.primers(),
                context.config().ampliconOptions()).forEach((assay, standIns) -> listedUnder
                .computeIfAbsent(name, ignored -> new HashMap<>())
                .computeIfAbsent(assay, ignored -> new ArrayList<>()).addAll(standIns)));
        // What this step writes: removed when the run is stopped meanwhile, or a file cannot be written (a full
        // disk), so that the run leaves no report, as the window says (a report without its record would be no
        // run's, and the next run would number its report after it).
        List<Path> written = new ArrayList<>();
        try {
            return write(context, readEvidence, extension, oligoTms, rows, readsReportedUnder, readsWithoutProbe,
                    listedUnder, written);
        } catch (RuntimeException | Error e) {
            // An error too (memory that ran out on a very large run): reports left whole beside a log that says
            // the run failed are what this removal is for.
            for (Path file : written) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException ignored) {
                    // left, named by no record
                }
            }
            throw e;
        }
    }

    /**
     * {@code rows} with the reads' counts on the products of each FASTQ sample's mini-assembly that reads hold
     * whole ({@link ReadLevelCaller#withReadSupport}).
     */
    static List<ReportRow> withReadSupport(List<ReportRow> rows, Map<String, ReadEvidence> readEvidence) {
        if (readEvidence.isEmpty()) {
            return rows;
        }
        List<ReportRow> labelled = new ArrayList<>(rows.size());
        for (ReportRow row : rows) {
            ReadEvidence reads = readEvidence.get(row.sample());
            labelled.add(reads == null ? row : ReadLevelCaller.withReadSupport(List.of(row), reads).getFirst());
        }
        return List.copyOf(labelled);
    }

    /**
     * What the log says of the minority products of a mini-assembly: the report lists them, labelled, and the
     * diagnostics have no row for an assay its mini-assembly reports. Empty for none. Each row of the report is
     * one, named with its contig, and as the version without its probe when it is that one (two contigs of one
     * size and counts were counted as one product). The share is the one of the run: "a minority of the reads" was
     * untrue of a product most reads hold, under a share above a half.
     *
     * @param readMinFraction the share of the informative reads a call needs ({@code --read-min-fraction})
     */
    static String minorityOfMiniAssembly(List<ReportRow> rows, double readMinFraction) {
        List<String> named = rows.stream()
                .filter(row -> row.minority() && row.source() instanceof ReportRow.Source.Assembly)
                .map(row -> row.sample() + " " + row.assay() + " (" + row.size() + " bp on "
                        + ca.canada.inspection.pcr.FastqDiagnostics.shortName(row.contig())
                        + (row.detected() ? "" : ", without its probe") + ", "
                        + row.readSupport().supporting() + " of " + row.readSupport().informative() + " reads)")
                .toList();
        if (named.isEmpty()) {
            return "";
        }
        boolean one = named.size() == 1;
        return named.size() + (one ? " product of a mini-assembly is" : " products of a mini-assembly are each")
                +  " held by under " + ReadLevelCaller.threshold(readMinFraction) + " (--read-min-fraction) of the reads"
                + " that could hold " + (one ? "it, and reported as a minority product (the row"
                : "it, and reported as minority products (rows") + " with Minority 'yes' in the report; contamination"
                + " or mixed sample?): " + String.join(", ", named);
    }

    private static void stopIfCancelled(RunMonitor monitor) {
        if (monitor.isCancelled()) {
            throw new CancellationException("The run was cancelled (reports).");
        }
    }

    private static RunResult write(PipelineContext context, Map<String, ReadEvidence> readEvidence,
                                   ReadExtensionStage.Result extension, List<String> oligoTms, List<ReportRow> rows,
                                   Map<String, Map<String, String>> readsReportedUnder,
                                   Map<String, java.util.Set<String>> readsWithoutProbe,
                                   Map<String, Map<String, List<Products.Shared>>> listedUnder, List<Path> written) {
        RunMonitor monitor = context.monitor();
        // The TSV file and the list of results.json are both written from one table, by the same code.
        ca.canada.inspection.report.Table products = ConsolidatedReport.table(rows, context.primers());
        Path report = ConsolidatedReport.write(context.directories().report(), products);
        written.add(report);
        monitor.info("Report written to " + report);
        ca.canada.inspection.report.Table samples = ca.canada.inspection.report.SamplesReport.table(
                context.samples().values(), context.inputIssues(), rows);
        written.add(ca.canada.inspection.report.SamplesReport.write(report, samples));
        List<ca.canada.inspection.pcr.NoProduct> noProducts = ca.canada.inspection.pcr.NoProduct.of(context.samples(),
                context.primers(), context.config().ampliconOptions(), rows, readsReportedUnder, readsWithoutProbe);
        ca.canada.inspection.report.Table withoutProduct = ca.canada.inspection.report.NoProductReport.table(noProducts);
        written.add(ca.canada.inspection.report.NoProductReport.write(report, withoutProduct));
        if (context.config().gel()) {
            // From the rows: the run has them, and need not read its report back.
            written.addAll(GelImageWriter.write(rows, context.primers().expectedSizes(),
                    SyntheticGelImage.defaultPng(report), context.samples().keySet(), monitor::info, monitor::warning));
        }
        stopIfCancelled(monitor);
        FastqDiagnosticsStage.Result diagnostics = FastqDiagnosticsStage.run(report, context.samples(), context.directories(),
                context.primers(), context.config().ampliconOptions(), readEvidence, extension);
        if (diagnostics.file() != null) {
            written.add(diagnostics.file());
        }
        diagnostics.logLines().forEach(monitor::warning);
        List<SplitAcrossContigs.Split> splits = assemblySplits(context);
        splits.forEach(split -> monitor.warning("Warning: " + split.message()));
        String minorityContigs = minorityOfMiniAssembly(rows, context.config().readMinFraction());
        if (!minorityContigs.isEmpty()) {
            monitor.warning("Warning: " + minorityContigs);
        }
        HtmlReport.Input page = new HtmlReport.Input(report, rows, context.samples().keySet(), fastqSampleNames(context.samples()),
                context.primers(), diagnostics.findings(),
                RunSettings.details(Version.VERSION, context.config(), context.hasFastqSamples(),
                        context.dependencies().versions(), context.primers().mixGroups().groups(),
                        context.primers().degenerate()),
                context.inputIssues(), splits, noProducts, listedUnder, context.config().readMinFraction());
        Path html = HtmlReport.write(page);
        written.add(html);
        monitor.info("HTML report written to " + html);
        // The results as one document, for a program: the same tables, and the calls of the page's grid.
        // One time for the two documents: when the run's reports were written, UTC to the second.
        String date = java.time.Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
        written.add(ca.canada.inspection.report.ResultsFile.write(page, date, samples, products, withoutProduct,
                ca.canada.inspection.report.FastqDiagnosticsReport.table(diagnostics.findings())));
        List<String> qaLines = new ArrayList<>(QaLogWriter.inputIssueLines(context.inputIssues()));
        qaLines.addAll(context.primers().expectedSizes().qaLogLines());
        qaLines.addAll(context.primers().mixGroups().qaLogLines());
        qaLines.addAll(oligoTms);
        qaLines.addAll(diagnostics.qaLogLines());
        if (!minorityContigs.isEmpty()) {
            qaLines.add("FASTQ mode WARNING: " + minorityContigs);
        }
        if (!noProducts.isEmpty()) {
            qaLines.add(noProductLine(noProducts, rows, ca.canada.inspection.report.RunFiles.NO_PRODUCT));
        }
        splits.forEach(split -> qaLines.add("Primers at contig ends: " + split.message()));
        // The record (log.txt) marks the run finished and names its report: a run stopped before it does not
        // write it, and the folder's log still names the last finished run's report.
        stopIfCancelled(monitor);
        // The manifest, of every file written so far; then the record, which marks the run finished.
        written.add(Manifest.write(context, page.runDetails(), date, List.copyOf(written)));
        QaLogWriter.write(context, Version.VERSION, report, qaLines);
        return new RunResult(report, html, List.copyOf(context.samples().keySet()),
                context.inputIssues().stream().map(ca.canada.inspection.util.InputCheck.Issue::sample).distinct().toList());
    }

    /**
     * The rows to append to each FASTQ sample's own, keyed by sample name: the products called
     * from single reads that the mini-assembly does not report, then those called by
     * extending reads.
     */
    static Map<String, List<ReportRow>> extraRows(PipelineContext context, Map<String, ReadEvidence> readEvidence,
                                                  ReadExtensionStage.Result extension) {
        return extraRows(context, readEvidence, extension, new HashMap<>(), new HashMap<>(), new HashMap<>());
    }

    /**
     * As {@link #extraRows(PipelineContext, Map, ReadExtensionStage.Result)}, each product of a multiplex
     * ({@code mix=}) once ({@link Products#readRowsOncePerReaction}); per sample, the assays whose read products
     * are reported under another assay are put in {@code reportedUnder}, with that assay; those whose product
     * the reads hold without its probe, with no row of their own for it, in {@code withoutProbe}.
     */
    static Map<String, List<ReportRow>> extraRows(PipelineContext context, Map<String, ReadEvidence> readEvidence,
                                                  ReadExtensionStage.Result extension,
                                                  Map<String, Map<String, String>> reportedUnder,
                                                  Map<String, java.util.Set<String>> withoutProbe,
                                                  Map<String, Map<String, List<Products.Shared>>> listedUnder) {
        Map<String, List<ReportRow>> rows = new HashMap<>();
        readEvidence.forEach((sampleName, reads) -> {
            Sample sample = context.samples().get(sampleName);
            if (sample != null) {
                List<ReportRow> sampleRows = ReadLevelCaller.reportRows(sample, context.primers(),
                        context.config().ampliconOptions(), reads);
                if (!sampleRows.isEmpty()) {
                    rows.put(sampleName, new ArrayList<>(sampleRows));
                }
            }
        });
        extension.rows().forEach((sample, list) ->
                rows.computeIfAbsent(sample, ignored -> new ArrayList<>()).addAll(list));
        rows.replaceAll((sample, list) -> {
            Map<String, String> merged = new HashMap<>();
            java.util.Set<String> dropped = new java.util.HashSet<>();
            Map<String, List<Products.Shared>> standIns = new HashMap<>();
            List<ReportRow> once = Products.readRowsOncePerReaction(list, context.primers(), merged, dropped, standIns);
            standIns.forEach((assay, kept) -> listedUnder.computeIfAbsent(sample, ignored -> new HashMap<>())
                    .computeIfAbsent(assay, ignored -> new ArrayList<>()).addAll(kept));
            if (!merged.isEmpty()) {
                reportedUnder.put(sample, Map.copyOf(merged));
            }
            if (!dropped.isEmpty()) {
                // Their product is in the reads without their probe, in the report under another assay's row.
                withoutProbe.put(sample, java.util.Set.copyOf(dropped));
            }
            return new ArrayList<>(once);
        });
        return rows;
    }

    /**
     * The QA log's line on {@code noProducts}: the assays of a sample without a product, and apart, those with a
     * product in {@code rows} that their probe does not detect (the report lists it: "no product" was untrue of
     * them), and those whose product is reported under another assay of their reaction ({@code mix=}), which
     * made one.
     */
    static String noProductLine(List<ca.canada.inspection.pcr.NoProduct> noProducts, List<ReportRow> rows,
                                String file) {
        java.util.Set<List<String>> notDetected = new java.util.HashSet<>();
        rows.stream().filter(row -> !row.detected()).forEach(row -> notDetected.add(List.of(row.sample(), row.assay())));
        List<ca.canada.inspection.pcr.NoProduct> without = noProducts.stream()
                .filter(row -> !notDetected.contains(List.of(row.sample(), row.assay()))).toList();
        List<ca.canada.inspection.pcr.NoProduct> undetected = noProducts.stream()
                .filter(row -> notDetected.contains(List.of(row.sample(), row.assay()))).toList();
        List<String> parts = new ArrayList<>();
        String none = counted(without, false);
        String merged = counted(noProducts, true);
        String withoutProbe = counted(undetected, false);
        if (!none.isEmpty()) {
            parts.add("no product for " + none);
        }
        if (!withoutProbe.isEmpty()) {
            parts.add("a product its probe does not detect for " + withoutProbe);
        }
        if (!merged.isEmpty()) {
            parts.add("a product reported under another assay of the reaction (mix=) for " + merged);
        }
        String line = String.join("; ", parts);
        return Character.toUpperCase(line.charAt(0)) + line.substring(1) + ": " + file
                + (none.isEmpty() && withoutProbe.isEmpty() ? " says which" : " says why");
    }

    /** {@code 51 assay-sample pair(s) (3 assays)}: the rows of {@code noProducts} merged or not; empty for none. */
    private static String counted(List<ca.canada.inspection.pcr.NoProduct> noProducts, boolean merged) {
        List<ca.canada.inspection.pcr.NoProduct> rows = noProducts.stream()
                .filter(row -> row.reportedUnderAnother() == merged).toList();
        long pairs = rows.stream().map(row -> List.of(row.sample(), row.assay())).distinct().count();
        long assays = rows.stream().map(ca.canada.inspection.pcr.NoProduct::assay).distinct().count();
        return pairs == 0 ? "" : pairs + " assay-sample pair(s) (" + assays + " assay(s))";
    }

    /** Assays of the assembly samples with no product whose primers point off contig ends. */
    private static List<SplitAcrossContigs.Split> assemblySplits(PipelineContext context) {
        List<SplitAcrossContigs.Split> splits = new ArrayList<>();
        for (Sample sample : context.samples().values()) {
            if (!sample.isFastq()) {
                splits.addAll(SplitAcrossContigs.find(sample, context.primers(), context.config().ampliconOptions(),
                        () -> sequenceLengths(context, sample)));
            }
        }
        return splits;
    }

    private static Map<String, Integer> sequenceLengths(PipelineContext context, Sample sample) {
        // Read as the sample was searched (FastaSummary); the file again only for a sample searched otherwise.
        Map<String, Integer> known = sample.hits().lengths();
        if (!known.isEmpty()) {
            return known;
        }
        Map<String, Integer> lengths = new HashMap<>();
        context.searchedFasta(sample).stream().filter(Files::isRegularFile)
                .forEach(file -> lengths.putAll(SequenceFileUtils.sequenceLengths(file)));
        return lengths;
    }

    /** Names of the samples given as reads. */
    private static java.util.Set<String> fastqSampleNames(Map<String, Sample> samples) {
        java.util.Set<String> names = new java.util.TreeSet<>();
        samples.forEach((name, sample) -> {
            if (sample.isFastq()) {
                names.add(name);
            }
        });
        return names;
    }
}
