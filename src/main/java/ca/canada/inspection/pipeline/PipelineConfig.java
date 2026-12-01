package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.util.InputCheck;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Immutable runtime-independent pipeline configuration.
 *
 * @param inputs the files and folders of sequence files to analyse, one or more (several since 3.0), in the order
 *               given: a sample is the files of one name in one of them
 */
public record PipelineConfig(
        java.util.List<Path> inputs,
        Path output,
        Path primers,
        int threads,
        AmpliconOptions ampliconOptions,
        boolean gel,
        TadpoleOptions tadpole,
        double readMinFraction,
        ReadExtensionCaller.Mode readExtension,
        InputCheck.Depth inputCheck,
        int bbtoolsMemoryGiB,
        boolean keepWork,
        boolean force,
        java.util.List<String> command
) {
    /** The inputs as one text, for a message or a line of a log: one path, or the paths with a comma between. */
    public String inputsText() {
        return inputs.stream().map(Path::toString).collect(java.util.stream.Collectors.joining(", "));
    }

    /** {@link #bbtoolsMemoryGiB} for the budget {@link ChildJavaMemory} works out from the computer. */
    public static final int AUTOMATIC_BBTOOLS_MEMORY = 0;

    public PipelineConfig {
        inputs = Objects.requireNonNull(inputs, "inputs").stream()
                .map(input -> Objects.requireNonNull(input, "input").toAbsolutePath().normalize()).toList();
        if (inputs.isEmpty()) {
            throw new IllegalArgumentException("No input: give a file or a folder of sequence files");
        }
        output = Objects.requireNonNull(output, "output").toAbsolutePath().normalize();
        primers = Objects.requireNonNull(primers, "primers").toAbsolutePath().normalize();
        Objects.requireNonNull(ampliconOptions, "ampliconOptions");
        Objects.requireNonNull(tadpole, "tadpole");
        Objects.requireNonNull(readExtension, "readExtension");
        Objects.requireNonNull(inputCheck, "inputCheck");
        command = java.util.List.copyOf(command);
        ReadLevelCaller.requireFraction(readMinFraction);
        if (threads < 1) {
            throw new IllegalArgumentException("-t (threads) must be at least 1, not " + threads);
        }
        if (bbtoolsMemoryGiB < 0) {
            throw new IllegalArgumentException("--memory must be a number of GB, or 0 for automatic, got: "
                    + bbtoolsMemoryGiB);
        }
        for (int at = 0; at < inputs.size(); at++) {
            Path input = inputs.get(at);
            if (sameFolder(output, input)) {
                // The run writes its reports there: a report of an earlier run would be taken for a sample's file.
                throw new IllegalArgumentException("The output folder must not be the input folder: " + output);
            }
            for (Path other : inputs.subList(0, at)) {
                // Its files would be found twice, and its samples left out as two files of one name.
                if (sameFolder(other, input)) {
                    throw new IllegalArgumentException("The input " + input + " is given twice");
                }
                Path file = inFolder(input, other) ? input : inFolder(other, input) ? other : null;
                if (file != null) {
                    throw new IllegalArgumentException("The input file " + file + " is in the folder "
                            + file.getParent() + ", which is given too: give one of the two");
                }
            }
        }
    }

    /** Whether {@code file} is a file directly in {@code folder}, both given as inputs: read with the folder. */
    private static boolean inFolder(Path file, Path folder) {
        Path parent = file.getParent();
        return parent != null && java.nio.file.Files.isDirectory(folder) && !java.nio.file.Files.isDirectory(file)
                && sameFolder(parent, folder);
    }

    /** These settings with {@code options} for the primer sites and products. */
    public PipelineConfig withAmpliconOptions(AmpliconOptions options) {
        return new PipelineConfig(inputs, output, primers, threads, options, gel, tadpole, readMinFraction,
                readExtension, inputCheck, bbtoolsMemoryGiB, keepWork, force, command);
    }

    /** These settings, started with the arguments {@code command} (the command line's), for the run's manifest. */
    public PipelineConfig withCommand(java.util.List<String> command) {
        return new PipelineConfig(inputs, output, primers, threads, ampliconOptions, gel, tadpole, readMinFraction,
                readExtension, inputCheck, bbtoolsMemoryGiB, keepWork, force, command);
    }

    /** These settings for a run into {@code folder}. */
    public PipelineConfig withOutput(Path folder) {
        return new PipelineConfig(inputs, folder, primers, threads, ampliconOptions, gel, tadpole, readMinFraction,
                readExtension, inputCheck, bbtoolsMemoryGiB, keepWork, force, command);
    }

    /** As written, or one folder reached by two paths (a symbolic link). */
    private static boolean sameFolder(Path output, Path input) {
        if (output.equals(input)) {
            return true;
        }
        try {
            return java.nio.file.Files.exists(output) && java.nio.file.Files.exists(input)
                    && java.nio.file.Files.isSameFile(output, input);
        } catch (java.io.IOException e) {
            return false;
        }
    }

    /** Every read of every FASTQ file, as the application always does. */
    public static final InputCheck.Depth DEFAULT_INPUT_CHECK = InputCheck.Depth.FULL;
    /**
     * A run of {@code input} with {@code primers} into {@code output}, every other setting at
     * its default until set: the one place the defaults of a run are, for the command line,
     * the application and the tests.
     */
    public static Builder builder(Path input, Path output, Path primers) {
        return new Builder(java.util.List.of(input), output, primers);
    }

    /** As {@link #builder(Path, Path, Path)}, of several inputs: files, folders, or both. */
    public static Builder builder(java.util.List<Path> inputs, Path output, Path primers) {
        return new Builder(inputs, output, primers);
    }

    /** Settings of a run, at their defaults until set; {@link #build()} checks them. */
    public static final class Builder {
        private final java.util.List<Path> inputs;
        private final Path output;
        private final Path primers;
        private int threads = Runtime.getRuntime().availableProcessors();
        private AmpliconOptions ampliconOptions = AmpliconOptions.defaults();
        private boolean gel;
        private TadpoleOptions tadpole = TadpoleOptions.DEFAULTS;
        private double readMinFraction = ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION;
        private ReadExtensionCaller.Mode readExtension = ReadExtensionCaller.Mode.DEFAULT;
        private InputCheck.Depth inputCheck = DEFAULT_INPUT_CHECK;
        private int bbtoolsMemoryGiB = AUTOMATIC_BBTOOLS_MEMORY;
        private boolean keepWork;
        private boolean force;

        private Builder(java.util.List<Path> inputs, Path output, Path primers) {
            this.inputs = inputs;
            this.output = output;
            this.primers = primers;
        }

        /** Default: every processor. */
        public Builder threads(int threads) {
            this.threads = threads;
            return this;
        }

        /** Default: no mismatch, and the defaults of {@link AmpliconOptions}. */
        public Builder ampliconOptions(AmpliconOptions ampliconOptions) {
            this.ampliconOptions = ampliconOptions;
            return this;
        }

        /** Whether to write the {@code --gel} PNG; default: no. */
        public Builder gel(boolean gel) {
            this.gel = gel;
            return this;
        }

        public Builder tadpole(TadpoleOptions tadpole) {
            this.tadpole = tadpole;
            return this;
        }

        public Builder readMinFraction(double readMinFraction) {
            this.readMinFraction = readMinFraction;
            return this;
        }

        public Builder readExtension(ReadExtensionCaller.Mode readExtension) {
            this.readExtension = readExtension;
            return this;
        }

        /** Default: {@link InputCheck.Depth#FULL}. */
        public Builder inputCheck(InputCheck.Depth inputCheck) {
            this.inputCheck = inputCheck;
            return this;
        }

        /**
         * Heap, in GB, that the BBTools programs running at once share (FASTQ mode); default
         * {@link #AUTOMATIC_BBTOOLS_MEMORY}: worked out from the computer.
         */
        public Builder bbtoolsMemory(int gib) {
            this.bbtoolsMemoryGiB = gib;
            return this;
        }

        /**
         * Whether the run's working files stay in its folder, under {@code work/}, when it ends
         * ({@code --keep-work}); default: no, they are removed.
         */
        public Builder keepWork(boolean keepWork) {
            this.keepWork = keepWork;
            return this;
        }

        /**
         * Whether the run replaces the files of a run its output folder already holds ({@code --force});
         * default: no, such a folder is refused.
         */
        public Builder force(boolean force) {
            this.force = force;
            return this;
        }

        /** @throws IllegalArgumentException when a setting is out of range */
        public PipelineConfig build() {
            return new PipelineConfig(inputs, output, primers, threads, ampliconOptions, gel, tadpole,
                    readMinFraction, readExtension, inputCheck, bbtoolsMemoryGiB, keepWork, force, java.util.List.of());
        }
    }

    /**
     * The edits BBDuk's first bait matches oligo k-mers within: one in each k-mer of 17 or more bases (shorter oligos
     * bait in a pass of their own). A site whose Tm passes has few mismatches, and its 3' end pairs (the 3' rule);
     * the bait takes reads in, the Tm decides.
     */
    public static final int TM_BAIT_MISMATCHES = 1;

    /**
     * The substitutions the FASTQ substitution bait ({@link BbtoolsCommands#substitutionBait}) allows in 18-base
     * k-mers (since 2.0), for the oligos of 18 to {@link #TM_BAIT_SUBSTITUTION_MAX_LENGTH} bases. The first bait's
     * single edit misses sites the Tm rule accepts: 2 mismatches in the first 5 bases of an 18-base primer leave
     * neither of its 17-mers within 1 edit.
     */
    public static final int TM_BAIT_SUBSTITUTIONS = 2;

    /**
     * The longest oligo the substitution bait baits with: the fewer a primer's k-mers, the more often 1 edit misses
     * its sites, and the 18-mers of longer oligos took in most of the reads. On a potato cyst nematode sample it took
     * the baited pairs from 185,312 to 231,347, where every oligo took them to 588,550 and the run from 310 to 588 s.
     * Of random sites with 2 substitutions that pass the Tm rule, the bait then misses 1.3%, with 3, 13% (every
     * oligo: 0.4% and 7%; 1 edit alone: 7% and 19%).
     */
    public static final int TM_BAIT_SUBSTITUTION_MAX_LENGTH = 21;
}
