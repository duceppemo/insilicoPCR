package ca.canada.inspection.pipeline;

class PipelineDirectoriesTest {
    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void anOutputFolderHoldingLinksWhereARunWritesIsRefused(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // A reused folder with a report, or work/<sample>, a link elsewhere: the run wrote through
        // it, overwriting (or deleting) the file it points to.
        java.nio.file.Path decoy = java.nio.file.Files.writeString(dir.resolve("decoy.txt"), "keep me");
        java.nio.file.Path output = java.nio.file.Files.createDirectories(dir.resolve("run").resolve("work")
                .resolve("s")).getParent().getParent();
        java.nio.file.Files.createSymbolicLink(output.resolve("work").resolve("s").resolve("s_merged.fastq.gz"), decoy);

        PipelineException error = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                () -> PipelineDirectories.create(output));

        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("holds symbolic links or junctions where a run writes"),
                error.getMessage());
        org.junit.jupiter.api.Assertions.assertEquals("keep me", java.nio.file.Files.readString(decoy));
        // The output folder itself may be a link (to a scratch disk, say).
        java.nio.file.Path real = java.nio.file.Files.createDirectory(dir.resolve("real"));
        java.nio.file.Path link = java.nio.file.Files.createSymbolicLink(dir.resolve("link"), real);
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> PipelineDirectories.create(link));
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void linksWhereARunDoesNotWriteAreNoConcernOfIts(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // An input folder inside the output folder, its reads linked from a shared store, and a .venv: refused
        // before 0.15.3, the message saying "where a run writes".
        java.nio.file.Path store = java.nio.file.Files.writeString(dir.resolve("store.fasta"), ">c\nACGT\n");
        java.nio.file.Path output = java.nio.file.Files.createDirectories(dir.resolve("project"));
        java.nio.file.Path reads = java.nio.file.Files.createDirectories(output.resolve("reads"));
        java.nio.file.Files.createSymbolicLink(reads.resolve("isolate.fasta"), store);
        java.nio.file.Files.createDirectories(output.resolve(".venv").resolve("bin"));
        java.nio.file.Files.createSymbolicLink(output.resolve(".venv").resolve("bin").resolve("python"), store);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> PipelineDirectories.create(output));

        // Where a run writes, at its top: refused.
        java.nio.file.Files.createSymbolicLink(output.resolve("report.tsv"), store);
        org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class, () -> PipelineDirectories.create(output));
    }

    @org.junit.jupiter.api.Test
    void theNamesARunWritesAreMatchedWhateverTheirCaseWhereTheSystemIgnoresIt() {
        // On Windows and macOS, a link named Sites is the folder the run writes in: it was let through.
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.written("Sites", true));
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.written("WORK", true));
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.written("LOG.txt", true));
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.written("Report.TSV.part", true));
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.written(".insilicoPCR.LOCK", true));
        org.junit.jupiter.api.Assertions.assertFalse(PipelineDirectories.written("reads", true));
        // Where case counts (Linux), LOG.TXT is not log.txt: a link by that name was refused (0.15.4).
        org.junit.jupiter.api.Assertions.assertFalse(PipelineDirectories.written("LOG.TXT", false));
        org.junit.jupiter.api.Assertions.assertFalse(PipelineDirectories.written("Sites", false));
        for (String name : java.util.List.of("report.tsv", "samples.tsv", "no_product.tsv", "fastq_diagnostics.tsv",
                "report.html", "gel.png", "gel_page_012.png", "log.txt", "log.txt.part", "sites", "work",
                ".insilicoPCR.lock")) {
            org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.written(name, false), name);
        }
        // What 2.x wrote is not this version's: its folders are refused as a run of 2.x, not as links.
        org.junit.jupiter.api.Assertions.assertFalse(PipelineDirectories.written("detailed_report", false));
        org.junit.jupiter.api.Assertions.assertFalse(PipelineDirectories.written("gel_page_1.png.bak", false));
    }

    private static final java.nio.file.Path INPUT = java.nio.file.Path.of("/data/input");

    /** A folder as a run that finished leaves it: its reports, its log with the record, a table of sites. */
    private static PipelineDirectories finishedRun(java.nio.file.Path output) throws java.io.IOException {
        PipelineDirectories run = PipelineDirectories.create(output);
        org.junit.jupiter.api.Assertions.assertFalse(run.claim(false, INPUT));
        run.startWriting(false);
        java.nio.file.Files.writeString(run.sample("s").sitesTable(), "sites");
        for (String name : java.util.List.of("report.tsv", "samples.tsv", "no_product.tsv", "report.html")) {
            java.nio.file.Files.writeString(output.resolve(name), "of the first run: " + name);
        }
        java.nio.file.Files.writeString(run.log(), PipelineDirectories.LOG_START + "3.0.0\n"
                + QaLogWriter.REPORT_PREFIX + "report.tsv\n\n" + RunLog.MESSAGES + "\nDone in 1 seconds\n");
        run.removeWork();
        return run;
    }

    @org.junit.jupiter.api.Test
    void theWorkingFilesAreRemovedOnlyFromAFolderThatIsARuns(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // A folder named work that the run did not make (no mark): refused, and never emptied.
        PipelineDirectories theirs = PipelineDirectories.create(dir.resolve("theirs"));
        java.nio.file.Path kept = java.nio.file.Files.writeString(java.nio.file.Files.createDirectories(
                theirs.work().resolve("a")).resolve("task.sh"), "theirs");
        for (boolean force : new boolean[]{false, true}) {
            OutputFolderHoldsARun refused = org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class,
                    () -> theirs.claim(force, INPUT));
            org.junit.jupiter.api.Assertions.assertTrue(refused.getMessage().contains("holds work, which is not a"
                    + " run's"), refused.getMessage());
        }
        theirs.removeWork();
        org.junit.jupiter.api.Assertions.assertEquals("theirs", java.nio.file.Files.readString(kept));

        // A run's own: made with its mark once the run writes, and removed whole, its folder with it.
        PipelineDirectories run = PipelineDirectories.create(dir.resolve("run"));
        org.junit.jupiter.api.Assertions.assertFalse(run.claim(false, INPUT), "nothing to replace in a new folder");
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.work()), "a check makes nothing");
        run.startWriting(false);
        org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.isRegularFile(run.work().resolve(
                PipelineDirectories.WORK_MARK)));
        run.createSampleDirectory("s");
        java.nio.file.Files.writeString(run.sample("s").directory().resolve("s_merged.fastq.gz"), "reads");
        java.nio.file.Files.writeString(run.primerDatabase(), ">a-F\nACGT\n");
        // Kept by an earlier run (--keep-work), or left by one that was killed: a run is held, and it is a run's.
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("work"), run.earlierRun());
        org.junit.jupiter.api.Assertions.assertTrue(run.isARuns());
        org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class, () -> run.claim(false, INPUT));
        // Forced: kept until the new run has read its primers and its input, then gone with the rest.
        org.junit.jupiter.api.Assertions.assertTrue(run.claim(true, INPUT));
        org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.exists(run.sample("s").directory()
                .resolve("s_merged.fastq.gz")), "a check removes nothing");
        // An input among them would be removed before it is searched.
        OutputFolderHoldsARun inside = org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class,
                () -> run.claim(true, run.sample("s").directory().resolve("s_merged.fastq.gz")));
        org.junit.jupiter.api.Assertions.assertTrue(inside.getMessage().contains("is among the files of the run that"
                + " --force would remove"), inside.getMessage());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("work"), run.startWriting(true));
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.sample("s").directory()));
        org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.isRegularFile(run.work().resolve(
                PipelineDirectories.WORK_MARK)), "this run's own");

        run.removeWork();
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.work()));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(), run.earlierRun());
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void aLinkAmongTheWorkingFilesIsRemovedNotFollowed(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        java.nio.file.Path elsewhere = java.nio.file.Files.createDirectories(dir.resolve("elsewhere"));
        java.nio.file.Path precious = java.nio.file.Files.writeString(elsewhere.resolve("precious.txt"), "keep me");
        PipelineDirectories run = PipelineDirectories.create(dir.resolve("run"));
        run.startWriting(false);
        java.nio.file.Files.createSymbolicLink(run.work().resolve("link"), elsewhere);

        run.removeWork();

        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.work()));
        org.junit.jupiter.api.Assertions.assertEquals("keep me", java.nio.file.Files.readString(precious));
    }

    @org.junit.jupiter.api.Test
    void filesNamedAsARunsWhereNoRunWasMadeAreSomeonesOwnAndNeverRemoved(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // samples.tsv, report.html, log.txt: common names. A project folder given as output, with --force: its
        // own sample sheet would have been removed as "the earlier run's".
        PipelineDirectories project = PipelineDirectories.create(dir.resolve("project"));
        java.nio.file.Path sheet = java.nio.file.Files.writeString(project.output().resolve("samples.tsv"), "mine");
        java.nio.file.Path log = java.nio.file.Files.writeString(project.log(), "my notes");
        // The lock file a run refused here left: it says nothing of whose the files are (it was the mark, and the
        // second of two refused runs removed the files the first had rightly left).
        java.nio.file.Files.writeString(project.output().resolve(OutputLock.FILE_NAME), "");
        org.junit.jupiter.api.Assertions.assertFalse(project.isARuns());

        for (boolean force : new boolean[]{false, true, true}) {
            OutputFolderHoldsARun refused = org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class,
                    () -> project.claim(force, INPUT));
            org.junit.jupiter.api.Assertions.assertEquals("The output folder " + project.output() + " holds files under"
                    + " names a run writes (log.txt, samples.tsv), and is not the folder of a run: it has no log.txt"
                    + " that a run wrote. A run would overwrite them, and --force does not remove them. Choose"
                    + " another output folder, an empty or a new one.", refused.getMessage());
        }
        org.junit.jupiter.api.Assertions.assertEquals("mine", java.nio.file.Files.readString(sheet));
        org.junit.jupiter.api.Assertions.assertEquals("my notes", java.nio.file.Files.readString(log));
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(project.work()), "nothing is made");

        // Someone's log alone is theirs too: refused, not replaced as a failed run's would be.
        java.nio.file.Files.delete(sheet);
        org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class, () -> project.claim(false, INPUT));
        org.junit.jupiter.api.Assertions.assertEquals("my notes", java.nio.file.Files.readString(log));
    }

    @org.junit.jupiter.api.Test
    void theLogOfARunThatDidNotFinishHoldsNoRunAndTheLogOfOneThatDidHoldsOne(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        PipelineDirectories failed = PipelineDirectories.create(dir.resolve("failed"));
        java.nio.file.Files.writeString(failed.log(), PipelineDirectories.LOG_START + "3.0.0\nThe run did not finish:"
                + " it wrote no report (report.tsv).\n\n" + RunLog.MESSAGES + "\n" + QaLogWriter.REPORT_PREFIX
                + "a message, not the record\nRun failed\n");
        org.junit.jupiter.api.Assertions.assertTrue(failed.isARuns());
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(), failed.earlierRun());
        org.junit.jupiter.api.Assertions.assertFalse(failed.claim(false, INPUT), "the next run needs no --force");
        org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.exists(failed.log()), "a check removes nothing");
        failed.startWriting(false);
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(failed.log()), "and replaces it");

        // The log of a run that finished, its reports moved away: still a run's record, not removed unasked.
        PipelineDirectories finished = finishedRun(dir.resolve("finished"));
        for (String name : java.util.List.of("report.tsv", "samples.tsv", "no_product.tsv", "report.html")) {
            java.nio.file.Files.delete(finished.output().resolve(name));
        }
        finished.removeSites();
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("log.txt"), finished.earlierRun());
        org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class, () -> finished.claim(false, INPUT));
    }

    @org.junit.jupiter.api.Test
    void aForcedRunRemovesTheEarlierRunsFilesAndNothingElse(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        PipelineDirectories run = finishedRun(dir.resolve("run"));
        java.nio.file.Path notes = java.nio.file.Files.writeString(run.output().resolve("notes.txt"), "the user's");
        java.nio.file.Path inSites = java.nio.file.Files.writeString(run.sites().resolve("notes.txt"), "the user's");
        // Left by a run that was killed, and drawings saved from the gel viewer: a run's too.
        for (String name : java.util.List.of("report.tsv.part", "gel.png", "gel_page_002.png", "gel.svg", "gel.pdf")) {
            java.nio.file.Files.writeString(run.output().resolve(name), "");
        }
        java.nio.file.Files.writeString(run.sites().resolve("t.tsv.part"), "");
        // Not a run's names: a file in another case where the system tells them apart, and near misses.
        boolean caseCounts = !java.nio.file.Files.exists(run.output().resolve("REPORT.TSV"));
        java.util.List<java.nio.file.Path> others = new java.util.ArrayList<>();
        for (String name : java.util.List.of("gel_page_1.png.bak", "my_report.tsv", "samples.tsv.bak")) {
            others.add(java.nio.file.Files.writeString(run.output().resolve(name), "not a run's"));
        }
        if (caseCounts) {
            others.add(java.nio.file.Files.writeString(run.output().resolve("Samples.TSV"), "not a run's"));
        }

        org.junit.jupiter.api.Assertions.assertTrue(run.claim(true, INPUT));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("gel.pdf", "gel.png", "gel.svg",
                "gel_page_002.png", "log.txt", "no_product.tsv", "report.html", "report.tsv", "report.tsv.part",
                "samples.tsv", "sites"), run.startWriting(true));

        for (String gone : java.util.List.of("report.tsv", "samples.tsv", "no_product.tsv", "report.html", "log.txt",
                "report.tsv.part", "gel.png", "gel_page_002.png", "gel.svg", "gel.pdf")) {
            org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.output().resolve(gone)), gone);
        }
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.sample("s").sitesTable()));
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.sites().resolve("t.tsv.part")));
        org.junit.jupiter.api.Assertions.assertEquals("the user's", java.nio.file.Files.readString(notes));
        org.junit.jupiter.api.Assertions.assertEquals("the user's", java.nio.file.Files.readString(inSites));
        for (java.nio.file.Path other : others) {
            org.junit.jupiter.api.Assertions.assertEquals("not a run's", java.nio.file.Files.readString(other));
        }
        try (java.util.stream.Stream<java.nio.file.Path> left = java.nio.file.Files.list(run.output())) {
            org.junit.jupiter.api.Assertions.assertTrue(left.noneMatch(entry -> entry.getFileName().toString()
                    .startsWith(".insilicoPCR-replaced-")), "nothing is left aside");
        }
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void aRemovalThatCannotBeDoneWholeLeavesTheEarlierRunWhole(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // A file that cannot be removed (open in Excel on Windows; here, a folder that cannot be written): removed
        // one by one, the reports and the log were gone before the failure, and the folder held neither run.
        PipelineDirectories run = finishedRun(dir.resolve("run"));
        org.junit.jupiter.api.Assumptions.assumeTrue(run.sites().toFile().setWritable(false), "read-only folders");
        org.junit.jupiter.api.Assumptions.assumeFalse(java.nio.file.Files.isWritable(run.sites()), "not as root");
        try {
            org.junit.jupiter.api.Assertions.assertTrue(run.claim(true, INPUT));
            PipelineException error = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                    () -> run.startWriting(true));

            org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().startsWith("Unable to remove "
                    + run.sample("s").sitesTable() + ", a file of the earlier run: ") && error.getMessage().endsWith(
                    " That run is left as it was."), error.getMessage());
            org.junit.jupiter.api.Assertions.assertTrue(RunFailure.isForTheUser(error));
            for (String name : java.util.List.of("report.tsv", "samples.tsv", "no_product.tsv", "report.html")) {
                org.junit.jupiter.api.Assertions.assertEquals("of the first run: " + name,
                        java.nio.file.Files.readString(run.output().resolve(name)));
            }
            org.junit.jupiter.api.Assertions.assertTrue(java.nio.file.Files.readString(run.log()).contains(
                    QaLogWriter.REPORT_PREFIX + "report.tsv"), "its record too");
            org.junit.jupiter.api.Assertions.assertEquals("sites", java.nio.file.Files.readString(
                    run.sample("s").sitesTable()));
            org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.work()), "nothing is made");
            try (java.util.stream.Stream<java.nio.file.Path> left = java.nio.file.Files.list(run.output())) {
                org.junit.jupiter.api.Assertions.assertTrue(left.noneMatch(entry -> entry.getFileName().toString()
                        .startsWith(".insilicoPCR-replaced-")), "nothing is left aside");
            }
        } finally {
            run.sites().toFile().setWritable(true);
        }
    }

    @org.junit.jupiter.api.Test
    void aNameOfARunsHeldBySomethingElseIsRefused(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // A folder named report.html, or a file named sites: skipped by the removal, the run failed at its end,
        // the earlier run's reports gone.
        PipelineDirectories folder = finishedRun(dir.resolve("a"));
        java.nio.file.Files.delete(folder.output().resolve("report.html"));
        java.nio.file.Files.createDirectory(folder.output().resolve("report.html"));
        OutputFolderHoldsARun asFolder = org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class,
                () -> folder.claim(true, INPUT));
        org.junit.jupiter.api.Assertions.assertEquals("The output folder " + folder.output() + " holds report.html,"
                + " which is not the file a run writes under that name (a folder, or a link): choose another output"
                + " folder.", asFolder.getMessage());
        org.junit.jupiter.api.Assertions.assertEquals("of the first run: report.tsv",
                java.nio.file.Files.readString(folder.output().resolve("report.tsv")));

        PipelineDirectories file = PipelineDirectories.create(dir.resolve("b"));
        java.nio.file.Files.writeString(file.sites(), "a file");
        OutputFolderHoldsARun asFile = org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class,
                () -> file.claim(false, INPUT));
        org.junit.jupiter.api.Assertions.assertTrue(asFile.getMessage().contains("holds sites, which is not the"
                + " folder a run writes under that name (a file, or a link)"), asFile.getMessage());
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void aFolderThatCannotBeCheckedForLinksIsRefused(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // The check ended at a folder it could not read, and let through a link it had found, or not reached:
        // the run then wrote samples.tsv through it, into a file outside the folder.
        java.nio.file.Path precious = java.nio.file.Files.writeString(dir.resolve("precious.txt"), "keep me");
        PipelineDirectories run = finishedRun(dir.resolve("run"));
        java.nio.file.Files.delete(run.output().resolve("samples.tsv"));
        java.nio.file.Files.createSymbolicLink(run.output().resolve("samples.tsv"), precious);
        java.nio.file.Path closed = java.nio.file.Files.createDirectory(run.sites().resolve("private"));
        org.junit.jupiter.api.Assumptions.assumeTrue(closed.toFile().setReadable(false) && closed.toFile()
                .setExecutable(false), "unreadable folders");
        org.junit.jupiter.api.Assumptions.assumeFalse(java.nio.file.Files.isReadable(closed), "not as root");
        try {
            PipelineException refused = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                    () -> PipelineDirectories.create(run.output()));
            org.junit.jupiter.api.Assertions.assertTrue(refused.getMessage().contains("holds symbolic links")
                    || refused.getMessage().contains("cannot be checked for links where a run writes"),
                    refused.getMessage());
            // Were the check passed, the link is not the file a run writes there: refused again.
            org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class, () -> run.claim(true, INPUT));
            org.junit.jupiter.api.Assertions.assertEquals("keep me", java.nio.file.Files.readString(precious));
        } finally {
            closed.toFile().setReadable(true);
            closed.toFile().setExecutable(true);
        }
    }

    @org.junit.jupiter.api.Test
    void theTablesOfSitesAreRemovedAndWhatElseTheFolderHoldsIsLeft(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        PipelineDirectories run = PipelineDirectories.create(dir.resolve("run"));
        org.junit.jupiter.api.Assertions.assertFalse(run.removeSites(), "none yet");
        run.createSitesDirectory();
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(), run.earlierRun(), "an empty folder holds no run");
        java.nio.file.Path notes = java.nio.file.Files.writeString(run.sites().resolve(".DS_Store"), "the system's");
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(), run.earlierRun(), "nor one without a table");
        java.nio.file.Files.writeString(run.sample("s").sitesTable(), "sites");
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("sites"), run.earlierRun());
        java.nio.file.Files.writeString(run.sites().resolve("s.tsv.part"), "cut short");

        org.junit.jupiter.api.Assertions.assertTrue(run.removeSites());

        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.sample("s").sitesTable()));
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.sites().resolve("s.tsv.part")));
        org.junit.jupiter.api.Assertions.assertEquals("the system's", java.nio.file.Files.readString(notes));
    }

    @org.junit.jupiter.api.Test
    void theDocumentsOfARunAreItsFilesAsItsReportsAre(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // results.json and run.json (3.0): names a run writes. Held, they make a folder hold a run; forced, they
        // go with the rest; someone's own, where no run was made, they are never removed.
        PipelineDirectories run = finishedRun(dir.resolve("run"));
        for (String name : java.util.List.of("results.json", "run.json", "results.json.part")) {
            java.nio.file.Files.writeString(run.output().resolve(name), "{}");
            org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.written(name, false), name);
        }
        org.junit.jupiter.api.Assertions.assertTrue(run.earlierRun().containsAll(java.util.List.of("results.json",
                "run.json", "results.json.part")));
        org.junit.jupiter.api.Assertions.assertTrue(run.claim(true, INPUT));
        org.junit.jupiter.api.Assertions.assertTrue(run.startWriting(true).containsAll(java.util.List.of(
                "results.json", "run.json", "results.json.part")));
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.exists(run.output().resolve("run.json")));

        PipelineDirectories project = PipelineDirectories.create(dir.resolve("project"));
        java.nio.file.Path theirs = java.nio.file.Files.writeString(project.output().resolve("run.json"), "another tool's");
        OutputFolderHoldsARun refused = org.junit.jupiter.api.Assertions.assertThrows(OutputFolderHoldsARun.class,
                () -> project.claim(true, INPUT));
        org.junit.jupiter.api.Assertions.assertTrue(refused.getMessage().contains("holds files under names a run"
                + " writes (run.json), and is not the folder of a run"), refused.getMessage());
        org.junit.jupiter.api.Assertions.assertEquals("another tool's", java.nio.file.Files.readString(theirs));
    }

    @org.junit.jupiter.api.Test
    void onWindowsOnlyAFolderReparsePointIsTakenForALink() {
        // Java reads every Windows reparse point that is not a symbolic link as "other", and, without following it,
        // not as a folder: a junction (a folder once followed) but also a deduplicated file, which made a reused
        // output folder refused (0.15.4).
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.leadsElsewhere(attributes(false, true, false),
                true, true), "a junction");
        org.junit.jupiter.api.Assertions.assertFalse(PipelineDirectories.leadsElsewhere(attributes(false, true, false),
                false, true), "a deduplicated file");
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.leadsElsewhere(attributes(true, false, false),
                false, true), "a symbolic link");
        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.leadsElsewhere(attributes(false, true, false),
                false, false), "a pipe elsewhere");
        org.junit.jupiter.api.Assertions.assertFalse(PipelineDirectories.leadsElsewhere(attributes(false, false, true),
                true, true), "a folder");
    }

    private static java.nio.file.attribute.BasicFileAttributes attributes(boolean link, boolean other, boolean folder) {
        return new java.nio.file.attribute.BasicFileAttributes() {
            public java.nio.file.attribute.FileTime lastModifiedTime() { return null; }
            public java.nio.file.attribute.FileTime lastAccessTime() { return null; }
            public java.nio.file.attribute.FileTime creationTime() { return null; }
            public boolean isRegularFile() { return !link && !other && !folder; }
            public boolean isDirectory() { return folder; }
            public boolean isSymbolicLink() { return link; }
            public boolean isOther() { return other; }
            public long size() { return 0; }
            public Object fileKey() { return null; }
        };
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.DisabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void aPipeWhereARunWritesIsRefusedAsALinkIs(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws Exception {
        // Java reads a Windows junction as "other", as it does a pipe: the one test of that rule this system allows.
        java.nio.file.Path output = java.nio.file.Files.createDirectories(dir.resolve("run"));
        Process mkfifo = new ProcessBuilder("mkfifo", output.resolve("log.txt.part").toString()).start();
        org.junit.jupiter.api.Assumptions.assumeTrue(mkfifo.waitFor() == 0, "mkfifo");

        org.junit.jupiter.api.Assertions.assertTrue(PipelineDirectories.leadsElsewhere(output.resolve("log.txt.part")));
        org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class, () -> PipelineDirectories.create(output));
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.condition.EnabledOnOs(org.junit.jupiter.api.condition.OS.WINDOWS)
    void aJunctionWhereARunWritesIsRefused(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        // A junction (mklink /J, made without administrator rights, unlike a symbolic link) named work: a
        // run wrote through it, into the folder it points to.
        java.nio.file.Path elsewhere = java.nio.file.Files.createDirectories(dir.resolve("elsewhere"));
        java.nio.file.Path output = java.nio.file.Files.createDirectories(dir.resolve("run"));
        Process mklink = new ProcessBuilder("cmd", "/c", "mklink", "/J",
                output.resolve("work").toString(), elsewhere.toString()).redirectErrorStream(true).start();
        mklink.getInputStream().readAllBytes();
        org.junit.jupiter.api.Assertions.assertEquals(0, mklink.waitFor(), "mklink /J");
        org.junit.jupiter.api.Assertions.assertFalse(java.nio.file.Files.isSymbolicLink(output.resolve("work")));

        PipelineException error = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                () -> PipelineDirectories.create(output));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("junctions"), error.getMessage());
    }
}
