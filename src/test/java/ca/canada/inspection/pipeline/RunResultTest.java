package ca.canada.inspection.pipeline;

import ca.canada.inspection.util.InputCheck;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a run that left samples out says when it ends: one sentence for the command line and the window. */
class RunResultTest {

    private static RunResult run(List<String> analysed, List<String> leftOut) {
        return new RunResult(Path.of("report.tsv"), Path.of("report.html"), analysed, leftOut);
    }

    @Test
    void aRunThatLeftNoSampleOutIsNotPartial() {
        assertFalse(run(List.of("a"), List.of()).partial());
        assertFalse(new RunResult(Path.of("report.tsv"), Path.of("report.html"), List.of("a")).partial());
        assertTrue(run(List.of("a"), List.of("b")).partial());
    }

    @Test
    void theSentenceCountsTheSamplesLeftOutAndThoseAnalysedOneOrSeveral() {
        assertEquals("1 sample was not analysed (isolate_02): the reports hold the 3 samples analysed",
                run(List.of("a", "b", "c"), List.of("isolate_02")).leftOut());
        // "the reports hold the 1 analysed" read as a figure, not as a sample.
        assertEquals("2 samples were not analysed (ISO2, iso2): the reports hold the 1 sample analysed",
                run(List.of("isolate_01"), List.of("ISO2", "iso2")).leftOut());
    }

    @Test
    void aNameWithACommaSetsTheNamesApartBySemicolons() {
        // "(a,b, c)" read as three samples.
        assertEquals("1 sample was not analysed (a,b): the reports hold the 1 sample analysed",
                run(List.of("isolate_01"), List.of("a,b")).leftOut());
        assertEquals("2 samples were not analysed (a,b; c): the reports hold the 1 sample analysed",
                run(List.of("isolate_01"), List.of("a,b", "c")).leftOut());
    }

    @Test
    void aNameWithAControlCharacterIsWrittenAsTheWarningsWriteIt() {
        // A line break in a file's name: escaped, in the form of the warning that named the sample, so that the
        // two can be matched (and no name writes a line of its own, or takes over the terminal).
        String name = "a\nb\u001b[2J";
        String warning = new InputCheck.Issue(name, List.of("x.fasta"), "the file's name holds a control or invisible"
                + " character", "rename the file").line();

        String sentence = run(List.of("isolate_01"), List.of(name)).leftOut();

        assertEquals("1 sample was not analysed (a\\u000ab\\u001b[2J): the reports hold the 1 sample analysed", sentence);
        assertTrue(warning.endsWith("Sample a\\u000ab\\u001b[2J is not analysed."), warning);
        assertFalse(sentence.contains("\n") || sentence.contains("\u001b"), "no control character is left");
    }
}
