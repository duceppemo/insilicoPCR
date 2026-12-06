package ca.canada.inspection.report;

import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.FastqDiagnostics.Assembly;
import ca.canada.inspection.pcr.FastqDiagnostics.Finding;
import ca.canada.inspection.pcr.FastqDiagnostics.ReadsWithOligo;
import ca.canada.inspection.pcr.FastqDiagnostics.Status;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.TestRows;
import ca.canada.inspection.report.HtmlReport.Cell;
import ca.canada.inspection.report.HtmlReport.Product;
import ca.canada.inspection.report.HtmlReport.State;
import ca.canada.inspection.util.InputCheck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HtmlReportTest {

    private static final ExpectedSizes SIZES = ExpectedSizes.fromHeaders(Map.of("its-F", "size=434 other=575"));
    private static final List<String> PRIMERS = List.of("its-F", "its-R", "plain-F", "plain-R_0", "plain-R_1");
    private static final String HEADER = String.join("\t", "Sample", "Gene", "GenomeLocation", "AmpliconSize", "Contig",
            "Contig Description", "ForwardPrimers", "ReversePrimers", "ForwardMismatches", "ReverseMismatches",
            "Forward3PrimeMismatches", "Reverse3PrimeMismatches", "Strand");

    /** A panel of these primer IDs, their sequences unknown (the page then shows no primer lengths). */
    private static PrimerPanel panel(List<String> ids, ExpectedSizes sizes) {
        Map<String, String> sequences = new java.util.LinkedHashMap<>();
        ids.forEach(id -> sequences.put(id, ""));
        return PrimerPanel.of(sequences, sizes);
    }

    private static Path write(Path tsv, List<String> samples, Set<String> fastqSamples, PrimerPanel primers,
                              List<Finding> findings, RunDetails details) {
        // As a run gives them, the rows made from the report's text (their source read back from it).
        return HtmlReport.write(new HtmlReport.Input(tsv, ReportTsv.read(tsv), samples, fastqSamples, primers, findings, details,
                List.of(), List.of()));
    }

    /** A run's details, where a test is not about them. */
    private static final RunDetails DETAILS = new RunDetails("2026-11-10 12:00", "9.9.9", List.of());

    @TempDir
    Path dir;

    /** {@code size} bp of {@code assay}, a primer site of it flagged at {@code penalty} (since 3.1). */
    private static Product flagged(String assay, int size, int penalty) {
        ReportRow row = TestRows.row("S", assay, 11, 10 + size, "c1", "");
        ReportRow.Binding forward = row.forward();
        ReportRow three = new ReportRow(row.sample(), row.assay(), row.site(), new ReportRow.Binding(forward.primer(),
                forward.mismatches(), 1, forward.unpaired(), 58.0, "", penalty), row.reverse(), row.probe(),
                row.source());
        return new Product(three, 0, 0, SIZES.label(assay, size));
    }

    @Test
    void aProductTheThreePrimeRuleAloneRefusesIsListedAndIsNeitherAPositiveNorANegative() {
        // Since 3.1: its primer sites melt high enough, the 3' rule refuses one of them up to the flag line.
        Cell cell = HtmlReport.cell("its", List.of(flagged("its", 436, 2)), SIZES, null, null);
        assertEquals(State.THREE_PRIME, cell.state());
        assertEquals(ca.canada.inspection.pcr.AssayVerdict.Kind.Group.WITHHELD, cell.state().kind().group());
        assertFalse(cell.state().kind().isPositive());
        assertEquals(List.of(436), cell.sizes());
        assertEquals("3' mismatch: a product whose primer sites melt high enough, but the 3' rule refuses a primer's"
                + " site for a mismatch near its 3' end (3' penalty 2, kept up to --3p-flag-penalty). Neither positive"
                + " nor negative: a reaction may make it late or weakly, or not at all.", cell.note());
        assertEquals("three-prime", ResultsFile.call(cell.state()));
        assertEquals("withheld", ResultsFile.group(cell.state()));
        assertEquals(null, ResultsFile.positive(ResultsFile.group(cell.state())));
        // Several: the highest penalty, and both sizes.
        Cell two = HtmlReport.cell("its", List.of(flagged("its", 436, 1), flagged("its", 575, 3)), SIZES, null, null);
        assertEquals(State.THREE_PRIME, two.state());
        assertEquals(List.of(436, 575), two.sizes());
        assertTrue(two.note().startsWith("3' mismatch: products whose") && two.note().contains("3' penalty 1 to 3")
                && two.note().contains("make them late"), two.note());

        // Beside a product that counts, the assay keeps its outcome; the note names the flagged one.
        Cell beside = HtmlReport.cell("its", List.of(flagged("its", 575, 2), product("its", 434)), SIZES, null, null);
        assertEquals(State.TARGET, beside.state());
        assertEquals(List.of(434), beside.sizes());
        assertEquals("1 more product (575 bp) is refused by the 3' rule alone (3' mismatch), and not counted.",
                beside.note());
        assertEquals("2 more products (500, 575 bp) are refused by the 3' rule alone (3' mismatch), and not counted.",
                HtmlReport.threePrimeBeside(2, List.of(500, 575)));
        // A product is in hand: its state, whatever the reads say of one the 3' rule would accept, which the note
        // adds after its own.
        ca.canada.inspection.pcr.SplitAcrossContigs.Split split = null;
        Cell notes = HtmlReport.cell("its", List.of(flagged("its", 436, 2)), SIZES, finding(Status.WEAK_READ_SUPPORT,
                1000), split);
        assertEquals(State.THREE_PRIME, notes.state());
        assertEquals(List.of(436), notes.sizes());
        assertTrue(notes.note().startsWith("3' mismatch: a product") && notes.note().contains(
                " For a product the 3' rule would accept: Not reported:"), notes.note());

        // A minority product decides its cell, and its note names a flagged product beside it.
        ReportRow few = product("its", 436).row().calledFrom(new ReportRow.Source.Reads(3, 12, "25%", true), "reads");
        Cell minority = HtmlReport.cell("its", List.of(new Product(few, 20, 20,
                ca.canada.inspection.pcr.ExpectedSizes.Label.TARGET), flagged("its", 575, 2)), SIZES, null, null);
        assertEquals(State.MINORITY, minority.state());
        assertTrue(minority.note().endsWith(" 1 more product (575 bp) is refused by the 3' rule alone (3' mismatch),"
                + " and not counted."), minority.note());

        // A product of one primer alone whose site is a flagged one says so.
        ReportRow alone = ofOnePrimer("its", 436).row();
        ReportRow aloneFlagged = new ReportRow(alone.sample(), alone.assay(), alone.site(), alone.forward(),
                new ReportRow.Binding(alone.reverse().primer(), 1, 1, 0, 57.0, "", 2), alone.probe(), alone.source());
        Cell onePrimer = HtmlReport.cell("its", List.of(new Product(aloneFlagged, 0, 0, SIZES.label("its", 436))),
                SIZES, null, null);
        assertEquals(State.ONE_PRIMER, onePrimer.state());
        assertTrue(onePrimer.note().contains("A site of it fails the 3' rule for a mismatch near the primer's 3' end"
                + " (3' penalty 2, kept up to --3p-flag-penalty)."), onePrimer.note());
        // Beside a counted product, it is named too.
        Cell besideOnePrimer = HtmlReport.cell("its", List.of(new Product(aloneFlagged, 0, 0, SIZES.label("its", 436)),
                product("its", 434)), SIZES, null, null);
        assertEquals(State.TARGET, besideOnePrimer.state());
        // Said as what it is: of one primer alone, which would not count whatever the 3' rule said.
        assertEquals("1 product of one primer alone (436 bp), with a site the 3' rule refuses (3' mismatch), not"
                + " counted.", besideOnePrimer.note());
        // Penalties that differ are given as a range; notes are joined as sentences.
        assertTrue(HtmlReport.threePrimeNote(2, 1, 3).contains("(3' penalty 1 to 3, kept up to"));
        assertEquals("A. B", HtmlReport.join("A", " B"));
        assertEquals("A. B", HtmlReport.join("A.", "B"));
        assertEquals("B", HtmlReport.join("", "B"));
        assertEquals("A", HtmlReport.join("A", " "));
        Cell range = HtmlReport.cell("its", List.of(flagged("its", 436, 1), flagged("its", 575, 3)), SIZES, null, null);
        assertTrue(range.note().contains("(3' penalty 1 to 3, kept up to --3p-flag-penalty)"), range.note());
    }

    @Test
    void aMinorityProductIsListedAndIsNeitherAPositiveNorANegative() {
        // Called from reads, in 3 of 12 of those that could hold it: the cell has a state of its own, with the
        // product's size, and its hover text gives the share.
        ReportRow few = product("its", 436).row().calledFrom(new ReportRow.Source.Reads(3, 12, "25%", true), "reads");
        Product minority = new Product(few, 20, 20, ca.canada.inspection.pcr.ExpectedSizes.Label.TARGET);
        Cell cell = HtmlReport.cell("its", List.of(minority), SIZES, null, null);
        assertEquals(State.MINORITY, cell.state());
        assertEquals(ca.canada.inspection.pcr.AssayVerdict.Kind.Group.WITHHELD, cell.state().kind().group());
        assertEquals("Minority product: held by under the share a call needs (--read-min-fraction) of the reads"
                + " that could hold it. Neither positive nor negative.", cell.note());
        assertEquals(List.of(436), cell.sizes());
        String chip = HtmlReport.chip("s1", "its", cell);
        assertTrue(chip.contains(">\u25d4 436<"), chip);
        assertTrue(chip.contains("minority product, in 3 of 12 informative reads (25%)"), chip);
        // A run's page names the share of the run: with --read-min-fraction 0.9 a product in 8 of 10 reads is one
        // too, and "a minority of those that could" was untrue of it. Nor is "enough reads hold it to list it"
        // said: a product of a mini-assembly is listed whatever the number of reads that hold it.
        ReportRow most = product("its", 436).row().calledFrom(new ReportRow.Source.Reads(8, 10, "80%", true), "reads");
        Cell high = HtmlReport.cell("its", List.of(new Product(most, 20, 20, null)), SIZES, null, null, 0.9);
        assertEquals("Minority product: held by under 90% (--read-min-fraction) of the reads that could hold it."
                + " Neither positive nor negative.", high.note());
        assertTrue(!high.note().contains("a minority of"), high.note());
        // The threshold to a tenth, rounded up: a share under it, shown rounded down, is shown under it.
        assertEquals("Minority product: held by under 89.2% (--read-min-fraction) of the reads that could hold it."
                + " Neither positive nor negative.", HtmlReport.minorityNote(1, 0.8914));
        // The state's own description says the same, not "a minority of the reads".
        assertTrue(State.MINORITY.description().startsWith("A product is listed, but fewer of the reads that could"
                + " hold it do so than a call needs (--read-min-fraction): neither positive nor negative"),
                State.MINORITY.description());
        // Two minority products in one cell: said of each.
        ReportRow second = product("its", 575).row().withSource(new ReportRow.Source.Assembly(true,
                new ReportRow.Source.Reads(0, 12, "0%", true)));
        Cell two = HtmlReport.cell("its", List.of(minority, new Product(second, 20, 20, null)), SIZES, null, null, 0.3);
        assertEquals("Minority products: each is held by under 30% (--read-min-fraction) of the reads that could"
                + " hold it. Neither positive nor negative.", two.note());
        assertEquals(State.MINORITY, two.state());
        // Beside a product that counts, the sample is positive as before; the minority product is one more.
        Cell both = HtmlReport.cell("its", List.of(minority, product("its", 520), product("its", 436)), SIZES, null,
                null);
        assertEquals(State.TARGET, both.state());
        assertEquals(List.of(436), both.sizes());
    }

    @Test
    void aProductWithoutItsProbeDoesNotMakeItsAssayPositive() {
        // A product of the target size whose probe has no accepted site in it: listed, but the cell is not positive,
        // and says why.
        ReportRow without = product("its", 436).row().withProbe(new ReportRow.Probe("its-P", 150, 169, 3, 20, 41.3,
                false));
        Product notDetected = new Product(without, 20, 20, ca.canada.inspection.pcr.ExpectedSizes.Label.TARGET);
        Cell cell = HtmlReport.cell("its", List.of(notDetected), SIZES, null, null);
        // A state of its own: not "No product" beside a product. Negative all the same.
        assertEquals(State.NOT_DETECTED, cell.state());
        assertEquals(ca.canada.inspection.pcr.AssayVerdict.Kind.Group.NEGATIVE, cell.state().kind().group());
        assertTrue(cell.sizes().isEmpty());
        // The cell shows the product's size beside its mark (it read "+1", with no size), to a screen reader too.
        String chip = HtmlReport.chip("s1", "its", cell);
        assertTrue(chip.contains(">\u2298 436<"), chip);
        assertTrue(chip.contains("aria-label=\"s1 · its: Probe not detected \u2298 436."), chip);
        assertTrue(!chip.contains("<sup>"), chip);
        assertEquals(HtmlReport.NOT_DETECTED, cell.note());
        assertEquals(1, cell.products().size());
        assertEquals("its-P (not detected)", notDetected.probeName());
        assertEquals("3", notDetected.probeMismatches());
        // With a product the probe detects, the sample is positive as before.
        Cell both = HtmlReport.cell("its", List.of(notDetected, product("its", 436)), SIZES, null, null);
        assertEquals(State.TARGET, both.state());
        assertEquals("", both.note());
        // A probe without a site in the product has no mismatches to give.
        Product nowhere = new Product(without.withProbe(ReportRow.Probe.notDetected("its-P")), 20, 20, null);
        assertEquals("", nowhere.probeMismatches());
        // The sizes the cell shows are those of the products that decide it: not that of one its probe does not
        // detect (an assay that declares no size showed "100/250" for a detected 100 bp and an undetected 250).
        Product small = new Product(TestRows.row("S", "plain", 11, 110, "c1", ""), 0, 0, null);
        Product large = new Product(TestRows.row("S", "plain", 11, 260, "c1", "")
                .withProbe(ReportRow.Probe.notDetected("plain-P")), 0, 0, null);
        Cell mixed = HtmlReport.cell("plain", List.of(small, large), ca.canada.inspection.pcr.ExpectedSizes.NONE,
                null, null);
        assertEquals(State.AMPLIFIED, mixed.state());
        assertEquals(List.of(100), mixed.sizes());
    }

    /** A product of the forward primer of {@code assay} alone, binding in both directions. */
    private static Product ofOnePrimer(String assay, int size) {
        return new Product(TestRows.of("S", assay, 11, 10 + size, size, "c1", "", assay + "-F", assay + "-F", 0, 0, 0,
                0, '+', null, 0, 0), 0, 0, SIZES.label(assay, size));
    }

    @Test
    void aProductOfOnePrimerAloneDoesNotMakeItsAssayPositive() {
        // One primer binding in both directions makes a product of the target size: listed, with "one-primer" in
        // its row; it read "Target size", a positive, beside the reason why the assay's own pair gave no product.
        Product alone = ofOnePrimer("its", 436);
        assertEquals(ReportRow.Pairing.ONE_PRIMER, alone.row().pairing());
        assertFalse(alone.row().counted(), "it does not count for its assay");

        Cell cell = HtmlReport.cell("its", List.of(alone), SIZES, null, null);

        assertEquals(State.ONE_PRIMER, cell.state());
        assertEquals(ca.canada.inspection.pcr.AssayVerdict.Kind.Group.OTHER_SIZE, cell.state().kind().group());
        assertFalse(cell.state().kind().isPositive());
        assertEquals(HtmlReport.ONE_PRIMER, cell.note());
        // Its size is shown beside the mark, as that of a product its probe does not detect is.
        assertEquals(List.of(436), cell.shownSizes());
        String chip = HtmlReport.chip("s1", "its", cell);
        assertTrue(chip.contains("class=\"chip one_primer\"") && chip.contains(">\u2460 436<"), chip);
        assertTrue(chip.contains("aria-label=\"s1 · its: One primer alone \u2460 436."), chip);
        assertTrue(!chip.contains("<sup>"), chip);

        // Beside a product of the assay's pair, the pair's products decide: one of an unexpected size is not made
        // a positive by a product of one primer alone that happens to have the target's.
        Cell both = HtmlReport.cell("its", List.of(alone, product("its", 90)), SIZES, null, null);
        assertEquals(State.UNEXPECTED, both.state());
        assertEquals(List.of(90), both.sizes());
        assertTrue(HtmlReport.chip("s1", "its", both).contains("<sup>+1</sup>"), "the other product stays in sight");
        Cell positive = HtmlReport.cell("its", List.of(ofOnePrimer("its", 90), product("its", 436)), SIZES, null, null);
        assertEquals(State.TARGET, positive.state());
        assertEquals("", positive.note());
        // An assay that declares no size: the same.
        assertEquals(State.ONE_PRIMER, HtmlReport.cell("plain", List.of(ofOnePrimer("plain", 200)), SIZES, null, null)
                .state());
    }

    /** The product {@code kept} lists, as {@code assay} of its reaction makes it too: its own row, and the row kept. */
    private static Products.Shared sharedBy(String assay, Product kept) {
        ReportRow row = kept.row();
        boolean alone = row.pairing() == ReportRow.Pairing.ONE_PRIMER;
        return new Products.Shared(TestRows.of("S", assay, row.start(), row.end(), row.size(), row.contig(), "",
                assay + "-F", assay + (alone ? "-F" : "-R"), 0, 0, 0, 0, '+', null, 0, 0), row);
    }


    @Test
    void anAssayWhoseProductIsListedUnderAnotherOfItsReactionIsJudgedOnThatProductByItsOwnSizes() {
        // Two assays of one reaction (mix=) with the same primers: the product is listed once, under the first.
        // The second showed "No product", a negative, for an assay that amplified.
        Product kept = product("its", 436);
        Product itsAlone = product("its", 300);
        List<Product> products = List.of(kept, itsAlone);
        Map<String, Map<String, List<Products.Shared>>> listedUnder = Map.of("S", Map.of(
                "plain", List.of(sharedBy("plain", kept)), "big", List.of(sharedBy("big", kept))));
        ExpectedSizes sizes = ExpectedSizes.fromHeaders(Map.of("its-F", "size=434 other=575", "big-F", "size=900"));

        ReportGrid grid = ReportGrid.of(products, List.of("S", "T"), List.of("its", "plain", "big"), sizes, List.of(),
                List.of(), listedUnder);

        Cell first = grid.cells().get("S").get("its");
        assertEquals(State.TARGET, first.state());
        assertEquals("", first.note());
        assertEquals(2, first.products().size());
        // By its own declared sizes, not the first assay's: one that declares none amplified, one that declares
        // another size has a product of an unexpected size. Copied from the first assay's cell, both read
        // "Target size".
        Cell undeclared = grid.cells().get("S").get("plain");
        assertEquals(State.AMPLIFIED, undeclared.state());
        Cell other = grid.cells().get("S").get("big");
        assertEquals(State.UNEXPECTED, other.state());
        assertEquals(List.of(436), other.sizes());
        // Only the product they make, not another product of the first assay; as they make it, with their primers.
        assertEquals(List.of("plain 436 plain-F plain-R"), undeclared.products().stream().map(product ->
                product.assay() + " " + product.size() + " " + product.row().forwardPrimer() + " "
                        + product.row().reversePrimer()).toList());
        // Where it is, in a few words: the page says once why (each cell saying it, the page of a large run was
        // several times as large).
        assertEquals("Reported under its.", undeclared.note());
        // A click on a cell lists the rows of its assay and the rows that say they are its assay's too: the row
        // kept says so, and no other row of the first assay.
        assertEquals(Map.of(kept, List.of("big", "plain")), grid.alsoOf());
        assertTrue(grid.alsoOf().keySet().iterator().next() == kept);
        String chip = HtmlReport.chip("S", "plain", undeclared);
        assertTrue(chip.contains("data-s=\"S\" data-a=\"plain\"") && chip.contains("aria-label=\"S · plain: Amplified"),
                chip);
        // A sample without the product, and a grid made without what is shared: each cell its own.
        assertEquals(State.NONE, grid.cells().get("T").get("plain").state());
        assertEquals(1, grid.total(State.TARGET));
        assertEquals(1, grid.total(State.AMPLIFIED));
        assertEquals(1, grid.total(State.UNEXPECTED));
        ReportGrid plain = ReportGrid.of(products, List.of("S", "T"), List.of("its", "plain"), sizes, List.of(), List.of());
        assertEquals(State.NONE, plain.cells().get("S").get("plain").state());
        assertEquals(Map.of(), plain.alsoOf());

        // Its own product decides its cell, and a product more is listed elsewhere: said after what the cell
        // says, not as what decides it (the note started "Reported under", and a click hid the assay's own row).
        Product own = new Product(TestRows.row("S", "big", 2011, 2910, "c1", ""), 0, 0, sizes.label("big", 900));
        ReportGrid both = ReportGrid.of(List.of(kept, own), List.of("S"), List.of("its", "plain", "big"), sizes,
                List.of(), List.of(), listedUnder);
        Cell decidedByItsOwn = both.cells().get("S").get("big");
        assertEquals(2, decidedByItsOwn.products().size());
        assertEquals(State.TARGET, decidedByItsOwn.state());
        assertEquals("1 more product is reported under its.", decidedByItsOwn.note());
        assertTrue(HtmlReport.chip("S", "big", decidedByItsOwn).contains("data-a=\"big\""));
        // With a note of its own, that one first.
        Cell aloneAndShared = ReportGrid.of(List.of(kept, ofOnePrimer("plain", 200)), List.of("S"), List.of("its", "plain"),
                sizes, List.of(), List.of(), listedUnder).cells().get("S").get("plain");
        assertEquals(State.AMPLIFIED, aloneAndShared.state());
        assertEquals("1 more product is reported under its.", aloneAndShared.note());
        // A product the list does not hold (it lists no row of the kind), and one listed under the assay's own
        // name, add nothing to its cell.
        ReportGrid none = ReportGrid.of(List.of(kept), List.of("S"), List.of("its", "plain"), sizes, List.of(),
                List.of(), Map.of("S", Map.of("plain", List.of(sharedBy("plain", product("its", 999))),
                        "its", List.of(sharedBy("its", kept)))));
        assertEquals(State.NONE, none.cells().get("S").get("plain").state());
        assertEquals("", none.cells().get("S").get("its").note());
        assertEquals(Map.of(), none.alsoOf());
        // Two products shared with one assay: both in the cell, the assay named once. Shared with two assays:
        // both named, and each row says whose it is too.
        Product keptToo = product("its", 575);
        Cell two = ReportGrid.of(List.of(kept, keptToo), List.of("S"), List.of("its", "plain"), sizes, List.of(),
                List.of(), Map.of("S", Map.of("plain", List.of(sharedBy("plain", kept), sharedBy("plain", keptToo)))))
                .cells().get("S").get("plain");
        assertEquals(2, two.products().size());
        assertEquals("Reported under its.", two.note());
        Product ofBig = product("big", 700);
        ReportGrid twoAssays = ReportGrid.of(List.of(kept, ofBig), List.of("S"), List.of("its", "plain", "big"), sizes,
                List.of(), List.of(), Map.of("S", Map.of("plain", List.of(sharedBy("plain", kept), sharedBy("plain", ofBig)))));
        // In the order of their names, joined by a word that no name holds a blank to be taken for.
        assertEquals("Reported under big and its.", twoAssays.cells().get("S").get("plain").note());
        // With a product of its own, how many are elsewhere: one, or several.
        assertEquals("2 more products are reported under big and its.", ReportGrid.of(List.of(kept, ofBig,
                new Product(TestRows.row("S", "plain", 5011, 5110, "c1", ""), 0, 0, null)), List.of("S"),
                List.of("its", "plain", "big"), sizes, List.of(), List.of(), Map.of("S", Map.of("plain",
                        List.of(sharedBy("plain", kept), sharedBy("plain", ofBig))))).cells().get("S").get("plain").note());
        assertEquals(List.of("plain"), twoAssays.alsoOf().get(ofBig));

        // A product of one primer alone that two assays share: the same for the second, not "No product".
        Product alone = ofOnePrimer("its", 250);
        ReportGrid sharedAlone = ReportGrid.of(List.of(alone), List.of("S"), List.of("its", "plain"), sizes, List.of(),
                List.of(), Map.of("S", Map.of("plain", List.of(sharedBy("plain", alone)))));
        assertEquals(State.ONE_PRIMER, sharedAlone.cells().get("S").get("its").state());
        Cell second = sharedAlone.cells().get("S").get("plain");
        assertEquals(State.ONE_PRIMER, second.state());
        assertEquals("Reported under its. " + HtmlReport.ONE_PRIMER, second.note());
        // With a product of one primer alone under its own name too: what the cell says first, then where the
        // other product is.
        Cell twoAlone = ReportGrid.of(List.of(alone, ofOnePrimer("plain", 200)), List.of("S"), List.of("its", "plain"),
                sizes, List.of(), List.of(), Map.of("S", Map.of("plain", List.of(sharedBy("plain", alone)))))
                .cells().get("S").get("plain");
        assertEquals(State.ONE_PRIMER, twoAlone.state());
        assertEquals(List.of(200, 250), twoAlone.shownSizes());
        assertEquals(HtmlReport.ONE_PRIMER + " 1 more product is reported under its.", twoAlone.note());
        // It is listed once whatever the assays' probes: what the second assay's own probe says of it decides
        // its cell, not the probe of the assay it is listed under (it read "One primer alone" for an assay whose
        // probe has no site in the product, beside the reason saying so).
        Products.Shared silent = new Products.Shared(sharedBy("plain", alone).own()
                .withProbe(ReportRow.Probe.notDetected("plain-P")), alone.row());
        Cell notDetected = ReportGrid.of(List.of(alone), List.of("S"), List.of("its", "plain"), sizes, List.of(),
                List.of(), Map.of("S", Map.of("plain", List.of(silent)))).cells().get("S").get("plain");
        assertEquals(State.NOT_DETECTED, notDetected.state());
        assertEquals("Reported under its. " + HtmlReport.NOT_DETECTED
                + HtmlReport.NOT_DETECTED_ONE_PRIMER, notDetected.note());
        // The reads that hold the row listed are those of the molecule: a minority there is one here.
        Product few = new Product(kept.row().calledFrom(new ReportRow.Source.Reads(3, 12, "25%", true), "reads"), 0, 0,
                ExpectedSizes.Label.TARGET);
        Cell minority = ReportGrid.of(List.of(few), List.of("S"), List.of("its", "plain"), sizes, List.of(), List.of(),
                Map.of("S", Map.of("plain", List.of(sharedBy("plain", few))))).cells().get("S").get("plain");
        assertEquals(State.MINORITY, minority.state());
    }

    @Test
    void aSharedRowSaysWhoseItIsTooAndTheCellsSayWhyOnce() throws IOException {
        // A click on the cell of an assay lists the rows of another assay that are its own too, under the other
        // assay's name and with its size check: the row says whose else it is.
        assertEquals("", HtmlReport.alsoTag(null));
        assertEquals("", HtmlReport.alsoTag(List.of()));
        assertTrue(HtmlReport.alsoTag(List.of("b")).endsWith("\">also b</span>"), HtmlReport.alsoTag(List.of("b")));
        String many = HtmlReport.alsoTag(List.of("b", "c", "d", "e<", "f"));
        assertTrue(many.endsWith("\">also b, c, d +2</span>") && many.contains("of b, c, d, e&lt;, f make too"), many);

        Product kept = product("its", 436);
        Path report = Files.writeString(dir.resolve("report.tsv"), "");
        String page = Files.readString(HtmlReport.write(new HtmlReport.Input(report, List.of(kept.row()), List.of("S"),
                java.util.Set.of(), PrimerPanel.of(PRIMERS.stream().collect(java.util.stream.Collectors.toMap(id -> id,
                        id -> "ACGTACGTACGTACGTACGT"))), List.of(),
                new RunDetails("2026-11-30 12:00", "9.9.9", List.of()), List.of(), List.of(), List.of(),
                Map.of("S", Map.of("plain", List.of(sharedBy("plain", kept)))))));
        assertTrue(page.contains("<tr data-s=\"S\" data-a=\"its\" data-also=\"[&quot;plain&quot;]\"><td>S</td><td>its <span"
                + " class=\"tag\" title=\"The same product, which the primers of plain make too: listed once, under"
                + " this assay\">also plain</span></td>"), "the row's tag");
        // The cell says where, the page says why, once; a page without such a cell does not.
        assertEquals(1, count(page, "assays of one reaction (mix=) whose primers make the same product have it listed"));
        assertTrue(page.contains("S · plain: Amplified&#10;436 bp&#10;Reported under its.\""), "the cell's hover text");
        String plain = Files.readString(HtmlReport.write(new HtmlReport.Input(report, List.of(kept.row()), List.of("S"),
                java.util.Set.of(), PrimerPanel.of(Map.of("its-F", "ACGTACGTACGTACGTACGT", "its-R",
                        "ACGTACGTACGTACGTACGT")), List.of(), new RunDetails("2026-11-30 12:00", "9.9.9", List.of()),
                List.of(), List.of())));
        assertEquals(0, count(plain, "have it listed once") + count(plain, " data-also=") + count(plain, ">also "));
    }

    @Test
    void aCellOfManyProductsListsTheFirstInItsHoverTextAndSaysHowManyMore() {
        // A contig of repeats gives one assay thousands of products: each cell that shares them had them all in
        // its hover text, a megabyte a cell.
        List<Product> products = new java.util.ArrayList<>();
        for (int i = 0; i < HtmlReport.MAX_TIP_PRODUCTS + 5; i++) {
            products.add(new Product(TestRows.row("S", "plain", 1 + 1_000 * i, 200 + 1_000 * i + i, "c1", ""), 0, 0, null));
        }
        String chip = HtmlReport.chip("S", "plain", HtmlReport.cell("plain", products, SIZES, null, null));
        assertEquals(HtmlReport.MAX_TIP_PRODUCTS, count(chip, " bp&#10;") + count(chip, " bp\""), chip);
        assertTrue(chip.contains("&#10;and 5 more: click the cell to list them\""), chip);
        String few = HtmlReport.chip("S", "plain", HtmlReport.cell("plain", products.subList(0, HtmlReport.MAX_TIP_PRODUCTS),
                SIZES, null, null));
        assertFalse(few.contains(" more: click"), few);
    }

    @Test
    void aProductOfOnePrimerAloneThatItsProbeDoesNotDetectIsNotDetected() {
        // A reaction shows nothing of it: negative, as a product of the pair without its probe is, and as before
        // products of one primer alone had a state of their own.
        Product silent = new Product(ofOnePrimer("its", 436).row().withProbe(ReportRow.Probe.notDetected("its-P")), 0, 0,
                ExpectedSizes.Label.TARGET);
        Cell cell = HtmlReport.cell("its", List.of(silent), SIZES, null, null);
        assertEquals(State.NOT_DETECTED, cell.state());
        assertEquals(HtmlReport.NOT_DETECTED + HtmlReport.NOT_DETECTED_ONE_PRIMER, cell.note());
        assertEquals(List.of(436), cell.shownSizes());
        // One its probe detects is "One primer alone": a reaction would show it.
        Product seen = new Product(ofOnePrimer("its", 436).row().withProbe(new ReportRow.Probe("its-P", 150, 169, 0,
                20, 61.0, true)), 0, 0, ExpectedSizes.Label.TARGET);
        assertEquals(State.ONE_PRIMER, HtmlReport.cell("its", List.of(seen), SIZES, null, null).state());
        // Beside a product of the pair that its probe does not detect, the pair's product decides, and its size
        // alone is shown: the other is an extra (it showed "90/436", both as not detected).
        Product pairSilent = new Product(product("its", 436).row().withProbe(ReportRow.Probe.notDetected("its-P")), 0, 0,
                ExpectedSizes.Label.TARGET);
        Product extra = new Product(ofOnePrimer("its", 90).row().withProbe(new ReportRow.Probe("its-P", 30, 49, 0, 20,
                61.0, true)), 0, 0, ExpectedSizes.Label.UNEXPECTED);
        Cell mixed = HtmlReport.cell("its", List.of(pairSilent, extra), SIZES, null, null);
        assertEquals(State.NOT_DETECTED, mixed.state());
        assertEquals(HtmlReport.NOT_DETECTED, mixed.note());
        assertEquals(List.of(436), mixed.shownSizes());
        String chip = HtmlReport.chip("s1", "its", mixed);
        assertTrue(chip.contains(">\u2298 436<sup>+1</sup><"), chip);
        // Two of one primer alone, one that the probe detects and one that it does not: "One primer alone" for the
        // first, and its size alone (it showed both, the second as if a reaction would show it).
        Product seenToo = new Product(ofOnePrimer("its", 260).row().withProbe(new ReportRow.Probe("its-P", 150, 169, 0,
                20, 61.0, true)), 0, 0, ExpectedSizes.Label.UNEXPECTED);
        Cell seenAndSilent = HtmlReport.cell("its", List.of(seenToo, silent), SIZES, null, null);
        assertEquals(State.ONE_PRIMER, seenAndSilent.state());
        assertEquals(List.of(260), seenAndSilent.shownSizes());
        // Where the primers of its pair point off contig ends, that state, with both notes: a product of the
        // pair could span the contigs, and the cell says what was found as it is.
        ca.canada.inspection.pcr.SplitAcrossContigs.Split split = new ca.canada.inspection.pcr.SplitAcrossContigs.Split(
                "S", "its", ca.canada.inspection.pcr.TestHits.plusHit("its-F", "c3", 981), 0,
                ca.canada.inspection.pcr.TestHits.minusHit("its-R", "c4", 20), 0, 100, false, false);
        Cell atEnds = HtmlReport.cell("its", List.of(seen), SIZES, null, split);
        assertEquals(State.ACROSS_ENDS, atEnds.state());
        assertTrue(atEnds.note().startsWith(HtmlReport.ONE_PRIMER + HtmlReport.OF_THE_PAIR + "No product, but"),
                atEnds.note());
        // Two that their probe does not detect, one of the pair: the pair's size alone.
        Product extraSilent = new Product(ofOnePrimer("its", 90).row().withProbe(ReportRow.Probe.notDetected("its-P")),
                0, 0, ExpectedSizes.Label.UNEXPECTED);
        assertEquals(List.of(436), HtmlReport.cell("its", List.of(pairSilent, extraSilent), SIZES, null, null)
                .shownSizes());
        // One primer alone, where the reads say more of the assay's own product: that state, with both notes.
        Finding finding = finding(Status.WEAK_READ_SUPPORT, 500);
        Cell withReads = HtmlReport.cell("its", List.of(seen), SIZES, finding, null);
        assertTrue(withReads.state() != State.ONE_PRIMER && withReads.note().startsWith(HtmlReport.ONE_PRIMER
                + HtmlReport.OF_THE_PAIR), withReads.state() + " " + withReads.note());
        Cell silentWithReads = HtmlReport.cell("its", List.of(silent), SIZES, finding, null);
        assertTrue(silentWithReads.state() == withReads.state() && silentWithReads.note().startsWith(
                HtmlReport.NOT_DETECTED + HtmlReport.NOT_DETECTED_ONE_PRIMER + " "), silentWithReads.note());
        // In a minority of the reads, and a product of one primer alone: one primer alone, which says what it is;
        // beside a minority product of the pair, the pair's is the one shown.
        Product fewAlone = new Product(ofOnePrimer("its", 90).row().calledFrom(new ReportRow.Source.Reads(3, 12, "25%",
                true), "reads"), 0, 0, ExpectedSizes.Label.UNEXPECTED);
        assertEquals(State.ONE_PRIMER, HtmlReport.cell("its", List.of(fewAlone), SIZES, null, null).state());
        Product fewPair = new Product(product("its", 436).row().calledFrom(new ReportRow.Source.Reads(3, 12, "25%",
                true), "reads"), 0, 0, ExpectedSizes.Label.TARGET);
        Cell fewBoth = HtmlReport.cell("its", List.of(fewPair, fewAlone), SIZES, null, null);
        assertEquals(State.MINORITY, fewBoth.state());
        assertEquals(List.of(436), fewBoth.sizes());
        // Whatever else is beside it: a product its probe does not detect, a product of one primer alone.
        Product silentOther = new Product(product("its", 520).row().withProbe(ReportRow.Probe.notDetected("its-P")), 0,
                0, ExpectedSizes.Label.UNEXPECTED);
        Cell fewAmongOthers = HtmlReport.cell("its", List.of(fewPair, silentOther, extra, fewAlone), SIZES, null, null);
        assertEquals(State.MINORITY, fewAmongOthers.state());
        assertEquals(List.of(436), fewAmongOthers.sizes());
    }

    private static Product product(String assay, int size) {
        return new Product(TestRows.row("S", assay, 11, 10 + size, "c1", ""), 0, 0, SIZES.label(assay, size));
    }

    private static Finding finding(Status status, int checkable) {
        return new Finding("S", "its", status, Assembly.SPLIT_ACROSS_CONTIGS, new ReadsWithOligo(5, 5, 0), checkable,
                "complete amplicon in 3 of 17 informative read(s) (18%), size(s) 434 bp", "");
    }

    private static String row(String sample, String assay, int size, String contig, String description) {
        return String.join("\t", sample, assay, "11-" + (10 + size), String.valueOf(size), contig, description,
                assay + "-F", assay + "-R", "0", "1", "0", "0", "+");
    }

    @Test
    void targetSizeMakesTheSamplePositiveWhateverElseAmplifies() {
        Cell cell = HtmlReport.cell("its", List.of(product("its", 300), product("its", 436)), SIZES, null, null);

        assertEquals(State.TARGET, cell.state());
        assertEquals(List.of(436), cell.sizes(), "the size shown is the target product's");
        assertEquals(2, cell.products().size(), "the other product stays listed");
    }

    @Test
    void productOfAnotherSizeIsNotCalledPositiveButIsShown() {
        assertEquals(State.OTHER, HtmlReport.cell("its", List.of(product("its", 575), product("its", 90)), SIZES, null, null).state());

        Cell unexpected = HtmlReport.cell("its", List.of(product("its", 90), product("its", 1200)), SIZES, null, null);
        assertEquals(State.UNEXPECTED, unexpected.state());
        assertEquals(List.of(90, 1200), unexpected.sizes());
    }

    @Test
    void assayWithoutDeclaredSizeIsAmplifiedNotJudged() {
        Cell cell = HtmlReport.cell("plain", List.of(product("plain", 200)), SIZES, null, null);

        assertEquals(State.AMPLIFIED, cell.state());
        assertEquals(List.of(200), cell.sizes());
    }

    @Test
    void noProductIsReadFromTheFastqDiagnostics() {
        assertEquals(State.NONE, HtmlReport.cell("its", List.of(), SIZES, null, null).state());

        Cell weak = HtmlReport.cell("its", List.of(), SIZES, finding(Status.WEAK_READ_SUPPORT, 500), null);
        assertEquals(State.INCONCLUSIVE, weak.state());
        assertTrue(weak.note().contains("3 of 17 informative read(s)"), weak.note());

        // Reads could hold 300 bp at most; the declared product starts at 424 bp: not checkable.
        Cell tooLong = HtmlReport.cell("its", List.of(), SIZES, finding(Status.NOT_IN_READS, 300), null);
        assertEquals(State.UNCHECKED, tooLong.state());
        assertTrue(tooLong.note().contains("target 424-444 bp") && tooLong.note().contains("300 bp"), tooLong.note());

        // Reads long enough to have shown it, or no declared size to compare with: a plain negative.
        assertEquals(State.NONE, HtmlReport.cell("its", List.of(), SIZES, finding(Status.NOT_IN_READS, 500), null).state());
        assertEquals(State.NONE, HtmlReport.cell("plain", List.of(), SIZES, finding(Status.NOT_IN_READS, 100), null).state());
        assertEquals(State.NONE, HtmlReport.cell("its", List.of(), SIZES, finding(Status.PARTIAL_BAIT, 100), null).state());
    }

    @Test
    void negativeAfterReadExtensionIsNoLongerNotCheckable() {
        // Reads could hold 300 bp at most and the declared product starts at 424 bp, but the
        // reads were extended and did not join the primers: a negative, with the reason.
        Cell cell = HtmlReport.cell("its", List.of(), SIZES, new Finding("S", "its", Status.NOT_CLOSED_BY_EXTENSION,
                Assembly.SPLIT_ACROSS_CONTIGS, new ReadsWithOligo(19, 7, 0), 300,
                "no complete amplicon in the reads, which could hold amplicons up to 300 bp; extending 19"
                        + " forward-seeded and 7 reverse-seeded read(s) through the reads baited in rounds, by up to 2000 bases"
                        + " each way, gave no product held by at least 2 extended reads seeded from one primer", ""), null);

        assertEquals(State.NONE, cell.state());
        assertTrue(cell.note().startsWith("Both primers are in the reads: no complete amplicon in the reads"),
                cell.note());
    }

    @Test
    void productTheReadPairsDoNotConfirmIsNotShownAsAPlainNegative() throws IOException {
        Finding withheld = new Finding("S", "its", Status.EXTENSION_THROUGH_UNRESOLVED_REPEAT,
                Assembly.SPLIT_ACROSS_CONTIGS, new ReadsWithOligo(50, 50, 0), 300, "extended reads hold a product of"
                + " 434 bp (40 of 50 forward-seeded and 38 of 50 reverse-seeded reads), not reported: bases 100-400 are"
                + " a repeat with another copy in the sample", "");

        Cell cell = HtmlReport.cell("its", List.of(), SIZES, withheld, null);
        assertEquals(State.UNCONFIRMED, cell.state());
        assertTrue(cell.note().startsWith("Not reported: extended reads hold a product of 434 bp"), cell.note());
        assertEquals(State.UNCONFIRMED, HtmlReport.cell("its", List.of(), SIZES, new Finding("S", "its",
                Status.EXTENSION_NOT_SUPPORTED_BY_PAIRS, Assembly.NOT_ASSEMBLED, new ReadsWithOligo(5, 5, 0), 300,
                "x", ""), null).state());

        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER));
        String page = Files.readString(write(tsv, List.of("S"), Set.of("S"), panel(PRIMERS, SIZES),
                List.of(withheld), DETAILS));
        assertTrue(page.contains("class=\"chip unconfirmed\""));
        assertTrue(page.contains("not confirmed by read pairs, not reported"), "its own summary tile");
        // Listed with the reads under the mark of its grid cell, not the "?" of "seen in too few reads".
        assertTrue(page.contains("<span class=\"chip unconfirmed\" role=\"img\" aria-label=\"Not confirmed by read"
                + " pairs\">\u21c4</span> not reported"), "listed with the reads");
    }

    @Test
    void productCalledByExtensionIsShownAsCalledFromReads() throws IOException {
        String description = "FASTQ read-extension call: no read holds the product; 142 of 150 forward-seeded and"
                + " 145 of 150 reverse-seeded reads, extended through the reads baited in rounds (k=31), hold it";
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER,
                row("long", "its", 434, "extended_read_3", description)));
        Finding called = new Finding("long", "its", Status.CALLED_BY_EXTENSION, Assembly.SPLIT_ACROSS_CONTIGS,
                new ReadsWithOligo(6134, 5424, 0), 300, "no complete amplicon in the reads, which could hold amplicons"
                + " up to 300 bp; reads extended through the reads baited in rounds hold a product of 434 bp (142 of 150"
                + " forward-seeded and 145 of 150 reverse-seeded reads)", "");
        Finding notClosed = new Finding("short", "its", Status.NOT_CLOSED_BY_EXTENSION, Assembly.NOT_ASSEMBLED,
                new ReadsWithOligo(19, 7, 0), 144, "gave no product held by at least 2 extended reads seeded from one primer", "");

        String page = Files.readString(write(tsv, List.of("long", "short"), Set.of("long", "short"),
                panel(PRIMERS, SIZES), List.of(called, notClosed), DETAILS));

        assertTrue(page.contains("434 bp (target), from extended reads"), "the grid tooltip says where it comes from");
        assertTrue(page.contains("<span class=\"tag\">reads</span> extended (142 of 150 forward-seeded, 145 of 150"
                + " reverse-seeded)"), "the amplicon table shows the support");
        assertTrue(page.contains("<span class=\"n\">1</span> of 2 samples positive at the target size"));
        assertTrue(page.contains("<span class=\"tag\">reads</span> reported"), "listed with the read-level evidence");
        assertTrue(page.contains("1 negative has both primers in the reads, but no read holds a complete amplicon and"
                + " extending the reads"));
        assertFalse(page.contains("class=\"chip unchecked\""),
                "nothing is left as not checkable once the reads were extended");
    }

    @Test
    void anAssayWhoseExtendedReadsLoopInARepeatIsCountedWithTheReadEvidence() throws IOException {
        // Its cell is "not checkable from reads", whose explanation spoke only of products too long for the reads;
        // and the read-level section left it out.
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER));
        Finding repeat = new Finding("rep", "its", Status.EXTENSION_IN_TANDEM_REPEAT, Assembly.NOT_ASSEMBLED,
                new ReadsWithOligo(40, 38, 0), 300, "extended reads loop in (CAG)n", "");

        String page = Files.readString(write(tsv, List.of("rep"), Set.of("rep"), panel(PRIMERS, SIZES),
                List.of(repeat), DETAILS));

        assertTrue(page.contains("class=\"chip unchecked\""), "neither positive nor negative");
        assertTrue(page.contains("or the extended reads loop in a tandem repeat on the way to it"), page);
        assertTrue(page.contains("1 assay is neither positive nor negative: the reads extended from the primers loop"
                + " in a tandem repeat"), "listed with the read-level evidence");
    }

    @Test
    void writesASelfContainedPageNextToTheReportWithEverySampleAndRow() throws IOException {
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER,
                row("pos", "its", 434, "contig_1,len=900,cov=5.0", ""),
                row("pos", "its", 300, "contig_2", ""),
                row("fromReads", "its", 575, "read_7", "FASTQ read-level call: complete amplicon in 15 of 24"
                        + " informative read(s) (63%), not in the mini-assembly; representative read r7"),
                row("pos", "plain", 200, "contig_3", "")));
        RunDetails details = new RunDetails("2026-11-10 12:00", "9.9.9",
                List.of(new RunDetails.Setting("Primer mismatches (-m)", "1")));

        Path html = write(tsv, List.of("pos", "fromReads", "neg <b>&\"x\""), Set.of("fromReads"),
                panel(PRIMERS, SIZES), List.of(), details);

        assertEquals(dir.resolve("report.html"), html);
        String page = Files.readString(html);
        assertTrue(page.startsWith("<!DOCTYPE html>"));
        assertFalse(page.contains("http://") || page.contains("https://") || page.contains(" src="),
                "no network, no external file");
        assertTrue(page.contains("2026-11-10 12:00 · version 9.9.9 · report.tsv"));

        // Every sample has a grid row, the negative one included, with its name escaped.
        assertEquals(3, count(page, "<tr data-sample="));
        assertTrue(page.contains("neg &lt;b&gt;&amp;&quot;x&quot;"));
        assertFalse(page.contains("<b>&"));
        // Both assays are columns; expansions of a degenerate primer are one assay.
        assertEquals(1, count(page, "<span class=\"an\">plain</span>"));
        assertEquals(1, count(page, "<span class=\"an\">its</span>"));

        // Grid cells: target (with the unexpected product kept as +1), other from reads, amplified.
        assertTrue(page.contains("class=\"chip target\"") && page.contains("✓ 434<sup>+1</sup>"), "target cell");
        assertTrue(page.contains("class=\"chip other\"") && page.contains("≈ 575<span class=\"dot\""), "other cell");
        assertTrue(page.contains("class=\"chip amplified\"") && page.contains(">200</button>"), "amplified cell");
        // All four TSV rows are in the detail table, labelled; nothing is dropped.
        assertEquals(4, count(page, "<tr data-s="));
        assertTrue(page.contains("! unexpected</span>"));
        assertTrue(page.contains("<span class=\"tag\">reads</span> (15 of 24, 63%)"));
        assertTrue(page.contains(">contig_1</td>"), "long Tadpole contig names are shortened");
        assertTrue(page.contains("<h3>its</h3>\n<p class=\"decl\">target 424-444 bp; other 565-585 bp</p>"));
        assertTrue(page.contains("<span class=\"n\">1</span> of 3 samples positive at the target size"));
        assertTrue(page.contains("<dt>Primer mismatches (-m)</dt><dd>1</dd>"));
    }

    @Test
    void aProductWhosePrimerBindsOnlyPartlyIsMarkedAndItsBindingGiven() throws IOException {
        String header = HEADER + "\tForward5PrimeUnaligned\tReverse5PrimeUnaligned";
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(header,
                // Target size, but each primer is held by its last 9 bases: the state rests on that product.
                row("weak", "its", 430, "c1", "") + "\t8\t8",
                // The same weak product next to one whose primers bind in full: the state does not rest on it.
                row("mixed", "its", 430, "c1", "") + "\t8\t8",
                row("mixed", "its", 434, "c2", "") + "\t0\t0",
                row("clean", "its", 434, "c1", "") + "\t0\t0"));
        PrimerPanel primers = PrimerPanel.of(Map.of("its-F", "ACGTACGTACGTACGTA", "its-R", "ACGTACGTACGTACGTA"));

        String page = Files.readString(write(tsv, List.of("weak", "mixed", "clean"), Set.of(),
                PrimerPanel.of(primers.sequences(), SIZES), List.of(), DETAILS));

        String mark = "<span class=\"part\" role=\"img\" aria-label=\"A primer binds only partly (5′ bases unpaired)\">\u25d0</span>";
        assertEquals(1, count(page, mark), "only the cell whose every target product is weakly bound is marked");
        assertTrue(page.contains("data-s=\"weak\" data-a=\"its\" aria-label=\"weak · its: Target size ✓ 430\">✓ 430"
                + mark), "the weak cell carries the mark, and is read out as which cell it is");
        // The tooltip and the table say how much of each primer pairs, of its length.
        assertTrue(page.contains("430 bp (target); forward primer 9 of 17 bases, reverse primer 9 of 17 bases"));
        assertTrue(page.contains("<th class=\"num\" title=\"Bases at the 5' end of each primer that do not pair with"
                + " the template, forward / reverse; the mismatch columns do not count them\">5′ unpaired F/R</th>"));
        assertEquals(2, count(page, "<span class=\"part\">\u25d0</span> 8 / 8</td>"), "both weak rows are marked");
        assertEquals(2, count(page, ">0 / 0</td><td>+</td>"), "rows bound in full show zeros and no mark");
        // The legend explains the mark, and the assay card repeats it beside the sample it concerns.
        assertTrue(page.contains("<span class=\"part\">\u25d0</span>A primer binds only partly (5′ bases unpaired)</span>"));
        assertTrue(page.contains(">weak <span class=\"bp\">430 bp</span> <span class=\"part\" title="));
        assertFalse(page.contains(">clean <span class=\"bp\">434 bp</span> <span class=\"part\""));
    }

    @Test
    void aReportWithoutTheUnalignedColumnsOrFullyBoundPrimersShowsNoMark() throws IOException {
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER, row("a", "its", 434, "c1", "")));

        String page = Files.readString(write(tsv, List.of("a"), Set.of(), panel(PRIMERS, SIZES), List.of(),
                DETAILS));

        assertFalse(page.contains("class=\"part\""));
        assertFalse(page.contains("A primer binds only partly"));
    }

    @Test
    void withoutDeclaredSizesProductsAreShownAsAmplifiedAndTheHintSaysHowToDeclare() throws IOException {
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER, row("a", "plain", 200, "c1", "")));

        String page = Files.readString(write(tsv, List.of("a", "b"), Set.of(), panel(List.of("plain-F", "plain-R"),
                ExpectedSizes.NONE), List.of(), DETAILS));

        assertTrue(page.contains("<span class=\"n\">1</span> of 2 samples amplified"));
        assertFalse(page.contains("<th>Size check</th>"));
        assertFalse(page.contains("positive at target size"));
        assertTrue(page.contains("&gt;assay-F size=434"));
    }

    @Test
    void emptyReportStillGivesAPageWithEverySampleNegative() throws IOException {
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER));

        String page = Files.readString(write(tsv, List.of("a", "b"), Set.of(), panel(PRIMERS, SIZES),
                List.of(finding(Status.WEAK_READ_SUPPORT, 500)), DETAILS));

        assertEquals(2, count(page, "<tr data-sample="));
        assertTrue(page.contains("No amplicon was reported."));
        assertTrue(page.contains("<span class=\"n\">0</span> of 2 samples positive at the target size"));
        // The finding is for a sample of another run ("S"): listed, but it adds no grid row.
        assertTrue(page.contains("Read-level evidence (FASTQ input)"));
    }

    @Test
    void thePageIsBesideItsReport() {
        assertEquals(Path.of("out", "report.html"), HtmlReport.pathFor(Path.of("out", "report.tsv")));
    }

    @Test
    void aCellShowsTwoSizesAndHintsAtMore() throws IOException {
        Path tsv = Files.writeString(dir.resolve("report.tsv"), String.join("\n", HEADER,
                row("two", "plain", 300, "c1", ""), row("two", "plain", 200, "c1", ""),
                row("three", "plain", 300, "c1", ""), row("three", "plain", 100, "c1", ""),
                row("three", "plain", 200, "c1", "")) + "\n");

        String page = Files.readString(write(tsv, List.of("two", "three"), Set.of(), panel(PRIMERS, SIZES),
                List.of(), DETAILS));

        // Smallest first; a third size is a "…", and every size is in the cell's hover text, in report order.
        assertTrue(page.contains(">200/300</button>"), "two sizes");
        assertTrue(page.contains(">100…</button>"), "three sizes");
        assertTrue(page.contains("title=\"three · plain: Amplified&#10;300 bp&#10;100 bp&#10;200 bp\""), "hover text");
    }

    private static int count(String text, String part) {
        int count = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) {
            count++;
        }
        return count;
    }

    @Test
    void samplesLeftOutForAFaultyFileAreListedApartAndCounted() throws IOException {
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER, row("a", "its", 434, "c1", "")));
        List<InputCheck.Issue> issues = List.of(
                new InputCheck.Issue("failed", List.of("failed_R1.fastq.gz"), "the file holds no read", "the file is empty"),
                new InputCheck.Issue("failed", List.of("failed_R2.fastq.gz"), "the file holds no read", "the file is empty"),
                new InputCheck.Issue("odd <b>", List.of("odd_R1.fastq", "odd_R2.fastq"),
                        "the two files of the pair hold different numbers of reads", "3 and 2"));

        String page = Files.readString(HtmlReport.write(new HtmlReport.Input(tsv, ReportTsv.read(tsv), List.of("a"), Set.of(), panel(List.of("its-F", "its-R"), SIZES),
                List.of(), DETAILS, issues, List.of())));

        assertTrue(page.contains("<h2>Input not analysed</h2>"));
        // No reason on the tile: it said "faulty input files" of samples of long reads, and of a name clash.
        assertTrue(page.contains("<span class=\"n\">2</span><span class=\"l\">samples not analysed</span>"),
                "two samples, three problems");

        String one = Files.readString(HtmlReport.write(new HtmlReport.Input(tsv, ReportTsv.read(tsv), List.of("a"), Set.of(),
                panel(List.of("its-F", "its-R"), SIZES), List.of(), DETAILS, List.of(new InputCheck.Issue("nanopore",
                List.of("nanopore.fastq.gz"), InputCheck.LONG_READS, "10 of 20 reads are longer than 1,000 bases")),
                List.of())));
        assertTrue(one.contains("<span class=\"n\">1</span><span class=\"l\">sample not analysed</span>"), "one sample");
        assertFalse(one.contains("faulty input file"), "a file of long reads is not a faulty file");
        // The section's hint names each kind of issue with its own advice: it called every file "faulty", also
        // files that only share a sample name, and said to replace them.
        assertTrue(one.contains("A sample is left out when a file given for it is faulty (replace the file), when its"
                + " files share a sample name with others or their names differ only in case, or when a file's name"
                + " makes no sample name or cannot be used as it is (rename the files), or when it holds long reads"
                + " (assemble them, or give sequences already assembled as FASTA), or when insilicoPCR itself failed"
                + " on it (since 3.1.2: an error of the program, after the steps before it had run; please report"
                + " it, with log.txt). Each row says which, and its detail what to do."), one);
        assertTrue(one.contains("<td class=\"wrap\">" + InputCheck.LONG_READS + "</td>"), "the section gives the reason");
        assertTrue(page.contains("<td>failed</td><td>failed_R1.fastq.gz</td><td class=\"wrap\">the file holds no read</td>"
                + "<td class=\"wrap\">the file is empty</td>"));
        assertTrue(page.contains("<td>odd &lt;b&gt;</td><td>odd_R1.fastq, odd_R2.fastq</td>"), "escaped, both mates named");
        assertFalse(page.contains("data-sample=\"failed\""), "not a row of the grid: it is not a negative");
        assertTrue(page.indexOf("Input not analysed") < page.indexOf("Samples by assay"), "said before the results");
    }

    @Test
    void aRunWithoutFaultyInputHasNoSuchSection() throws IOException {
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER, row("a", "its", 434, "c1", "")));

        String page = Files.readString(write(tsv, List.of("a"), Set.of(), panel(PRIMERS, SIZES), List.of(),
                DETAILS));

        assertFalse(page.contains("Input not analysed"));
        assertFalse(page.contains("not analysed: faulty"));
    }

    @Test
    void everyVerdictHasItsLookOnThePage() {
        for (ca.canada.inspection.pcr.AssayVerdict.Kind kind : ca.canada.inspection.pcr.AssayVerdict.Kind.values()) {
            assertEquals(kind.name(), HtmlReport.State.of(kind).name());
        }
        assertEquals(ca.canada.inspection.pcr.AssayVerdict.Kind.values().length, HtmlReport.State.values().length);
        // Told apart without hovering: "seen in too few reads" and "not confirmed by read pairs" were both "?".
        List<String> glyphs = java.util.Arrays.stream(HtmlReport.State.values()).map(HtmlReport.State::glyph)
                .filter(glyph -> !glyph.isEmpty()).toList();
        assertEquals(glyphs.size(), new java.util.HashSet<>(glyphs).size(), glyphs.toString());
    }

    @Test
    void notCheckableFromReadsHasItsTileAndAPlainNegativeNoTitle() throws IOException {
        // The FASTQ sample S has both primers in reads that could not hold the declared 434 bp.
        Path tsv = Files.write(dir.resolve("report.tsv"), List.of(HEADER));
        String page = Files.readString(write(tsv, List.of("S", "neg"), Set.of("S"), panel(PRIMERS, SIZES),
                List.of(finding(Status.NOT_IN_READS, 300)), DETAILS));

        assertTrue(page.contains("no product, not checkable from reads"), "a tile for it");
        // Its outcome reaches a screen reader, not only the mouse (a title).
        assertTrue(page.contains("<span class=\"chip unchecked\" title=\"S · its: Not checkable from reads"), page);
        assertTrue(page.contains("role=\"img\" aria-label=\"S · its: Not checkable from reads \u25cb. "), page);
        // neg shows "no product" with nothing to add: no title, a third of a large run's page.
        assertTrue(page.contains("<span class=\"chip none\">"), "a plain negative cell without a title");
    }

    @Test
    void productsNotMadeAsDesignedAreTaggedWithWhatMadeThem() throws IOException {
        List<ca.canada.inspection.pcr.ReportRow> rows = List.of(
                ca.canada.inspection.pcr.TestRows.of("S", "its", 101, 600, 500, "c1", "", "its-F", "its-F",
                        0, 0, 0, 0, '+', null, 0, 0),
                ca.canada.inspection.pcr.TestRows.of("S", "its+plain", 101, 400, 300, "c1", "", "its-F", "plain-R_0",
                        0, 0, 0, 0, '+', null, 0, 0));
        Path html = HtmlReport.write(new HtmlReport.Input(Files.writeString(dir.resolve("report.tsv"), ""), rows, List.of("S"), Set.of(),
                panel(PRIMERS, SIZES), List.of(), DETAILS, List.of(), List.of()));
        String page = Files.readString(html);

        assertTrue(page.contains("its <span class=\"tag\" title=\"made by one primer alone: its-F on both strands,"
                + " where its site repeats inverted\">one primer</span>"), "one primer");
        // The product of two assays has a column, but is not an assay of the primer file (it read one more).
        int assays = panel(PRIMERS, SIZES).assays().size();
        assertTrue(page.contains("<span class=\"n\">" + assays + "</span><span class=\"l\">assays</span>"), page);
        assertTrue(page.contains("its+plain <span class=\"tag\" title=\"made by primers of two assays that share a"
                + " reaction (mix=): its-F and plain-R_0\">two assays</span>"), "two assays");
        // The grid's hover text says it too, and the product of two assays has its own column.
        assertTrue(page.contains("500 bp (unexpected); made by one primer alone"), "grid hover text");
        assertEquals(1, count(page, "<span class=\"an\">its+plain</span>"));
    }

    @Test
    void aLargeRunListsTheFirstAmpliconsAndPointsToTheReportForAll() throws IOException {
        // Millions of rows made a page no browser opens, and built whole in memory, failed the run.
        List<ca.canada.inspection.pcr.ReportRow> rows = new java.util.ArrayList<>();
        for (int i = 0; i < HtmlReport.MAX_LISTED + 10; i++) {
            rows.add(ca.canada.inspection.pcr.TestRows.of("S" + (i % 100), "its", 101, 534, 434, "c" + i, "", "its-F",
                    "its-R", 0, 0, 0, 0, '+', null, 0, 0));
        }
        Path html = HtmlReport.write(new HtmlReport.Input(Files.writeString(dir.resolve("report.tsv"), ""), rows, List.of(), Set.of(),
                panel(PRIMERS, SIZES), List.of(), DETAILS, List.of(), List.of()));
        String page = Files.readString(html);

        assertEquals(HtmlReport.MAX_LISTED, count(page, "<tr data-s="));
        assertTrue(page.contains("The first 10,000 of 10,010 amplicons are listed here, and the filter searches those:"
                + " report.tsv has every one."), "the note");
        assertEquals(100, count(page, "<tr data-sample="), "the grid has every sample");
    }

    @Test
    void aPageThatFailsPartWayLeavesNoPageCutShort() throws IOException {
        // Streamed straight into report.html, a failure part way left the start of a page where it is looked for.
        Path tsv = Files.writeString(dir.resolve("report.tsv"), "");
        List<String> failing = new java.util.AbstractList<>() {
            @Override
            public String get(int index) {
                throw new IllegalStateException("part way");
            }

            @Override
            public int size() {
                return 3;
            }
        };

        assertThrows(IllegalStateException.class, () -> HtmlReport.write(new HtmlReport.Input(tsv, List.of(), failing, Set.of(),
                panel(PRIMERS, SIZES), List.of(), DETAILS, List.of(), List.of())));

        try (java.util.stream.Stream<Path> files = Files.list(dir)) {
            assertEquals(List.of("report.tsv"), files.map(file -> file.getFileName().toString()).toList());
        }
    }

    @Test
    void aBestSiteShowsTheContigNameWithoutTheAssemblersWords() {
        assertEquals("contig_0:664-677(+)",
                HtmlReport.shortSite("contig_0,len=2492,cov=18.8,class=long/medium:664-677(+)"));
        assertEquals("NC_003212.1:506723-506735(+)", HtmlReport.shortSite("NC_003212.1:506723-506735(+)"));
        assertEquals("", HtmlReport.shortSite(""));
    }

    @Test
    void aProductOfTheReadsMiniAssemblyIsTaggedSo() throws IOException {
        // Written and read back: the report's Source says mini-assembly, and the amplicons table tags it.
        ca.canada.inspection.pcr.ReportRow mini = new ca.canada.inspection.pcr.ReportRow("r", "its",
                new ca.canada.inspection.pcr.ReportRow.Site(11, 444, 434, "contig_0,len=900,cov=9.0", "", '+'),
                new ca.canada.inspection.pcr.ReportRow.Binding("its-F", 0, 0, 0, 59.6),
                new ca.canada.inspection.pcr.ReportRow.Binding("its-R", 0, 0, 0, 58.0), null,
                ca.canada.inspection.pcr.ReportRow.Source.MINI_ASSEMBLY);
        Path tsv = ConsolidatedReport.write(dir.resolve("report.tsv"), List.of(mini), panel(List.of("its-F", "its-R"), SIZES));
        assertEquals(ca.canada.inspection.pcr.ReportRow.Source.MINI_ASSEMBLY, ReportTsv.read(tsv).getFirst().source());
        String page = Files.readString(HtmlReport.write(new HtmlReport.Input(tsv, ReportTsv.read(tsv), List.of("r"),
                Set.of("r"), panel(List.of("its-F", "its-R"), SIZES), List.of(), DETAILS, List.of(), List.of(),
                List.of())));

        assertTrue(page.contains("<span class=\"tag\">mini-assembly</span> contig_0</td>"), "tagged");
        assertTrue(page.contains("434 bp (target), from the mini-assembly"), "said in the grid cell's tooltip");
    }

    @Test
    void aProductTheThreePrimeRuleAloneRefusesIsMarkedInTheAmpliconTable() throws IOException {
        // Since 3.1: no tick and green of a positive; its size, a tag with its penalty, and the hover text says so.
        ca.canada.inspection.pcr.ReportRow flagged = new ca.canada.inspection.pcr.ReportRow("a", "its",
                new ca.canada.inspection.pcr.ReportRow.Site(11, 444, 434, "c1", "", '+'),
                new ca.canada.inspection.pcr.ReportRow.Binding("its-F", 0, 0, 0, 59.6),
                new ca.canada.inspection.pcr.ReportRow.Binding("its-R", 1, 1, 0, 56.0, "", 2), null,
                ca.canada.inspection.pcr.ReportRow.Source.ASSEMBLY);
        Path tsv = ConsolidatedReport.write(dir.resolve("report.tsv"), List.of(flagged),
                panel(List.of("its-F", "its-R"), SIZES));
        String page = Files.readString(HtmlReport.write(new HtmlReport.Input(tsv, ReportTsv.read(tsv), List.of("a"),
                Set.of(), panel(List.of("its-F", "its-R"), SIZES), List.of(), DETAILS, List.of(), List.of(),
                List.of())));

        assertTrue(page.contains("<span class=\"chip size_only\" title=\"" + HtmlReport.escape(
                HtmlReport.THREE_PRIME_SIZE_ONLY) + "\">target</span>"), "its size only");
        assertFalse(page.contains("<span class=\"chip target\">✓ target</span>"), "not the look of a positive");
        assertTrue(page.contains(">3&#39; mismatch (2)</span>"), "tagged with its penalty");
        assertTrue(page.contains("434 bp (target); 3&#39; mismatch, 3&#39; penalty 2"), "said in the cell's tooltip");
    }

    @Test
    void theTmsOfARunAndWhyAssaysGaveNoProductAreShown() throws IOException {
        // A row of the Tm rule, and one sample without a product of an assay.
        ca.canada.inspection.pcr.ReportRow gated = new ca.canada.inspection.pcr.ReportRow("a", "its",
                new ca.canada.inspection.pcr.ReportRow.Site(11, 444, 434, "c1", "", '+'),
                new ca.canada.inspection.pcr.ReportRow.Binding("its-F", 0, 0, 0, 59.64),
                new ca.canada.inspection.pcr.ReportRow.Binding("its-R", 1, 0, 0, 56.0), null,
                ca.canada.inspection.pcr.ReportRow.Source.ASSEMBLY);
        Path tsv = ConsolidatedReport.write(dir.resolve("report.tsv"), List.of(gated), panel(List.of("its-F", "its-R"), SIZES));
        List<ca.canada.inspection.pcr.NoProduct> none = List.of(new ca.canada.inspection.pcr.NoProduct("b", "its",
                "its-R", "no site reaches 55 °C; the best melts at 51.5 °C <x>", "c9:1-20(+)", 51.46, 55));
        String page = Files.readString(HtmlReport.write(new HtmlReport.Input(tsv, ReportTsv.read(tsv), List.of("a", "b"),
                Set.of(), panel(List.of("its-F", "its-R"), SIZES), List.of(), DETAILS, List.of(), List.of(), none)));

        assertTrue(page.contains(">Tm F/R (°C)</th>"), "the column, the run having Tms");
        assertTrue(page.contains("<td class=\"num\">59.6 / 56.0</td>"));
        assertTrue(page.contains("<h2>Why no product</h2>"));
        assertTrue(page.contains("<td>b</td><td>its</td><td>its-R</td><td class=\"wrap\">no site reaches 55 °C; the best"
                + " melts at 51.5 °C &lt;x&gt;</td><td title=\"c9:1-20(+)\">c9:1-20(+)</td><td class=\"num\">51.5</td>"),
                "escaped");
        assertTrue(page.contains("no_product.tsv has every row"));

        // A run without Tms (a report of 1.x read back): no Tm column, no section.
        Path old = Files.write(dir.resolve("old.tsv"), List.of(HEADER, row("a", "its", 434, "c1", "")));
        String oldPage = Files.readString(write(old, List.of("a"), Set.of(), panel(List.of("its-F", "its-R"), SIZES),
                List.of(), DETAILS));
        assertFalse(oldPage.contains("Tm F/R"));
        assertFalse(oldPage.contains("Why no product"));
    }
}
