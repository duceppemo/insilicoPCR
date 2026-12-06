package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.report.RunDetails;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The one description of a run's settings, for the HTML report, QAlog.txt and the run's log. */
class RunSettingsTest {

    private static PipelineConfig.Builder config() {
        return PipelineConfig.builder(Path.of("in"), Path.of("out"), Path.of("primers.fasta"));
    }

    @Test
    void everySettingThatDecidesTheResultsIsListed() {
        PipelineConfig config = config().threads(3).ampliconOptions(AmpliconOptions.builder().maxLength(0)
                .tmGate(ca.canada.inspection.pcr.TmGate.at(58)).build()).build();

        List<String> lines = RunSettings.lines(config, false);

        assertEquals(List.of("Settings:",
                "  Primer and probe sites (--anneal-temp, --tm-margin, --na, --mg, --dntp, --oligo-conc): site Tm at"
                        + " least 53 °C (58 - 5); 50 mM Na+, 3 mM Mg2+, 0.8 mM dNTP, 250 nM oligo",
                "  3' window / max penalty (--3p-window / --3p-penalty): 5 / 0",
                "  3' flag line (--3p-flag-penalty): 3: a product the 3' rule alone refuses, up to that 3' penalty,"
                        + " is listed as a 3' mismatch, neither positive nor negative",
                "  Product length (--min-length to --max-length): 0 to no limit",
                "  Search for primer sites: the program's own",
                "  Threads (-t): 3",
                "  Input check (--input-check): full",
                "  Memory (--memory): " + RunSettings.bbtoolsMemory(0)), lines);
    }

    @Test
    void theFlagLineSaysWhatItKeepsAndForWhichAssaysNot() {
        // Off: a product the 3' rule refuses is no product, as up to 3.0.
        assertEquals("0: none (a product the 3' rule refuses is no product)",
                RunSettings.threePrimeFlag(AmpliconOptions.builder().threePrimeFlagPenalty(0).build()));
        // At or below --3p-penalty it keeps nothing either.
        assertEquals("2: none (a product the 3' rule refuses is no product)", RunSettings.threePrimeFlag(
                AmpliconOptions.builder().threePrimePenalty(2).threePrimeFlagPenalty(2).build()));
        // The assays that declare 3p=strict are named, in order.
        assertEquals("3: a product the 3' rule alone refuses, up to that 3' penalty, is listed as a 3' mismatch,"
                + " neither positive nor negative; not for BA, BS (3p=strict)", RunSettings.threePrimeFlag(
                AmpliconOptions.defaults().withStrictThreePrime(java.util.Set.of("BS", "BA"))));
    }

    @Test
    void aRunWithReadsListsTheFastqSettingsToo() {
        List<RunDetails.Setting> settings = RunSettings.of(config().build(), true);

        assertEquals("k=31 mincountseed=2 mincov=1 mincontig=60", value(settings, "Tadpole assembly"));
        // The share labels the mini-assembly's own products too (since 3.0), and the setting says so.
        assertEquals("at least 2 reads or read pairs and 30% of informative reads (under that share, listed as a minority"
                + " product; so is a product of the mini-assembly that a read or a merged pair holds whole)",
                value(settings, "Read-level calls"));
        // The threshold as everywhere: to a tenth, rounded up (it read "89%" for 0.8914).
        assertTrue(RunSettings.readLevelCalls(0.8914).startsWith("at least 2 reads or read pairs and 89.2% of"
                + " informative reads"), RunSettings.readLevelCalls(0.8914));
        String extension = value(settings, "Read extension");
        assertTrue(extension.startsWith("unreported: for assays in no contig and in no read, when reads carry both"
                + " primers, up to 150 reads per primer"), extension);
        // As the command runs it, not a copy that could drift from it.
        assertTrue(extension.contains("Tadpole mode=extend k=31 " + String.join(" ", BbtoolsCommands.EXTEND_OPTIONS)),
                extension);
        assertTrue(extension.contains("at least 2 extended reads seeded from one primer"), extension);
        assertTrue(extension.contains("read pairs holding each of its windows (the largest window of 100, 150, ..."
                + " bases whose median is held by 10 pairs; none held by fewer than 2 or 10% of the median), and no"
                + " repeat that long with another copy in the sample"), extension);
        assertTrue(RunSettings.readExtension(ReadExtensionCaller.Mode.TARGET).startsWith("target: for assays in no"
                + " contig and in no read, and assays without a product of their declared target size"));
        assertEquals("off", RunSettings.readExtension(ReadExtensionCaller.Mode.OFF));
        assertFalse(RunSettings.of(config().build(), false).stream()
                .anyMatch(setting -> setting.label().contains("FASTQ")));
    }

    @Test
    void theHtmlReportGetsThePathsThenTheSettings() {
        RunDetails details = RunSettings.details("9.9.9", config().build(), false, "BLAST+ 2.17.0, BBTools 40.04");

        assertEquals("9.9.9", details.version());
        assertEquals(List.of("Input", "Primer file", "Output folder",
                        "Primer and probe sites (--anneal-temp, --tm-margin, --na, --mg, --dntp, --oligo-conc)"),
                details.settings().subList(0, 4).stream().map(RunDetails.Setting::label).toList());
        // The programs' versions last: a result is audited with them.
        assertEquals("Tools: BLAST+ 2.17.0, BBTools 40.04", details.settings().getLast().label() + ": "
                + details.settings().getLast().value());
        // The reactions of a multiplex file, after the paths, as QAlog.txt lists them.
        RunDetails mixed = RunSettings.details("9.9.9", config().build(), false, "-", java.util.Map.of(
                "one", new java.util.TreeSet<>(List.of("a", "b")), "two", new java.util.TreeSet<>(List.of("c", "d")))
                .entrySet().stream().collect(java.util.stream.Collectors.toMap(java.util.Map.Entry::getKey,
                        java.util.Map.Entry::getValue, (x, y) -> x, java.util.TreeMap::new)));
        assertEquals("Assays sharing a reaction (mix=): one: a, b; two: c, d", mixed.settings().get(3).label() + ": "
                + mixed.settings().get(3).value());
        // The degenerate oligos, each with how many sequences it stands for.
        java.util.Map<String, Long> folds = new java.util.LinkedHashMap<>();
        folds.put("toxA-F", 4L);
        folds.put("toxA-P", 16L);
        RunDetails degenerate = RunSettings.details("9.9.9", config().build(), false, "-", java.util.Map.of(), folds);
        assertEquals("Degenerate oligos (each sequence judged as an oligo of its own): toxA-F: 4 sequences;"
                + " toxA-P: 16 sequences", degenerate.settings().get(3).label() + ": "
                + degenerate.settings().get(3).value());
    }

    @Test
    void numbersReadAsWritten() {
        assertEquals("100000", RunSettings.number(1e5));
        assertEquals("0.05", RunSettings.number(0.05));
        assertEquals("1.0E-30", RunSettings.number(1e-30));
        assertEquals("0", RunSettings.number(0));
    }

    private static String value(List<RunDetails.Setting> settings, String labelStart) {
        return settings.stream().filter(setting -> setting.label().startsWith(labelStart)).findFirst()
                .orElseThrow().value();
    }

    @Test
    void theMemoryIsListedForEveryRun() {
        assertEquals("24 GB for the programs running at once", value(RunSettings.of(config().bbtoolsMemory(24).build(),
                true), "Memory"));
        assertTrue(value(RunSettings.of(config().build(), true), "Memory").startsWith("automatic"));
        // It sizes the BLAST searches of assemblies too: listed without FASTQ input (it was not).
        assertEquals("24 GB for the programs running at once", value(RunSettings.of(config().bbtoolsMemory(24).build(),
                false), "Memory"));
    }
}
