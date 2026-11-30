package ca.canada.inspection.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The JSON a run writes is read back as it was written, and what is not JSON is refused with where. */
class JsonTest {

    @Test
    void aDocumentIsWrittenInOrderAndReadBackAsItWas() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("Sample", "isolate \"7\"\tB\\C\nline");
        row.put("AmpliconSize", 118L);
        row.put("ForwardTm", new BigDecimal("55.0"));
        row.put("ProbeDetected", true);
        row.put("Minority", false);
        row.put("Reason", null);
        row.put("Files", List.of("a_R1.fastq.gz", "a_R2.fastq.gz"));
        row.put("Sizes", List.of());
        row.put("Nested", Map.of());
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema", "insilicoPCR/results/1");
        document.put("products", List.of(row, row));
        document.put("é °C \u2028", "\u0001");

        String text = Json.write(document);

        assertEquals(document, Json.parse(text));
        assertEquals(List.of("schema", "products", "é °C \u2028"), List.copyOf(Json.parseObject(text).keySet()));
        // A number stays as it is written: a Tm of 55.0 is not 55, nor 55.00.
        assertTrue(text.contains("\"ForwardTm\": 55.0,"), text);
        assertTrue(text.contains("\"Files\": [\"a_R1.fastq.gz\", \"a_R2.fastq.gz\"]"), text);
        assertTrue(text.contains("\"isolate \\\"7\\\"\\tB\\\\C\\nline\"") && text.contains("\"\\u0001\"")
                && text.contains("\\u2028"), text);
        assertTrue(text.endsWith("}\n") && !text.contains("\r"));
    }

    @Test
    void theNumbersOfARunAreWrittenPlainly() {
        assertEquals("[1, 2, 59.6, 0.000001, 12345678901234567890]\n", Json.write(Arrays.asList(1, 2L, 59.6,
                new BigDecimal("0.000001"), new BigDecimal("12345678901234567890"))));
        assertThrows(IllegalArgumentException.class, () -> Json.write(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> Json.write(new Object()));
        assertEquals(new BigDecimal("12345678901234567890"), Json.parse("12345678901234567890"));
        assertEquals(-3L, Json.parse(" -3 "));
        assertEquals(new BigDecimal("1E+2"), Json.parse("1e2"));
    }

    @Test
    void whatAnotherProgramWroteIsReadToo() {
        assertEquals(Map.of("a", List.of(true, false), "b", "/é\u00e9\b\f"),
                Json.parse("{\"a\":[true,false]\r\n,\t\"b\" : \"\\/\\u00e9é\\b\\f\"}"));
        assertEquals(Arrays.asList((Object) null), Json.parse("[null]"));
        assertEquals(Map.of(), Json.parse("{}"));
    }

    @Test
    void theEdgesOfWhatJsonAllowsAreRead() {
        // A byte order mark, which Windows tools put before what they save.
        assertEquals(Map.of("a", 1L), Json.parse("\uFEFF{\"a\": 1}"));
        // Whole numbers that a long holds are longs, to its last; beyond, the number is kept in full.
        assertEquals(Long.MAX_VALUE, Json.parse("9223372036854775807"));
        assertEquals(Long.MIN_VALUE, Json.parse("-9223372036854775808"));
        assertEquals(new BigDecimal("9223372036854775808"), Json.parse("9223372036854775808"));
        assertEquals(0L, Json.parse("-0"));
        assertEquals(new BigDecimal("1E+400"), Json.parse("1E400"));
        assertEquals("\uD83D\uDE00", Json.parse("\"\\ud83d\\ude00\""));
        assertEquals(Map.of("a", 2L), Json.parse("{\"a\": 1, \"a\": 2}"), "a name given twice: the last");
        // Nested as deep as this class reads and writes, and no deeper: what it writes, it reads back.
        Object deepest = List.of();
        for (int level = 1; level < Json.MAX_DEPTH; level++) {
            deepest = List.of(deepest);
        }
        assertEquals(deepest, Json.parse("[".repeat(Json.MAX_DEPTH) + "]".repeat(Json.MAX_DEPTH)));
        assertEquals(deepest, Json.parse(Json.write(deepest)));
        Object tooDeep = List.of(deepest);
        assertThrows(IllegalArgumentException.class, () -> Json.write(tooDeep));
        List<Object> itself = new java.util.ArrayList<>();
        itself.add(itself);
        assertThrows(IllegalArgumentException.class, () -> Json.write(itself), "a list that holds itself");
        // A number as long as is read; one longer is neither read nor written.
        assertEquals(new BigDecimal("1".repeat(Json.MAX_NUMBER)), Json.parse("1".repeat(Json.MAX_NUMBER)));
        assertThrows(IllegalArgumentException.class, () -> Json.write(new BigDecimal("1".repeat(Json.MAX_NUMBER + 1))));
        // Where an error is: the character itself, counted from 1, a byte order mark not counted.
        assertEquals("Not JSON: an escape that JSON does not have at character 3",
                assertThrows(IllegalArgumentException.class, () -> Json.parse("\"\\x\"")).getMessage());
        assertEquals("Not JSON: an array is not closed at character 4",
                assertThrows(IllegalArgumentException.class, () -> Json.parse("\uFEFF[1 2]")).getMessage());
        assertThrows(IllegalArgumentException.class, () -> Json.parse(null));
    }

    @Test
    void whatCannotBeWrittenAsItIsIsWrittenSafelyOrRefused() {
        // Half of a pair of characters with its other half missing is no text a file can hold: written as an
        // escape (the file could not be saved, and the run failed with it).
        assertEquals("\"a\\ud800b \uD83D\uDE00 \\udc00\"\n", Json.write("a\uD800b \uD83D\uDE00 \uDC00"));
        assertEquals("a\uD800b", Json.parse(Json.write("a\uD800b")));
        // A number with a vast exponent is not written out in full (a thousand million digits).
        assertEquals("1E+999999999\n", Json.write(new BigDecimal("1E+999999999")));
        assertEquals("1000\n", Json.write(new BigDecimal("1E+3")));
        assertEquals("1" + "0".repeat(99) + "\n", Json.write(new BigDecimal("1E+99")));
        assertEquals("1E+100\n", Json.write(new BigDecimal("1E+100")));
        // Every character a reader could trip on is an escape; a pair of halves in the wrong order is two alone.
        assertEquals("\"\\u007f\\u2029\\udc00\\ud800\\ud800\\ud800\"\n", Json.write("\u007f\u2029\uDC00\uD800\uD800\uD800"));
        assertEquals("[1, 2]\n", Json.write(new java.util.LinkedHashSet<>(List.of(1, 2))), "a set, in its order");
        // A file's path can be walked, element by element, without end: not a list. Nor a name that is no text.
        assertThrows(IllegalArgumentException.class, () -> Json.write(java.nio.file.Path.of("a")));
        java.util.Map<Object, Object> numbered = new java.util.HashMap<>();
        numbered.put(1, "x");
        assertThrows(IllegalArgumentException.class, () -> Json.write(numbered));
    }

    @Test
    void aListIsWrittenAsItIsWalkedNotHeldAsText() throws java.io.IOException {
        // A list that makes each row as it is asked for, once: a document of millions of rows needs one row's memory.
        int[] asked = {0};
        List<Map<String, Object>> rows = new java.util.AbstractList<>() {
            @Override
            public Map<String, Object> get(int index) {
                asked[0]++;
                return Map.of("n", (long) index);
            }

            @Override
            public int size() {
                return 100;
            }
        };
        StringBuilder out = new StringBuilder();
        Json.write(out, Map.of("rows", rows));
        assertEquals(100, asked[0], "each row asked for once");
        assertEquals(rows, ((Map<?, ?>) Json.parse(out.toString())).get("rows"));
        // A short list too: looked at to see whether it fits on a line, it was asked for each row twice.
        asked[0] = 0;
        Json.write(new StringBuilder(), rows.subList(0, 20));
        assertEquals(20, asked[0]);
        // What cannot be written to is said by the writing, not swallowed.
        assertThrows(java.io.IOException.class, () -> Json.write(new Appendable() {
            @Override
            public Appendable append(CharSequence text) throws java.io.IOException {
                throw new java.io.IOException("no space left");
            }

            @Override
            public Appendable append(CharSequence text, int start, int end) throws java.io.IOException {
                throw new java.io.IOException("no space left");
            }

            @Override
            public Appendable append(char c) throws java.io.IOException {
                throw new java.io.IOException("no space left");
            }
        }, rows));
        // Short and plain: on one line; longer, one element a line.
        assertEquals("[1, 2]\n", Json.write(List.of(1, 2)));
        assertTrue(Json.write(java.util.stream.IntStream.range(0, 40).boxed().toList()).startsWith("[\n  0,\n  1,"));
    }

    @Test
    void whatIsNotJsonIsRefusedSayingWhere() {
        for (String wrong : List.of("", "{", "[1,", "[1 2]", "{\"a\" 1}", "{a: 1}", "\"open", "\"\\x\"", "\"\\u12\"",
                "\"\\u12zz\"", "tru", "1.2.3", "{} x", "{\"a\":1,}", "[".repeat(100), "[".repeat(65) + "]".repeat(65),
                // Stricter than Java's own numbers: JSON has no plus sign, no zero before a digit, no bare point.
                "01", "-01", "+1", ".5", "5.", "1.e5", "NaN", "-Infinity", "1e99999999999",
                // A sign is no hexadecimal digit, and a control character is written as an escape.
                "\"\\u+123\"", "\"\\u-001\"", "\"a\tb\"", "\"a\nb\"", "\"a\u0000b\"",
                // A number of a million digits took minutes to read.
                "1".repeat(401))) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> Json.parse(wrong), wrong);
            assertTrue(error.getMessage().startsWith("Not JSON: ") && error.getMessage().contains(" at character "),
                    error.getMessage());
        }
        assertThrows(IllegalArgumentException.class, () -> Json.parseObject("[1]"));
    }
}
