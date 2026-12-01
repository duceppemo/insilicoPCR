package ca.canada.inspection.insilicopcr;

import ca.canada.inspection.pipeline.RunResult;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PcrPipelineTaskTest {

    @Test
    void theLogAreaKeepsItsLatestLinesWhole() {
        // A large FASTQ run's lines slowed the window: the area keeps the latest, cut at a line start.
        String text = "line one\nline two\nline three\n";

        assertEquals(0, PcrPipelineTask.cutPoint(text, text.length(), 10), "within the limit");
        int cut = PcrPipelineTask.cutPoint(text, 20, 14);
        assertEquals("line three\n", text.substring(cut));
    }

    @Test
    void theWindowEndsARunThatLeftSamplesOutBySayingSo() {
        // Such a run ended in the window exactly as a complete one, the warnings scrolled away. The command
        // line's sentence, without what is the command line's alone (the exit code, --allow-partial).
        Path report = Path.of("report.tsv");
        Path html = Path.of("report.html");

        assertEquals("1 sample was not analysed (isolate_02): the reports hold the 3 samples analysed. The reports"
                + " list it, with the reason: the HTML report under Input not analysed, and samples.tsv.",
                PcrPipelineTask.leftOutNote(new RunResult(report, html, List.of("a", "b", "c"), List.of("isolate_02"))));
        String two = PcrPipelineTask.leftOutNote(new RunResult(report, html, List.of("a"), List.of("x", "y")));
        assertEquals("2 samples were not analysed (x, y): the reports hold the 1 sample analysed. The reports list"
                + " them, with the reason: the HTML report under Input not analysed, and samples.tsv.", two);
        assertEquals(-1, two.indexOf("Exit code"));
        assertEquals(-1, two.indexOf("--allow-partial"));
    }
}
