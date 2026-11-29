package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** The step that searches every sample's sequences for the primers and probes ({@link SiteSearch}). */
public final class SiteSearchRunner {
    private SiteSearchRunner() {
    }

    /**
     * Searches every sample's FASTA: an assembly as it was given, a FASTQ sample's mini-assembly. Several samples
     * at a time, within the memory budget, the threads left over going to each search.
     */
    public static void run(PipelineContext context) {
        List<Sample> samples = List.copyOf(context.samples().values());
        int threads = context.config().threads();
        int atOnce = ChildJavaMemory.searchesAtOnce(context.childJavaMemoryBudgetGiB(), threads, samples.size());
        int each = ChildJavaMemory.searchThreads(threads, atOnce);
        if (atOnce < Math.min(threads, samples.size())) {
            context.monitor().info(atOnceLine(atOnce, each, context.childJavaMemoryBudgetGiB()));
        }
        ParallelStageRunner.run("The search for primer sites", samples, atOnce, context.monitor(),
                sample -> search(context, sample, each), context.monitor()::sampleProgress);
    }

    /** What the log says when the memory budget, not the threads, sets how many samples are searched at once. */
    static String atOnceLine(int atOnce, int each, int budgetGiB) {
        return "Search for primer sites: " + atOnce + (atOnce == 1 ? " sample" : " samples") + " at a time, each"
                + " with " + each + (each == 1 ? " thread" : " threads") + " (within " + budgetGiB + " GB)";
    }

    /** The FASTA file searched for {@code sample} ({@link PipelineContext#searchedFasta}): one, always. */
    private static Path query(PipelineContext context, Sample sample) {
        List<Path> searched = context.searchedFasta(sample);
        // The input check leaves out a FASTA sample of more than one file.
        if (searched.size() != 1) {
            throw new IllegalStateException("Sample " + sample.getName() + " is not one FASTA file: " + searched);
        }
        return searched.getFirst();
    }

    private static void search(PipelineContext context, Sample sample, int threads) {
        // The table is named after the sample, not the file, so that it is read back for that
        // sample whatever the file is called (SampleFiles.blastReport).
        Path query = query(context, sample);
        context.directories().createSampleDirectory(sample.getName());
        Path sites = context.directories().sample(sample.getName()).blastReport();

        // Its descriptions, lengths and circles, read in one pass. Its circles (a plasmid marked circular=true, a
        // contig of the mini-assembly closing on itself) are searched as circles: a product across the origin is
        // one a PCR makes.
        ca.canada.inspection.util.FastaSummary summary;
        try {
            summary = ca.canada.inspection.util.FastaSummary.of(query, context.config().tadpole().k());
        } catch (IOException | java.io.UncheckedIOException e) {
            throw new PipelineException("Unable to read " + query + " before it is searched for the primers", e);
        }
        Map<String, Integer> circles = summary.circles();
        circles.forEach(sample.hits()::circular);
        // The file as it is, circles and long sequences included.
        SiteSearch.ofRun().search(query, circles, threads, sites, false);
        sample.hits().describeAll(summary.descriptions(), summary.lengths());
        // The sites the rules accept, kept in the sample's table and taken for its products, in one pass.
        java.util.Set<String> missing = BlastTsv.keepAccepted(sites, List.of(query), context.primers(),
                context.config().ampliconOptions(), sample.hits(), true);
        String warning = ca.canada.inspection.pcr.BlastHits.missingWarning(missing, List.of(query));
        if (!warning.isEmpty()) {
            context.monitor().warning(warning);
        }
    }
}
