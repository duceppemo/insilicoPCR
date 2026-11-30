package ca.canada.inspection.insilicopcr;

import ca.canada.inspection.insilicopcr.ui.AmpliconSettingsDialog.AmpliconSettings;
import ca.canada.inspection.insilicopcr.ui.FastqSettingsDialog.FastqSettings;
import ca.canada.inspection.pipeline.InputValidator;
import ca.canada.inspection.pipeline.PipelineException;
import ca.canada.inspection.pipeline.RunFailure;
import ca.canada.inspection.pipeline.PipelineConfig;

import java.nio.file.Path;
import java.util.List;

/**
 * What the window's form holds when **Run** is pressed, and the run it asks for: the one path
 * from the form to a {@link PipelineConfig}, apart from the window so it can be tested.
 *
 * @param annealTempText the annealing temperature field as typed, °C
 */
record RunForm(Path input, Path output, Path primers, int threads, String annealTempText,
               AmpliconSettings amplicon, FastqSettings fastq) {

    /** The run, or what is wrong with the form (a message for the window). */
    sealed interface Outcome {
        record Run(PipelineConfig config) implements Outcome {
        }

        record Invalid(String message) implements Outcome {
        }
    }

    /**
     * The folder of a run started at {@code now} in the folder chosen in the window: a folder of its own,
     * {@code insilicoPCR_2026-11-30_141502}, so that the window can run again and again into the folder chosen
     * (since 3.0, a folder holds one run). Two runs started within a second: {@code _2} and on.
     */
    static Path runFolder(Path chosen, java.time.LocalDateTime now) {
        String name = "insilicoPCR_" + java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmmss").format(now);
        Path folder = chosen.resolve(name);
        for (int n = 2; java.nio.file.Files.exists(folder, java.nio.file.LinkOption.NOFOLLOW_LINKS); n++) {
            folder = chosen.resolve(name + "_" + n);
        }
        return folder;
    }

    /** Checks the form, every value before any is used, and builds the run, in a folder of its own. */
    Outcome toConfig() {
        String pathProblem;
        try {
            pathProblem = InputValidator.validate(input, output, primers);
        } catch (PipelineException | java.io.UncheckedIOException e) {
            // A folder that cannot be listed (another user's, without permission): Run did nothing, the
            // exception escaping on the window's thread with a trace nobody sees.
            // In the words the command line uses: "... (<folder>: permission denied)".
            List<String> lines = RunFailure.lines(e);
            String causes = lines.stream().skip(1).map(line -> line.strip().replaceFirst("^Cause: ", ""))
                    .collect(java.util.stream.Collectors.joining("; "));
            String message = lines.getFirst().replaceFirst("^Error: ", "");
            return new Outcome.Invalid(causes.isEmpty() ? message : message + " (" + causes + ")");
        }
        if (!pathProblem.isBlank()) {
            return new Outcome.Invalid(pathProblem);
        }
        double annealTemp;
        try {
            annealTemp = Double.parseDouble(annealTempText.trim());
        } catch (NumberFormatException e) {
            annealTemp = Double.NaN;
        }
        if (!ca.canada.inspection.pcr.TmGate.isAnnealTemp(annealTemp)) {
            return new Outcome.Invalid("Annealing temperature must be " + ca.canada.inspection.pcr.TmGate.ANNEAL_TEMP_RANGE + ", e.g. "
                    + ca.canada.inspection.util.Numbers.plain(ca.canada.inspection.pcr.TmGate.DEFAULT_ANNEAL_TEMP) + ".");
        }
        // The window checks every read, as the command line does by default; it has its own gel
        // viewer, so no --gel picture. The settings dialogs only accept valid values.
        try {
            // Checked for the folder chosen (it must not be the input folder), then run in a folder of its own there.
            return new Outcome.Run(PipelineConfig.builder(input, output, primers)
                    .threads(threads)
                    .ampliconOptions(amplicon.toOptions(annealTemp))
                    .tadpole(fastq.tadpole())
                    .readMinFraction(fastq.readMinFraction())
                    .readExtension(fastq.readExtension())
                    .bbtoolsMemory(fastq.bbtoolsMemoryGiB())
                    .keepWork(fastq.keepWork())
                    .build().withOutput(runFolder(output, java.time.LocalDateTime.now())));
        } catch (IllegalArgumentException e) {
            return new Outcome.Invalid(e.getMessage());
        }
    }
}
