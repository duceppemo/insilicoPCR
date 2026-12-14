package ca.canada.inspection.insilicopcr.ui;

import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.pipeline.PipelineConfig;
import ca.canada.inspection.pipeline.RunSettings;
import ca.canada.inspection.pipeline.TadpoleOptions;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.TextField;
import javafx.stage.Window;

import java.util.List;
import java.util.Optional;

/**
 * Dialog for the FASTQ-mode settings: the Tadpole mini-assembly, the read-level
 * call threshold and the read extension. Mirrors the {@code --tadpole-*},
 * {@code --read-min-fraction} and {@code --read-extension} command-line options.
 */
public final class FastqSettingsDialog {

    /**
     * The FASTQ-mode settings edited by this dialog.
     *
     * @param bbtoolsMemoryGiB the BBTools programs' memory, {@link PipelineConfig#AUTOMATIC_BBTOOLS_MEMORY} for automatic
     * @param keepWork         whether the run's working files stay in its folder ({@code --keep-work})
     */
    public record FastqSettings(TadpoleOptions tadpole, double readMinFraction,
                                ReadExtensionCaller.Mode readExtension, int bbtoolsMemoryGiB, boolean keepWork) {
        public static final FastqSettings DEFAULTS = new FastqSettings(TadpoleOptions.DEFAULTS,
                ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ReadExtensionCaller.Mode.DEFAULT,
                PipelineConfig.AUTOMATIC_BBTOOLS_MEMORY, false);

        /** Settings whose working files are removed when the run ends, the default. */
        public FastqSettings(TadpoleOptions tadpole, double readMinFraction, ReadExtensionCaller.Mode readExtension,
                             int bbtoolsMemoryGiB) {
            this(tadpole, readMinFraction, readExtension, bbtoolsMemoryGiB, false);
        }

        public boolean isDefault() {
            return equals(DEFAULTS);
        }
    }

    private FastqSettingsDialog() {
    }

    /** @return the edited settings, or empty when the dialog was cancelled */
    public static Optional<FastqSettings> show(Window owner, FastqSettings current) {
        var dialog = new SettingsDialog();
        dialog.section("Tadpole mini-assembly");
        TextField k = dialog.field("k-mer length", String.valueOf(current.tadpole().k()),
                "Tadpole k (--tadpole-k). Default " + TadpoleOptions.DEFAULT_K + ".");
        TextField minSeed = dialog.field("Min k-mer count to seed", String.valueOf(current.tadpole().minCountSeed()),
                "Minimum k-mer count to start a contig (--tadpole-min-seed, Tadpole mincountseed). Default "
                        + TadpoleOptions.DEFAULT_MIN_COUNT_SEED + ".");
        TextField minCov = dialog.field("Min contig coverage", String.valueOf(current.tadpole().minCoverage()),
                "Minimum average coverage of a kept contig (--tadpole-min-cov, Tadpole mincov). Default "
                        + TadpoleOptions.DEFAULT_MIN_COVERAGE + ".");
        TextField minContig = dialog.field("Min contig length (bp)", String.valueOf(current.tadpole().minContig()),
                "Shortest contig kept (--tadpole-min-contig, Tadpole mincontig). Keep it below the shortest "
                        + "amplicon you expect. Default " + TadpoleOptions.DEFAULT_MIN_CONTIG + ".");
        dialog.section("Read-level calls");
        TextField readFraction = dialog.field("Min share of informative reads (0-1)",
                String.valueOf(current.readMinFraction()),
                "A product the mini-assembly missed is reported from reads when at least "
                        + ReadLevelCaller.MIN_SUPPORTING_READS + " reads (the two reads of a pair count once), and at "
                        + "least this share of the reads that "
                        + "carry one of its primers at the same locus and are long enough, hold a complete amplicon "
                        + "(--read-min-fraction); a read that holds it but for sequencing errors counts too. Under this share the product is listed as a minority product,"
                        + " neither positive nor negative. The same share applies to a product of the mini-assembly"
                        + " that a read or a merged pair holds whole: under it, that product is a minority product too. Default "
                        + ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION + ".");
        dialog.section("Read extension");
        ChoiceBox<ReadExtensionCaller.Mode> readExtension = dialog.choice("Extend reads for",
                List.of(ReadExtensionCaller.Mode.values()), current.readExtension(),
                "Finds products longer than a read or merged pair (--read-extension). When reads carry both primers "
                        + "of an assay, up to " + ReadExtensionCaller.MAX_SEEDS_PER_PRIMER + " reads per primer are "
                        + "extended through the reads baited in rounds, and a product that at least "
                        + ReadExtensionCaller.MIN_CLOSING_READS_PER_SIDE + " reads extended from one primer hold, and "
                        + "that the sample's read pairs confirm, is reported.\nunreported: " + ReadExtensionCaller.Mode.UNREPORTED.description()
                        + ".\ntarget: " + ReadExtensionCaller.Mode.TARGET.description()
                        + " (size= in the primer file).\noff: no read is extended.\nAdds from seconds to a few "
                        + "minutes per sample that has such an assay. Default "
                        + ReadExtensionCaller.Mode.DEFAULT + ".");

        dialog.section("Memory");
        // For assemblies too: it limits how many samples are searched for the primers at once.
        TextField bbtoolsMemory = dialog.field("Memory for BBTools (GB, empty: automatic)",
                current.bbtoolsMemoryGiB() > 0 ? String.valueOf(current.bbtoolsMemoryGiB()) : "",
                "Memory the BBTools programs running at once share (FASTQ input: "
                        + ca.canada.inspection.pipeline.ChildJavaMemory.limits() + "), and that limits how many samples"
                        + " are searched for the primers at once, for assemblies too (--memory). Set it on a computer"
                        + " shared with others. Empty: " + RunSettings.bbtoolsMemory(PipelineConfig.AUTOMATIC_BBTOOLS_MEMORY)
                        + ".");

        dialog.section("Working files");
        ChoiceBox<String> workFiles = dialog.choice("After the run", List.of(WORK_REMOVED, WORK_KEPT),
                current.keepWork() ? WORK_KEPT : WORK_REMOVED,
                "What becomes of the files a run works with (FASTQ input: the baited and merged reads, the"
                        + " mini-assembly, the extended reads; tens to hundreds of megabytes a sample) when it ends"
                        + " (--keep-work). Kept, they are under work/ in the run's folder, for checking a call by"
                        + " hand. Default: removed.");

        return dialog.show(owner, "FASTQ settings", "Settings for FASTQ (read) input, and memory",
                () -> parse(k.getText(), minSeed.getText(), minCov.getText(), minContig.getText(),
                        readFraction.getText(), readExtension.getValue(), bbtoolsMemory.getText(),
                        WORK_KEPT.equals(workFiles.getValue())),
                () -> {
                    FastqSettings defaults = FastqSettings.DEFAULTS;
                    k.setText(String.valueOf(defaults.tadpole().k()));
                    minSeed.setText(String.valueOf(defaults.tadpole().minCountSeed()));
                    minCov.setText(String.valueOf(defaults.tadpole().minCoverage()));
                    minContig.setText(String.valueOf(defaults.tadpole().minContig()));
                    readFraction.setText(String.valueOf(defaults.readMinFraction()));
                    readExtension.setValue(defaults.readExtension());
                    bbtoolsMemory.setText("");
                    workFiles.setValue(WORK_REMOVED);
                });
    }

    static final String WORK_REMOVED = "Removed";
    static final String WORK_KEPT = "Kept in the run's folder";

    /** Label for the button that opens the dialog. */
    public static String buttonLabel(FastqSettings settings) {
        return "FASTQ settings…" + (settings.isDefault() ? "" : SettingsDialog.CHANGED_MARK);
    }

    /** Tooltip summarizing the current settings. */
    public static String summary(FastqSettings settings) {
        return (settings.isDefault() ? "Defaults" : "Changed from defaults (*)")
                + "\nTadpole: " + String.join(" ", settings.tadpole().arguments())
                + "\nRead-level calls: " + RunSettings.readLevelCalls(settings.readMinFraction())
                + "\nRead extension: " + settings.readExtension()
                + "\nMemory for BBTools: " + RunSettings.bbtoolsMemory(settings.bbtoolsMemoryGiB())
                + "\nWorking files: " + (settings.keepWork() ? "kept" : "removed when the run ends");
    }

    /**
     * Parses the dialog's field texts.
     *
     * @param bbtoolsMemory a number of GB, or empty for automatic
     * @throws IllegalArgumentException with a user-facing message when a value is invalid
     */
    static FastqSettings parse(String k, String minSeed, String minCov, String minContig, String readFraction,
                               ReadExtensionCaller.Mode readExtension, String bbtoolsMemory) {
        return parse(k, minSeed, minCov, minContig, readFraction, readExtension, bbtoolsMemory, false);
    }

    /** As {@link #parse(String, String, String, String, String, ReadExtensionCaller.Mode, String)}, with the working files' fate. */
    static FastqSettings parse(String k, String minSeed, String minCov, String minContig, String readFraction,
                               ReadExtensionCaller.Mode readExtension, String bbtoolsMemory, boolean keepWork) {
        int memory = bbtoolsMemory.isBlank() ? PipelineConfig.AUTOMATIC_BBTOOLS_MEMORY
                : SettingsDialog.parseInt(bbtoolsMemory, "Memory for BBTools", 1);
        TadpoleOptions tadpole = new TadpoleOptions(
                SettingsDialog.parseInt(k, "k-mer length", TadpoleOptions.MIN_K),
                SettingsDialog.parseInt(minSeed, "Min k-mer count to seed", TadpoleOptions.MIN_COUNT_SEED),
                SettingsDialog.parseInt(minCov, "Min contig coverage", TadpoleOptions.MIN_COVERAGE),
                SettingsDialog.parseInt(minContig, "Min contig length", TadpoleOptions.MIN_CONTIG));
        double fraction;
        try {
            fraction = Double.parseDouble(readFraction.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Min share of informative reads must be a number between 0 and 1.");
        }
        if (!ReadLevelCaller.isFraction(fraction)) {
            throw new IllegalArgumentException("Min share of informative reads must be between 0 and 1.");
        }
        return new FastqSettings(tadpole, fraction, readExtension, memory, keepWork);
    }
}
