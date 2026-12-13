package ca.canada.inspection.report;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A list of results.json is a table of the run: the same rows, each value as what it is. */
class ResultsFileTest {

    @Test
    void aTablesValuesAreTypedByTheirColumn() {
        Table table = new Table(List.of("Sample", "AmpliconSize", "ForwardTm", "NeededTm", "ProbeDetected", "Minority",
                "Files", "ContigDescription", "ReadsSupporting"),
                List.of(List.of("s", "118", "59.6", "55.0", "yes", "yes", List.of("a; b_R1.fastq.gz", "a; b_R2.fastq.gz"),
                                "", "12"),
                        List.of("-ctrl", "", "", "", "no", "", List.of(), "=HYPERLINK(1)", ""),
                        List.of("t", "n/a", "warm", "", "", "", List.of("one.fasta"), "x", "")));

        List<Map<String, Object>> rows = ResultsFile.typed(table);

        assertEquals(3, rows.size());
        assertEquals(table.columns(), List.copyOf(rows.getFirst().keySet()), "the fields, in the columns' order");
        // Numbers as numbers (a Tm as it is written: 55.0), yes and no as true and false, several values as the
        // list they are: a file name that holds what joins them in the TSV cell is one name.
        assertEquals(Arrays.asList("s", 118L, new BigDecimal("59.6"), new BigDecimal("55.0"), true, true,
                List.of("a; b_R1.fastq.gz", "a; b_R2.fastq.gz"), null, 12L), Arrays.asList(rows.getFirst().values().toArray()));
        assertEquals("a; b_R1.fastq.gz; a; b_R2.fastq.gz", Table.text(table.row(0).get(6)));
        // Nothing is null; for Minority, nothing is no. The text is the run's own, not a TSV cell's: no apostrophe
        // before a name a spreadsheet would take for a formula.
        assertEquals(Arrays.asList("-ctrl", null, null, null, false, false, List.of(), "=HYPERLINK(1)", null),
                Arrays.asList(rows.get(1).values().toArray()));
        // What is no number where one is expected is kept as it is, not lost.
        assertEquals(Arrays.asList("t", "n/a", "warm", null, null, false, List.of("one.fasta"), "x", null),
                Arrays.asList(rows.get(2).values().toArray()));
        assertEquals("maybe", ResultsFile.typed("ProbeDetected", "maybe"));
    }

    @Test
    void everyColumnOfEveryTableHasItsKindOfValue() {
        // A column added to a report is a decision for the document too: text, unless it is said here to be else.
        Set<String> text = Set.of("Sample", "Assay", "GenomeLocation", "Contig", "ContigDescription", "ForwardPrimer",
                "ReversePrimer", "Strand", "Probe", "ProbeLocation", "Pairing", "Source", "SizeCheck", "Status", "Input",
                "Reason", "Oligo", "BestSite", "Assembly", "ReadDetail", "AssemblyDetail", "ReadsCountedOn");
        List<String> columns = new ArrayList<>(ConsolidatedReport.COLUMNS);
        for (String header : List.of(SamplesReport.HEADER, NoProductReport.HEADER, FastqDiagnosticsReport.HEADER)) {
            columns.addAll(List.of(header.split("\t")));
        }
        for (String column : columns) {
            long kinds = List.of(text, ResultsFile.WHOLE, ResultsFile.DECIMAL, ResultsFile.YES_OR_NO,
                    ResultsFile.YES_OR_NOTHING, ResultsFile.SEVERAL).stream().filter(kind -> kind.contains(column)).count();
            assertEquals(1, kinds, column + " is of one kind, said here or in ResultsFile");
        }
        for (Set<String> typed : List.of(ResultsFile.WHOLE, ResultsFile.DECIMAL, ResultsFile.YES_OR_NO,
                ResultsFile.YES_OR_NOTHING, ResultsFile.SEVERAL)) {
            assertTrue(columns.containsAll(typed), "a kind names a column no table has: " + typed);
        }
    }

    @Test
    void theCallsAndTheirGroupsAreTheWordsOfTheContract() {
        // Written out: a state renamed in the program must not rename a call, and one added must be named here.
        assertEquals(List.of("target", "amplified", "other", "unexpected", "one-primer", "minority", "three-prime",
                "inconclusive", "unconfirmed", "across-ends", "unchecked", "not-detected", "none"),
                Arrays.stream(HtmlReport.State.values()).map(ResultsFile::call).toList());
        assertEquals(List.of("positive", "positive", "other-size", "other-size", "other-size", "withheld", "withheld",
                "withheld", "withheld", "undetermined", "undetermined", "negative", "negative"),
                Arrays.stream(HtmlReport.State.values()).map(ResultsFile::group).toList());
        // The plain answer, where there is one. A product that could span contig ends, and one the reads could not
        // have shown, are no negatives to rely on (the page's legend says so of each): no answer, as for a product
        // seen and withheld. They read "negative", false: a script counted an assembly broken inside its target as one.
        assertEquals(Arrays.asList(true, true, null, null, null, null, null, null, null, null, null, false, false),
                Arrays.stream(HtmlReport.State.values()).map(state -> ResultsFile.positive(ResultsFile.group(state)))
                        .toList());
        // The program's own groups count the two with the negatives: where it and the document differ is here alone.
        for (HtmlReport.State state : HtmlReport.State.values()) {
            String own = switch (state.kind().group()) {
                case POSITIVE -> "positive";
                case OTHER_SIZE -> "other-size";
                case WITHHELD -> "withheld";
                case NEGATIVE -> "negative";
            };
            assertEquals(ResultsFile.group(state).equals(own), state != HtmlReport.State.ACROSS_ENDS
                    && state != HtmlReport.State.UNCHECKED, state.name());
        }
    }

    @Test
    void aTableThatCannotBeWrittenWholeLeavesNoFile(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // A row that fails as it is made (its text is made when it is asked for): no file cut short where a whole
        // one is read, and none beside it.
        Table table = new Table(List.of("Sample"), new java.util.AbstractList<List<String>>() {
            @Override
            public List<String> get(int index) {
                if (index == 2) {
                    throw new IllegalStateException("a row that cannot be worked out");
                }
                return List.of("s" + index);
            }

            @Override
            public int size() {
                return 5;
            }
        });
        java.nio.file.Path file = dir.resolve("samples.tsv");
        java.nio.file.Files.writeString(file, "of an earlier writing\n");

        assertThrows(IllegalStateException.class, () -> table.writeTsv(file));

        assertEquals("of an earlier writing\n", java.nio.file.Files.readString(file));
        try (java.util.stream.Stream<java.nio.file.Path> files = java.nio.file.Files.list(dir)) {
            assertEquals(1, files.count());
        }
        // Whole, it replaces the file.
        new Table(List.of("Sample", "Files"), List.of(List.of("a", List.of("x; y.fasta", "z.fasta")))).writeTsv(file);
        assertEquals("Sample\tFiles\na\tx; y.fasta; z.fasta\n", java.nio.file.Files.readString(file));
    }

    @Test
    void aRowMustHaveAValueForEachColumn() {
        Table table = new Table(List.of("Sample", "Assay"), List.of(List.of("s")));
        assertThrows(IllegalStateException.class, () -> table.row(0));
        assertThrows(IllegalStateException.class, () -> ResultsFile.typed(table).getFirst());
    }
}
