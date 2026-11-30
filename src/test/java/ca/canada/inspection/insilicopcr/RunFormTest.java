package ca.canada.inspection.insilicopcr;

import ca.canada.inspection.insilicopcr.ui.AmpliconSettingsDialog.AmpliconSettings;
import ca.canada.inspection.insilicopcr.ui.FastqSettingsDialog.FastqSettings;
import ca.canada.inspection.pipeline.PipelineConfig;
import ca.canada.inspection.util.InputCheck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/** The window's form to the run it asks for, without the window. */
class RunFormTest {

    @TempDir
    Path dir;

    private RunForm form() throws IOException {
        Path input = Files.writeString(dir.resolve("genome.fasta"), ">c1\nACGT\n");
        Path primers = Files.writeString(dir.resolve("primers.fasta"), ">a-F\nACGTACGT\n>a-R\nACGTACGT\n");
        return new RunForm(input, dir.resolve("out"), primers, 3, "60", AmpliconSettings.DEFAULTS,
                FastqSettings.DEFAULTS);
    }

    @Test
    void theAnnealingTemperatureMustBeATemperature() throws IOException {
        Path input = Files.writeString(dir.resolve("genome.fasta"), ">c1\nACGT\n");
        Path primers = Files.writeString(dir.resolve("primers.fasta"), ">a-F\nACGTACGT\n>a-R\nACGTACGT\n");
        for (String bad : new String[]{"hot", "", "101", "-1"}) {
            RunForm.Outcome.Invalid invalid = assertInstanceOf(RunForm.Outcome.Invalid.class, new RunForm(input,
                    dir.resolve("out"), primers, 1, bad, AmpliconSettings.DEFAULTS, FastqSettings.DEFAULTS)
                    .toConfig());
            assertEquals("Annealing temperature must be 0 to 100 °C, e.g. 60.", invalid.message());
        }
        assertEquals(57.5, assertInstanceOf(RunForm.Outcome.Run.class, new RunForm(input, dir.resolve("out"), primers,
                1, " 57.5 ", AmpliconSettings.DEFAULTS, FastqSettings.DEFAULTS).toConfig()).config()
                .ampliconOptions().tmGate().annealTemp());
    }

    @Test
    void aValidFormIsTheRunItShows() throws IOException {
        PipelineConfig config = assertInstanceOf(RunForm.Outcome.Run.class, form().toConfig()).config();

        assertEquals(3, config.threads());
        assertEquals(ca.canada.inspection.pcr.TmGate.DEFAULT, config.ampliconOptions().tmGate());
        assertEquals(InputCheck.Depth.FULL, config.inputCheck());
        assertEquals(false, config.gel());
        assertEquals(FastqSettings.DEFAULTS.tadpole(), config.tadpole());
    }

    @Test
    void aMissingPathIsAMessage() {
        RunForm.Outcome.Invalid invalid = assertInstanceOf(RunForm.Outcome.Invalid.class,
                new RunForm(null, dir, dir, 1, "60", AmpliconSettings.DEFAULTS, FastqSettings.DEFAULTS).toConfig());
        assertEquals("Please choose an input file or folder, a primer file and an output folder", invalid.message());
    }

    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void anInputFolderThatCannotBeListedIsAMessage() throws IOException {
        // Another user's folder: Run did nothing, the error escaping on the window's thread.
        Path input = Files.createDirectories(dir.resolve("theirs"));
        Path primers = Files.writeString(dir.resolve("primers.fasta"), ">a-F\nACGTACGT\n>a-R\nACGTACGT\n");
        Files.setPosixFilePermissions(input, java.nio.file.attribute.PosixFilePermissions.fromString("---------"));
        try {
            org.junit.jupiter.api.Assumptions.assumeFalse(Files.isReadable(input), "run as root: every folder is readable");
            RunForm.Outcome.Invalid invalid = assertInstanceOf(RunForm.Outcome.Invalid.class,
                    new RunForm(input, dir.resolve("out"), primers, 1, "60", AmpliconSettings.DEFAULTS,
                            FastqSettings.DEFAULTS).toConfig());
            assertEquals("Unable to list input directory: " + input + " (" + input + ": permission denied)",
                    invalid.message());
        } finally {
            Files.setPosixFilePermissions(input, java.nio.file.attribute.PosixFilePermissions.fromString("rwx------"));
        }
    }

    @Test
    void anInputFolderWithFilesInSubfoldersOnlySaysSo() throws IOException {
        Path input = Files.createDirectories(dir.resolve("run").resolve("S1"));
        Files.writeString(input.resolve("S1.fasta"), ">c1\nACGT\n");
        Path primers = Files.writeString(dir.resolve("primers.fasta"), ">a-F\nACGTACGT\n>a-R\nACGTACGT\n");

        RunForm.Outcome.Invalid invalid = assertInstanceOf(RunForm.Outcome.Invalid.class, new RunForm(input.getParent(),
                dir.resolve("out"), primers, 1, "60", AmpliconSettings.DEFAULTS, FastqSettings.DEFAULTS).toConfig());
        // The run's words: the window had its own.
        assertEquals(ca.canada.inspection.util.InputCheck.noInputFiles(input.getParent()), invalid.message());
        org.junit.jupiter.api.Assertions.assertTrue(invalid.message().contains("its subfolders S1 hold some, but subfolders are not read"), invalid.message());
    }

    @Test
    void theInputFolderAsTheOutputFolderIsAMessage() throws IOException {
        Path primers = Files.writeString(dir.resolve("primers.fasta"), ">a-F\nACGTACGT\n>a-R\nACGTACGT\n");
        RunForm.Outcome.Invalid invalid = assertInstanceOf(RunForm.Outcome.Invalid.class,
                new RunForm(dir, dir, primers, 1, "60", AmpliconSettings.DEFAULTS, FastqSettings.DEFAULTS).toConfig());
        assertEquals("The output folder must not be the input folder: " + dir, invalid.message());
    }

    @Test
    void theBbtoolsMemoryOfTheFastqSettingsReachesTheRun() throws IOException {
        Path input = Files.writeString(dir.resolve("genome.fasta"), ">c1\nACGT\n");
        Path primers = Files.writeString(dir.resolve("primers.fasta"), ">a-F\nACGTACGT\n>a-R\nACGTACGT\n");
        FastqSettings fastq = new FastqSettings(FastqSettings.DEFAULTS.tadpole(), 0.3,
                FastqSettings.DEFAULTS.readExtension(), 16);
        PipelineConfig config = assertInstanceOf(RunForm.Outcome.Run.class, new RunForm(input, dir.resolve("out"),
                primers, 2, "60", AmpliconSettings.DEFAULTS, fastq).toConfig()).config();
        assertEquals(16, config.bbtoolsMemoryGiB());
        assertEquals(false, config.keepWork());
    }

    @Test
    void eachRunOfTheWindowHasAFolderOfItsOwnInTheFolderChosen() throws IOException {
        // A folder holds one run (3.0): the window runs again and again into the folder chosen.
        Path input = Files.writeString(dir.resolve("genome.fasta"), ">c1\nACGT\n");
        Path primers = Files.writeString(dir.resolve("primers.fasta"), ">a-F\nACGTACGT\n>a-R\nACGTACGT\n");
        Path chosen = dir.resolve("out");
        FastqSettings kept = new FastqSettings(FastqSettings.DEFAULTS.tadpole(), 0.2,
                FastqSettings.DEFAULTS.readExtension(), 0, true);

        PipelineConfig config = assertInstanceOf(RunForm.Outcome.Run.class, new RunForm(input, chosen, primers, 2,
                "60", AmpliconSettings.DEFAULTS, kept).toConfig()).config();

        assertEquals(chosen.toAbsolutePath(), config.output().getParent());
        org.junit.jupiter.api.Assertions.assertTrue(config.output().getFileName().toString()
                .matches("insilicoPCR_\\d{4}-\\d{2}-\\d{2}_\\d{6}"), config.output().toString());
        assertEquals(true, config.keepWork());
        assertEquals(false, config.force());

        java.time.LocalDateTime now = java.time.LocalDateTime.of(2026, 11, 30, 14, 15, 2);
        assertEquals(chosen.resolve("insilicoPCR_2026-11-30_141502"), RunForm.runFolder(chosen, now));
        Files.createDirectories(chosen.resolve("insilicoPCR_2026-11-30_141502"));
        assertEquals(chosen.resolve("insilicoPCR_2026-11-30_141502_2"), RunForm.runFolder(chosen, now));
    }
}
