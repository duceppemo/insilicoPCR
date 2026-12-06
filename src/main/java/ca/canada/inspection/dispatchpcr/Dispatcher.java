package ca.canada.inspection.dispatchpcr;

import ca.canada.inspection.util.Numbers;

import ca.canada.inspection.insilicopcr.MainRun;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.pcr.TmGate;
import ca.canada.inspection.pipeline.ChildJavaMemory;
import ca.canada.inspection.pipeline.ExternalProcessTracker;
import ca.canada.inspection.pipeline.InSilicoPcrPipeline;
import ca.canada.inspection.pipeline.PipelineConfig;
import ca.canada.inspection.pipeline.RunFailure;
import ca.canada.inspection.pipeline.RunMonitor;
import ca.canada.inspection.pipeline.TadpoleOptions;
import ca.canada.inspection.util.Version;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.HelpFormatter;
import org.apache.commons.cli.Option;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;

import java.io.PrintStream;
import java.io.PrintWriter;

/** The entry point: the application without arguments, the command line with them. */
public final class Dispatcher {

    private Dispatcher() {
    }

    public static void main(String[] args) {
        if (args.length == 0) {
            MainRun.main(args);
            return;
        }
        int exitCode = run(args, System.out, System.err);
        if (exitCode != 0) {
            System.exit(exitCode);
        }
    }

    /**
     * Runs the command line.
     *
     * @return the exit code: 0 done, 1 the run started and failed (a primer file refused for what it holds, no
     *         sample that can be analysed, a program that failed), 2 the command line cannot be used as given (an
     *         option unknown, given twice, or with a wrong value; a path that does not exist; an output folder that
     *         is the input folder or a file, or, since 3.0, that already holds a run or someone's files under the
     *         names a run writes): nothing was started; 3 the run finished and wrote its reports, but
     *         left samples out (a faulty file, long reads), unless {@code --allow-partial} is given (since 3.0;
     *         before, 0: a script could not tell such a run from a complete one without reading its reports)
     */
    static int run(String[] args, PrintStream out, PrintStream err) {
        Options options = options();
        PipelineConfig config;
        boolean allowPartial;
        // Only the command line is checked here: a failure of the run is not a usage error.
        try {
            CommandLine cmd = new DefaultParser().parse(options, args);
            // First: -v -v printed the version and exited 0, as an option given twice exits 2.
            CliConfig.checkGivenOnce(cmd);
            if (cmd.hasOption("help")) {
                printHelp(out, options);
                return 0;
            }
            if (cmd.hasOption("version")) {
                out.println("insilicoPCR " + Version.VERSION);
                return 0;
            }
            // "C:\my data\" -p ...: the backslash kept the quote, and -i took the rest of the line.
            CliConfig.checkQuotes(cmd);
            if (!cmd.getArgList().isEmpty()) {
                // What follows -i is its files and folders (several since 3.0); a word after another option's
                // value is none of them: an unquoted path with a space, or files listed in the wrong place.
                throw new IllegalArgumentException("Unexpected argument(s): " + String.join(" ", cmd.getArgList())
                        + ". Give the files and folders to analyse right after -i, and quote a path with spaces.");
            }
            config = CliConfig.from(cmd).withCommand(java.util.List.of(args));
            allowPartial = cmd.hasOption(ALLOW_PARTIAL);
        } catch (ParseException | IllegalArgumentException e) {
            // The message and where to look, on standard error: the 82 lines of the help on standard output buried
            // it, and went into the output a script reads.
            err.println("Error: " + CliConfig.removedOption(e).orElse(e.getMessage()));
            err.println("Run insilicoPCR --help for the options.");
            return 2;
        }
        try {
            RUNNING.set(true);
            ca.canada.inspection.pipeline.RunResult result;
            try {
                result = new InSilicoPcrPipeline(config, consoleMonitor()).run();
            } finally {
                RUNNING.set(false);
            }
            if (result.partial()) {
                // The reports are written, for the samples analysed: a script must not take the run for a
                // complete one. Each sample left out was named, with why, when it was. The count and the names
                // are the run's last line with --allow-partial too: the option changes the exit code, and the
                // line was gone with it.
                err.println(result.leftOut() + (allowPartial ? " (--" + ALLOW_PARTIAL + ": exit code 0)."
                        : ". Exit code " + PARTIAL + "; give --" + ALLOW_PARTIAL + " for 0."));
                return allowPartial ? 0 : PARTIAL;
            }
            return 0;
        } catch (ca.canada.inspection.pipeline.OutputFolderHoldsARun e) {
            // Nothing was started, and nothing written: the folder given cannot be this run's.
            RunFailure.lines(e).forEach(err::println);
            return 2;
        } catch (java.util.concurrent.CancellationException e) {
            // Killed (kill, Ctrl-C, a workflow manager stopping its job): its programs are stopped, which is
            // no fault to show a trace of.
            err.println("Run cancelled");
            return 1;
        } catch (RuntimeException | OutOfMemoryError e) {
            // A failure the user can act on is its message; anything else is a bug and
            // keeps the stack trace a report of it needs. Out of memory, bare or as the cause of a step's failure,
            // says how to give the program more (#184).
            if (RunFailure.ranOutOfHeap(e)) {
                RunFailure.outOfHeapLines().forEach(err::println);
            } else if (RunFailure.isForTheUser(e)) {
                RunFailure.lines(e).forEach(err::println);
            } else {
                e.printStackTrace(err);
            }
            return 1;
        }
    }

    /** The exit code of a run that finished and left samples out. */
    static final int PARTIAL = 3;
    /** The option that gives such a run the exit code 0. */
    static final String ALLOW_PARTIAL = "allow-partial";

    /** Whether a run is under way: a run stopped by a signal says so ({@link #consoleMonitor}). */
    private static final java.util.concurrent.atomic.AtomicBoolean RUNNING = new java.util.concurrent.atomic.AtomicBoolean();
    /** What a run stopped by a signal says. */
    static final String STOPPED = "insilicoPCR was stopped before the run ended: its programs are stopped, and its"
            + " reports are missing or incomplete (log.txt is written only by a run that ends), and its working"
            + " files are left in the output folder (work/): the next run into it needs --force";

    /**
     * The console, with the external programs tracked: killed with this program (kill, a workflow
     * manager stopping its job, Task Manager), which left them running and writing, holding their
     * memory, with nothing to stop them.
     */
    static RunMonitor consoleMonitor() {
        ExternalProcessTracker programs = new ExternalProcessTracker();
        Runtime.getRuntime().addShutdownHook(Thread.ofPlatform().name("stop external programs").unstarted(() -> {
            programs.destroyAll();
            if (RUNNING.get()) {
                // Ctrl-C or kill: the run ended with nothing said, its reports missing or cut short.
                System.err.println(STOPPED);
            }
        }));
        return new RunMonitor() {
            @Override
            public ExternalProcessTracker processes() {
                return programs;
            }

            // Once killed, a program that stops is the run being stopped, not a failure to report
            // ("Tadpole failed with exit code 137") nor a step to go on from.
            @Override
            public boolean isCancelled() {
                return programs.isShutDown();
            }
        };
    }

    /** Package-private for unit tests. */
    static Options options() {
        Options options = new Options();
        options.addOption(Option.builder("i").longOpt("input").hasArgs().argName("path ...")
                .desc("Input: one or more files or folders of .fasta/.fastq files (the files directly in a folder:"
                        + " subfolders are not read)").build());
        options.addOption(Option.builder("o").longOpt("output").hasArg().argName("dir")
                .desc("Directory for output files: the run's own (one that holds a run is refused, see --force)").build());
        options.addOption(Option.builder("p").longOpt("primers").hasArg().argName("file")
                .desc("Primer FASTA file").build());
        options.addOption(Option.builder("t").longOpt("threads").hasArg().argName("n")
                .desc("Number of worker threads; default: available processors").build());
        options.addOption(Option.builder("l").longOpt("max-length").hasArg().argName("bp")
                .desc("Maximum amplicon length in bp, 0 = unlimited; default: "
                        + AmpliconOptions.DEFAULT_MAX_AMPLICON_LENGTH).build());
        options.addOption(Option.builder().longOpt("min-length").hasArg().argName("bp")
                .desc("Minimum amplicon length in bp; default: " + AmpliconOptions.DEFAULT_MIN_AMPLICON_LENGTH)
                .build());
        options.addOption(Option.builder().longOpt("3p-window").hasArg().argName("n")
                .desc("Bases at the primer 3' end checked with the weighted 3' penalty; default: "
                        + AmpliconOptions.DEFAULT_THREE_PRIME_WINDOW).build());
        options.addOption(Option.builder().longOpt("3p-penalty").hasArg().argName("score")
                .desc("Maximum weighted 3'-end penalty (mismatch: 3 at terminus, 2 at -1/-2, 1 beyond;"
                        + " +1 if a G/C pair is broken near the terminus; an indel scores as a mismatch at its place, +1); default: "
                        + AmpliconOptions.DEFAULT_THREE_PRIME_PENALTY).build());
        options.addOption(Option.builder().longOpt("3p-flag-penalty").hasArg().argName("score")
                .desc("A product whose primer sites reach the Tm but which the 3' rule refuses only up to this 3'"
                        + " penalty is listed as a 3' mismatch (call three-prime), neither positive nor negative; 0"
                        + " lists none (the default since 3.1.1: the call is not judged yet), 3 (as in 3.1.0) those up"
                        + " to a 3' penalty of 3; an assay whose primer header gives 3p=strict is never flagged;"
                        + " default: "
                        + AmpliconOptions.DEFAULT_THREE_PRIME_FLAG_PENALTY).build());
        options.addOption(Option.builder().longOpt("anneal-temp").hasArg().argName("°C")
                .desc("Annealing temperature of the reaction: a primer or probe site is accepted when its Tm on the"
                        + " template (Primer3's thermodynamic alignment) reaches it less --tm-margin, and a primer's"
                        + " 3' end passes the 3' rule. An assay whose primer header gives ta=<°C> is judged at that"
                        + " temperature instead; default: " + Numbers.plain(TmGate.DEFAULT_ANNEAL_TEMP)).build());
        options.addOption(Option.builder().longOpt("tm-margin").hasArg().argName("°C")
                .desc("How far below --anneal-temp a site's Tm may be; default: " + Numbers.plain(TmGate.DEFAULT_MARGIN))
                .build());
        options.addOption(Option.builder().longOpt("na").hasArg().argName("mM")
                .desc("Reaction, for the Tm: monovalent cations; default: " + Numbers.plain(TmGate.DEFAULT_MONOVALENT_MM)).build());
        options.addOption(Option.builder().longOpt("mg").hasArg().argName("mM")
                .desc("Reaction, for the Tm: Mg2+; default: " + Numbers.plain(TmGate.DEFAULT_DIVALENT_MM)).build());
        options.addOption(Option.builder().longOpt("dntp").hasArg().argName("mM")
                .desc("Reaction, for the Tm: dNTP; default: " + Numbers.plain(TmGate.DEFAULT_DNTP_MM)).build());
        options.addOption(Option.builder().longOpt("oligo-conc").hasArg().argName("nM")
                .desc("Reaction, for the Tm: concentration of each primer and probe; default: "
                        + Numbers.plain(TmGate.DEFAULT_OLIGO_NM)).build());
        options.addOption(Option.builder().longOpt("tadpole-k").hasArg().argName("n")
                .desc("FASTQ mode: Tadpole k-mer length; default: " + TadpoleOptions.DEFAULT_K).build());
        options.addOption(Option.builder().longOpt("tadpole-min-seed").hasArg().argName("n")
                .desc("FASTQ mode: minimum k-mer count to seed a contig (Tadpole mincountseed); default: "
                        + TadpoleOptions.DEFAULT_MIN_COUNT_SEED).build());
        options.addOption(Option.builder().longOpt("tadpole-min-cov").hasArg().argName("n")
                .desc("FASTQ mode: minimum average contig coverage (Tadpole mincov); default: "
                        + TadpoleOptions.DEFAULT_MIN_COVERAGE).build());
        options.addOption(Option.builder().longOpt("tadpole-min-contig").hasArg().argName("bp")
                .desc("FASTQ mode: minimum contig length kept (Tadpole mincontig); must not exceed the"
                        + " amplicons you expect; default: " + TadpoleOptions.DEFAULT_MIN_CONTIG).build());
        options.addOption(Option.builder().longOpt("read-min-fraction").hasArg().argName("0-1")
                .desc("FASTQ mode: share of informative reads (carrying a primer at the product's locus and long"
                        + " enough) that must hold a complete amplicon for the product to count. It applies to a"
                        + " product called from reads (one the mini-assembly missed, which at least 2 reads hold)"
                        + " and to a product of the mini-assembly that a read or a merged pair holds whole; under it, the product is"
                        + " listed as a minority product;"
                        + " default: " + ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION).build());
        options.addOption(Option.builder().longOpt("read-extension").hasArg().argName("mode")
                .desc("FASTQ mode: which assays the reads carrying both primers are extended for, through the"
                        + " reads baited in rounds, to find products longer than a read or merged pair. One of: unreported"
                        + " (assays found in no contig and in no read), target (those, and assays that declare"
                        + " size= and show no product of that size yet), off (none); default: "
                        + ReadExtensionCaller.Mode.DEFAULT).build());
        options.addOption(Option.builder().longOpt(CliConfig.MEMORY).hasArg().argName("GB")
                .desc("Memory in GB that the BBTools programs running at once share in FASTQ mode (" + ChildJavaMemory.limits()
                        + "), and that limits how many samples are searched for the primers at once, for assemblies too."
                        + " Set it on a computer shared with others; default: " + ChildJavaMemory.automatic()).build());
        options.addOption(Option.builder().longOpt(CliConfig.MEMORY_BEFORE_1_0).hasArg().argName("GB")
                .desc("Same as --" + CliConfig.MEMORY + " (its name before 1.0)").build());
        options.addOption(Option.builder().longOpt("force")
                .desc("Replace the files of the run the output folder already holds; without it, a folder that"
                        + " holds a run is refused (one run, one folder)").build());
        options.addOption(Option.builder().longOpt("keep-work")
                .desc("Keep the run's working files (FASTQ input: the baited and merged reads, the mini-assembly,"
                        + " the extended reads) under work/ in the output folder; without it, they are removed when"
                        + " the run ends").build());
        options.addOption(Option.builder().longOpt(ALLOW_PARTIAL)
                .desc("Exit with code 0 when the run finishes with samples left out (a faulty file, long reads, an"
                        + " error of insilicoPCR in one sample's read-level search);"
                        + " without it, such a run writes its reports and exits with code " + PARTIAL).build());
        options.addOption(Option.builder().longOpt("input-check").hasArg().argName("full|quick")
                .desc("How the input files are checked before the run. full: every read of every FASTQ file"
                        + " is read, and the two files of a pair must hold the same number of reads. quick: "
                        + ca.canada.inspection.util.InputCheck.QUICK_READS + "; faster on large files but blind"
                        + " to a file cut short. A sample with"
                        + " a faulty file is left out with a warning and the others are run; default: "
                        + PipelineConfig.DEFAULT_INPUT_CHECK.option()).build());
        options.addOption(Option.builder("g").longOpt("gel").desc("Also write the synthetic gel image as PNG"
                + " (requires a graphical environment)").build());
        options.addOption(Option.builder("h").longOpt("help").desc("Print help and usage").build());
        options.addOption(Option.builder("v").longOpt("version").desc("Print version").build());
        return options;
    }

    private static void printHelp(PrintStream out, Options options) {
        HelpFormatter formatter = new HelpFormatter();
        PrintWriter writer = new PrintWriter(out);
        formatter.printHelp(writer, formatter.getWidth(),
                "java -jar insilicoPCR.jar -i <input ...> -o <output> -p <primers> [-t n] [--anneal-temp °C] [-l bp]",
                null, options, formatter.getLeftPadding(), formatter.getDescPadding(), null);
        writer.flush();
    }
}
