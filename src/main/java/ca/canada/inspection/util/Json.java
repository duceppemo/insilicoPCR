package ca.canada.inspection.util;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JSON as a run writes it ({@code results.json}, {@code run.json}) and reads it back: objects as maps in the
 * order written, arrays as lists, and the values a report holds. No library: the files are small and plain, and
 * the program adds nothing to what it ships.
 *
 * <p>Values: {@code null}, {@link Boolean}, {@link String}, whole numbers as {@link Long}, the others as
 * {@link BigDecimal}, which keeps a number of a report as it is written ({@code 55.0} stays {@code 55.0}),
 * {@link Map} with string keys, in the order it gives its members (give it one that keeps an order), and
 * {@link List} or another collection.</p>
 */
public final class Json {
    private Json() {
    }

    /** {@code value} as text, indented, one member or element a line; a short list of plain values on one line. */
    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        try {
            write(out, value);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e); // a StringBuilder throws none
        }
        return out.toString();
    }

    /**
     * Writes {@code value} to {@code out} as it goes, ending with a line break: a list is written element by
     * element, never held as text, so that a document of millions of rows needs the memory of one.
     *
     * @throws IllegalArgumentException for what JSON, or this reader of it, cannot hold: a member's name that is
     *                                  no text, a value of another kind, a number of more than {@link #MAX_NUMBER}
     *                                  characters, lists nested deeper than {@link #MAX_DEPTH}
     */
    public static void write(Appendable out, Object value) throws IOException {
        Out buffered = new Out(out);
        write(buffered, value, 0);
        buffered.text.append('\n');
        buffered.flush();
    }

    /**
     * What is written, gathered and handed on a piece at a time: character by character, a writer to a file
     * took a lock for each one, and a document of a million rows half a minute.
     */
    private static final class Out {
        private final Appendable out;
        private final StringBuilder text = new StringBuilder(1 << 16);

        Out(Appendable out) {
            this.out = out;
        }

        /** Hands on what is gathered, once there is a good piece of it: asked after each element and member. */
        void flushIfFull() throws IOException {
            if (text.length() >= 1 << 15) {
                flush();
            }
        }

        void flush() throws IOException {
            out.append(text);
            text.setLength(0);
        }
    }

    private static void write(Out out, Object value, int depth) throws IOException {
        switch (value) {
            case null -> out.text.append("null");
            case Boolean bool -> out.text.append(bool.booleanValue());
            case String text -> quote(out.text, text);
            case BigDecimal number -> out.text.append(number(number));
            case Integer number -> out.text.append(number.intValue());
            case Long number -> out.text.append(number.longValue());
            case Double number -> out.text.append(number(number));
            case Map<?, ?> object -> writeObject(out, object, deeper(depth));
            // A list or a set; not anything that can be walked (a file's path is its own elements, without end).
            case java.util.Collection<?> array -> writeArray(out, array, deeper(depth));
            default -> throw new IllegalArgumentException("Not a value of a report: " + value.getClass().getName());
        }
    }

    /** The depth of what {@code depth} holds; refused past what this class reads back (a list that holds itself). */
    private static int deeper(int depth) {
        if (depth >= MAX_DEPTH) {
            throw new IllegalArgumentException("Nested deeper than " + MAX_DEPTH + ": not a report's");
        }
        return depth + 1;
    }

    private static String number(double number) {
        if (Double.isNaN(number) || Double.isInfinite(number)) {
            throw new IllegalArgumentException("Not a number JSON can hold: " + number);
        }
        return number(BigDecimal.valueOf(number));
    }

    /** A number in full, as a report writes one; with an exponent when in full it would be absurdly long. */
    private static String number(BigDecimal number) {
        String text = Math.abs((long) number.scale()) + number.precision() > 100 ? number.toString()
                : number.toPlainString();
        if (text.length() > MAX_NUMBER) {
            throw new IllegalArgumentException("A number of " + text.length() + " characters: not a report's");
        }
        return text;
    }

    private static void writeObject(Out out, Map<?, ?> object, int depth) throws IOException {
        if (object.isEmpty()) {
            out.text.append("{}");
            return;
        }
        out.text.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> member : object.entrySet()) {
            if (!(member.getKey() instanceof String name)) {
                throw new IllegalArgumentException("A member's name must be text, not " + member.getKey());
            }
            out.text.append(first ? "\n" : ",\n").append("  ".repeat(depth));
            quote(out.text, name);
            out.text.append(": ");
            write(out, member.getValue(), depth);
            out.flushIfFull();
            first = false;
        }
        out.text.append('\n').append("  ".repeat(depth - 1)).append('}');
    }

    /** Lists of at most this many plain values are written on one line. */
    private static final int ON_ONE_LINE = 32;

    private static void writeArray(Out out, java.util.Collection<?> array, int depth) throws IOException {
        // On one line when short and plain (a sample's files, a call's sizes); element by element otherwise. Each
        // element is asked for once, in either case: a list of rows may make each as it is asked for.
        java.util.Collection<?> elements = array.size() <= ON_ONE_LINE ? new ArrayList<>(array) : array;
        boolean plain = elements != array && elements.stream().noneMatch(element -> element instanceof Map
                || element instanceof java.util.Collection);
        boolean first = true;
        for (Object element : elements) {
            if (first) {
                out.text.append('[');
            }
            if (plain) {
                out.text.append(first ? "" : ", ");
            } else {
                out.text.append(first ? "\n" : ",\n").append("  ".repeat(depth));
            }
            write(out, element, depth);
            out.flushIfFull();
            first = false;
        }
        if (first) {
            out.text.append("[]");
            return;
        }
        if (!plain) {
            out.text.append('\n').append("  ".repeat(depth - 1));
        }
        out.text.append(']');
    }

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static void quote(StringBuilder out, String text) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    // Control characters, the two line separators a script of JavaScript does not take in a
                    // string, and half of a pair with its other half missing, which is no text a file can hold.
                    boolean alone = Character.isSurrogate(c) && !(Character.isHighSurrogate(c) && i + 1 < text.length()
                            && Character.isLowSurrogate(text.charAt(i + 1)))
                            && !(Character.isLowSurrogate(c) && i > 0 && Character.isHighSurrogate(text.charAt(i - 1)));
                    if (c < 0x20 || c == 0x7f || c == 0x2028 || c == 0x2029 || alone) {
                        out.append("\\u").append(HEX[c >> 12 & 15]).append(HEX[c >> 8 & 15]).append(HEX[c >> 4 & 15])
                                .append(HEX[c & 15]);
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    /**
     * The value {@code text} holds.
     *
     * @throws IllegalArgumentException when it is not JSON, saying where
     */
    public static Object parse(String text) {
        if (text == null) {
            throw new IllegalArgumentException("Not JSON: no text");
        }
        // A byte order mark, which Windows tools put before what they save: skipped, as a reader may.
        Reader reader = new Reader(text.startsWith("\uFEFF") ? text.substring(1) : text);
        Object value = reader.value();
        reader.blanks();
        if (reader.at < reader.text.length()) {
            throw reader.wrong("text after the value");
        }
        return value;
    }

    /** {@link #parse} of a file's object. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        if (parse(text) instanceof Map<?, ?> object) {
            return (Map<String, Object>) object;
        }
        throw new IllegalArgumentException("Not a JSON object");
    }

    private static final java.util.regex.Pattern NUMBER = java.util.regex.Pattern.compile(
            "-?(0|[1-9]\\d*)(\\.\\d+)?([eE][+-]?\\d+)?");
    /** The longest number read or written, in characters. */
    static final int MAX_NUMBER = 400;
    /** How deep lists and objects may be nested, read or written. */
    static final int MAX_DEPTH = 64;

    private static final class Reader {
        private final String text;
        private int at;
        /** How deep the value being read is nested: a file of brackets alone must not exhaust the stack. */
        private int depth;

        Reader(String text) {
            this.text = text;
        }

        IllegalArgumentException wrong(String what) {
            return new IllegalArgumentException("Not JSON: " + what + " at character " + (at + 1));
        }

        void blanks() {
            while (at < text.length() && " \t\r\n".indexOf(text.charAt(at)) >= 0) {
                at++;
            }
        }

        Object value() {
            blanks();
            if (at >= text.length()) {
                throw wrong("a value is missing");
            }
            char c = text.charAt(at);
            if (c == '{' || c == '[') {
                if (++depth > MAX_DEPTH) {
                    throw wrong("nested too deep");
                }
                Object nested = c == '{' ? object() : array();
                depth--;
                return nested;
            }
            if (c == '"') {
                return string();
            }
            if (text.startsWith("true", at)) {
                at += 4;
                return Boolean.TRUE;
            }
            if (text.startsWith("false", at)) {
                at += 5;
                return Boolean.FALSE;
            }
            if (text.startsWith("null", at)) {
                at += 4;
                return null;
            }
            return number();
        }

        private Map<String, Object> object() {
            Map<String, Object> object = new LinkedHashMap<>();
            at++;
            blanks();
            if (at < text.length() && text.charAt(at) == '}') {
                at++;
                return object;
            }
            while (true) {
                blanks();
                if (at >= text.length() || text.charAt(at) != '"') {
                    throw wrong("a member's name is missing");
                }
                String name = string();
                blanks();
                if (at >= text.length() || text.charAt(at) != ':') {
                    throw wrong("a colon is missing");
                }
                at++;
                object.put(name, value());
                blanks();
                if (at < text.length() && text.charAt(at) == ',') {
                    at++;
                } else if (at < text.length() && text.charAt(at) == '}') {
                    at++;
                    return object;
                } else {
                    throw wrong("an object is not closed");
                }
            }
        }

        private List<Object> array() {
            List<Object> array = new ArrayList<>();
            at++;
            blanks();
            if (at < text.length() && text.charAt(at) == ']') {
                at++;
                return array;
            }
            while (true) {
                array.add(value());
                blanks();
                if (at < text.length() && text.charAt(at) == ',') {
                    at++;
                } else if (at < text.length() && text.charAt(at) == ']') {
                    at++;
                    return array;
                } else {
                    throw wrong("an array is not closed");
                }
            }
        }

        private String string() {
            StringBuilder value = new StringBuilder();
            at++;
            while (true) {
                if (at >= text.length()) {
                    throw wrong("a string is not closed");
                }
                char c = text.charAt(at++);
                if (c == '"') {
                    return value.toString();
                }
                if (c != '\\') {
                    if (c < 0x20) {
                        at--;
                        throw wrong("a control character in a string, which JSON writes as an escape");
                    }
                    value.append(c);
                    continue;
                }
                if (at >= text.length()) {
                    throw wrong("a string is not closed");
                }
                char escaped = text.charAt(at++);
                switch (escaped) {
                    case '"', '\\', '/' -> value.append(escaped);
                    case 'n' -> value.append('\n');
                    case 'r' -> value.append('\r');
                    case 't' -> value.append('\t');
                    case 'b' -> value.append('\b');
                    case 'f' -> value.append('\f');
                    case 'u' -> {
                        if (at + 4 > text.length()) {
                            throw wrong("an escape is cut short");
                        }
                        String hex = text.substring(at, at + 4);
                        if (!hex.matches("[0-9a-fA-F]{4}")) {
                            throw wrong("an escape is not four hexadecimal digits");
                        }
                        value.append((char) Integer.parseInt(hex, 16));
                        at += 4;
                    }
                    default -> {
                        at--;
                        throw wrong("an escape that JSON does not have");
                    }
                }
            }
        }

        private Object number() {
            int start = at;
            while (at < text.length() && "+-0123456789.eE".indexOf(text.charAt(at)) >= 0) {
                at++;
            }
            if (at - start > MAX_NUMBER) {
                // A number of a million digits took minutes to read; none a report holds is long.
                at = start;
                throw wrong("a number of more than " + MAX_NUMBER + " characters");
            }
            String digits = text.substring(start, at);
            // JSON's own numbers: no sign but a minus, no zero before a digit, a digit on each side of the point.
            if (!NUMBER.matcher(digits).matches()) {
                at = start;
                throw wrong("a value that is none of JSON's");
            }
            try {
                if (digits.matches("-?\\d{1,19}")) {
                    try {
                        return Long.parseLong(digits);
                    } catch (NumberFormatException tooLarge) {
                        return new BigDecimal(digits);
                    }
                }
                return new BigDecimal(digits);
            } catch (NumberFormatException e) {
                at = start;
                throw wrong("a number out of range");
            }
        }
    }
}
