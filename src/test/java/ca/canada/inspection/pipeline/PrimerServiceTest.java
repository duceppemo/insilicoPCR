package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.PrimerPanel;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrimerServiceTest {

    @Test
    void nonDegeneratePrimerIsKeptAsIs() {
        Map<String, String> expanded = PrimerService.prepare(map("assay-F", "ACGTACGT"));
        assertEquals(Map.of("assay-F", "ACGTACGT"), expanded);
    }

    @Test
    void aDegeneratePrimerStaysOneOligoAndTheBaitTakesEachOfItsSequences() {
        Map<String, String> prepared = PrimerService.prepare(map("assay-F", "arytacg"));
        assertEquals(Map.of("assay-F", "ARYTACG"), prepared);
        // R -> A/G, Y -> T/C: the base nearest the 5' end changes slowest.
        Map<String, String> expanded = ca.canada.inspection.pcr.PrimerPanel.of(prepared).expanded();
        assertEquals(java.util.List.of("assay-F_0", "assay-F_1", "assay-F_2", "assay-F_3"),
                java.util.List.copyOf(expanded.keySet()));
        assertEquals(java.util.List.of("AATTACG", "AACTACG", "AGTTACG", "AGCTACG"),
                java.util.List.copyOf(expanded.values()));
    }

    @Test
    void aSequenceOfADegeneratePrimerIsNotNamedAsAnotherPrimerIs() {
        // toxA-F_0 is a primer of the file: the first sequence of degenerate toxA-F takes another name for the bait.
        Map<String, String> primers = new LinkedHashMap<>();
        primers.put("toxA-F", "ACGTACR");
        primers.put("toxA-F_0", "TTGGCCA");
        Map<String, String> expanded = ca.canada.inspection.pcr.PrimerPanel.of(PrimerService.prepare(primers)).expanded();
        assertEquals(java.util.List.of("toxA-F_0_", "toxA-F_1", "toxA-F_0"), java.util.List.copyOf(expanded.keySet()));
        assertEquals("TTGGCCA", expanded.get("toxA-F_0"));
    }

    @Test
    void anOligoStandingForTooManySequencesIsRefused() {
        assertEquals(65_536, ca.canada.inspection.util.Iupac.sequences("ACGTACGNNNNNNNN"));
        assertDoesNotThrow(() -> PrimerService.prepare(map("x-F", "ACGTACGNNNNNNNN")));
        PipelineException error = assertThrows(PipelineException.class,
                () -> PrimerService.prepare(map("x-F", "ACGTACGNNNNNNNNR")));
        assertEquals("Primer x-F is too degenerate: it stands for more than 65536 sequences (inosine written as N"
                + " counts as four bases)", error.getMessage());
    }

    @Test
    void lowercaseSequencesAreNormalized() {
        Map<String, String> expanded = PrimerService.prepare(map("assay-F", "acgtacg"));
        assertEquals("ACGTACG", expanded.get("assay-F"));
    }

    @Test
    void aHeaderWithNoIdIsNamedAsSuch(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        // Said as "... naming convention:  (the role letter ...": a blank where the ID goes.
        java.nio.file.Path file = java.nio.file.Files.writeString(dir.resolve("p.fasta"),
                ">a-F\nACGTACGTAC\n>\nACGTACGTAC\n>a-R\nTTGGCCAATT\n");
        PipelineException error = assertThrows(PipelineException.class, () -> PrimerService.read(file));
        assertEquals("The primer file " + file + " has a header with no ID (a line \">\"): give each primer an ID after"
                + " the >, such as stxA-F", error.getMessage());
    }

    @Test
    void aPlusInAnyAssayIdIsRefusedAndUnknownHeaderKeysAreNamed(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // a+b alone (no mix=) was let through, its rows reading as a product of two assays.
        java.nio.file.Path plus = java.nio.file.Files.writeString(dir.resolve("plus.fasta"),
                ">a+b-F\nACGTACGTAC\n>a+b-R\nTTGGCCAATT\n");
        PipelineException error = assertThrows(PipelineException.class, () -> PrimerService.read(plus));
        assertTrue(error.getMessage().startsWith("Assay a+b has '+' in its ID"), error.getMessage());

        // A key the program does not read: ignored, but said (a later release reading it would change the file).
        java.nio.file.Path keys = java.nio.file.Files.writeString(dir.resolve("keys.fasta"),
                ">a-F size=300 Tm=60 FAM-BHQ1\nACGTACGTAC\n>a-R sise=300 MIX=p1 note:x=y\nTTGGCCAATT\n");
        java.util.List<String> warnings = PrimerService.read(keys).warnings();
        assertEquals(2, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).startsWith("Warning: the header of primer a-F holds Tm=60, which insilicoPCR does not"
                + " read (it reads size=, other=, mix=, ta= and 3p=)"), warnings.get(0));
        assertTrue(warnings.get(1).contains("primer a-R holds sise=300"), warnings.get(1));

        // ta = 60: three words of free text, the temperature not set without a word.
        java.nio.file.Path spaced = java.nio.file.Files.writeString(dir.resolve("spaced.fasta"),
                ">a-F size=300 ta = 55\nACGTACGTAC\n>a-R TA =55\nTTGGCCAATT\n");
        PrimerService.PrimerFile read = PrimerService.read(spaced);
        assertEquals(java.util.List.of("Warning: the header of primer a-F holds \"ta =\", which insilicoPCR does not"
                        + " read: it is ignored. Write it without spaces, such as ta=55.",
                "Warning: the header of primer a-R holds \"TA =55\", which insilicoPCR does not read: it is ignored."
                        + " Write it without spaces, such as TA=55."), read.warnings());
        assertTrue(read.annealTemps().isEmpty());
    }

    @Test
    void annealingTemperaturesOfThePrimerFileSetTheTmRuleOfTheirAssays(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        java.nio.file.Path file = java.nio.file.Files.writeString(dir.resolve("p.fasta"),
                ">a-F size=265 ta=55\nACGTACGTAC\n>a-R\nTTGGCCAATT\n>b-F\nACGTACGTAC\n>b-R\nTTGGCCAATT\n");
        PrimerService.PrimerFile read = PrimerService.read(file);
        assertTrue(read.warnings().isEmpty(), read.warnings().toString());
        PrimerPanel panel = PrimerPanel.of(read.sequences(), read.expectedSizes(), read.mixGroups(), read.annealTemps());
        assertEquals(Map.of("a", 55.0), panel.annealTemps().byAssay());

        PipelineConfig config = PipelineConfig.builder(dir.resolve("in"), dir.resolve("out"), file).build();
        ca.canada.inspection.pcr.TmGate gate = PrimerService.withAnnealTemps(config, panel).ampliconOptions().tmGate();
        assertEquals(50.0, gate.minimumTm("a-F"));
        assertEquals(55.0, gate.minimumTm("b-R"));
        // A file without ta=: the settings as given.
        PrimerPanel none = PrimerPanel.of(read.sequences(), read.expectedSizes(), read.mixGroups());
        assertEquals(config, PrimerService.withAnnealTemps(config, none));
        // A ta= at or below --tm-margin: its sites would need a Tm of 0 °C or less.
        PipelineConfig wide = config.withAmpliconOptions(config.ampliconOptions().withTmGate(
                new ca.canada.inspection.pcr.TmGate(60, 55, 50, 3, 0.8, 250)));
        PipelineException refused = assertThrows(PipelineException.class,
                () -> PrimerService.withAnnealTemps(wide, panel));
        assertTrue(refused.getMessage().contains("a has ta=55") && refused.getMessage().contains(file.toString()),
                refused.getMessage());
    }

    @Test
    void anAssayThatReliesOnAThreePrimeMismatchSaysSo(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // Since 3.1: 3p=strict on any one of an assay's primers, in any case; each assay on its own, also in a mix.
        java.nio.file.Path file = java.nio.file.Files.writeString(dir.resolve("p.fasta"),
                ">a-F ta=62 3P=Strict mix=m\nACGTACGTAC\n>a-R\nTTGGCCAATT\n>b-F mix=m\nACGTACGTAC\n>b-R\nTTGGCCAATT\n");
        PrimerService.PrimerFile read = PrimerService.read(file);
        assertTrue(read.warnings().isEmpty(), read.warnings().toString());
        assertEquals(java.util.Set.of("a"), read.strictThreePrime());
        // With the flag line asked for (off by default since 3.1.1).
        PipelineConfig config = PipelineConfig.builder(dir.resolve("in"), dir.resolve("out"), file)
                .ampliconOptions(ca.canada.inspection.pcr.AmpliconOptions.builder().threePrimeFlagPenalty(3).build())
                .build();
        PrimerPanel panel = PrimerService.load(config, warning -> { });
        assertEquals(java.util.Set.of("a"), panel.strictThreePrime());
        ca.canada.inspection.pcr.AmpliconOptions options = PrimerService.withAnnealTemps(config, panel)
                .ampliconOptions();
        assertEquals(java.util.Set.of("a"), options.strictThreePrime());
        assertEquals(57.0, options.tmGate().minimumTm("a-F"), "ta= kept beside it");
        assertTrue(!options.flagsSitesOf("a-R") && options.flagsSitesOf("b-F"));
        // Without ta=, it is set all the same.
        java.nio.file.Path plain = java.nio.file.Files.writeString(dir.resolve("plain.fasta"),
                ">a-F 3p=strict\nACGTACGTAC\n>a-R\nTTGGCCAATT\n");
        PipelineConfig plainConfig = PipelineConfig.builder(dir.resolve("in"), dir.resolve("out"), plain).build();
        assertEquals(java.util.Set.of("a"), PrimerService.withAnnealTemps(plainConfig,
                PrimerService.load(plainConfig, warning -> { })).ampliconOptions().strictThreePrime());
        // A key starting with a digit is read as one: a mistyped 3prime=strict is said, not left as free text.
        java.nio.file.Path typo = java.nio.file.Files.writeString(dir.resolve("typo.fasta"),
                ">a-F 3prime=strict\nACGTACGTAC\n>a-R\nTTGGCCAATT\n");
        PrimerService.PrimerFile typoRead = PrimerService.read(typo);
        assertTrue(typoRead.strictThreePrime().isEmpty());
        assertEquals(1, typoRead.warnings().size(), typoRead.warnings().toString());
        assertTrue(typoRead.warnings().getFirst().contains("holds 3prime=strict, which insilicoPCR does not read"),
                typoRead.warnings().getFirst());
        // One value only: another stops the run, naming the primer.
        java.nio.file.Path wrong = java.nio.file.Files.writeString(dir.resolve("wrong.fasta"),
                ">a-F 3p=lenient\nACGTACGTAC\n>a-R\nTTGGCCAATT\n");
        PipelineException refused = assertThrows(PipelineException.class, () -> PrimerService.read(wrong));
        assertTrue(refused.getMessage().startsWith("Primer a-F declares 3p=lenient: 3p= takes one value, strict"),
                refused.getMessage());
    }

    @Test
    void nonConformingPrimerIdsAreRejectedAtLoadTime() {
        assertThrows(RuntimeException.class, () -> PrimerService.prepare(map("16S_27F", "ACGT")));   // no dash
        assertThrows(RuntimeException.class, () -> PrimerService.prepare(map("assay-fwd", "ACGT"))); // bad type char
        assertThrows(RuntimeException.class, () -> PrimerService.prepare(map("-F", "ACGT")));        // empty assay name
        assertThrows(RuntimeException.class, () -> PrimerService.prepare(map("assay-", "ACGT")));    // dash at end
    }

    @Test
    void primerIdsBlastCannotKeepAreRefusedSayingWhy() {
        // makeblastdb wrote Café-F as Caf##-F and succeeded: every hit of the primer was then dropped.
        PipelineException error = assertThrows(PipelineException.class,
                () -> PrimerService.prepare(map("Caf\u00e9-F", "ACGTACGT")));
        assertTrue(error.getMessage().contains("(\u00e9)") && error.getMessage().contains("such as Cafe-F"),
                error.getMessage());
        assertEquals("stx_-F", PrimerService.asciiSuggestion("stx\u0394-F"));
        assertDoesNotThrow(() -> PrimerService.prepare(map("16S.v2_(a)-F", "ACGTACGT")));
    }

    @Test
    void invalidCharactersAreRejected() {
        assertThrows(RuntimeException.class, () -> PrimerService.prepare(map("assay-F", "ACGU")));
        assertThrows(RuntimeException.class, () -> PrimerService.prepare(map("assay-F", "ACG T")));
    }

    private static Map<String, String> map(String id, String seq) {
        Map<String, String> primers = new LinkedHashMap<>();
        primers.put(id, seq);
        return primers;
    }
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path dir;

    @Test
    void loadAndPrepareReadsMultiLineFastaAndWritesTheBaitsSequences() throws java.io.IOException {
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("primers.fasta"),
                ">assay-F\nACGT\nacgt\n\n>assay-R\nACRTACG\n");
        java.nio.file.Path input = java.nio.file.Files.writeString(dir.resolve("in.fasta"), ">c\nACGT\n");
        java.nio.file.Path out = dir.resolve("out");
        var config = PipelineConfig.builder(input, out, primerFile).build();
        var directories = PipelineDirectories.create(out);

        PrimerPanel prepared = PrimerService.loadAndPrepare(config, directories, warning -> { });
        Map<String, String> primers = prepared.sequences();

        assertTrue(prepared.expectedSizes().isEmpty());

        assertEquals("ACGTACGT", primers.get("assay-F")); // lines joined, uppercased
        assertEquals("ACRTACG", primers.get("assay-R"));  // one oligo, as written
        // The read bait matches letter for letter: it is given each sequence the oligo stands for (R: A or G).
        assertEquals(">assay-F\nACGTACGT\n>assay-R_0\nACATACG\n>assay-R_1\nACGTACG\n",
                java.nio.file.Files.readString(directories.primerDatabase()));
    }

    @Test
    void everyIupacCodeExpandsToItsBases() {
        Map<String, char[]> expected = Map.ofEntries(
                Map.entry("R", "AG".toCharArray()), Map.entry("Y", "TC".toCharArray()),
                Map.entry("S", "GC".toCharArray()), Map.entry("W", "AT".toCharArray()),
                Map.entry("K", "TG".toCharArray()), Map.entry("M", "AC".toCharArray()),
                Map.entry("B", "TGC".toCharArray()), Map.entry("D", "ATG".toCharArray()),
                Map.entry("H", "ATC".toCharArray()), Map.entry("V", "ACG".toCharArray()),
                Map.entry("N", "ATCG".toCharArray()));
        for (var entry : expected.entrySet()) {
            Map<String, String> expanded = ca.canada.inspection.pcr.PrimerPanel.of(
                    PrimerService.prepare(map("x-F", "AAAAAA" + entry.getKey()))).expanded();
            assertEquals(entry.getValue().length, expanded.size(), "code " + entry.getKey());
            // In the order its sequences are numbered.
            for (int i = 0; i < entry.getValue().length; i++) {
                assertEquals("AAAAAA" + entry.getValue()[i], expanded.get("x-F_" + i), "code " + entry.getKey());
            }
        }
        // Two Ns expand to 16 combinations.
        assertEquals(16, ca.canada.inspection.pcr.PrimerPanel.of(PrimerService.prepare(map("x-F", "AAAAANN")))
                .expanded().size());
    }

    @Test
    void anOligoTooShortToBeSearchedForIsRefusedAndABadCharacterNamed() {
        // Under 7 bases an oligo is not searched for (BLAST's shortest word up to 2.x, kept).
        PipelineException shortOne = assertThrows(PipelineException.class, () -> PrimerService.prepare(map("x-F", "ACGTAC")));
        assertTrue(shortOne.getMessage().startsWith("Primer x-F is 6 bases long: an oligo must be at least 7 bases long"), shortOne.getMessage());
        assertEquals(1, PrimerService.prepare(map("x-F", "ACGTACG")).size());
        // Over 100 bases an oligo is refused: its Tm cannot be worked out reliably (it was accepted, and judged on
        // a calculation that does not hold past about 110 base pairs).
        assertEquals(1, PrimerService.prepare(map("x-F", "ACGTC".repeat(20))).size());
        PipelineException longOne = assertThrows(PipelineException.class,
                () -> PrimerService.prepare(map("x-F", "ACGTC".repeat(20) + "A")));
        assertTrue(longOne.getMessage().startsWith("Primer x-F is 101 bases long: an oligo of more than 100 bases is"
                + " refused, because its melting temperature cannot be worked out reliably"), longOne.getMessage());
        PipelineException bad = assertThrows(PipelineException.class, () -> PrimerService.prepare(map("x-F", "ACGT.ACG")));
        assertTrue(bad.getMessage().startsWith("Primer sequence of x-F holds characters that are not bases (.)"),
                bad.getMessage());
    }

    @Test
    void blankSequencesAreRejected() {
        assertThrows(RuntimeException.class, () -> PrimerService.prepare(map("x-F", "   ")));
    }

    @Test
    void headerDescriptionIsNotPartOfThePrimerId() throws java.io.IOException {
        // Before, the whole header was the ID: BLAST named the primer "assay-F", no hit
        // matched "assay-F forward primer", and the assay was silently never reported.
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("described.fasta"),
                ">assay-F forward primer, Smith 2010\nACGTACG\n>assay-R\treverse\nACGTACG\n");

        PrimerService.PrimerFile file = PrimerService.read(primerFile);

        assertEquals(java.util.List.of("assay-F", "assay-R"), java.util.List.copyOf(file.sequences().keySet()));
        assertTrue(file.expectedSizes().isEmpty());
        assertEquals(Map.of("assay-F", "ACGTACG", "assay-R", "ACGTACG"), PrimerService.prepare(file.sequences()));
    }

    @Test
    void theAssaysOfAMultiplexAreReadFromTheHeaders() throws java.io.IOException {
        // Singleplex and multiplex assays in one file: only those sharing a mix= pair across assays.
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("mixed.fasta"),
                ">a-F mix=panel1\nACGT\n>a-R\nACGT\n>b-F size=300 mix=panel1\nACGT\n>b-R\nACGT\n"
                        + ">c-F\nACGT\n>c-R\nACGT\n");

        PrimerService.PrimerFile file = PrimerService.read(primerFile);

        assertTrue(file.mixGroups().shareAReaction("a", "b"));
        assertFalse(file.mixGroups().shareAReaction("a", "c"));
        assertEquals(java.util.List.of("b"), java.util.List.copyOf(file.expectedSizes().assays()));
    }

    @Test
    void productSizesDeclaredInHeadersAreRead() throws java.io.IOException {
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("sized.fasta"),
                ">its-F size=420-450 other=575\nACGTACG\n>its-R\nACRTACG\n>plain-F\nACGTACG\n>plain-R\nACGTACG\n");
        java.nio.file.Path input = java.nio.file.Files.writeString(dir.resolve("in2.fasta"), ">c\nACGT\n");
        var config = PipelineConfig.builder(input, dir.resolve("out2"), primerFile).build();

        PrimerPanel prepared = PrimerService.loadAndPrepare(config,
                PipelineDirectories.create(dir.resolve("out2")), warning -> { });

        assertEquals(java.util.Set.of("its-F", "its-R", "plain-F", "plain-R"), prepared.ids());
        assertEquals("target", prepared.expectedSizes().labelText("its", 420));
        assertEquals("other", prepared.expectedSizes().labelText("its", 580));
        assertEquals("unexpected", prepared.expectedSizes().labelText("its", 100));
        assertEquals("", prepared.expectedSizes().labelText("plain", 100));
    }

    @Test
    void unreadableProductSizeNamesThePrimerAndTheFile() throws java.io.IOException {
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("bad.fasta"),
                ">assay-F size=big\nACGT\n>assay-R\nACGT\n");

        PipelineException error = assertThrows(PipelineException.class, () -> PrimerService.read(primerFile));

        assertTrue(error.getMessage().startsWith("Primer assay-F: cannot read the product size 'big' in 'size=big'."),
                error.getMessage());
        assertTrue(error.getMessage().endsWith("(primer file " + primerFile + ")"), error.getMessage());
    }

    @Test
    void anAssayWithoutAForwardOrAReversePrimerIsRejectedByName() throws java.io.IOException {
        // Before, such an assay was left out of every report without a word: it looked negative.
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("incomplete.fasta"),
                ">toxA-F size=312\nACGT\n>stxQ-F\nACGT\n>stxQ-R\nACGT\n>stxQ-P\nACGT\n>probeOnly-P\nACGT\n");

        PipelineException error = assertThrows(PipelineException.class, () -> PrimerService.read(primerFile));

        assertEquals("Every assay needs a forward (-F) and a reverse (-R) primer, but probeOnly-F, probeOnly-R, toxA-R"
                + " are missing from the primer file " + primerFile, error.getMessage());
    }

    @Test
    void anIdCutShortByASpaceIsNamedForItsSuffixNotAsADuplicate() throws java.io.IOException {
        // ">tox A-F" and ">tox A-R": the ID is "tox". It was said to appear twice, to be renamed tox_1 and tox_2,
        // which the run refuses too.
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("space.fasta"),
                ">tox A-F\nACGTACG\n>tox A-R\nACGTACG\n");

        PipelineException error = assertThrows(PipelineException.class, () -> PrimerService.read(primerFile));

        assertTrue(error.getMessage().startsWith("Primer ID must follow the <assay>-F / <assay>-R / <assay>-P naming"
                + " convention: tox "), error.getMessage());
    }

    @Test
    void aBadPrimerIdIsRejectedWhenTheFileIsRead() throws java.io.IOException {
        java.nio.file.Path primerFile = java.nio.file.Files.writeString(dir.resolve("badid.fasta"),
                ">assay-F\nACGT\n>assay_R\nACGT\n");

        PipelineException error = assertThrows(PipelineException.class, () -> PrimerService.read(primerFile));

        assertTrue(error.getMessage().contains("naming convention: assay_R (the role letter ends the ID"), error.getMessage());
    }

    @org.junit.jupiter.api.Test
    void aPrimerFileThatWouldChangeResultsSilentlyIsRejected() throws java.io.IOException {
        java.nio.file.Path emptyProbe = java.nio.file.Files.writeString(dir.resolve("probe.fasta"),
                ">toxA-F\nACGTACGTACGT\n>toxA-R\nTTTTGGGGCCCC\n>toxA-P\n");
        // Left out, the probe-less assay would be reported on its primers alone.
        assertEquals("Primer toxA-P has no sequence in the primer file " + emptyProbe,
                org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                        () -> PrimerService.read(emptyProbe)).getMessage());

        java.nio.file.Path twice = java.nio.file.Files.writeString(dir.resolve("twice.fasta"),
                ">toxB-F\nAAAAAAAAAAAA\n>toxB-F\nGGGGGGGGGGGG\n>toxB-R\nCCCCCCCCCCCC\n");
        assertEquals("Primer ID toxB-F appears twice in the primer file " + twice
                        + "; give each primer its own ID (toxB-F_1, toxB-F_2)",
                org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                        () -> PrimerService.read(twice)).getMessage());

        java.nio.file.Path degenerate = java.nio.file.Files.writeString(dir.resolve("n.fasta"),
                ">wide-F\nACGTNNNNNNNNNACGT\n>wide-R\nACGTACGTACGT\n");
        java.nio.file.Path out = dir.resolve("out3");
        var config = PipelineConfig.builder(degenerate, out, degenerate).build();
        var error = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                () -> PrimerService.loadAndPrepare(config, PipelineDirectories.create(out), warning -> { }));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().startsWith("Primer wide-F is too degenerate"),
                error.getMessage());
    }

    @org.junit.jupiter.api.Test
    void aPrimerFileThatWouldLoseAPrimerSilentlyIsRejected() throws java.io.IOException {
        // Up to 2.x X-F_1 would have replaced the second sequence of the degenerate X-F (R: A or G), and was
        // refused. A degenerate primer is one oligo since 3.0: the two are two primers of the forward role.
        java.nio.file.Path both = java.nio.file.Files.writeString(dir.resolve("both.fasta"),
                ">X-F\nACGTRACGTACG\n>X-F_1\nTTTTTTTTTTTT\n>X-R\nCCCCCCCCCCCC\n");
        java.nio.file.Path out = dir.resolve("out4");
        var config = PipelineConfig.builder(both, out, both).build();
        assertEquals(java.util.List.of("X-F", "X-F_1"), PrimerService.loadAndPrepare(config,
                PipelineDirectories.create(out), warning -> { }).assays().get("X").forward());

        java.nio.file.Path noHeader = java.nio.file.Files.writeString(dir.resolve("plain.txt"), "ACGTACGTACGT\n");
        assertEquals("The primer file " + noHeader + " has a sequence before its first header line (a line starting"
                + " with > and the primer ID)", assertThrows(PipelineException.class,
                () -> PrimerService.read(noHeader)).getMessage());

        java.nio.file.Path empty = java.nio.file.Files.writeString(dir.resolve("empty.fasta"), "\n");
        assertTrue(assertThrows(PipelineException.class, () -> PrimerService.read(empty)).getMessage()
                .startsWith("The primer file " + empty + " has no primer"));
    }

    @Test
    void aPrimerFileSavedByNotepadIsRead() throws java.io.IOException {
        // UTF-8 with a byte order mark and CRLF line ends: refused for "a sequence before its first header line".
        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] text = ">toxA-F size=312\r\nTTTCCTCATGCAATTCAAAACC\r\n>toxA-R\r\nATGTCCGTAATGTAGGCGAAA\r\n"
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] both = new byte[bom.length + text.length];
        System.arraycopy(bom, 0, both, 0, bom.length);
        System.arraycopy(text, 0, both, bom.length, text.length);
        java.nio.file.Path notepad = java.nio.file.Files.write(dir.resolve("notepad.fasta"), both);

        PrimerService.PrimerFile file = PrimerService.read(notepad);

        assertEquals(java.util.Set.of("toxA-F", "toxA-R"), file.sequences().keySet());
        assertEquals("TTTCCTCATGCAATTCAAAACC", file.sequences().get("toxA-F"));
    }
}
