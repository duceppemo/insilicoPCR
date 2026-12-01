package ca.canada.inspection.report;

import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.FastqDiagnostics.Finding;
import ca.canada.inspection.pcr.SplitAcrossContigs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * What the HTML report shows of each sample and assay, before any HTML: the grid of cells
 * ({@link HtmlReport#cell}), in display order (samples, then assays, alphabetically), and the
 * counts its tiles give.
 *
 * @param samples       every sample of the run, and any a product names
 * @param assays        the columns: the primer file's assays, and any a product names (products of two
 *                      assays, {@code A+B})
 * @param cells         sample to assay to cell, in display order
 * @param totals        how many cells show each state
 * @param anyDeclared   whether a column's assay declares a product size
 * @param anyUndeclared whether one does not
 * @param assayCount    the primer file's assays (a column of products of two assays is not one)
 * @param alsoOf        for a listed product that other assays of its reaction make too (by the product itself, not
 *                      by an equal one): those assays, whose cells it is in
 */
record ReportGrid(Set<String> samples, Set<String> assays, Map<String, Map<String, HtmlReport.Cell>> cells,
                  Map<HtmlReport.State, Integer> totals, boolean anyDeclared, boolean anyUndeclared, int assayCount,
                  Map<HtmlReport.Product, List<String>> alsoOf) {

    /**
     * @param assays the primer file's assays
     * @param findings FASTQ-mode diagnostics, by sample and assay (the first of each)
     * @param splits   assays whose product could span a break in the assembly
     */
    static ReportGrid of(List<HtmlReport.Product> products, Collection<String> sampleNames, List<String> assays,
                         ExpectedSizes sizes, List<Finding> findings, List<SplitAcrossContigs.Split> splits) {
        return of(products, sampleNames, assays, sizes, findings, splits, Map.of(), id -> 0);
    }

    /**
     * As {@link #of(List, Collection, List, ExpectedSizes, List, List)}, with the products an assay shares with
     * another assay of its reaction ({@code listedUnder}: by sample, then by assay; listed under the other
     * assay's name). Such an assay did make the product: its cell is decided from those products with its own,
     * by its own declared sizes and by what its own probe says of them, and says where they are listed (since
     * 3.0; it showed "No product", a negative, for an assay that amplified). Without primer lengths.
     */
    static ReportGrid of(List<HtmlReport.Product> products, Collection<String> sampleNames, List<String> assays,
                         ExpectedSizes sizes, List<Finding> findings, List<SplitAcrossContigs.Split> splits,
                         Map<String, Map<String, List<Products.Shared>>> listedUnder) {
        return of(products, sampleNames, assays, sizes, findings, splits, listedUnder, id -> 0);
    }

    /**
     * As {@link #of(List, Collection, List, ExpectedSizes, List, List, Map)}.
     *
     * @param primerLength the length of a primer by its ID, as {@code products} have theirs: a product listed
     *                     under another assay is shown with its own assay's primers (0 for a length not known)
     */
    static ReportGrid of(List<HtmlReport.Product> products, Collection<String> sampleNames, List<String> assays,
                         ExpectedSizes sizes, List<Finding> findings, List<SplitAcrossContigs.Split> splits,
                         Map<String, Map<String, List<Products.Shared>>> listedUnder,
                         java.util.function.ToIntFunction<String> primerLength) {
        return of(products, sampleNames, assays, sizes, findings, splits, listedUnder, primerLength, Double.NaN);
    }

    /**
     * As {@link #of(List, Collection, List, ExpectedSizes, List, List, Map, java.util.function.ToIntFunction)}.
     *
     * @param readMinFraction the share of the informative reads a call from reads needs
     *                        ({@code --read-min-fraction}), which a cell of minority products names; {@code NaN}
     *                        when it is not known
     */
    static ReportGrid of(List<HtmlReport.Product> products, Collection<String> sampleNames, List<String> assays,
                         ExpectedSizes sizes, List<Finding> findings, List<SplitAcrossContigs.Split> splits,
                         Map<String, Map<String, List<Products.Shared>>> listedUnder,
                         java.util.function.ToIntFunction<String> primerLength, double readMinFraction) {
        Set<String> samples = new TreeSet<>(sampleNames);
        Set<String> assayOrder = new TreeSet<>(assays);
        Map<String, List<HtmlReport.Product>> byPair = new HashMap<>();
        // The rows the report lists for a product that another assay makes too, by what tells a row from the
        // others: the listed product is found by it (the report's rows are made anew with their read support).
        // Only those: a run without such a product, which most are, indexes nothing.
        Set<List<Object>> wanted = new HashSet<>();
        listedUnder.values().forEach(byAssay -> byAssay.values().forEach(shared ->
                shared.forEach(one -> wanted.add(place(one.kept())))));
        Map<List<Object>, HtmlReport.Product> listed = new HashMap<>();
        for (HtmlReport.Product product : products) {
            samples.add(product.sample());
            assayOrder.add(product.assay());
            byPair.computeIfAbsent(key(product.sample(), product.assay()), ignored -> new ArrayList<>()).add(product);
            if (!wanted.isEmpty()) {
                List<Object> place = place(product.row());
                if (wanted.contains(place)) {
                    listed.putIfAbsent(place, product);
                }
            }
        }
        Map<String, Finding> findingByPair = new HashMap<>();
        for (Finding finding : findings) {
            findingByPair.putIfAbsent(key(finding.sample(), finding.assay()), finding);
        }
        Map<String, SplitAcrossContigs.Split> splitByPair = new HashMap<>();
        for (SplitAcrossContigs.Split split : splits) {
            splitByPair.putIfAbsent(key(split.sample(), split.assay()), split);
        }
        Map<String, Map<String, HtmlReport.Cell>> cells = new LinkedHashMap<>();
        Map<HtmlReport.State, Integer> totals = new EnumMap<>(HtmlReport.State.class);
        Map<HtmlReport.Product, List<String>> alsoOf = new IdentityHashMap<>();
        // One text for the cells that say the same: a run of many samples has one such cell in each.
        Map<List<Object>, String> notes = new HashMap<>();
        for (String sample : samples) {
            Map<String, HtmlReport.Cell> row = new LinkedHashMap<>();
            for (String assay : assayOrder) {
                String key = key(sample, assay);
                List<HtmlReport.Product> own = byPair.getOrDefault(key, List.of());
                // The products listed under another assay that this one makes too: as its own, with its primers,
                // what its own probe says of them and what their size is for this assay; with the reads that
                // hold the row listed, which is the same molecule.
                List<HtmlReport.Product> shared = new ArrayList<>();
                // In the order of their names, whatever the order the products were found in (reads, contigs).
                Set<String> under = new TreeSet<>();
                for (Products.Shared one : listedUnder.getOrDefault(sample, Map.of()).getOrDefault(assay, List.of())) {
                    HtmlReport.Product there = listed.get(place(one.kept()));
                    if (there != null && !there.assay().equals(assay)) {
                        ReportRow its = one.own();
                        ReportRow.Source source = there.row().source();
                        shared.add(new HtmlReport.Product(source.equals(its.source()) ? its : its.withSource(source),
                                primerLength.applyAsInt(its.forwardPrimer()), primerLength.applyAsInt(its.reversePrimer()),
                                sizes.label(assay, there.size())));
                        under.add(there.assay());
                        alsoOf.computeIfAbsent(there, ignored -> new ArrayList<>()).add(assay);
                    }
                }
                HtmlReport.Cell cell;
                if (shared.isEmpty()) {
                    cell = HtmlReport.cell(assay, own, sizes, findingByPair.get(key), splitByPair.get(key),
                            readMinFraction);
                } else {
                    List<HtmlReport.Product> all = new ArrayList<>(own);
                    all.addAll(shared);
                    HtmlReport.Cell decided = HtmlReport.cell(assay, all, sizes, findingByPair.get(key),
                            splitByPair.get(key), readMinFraction);
                    // Before what the cell says, when the products listed elsewhere are all it has; after it,
                    // when it has products under its own name too, which may be the ones that decide it.
                    boolean only = own.isEmpty();
                    List<String> names = List.copyOf(under);
                    int count = shared.size();
                    String where = notes.computeIfAbsent(List.of(names, only ? 0 : count),
                            ignored -> HtmlReport.reportedUnder(names, count, only));
                    String note = decided.note().isEmpty() ? where
                            : only ? where + " " + decided.note() : decided.note() + " " + where;
                    cell = new HtmlReport.Cell(decided.state(), decided.products(), note);
                }
                row.put(assay, cell);
                totals.merge(cell.state(), 1, Integer::sum);
            }
            cells.put(sample, row);
        }
        boolean anyDeclared = assayOrder.stream().anyMatch(sizes.assays()::contains);
        boolean anyUndeclared = assayOrder.stream().anyMatch(assay -> !sizes.assays().contains(assay));
        // The primer file's assays: a column of products of two assays (A+B) is not one (it read "6 assays" for 5).
        int assayCount = assays.isEmpty() ? assayOrder.size() : new TreeSet<>(assays).size();
        return new ReportGrid(samples, assayOrder, cells, totals, anyDeclared, anyUndeclared, assayCount, alsoOf);
    }

    /** The cells showing {@code state}. */
    int total(HtmlReport.State state) {
        return totals.getOrDefault(state, 0);
    }

    /**
     * What tells a product from the others the report lists: its sample, its assay, its place and the primers
     * that make it (a product called from reads has no place of its own: its size and its primers tell it).
     */
    private static List<Object> place(ReportRow row) {
        return List.of(row.sample(), row.assay(), row.contig(), row.start(), row.end(), row.size(),
                row.forwardPrimer(), row.reversePrimer());
    }

    private static String key(String sample, String assay) {
        return sample + '\u0000' + assay;
    }
}
