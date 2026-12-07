package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadEvidence;
import ca.canada.inspection.pipeline.RunMonitor.Step;
import ca.canada.inspection.util.InputCheck;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;

/**
 * One in silico PCR run, for the command line and for the application alike. Its steps
 * ({@link Step}), in order, are all here; each is a class with a static entry point.
 */
public final class InSilicoPcrPipeline {
    private final PipelineConfig config;
    /** The run's monitor, which also keeps what the run says for its {@code log.txt}. */
    private final RunLog monitor;
    /**
     * Whether the output folder's reports are this run's to write and to remove: from the start in a folder
     * that held no run, and once the earlier run's files are removed in one that did ({@code --force}).
     */
    private boolean ownsFolder;
    /** Whether the run wrote its record: it is finished, and nothing that fails afterwards undoes it. */
    private boolean finished;
    /** Whether the folder holds an earlier run that this one replaces, once its primers and input are read. */
    private boolean replaces;

    public InSilicoPcrPipeline(PipelineConfig config, RunMonitor monitor) {
        this.config = Objects.requireNonNull(config, "config");
        this.monitor = new RunLog(Objects.requireNonNull(monitor, "monitor"));
    }

    /**
     * Runs every step, in a folder of its own: one that holds another run is refused, unless {@code --force}
     * ({@link PipelineDirectories#claim}). The record of the run is written at the end, at the head of
     * {@code log.txt}, and the run's messages after it; a run that fails or is cancelled leaves its messages there,
     * no record, and no report. The working files are removed, however the run ends, unless they are kept.
     */
    public RunResult run() {
        long startTime = System.nanoTime();
        monitor.info("Beginning Program Run");
        // The window's checks of the three paths, before the output folder is made: on the command line, a
        // primer file with a mistake, or an input that is not there, left an empty output folder behind, and an
        // output that is a file failed as "Unable to create directory".
        String problem = InputValidator.validate(config.inputs(), config.output(), config.primers());
        if (!problem.isEmpty()) {
            throw new PipelineException(problem);
        }
        RuntimeDependencies dependencies = RuntimeDependencies.discover();
        // Before the folder is taken, which makes the lock file: a run refused here leaves nothing it made.
        java.nio.file.Path lockFile = config.output().resolve(OutputLock.FILE_NAME);
        boolean leftNothing = !java.nio.file.Files.exists(config.output());
        boolean lockWasThere = java.nio.file.Files.exists(lockFile, java.nio.file.LinkOption.NOFOLLOW_LINKS);
        PipelineDirectories directories = PipelineDirectories.create(config.output());
        // One run at a time in an output folder, held until this run ends, however it ends.
        try (OutputLock ignored = OutputLock.take(directories.output(), monitor::warning)) {
            // Refused here, with nothing written: the folder of another run, of a run of 2.x, or someone's own.
            replaces = directories.claim(config.force(), config.inputs());
            ownsFolder = !replaces;
            try {
                RunResult result = run(startTime, dependencies, directories);
                monitor.addMessagesTo(directories.log());
                return result;
            } catch (RuntimeException | Error e) {
                if (finished) {
                    // After its record: the reports are whole, and the log keeps its record (a monitor that
                    // failed on the run's last message made it a run that "wrote no report", its reports there).
                    monitor.addMessagesTo(directories.log());
                } else if (ownsFolder) {
                    // No report: the tables of sites alone would be taken for a run's results.
                    if (!config.keepWork()) {
                        removeQuietly(directories::removeSites);
                    }
                    monitor.writeFailed(directories.log(), config, e);
                }
                throw e;
            } finally {
                if (!config.keepWork()) {
                    removeQuietly(directories::removeWork);
                }
            }
        } catch (OutputFolderHoldsARun e) {
            // The lock is let go: the folder is as it was found.
            if (!lockWasThere) {
                ca.canada.inspection.util.OutputFiles.deleteQuietly(lockFile);
            }
            if (leftNothing) {
                ca.canada.inspection.util.OutputFiles.deleteQuietly(config.output());
            }
            throw e;
        } finally {
            // The run's search ends with it: nothing searched afterwards is searched for its primers.
            SiteSearch.end();
        }
    }

    private RunResult run(long startTime, RuntimeDependencies dependencies, PipelineDirectories directories) {
        done(Step.DEPENDENCIES);
        // On Windows, the output folder and the installation first: the input check can take minutes, and
        // its samples are checked once they are known (below).
        WindowsPathLimit.check(directories, List.of());
        WindowsCodePage.check(config, dependencies, List.of());

        // The primer file first: a mistake there is found at once, not after reading every input.
        // Read only: nothing is written in the folder before the input is read too (an earlier run may be there).
        PrimerPanel primers = PrimerService.load(config, monitor::warning);
        // The Tm rule judges the sites of an assay that declares ta= at its own annealing temperature.
        PipelineConfig settings = PrimerService.withAnnealTemps(config, primers);
        // Site Tms on the run's threads (-t), not every core.
        ca.canada.inspection.pcr.SiteTable.tmThreads(config.threads());
        done(Step.PRIMERS);

        // What quick reads, in the check's own words: this line said "first read only" after the check had come to
        // read the lengths of the first thousand reads too.
        monitor.info("Checking the input files (" + (config.inputCheck() == InputCheck.Depth.FULL
                ? "every read; on the command line, --input-check quick reads " + InputCheck.QUICK_READS
                : "quick: " + InputCheck.QUICK_READS) + ")");
        InputCheck.Result checked = InputCheck.scan(config.inputs(), config.inputCheck(), config.threads(), config.output());
        if (checked.files() == 0) {
            throw new PipelineException(InputCheck.noInputFiles(config.inputs().getFirst()));
        }
        checked.warnings().forEach(line -> monitor.warning("Warning: " + line));
        List<InputCheck.Issue> issues = new ArrayList<>(checked.issues());
        Map<String, Sample> sampleMap = new LinkedHashMap<>(checked.samples());
        // A sample whose files' names would be too long for the file system stopped the run, every sample with
        // it (the reads of one hung it, BBDuk never ending): it is left out.
        List<InputCheck.Issue> named = new ArrayList<>(FileNameLimit.tooLong(directories, sampleMap.values()));
        // And one whose folder of working files would be a file the run writes there itself.
        named.addAll(directories.takenNames(sampleMap.values()));
        for (InputCheck.Issue issue : named) {
            if (sampleMap.remove(issue.sample()) != null) {
                issues.add(issue);
                monitor.warning("Warning: " + issue.line());
            }
        }
        if (sampleMap.isEmpty()) {
            // Every sample left out: empty reports ending as if the run had worked would be read as a result
            // (a workflow manager running one job per sample, given one truncated file, saw exit code 0).
            throw noSampleLeft(config);
        }
        // On Windows, the samples' paths, before anything of an earlier run is removed: a path too long fails
        // every program, with an obscure error.
        WindowsPathLimit.check(directories, sampleMap.values());
        WindowsCodePage.check(config, dependencies, sampleMap.values());
        // The primers and the input are read: the earlier run's files go now (--force), not before a mistake
        // in either could be found. All of them, or none.
        List<String> removed = directories.startWriting(replaces);
        ownsFolder = true;
        if (replaces) {
            monitor.info("--force: the files of the run the output folder held are removed ("
                    + String.join(", ", removed) + ")");
        }
        PrimerService.writeDatabase(directories, primers);
        PipelineContext context = new PipelineContext(settings, dependencies, directories, sampleMap, primers,
                // The reads' step adds the samples whose reads BBTools cannot read (FastqProcessor). An assembly
                // the search for primer sites cannot read fails the run (SiteSearchRunner): it adds none.
                ChildJavaMemory.budgetGiB(config.bbtoolsMemoryGiB()), issues, monitor);
        logRuntime(context);
        // The run's search for primer sites.
        SiteSearch.begin(primers, settings.ampliconOptions());
        RunSettings.lines(settings, context.hasFastqSamples()).forEach(monitor::info);
        // Worked out once, for the messages and the record: a degenerate panel can have thousands of sequences.
        List<String> oligoTms = settings.ampliconOptions().tmGate().oligoLines(primers);
        oligoTms.forEach(monitor::info);
        monitor.info("  Tools: " + dependencies.versions());
        done(Step.INPUT_CHECK);

        // FASTQ samples: baited and assembled into a mini-assembly, searched like an assembly.
        FastqProcessor.process(context);
        done(Step.READS);

        SiteSearchRunner.run(context);
        monitor.info("Completed the search for primer sites");
        done(Step.SITE_SEARCH);

        // FASTQ samples: products the mini-assembly missed, looked for in the reads themselves.
        ReadLevelStage.Settings search = ReadLevelStage.Settings.of(context);
        Map<String, ReadEvidence> readEvidence = Map.of();
        if (context.hasFastqSamples()) {
            // Reads keep the 3' rule as up to 3.0 (no flag line, since 3.1): their products are not flagged yet.
            Map<String, RuntimeException> failed = new java.util.concurrent.ConcurrentHashMap<>();
            int readSets = PipelineContext.fastqSamples(sampleMap).size();
            readEvidence = ReadLevelStage.run(search, directories, sampleMap, context.primers(),
                    settings.ampliconOptions().withoutThreePrimeFlag(), failed);
            leaveOutFailedSearches(context, failed, readSets);
            monitor.info("Completed read-level amplicon search");
        }
        done(Step.READ_SEARCH);

        // FASTQ samples: products longer than a read, looked for by extending reads.
        ReadExtensionStage.Result extension = ReadExtensionStage.Result.NONE;
        if (context.hasFastqSamples() && config.readExtension() != ReadExtensionCaller.Mode.OFF) {
            extension = ReadExtensionStage.run(ReadExtensionStage.Settings.of(context, search), directories,
                    sampleMap, context.primers(), settings.ampliconOptions().withoutThreePrimeFlag(), readEvidence);
            monitor.info("Completed read extension");
        }
        done(Step.READ_EXTENSION);

        RunResult result = ReportGenerator.write(context, readEvidence, extension, oligoTms);
        finished = true;
        // The record is written (log.txt): the run is finished, whatever happens from here.
        monitor.stepDone(Step.REPORTS);

        long seconds = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - startTime);
        monitor.info("Done in " + seconds + " seconds");
        return result;
    }

    /**
     * Leaves out of the run the samples whose read-level search failed with an exception (#184): named in a warning
     * and in the run's input issues as an error of this program, with the failure, its stack trace in the log, its
     * table of sites removed; the others are reported, and the run ends with exit code 3. When the fault cannot be the
     * samples' (several read sets, all failed; or the run's only sample) the run fails, as it did: so the rule of the
     * reads BBDuk refuses ({@link FastqProcessor#programAtFault}).
     */
    static void leaveOutFailedSearches(PipelineContext context, Map<String, RuntimeException> failed, int readSets) {
        if (failed.isEmpty()) {
            return;
        }
        List<String> names = failed.keySet().stream().sorted().toList();
        if (failed.size() == readSets && (readSets > 1 || context.samples().size() == 1)) {
            for (String name : names.subList(1, names.size())) {
                context.monitor().info("The read-level search of " + name + " failed too: " + failed.get(name));
            }
            throw new PipelineException("Read-level amplicon search failed", failed.get(names.getFirst()));
        }
        names.forEach(name -> {
            Sample sample = context.samples().remove(name);
            RuntimeException why = failed.get(name);
            java.io.StringWriter trace = new java.io.StringWriter();
            why.printStackTrace(new java.io.PrintWriter(trace));
            context.monitor().info("The read-level search of " + name + " failed:\n" + trace.toString().strip());
            // Its sites were written by the search for primer sites; the run reports nothing of it.
            ca.canada.inspection.util.OutputFiles.deleteQuietly(context.directories().sample(name).sitesTable());
            // A failure the user can act on (a full disk, a lost mount) says so; anything else is the program's.
            boolean theUsers = RunFailure.isForTheUser(why);
            String said = RunFailure.lines(why).stream().map(line -> line.strip().replaceFirst("^(Error|Cause): ", ""))
                    .collect(java.util.stream.Collectors.joining("; "));
            InputCheck.Issue issue = new InputCheck.Issue(name, sample == null ? List.of() : sample.files().stream()
                    .map(file -> file.getFileName().toString()).toList(),
                    theUsers ? "its read-level search failed" : "an error of insilicoPCR in its read-level search",
                    said + (theUsers ? " (its trace is in log.txt)"
                            : ". Please report it, with log.txt, which holds its trace"));
            context.inputIssues().add(issue);
            context.monitor().warning("Warning: " + issue.line());
        });
        if (context.samples().isEmpty()) {
            throw noSampleLeft(context.config());
        }
    }

    /**
     * The failure of a run that has no sample left to analyse, in one place for the input check and for the
     * reads' step. It said "every input file is faulty", which a file of long reads, or two samples with one
     * name, is not.
     */
    static PipelineException noSampleLeft(PipelineConfig config) {
        return new PipelineException("No sample of " + config.inputsText() + " can be analysed: every sample is left out"
                + " (each is named in a warning above)");
    }

    /**
     * Reports {@code step} done, then stops a cancelled run: no step after it starts, and a
     * stopped run writes no report and no record (a step may go on after a failed program).
     */
    private void done(Step step) {
        monitor.stepDone(step);
        if (monitor.isCancelled()) {
            throw new CancellationException("The run was cancelled.");
        }
    }

    /** A removal at the run's end, whose failure is clutter left behind, not the run's result. */
    private static void removeQuietly(Runnable removal) {
        try {
            removal.run();
        } catch (RuntimeException ignored) {
            // left in the folder
        }
    }

    private static void logRuntime(PipelineContext context) {
        RunMonitor monitor = context.monitor();
        int processors = Runtime.getRuntime().availableProcessors();
        if (context.config().threads() > processors) {
            // -t 1000 on 64 processors: 4 BBDuk runs of 250 threads each, slower, not faster.
            monitor.warning("Warning: " + context.config().threads() + " threads (-t) is more than the " + processors
                    + " processors the program sees: the threads take turns on them");
        }
        monitor.info("Application root: " + context.dependencies().appRoot());
        monitor.info("BBMap: " + context.dependencies().bbmapDirectory());
        monitor.info("Java: " + context.dependencies().javaCommand());
        monitor.info("Child Java memory: " + context.childJavaMemoryBudgetGiB() + " GB for the BBTools programs"
                + " running at once, at most " + ChildJavaMemory.MAX_CHILD_GIB + " GB each"
                + (context.config().bbtoolsMemoryGiB() > 0 ? " (--memory)"
                : " (three quarters of the memory insilicoPCR leaves free; --memory, or Memory for BBTools"
                + " in the window's FASTQ settings, sets it)"));
    }
}
