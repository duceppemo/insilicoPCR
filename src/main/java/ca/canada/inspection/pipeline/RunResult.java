package ca.canada.inspection.pipeline;

import ca.canada.inspection.util.InputCheck;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * What a finished run wrote, so the application shows this run's reports instead of
 * looking for the newest file in the output folder.
 *
 * @param report  the consolidated {@code report.tsv} (or {@code report(<n>).tsv})
 * @param html    the HTML report next to it
 * @param samples the samples the run analysed, in run order: one gel lane each, with or
 *                without a band (samples left out by the input check are not among them)
 * @param notAnalysed the samples left out, each once, in the order they were found: a faulty file, long reads,
 *                    reads a program could not read. Neither positive nor negative
 */
public record RunResult(Path report, Path html, List<String> samples, List<String> notAnalysed) {
    public RunResult {
        Objects.requireNonNull(report, "report");
        Objects.requireNonNull(html, "html");
        samples = List.copyOf(samples);
        notAnalysed = List.copyOf(notAnalysed);
    }

    /** A run that left no sample out. */
    public RunResult(Path report, Path html, List<String> samples) {
        this(report, html, samples, List.of());
    }

    /** Whether the run left samples out: its reports are complete for the others, not for the input given. */
    public boolean partial() {
        return !notAnalysed.isEmpty();
    }

    /**
     * What a run that left samples out says when it ends, without a full stop: how many, which, and what the
     * reports hold, as "2 samples were not analysed (a, b): the reports hold the 1 sample analysed". In one place
     * for the command line, which adds its exit code, and for the window, which ended such a run as a complete
     * one. The names are written as the warnings write them ({@link InputCheck#visible}: a line break in a name
     * as {@code \\u000a}), and set apart by semicolons when one of them holds a comma.
     */
    public String leftOut() {
        List<String> names = notAnalysed.stream().map(InputCheck::visible).toList();
        String separator = names.stream().anyMatch(name -> name.contains(",")) ? "; " : ", ";
        return names.size() + (names.size() == 1 ? " sample was" : " samples were") + " not analysed ("
                + String.join(separator, names) + "): the reports hold the " + samples.size()
                + (samples.size() == 1 ? " sample" : " samples") + " analysed";
    }
}
