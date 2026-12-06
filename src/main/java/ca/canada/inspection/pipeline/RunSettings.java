package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.PairSupport;
import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.report.RunDetails;
import ca.canada.inspection.report.RunDetails.Setting;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * The settings of a run, described once: the HTML report's "Run details", {@code QAlog.txt}
 * and the run's log all list these, so none of them leaves one out or describes it otherwise.
 */
public final class RunSettings {
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private RunSettings() {
    }

    /**
     * The settings that decide the run's results, each labelled with its command-line option.
     *
     * @param withFastq whether the run has a FASTQ sample, whose settings are then listed too
     */
    static List<Setting> of(PipelineConfig config, boolean withFastq) {
        AmpliconOptions options = config.ampliconOptions();
        List<Setting> settings = new ArrayList<>();
        settings.add(new Setting("Primer and probe sites (--anneal-temp, --tm-margin, --na, --mg, --dntp,"
                + " --oligo-conc)", options.tmGate().describe()));
        settings.add(new Setting("3' window / max penalty (--3p-window / --3p-penalty)",
                options.threePrimeWindow() + " / " + options.maxThreePrimePenalty()));
        settings.add(new Setting("3' flag line (--3p-flag-penalty)", threePrimeFlag(options)));
        settings.add(new Setting("Product length (--min-length to --max-length)", options.minAmpliconLength() + " to "
                + (options.maxAmpliconLength() > 0 ? options.maxAmpliconLength() + " bp" : "no limit")));
        // Said since 3.0, for a reader used to 2.x, whose sites BLAST found.
        settings.add(new Setting(SiteSearch.SETTING, SiteSearch.OWN));
        settings.add(new Setting("Threads (-t)", String.valueOf(config.threads())));
        settings.add(new Setting("Input check (--input-check)", config.inputCheck().option()));
        if (withFastq) {
            settings.add(new Setting("Tadpole assembly (FASTQ, --tadpole-...)",
                    String.join(" ", config.tadpole().arguments())));
            settings.add(new Setting("Read-level calls (FASTQ, --read-min-fraction)",
                    readLevelCalls(config.readMinFraction())));
            settings.add(new Setting("Read extension (FASTQ, --read-extension)", readExtension(config.readExtension())));
        }
        // For assemblies too: it sizes the BLAST searches running at once (since 0.15.3).
        settings.add(new Setting("Memory (--memory)", bbtoolsMemory(config.bbtoolsMemoryGiB())));
        return settings;
    }

    /**
     * What the flag line keeps (since 3.1): products the 3' rule alone refuses up to that penalty, reported as such,
     * and the assays that declare {@code 3p=strict}.
     */
    static String threePrimeFlag(AmpliconOptions options) {
        if (!options.flagsAny()) {
            return options.threePrimeFlagPenalty() + ": none (a product the 3' rule refuses is no product)";
        }
        String strict = options.strictThreePrime().isEmpty() ? ""
                : "; not for " + String.join(", ", new java.util.TreeSet<>(options.strictThreePrime())) + " (3p=strict)";
        return options.threePrimeFlagPenalty() + ": a product the 3' rule alone refuses, up to that 3' penalty, is"
                + " listed as a 3' mismatch, neither positive nor negative" + strict;
    }

    /** The HTML report's "Run details": the run's paths, then its settings. */
    static RunDetails details(String version, PipelineConfig config, boolean withFastq, String tools) {
        return details(version, config, withFastq, tools, java.util.Map.of());
    }

    /**
     * @param reactions the assays sharing each reaction (mix= in the primer file), as QAlog.txt lists them; none
     *                  for a file of singleplex assays
     */
    static RunDetails details(String version, PipelineConfig config, boolean withFastq, String tools,
                              java.util.Map<String, java.util.Set<String>> reactions) {
        return details(version, config, withFastq, tools, reactions, java.util.Map.of());
    }

    /**
     * @param degenerate the degenerate oligos of the primer file, each with how many sequences it stands for
     *                   ({@link ca.canada.inspection.pcr.PrimerPanel#degenerate}); none for a file without one
     */
    static RunDetails details(String version, PipelineConfig config, boolean withFastq, String tools,
                              java.util.Map<String, java.util.Set<String>> reactions,
                              java.util.Map<String, Long> degenerate) {
        List<Setting> settings = new ArrayList<>();
        // One path, or the paths of several inputs (since 3.0), a comma between: for people; run.json lists them.
        settings.add(new Setting("Input", config.inputsText()));
        settings.add(new Setting("Primer file", String.valueOf(config.primers())));
        settings.add(new Setting("Output folder", String.valueOf(config.output())));
        if (!reactions.isEmpty()) {
            settings.add(new Setting("Assays sharing a reaction (mix=)", String.join("; ", reactions.entrySet().stream()
                    .map(group -> group.getKey() + ": " + String.join(", ", group.getValue())).toList())));
        }
        if (!degenerate.isEmpty()) {
            settings.add(new Setting(DEGENERATE, degenerate(degenerate)));
        }
        settings.addAll(of(config, withFastq));
        settings.add(new Setting("Tools", tools));
        return new RunDetails(DATE_FORMAT.format(LocalDateTime.now()), version, settings);
    }

    /** What the run details call the list of the degenerate oligos. */
    static final String DEGENERATE = "Degenerate oligos (each sequence judged as an oligo of its own)";

    /** The degenerate oligos as the run details list them: each with how many sequences it stands for. */
    static String degenerate(java.util.Map<String, Long> folds) {
        return String.join("; ", folds.entrySet().stream()
                .map(oligo -> oligo.getKey() + ": " + oligo.getValue() + " sequences").toList());
    }

    /** The settings as lines of a log: a heading, then one indented line each. */
    static List<String> lines(PipelineConfig config, boolean withFastq) {
        List<String> lines = new ArrayList<>();
        lines.add("Settings:");
        of(config, withFastq).forEach(setting -> lines.add("  " + setting.label() + ": " + setting.value()));
        return lines;
    }

    /** The BBTools memory asked for: so many GB, or worked out from the computer. */
    public static String bbtoolsMemory(int gib) {
        return gib > 0 ? gib + " GB for the programs running at once"
                : "automatic: " + ChildJavaMemory.automatic();
    }

    /**
     * What a read-level call needs, with this share of informative reads; and that the share labels the
     * mini-assembly's own products too, those that a read or a merged pair holds whole (since 3.0: a run with a high share has them
     * labelled, by design, and the setting said nothing of them).
     */
    public static String readLevelCalls(double readMinFraction) {
        return "at least " + ReadLevelCaller.MIN_SUPPORTING_READS + " reads or read pairs and "
                + ReadLevelCaller.threshold(readMinFraction) + " of informative reads (under that share, listed as a"
                + " minority product; so is a product of the mini-assembly that a read or a merged pair holds whole)";
    }

    /** What the read extension does in {@code mode}. */
    public static String readExtension(ReadExtensionCaller.Mode mode) {
        if (mode == ReadExtensionCaller.Mode.OFF) {
            return "off";
        }
        return mode + ": for " + mode.description() + ", when reads carry both primers, up to "
                + ReadExtensionCaller.MAX_SEEDS_PER_PRIMER + " reads per primer are extended through the reads baited in rounds"
                + " (Tadpole mode=extend k=" + ReadExtensionCaller.K + " "
                + String.join(" ", BbtoolsCommands.EXTEND_OPTIONS) + "); a product needs at least "
                + ReadExtensionCaller.MIN_CLOSING_READS_PER_SIDE + " extended reads seeded from one primer, and"
                + " read pairs holding each of its windows (the largest window of " + PairSupport.MIN_WINDOW + ", "
                + (PairSupport.MIN_WINDOW + PairSupport.WINDOW_STEP) + ", ... bases whose median is held by "
                + PairSupport.MIN_MEDIAN_FRAGMENTS + " pairs; none held by fewer than "
                + PairSupport.MIN_WINDOW_FRAGMENTS + " or " + Math.round(100 * PairSupport.MIN_WINDOW_SHARE)
                + "% of the median), and no repeat that long with another copy in the sample";
    }

    /** A number as a person writes it: 100000, 0.05; very large or small ones as 1.0E-30. */
    static String number(double value) {
        double size = Math.abs(value);
        if (value == 0 || (size >= 1e-6 && size < 1e9)) {
            return ca.canada.inspection.util.Numbers.plain(value);
        }
        return String.valueOf(value);
    }
}
