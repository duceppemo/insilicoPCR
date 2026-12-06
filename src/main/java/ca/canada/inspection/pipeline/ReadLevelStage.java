package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadEvidence;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FASTQ mode: searches the first-pass baited reads directly for amplicons, so a
 * target the mini-assembly omitted or split (#7) can still be called when single
 * reads or merged pairs hold it. A step of {@link InSilicoPcrPipeline}, run while the
 * run's search for primer sites goes on ({@link SiteSearch}).
 */
public final class ReadLevelStage {

    /**
     * @param threads            total threads; split between samples searched in parallel
     * @param minSupportFraction share of informative reads required for a read-level call
     * @param monitor            where program output goes, and whether the run was cancelled
     */
    public record Settings(int threads, double minSupportFraction, RunMonitor monitor, int memoryBudgetGiB) {
        public Settings {
            ReadLevelCaller.requireFraction(minSupportFraction);
            if (threads < 1) {
                throw new IllegalArgumentException("threads must be >= 1");
            }
            Objects.requireNonNull(monitor, "monitor");
        }

        /** The settings of a run. */
        static Settings of(PipelineContext context) {
            return new Settings(context.config().threads(), context.config().readMinFraction(), context.monitor(),
                    context.childJavaMemoryBudgetGiB());
        }
    }

    private ReadLevelStage() {
    }

    /** @return read-level evidence per FASTQ sample name; a sample that fails fails the stage */
    public static Map<String, ReadEvidence> run(Settings settings, PipelineDirectories directories,
                                                Map<String, Sample> samples,
                                                PrimerPanel primers, AmpliconOptions options) {
        Map<String, RuntimeException> failed = new ConcurrentHashMap<>();
        Map<String, ReadEvidence> evidence = run(settings, directories, samples, primers, options, failed);
        if (!failed.isEmpty()) {
            throw new PipelineException("Read-level amplicon search failed", failed.values().iterator().next());
        }
        return evidence;
    }

    /**
     * The read-level evidence of each FASTQ sample, by name. A sample whose search or calls fail with an exception
     * is put in {@code failed} with it, and the others go on (#184): its caller leaves it out of the run. An
     * {@link Error} (out of memory) or a cancelled run still ends the stage.
     */
    public static Map<String, ReadEvidence> run(Settings settings, PipelineDirectories directories,
                                                Map<String, Sample> samples, PrimerPanel primers,
                                                AmpliconOptions options, Map<String, RuntimeException> failed) {
        List<Sample> fastq = PipelineContext.fastqSamples(samples);
        if (fastq.isEmpty()) {
            return Map.of();
        }
        // Samples run in parallel, as many as the threads; each search waits for its share of this program's heap
        // (HeapGate, #184): it was counted against the memory of BBTools' programs, 2 GiB a search, as when blastn
        // searched, and dozens of large samples ran out of a heap of 30 GB. Each search has its share of the threads.
        int atOnce = Math.clamp(settings.threads(), 1, fastq.size());
        int threadsEach = ChildJavaMemory.searchThreads(settings.threads(), atOnce);
        Map<String, ReadEvidence> evidence = new ConcurrentHashMap<>();
        ParallelStageRunner.run("Read-level amplicon search", fastq, atOnce, settings.monitor(), sample -> {
            try {
                evidence.put(sample.getName(), searchSample(settings, threadsEach,
                        directories.sample(sample.getName()), sample, primers, options));
            } catch (java.util.concurrent.CancellationException cancelled) {
                throw cancelled;
            } catch (RuntimeException failure) {
                failed.put(sample.getName(), failure);
            }
        }, ParallelStageRunner.Progress.NONE);
        return Map.copyOf(evidence);
    }

    private static ReadEvidence searchSample(Settings settings, int threadsEach, SampleFiles files, Sample sample,
                                             PrimerPanel primers, AmpliconOptions options) {
        String name = sample.getName();
        Path fasta = files.baitedReadsFasta();
        Path hitsFile = files.baitedReadsHits();
        boolean paired = sample.isPaired();
        // Unpaired, the reads were searched as the anchors of the second bait were found (BaitAnchors), and are
        // written the same again; their hits are this run's, which deleted any earlier.
        boolean searched = !paired && Files.isRegularFile(hitsFile);
        BaitedReads.ReadSet reads = BaitedReads.write(readInputs(files, paired), paired, fasta);
        if (reads.lengths().isEmpty()) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(hitsFile); // no stale hits from an earlier run in this folder
            return new ReadEvidence(Map.of(), Map.of(), Map.of());
        }
        // The search and the calls from its sites hold memory in proportion to the reads (#184).
        try (HeapGate.Lease lease = HeapGate.RUN.reserve(fasta)) {
            if (!searched) {
                searchReads(settings, threadsEach, fasta, hitsFile);
            }
            return callFromHits(name, hitsFile, fasta, reads, primers, options, settings.minSupportFraction());
        }
    }

    /**
     * Calls amplicons from the primer sites on a sample's baited reads, their file rewritten as the
     * sites the rules accept ({@link SitesFile#keepAccepted}).
     *
     * @param hitsFile the sites of the primers on the reads of {@code fasta}, as the search wrote them
     * @param fasta    the reads searched, as written by {@link BaitedReads#write}
     */
    static ReadEvidence callFromHits(String name, Path hitsFile, Path fasta, BaitedReads.ReadSet reads,
                                     PrimerPanel primers, AmpliconOptions options,
                                     double minSupportFraction) {
        // The reads' hits, not a sample: the sample is the one of its own name, with its files.
        Hits readHits = new Hits();
        reads.descriptions().forEach(readHits::describe);
        SitesFile.keepAccepted(hitsFile, primers, options, readHits);
        return ReadLevelCaller.evaluate(name, readHits, reads.lengths(), reads.fragments(), primers, options,
                minSupportFraction, readIds -> BaitedReads.sequences(fasta, readIds));
    }

    /** Searches the reads of {@code fasta} for the primers, as contigs are searched. */
    static void searchReads(Settings settings, int threadsEach, Path fasta, Path hitsFile) {
        SitesFile.search(fasta, threadsEach, hitsFile);
    }

    /**
     * The reads to search: merged pairs plus unmerged mates for paired input (BBMerge
     * ran this run), the first-pass reads otherwise. Decided from the input, not from
     * which files exist: a reused output folder may hold an earlier run's merge output.
     */
    static List<Path> readInputs(SampleFiles files, boolean paired) {
        if (paired) {
            return List.of(files.mergedReads(), files.unmergedReads());
        }
        return List.of(files.targetMatches());
    }

}
