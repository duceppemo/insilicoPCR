package ca.canada.inspection.pipeline;

import ca.canada.inspection.util.InputCheck;

import java.nio.file.Files;
import java.nio.file.Path;

/** The application's checks of its three paths before a run starts; the run checks them again. */
public final class InputValidator {
    private InputValidator() {}

    /** What is wrong with the paths, or an empty string. */
    public static String validate(Path inputFile, Path outDir, Path primerFile) {
        return validate(inputFile == null ? null : java.util.List.of(inputFile), outDir, primerFile);
    }

    /** As {@link #validate(Path, Path, Path)}, of the inputs of a run: each must be there and hold input files. */
    public static String validate(java.util.List<Path> inputs, Path outDir, Path primerFile) {
        if (inputs == null || inputs.isEmpty() || outDir == null || primerFile == null) {
            return "Please choose an input file or folder, a primer file and an output folder";
        }
        for (Path inputFile : inputs) {
            if (!Files.exists(inputFile)) {
                return "Input does not exist: " + inputFile;
            }
        }
        // Checked here as the run checks it later: it failed after its first steps, saying "Not a directory".
        if (Files.exists(outDir) && !Files.isDirectory(outDir)) {
            return "The output folder is a file: " + outDir + ". Choose a folder, or a name that is not taken.";
        }
        // The primer file is what the run can read, whatever its name, as on the command line.
        if (!Files.isRegularFile(primerFile)) {
            return "Primer file does not exist or is not a regular file: " + primerFile;
        }
        try {
            // Its sequences too (bases, degenerate ones): a primer with an X left an empty output folder behind.
            PrimerService.prepare(PrimerService.read(primerFile).sequences());
        } catch (PipelineException e) {
            return e.getMessage();
        }
        // The run's own rule and words (InputCheck): the window judged files by their content, the run by
        // their names, and each said it its own way. A faulty file among good ones does not stop the run: the
        // run names it, leaves its sample out and analyses the others.
        try {
            // Each of them: one that holds nothing to analyse is most likely mistyped, among others as alone.
            for (Path inputFile : inputs) {
                String none = InputCheck.noInputFiles(inputFile);
                if (none != null) {
                    return none;
                }
            }
            return "";
        } catch (java.io.UncheckedIOException e) {
            throw new PipelineException(e.getMessage(), e.getCause());
        }
    }
}
