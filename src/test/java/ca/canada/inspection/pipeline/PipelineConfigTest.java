package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.AmpliconOptions;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipelineConfigTest {

    private static final Path IN = Path.of("in.fasta");
    private static final Path OUT = Path.of("out");
    private static final Path PRIMERS = Path.of("primers.fasta");

    @Test
    void pathsAreNormalizedToAbsolute() {
        AmpliconOptions options = AmpliconOptions.builder().maxLength(1000).build();
        PipelineConfig config = PipelineConfig.builder(IN, OUT, PRIMERS).ampliconOptions(options).gel(true).build();
        assertTrue(config.inputs().getFirst().isAbsolute());
        assertTrue(config.output().isAbsolute());
        assertTrue(config.primers().isAbsolute());
        assertEquals(options, config.ampliconOptions());
        assertTrue(config.gel());
        assertEquals(ca.canada.inspection.pcr.ReadExtensionCaller.Mode.UNREPORTED, config.readExtension());
    }

    @Test
    void theBuilderStartsFromTheDocumentedDefaults() {
        PipelineConfig config = PipelineConfig.builder(IN, OUT, PRIMERS).build();
        assertEquals(Runtime.getRuntime().availableProcessors(), config.threads());
        assertEquals(AmpliconOptions.defaults(), config.ampliconOptions());
        assertEquals(ca.canada.inspection.pipeline.TadpoleOptions.DEFAULTS, config.tadpole());
        assertEquals(ca.canada.inspection.pcr.ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, config.readMinFraction());
        assertEquals(ca.canada.inspection.util.InputCheck.Depth.FULL, config.inputCheck());
        assertTrue(!config.gel());
    }

    @Test
    void invalidArgumentsAreRejected() {
        AmpliconOptions options = AmpliconOptions.defaults();
        assertThrows(IllegalArgumentException.class, () -> PipelineConfig.builder(IN, OUT, PRIMERS).threads(0).build());
        assertThrows(NullPointerException.class, () -> PipelineConfig.builder((Path) null, OUT, PRIMERS).build());
        assertThrows(NullPointerException.class,
                () -> PipelineConfig.builder(IN, OUT, PRIMERS).ampliconOptions(null).build());
        assertThrows(IllegalArgumentException.class,
                () -> PipelineConfig.builder(IN, OUT, PRIMERS).readMinFraction(1.5).build());
    }

    @Test
    void aRunHasOneInputOrSeveral(@org.junit.jupiter.api.io.TempDir Path dir) throws java.io.IOException {
        Path folder = java.nio.file.Files.createDirectory(dir.resolve("reads"));
        Path inside = java.nio.file.Files.writeString(folder.resolve("a.fasta"), ">c\nACGT\n");
        Path other = java.nio.file.Files.writeString(dir.resolve("b.fasta"), ">c\nACGT\n");
        Path mate = java.nio.file.Files.writeString(dir.resolve("c.fasta"), ">c\nACGT\n");

        PipelineConfig config = PipelineConfig.builder(java.util.List.of(folder, other, mate), OUT, PRIMERS).build();
        assertEquals(java.util.List.of(folder, other, mate), config.inputs());
        assertEquals(folder + ", " + other + ", " + mate, config.inputsText());
        // Two files of one folder are two inputs: what a shell pattern gives.
        assertEquals(1, PipelineConfig.builder(IN, OUT, PRIMERS).build().inputs().size());

        assertEquals("No input: give a file or a folder of sequence files", assertThrows(IllegalArgumentException.class,
                () -> PipelineConfig.builder(java.util.List.of(), OUT, PRIMERS).build()).getMessage());
        // Given twice, or a file with the folder that holds it: its samples would be found twice, and left out
        // as two files of one name.
        assertEquals("The input " + folder + " is given twice", assertThrows(IllegalArgumentException.class,
                () -> PipelineConfig.builder(java.util.List.of(folder, other, folder), OUT, PRIMERS).build()).getMessage());
        for (java.util.List<Path> both : java.util.List.of(java.util.List.of(folder, inside), java.util.List.of(inside, folder))) {
            assertEquals("The input file " + inside + " is in the folder " + folder + ", which is given too: give one"
                    + " of the two", assertThrows(IllegalArgumentException.class,
                    () -> PipelineConfig.builder(both, OUT, PRIMERS).build()).getMessage());
        }
        // The output folder is none of them.
        assertTrue(assertThrows(IllegalArgumentException.class, () -> PipelineConfig.builder(
                java.util.List.of(other, folder), folder, PRIMERS).build()).getMessage()
                .startsWith("The output folder must not be the input folder"));
    }

    @Test
    void theOutputFolderMustNotBeTheInputFolder() {
        // The primer database written there would be listed as a sample.
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PipelineConfig.builder(IN, IN, PRIMERS).build());
        assertEquals("The output folder must not be the input folder: " + IN.toAbsolutePath().normalize(),
                error.getMessage());
    }

    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void anOutputFolderThatIsTheInputFolderThroughALinkIsRejected(@org.junit.jupiter.api.io.TempDir Path dir)
            throws java.io.IOException {
        Path input = java.nio.file.Files.createDirectories(dir.resolve("genomes"));
        Path link = java.nio.file.Files.createSymbolicLink(dir.resolve("glink"), input);
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> PipelineConfig.builder(input, link, PRIMERS).build());
        assertTrue(error.getMessage().startsWith("The output folder must not be the input folder"));
    }
}
