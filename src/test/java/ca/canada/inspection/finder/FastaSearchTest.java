package ca.canada.inspection.finder;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FastaSearchTest {

    private static final String PRIMER = "GATTCAGGCTTACCGTGACATC";

    @TempDir
    Path folder;

    @Test
    void theSitesComeInTheFilesOrderWhateverTheThreads() throws IOException {
        Random random = new Random(21);
        StringBuilder fasta = new StringBuilder();
        // More bases than a chunk in the first sequence, and many short ones after it.
        StringBuilder chromosome = new StringBuilder(random(random, FastaSearch.CHUNK + 50_000));
        chromosome.replace(FastaSearch.CHUNK - 10, FastaSearch.CHUNK - 10 + PRIMER.length(), PRIMER);
        chromosome.replace(1_000, 1_000 + PRIMER.length(), SiteFinderTest.reverseComplement(PRIMER));
        fasta.append(">chromosome a long one\n");
        for (int i = 0; i < chromosome.length(); i += 70) {
            fasta.append(chromosome, i, Math.min(chromosome.length(), i + 70)).append('\n');
        }
        for (int read = 1; read <= 200; read++) {
            fasta.append(">read_").append(read).append('\n').append(random(random, 60))
                    .append(read % 50 == 0 ? PRIMER : "").append(random(random, 60)).append('\n');
        }
        fasta.append(">empty\n");
        Path file = Files.writeString(folder.resolve("sample.fasta"), fasta);
        SiteFinder finder = new SiteFinder(List.of(new SiteFinder.Oligo("p-F", PRIMER, true, SiteFinder.STACK * 12),
                new SiteFinder.Oligo("p-P", "ACGGTTCAGGTCAAGTCCAT", false, SiteFinder.STACK * 12)));

        List<FastaSearch.Found> one = FastaSearch.search(file, Map.of(), finder, 1);
        List<FastaSearch.Found> eight = FastaSearch.search(file, Map.of(), finder, 8);

        assertEquals(one, eight);
        List<String> whole = one.stream().filter(found -> found.site().oligo() == 0
                && found.site().matches() == PRIMER.length()).map(found -> found.sequence() + ":" + found.site().start()
                + (found.site().plus() ? "+" : "-")).toList();
        assertEquals(List.of("chromosome:1001-", "chromosome:" + (FastaSearch.CHUNK - 9) + "+", "read_50:61+",
                "read_100:61+", "read_150:61+", "read_200:61+"), whole);
        // Each oligo's best sites below the score are there too, among their sequence's sites.
        assertTrue(one.stream().anyMatch(found -> found.site().oligo() == 1));
    }

    @Test
    void aSearchWhoseTasksFailEndsWithTheirFailureInsteadOfWaitingForEver() throws IOException {
        // #185: a task that failed (an OutOfMemoryError while making its scan) kept its permit, and with every
        // permit taken the reader waited for ever. Many reads, one thread (4 permits), every scan failing.
        Random random = new Random(185);
        StringBuilder fasta = new StringBuilder();
        for (int read = 1; read <= 50; read++) {
            fasta.append(">read_").append(read).append('\n').append(random(random, 150)).append('\n');
        }
        Path file = Files.writeString(folder.resolve("reads.fasta"), fasta);
        SiteFinder finder = new SiteFinder(List.of(new SiteFinder.Oligo("p-F", PRIMER, true, SiteFinder.STACK * 12)));
        java.util.concurrent.atomic.AtomicInteger made = new java.util.concurrent.atomic.AtomicInteger();

        for (int threads : new int[]{1, 4}) {
            OutOfMemoryError error = assertTimeoutPreemptively(java.time.Duration.ofSeconds(30), () ->
                    assertThrows(OutOfMemoryError.class, () -> FastaSearch.search(file, Map.of(), finder, threads,
                            nearest -> {
                                made.incrementAndGet();
                                throw new OutOfMemoryError("no scan for you");
                            })));
            assertEquals("no scan for you", error.getMessage());
        }
        assertTrue(made.get() >= 2);
        // And a search that does not fail still finds what it finds.
        assertEquals(FastaSearch.search(file, Map.of(), finder, 1), FastaSearch.search(file, Map.of(), finder, 1,
                finder::scan));
    }

    @Test
    void aProbeIsFoundInAProductThatLiesAcrossTwoPiecesOfALongSequence() throws IOException {
        String reverse = "CTGAAGTCGGACTACCTGGTGA";
        String probe = "ACGGTTCAGGTCAAGTCCATCGTA";
        Random random = new Random(23);
        // The forward primer before the end of the first piece, the probe and the other primer after it.
        StringBuilder chromosome = new StringBuilder(random(random, FastaSearch.CHUNK + 50_000));
        chromosome.replace(FastaSearch.CHUNK - 300, FastaSearch.CHUNK - 300 + PRIMER.length(), PRIMER);
        chromosome.replace(FastaSearch.CHUNK + 100, FastaSearch.CHUNK + 100 + probe.length(), probe);
        chromosome.replace(FastaSearch.CHUNK + 400, FastaSearch.CHUNK + 400 + reverse.length(),
                SiteFinderTest.reverseComplement(reverse));
        // The probe alone, far from any product.
        chromosome.replace(5_000, 5_000 + probe.length(), probe);
        StringBuilder fasta = new StringBuilder(">chromosome\n").append(chromosome).append('\n');
        // A read that holds a product, and one that holds the probe alone.
        fasta.append(">product\n").append(PRIMER).append(random(random, 40)).append(probe).append(random(random, 40))
                .append(SiteFinderTest.reverseComplement(reverse)).append("\n>probe_alone\n").append(random(random, 40))
                .append(probe).append(random(random, 40)).append('\n');
        Path file = Files.writeString(folder.resolve("product.fasta"), fasta);
        List<SiteFinder.Oligo> oligos = List.of(new SiteFinder.Oligo("a-F", PRIMER, true, SiteFinder.STACK * 12, 0, false),
                new SiteFinder.Oligo("a-R", reverse, true, SiteFinder.STACK * 12, 0, false),
                new SiteFinder.Oligo("a-P", probe, false, SiteFinder.STACK * 12, 0, true));
        SiteFinder finder = new SiteFinder(oligos, new SiteFinder.Inner(
                site -> site.mismatches() + site.gaps() == 0, 5_000, false));

        List<FastaSearch.Found> one = FastaSearch.search(file, Map.of(), finder, 1);
        List<FastaSearch.Found> eight = FastaSearch.search(file, Map.of(), finder, 8);

        assertEquals(one, eight);
        List<String> probes = one.stream().filter(found -> found.site().oligo() == 2
                && found.site().matches() == probe.length()).map(found -> found.sequence() + ":" + found.site().start())
                .toList();
        assertEquals(List.of("chromosome:" + (FastaSearch.CHUNK + 101), "product:" + (PRIMER.length() + 41)), probes);
        // The same file as reads: the probe is looked up everywhere too.
        SiteFinder forReads = new SiteFinder(oligos, new SiteFinder.Inner(
                site -> site.mismatches() + site.gaps() == 0, 5_000, true));
        assertEquals(List.of("chromosome:5001", "chromosome:" + (FastaSearch.CHUNK + 101), "product:"
                + (PRIMER.length() + 41), "probe_alone:41"), FastaSearch.search(file, Map.of(), forReads, 4).stream()
                .filter(found -> found.site().oligo() == 2 && found.site().matches() == probe.length())
                .map(found -> found.sequence() + ":" + found.site().start()).toList());
    }

    @Test
    void aCircleIsSearchedAcrossItsOriginOverItsLengthAsACircle() throws IOException {
        Random random = new Random(22);
        String circle = PRIMER.substring(8) + random(random, 500) + PRIMER.substring(0, 8);
        // As the mini-assembly writes a contig that closes on itself: its first bases again at its end.
        Path file = Files.writeString(folder.resolve("circle.fasta"), ">plasmid\n" + circle + circle.substring(0, 30)
                + "\n>linear\n" + circle + "\n");
        SiteFinder finder = new SiteFinder(List.of(new SiteFinder.Oligo("p-F", PRIMER, true, SiteFinder.STACK * 12)));

        List<FastaSearch.Found> found = FastaSearch.search(file, Map.of("plasmid", circle.length()), finder, 2);

        List<FastaSearch.Found> whole = found.stream().filter(one -> one.site().matches() == PRIMER.length()).toList();
        assertEquals(1, whole.size(), found.toString());
        assertEquals("plasmid", whole.getFirst().sequence());
        assertEquals(circle.length() - 7, whole.getFirst().site().start());
        assertEquals(circle.length() + PRIMER.length() - 8, whole.getFirst().site().end());
    }

    @Test
    void anOligoShiftedAlongItsOwnSiteIsNotASecondSite() {
        // A primer ending in TATATA on its site: its last bases come again two bases on.
        String primer = "GCAGGTTCAACGGCTATATA";
        Candidate site = site(0, true, 101, 120, 1, 20, primer, primer, 20, 0, 0);
        Candidate shifted = site(0, true, 101, 122, 1, 20, "GCAGGTTCAACGGCTATATATA", "GCAGGTTCAACGGC--TATATA", 20, 0, 2);
        // As good a site, half a primer on: a tandem repeat's next unit.
        Candidate next = site(0, true, 111, 130, 1, 20, primer, primer, 20, 0, 0);
        // A worse alignment that shares less than half the oligo with a better one is its own site.
        Candidate apart = site(0, true, 112, 131, 1, 20, "GCAGGTTCAACGGCTATGTA", primer, 19, 1, 0);
        // Another oligo, and the other strand, are other sites.
        Candidate other = site(1, true, 101, 122, 1, 20, "GCAGGTTCAACGGCTATATATA", "GCAGGTTCAACGGC--TATATA", 20, 0, 2);
        Candidate minus = site(0, false, 101, 122, 1, 20, "GCAGGTTCAACGGCTATATATA", "GCAGGTTCAACGGC--TATATA", 20, 0, 2);

        List<Candidate> kept = FastaSearch.distinct(List.of(shifted, site, next, other, minus, site), new int[]{20, 20}, 0);
        assertEquals(List.of(site, minus, other, next), kept);
        assertEquals(List.of(site, apart), FastaSearch.distinct(List.of(apart, site), new int[]{20}, 0));

        // On a circle of 1,000 bases, a site that starts at its last bases shares them with one at its start.
        Candidate across = site(0, true, 995, 1014, 1, 20, primer, primer, 20, 0, 0);
        Candidate atStart = site(0, true, 1, 16, 1, 20, "GCAGGTTCAACGGC--TATATA".replace("-", "").substring(4), primer, 14, 0, 2);
        assertEquals(List.of(across), FastaSearch.distinct(List.of(atStart, across), new int[]{20}, 1000));
        assertEquals(List.of(atStart, across), FastaSearch.distinct(List.of(atStart, across), new int[]{20}, 0));
    }

    @Test
    void anAlignmentTheRulesAcceptIsNotGivenUpForAnotherReadingOfItsPlace() {
        // Two readings of one place: one with fewer differences, one with more that the rules accept (the stretch
        // that melts lies on its line and not on the other's).
        String primer = "GCAGGTTCAACGGCTATATA";
        Candidate fewer = site(0, true, 101, 120, 1, 20, "GCAGGTTCAACGGCTATGTA", primer, 19, 1, 0);
        Candidate more = site(0, true, 103, 123, 1, 20, "AGGTTCAACGGCTATGTATAC", "GCAGGTTCAACGGCTA-TATA", 15, 5, 1);
        // By the alignments alone, the one with fewer differences is the site.
        assertEquals(List.of(fewer), FastaSearch.distinct(List.of(more, fewer), new int[]{20}, 0));
        // The one the rules accept is, when only one is; and the other is no second site.
        assertEquals(List.of(more), FastaSearch.distinct(List.of(more, fewer), new int[]{20}, 0, more::equals));
        assertEquals(List.of(fewer), FastaSearch.distinct(List.of(more, fewer), new int[]{20}, 0, fewer::equals));
        assertEquals(List.of(fewer), FastaSearch.distinct(List.of(more, fewer), new int[]{20}, 0, any -> false));
        // Two that end on the same base: the one with more matches, unless only the other is accepted.
        Candidate gapped = site(0, true, 99, 120, 1, 20, "GCAGGTTCAACGGC--TATATA".replace("-", "T"), "GCAGGTTCAACGGC--TATATA",
                20, 0, 2);
        Candidate sameEnd = site(0, true, 101, 120, 1, 20, "GCAGGTTCAACGGCTTTATA", primer, 19, 1, 0);
        assertEquals(List.of(gapped), FastaSearch.distinct(List.of(sameEnd, gapped), new int[]{20}, 0));
        assertEquals(List.of(sameEnd), FastaSearch.distinct(List.of(sameEnd, gapped), new int[]{20}, 0, sameEnd::equals));
        // Sites apart are not asked about: each stays, whatever the rules say of it.
        Candidate apart = site(0, true, 301, 320, 1, 20, primer, primer, 20, 0, 0);
        assertEquals(List.of(fewer, apart), FastaSearch.distinct(List.of(apart, fewer), new int[]{20}, 0, any -> {
            throw new AssertionError("asked of a site with no other reading");
        }));
    }

    @Test
    void aReadingThatPassesTheThreePrimeRuleIsAPlacesSiteBeforeAFlaggedOne() {
        // Since 3.1: of two readings the rules accept, one that the 3' rule accepts (rank 2) stays before a flagged
        // one (rank 1, the 3' rule alone refusing it) with fewer differences: the flag line only adds products.
        String primer = "GCAGGTTCAACGGCTATATA";
        Candidate fewer = site(0, true, 101, 120, 1, 20, "GCAGGTTCAACGGCTATGTA", primer, 19, 1, 0);
        Candidate more = site(0, true, 103, 123, 1, 20, "AGGTTCAACGGCTATGTATAC", "GCAGGTTCAACGGCTA-TATA", 15, 5, 1);
        assertEquals(List.of(more), FastaSearch.distinctRanked(List.of(more, fewer), new int[]{20}, 0,
                site -> site.equals(more) ? 2 : 1));
        // Of one rank, the fewer differences, as before; a flagged one before a rejected one.
        assertEquals(List.of(fewer), FastaSearch.distinctRanked(List.of(more, fewer), new int[]{20}, 0, site -> 2));
        assertEquals(List.of(more), FastaSearch.distinctRanked(List.of(more, fewer), new int[]{20}, 0,
                site -> site.equals(more) ? 1 : 0));
        // Two that end on the same base: the higher rank, whatever the matches.
        Candidate gapped = site(0, true, 99, 120, 1, 20, "GCAGGTTCAACGGC--TATATA".replace("-", "T"), "GCAGGTTCAACGGC--TATATA",
                20, 0, 2);
        Candidate sameEnd = site(0, true, 101, 120, 1, 20, "GCAGGTTCAACGGCTTTATA", primer, 19, 1, 0);
        assertEquals(List.of(sameEnd), FastaSearch.distinctRanked(List.of(sameEnd, gapped), new int[]{20}, 0,
                site -> site.equals(sameEnd) ? 2 : 1));
        // The finder ranks by its rules: what holds, and what holds without a flag line.
        SiteFinder.Inner rules = new SiteFinder.Inner(site -> !site.equals(gapped), 0, false, more::equals);
        SiteFinder finder = new SiteFinder(List.of(new SiteFinder.Oligo("o-F", primer, true, 0)), rules);
        assertEquals(2, finder.standing(more));
        assertEquals(1, finder.standing(fewer));
        assertEquals(0, finder.standing(gapped));
        assertEquals(2, new SiteFinder(List.of(new SiteFinder.Oligo("o-F", primer, true, 0)),
                new SiteFinder.Inner(site -> true, 0, false, null)).standing(fewer), "no flag line: holds is all");
    }

    private static Candidate site(int oligo, boolean plus, long start, long end, int from, int to, String template,
                             String aligned, int matches, int mismatches, int gaps) {
        return new Candidate(oligo, plus, start, end, from, to, template, aligned, matches, mismatches, gaps, 0);
    }

    private static String random(Random random, int length) {
        StringBuilder bases = new StringBuilder();
        for (int i = 0; i < length; i++) {
            bases.append("ACGT".charAt(random.nextInt(4)));
        }
        return bases.toString();
    }
}
