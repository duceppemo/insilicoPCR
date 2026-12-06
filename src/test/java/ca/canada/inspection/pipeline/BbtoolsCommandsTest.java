package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BbtoolsCommandsTest {
    /** A file argument as the commands give it without a comma: its absolute path. */
    private static String abs(String name) {
        return Path.of(name).toAbsolutePath().normalize().toString();
    }

    private final BbtoolsCommands commands = new BbtoolsCommands("java", Path.of("bbtools.jar"), 6, 4);
    private final List<Path> paired = List.of(Path.of("s_R1.fastq.gz"), Path.of("s_R2.fastq.gz"));

    @Test
    void theFirstBaitsKLeavesTheTolerated5PrimeBasesOut() {
        // A primer whose 5' bases do not match baited no read with k as long as the primer, though the
        // assembly's search accepts the hit (--5p-truncation); nor could an indel be matched.
        // Exact k-mers (-m 0) down to 13: a 20-base primer's 5th base, freed by --5p-truncation 5, is left out.
        assertEquals(15, BbtoolsCommands.firstBaitK(20, 5, 0));
        assertEquals(13, BbtoolsCommands.firstBaitK(17, 5, 0), "not below 13");
        assertEquals(19, BbtoolsCommands.firstBaitK(24, 5, 0));
        assertEquals(24, BbtoolsCommands.firstBaitK(24, 0, 0), "--5p-truncation 0: the whole primer");
        assertEquals(12, BbtoolsCommands.firstBaitK(12, 5, 0), "a primer shorter than 13: its own length");
        assertEquals(17, BbtoolsCommands.firstBaitK(20, 5, 1), "with edits, not below 16 plus -m");
        // Each substitution allowed keeps one more base: 3 in a 16-mer baited 68 times the reads (PCN, -m 3).
        assertEquals(19, BbtoolsCommands.firstBaitK(22, 6, 3));
        // A k as long as the oligo could not match a deletion (BBDuk extends a k-mer past its end): one
        // base shorter when indels are allowed, as for 18-nt primers at -m 2 (floor 18).
        assertEquals(21, BbtoolsCommands.firstBaitK(22, 6, 8));
        assertEquals(17, BbtoolsCommands.firstBaitK(18, 5, 2));
        assertEquals(18, BbtoolsCommands.firstBaitK(18, 0, 0), "no indel allowed: the whole oligo");
    }

    @Test
    void shortOligosBaitInAPassOfTheirOwnWhenTheyWouldShortenTheOthersKmers() {
        // The PCN panel at -m 1 --5p-truncation 8: 15- to 17-base oligos have k 14 to 16, under the floor of 17.
        java.util.Map<String, String> panel = new java.util.LinkedHashMap<>();
        panel.put("a-P", "A".repeat(15));
        panel.put("a-F", "C".repeat(17));
        panel.put("b-F", "G".repeat(18));
        panel.put("b-R", "T".repeat(25));
        assertEquals(List.of(new BbtoolsCommands.BaitGroup(14, List.of("a-P", "a-F")),
                new BbtoolsCommands.BaitGroup(17, List.of("b-F", "b-R"))), BbtoolsCommands.baitGroups(panel, 8, 1));
        // Every oligo at or above the floor: one pass, with the shortest's k, as before.
        panel.remove("a-P");
        panel.remove("a-F");
        assertEquals(List.of(new BbtoolsCommands.BaitGroup(17, List.of("b-F", "b-R"))),
                BbtoolsCommands.baitGroups(panel, 8, 1));
        // Only short oligos: one pass too.
        assertEquals(List.of(new BbtoolsCommands.BaitGroup(14, List.of("x-F"))),
                BbtoolsCommands.baitGroups(java.util.Map.of("x-F", "A".repeat(15)), 8, 1));
    }

    @Test
    void theSubstitutionBaitMatchesThreeSubstitutionsIn19MersWithoutIndels() {
        // BBDuk ignores hdist when edist is set: the first bait matches 2 edits at -m 3, this one 3 substitutions.
        List<String> command = commands.substitutionBait(Path.of("primers.fasta"), paired, Path.of("sub.fq.gz"), 3)
                .arguments();
        assertTrue(command.contains("jgi.BBDuk"));
        assertTrue(command.contains("hdist=3") && command.contains("k=19"), command.toString());
        assertTrue(command.stream().noneMatch(argument -> argument.startsWith("edist=")), command.toString());
        assertTrue(command.contains("outm=" + abs("sub.fq.gz")));
        assertTrue(commands.substitutionBait(Path.of("primers.fasta"), paired, Path.of("sub.fq.gz"), 8).arguments()
                .contains("hdist=3"), "BBDuk refuses more than 3");

        // The Tm rule's: 2 substitutions in 18-mers.
        assertTrue(commands.substitutionBait(Path.of("primers.fasta"), paired, Path.of("sub.fq.gz"), 2).arguments()
                .containsAll(List.of("hdist=2", "k=18")));
    }

    @Test
    void firstBaitUsesPrimerDatabaseShortestPrimerAndMismatchBudget() {
        List<String> command = commands.firstBait(Path.of("primers.fasta"), paired, Path.of("out.fq.gz"), 17, 2).arguments();

        assertTrue(command.contains("jgi.BBDuk"));
        assertTrue(command.contains("ref=" + abs("primers.fasta")));
        assertTrue(command.contains("k=17"));
        // Substitutions, and edits too: -m counts indels.
        assertTrue(command.contains("hdist=2"));
        assertTrue(command.contains("edist=2"));
        // BBDuk refuses an edit distance over 2 ("requires 15,000,000x the time and memory").
        List<String> three = commands.firstBait(Path.of("primers.fasta"), paired, Path.of("out.fq.gz"), 17, 3).arguments();
        assertTrue(three.contains("hdist=3") && three.contains("edist=2"), three.toString());
        assertTrue(command.contains("in1=" + abs("s_R1.fastq.gz")));
        assertTrue(command.contains("in2=" + abs("s_R2.fastq.gz")));
        assertTrue(command.contains("outm=" + abs("out.fq.gz")));
        assertTrue(command.contains("overwrite=t"));
        assertTrue(command.contains("-Xmx6g"));
        assertTrue(command.contains("-XX:+ExitOnOutOfMemoryError"));
        assertTrue(command.contains("threads=4"));
        assertTrue(command.contains("ordered=t"), "reads in the order they came, every run");
    }

    @Test
    void secondBaitIsExactRegardlessOfMismatchBudget() {
        List<String> command = commands.secondBait(Path.of("first.fq.gz"), paired, Path.of("second.fq.gz")).arguments();

        assertTrue(command.contains("ref=" + abs("first.fq.gz")));
        assertTrue(command.contains("hdist=0"));
        assertFalse(command.stream().anyMatch(argument -> argument.startsWith("k=")));
    }

    @Test
    void singleEndReadsUseInOption() {
        List<String> command = commands.secondBait(Path.of("first.fq.gz"), List.of(Path.of("s.fastq.gz")),
                Path.of("second.fq.gz")).arguments();

        assertTrue(command.contains("in=" + abs("s.fastq.gz")));
        assertFalse(command.stream().anyMatch(argument -> argument.startsWith("in1=")));
    }

    @Test
    void aCommandIsNamedForTheProgramItRuns() {
        // Each call site named it as well, and a name could be given to the wrong program.
        assertEquals("BBDuk", commands.secondBait(Path.of("a.fq.gz"), List.of(Path.of("s.fastq.gz")),
                Path.of("b.fq.gz")).program());
        assertEquals("BBMerge", commands.mergePairs(Path.of("a.fq.gz"), Path.of("m.fq.gz"), Path.of("u.fq.gz"))
                .program());
        assertEquals("Tadpole", commands.assemble(Path.of("a.fq.gz"), Path.of("asm.fasta"),
                new TadpoleOptions(31, 2, 1, 60)).program());
    }

    @Test
    void assemblyRunsTadpoleWithOverwriteAndGivenSettingsBuildingContigsOnOneThread() {
        // Its k-mers loaded on every thread, its contigs built on one, in tables of 31 ways whatever the threads:
        // built on several, or in another number of tables, the contigs differed between runs of the same reads.
        List<String> command = commands.assemble(Path.of("second.fq.gz"), Path.of("asm.fasta"),
                new TadpoleOptions(25, 2, 1, 80)).arguments();

        assertEquals(List.of("java", "-ea", "-Xmx6g", "-XX:+ExitOnOutOfMemoryError", "-cp", "bbtools.jar", "assemble.Tadpole",
                "in=" + abs("second.fq.gz"), "out=" + abs("asm.fasta"), "overwrite=t", "threads=4", "buildthreads=1",
                "ways=31", "k=25", "mincountseed=2", "mincov=1", "mincontig=80"), command);
    }

    @Test
    void aTadpoleWithAssemblyDefaultsOfItsOwnAssemblesAsBefore(@TempDir Path dir) throws java.io.IOException {
        // 40.06 changed Tadpole's assembly by default; assemblydefaults=f keeps 40.05's. An older Tadpole stops on
        // the option, so it is given only where the class that reads it is: in a jar, or in a folder of classes.
        Path classes = Files.createDirectories(dir.resolve("current/assemble"));
        assertFalse(RuntimeDependencies.holds(classes.getParent()));
        Files.writeString(classes.resolve("TadpoleAssemblyPolicy.class"), "");
        assertTrue(RuntimeDependencies.holds(classes.getParent()));
        Path older = dir.resolve("older.jar");
        Path newer406 = dir.resolve("newer.jar");
        try (java.util.zip.ZipOutputStream jar = new java.util.zip.ZipOutputStream(Files.newOutputStream(older))) {
            jar.putNextEntry(new java.util.zip.ZipEntry("assemble/Tadpole.class"));
        }
        try (java.util.zip.ZipOutputStream jar = new java.util.zip.ZipOutputStream(Files.newOutputStream(newer406))) {
            jar.putNextEntry(new java.util.zip.ZipEntry(RuntimeDependencies.ASSEMBLY_POLICY_CLASS));
        }
        assertFalse(RuntimeDependencies.holds(older));
        assertTrue(RuntimeDependencies.holds(newer406));
        assertFalse(RuntimeDependencies.holds(dir.resolve("missing.jar")));
        assertFalse(RuntimeDependencies.holds(Files.writeString(dir.resolve("empty.jar"), "")));

        List<String> newer = new BbtoolsCommands("java", Path.of("bbtools.jar"), 6, 4, true)
                .assemble(Path.of("in.fq.gz"), Path.of("out.fasta"), new TadpoleOptions(31, 2, 1, 60)).arguments();
        assertEquals(List.of("buildthreads=1", "ways=31", "assemblydefaults=f", "k=31"),
                newer.subList(newer.indexOf("buildthreads=1"), newer.indexOf("k=31") + 1));
        assertFalse(commands.assemble(Path.of("in.fq.gz"), Path.of("out.fasta"), new TadpoleOptions(31, 2, 1, 60))
                .arguments().contains("assemblydefaults=f"));
        // Only the assembly: the read extension's Tadpole (mode=extend) is unchanged in 40.06.
        assertFalse(new BbtoolsCommands("java", Path.of("bbtools.jar"), 6, 4, true)
                .extend(Path.of("s.fa"), List.of(Path.of("r.fq.gz")), Path.of("e.fa"), 31, 500)
                .arguments().contains("assemblydefaults=f"));
    }

    @Test
    void defaultTadpoleSettingsKeepShortContigs() {
        // Tadpole's own mincontig=500 drops contigs spanning short amplicons (#7).
        assertEquals(List.of("k=31", "mincountseed=2", "mincov=1", "mincontig=60"),
                TadpoleOptions.DEFAULTS.arguments());
        assertThrows(IllegalArgumentException.class, () -> new TadpoleOptions(0, 2, 1, 60));
        assertThrows(IllegalArgumentException.class, () -> new TadpoleOptions(31, 0, 1, 60));
        assertThrows(IllegalArgumentException.class, () -> new TadpoleOptions(31, 2, 1, 0));
    }

    @Test
    void rejectsMoreThanTwoReadFiles() {
        List<Path> three = List.of(Path.of("a"), Path.of("b"), Path.of("c"));
        assertThrows(IllegalArgumentException.class,
                () -> commands.secondBait(Path.of("first.fq.gz"), three, Path.of("second.fq.gz")).arguments());
    }

    @Test
    void readsOfCandidateProductsAreFetchedFromTheInputWithTheirMates() {
        List<String> command = commands.recruit(Path.of("candidates.fasta"), paired, Path.of("reads.fq.gz"), 31).arguments();

        assertTrue(command.contains("jgi.BBDuk"));
        assertTrue(command.contains("ref=" + abs("candidates.fasta")));
        assertTrue(command.contains("in1=" + abs("s_R1.fastq.gz")));
        assertTrue(command.contains("in2=" + abs("s_R2.fastq.gz")));
        assertTrue(command.contains("outm=" + abs("reads.fq.gz")));
        assertTrue(command.contains("interleaved=t"), "mates stay together");
        assertTrue(command.contains("hdist=0"));
        assertTrue(command.contains("k=31"));
    }

    @Test
    void extensionFollowsTheBetterSupportedBranchBothWays() {
        // Through the baited reads, and in later rounds the reads baited from the extended reads' ends too.
        List<String> command = commands.extend(Path.of("seeds.fasta"), List.of(Path.of("second.fq.gz"),
                Path.of("rounds.fq.gz")), Path.of("extended.fasta"), 31, 2000).arguments();

        assertEquals(List.of("java", "-ea", "-Xmx6g", "-XX:+ExitOnOutOfMemoryError", "-cp", "bbtools.jar", "assemble.Tadpole",
                "in=" + abs("seeds.fasta"), "out=" + abs("extended.fasta"), "mode=extend", "el=2000", "er=2000",
                "extra=" + abs("second.fq.gz") + "," + abs("rounds.fq.gz"),
                "k=31", "branchmult1=1", "branchmult2=1", "mincountextend=2", "overwrite=t", "threads=4"), command);
    }

    @Test
    void mergeKeepsUnmergedMates() {
        List<String> command = commands.mergePairs(Path.of("first.fq.gz"), Path.of("m.fq.gz"), Path.of("u.fq.gz")).arguments();

        assertTrue(command.contains("jgi.BBMerge"));
        assertTrue(command.contains("in=" + abs("first.fq.gz")));
        assertTrue(command.contains("interleaved=t"));
        assertTrue(command.contains("out=" + abs("m.fq.gz")));
        assertTrue(command.contains("outu=" + abs("u.fq.gz")));
        assertTrue(command.contains("ordered=t"), "reads in the order they came, every run");
    }

    @Test
    void exitCodeThreeOrBbtoolsSayingSoIsRunningOutOfMemory() {
        assertTrue(BbtoolsCommands.ranOutOfMemory(new ProgramFailedException("Tadpole", 3, false, "Tadpole failed")));
        assertTrue(BbtoolsCommands.ranOutOfMemory(new ProgramFailedException("Tadpole", 1, true, "Tadpole failed")));
        assertFalse(BbtoolsCommands.ranOutOfMemory(new ProgramFailedException("Tadpole", 1, false, "Tadpole failed")));
        assertFalse(BbtoolsCommands.ranOutOfMemory(new PipelineException("Tadpole failed with exit code 3")));
    }

    @Test
    void runningOutOfMemoryBelowTheCapSaysToRaiseTheHeap() {
        String message = BbtoolsCommands.outOfMemoryMessage("Tadpole", " on sample s", 8);

        assertTrue(message.startsWith("Tadpole ran out of memory on sample s with -Xmx8g, all it had. Give the BBTools"
                + " programs more with --memory <GB>"), message);
        assertTrue(message.endsWith("use fewer threads (-t, or Threads in the application) instead."), message);
    }

    @Test
    void runningOutOfMemoryAtTheCapDoesNotSayToRaiseTheHeap() {
        String message = BbtoolsCommands.outOfMemoryMessage("BBDuk", "", 64);

        assertTrue(message.startsWith("BBDuk ran out of memory with -Xmx64g, the most insilicoPCR gives a BBTools"
                + " program."), message);
        assertFalse(message.contains("-Xmx option"), message);
    }

    @Test
    void singleEndReadsAreNotTakenForInterleavedPairs() {
        // With interleaved=t, BBDuk took consecutive reads for mates: an odd count stopped it,
        // and each matching read brought its unrelated neighbour along.
        List<String> single = commands.firstBait(Path.of("primers.fasta"), List.of(Path.of("s.fastq.gz")),
                Path.of("out.fq.gz"), 18, 0).arguments();
        assertTrue(single.contains("in=" + abs("s.fastq.gz")));
        assertTrue(single.contains("interleaved=f"), single.toString());
        assertTrue(!single.contains("interleaved=t"), single.toString());

        List<String> pairs = commands.firstBait(Path.of("primers.fasta"), paired, Path.of("out.fq.gz"), 18, 0).arguments();
        assertTrue(pairs.contains("interleaved=t"), "two files: mates stay together");
    }

    @Test
    void filesAreNamedFromTheOutputFolderSoACommaAboveItIsLeftOut(@TempDir Path dir) {
        // BBTools splits a file argument at its commas: the folders the files share are left out.
        Path run = dir.resolve("results, run 2");
        Path sampleDir = run.resolve("work").resolve("s");
        BbtoolsCommands.Command command = commands.firstBait(run.resolve("work").resolve("primers.fasta"),
                List.of(run.resolve("reads").resolve("s.fastq.gz")), sampleDir.resolve("s_targetMatches.fastq.gz"), 17, 0);

        assertEquals(sampleDir.toAbsolutePath(), command.directory());
        assertTrue(command.arguments().contains("ref=" + Path.of("..", "primers.fasta")), command::toString);
        assertTrue(command.arguments().contains("in=" + Path.of("..", "..", "reads", "s.fastq.gz")), command::toString);
        assertTrue(command.arguments().contains("outm=s_targetMatches.fastq.gz"), command::toString);
        assertTrue(command.arguments().contains("-cp") && command.arguments().contains("bbtools.jar"));
    }

    @Test
    void aCommaLeftInAFileArgumentIsAClearError(@TempDir Path dir) {
        Path reads = dir.resolve("reads, lane 1").resolve("s.fastq.gz");
        PipelineException error = assertThrows(PipelineException.class,
                () -> commands.secondBait(dir.resolve("out").resolve("first.fq.gz"), List.of(reads),
                        dir.resolve("out").resolve("second.fq.gz")));
        assertEquals("BBTools reads a comma in a file name as a list of files, and cannot read "
                + reads.toAbsolutePath().normalize() + ": remove the comma from the name of the file or of its folder",
                error.getMessage());
    }

    @Test
    void anEqualsSignAboveTheOutputIsLeftOutAndOneInAnInputIsAClearError(@TempDir Path dir) {
        // BBTools reads a value from the last '=': -o out=eq made it look for the primers in "eq/...", and a
        // read file in a folder run=3 was "3/s.fastq.gz". Every run with reads failed.
        Path run = dir.resolve("out=eq");
        Path sampleDir = run.resolve("work").resolve("s");
        BbtoolsCommands.Command command = commands.firstBait(run.resolve("work").resolve("primers.fasta"),
                List.of(dir.resolve("reads").resolve("s.fastq.gz")), sampleDir.resolve("s_targetMatches.fastq.gz"), 17, 0);
        assertTrue(command.arguments().contains("ref=" + Path.of("..", "primers.fasta")), command::toString);

        Path reads = dir.resolve("run=3").resolve("s.fastq.gz");
        PipelineException error = assertThrows(PipelineException.class,
                () -> commands.secondBait(dir.resolve("out").resolve("first.fq.gz"), List.of(reads),
                        dir.resolve("out").resolve("second.fq.gz")));
        assertTrue(error.getMessage().startsWith("BBTools reads an equals sign in a file name"), error.getMessage());
    }

    @Test
    void aHashInTheOutputFolderIsLeftOutOfTheFilesBbtoolsWrites(@TempDir Path dir) {
        // In a file it writes, BBTools reads '#' as the mate's number: -o run#2 wrote into run12 and run22, beside
        // the output folder, and every run with reads failed. Files it reads may keep theirs.
        Path run = dir.resolve("run#2");
        Path sampleDir = run.resolve("work").resolve("s");
        Path reads = dir.resolve("reads#1").resolve("s.fastq.gz");
        BbtoolsCommands.Command command = commands.firstBait(run.resolve("work").resolve("primers.fasta"), List.of(reads),
                sampleDir.resolve("s_targetMatches.fastq.gz"), 17, 0);

        assertTrue(command.arguments().contains("outm=s_targetMatches.fastq.gz"), command::toString);
        assertTrue(command.arguments().contains("in=" + reads.toAbsolutePath().normalize()), command::toString);
        assertTrue(command.arguments().contains("ref=" + run.resolve("work").resolve("primers.fasta").toAbsolutePath().normalize()),
                command::toString);
        assertTrue(commands.trimAdapters(reads, false, sampleDir.resolve("trimmed.fq.gz")).arguments()
                .contains("out=trimmed.fq.gz"));

        // A '#' in the name of the file written: a clear error, which leaves that sample out.
        PipelineException error = assertThrows(BbtoolsCommands.UnusablePath.class,
                () -> commands.firstBait(run.resolve("work").resolve("primers.fasta"), List.of(reads),
                        sampleDir.resolve("s#1_targetMatches.fastq.gz"), 17, 0));
        assertTrue(error.getMessage().startsWith("BBTools reads a # in the name of a file it writes"),
                error.getMessage());
    }

    @Test
    void baitingAllowsAtMostTheSubstitutionsBbdukTakes() {
        // BBDuk refuses hdist above 3: -m 4 failed every run with reads.
        List<String> command = commands.firstBait(Path.of("primers.fasta"), List.of(Path.of("r.fq.gz")),
                Path.of("out.fq.gz"), 20, 4).arguments();
        assertTrue(command.contains("hdist=3") && command.contains("edist=2"), command::toString);
    }

    @Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void aCommaInAFolderReachedThroughALinkIsNamedFromTheRealFolders(@TempDir Path dir) throws java.io.IOException {
        // /scratch as a link, the reads elsewhere: ".." is resolved from the real folder a program
        // runs in, not from the link's path.
        Path real = java.nio.file.Files.createDirectories(dir.resolve("real").resolve("deep"));
        Path link = java.nio.file.Files.createSymbolicLink(dir.resolve("link, 1"), real);
        Path sampleDir = java.nio.file.Files.createDirectories(link.resolve("out").resolve("s"));
        Path reads = java.nio.file.Files.writeString(java.nio.file.Files.createDirectories(link.resolve("reads"))
                .resolve("s.fastq"), "");

        BbtoolsCommands.Command command = commands.secondBait(sampleDir.resolve("first.fq.gz"), List.of(reads),
                sampleDir.resolve("second.fq.gz"));

        String in = command.arguments().stream().filter(argument -> argument.startsWith("in=")).findFirst()
                .orElseThrow().substring(3);
        assertEquals(Path.of("..", "..", "reads", "s.fastq").toString(), in, "from the real folder, not the link");
        String ref = command.arguments().stream().filter(argument -> argument.startsWith("ref=")).findFirst()
                .orElseThrow().substring(4);
        assertEquals("first.fq.gz", ref);
        assertTrue(java.nio.file.Files.isSameFile(sampleDir.toRealPath().resolve(in), reads));
    }

    @Test
    void aJarAtAPathWithAccentsIsStartedThroughTheLauncher() {
        // BBTools looked for its resources in "Donn??es" and stopped: no FASTQ sample could be run.
        Path jar = Path.of("Données Rémi", "bbmap", "bbtools.jar");
        List<String> command = new BbtoolsCommands("java", jar, 6, 4)
                .assemble(Path.of("in.fq.gz"), Path.of("out.fasta"), TadpoleOptions.DEFAULTS).arguments();

        assertEquals(List.of("java", "-ea", "-Xmx6g", "-XX:+ExitOnOutOfMemoryError", "-cp",
                BbtoolsCommands.launcherClassPath(), BbtoolsLauncher.class.getName(),
                jar.toAbsolutePath().normalize().toString(), "assemble.Tadpole"), command.subList(0, 9));
        assertTrue(BbtoolsLauncher.needed(jar));
        assertFalse(BbtoolsLauncher.needed(Path.of("C:", "My Apps (x86)", "bbtools.jar")));
    }

    @Test
    void theLauncherGivesBbtoolsTheJarsPathAsItIs() throws java.net.MalformedURLException {
        Path jar = Path.of("Données Rémi", "bbtools.jar").toAbsolutePath().normalize();
        String url = BbtoolsLauncher.asIs(jar).toString();

        assertTrue(url.startsWith("file:/"), url);
        assertFalse(url.contains("%"), url);
        assertTrue(url.endsWith("/Données Rémi/bbtools.jar"), url);
    }

    @Test
    void theLauncherGivesAFolderOfClassesWithItsSlash(@TempDir Path dir) throws java.io.IOException {
        // conda's BBTools has its classes in a folder; without the slash the class loader reads it as a jar.
        Path current = java.nio.file.Files.createDirectories(dir.resolve("Données Rémi").resolve("current"));

        String url = BbtoolsLauncher.asIs(current).toString();

        assertFalse(url.contains("%"), url);
        assertTrue(url.endsWith("/Données Rémi/current/"), url);
    }

    @Test
    void aJarAtAPathWithAccentsAndAHashOrAPercentIsRefusedSayingWhy() {
        // "D:\Données\C# tools": # ends a URL's path, and encoded, it makes BBTools garble the é.
        for (String folder : List.of("Données C# tools", "Données 100%")) {
            Path jar = Path.of(folder, "bbtools.jar");
            PipelineException error = assertThrows(PipelineException.class, () -> new BbtoolsCommands("java", jar, 6, 4)
                    .assemble(Path.of("in.fq.gz"), Path.of("out.fasta"), TadpoleOptions.DEFAULTS));
            assertTrue(error.getMessage().contains("a letter outside ASCII and a # or a %"), error.getMessage());
        }
        // Without an accent, BBTools takes the jar from -cp: a # or a % is no trouble.
        assertDoesNotThrow(() -> new BbtoolsCommands("java", Path.of("C# tools 100%", "bbtools.jar"), 6, 4)
                .assemble(Path.of("in.fq.gz"), Path.of("out.fasta"), TadpoleOptions.DEFAULTS));
    }

    @Test
    @org.junit.jupiter.api.Tag("end-to-end")
    void bbdukRunsFromAnInstallationWhosePathHasAccents(@TempDir Path dir) throws java.io.IOException {
        bbdukRunsFromAnInstallationWhosePathHasAccents(dir, false);
    }

    @Test
    @org.junit.jupiter.api.Tag("end-to-end")
    void bbdukRunsFromAFolderOfClassesWhosePathHasAccents(@TempDir Path dir) throws java.io.IOException {
        // conda's BBTools: its classes in current/, its resources in the folder beside it.
        bbdukRunsFromAnInstallationWhosePathHasAccents(dir, true);
    }

    private static void bbdukRunsFromAnInstallationWhosePathHasAccents(Path dir, boolean classesFolder)
            throws java.io.IOException {
        Path bbmap = AppPaths.applicationRoot().resolve("runtime").resolve("common").resolve("bbmap");
        Path jar = bbmap.resolve("bbtools.jar");
        Path primes = bbmap.resolve("resources").resolve("primes.txt.gz");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.isRegularFile(jar)
                && java.nio.file.Files.size(jar) > 100_000 && java.nio.file.Files.size(primes) > 1_000,
                "BBTools is not in runtime/ (Git LFS)");
        Path installed = java.nio.file.Files.createDirectories(dir.resolve("Données Rémi").resolve("bbmap"));
        Path classes = installed.resolve(classesFolder ? "current" : "bbtools.jar");
        if (classesFolder) {
            unzip(jar, classes);
        } else {
            java.nio.file.Files.copy(jar, classes);
        }
        java.nio.file.Files.copy(primes, java.nio.file.Files.createDirectories(installed.resolve("resources"))
                .resolve("primes.txt.gz"));
        Path example = Path.of("docs", "examples", "five-isolates").toAbsolutePath();
        Path out = java.nio.file.Files.createDirectories(dir.resolve("out")).resolve("baited.fastq.gz");
        String javaCommand = ProcessHandle.current().info().command().orElse("java");
        List<String> lines = new java.util.ArrayList<>();
        RunMonitor monitor = new RunMonitor() {
            @Override
            public java.util.function.Consumer<String> programOutput() {
                return lines::add;
            }
        };

        new BbtoolsCommands(javaCommand, classes, 1, 1)
                .firstBait(example.resolve("primers.fasta"), List.of(example.resolve("reads").resolve("isolate_01_R1.fastq.gz"),
                        example.resolve("reads").resolve("isolate_01_R2.fastq.gz")), out, 20, 0)
                .run(monitor);

        assertFalse(lines.stream().anyMatch(line -> line.contains("Cannot find")), String.join("\n", lines));
        assertTrue(java.nio.file.Files.size(out) > 1_000, String.join("\n", lines));
    }

    private static void unzip(Path jar, Path folder) throws java.io.IOException {
        try (java.util.zip.ZipInputStream in = new java.util.zip.ZipInputStream(java.nio.file.Files.newInputStream(jar))) {
            for (java.util.zip.ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                Path target = folder.resolve(entry.getName()).normalize();
                if (!target.startsWith(folder)) {
                    throw new java.io.IOException("entry outside the folder: " + entry.getName());
                }
                if (entry.isDirectory()) {
                    java.nio.file.Files.createDirectories(target);
                } else {
                    java.nio.file.Files.createDirectories(target.getParent());
                    java.nio.file.Files.copy(in, target);
                }
            }
        }
    }
}
