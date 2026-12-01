package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.report.RunDetails;
import ca.canada.inspection.report.RunFiles;
import ca.canada.inspection.util.FileStamp;
import ca.canada.inspection.util.InputCheck;
import ca.canada.inspection.util.Json;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes {@code run.json} (since 3.0), the manifest of a finished run: which version made it, with which
 * settings and tools, on which files, and the files it wrote. The primer file, which decides every result, is
 * given with the SHA-256 of what the run read of it; an input file by its path, size and time of last change,
 * which cost nothing to read (a set of reads is tens of gigabytes); a file the run wrote with its size and
 * SHA-256, so that a copy of the folder can be checked.
 *
 * <p>The manifest describes; nothing is decided from it. A file named in it that is gone, or cannot be read, is
 * given without what could not be known, and the run goes on: its results do not depend on this file.</p>
 */
final class Manifest {
    /** The layout of the manifest: its name and its number. */
    static final String SCHEMA = "insilicoPCR/run/1";

    private Manifest() {
    }

    /**
     * Writes the manifest of the run of {@code context} in its output folder, and returns the file.
     *
     * @param details the run's version and settings, as its reports give them
     * @param date    when the run finished, UTC to the second: the date {@code results.json} gives
     * @param written the files the run wrote, in the order it wrote them; its tables of sites are added
     */
    static Path write(PipelineContext context, RunDetails details, String date, List<Path> written) {
        Path output = context.directories().output();
        Path file = output.resolve(RunFiles.MANIFEST);
        Path part = ca.canada.inspection.util.OutputFiles.partOf(file);
        boolean done = false;
        try {
            try (Writer out = Files.newBufferedWriter(part, StandardCharsets.UTF_8)) {
                Json.write(out, document(context, details, date, written));
            }
            ca.canada.inspection.util.OutputFiles.moveOver(part, file);
            done = true;
        } catch (IOException e) {
            throw new PipelineException("Could not write the run's manifest: " + file, e);
        } finally {
            if (!done) {
                ca.canada.inspection.util.OutputFiles.deleteQuietly(part);
            }
        }
        return file;
    }

    static Map<String, Object> document(PipelineContext context, RunDetails details, String date,
                                        List<Path> written) {
        PipelineConfig config = context.config();
        Path output = context.directories().output();
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema", SCHEMA);
        document.put("version", details.version());
        document.put("date", date);
        // As given on the command line; a run of the application has none.
        document.put("command", config.command().isEmpty() ? null : config.command());
        Map<String, Object> settings = new LinkedHashMap<>();
        details.settings().forEach(setting -> settings.put(setting.label(), setting.value()));
        document.put("settings", settings);
        document.put("tools", context.dependencies().versions());

        // The primer file as the run read it, not as it is now: edited or moved during a long run, it gave the
        // checksum of another file, or failed the run at its last step.
        FileStamp read = context.primers().source();
        document.put("primers", entry(read != null ? read : FileStamp.withChecksum(config.primers()), true));
        // A list, of one path or more (several inputs, since 3.0), in the order given.
        document.put("inputs", config.inputs().stream().map(Path::toString).toList());

        List<Map<String, Object>> samples = new ArrayList<>();
        for (Sample sample : context.samples().values()) {
            samples.add(sample(sample.getName(), ca.canada.inspection.report.SamplesReport.ANALYSED,
                    sample.files()));
        }
        Map<String, Set<String>> leftOut = new LinkedHashMap<>();
        for (InputCheck.Issue issue : context.inputIssues()) {
            if (!context.samples().containsKey(issue.sample())) {
                leftOut.computeIfAbsent(issue.sample(), name -> new LinkedHashSet<>()).addAll(issue.sampleFiles());
            }
        }
        // The folders the inputs are read from: a file left out is named by its name, in the one that holds it
        // (by its path, when the files of its sample are in two of them).
        List<Path> folders = config.inputs().stream().map(input -> Files.isDirectory(input) ? input : input.getParent())
                .filter(java.util.Objects::nonNull).distinct().toList();
        leftOut.forEach((name, files) -> samples.add(sample(name,
                ca.canada.inspection.report.SamplesReport.NOT_ANALYSED,
                files.stream().map(file -> inFolder(folders, file)).toList())));
        document.put("samples", samples);

        List<Path> outputs = new ArrayList<>(written);
        for (Sample sample : context.samples().values()) {
            Path table = context.directories().sample(sample.getName()).sitesTable();
            if (Files.isRegularFile(table)) {
                outputs.add(table);
            }
        }
        List<Map<String, Object>> files = new ArrayList<>();
        for (Path wrote : outputs) {
            FileStamp stamp = FileStamp.withChecksum(wrote);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("path", relative(output, wrote));
            entry.put("size", stamp.size());
            entry.put("sha256", stamp.sha256());
            files.add(entry);
        }
        // Written after this file, and added to as the run ends (its messages): named, with nothing to check.
        Map<String, Object> log = new LinkedHashMap<>();
        log.put("path", RunFiles.LOG);
        log.put("size", null);
        log.put("sha256", null);
        files.add(log);
        document.put("outputs", files);
        return document;
    }

    /** The file {@code name} of the input: its path as given, or in the first of {@code folders} that holds it. */
    static Path inFolder(List<Path> folders, String name) {
        Path file = Path.of(name);
        if (file.isAbsolute() || folders.isEmpty()) {
            return file;
        }
        return folders.stream().map(folder -> folder.resolve(file))
                .filter(path -> Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)).findFirst()
                .orElse(folders.getFirst().resolve(file));
    }

    private static Map<String, Object> sample(String name, String status, List<Path> files) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("name", name);
        entry.put("status", status);
        entry.put("files", files.stream().map(file -> entry(FileStamp.of(file), false)).toList());
        return entry;
    }

    /** A file as the manifest gives one: its path, size and time of last change, and its checksum when asked. */
    private static Map<String, Object> entry(FileStamp stamp, boolean checksum) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("path", stamp.path().toString());
        entry.put("size", stamp.size());
        entry.put("modified", stamp.modified());
        if (checksum) {
            entry.put("sha256", stamp.sha256());
        }
        return entry;
    }

    /** {@code file} as the manifest names a file of the run: from the output folder, with forward slashes. */
    static String relative(Path output, Path file) {
        Path from = output.toAbsolutePath().normalize();
        Path absolute = file.toAbsolutePath().normalize();
        if (!absolute.startsWith(from)) {
            return absolute.toString();
        }
        // Its names joined with a slash, on every system: not the system's separator replaced in the text, which
        // on Linux is a character a sample's name may hold (a\b.fasta gave a table that is in no folder a).
        List<String> names = new ArrayList<>();
        from.relativize(absolute).forEach(name -> names.add(name.toString()));
        return String.join("/", names);
    }
}
