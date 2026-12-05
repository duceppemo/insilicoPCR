package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.HeaderLabels;
import ca.canada.inspection.util.Iupac;
import ca.canada.inspection.util.SequenceFileUtils;
import ca.canada.inspection.pcr.AnnealTemps;
import ca.canada.inspection.pcr.StrictThreePrime;
import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.MixGroups;
import ca.canada.inspection.pcr.PrimerId;
import ca.canada.inspection.pcr.PrimerPanel;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/** Loads and validates the primer FASTA file, and stages the primers for BBTools. */
public final class PrimerService {
    private static final Pattern VALID_PRIMER_SEQUENCE = Pattern.compile("^[ATCGRYSWKMBDHVN]+$");

    /**
     * A primer FASTA file as written by the user.
     *
     * @param sequences     primer sequences by primer ID (the header up to the first blank), in file order
     * @param expectedSizes product sizes the headers declare ({@code size=}, {@code other=})
     * @param mixGroups     the assays the headers say share a reaction ({@code mix=})
     * @param annealTemps   the assays' annealing temperatures the headers declare ({@code ta=})
     * @param strictThreePrime the assays whose headers declare {@code 3p=strict}
     * @param warnings      what the run says of the file without refusing it: a {@code key=value} word in a header
     *                      that the program does not read
     */
    public record PrimerFile(Map<String, String> sequences, ExpectedSizes expectedSizes, MixGroups mixGroups,
                             AnnealTemps annealTemps, java.util.Set<String> strictThreePrime, List<String> warnings) {
    }

    /** The {@code key=value} words of a primer header the program reads: the rest is free text. */

    private PrimerService() {
    }

    /**
     * Reads the run's primer file, and writes the primers as the read bait takes them: each sequence a degenerate
     * primer stands for ({@link PrimerPanel#expanded}).
     *
     * @return the validated primers, a degenerate one as it is written, with the sizes the file declares
     */
    public static PrimerPanel loadAndPrepare(PipelineConfig config, PipelineDirectories directories,
                                             java.util.function.Consumer<String> warning) {
        PrimerPanel panel = load(config, warning);
        writeDatabase(directories, panel);
        return panel;
    }

    /**
     * The validated primers of the run's primer file, with nothing written: a run reads them, and its input,
     * before it writes in its output folder ({@link #writeDatabase}).
     */
    public static PrimerPanel load(PipelineConfig config, java.util.function.Consumer<String> warning) {
        // What the file holds as the run reads it, for the run's manifest: taken now, not at the run's end.
        ca.canada.inspection.util.FileStamp stamp = ca.canada.inspection.util.FileStamp.withChecksum(config.primers());
        PrimerFile file = read(config.primers());
        file.warnings().forEach(warning);
        return PrimerPanel.of(prepare(file.sequences()), file.expectedSizes(), file.mixGroups(), file.annealTemps(),
                file.strictThreePrime()).readFrom(stamp);
    }

    /** Writes {@code panel} as the read bait takes it, among the run's working files. */
    public static void writeDatabase(PipelineDirectories directories, PrimerPanel panel) {
        writePrimerDatabase(directories.primerDatabase(), panel.expanded());
    }

    /**
     * {@code config} with the Tm rule judging the sites of each assay whose primers declare {@code ta=} at that
     * temperature (the others stay at {@code --anneal-temp}), and with the assays that declare {@code 3p=strict}
     * (since 3.1).
     */
    static PipelineConfig withAnnealTemps(PipelineConfig config, PrimerPanel primers) {
        AnnealTemps temps = primers.annealTemps();
        var options = config.ampliconOptions();
        if (!primers.strictThreePrime().isEmpty()) {
            options = options.withStrictThreePrime(primers.strictThreePrime());
            config = config.withAmpliconOptions(options);
        }
        if (temps.isEmpty()) {
            return config;
        }
        try {
            return config.withAmpliconOptions(options.withTmGate(options.tmGate().withAssayTemps(temps)));
        } catch (IllegalArgumentException e) {
            // A ta= at or below --tm-margin: its sites would need a Tm of 0 °C or less.
            throw new PipelineException(e.getMessage() + " (primer file " + config.primers() + ")");
        }
    }

    /**
     * The primers of a file as a run takes them: their IDs and sequences validated, the sequences in upper case. A
     * degenerate primer stays one oligo, as it is written.
     */
    static Map<String, String> prepare(Map<String, String> rawPrimers) {
        Map<String, String> prepared = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : rawPrimers.entrySet()) {
            String id = entry.getKey();
            validatePrimerId(id);
            String sequence = normalizePrimerSequence(id, entry.getValue());
            if (Iupac.sequences(sequence) > MAX_VARIANTS) {
                throw new PipelineException("Primer " + id + " is too degenerate: it stands for more than "
                        + MAX_VARIANTS + " sequences (inosine written as N counts as four bases)");
            }
            prepared.put(id, sequence);
        }
        return prepared;
    }

    /**
     * Reads a primer FASTA file. The primer ID is the header up to the first blank, as
     * BLAST names the sequence; what follows is a description, read for product size
     * declarations and otherwise ignored. Every primer ID must follow the naming
     * convention, and every assay must have a forward and a reverse primer: an assay
     * without one could never give a product, and would look negative in every sample.
     */
    public static PrimerFile read(Path file) {
        Objects.requireNonNull(file, "file");
        Map<String, String> fasta = new LinkedHashMap<>();
        Map<String, String> descriptions = new LinkedHashMap<>();

        // Gzipped or not, as the window's file chooser offers both.
        try (BufferedReader reader = SequenceFileUtils.openMaybeGzip(file)) {
            String currentId = null;
            StringBuilder sequence = new StringBuilder();
            String line;

            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.startsWith(">")) {
                    putFastaEntry(fasta, currentId, sequence, file);
                    currentId = SequenceFileUtils.fastaId(line);
                    if (currentId.isEmpty()) {
                        // Said as "naming convention:  (the role letter ...", a blank where the ID goes.
                        throw new PipelineException("The primer file " + file + " has a header with no ID (a line"
                                + " \"" + line + "\"): give each primer an ID after the >, such as stxA-F");
                    }
                    // The ID first: ">tox A-F" twice was "tox appears twice", with IDs to use (tox_1) refused too.
                    validatePrimerId(currentId);
                    if (descriptions.containsKey(currentId)) {
                        // Silently keeping one of the two would miss the other's products.
                        throw new PipelineException("Primer ID " + currentId + " appears twice in the primer file "
                                + file + "; give each primer its own ID (" + currentId + "_1, " + currentId + "_2)");
                    }
                    descriptions.put(currentId, SequenceFileUtils.fastaDescription(line));
                    sequence.setLength(0);
                } else {
                    sequence.append(line);
                }
            }
            putFastaEntry(fasta, currentId, sequence, file);
        } catch (IOException e) {
            throw new PipelineException("Could not parse primer FASTA file: " + file, e);
        }
        if (fasta.isEmpty()) {
            throw new PipelineException("The primer file " + file + " has no primer: it must be FASTA, each primer"
                    + " a line starting with > and its ID, then its sequence");
        }
        descriptions.keySet().retainAll(fasta.keySet());
        fasta.keySet().forEach(PrimerService::validatePrimerId);
        checkAssaysComplete(fasta.keySet(), file);
        for (String assay : PrimerId.byAssay(fasta.keySet()).keySet()) {
            if (assay.contains("+")) {
                // Only in a mix= reaction before 1.0: alone, a+b still read as a product of two assays.
                throw new PipelineException("Assay " + assay + " has '+' in its ID, which the report uses to join the"
                        + " names of two assays (the product of assays sharing a reaction, mix=): rename it (primer"
                        + " file " + file + ")");
            }
        }
        try {
            MixGroups mixGroups = MixGroups.fromHeaders(descriptions);
            mixGroups.checkNames(PrimerId.byAssay(fasta.keySet()).keySet());
            return new PrimerFile(fasta, ExpectedSizes.fromHeaders(descriptions), mixGroups,
                    AnnealTemps.fromHeaders(descriptions, mixGroups), StrictThreePrime.fromHeaders(descriptions),
                    unknownKeys(descriptions));
        } catch (IllegalArgumentException e) {
            // The message says it all; without the cause, which reads as a bug (RunFailure).
            throw new PipelineException(e.getMessage() + " (primer file " + file + ")");
        }
    }

    private static void putFastaEntry(Map<String, String> fasta, String id, StringBuilder sequence, Path file) {
        if (id == null) {
            if (!sequence.isEmpty()) {
                // Without a header, these bases have no ID: they would not be searched.
                throw new PipelineException("The primer file " + file + " has a sequence before its first"
                        + " header line (a line starting with > and the primer ID)");
            }
            return;
        }
        if (sequence.isEmpty()) {
            // Left out, a probe without a sequence would turn its qPCR assay into a plain PCR
            // assay, reported on its primers alone.
            throw new PipelineException("Primer " + id + " has no sequence in the primer file " + file);
        }
        fasta.put(id, sequence.toString());
    }

    /**
     * Fails fast on primer IDs that the report writer cannot assign to an assay.
     * Without this, a bad ID would only surface after the whole BLAST stage, or
     * worse, silently never be reported.
     */
    private static void validatePrimerId(String id) {
        if (PrimerId.parse(id) == null) {
            throw new PipelineException("Primer ID must follow the <assay>-F / <assay>-R / <assay>-P naming convention: " + id
                    + " (the role letter ends the ID, or comes before an underscore: toxA-F, toxA-F_2, toxA-P)");
        }
        // The rule of 2.x, kept: makeblastdb wrote any other character as '#', and the assay was negative
        // everywhere, without a word. An ID is also a file-name part and a column of every report.
        String outside = id.codePoints().filter(c -> c < 0x21 || c > 0x7E).collect(StringBuilder::new,
                StringBuilder::appendCodePoint, StringBuilder::append).toString();
        if (!outside.isEmpty()) {
            throw new PipelineException("Primer ID " + id + " has a character an ID cannot hold (" + outside
                    + "): rename the primer with letters A-Z, digits and punctuation only, such as "
                    + asciiSuggestion(id));
        }
    }

    /** {@code id} with its accented letters unaccented and any other character outside ASCII as {@code _}. */
    static String asciiSuggestion(String id) {
        String unaccented = java.text.Normalizer.normalize(id, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return unaccented.replaceAll("[^\\x21-\\x7E]", "_");
    }

    /**
     * The warnings for {@code key=value} words of the headers whose key the program does not read ({@link
     * HeaderLabels#KEYS}): left as free text, they would start to change what the file does if a later release read
     * them; and a key mistyped ({@code sise=420}) was ignored without a word.
     */
    static List<String> unknownKeys(Map<String, String> descriptions) {
        List<String> warnings = new ArrayList<>();
        descriptions.forEach((primerId, description) -> {
            String[] words = HeaderLabels.words(description);
            for (int i = 0; i + 1 < words.length; i++) {
                // ta = 60: read as three words of free text, the temperature silently not set.
                if (HeaderLabels.KEYS.contains(words[i].toLowerCase(java.util.Locale.ROOT)) && words[i + 1].startsWith("=")) {
                    warnings.add("Warning: the header of primer " + primerId + " holds \"" + words[i] + " "
                            + words[i + 1] + "\", which insilicoPCR does not read: it is ignored. Write it without"
                            + " spaces, such as " + words[i] + "=" + (words[i + 1].length() > 1
                            ? words[i + 1].substring(1) : i + 2 < words.length ? words[i + 2] : "") + ".");
                }
            }
            for (String word : words) {
                java.util.regex.Matcher key = UNKNOWN_KEY.matcher(word);
                if (key.matches() && !HeaderLabels.KEYS.contains(key.group(1).toLowerCase(java.util.Locale.ROOT))) {
                    warnings.add("Warning: the header of primer " + primerId + " holds " + word + ", which insilicoPCR"
                            + " does not read (it reads " + HeaderLabels.listed() + "): it is ignored. Write it otherwise"
                            + " (such as \"" + key.group(1) + " " + word.substring(key.group(1).length() + 1) + "\")"
                            + " if it is a note.");
                }
            }
        });
        return warnings;
    }

    // A key may start with a digit (since 3.1, 3p=): a mistyped 3prime=strict was taken for free text, and the assay
    // flagged without a word.
    private static final java.util.regex.Pattern UNKNOWN_KEY = java.util.regex.Pattern.compile("([A-Za-z0-9][A-Za-z0-9_]*)=.*");

    /** Fails on an assay that lacks a forward or a reverse primer, naming the primers it lacks. */
    private static void checkAssaysComplete(Iterable<String> ids, Path file) {
        List<String> missing = new ArrayList<>();
        PrimerId.byAssay(ids).forEach((assay, primers) -> {
            if (primers.forward().isEmpty()) {
                missing.add(assay + "-F");
            }
            if (primers.reverse().isEmpty()) {
                missing.add(assay + "-R");
            }
        });
        if (!missing.isEmpty()) {
            throw new PipelineException("Every assay needs a forward (-F) and a reverse (-R) primer, but "
                    + String.join(", ", missing) + (missing.size() == 1 ? " is" : " are") + " missing from the"
                    + " primer file " + file);
        }
    }

    private static String normalizePrimerSequence(String id, String sequence) {
        if (sequence == null || sequence.isBlank()) {
            throw new PipelineException("Primer sequence is empty for: " + id);
        }
        String normalized = sequence.trim().toUpperCase();
        if (!VALID_PRIMER_SEQUENCE.matcher(normalized).matches()) {
            String other = normalized.codePoints().filter(c -> !VALID_PRIMER_SEQUENCE.matcher(Character.toString(c)).matches())
                    .distinct().collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                    .toString();
            throw new PipelineException("Primer sequence of " + id + " holds characters that are not bases (" + other
                    + "): " + sequence);
        }
        if (normalized.length() < MIN_OLIGO_LENGTH) {
            throw new PipelineException("Primer " + id + " is " + normalized.length() + (normalized.length() == 1
                    ? " base" : " bases") + " long: an oligo must be at least " + MIN_OLIGO_LENGTH
                    + " bases long to be searched for");
        }
        if (normalized.length() > MAX_OLIGO_LENGTH) {
            throw new PipelineException("Primer " + id + " is " + normalized.length() + " bases long: an oligo of"
                    + " more than " + MAX_OLIGO_LENGTH + " bases is refused, because its melting temperature"
                    + " cannot be worked out reliably (the calculation, Primer3's, holds for duplexes of up to"
                    + " about 110 base pairs)");
        }
        return normalized;
    }

    /**
     * The longest oligo taken (since 3.0). Primer3's calculation of a duplex's Tm, which a site's Tm is, resets a
     * duplex whose entropy passes a cut-off, about 113 stacked pairs: past that length the Tm stops growing, and a
     * site with mismatches can come out above the perfect one. An oligo that long is refused, not given a Tm that
     * is wrong.
     */
    static final int MAX_OLIGO_LENGTH = 100;

    /** The shortest oligo searched: blastn-short's word size; a shorter one never has a hit. */
    static final int MIN_OLIGO_LENGTH = 7;

    /**
     * Most sequences one degenerate oligo may stand for: 4^8, eight N. The read bait takes each of them, and an
     * oligo's Tm on a perfect match is worked out for each.
     */
    static final long MAX_VARIANTS = 65_536;

    private static void writePrimerDatabase(Path output, Map<String, String> primers) {
        try {
            Files.createDirectories(output.getParent());
            try (BufferedWriter writer = Files.newBufferedWriter(output, StandardCharsets.UTF_8)) {
                for (Map.Entry<String, String> entry : primers.entrySet()) {
                    writer.write(">" + entry.getKey());
                    writer.write('\n');
                    writer.write(entry.getValue());
                    writer.write('\n');
                }
            }
        } catch (IOException e) {
            throw new PipelineException("Could not write cleaned primer file: " + output, e);
        }
    }
}
