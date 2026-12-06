package ca.canada.inspection.pipeline;

import java.util.List;


import java.nio.file.Files;
import java.nio.file.Path;

public record RuntimeDependencies(AppPaths.RuntimeLayout layout) {

    public static RuntimeDependencies discover() {
        try {
            return new RuntimeDependencies(AppPaths.discover());
        } catch (RuntimeException e) {
            throw new PipelineException("Unable to discover bundled runtime dependencies", e);
        }
    }

    public Path appRoot() {
        return layout.appRoot();
    }

    public Path bbmapDirectory() {
        return layout.bbmapDirectory();
    }

    public String javaCommand() {
        return layout.javaCommand();
    }

    /**
     * Where BBTools' classes are, for {@code -cp}: {@code bbtools.jar} (the portable releases), or the
     * {@code current} folder of an installed BBTools (conda's bbmap package).
     */
    public Path bbtoolsClassPath() {
        Path jar = bbmapDirectory().resolve(AppPaths.BBTOOLS_JAR);
        if (Files.isRegularFile(jar)) {
            return jar;
        }
        Path classes = bbmapDirectory().resolve(AppPaths.BBTOOLS_CLASSES);
        if (Files.isDirectory(classes)) {
            return classes;
        }
        throw new PipelineException("Missing BBMap runtime: " + jar.toAbsolutePath());
    }

    /** The versions found by {@link #versions}, by the BBTools folder they were asked of. */
    private static final java.util.Map<String, String> VERSIONS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The versions of the programs the run uses, for its QAlog.txt and its report ("BBTools 40.05, Java
     * 25.0.4"): a result is audited with them. Asked of the programs once; "unknown" for one that does not say.
     */
    public String versions() {
        String bbtools;
        try {
            bbtools = bbtoolsClassPath().toString();
        } catch (RuntimeException missing) {
            return "unknown (" + missing.getMessage() + ")";
        }
        return VERSIONS.computeIfAbsent(bbtools, ignored -> "BBTools "
                + firstMatch(List.of(javaCommand(), "-cp", bbtools, "jgi.BBDuk", "--version"),
                "BBTools version ([0-9.]+)", 20)
                + ", Java " + Runtime.version() + " (" + System.getProperty("java.vendor", "?") + ")"
                + (tadpoleHasAssemblyDefaults() ? ", Tadpole assembling as up to 40.05 (assemblydefaults=f)" : ""));
    }

    /**
     * The class of Tadpole that reads {@code assemblydefaults} (BBTools 40.06): where it is, Tadpole assembles by
     * default otherwise than up to 40.05, and takes {@code assemblydefaults=f} to assemble as before; where it is not,
     * Tadpole stops on that option ("Unknown parameter").
     */
    static final String ASSEMBLY_POLICY_CLASS = "assemble/TadpoleAssemblyPolicy.class";

    /** {@link #tadpoleHasAssemblyDefaults} by the BBTools class path it was asked of. */
    private static final java.util.Map<Path, Boolean> ASSEMBLY_DEFAULTS = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Whether this BBTools' Tadpole has assembly defaults of its own, to be turned off ({@code assemblydefaults=f}):
     * read from its classes, not from the version BBDuk prints, so that a BBTools slow to answer, or one that prints
     * its version otherwise, is not given the other assembly unsaid. Tested with 40.04 to 40.06.
     */
    public boolean tadpoleHasAssemblyDefaults() {
        return ASSEMBLY_DEFAULTS.computeIfAbsent(bbtoolsClassPath(), RuntimeDependencies::holds);
    }

    /**
     * Whether the BBTools classes at {@code classes} (a jar, or a folder of classes) hold the assembly policy; false
     * for a jar that cannot be read.
     */
    static boolean holds(Path classes) {
        if (Files.isDirectory(classes)) {
            return Files.isRegularFile(classes.resolve(ASSEMBLY_POLICY_CLASS));
        }
        try (java.util.zip.ZipFile jar = new java.util.zip.ZipFile(classes.toFile())) {
            return jar.getEntry(ASSEMBLY_POLICY_CLASS) != null;
        } catch (java.io.IOException e) {
            // A jar that cannot be read cannot run BBTools either, which then says so: no option for it.
            return false;
        }
    }

    /** The first group of {@code pattern} in what {@code command} prints within {@code seconds}, or "unknown". */
    static String firstMatch(List<String> command, String pattern, int seconds) {
        try {
            Process process = ExternalProgram.withoutUsersJavaOptions(new ProcessBuilder(command))
                    .redirectErrorStream(true).start();
            process.getOutputStream().close();
            String output;
            try (java.io.InputStream in = process.getInputStream()) {
                java.util.concurrent.Future<byte[]> read = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                    try {
                        return in.readAllBytes();
                    } catch (java.io.IOException e) {
                        return new byte[0];
                    }
                });
                if (!process.waitFor(seconds, java.util.concurrent.TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                    return "unknown";
                }
                output = new String(read.get(5, java.util.concurrent.TimeUnit.SECONDS),
                        java.nio.charset.StandardCharsets.UTF_8);
            }
            java.util.regex.Matcher found = java.util.regex.Pattern.compile(pattern).matcher(output);
            return found.find() ? found.group(1) : "unknown";
        } catch (Exception e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return "unknown";
        }
    }
}
