package ca.canada.inspection.pipeline;

import ca.canada.inspection.report.RunFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The output folder of a run, and where the run writes in it (since 3.0, one run, one folder): its reports under
 * fixed names ({@link RunFiles}), {@code sites/<sample>.tsv}, and its working files under {@code work/}, removed
 * when the run ends unless they are kept.
 *
 * @param output the run's folder
 * @param sites  the samples' tables of accepted sites
 * @param work   the working files: the primer database, and a folder per FASTQ sample
 */
public record PipelineDirectories(Path output, Path sites, Path work) {
    /** The file that says a {@code work} folder is a run's: a folder of that name that is someone else's is left alone. */
    static final String WORK_MARK = ".insilicoPCR-work";
    /** What a run of 2.x or earlier left in its output folder. */
    private static final List<String> BEFORE_3 = List.of("consolidated_report", "detailed_report", "QAlog.txt",
            "primer_tmp.fasta");

    /** The places of a run in {@code output}; nothing is made. */
    public static PipelineDirectories of(Path output) {
        return new PipelineDirectories(output, output.resolve(RunFiles.SITES), output.resolve(RunFiles.WORK));
    }

    /** The run's folder, made if it is not there, without a link where a run writes ({@link #refuseLinks}). */
    public static PipelineDirectories create(Path output) {
        refuseLinks(output);
        PipelineDirectories directories = of(output);
        createDirectory(output);
        return directories;
    }

    /** How deep a run writes in its folders: {@code work/<sample>/<file>}. */
    private static final int DEPTH = 2;

    /**
     * Whether a run writes {@code name}, an entry of its output folder: its reports, its log, the lock, and the
     * folders of its sites and of its working files.
     */
    static boolean written(String name) {
        // Whatever the case, on every system: a share mounted on Linux may ignore case as Windows and macOS do, and a
        // link named Sites there is the folder a run writes in (an exact match on Linux would let it
        // through); a link named LOG.TXT refused where a run never writes that name is the lesser harm.
        return written(name, true);
    }

    /** As {@link #written(String)}, matching the names whatever their case ({@code ignoringCase}) or exactly. */
    static boolean written(String name, boolean ignoringCase) {
        String n = ignoringCase ? name.toLowerCase(java.util.Locale.ROOT) : name;
        String lock = ignoringCase ? OutputLock.FILE_NAME.toLowerCase(java.util.Locale.ROOT) : OutputLock.FILE_NAME;
        // The names are lower case already; a file written beside its name first (.part) is the run's too.
        String whole = n.endsWith(ca.canada.inspection.util.OutputFiles.PART)
                ? n.substring(0, n.length() - ca.canada.inspection.util.OutputFiles.PART.length()) : n;
        return RESULTS.contains(whole) || isGel(whole) || whole.equals(RunFiles.LOG) || n.equals(lock)
                || n.equals(RunFiles.SITES) || n.equals(RunFiles.WORK);
    }

    /** The reports of a run, which say a folder holds one. */
    private static final List<String> RESULTS = List.of(RunFiles.RESULTS, RunFiles.MANIFEST, RunFiles.REPORT,
            RunFiles.SAMPLES, RunFiles.NO_PRODUCT, RunFiles.FASTQ_DIAGNOSTICS, RunFiles.HTML);

    /**
     * Whether {@code name} is a gel picture of a run: {@code gel.png}, or {@code gel_page_001.png} and on; as a
     * drawing too ({@code .svg}, {@code .pdf}), which the gel viewer saves beside the report under these names.
     */
    private static boolean isGel(String name) {
        return name.matches("gel(_page_\\d+)?\\.(png|svg|pdf)");
    }

    /**
     * Whether {@code entry} leads elsewhere: a symbolic link, or on Windows a junction (a link to a folder that
     * {@link Files#isSymbolicLink} does not see; Java reads it as "other"). A pipe or a device where a run writes is
     * no place for its files either.
     */
    static boolean leadsElsewhere(Path entry) {
        try {
            return leadsElsewhere(Files.readAttributes(entry, java.nio.file.attribute.BasicFileAttributes.class,
                    java.nio.file.LinkOption.NOFOLLOW_LINKS), Files.isDirectory(entry), AppPaths.isWindows());
        } catch (IOException e) {
            return false; // gone since it was listed
        }
    }

    /**
     * As {@link #leadsElsewhere(Path)}, from an entry's own attributes. On Windows, Java reads every reparse point
     * that is not a symbolic link as "other": a junction, which is a folder, but also a file of a deduplicated
     * volume or one a cloud service keeps, which a run may well overwrite (0.15.4 refused a reused folder holding
     * one); only one that leads to a folder is taken for a link there. Read without following it, a junction is not
     * a folder: {@code followedToAFolder} is whether it is one once followed.
     */
    static boolean leadsElsewhere(java.nio.file.attribute.BasicFileAttributes attributes, boolean followedToAFolder,
                                  boolean windows) {
        return attributes.isSymbolicLink() || attributes.isOther() && (!windows || followedToAFolder);
    }

    /**
     * Refuses an output folder holding a symbolic link where the run writes: in a folder reused from another
     * run (unpacked from an archive, or shared with others), a link named like an output (report.tsv,
     * log.txt.part, work/&lt;sample&gt;) made the run overwrite, or delete, the file it points to,
     * outside the folder. A run makes no link itself. Links elsewhere in the folder are no concern of the run's
     * (an input folder inside it with linked reads, a .venv): before 0.15.3 any link within three levels was
     * refused. The output folder may itself be a link. Junctions too (Windows): a run wrote through them.
     */
    static void refuseLinks(Path output) {
        if (!Files.isDirectory(output)) {
            return;
        }
        List<Path> links = new java.util.ArrayList<>();
        try (java.util.stream.Stream<Path> entries = Files.list(output.toRealPath())) {
            for (Path entry : entries.filter(entry -> written(entry.getFileName().toString())).sorted().toList()) {
                if (leadsElsewhere(entry)) {
                    links.add(entry);
                } else if (Files.isDirectory(entry)) {
                    try (java.util.stream.Stream<Path> inside = Files.walk(entry, DEPTH)) {
                        inside.filter(PipelineDirectories::leadsElsewhere).sorted().forEach(links::add);
                    }
                }
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            // Refused, not let through: a folder of work/ that could not be read (another user's, kept with other
            // rights) ended the check, and the run wrote through a link the check had not reached, or had found.
            Throwable cause = e instanceof java.io.UncheckedIOException unchecked ? unchecked.getCause() : e;
            throw new PipelineException("The output folder " + output + " cannot be checked for links where a run"
                    + " writes: " + cause + ". Make its folders readable, or choose another output folder.", e);
        }
        if (!links.isEmpty()) {
            throw new PipelineException("The output folder " + output + " holds symbolic links or junctions where a"
                    + " run writes (" + String.join(", ", links.stream().limit(5).map(Path::toString).toList())
                    + "): a run would write through them, into the files they point to. Remove them, or choose"
                    + " another output folder.");
        }
    }

    /**
     * The name a run writes that {@code entry}, at the top of the folder, stands for; {@code null} for an entry
     * that is none of a run's. A file written beside its name first ({@code report.tsv.part}, left by a run that
     * was killed) is the run's too. In another case ({@code Report.tsv}) it is the run's name where the file system
     * ignores case (Windows, macOS: the run would write over it), and someone's other file where it does not.
     */
    private String runName(Path entry) {
        String name = entry.getFileName().toString();
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        String part = ca.canada.inspection.util.OutputFiles.PART;
        String whole = lower.endsWith(part) ? lower.substring(0, lower.length() - part.length()) : lower;
        if (!(RESULTS.contains(whole) || isGel(whole) || whole.equals(RunFiles.LOG) || lower.equals(RunFiles.SITES)
                || lower.equals(RunFiles.WORK))) {
            return null;
        }
        if (name.equals(lower)) {
            return lower;
        }
        try {
            return Files.isSameFile(entry, output.resolve(lower)) ? lower : null;
        } catch (IOException e) {
            return null; // no file of that name in lower case: the system tells the two apart
        }
    }

    /** The entries at the top of the folder under names a run writes, by that name ({@link #runName}), in order. */
    private java.util.SortedMap<String, Path> named() {
        java.util.SortedMap<String, Path> named = new java.util.TreeMap<>();
        try (java.util.stream.Stream<Path> entries = Files.list(output)) {
            for (Path entry : entries.toList()) {
                String name = runName(entry);
                if (name != null) {
                    named.put(name, entry);
                }
            }
        } catch (IOException e) {
            throw new PipelineException("Unable to list the output folder " + output, e);
        }
        return named;
    }

    /** How the log of a run of this program starts ({@link QaLogWriter}, {@link RunLog}). */
    static final String LOG_START = "In Silico PCR version: ";

    /**
     * What {@code log} is: no log of this program's ({@code null}), the log of a run that finished
     * ({@code TRUE}: it holds the record, which names the report), or that of a run that did not ({@code FALSE}).
     */
    private static Boolean finishedRunLog(Path log) {
        if (!Files.isRegularFile(log, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        try (java.io.BufferedReader reader = Files.newBufferedReader(log, java.nio.charset.StandardCharsets.UTF_8)) {
            String line = reader.readLine();
            if (line == null || !line.startsWith(LOG_START)) {
                return null;
            }
            while ((line = reader.readLine()) != null && !line.equals(RunLog.MESSAGES)) {
                if (line.startsWith(QaLogWriter.REPORT_PREFIX)) {
                    return Boolean.TRUE;
                }
            }
            return Boolean.FALSE;
        } catch (IOException | java.io.UncheckedIOException e) {
            return null; // not text a run wrote
        }
    }

    /** Whether {@code work} is a run's own folder of working files: it holds the mark a run leaves there. */
    private boolean workIsARuns() {
        return Files.isDirectory(work, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                && Files.isRegularFile(work.resolve(WORK_MARK), java.nio.file.LinkOption.NOFOLLOW_LINKS);
    }

    /** The tables of sites in the folder {@code sites}, those written beside their name too; none without the folder. */
    private static List<Path> tables(Path sites) {
        if (!Files.isDirectory(sites, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            return List.of();
        }
        try (java.util.stream.Stream<Path> entries = Files.list(sites)) {
            return entries.filter(entry -> {
                String name = entry.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                return (name.endsWith(".tsv") || name.endsWith(".tsv" + ca.canada.inspection.util.OutputFiles.PART))
                        && Files.isRegularFile(entry, java.nio.file.LinkOption.NOFOLLOW_LINKS);
            }).sorted().toList();
        } catch (IOException e) {
            throw new PipelineException("Unable to list " + sites, e);
        }
    }

    /**
     * What the folder holds of an earlier run, by the names a run writes: its reports and gel pictures, its
     * tables of sites, its working files (kept, or left by a run that was killed), and the log of a run that
     * finished. The log of a run that did not finish holds nothing: the next run replaces it. A log that is not
     * this program's is someone's own, and counts.
     */
    List<String> earlierRun() {
        List<String> held = new java.util.ArrayList<>();
        named().forEach((name, entry) -> {
            boolean holds = switch (name) {
                case RunFiles.SITES -> !tables(entry).isEmpty() || !Files.isDirectory(entry,
                        java.nio.file.LinkOption.NOFOLLOW_LINKS);
                case RunFiles.LOG -> !Boolean.FALSE.equals(finishedRunLog(entry));
                default -> true;
            };
            if (holds) {
                held.add(name);
            }
        });
        return held;
    }

    /**
     * Whether a run of this program was made in the folder: its log is there, as a run that finished or failed
     * leaves it, or its folder of working files with its mark, as a run under way or killed does. Not the lock
     * file, which a run refused here leaves too.
     */
    boolean isARuns() {
        return finishedRunLog(log()) != null || workIsARuns();
    }

    /**
     * Checks that the folder can be a run's, and makes nothing in it: refuses one that holds another run's files,
     * unless {@code force}. With {@code force} that run's files stay until this run has read its primers and its
     * input ({@link #startWriting}), so that a mistake found there costs nothing.
     *
     * <p>The names a run writes are common ones ({@code samples.tsv}, {@code report.html}, {@code log.txt}): files
     * under them in a folder that is not a run's ({@link #isARuns}) are someone's own, and are never removed,
     * with {@code force} either.</p>
     *
     * @param inputs the run's inputs, none of which may be among the files a forced run removes
     * @return whether the folder holds an earlier run, which this one is to replace
     * @throws OutputFolderHoldsARun when the folder holds a run and {@code force} is not given; a run of 2.x or
     *                               earlier, a {@code work} folder that is not a run's, files named as a run's
     *                               where no run was made, or a name of a run's held by something else (a folder
     *                               where a file goes), whatever {@code force}
     */
    boolean claim(boolean force, Path input) {
        return claim(force, List.of(input));
    }

    /** As {@link #claim(boolean, Path)}, for the inputs of a run (several since 3.0). */
    boolean claim(boolean force, List<Path> inputs) {
        List<String> before3 = BEFORE_3.stream().filter(name -> Files.exists(output.resolve(name),
                java.nio.file.LinkOption.NOFOLLOW_LINKS)).toList();
        if (!before3.isEmpty()) {
            throw new OutputFolderHoldsARun("The output folder " + output + " holds a run of insilicoPCR 2.x or"
                    + " earlier (" + String.join(", ", before3) + "), which this version does not write beside or"
                    + " replace: choose another output folder, or remove that run's files (its log.txt too, if the"
                    + " application wrote one).");
        }
        java.util.SortedMap<String, Path> named = named();
        // A name of a run's held by something else: a run would fail on it at its end, the earlier run removed.
        for (Map.Entry<String, Path> entry : named.entrySet()) {
            boolean folder = entry.getKey().equals(RunFiles.SITES) || entry.getKey().equals(RunFiles.WORK);
            Path held = entry.getValue();
            boolean asWritten = folder ? Files.isDirectory(held, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                    : Files.isRegularFile(held, java.nio.file.LinkOption.NOFOLLOW_LINKS);
            if (!asWritten) {
                throw new OutputFolderHoldsARun("The output folder " + output + " holds " + held.getFileName()
                        + ", which is not the " + (folder ? "folder" : "file") + " a run writes under that name"
                        + " (a " + (folder ? "file" : "folder") + ", or a link): choose another output folder.");
            }
        }
        if (named.containsKey(RunFiles.WORK) && !workIsARuns()) {
            // Never removed, with --force either: a folder named work is common (a workflow manager's).
            throw new OutputFolderHoldsARun("The output folder " + output + " holds " + RunFiles.WORK + ", which is"
                    + " not a run's: a run keeps its working files under that name, and removes them. Choose"
                    + " another output folder.");
        }
        List<String> held = earlierRun();
        if (held.isEmpty()) {
            return false;
        }
        // The first dozen: every name of a run without many gel pictures.
        String names = String.join(", ", held.stream().limit(12).toList()) + (held.size() > 12 ? ", ..." : "");
        if (!isARuns()) {
            throw new OutputFolderHoldsARun("The output folder " + output + " holds files under names a run"
                    + " writes (" + names + "), and is not the folder of a run: it has no log.txt that a run"
                    + " wrote. A run would overwrite them, and --force does not remove them. Choose another output"
                    + " folder, an empty or a new one.");
        }
        if (!force) {
            throw new OutputFolderHoldsARun("The output folder " + output + " already holds a run (" + names
                    + "): each run has a folder of its own. Choose another output folder, or give --force to"
                    + " replace that run's files.");
        }
        for (Path input : inputs) {
            Path given = input.toAbsolutePath().normalize();
            for (Path removed : List.of(work, sites)) {
                if (given.startsWith(removed.toAbsolutePath().normalize())) {
                    throw new OutputFolderHoldsARun("The input " + input + " is among the files of the run that --force"
                            + " would remove from " + output + ": copy it elsewhere, or choose another output folder.");
                }
            }
        }
        return true;
    }

    /**
     * Removes the earlier run's files, by the names a run writes: its reports, its gel pictures, its log, the
     * tables of its sites, its working files. Nothing else in the folder is touched.
     *
     * <p>All of them or none: they are moved aside first, and moved back if one cannot be (open in Excel on
     * Windows, a folder that cannot be written), so that a removal that fails leaves the earlier run whole.
     * Removed one by one, a failure half way left a folder with neither run, and nothing to say why.</p>
     *
     * @return the names removed
     * @throws PipelineException naming the file that could not be removed; the earlier run is as it was
     */
    List<String> replaceEarlierRun() {
        List<Path> files = new java.util.ArrayList<>();
        List<String> names = new java.util.ArrayList<>();
        named().forEach((name, entry) -> {
            if (name.equals(RunFiles.SITES)) {
                List<Path> tables = tables(entry);
                files.addAll(tables);
                if (!tables.isEmpty()) {
                    names.add(name);
                }
            } else if (!name.equals(RunFiles.WORK) || workIsARuns()) {
                files.add(entry);
                names.add(name);
            }
        });
        if (files.isEmpty()) {
            return names;
        }
        Path aside;
        try {
            aside = Files.createTempDirectory(output, ".insilicoPCR-replaced-");
        } catch (IOException e) {
            throw new PipelineException("Unable to remove the earlier run's files from " + output + ": "
                    + OpenElsewhere.describe(e) + ". That run is left as it was.", e);
        }
        java.util.Deque<Path[]> moved = new java.util.ArrayDeque<>();
        try {
            for (Path file : files) {
                Path to = aside.resolve(moved.size() + "-" + file.getFileName());
                try {
                    Files.move(file, to);
                } catch (IOException e) {
                    throw new PipelineException("Unable to remove " + file + ", a file of the earlier run: "
                            + OpenElsewhere.describe(e) + ". That run is left as it was.", e);
                }
                moved.push(new Path[]{file, to});
            }
        } catch (PipelineException e) {
            boolean back = true;
            for (Path[] pair : moved) {
                try {
                    Files.move(pair[1], pair[0]);
                } catch (IOException notBack) {
                    back = false;
                }
            }
            if (!back) {
                throw new PipelineException(e.getMessage() + " Some of its files could not be put back: they are in "
                        + aside + ".", e);
            }
            ca.canada.inspection.util.OutputFiles.deleteQuietly(aside);
            throw e;
        }
        removeTree(aside);
        // The folder of the tables, if nothing else is in it: this run makes it again.
        if (Files.isDirectory(sites, java.nio.file.LinkOption.NOFOLLOW_LINKS) && isEmpty(sites)) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(sites);
        }
        return names;
    }

    private static boolean isEmpty(Path folder) {
        try (java.util.stream.Stream<Path> entries = Files.list(folder)) {
            return entries.findAny().isEmpty();
        } catch (IOException e) {
            return false; // not a folder, or one that cannot be read: not the empty folder a run leaves
        }
    }

    /**
     * Takes the folder for the run's files, once its primers and its input are read: removes the earlier run's
     * files when there is one to replace ({@code replace}: {@link #claim} said so), or the log of a run that did
     * not finish here, and makes the folders of the working files, with their mark, and of the tables of sites.
     *
     * @return the names removed of the earlier run; none when there was none to replace
     */
    List<String> startWriting(boolean replace) {
        List<String> removed = List.of();
        if (replace) {
            removed = replaceEarlierRun();
        } else if (Boolean.FALSE.equals(finishedRunLog(log()))) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(log());
        }
        createDirectory(work);
        try {
            Files.writeString(work.resolve(WORK_MARK), "The working files of an insilicoPCR run: removed when it"
                    + " ends, unless --keep-work is given.\n");
        } catch (IOException e) {
            throw new PipelineException("Unable to write in " + work, e);
        }
        createDirectory(sites);
        return removed;
    }

    /**
     * Removes the tables of sites ({@code sites/*.tsv}, those written beside their name too), and the folder when
     * nothing else is in it: every table there is a run's (a folder of a run holds one run's files).
     *
     * @return whether there was one to remove
     */
    boolean removeSites() {
        List<Path> tables = tables(sites);
        for (Path table : tables) {
            try {
                Files.delete(table);
            } catch (IOException e) {
                throw new PipelineException("Unable to remove " + table + ": " + OpenElsewhere.describe(e), e);
            }
        }
        if (Files.isDirectory(sites, java.nio.file.LinkOption.NOFOLLOW_LINKS) && isEmpty(sites)) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(sites);
        }
        return !tables.isEmpty();
    }

    /** Removes {@code folder} and everything in it; links are removed, not followed. What cannot be is left. */
    private static void removeTree(Path folder) {
        try {
            Files.walkFileTree(folder, new java.nio.file.SimpleFileVisitor<>() {
                @Override
                public java.nio.file.FileVisitResult visitFile(Path file,
                                                               java.nio.file.attribute.BasicFileAttributes attributes) {
                    ca.canada.inspection.util.OutputFiles.deleteQuietly(file);
                    return java.nio.file.FileVisitResult.CONTINUE;
                }

                @Override
                public java.nio.file.FileVisitResult visitFileFailed(Path file, IOException failure) {
                    return java.nio.file.FileVisitResult.CONTINUE;
                }

                @Override
                public java.nio.file.FileVisitResult postVisitDirectory(Path directory, IOException failure) {
                    ca.canada.inspection.util.OutputFiles.deleteQuietly(directory);
                    return java.nio.file.FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            // Left: clutter, not a result.
        }
    }

    /**
     * Removes the working files, when the folder is a run's ({@link #WORK_MARK}). Links in it are removed, not
     * followed. A file that cannot be removed (held by a program still ending, on Windows) is left, with its
     * folders and the mark: clutter that is still known to be a run's, which the next run into the folder is told of.
     */
    void removeWork() {
        if (!workIsARuns()) {
            return;
        }
        Path mark = work.resolve(WORK_MARK);
        try (java.util.stream.Stream<Path> entries = Files.list(work)) {
            for (Path entry : entries.filter(entry -> !entry.equals(mark)).toList()) {
                if (Files.isDirectory(entry, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                    removeTree(entry);
                } else {
                    ca.canada.inspection.util.OutputFiles.deleteQuietly(entry);
                }
            }
        } catch (IOException e) {
            return; // left: clutter, not a result
        }
        if (isOnlyTheMark()) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(mark);
            ca.canada.inspection.util.OutputFiles.deleteQuietly(work);
            if (Files.isDirectory(work, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                // The folder could not be removed (one that cannot be written): its mark again, or it is no
                // run's any more, and every later run is refused for it, with --force too.
                try {
                    Files.writeString(mark, "");
                } catch (IOException ignored) {
                    // nothing can be written there: it is as it was found
                }
            }
        }
    }

    private boolean isOnlyTheMark() {
        try (java.util.stream.Stream<Path> entries = Files.list(work)) {
            return entries.allMatch(entry -> entry.getFileName().toString().equals(WORK_MARK));
        } catch (IOException e) {
            return false;
        }
    }

    public Path report() {
        return output.resolve(RunFiles.REPORT);
    }

    public Path log() {
        return output.resolve(RunFiles.LOG);
    }

    /**
     * The read samples of {@code samples} whose folder of working files would be one of the run's own files
     * there (the primers the bait reads, the mark), as input issues: {@code primers.fasta_R1.fastq.gz} is the
     * sample {@code primers.fasta}, and making its folder failed the baiting, every sample with it.
     */
    List<ca.canada.inspection.util.InputCheck.Issue> takenNames(java.util.Collection<ca.canada.inspection.model.Sample> samples) {
        String database = primerDatabase().getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        List<ca.canada.inspection.util.InputCheck.Issue> issues = new java.util.ArrayList<>();
        for (ca.canada.inspection.model.Sample sample : samples) {
            String name = sample.getName().toLowerCase(java.util.Locale.ROOT);
            // The database, and the oligos of a bait pass written beside it (primers.fasta.s2, primers.fasta.k14).
            if (sample.isFastq() && (name.equals(database) || name.startsWith(database + ".")
                    || name.equals(WORK_MARK.toLowerCase(java.util.Locale.ROOT)))) {
                issues.add(new ca.canada.inspection.util.InputCheck.Issue(sample.getName(), sample.files().stream()
                        .map(file -> file.getFileName().toString()).toList(),
                        "the sample name is one a run gives its own working files",
                        "work/" + sample.getName() + " in the output folder; rename the sample's files"));
            }
        }
        return issues;
    }

    /** The primers as the baiting programs read them, with their files of other word lengths beside it. */
    public Path primerDatabase() {
        return work.resolve("primers.fasta");
    }

    /** The files of sample {@code sampleName}. */
    public SampleFiles sample(String sampleName) {
        return SampleFiles.of(sites, work, sampleName);
    }

    /** Makes the folder of the tables of sites, if it is not there. */
    public void createSitesDirectory() {
        createDirectory(sites);
    }

    /** Makes the folder of the working files of sample {@code sampleName}, a set of reads. */
    public void createSampleDirectory(String sampleName) {
        createDirectory(sample(sampleName).directory());
    }

    private static void createDirectory(Path directory) {
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new PipelineException("Unable to create directory: " + directory, e);
        }
    }
}
