// Part R, rework of reads, step 1 of Change 1: why the informative reads of a read-level product do not hold it.
//
//   java -cp APP/insilicoPCR.jar validation/partR/share_losses/ShareLosses.java LABEL RUN PRIMERS OUT [THREADS]
//
// LABEL    a name for the run (a part of samples.tsv), written in every row
// RUN      a run folder of the build made with --keep-work (run_keepwork.sh)
// PRIMERS  the run's primer file
// OUT      a folder: OUT/LABEL_products.tsv, OUT/LABEL_reads.tsv, OUT/LABEL_check.tsv are written
// THREADS  for the search of the reads (default 4)
//
// Run against the build's own jar: the products, the counts and the sites are the build's, by its own classes
// (ReadLevelCaller.evaluate, Products, SiteTable, SiteRules, the run's site search), on the reads it searched
// (work/<sample>/<sample>_baitedReads.fasta) and the sites it accepted on them (_baitedReads.blast.txt). The
// informative and supporting reads of each product are worked out again here, as ReadLevelCaller.call does (it
// keeps the counts only), and checked against the build's own counts (supporting, informative, elsewhere, sizes,
// size shown), product by product; and against report.tsv both ways, version by version (ProbeDetected): every row
// with read counts is a product here with the same counts ("0 of N": no product of that version, the other one
// with N informative), and every product that 2 reads or more hold is a row with its counts. Any difference is
// written to OUT/LABEL_check.tsv and the script exits 1. Each informative read pair that does not hold the product
// is then given one class, the first that fits:
//   other product         it holds another product of the assay (another size), with an accepted probe site
//   probe not accepted    it holds this product without an accepted site of the assay's probe
//   other product, no probe  it holds another product of the assay without an accepted probe site
//   sites accepted        both primer sites accepted at this size, no product (should not happen)
//   far primer off the read  the other primer's site at this size is accepted but its 5' end runs off the read
//   far primer rejected   the search proposes the other primer at this product's size, the rules reject it
//   far primer elsewhere  the search proposes the other primer at another size only (accepted or not)
//   read ends inside      no site of the other primer is proposed, and the read is shorter than the size shown
//   far primer not found  no site of the other primer is proposed, and the read is long enough: the best ungapped
//                         match of the other primer at the product's sizes is given (mismatches)
// For a read pair, its reads that carry the assay's primer at the locus are each classed, and the first class in
// the order above is the pair's. A product's size here is measured from the 5' end of one site to the 5' end of the
// other on the read, gaps in the sites included (the build counts the primers whole): within GAP, the same.
import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.Site;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.PrimerId;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.ProductSizes;
import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.SiteRules;
import ca.canada.inspection.pcr.SiteTable;
import ca.canada.inspection.pcr.TmGate;
import ca.canada.inspection.pipeline.PrimerService;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.zip.GZIPInputStream;

public class ShareLosses {

    static final String[] CLASSES = {"other product", "probe not accepted", "other product, no probe",
            "sites accepted", "far primer off the read", "far primer rejected", "far primer elsewhere",
            "read ends inside", "far primer not found"};

    // ReadLevelCaller's constants (package-private there): read from the class, so that this copy of its count
    // follows the build it runs against.
    static int locusWindow;
    static int minLocusWindow;
    static double maxLocusDivergence;
    static final int MAX_REFERENCE_WINDOWS = 20;
    static final int GAP = ProductSizes.GAP;

    static PrimerPanel primers;
    static AmpliconOptions options;
    static TmGate gate;
    static Map<String, PrimerId.Assay> assays;

    public static void main(String[] args) throws Exception {
        if (args.length < 4 || args.length > 5) {
            System.err.println("usage: ShareLosses LABEL RUN PRIMERS OUT [THREADS]");
            System.exit(2);
        }
        String label = args[0];
        Path run = Path.of(args[1]);
        Path primerFile = Path.of(args[2]);
        Path out = Path.of(args[3]);
        int threads = args.length == 5 ? Integer.parseInt(args[4]) : 4;
        Files.createDirectories(out);

        locusWindow = staticInt(ReadLevelCaller.class, "LOCUS_WINDOW");
        minLocusWindow = staticInt(ReadLevelCaller.class, "MIN_LOCUS_WINDOW");
        maxLocusDivergence = staticDouble(ReadLevelCaller.class, "MAX_LOCUS_DIVERGENCE");
        Field maxRef = ReadLevelCaller.class.getDeclaredField("MAX_REFERENCE_WINDOWS");
        maxRef.setAccessible(true);
        require(maxRef.getInt(null) == MAX_REFERENCE_WINDOWS, "MAX_REFERENCE_WINDOWS changed");

        // The primers and the options as a run of the build takes them (PrimerService.load, withAnnealTemps).
        PrimerService.PrimerFile file = PrimerService.read(primerFile);
        Method prepare = PrimerService.class.getDeclaredMethod("prepare", Map.class);
        prepare.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, String> prepared = (Map<String, String>) prepare.invoke(null, file.sequences());
        primers = PrimerPanel.of(prepared, file.expectedSizes(), file.mixGroups(), file.annealTemps(),
                file.strictThreePrime());
        options = AmpliconOptions.defaults();
        if (!primers.strictThreePrime().isEmpty()) {
            options = options.withStrictThreePrime(primers.strictThreePrime());
        }
        if (!primers.annealTemps().isEmpty()) {
            options = options.withTmGate(options.tmGate().withAssayTemps(primers.annealTemps()));
        }
        assays = primers.assays();
        SiteTable.tmThreads(threads);

        // The run's search for primer sites, as the build makes it (SiteSearch, package-private), with the run's
        // options: it searches reads with them as reads take them.
        Class<?> siteSearch = Class.forName("ca.canada.inspection.pipeline.SiteSearch");
        Method begin = siteSearch.getDeclaredMethod("begin", PrimerPanel.class, AmpliconOptions.class);
        begin.setAccessible(true);
        begin.invoke(null, primers, options);
        // Reads are judged without the flag line, as the build judges them (InSilicoPcrPipeline, ReadLevelStage).
        options = options.withoutThreePrimeFlag();
        gate = options.tmGate();
        Method ofRun = siteSearch.getDeclaredMethod("ofRun");
        ofRun.setAccessible(true);
        Object search = ofRun.invoke(null);
        Method searchFasta = siteSearch.getDeclaredMethod("search", Path.class, Map.class, int.class, Path.class,
                boolean.class);
        searchFasta.setAccessible(true);

        Map<String, List<String[]>> reportRows = reportRows(run.resolve("report.tsv"));

        List<String> productLines = new ArrayList<>();
        List<String> readLines = new ArrayList<>();
        List<String> checkLines = new ArrayList<>();
        Path work = run.resolve("work");
        List<Path> samples;
        try (var listing = Files.list(work)) {
            samples = listing.filter(Files::isDirectory).sorted().toList();
        }
        require(!samples.isEmpty(), "no sample folder in " + work + " (a run without --keep-work?)");
        for (Path folder : samples) {
            String sample = folder.getFileName().toString();
            Path fasta = folder.resolve(sample + "_baitedReads.fasta");
            Path hitsFile = folder.resolve(sample + "_baitedReads.blast.txt");
            Path merged = folder.resolve(sample + "_merged.fastq.gz");
            if (!Files.isRegularFile(fasta) || !Files.isRegularFile(hitsFile)) {
                checkLines.add(String.join("\t", label, sample, "", "", "no baited reads or sites kept"));
                continue;
            }
            Path all = out.resolve("tmp_" + label + "_" + sample + ".sites.tsv");
            searchFasta.invoke(search, fasta, Map.of(), threads, all, true);
            Sample s = new Sample(label, sample, fasta, hitsFile, merged, all, reportRows.getOrDefault(sample,
                    List.of()));
            s.analyse(productLines, readLines, checkLines);
            Files.delete(all);
        }

        write(out.resolve(label + "_products.tsv"), "label\tsample\tassay\tsizes\tsize\tprobe\tsupporting"
                + "\tinformative\telsewhere\t" + String.join("\t", CLASSES), productLines);
        write(out.resolve(label + "_reads.tsv"), "label\tsample\tassay\tsize\tfragment\tread\tclass\tdetail",
                readLines);
        write(out.resolve(label + "_check.tsv"), "label\tsample\tassay\tsize\tproblem", checkLines);
        System.out.println(label + ": " + samples.size() + " samples, " + productLines.size() + " products, "
                + readLines.size() + " informative read pairs without the product, " + checkLines.size()
                + " differences from the build's counts");
        System.exit(checkLines.isEmpty() ? 0 : 1);
    }

    /** One sample's reads, sites and products. */
    static final class Sample {
        final String label;
        final String name;
        final Path fasta;
        final List<String[]> report;
        final Map<String, String> sequences = new LinkedHashMap<>();
        final Map<String, Integer> lengths = new HashMap<>();
        final Map<String, String> descriptions = new HashMap<>();
        final Map<String, String> fragments = new HashMap<>();
        final Hits accepted = new Hits();
        /** Every site the search proposes, by read, judged. */
        final Map<String, List<Candidate>> candidates = new HashMap<>();

        Sample(String label, String name, Path fasta, Path hitsFile, Path merged, Path all, List<String[]> report)
                throws IOException {
            this.label = label;
            this.name = name;
            this.fasta = fasta;
            this.report = report;
            // Paired input only (run_keepwork.sh): the merged reads come first, then the unmerged mates.
            require(Files.isRegularFile(merged), "no merged reads kept: " + merged);
            int firstMate = fastqRecords(merged);
            readFasta(firstMate);
            descriptions.forEach(accepted::describe);
            SiteTable.read(hitsFile, accepted, primers, options);
            try (BufferedReader lines = Files.newBufferedReader(all, StandardCharsets.UTF_8)) {
                String line;
                while ((line = lines.readLine()) != null) {
                    if (line.isBlank() || line.equals(SiteTable.HEADER)) {
                        continue;
                    }
                    Optional<Site> found = SiteTable.parse(line, primers);
                    if (found.isEmpty()) {
                        continue;
                    }
                    SiteRules.Judged judged = SiteRules.judge(found.get(), options);
                    Site site = judged.site();
                    double tm = judged.needsTm() ? judged.tm(gate) : Double.NaN;
                    boolean ok = judged.needsTm() && gate.accepts(site.oligoId(), tm);
                    candidates.computeIfAbsent(site.sequenceId(), k -> new ArrayList<>())
                            .add(new Candidate(site, ok, judged.threePrimePenalty(), tm,
                                    gate.minimumTm(site.oligoId())));
                }
            }
        }

        /** As BaitedReads.readSet: unmerged mates follow the merged reads, two by two, one fragment each. */
        void readFasta(int firstMate) throws IOException {
            try (BufferedReader reader = Files.newBufferedReader(fasta, StandardCharsets.UTF_8)) {
                String header;
                int index = 0;
                String mate = null;
                while ((header = reader.readLine()) != null) {
                    String sequence = reader.readLine();
                    int space = header.indexOf(' ');
                    require(header.startsWith(">") && sequence != null && space > 0, "malformed " + fasta);
                    String id = header.substring(1, space);
                    sequences.put(id, sequence);
                    lengths.put(id, sequence.length());
                    descriptions.put(id, header.substring(space + 1));
                    if (firstMate >= 0 && index >= firstMate) {
                        if (mate == null) {
                            mate = id;
                        } else {
                            fragments.put(id, mate);
                            fragments.put(mate, mate);
                            mate = null;
                        }
                    }
                    index++;
                }
            }
        }

        String fragment(String read) {
            return fragments.getOrDefault(read, read);
        }

        void analyse(List<String> productLines, List<String> readLines, List<String> checkLines) {
            ReadLevelCaller.ReadEvidence evidence = ReadLevelCaller.evaluate(name, accepted, lengths, fragments,
                    primers, options, ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ids -> {
                        Map<String, String> found = new HashMap<>();
                        ids.forEach(id -> {
                            if (sequences.containsKey(id)) {
                                found.put(id, sequences.get(id));
                            }
                        });
                        return found;
                    });
            Hits contained = accepted.filtered(hit -> {
                Integer length = lengths.get(hit.sequenceId());
                return length != null && hit.fullStart() >= 1 && hit.fullEnd() <= length;
            });
            Map<String, List<Product>> designed = products(Products.designed(name, contained, primers, options),
                    contained);
            Map<String, List<Product>> withoutProbe = products(Products.undetected(name, contained, primers,
                    options), contained);

            // The counts worked out here are the build's own, product by product.
            check(designed, evidence.calls(), "designed", checkLines);
            check(withoutProbe, evidence.withoutProbe(), "without probe", checkLines);
            checkReport(designed, withoutProbe, checkLines);

            for (Map.Entry<String, List<Product>> entry : new TreeMap<>(designed).entrySet()) {
                String assay = entry.getKey();
                List<Product> others = withoutProbe.getOrDefault(assay, List.of());
                for (Product product : entry.getValue()) {
                    int[] counts = new int[CLASSES.length];
                    for (String fragment : new TreeSet<>(product.lost.keySet())) {
                        String[] classed = classify(assay, product, fragment, entry.getValue(), others);
                        counts[index(classed[0])]++;
                        readLines.add(String.join("\t", label, name, assay, String.valueOf(product.shown), fragment,
                                classed[2], classed[0], classed[1]));
                    }
                    StringBuilder line = new StringBuilder(String.join("\t", label, name, assay,
                            product.sizes.stream().map(String::valueOf).collect(Collectors.joining(",")),
                            String.valueOf(product.shown), assays.get(assay).probe().isEmpty() ? "no" : "yes",
                            String.valueOf(product.supporting.size()), String.valueOf(product.informative.size()),
                            String.valueOf(product.elsewhere.size())));
                    for (int c : counts) {
                        line.append('\t').append(c);
                    }
                    productLines.add(line.toString());
                }
            }
        }

        void check(Map<String, List<Product>> mine, Map<String, List<ReadLevelCaller.ReadCall>> build, String kind,
                   List<String> checkLines) {
            Set<String> names = new TreeSet<>(mine.keySet());
            names.addAll(build.keySet());
            for (String assay : names) {
                List<Product> a = mine.getOrDefault(assay, List.of());
                List<ReadLevelCaller.ReadCall> b = build.getOrDefault(assay, List.of());
                if (a.size() != b.size()) {
                    checkLines.add(String.join("\t", label, name, assay, "", kind + ": " + a.size()
                            + " products here, " + b.size() + " by the build"));
                    continue;
                }
                for (int i = 0; i < a.size(); i++) {
                    Product p = a.get(i);
                    ReadLevelCaller.ReadCall call = b.get(i);
                    if (p.supporting.size() != call.supportingReads() || p.informative.size() != call
                            .informativeReads() || p.elsewhere.size() != call.elsewhereReads()
                            || !p.sizes.equals(call.sizes()) || p.shown != call.row().size()) {
                        checkLines.add(String.join("\t", label, name, assay, String.valueOf(p.shown), kind
                                + ": here " + p.supporting.size() + "/" + p.informative.size() + "/"
                                + p.elsewhere.size() + " " + p.sizes + " shown " + p.shown + ", build "
                                + call.supportingReads() + "/" + call.informativeReads() + "/"
                                + call.elsewhereReads() + " " + call.sizes() + " shown " + call.row().size()));
                    }
                }
            }
        }

        /**
         * report.tsv against the products here, both ways and version by version: a row with ProbeDetected "no" is a
         * product without the probe's site, any other a designed one. A row "N of M" (N > 0) is a product of its
         * version with those counts; "0 of M" is no product of its version at that size and one of the other
         * version with M informative read pairs. Every product that 2 reads or more hold has a row of its version and
         * size with its counts.
         */
        void checkReport(Map<String, List<Product>> designed, Map<String, List<Product>> withoutProbe,
                         List<String> checkLines) {
            for (String[] row : report) {
                String assay = row[0];
                int size = Integer.parseInt(row[1]);
                int supporting = Integer.parseInt(row[2]);
                int informative = Integer.parseInt(row[3]);
                boolean without = row[4].equals("no");
                List<Product> version = (without ? withoutProbe : designed).getOrDefault(assay, List.of());
                List<Product> other = (without ? designed : withoutProbe).getOrDefault(assay, List.of());
                boolean found = supporting > 0
                        ? version.stream().anyMatch(p -> ProductSizes.sameProduct(p.sizes, size)
                                && p.supporting.size() == supporting && p.informative.size() == informative)
                        : version.stream().noneMatch(p -> ProductSizes.sameProduct(p.sizes, size))
                                && other.stream().anyMatch(p -> ProductSizes.sameProduct(p.sizes, size)
                                && p.informative.size() == informative);
                if (!found) {
                    checkLines.add(String.join("\t", label, name, assay, String.valueOf(size), "report.tsv: "
                            + supporting + " of " + informative + (without ? " without the probe" : "")
                            + " not found here"));
                }
            }
            for (boolean without : new boolean[]{false, true}) {
                (without ? withoutProbe : designed).forEach((assay, products) -> {
                    for (Product p : products) {
                        if (p.supporting.size() < ReadLevelCaller.MIN_SUPPORTING_READS) {
                            continue;
                        }
                        boolean reported = report.stream().anyMatch(row -> row[0].equals(assay)
                                && row[4].equals("no") == without
                                && ProductSizes.sameProduct(p.sizes, Integer.parseInt(row[1]))
                                && Integer.parseInt(row[2]) == p.supporting.size()
                                && Integer.parseInt(row[3]) == p.informative.size());
                        if (!reported) {
                            checkLines.add(String.join("\t", label, name, assay, String.valueOf(p.shown),
                                    "product here, " + p.supporting.size() + " of " + p.informative.size()
                                            + (without ? " without the probe" : "") + ": no such row in report.tsv"));
                        }
                    }
                });
            }
        }

        Map<String, List<Product>> products(Map<String, List<ReportRow>> rowsByAssay, Hits contained) {
            Map<String, List<Product>> products = new TreeMap<>();
            rowsByAssay.forEach((assay, rows) -> {
                List<Site> hits = pcrPrimerHits(contained, assays.get(assay));
                List<Product> list = new ArrayList<>();
                for (List<ReportRow> productRows : splitBySize(rows)) {
                    list.add(new Product(this, productRows, hits));
                }
                products.put(assay, list);
            });
            return products;
        }

        /** The class of an informative read pair that does not hold {@code product}: {class, detail, read}. */
        String[] classify(String assay, Product product, String fragment, List<Product> designed,
                          List<Product> withoutProbe) {
            for (Product other : designed) {
                if (other != product && other.supporting.contains(fragment)) {
                    return new String[]{"other product", "size " + other.shown, ""};
                }
            }
            for (Product other : withoutProbe) {
                if (other.supporting.contains(fragment) && overlaps(other, product)) {
                    String read = other.readsOf(fragment).iterator().next();
                    return new String[]{"probe not accepted", probeDetail(assay, read, other.span(read)), read};
                }
            }
            for (Product other : withoutProbe) {
                if (other.supporting.contains(fragment)) {
                    return new String[]{"other product, no probe", "size " + other.shown, ""};
                }
            }
            String[] best = null;
            for (Site hit : product.lost.get(fragment)) {
                String[] classed = classifyRead(assay, product, hit);
                if (best == null || index(classed[0]) < index(best[0])) {
                    best = classed;
                }
            }
            return best;
        }

        String[] classifyRead(String assay, Product product, Site hit) {
            String read = hit.sequenceId();
            int length = lengths.get(read);
            PrimerId.Role role = PrimerId.roleOf(hit.oligoId());
            PrimerId.Assay group = assays.get(assay);
            List<String> far = role == PrimerId.Role.FORWARD ? group.reverse() : group.forward();
            List<String[]> found = new ArrayList<>();
            for (Candidate c : candidates.getOrDefault(read, List.of())) {
                if (!far.contains(c.site.oligoId()) || c.site.plus() == hit.plus()) {
                    continue;
                }
                int size = hit.plus() ? c.site.fullEnd() - hit.fullStart() + 1 : hit.fullEnd() - c.site.fullStart() + 1;
                if (size < hit.oligoLength()) {
                    continue;
                }
                boolean contained = c.site.fullStart() >= 1 && c.site.fullEnd() <= length;
                boolean here = ProductSizes.sameProduct(product.sizes, size);
                String detail = "size " + size + ", " + c.describe();
                if (here && !c.ok) {
                    found.add(new String[]{"far primer rejected", detail, read});
                } else if (here && !contained) {
                    found.add(new String[]{"far primer off the read", detail, read});
                } else if (here) {
                    found.add(new String[]{"sites accepted", detail, read});
                } else {
                    found.add(new String[]{"far primer elsewhere", detail, read});
                }
            }
            if (!found.isEmpty()) {
                found.sort(Comparator.comparingInt(f -> index(f[0])));
                return found.getFirst();
            }
            int room = hit.toSequenceEnd(length);
            if (room < product.shown) {
                return new String[]{"read ends inside", "room " + room + ", sizes " + product.sizes + " shown "
                        + product.shown, read};
            }
            return new String[]{"far primer not found", bestUngapped(read, hit, far, product), read};
        }

        /** The other primer at each size of the product (give or take GAP), ungapped: the fewest mismatches. */
        String bestUngapped(String read, Site hit, List<String> far, Product product) {
            String sequence = sequences.get(read).toUpperCase(Locale.ROOT);
            int smallest = product.sizes.stream().mapToInt(Integer::intValue).min().orElseThrow() - GAP;
            int largest = product.sizes.stream().mapToInt(Integer::intValue).max().orElseThrow() + GAP;
            int best = Integer.MAX_VALUE;
            int bestSize = 0;
            String bestBases = "";
            for (String oligo : far) {
                String primer = primers.sequence(oligo).toUpperCase(Locale.ROOT);
                String facing = hit.plus() ? iupacReverseComplement(primer) : primer; // as the read shows it
                for (int size = smallest; size <= largest; size++) {
                    int from = hit.plus() ? hit.fullStart() - 1 + size - primer.length()
                            : hit.fullEnd() - size;
                    if (from < 0 || from + primer.length() > sequence.length()) {
                        continue;
                    }
                    String bases = sequence.substring(from, from + primer.length());
                    int mismatches = 0;
                    for (int i = 0; i < primer.length(); i++) {
                        if (!iupac(facing.charAt(i), bases.charAt(i))) {
                            mismatches++;
                        }
                    }
                    if (mismatches < best) {
                        best = mismatches;
                        bestSize = size;
                        bestBases = bases;
                    }
                }
            }
            return best == Integer.MAX_VALUE ? "no room" : "best " + best + " mismatches at size " + bestSize + " ("
                    + bestBases + ")";
        }

        /** The probe sites the search proposes within a product on a read, the best by Tm, and why it fails. */
        String probeDetail(String assay, String read, int[] span) {
            List<String> probes = assays.get(assay).probe();
            Candidate best = null;
            for (Candidate c : candidates.getOrDefault(read, List.of())) {
                if (probes.contains(c.site.oligoId()) && c.site.start() >= span[0] && c.site.end() <= span[1]
                        && (best == null || c.tm > best.tm)) {
                    best = c;
                }
            }
            return best == null ? "no probe site proposed" : best.describe();
        }
    }

    /** A site the search proposes, as the rules judge it. */
    record Candidate(Site site, boolean ok, int penalty, double tm, double minimumTm) {
        String describe() {
            String why = ok ? "accepted" : Double.isNaN(tm) ? "3' rule (penalty " + penalty + ")"
                    : String.format(Locale.ROOT, "Tm %.1f under %.1f", tm, minimumTm);
            return String.format(Locale.ROOT, "%s, %d mismatches %d gaps, %s on %s", site.oligoId(),
                    site.mismatches(), site.gaps(), why, site.templateAligned());
        }
    }

    /** One product of an assay, its reads counted as ReadLevelCaller.call counts them. */
    static final class Product {
        final Set<Integer> sizes = new TreeSet<>();
        final int shown;
        final Set<String> supporting = new HashSet<>();
        final Set<String> informative = new HashSet<>();
        final Set<String> elsewhere = new HashSet<>();
        /** The informative fragments that do not hold it, with the primer sites that make them informative. */
        final Map<String, List<Site>> lost = new HashMap<>();
        final Map<String, int[]> spans = new HashMap<>();
        final Map<String, Set<String>> readsByFragment = new HashMap<>();

        Product(Sample sample, List<ReportRow> rows, List<Site> primerHits) {
            Map<Integer, Set<String>> fragmentsBySize = new TreeMap<>();
            for (ReportRow row : rows) {
                String read = row.contig();
                String fragment = sample.fragment(read);
                supporting.add(fragment);
                readsByFragment.computeIfAbsent(fragment, k -> new TreeSet<>()).add(read);
                fragmentsBySize.computeIfAbsent(row.size(), k -> new HashSet<>()).add(fragment);
                spans.putIfAbsent(read, new int[]{row.start(), row.end()});
            }
            sizes.addAll(fragmentsBySize.keySet());
            int shortest = sizes.iterator().next();
            Map<PrimerId.Role, List<String>> flanks = productFlanks(sample, primerHits, shortest);
            informative.addAll(supporting);
            for (Site hit : primerHits) {
                String fragment = sample.fragment(hit.sequenceId());
                if (informative.contains(fragment) && !lost.containsKey(fragment)) {
                    continue;
                }
                if (hit.toSequenceEnd(sample.lengths.get(hit.sequenceId())) < shortest) {
                    continue;
                }
                if (atProductLocus(hit, sample.sequences.get(hit.sequenceId()), shortest,
                        flanks.get(PrimerId.roleOf(hit.oligoId())))) {
                    informative.add(fragment);
                    lost.computeIfAbsent(fragment, k -> new ArrayList<>()).add(hit);
                } else {
                    elsewhere.add(fragment);
                }
            }
            elsewhere.removeAll(informative);
            int most = shortest;
            for (Map.Entry<Integer, Set<String>> entry : fragmentsBySize.entrySet()) {
                if (entry.getValue().size() > fragmentsBySize.get(most).size()) {
                    most = entry.getKey();
                }
            }
            shown = most;
        }

        Set<String> readsOf(String fragment) {
            return readsByFragment.get(fragment);
        }

        int[] span(String read) {
            return spans.get(read);
        }

        Map<PrimerId.Role, List<String>> productFlanks(Sample sample, List<Site> primerHits, int shortest) {
            Map<PrimerId.Role, Map<String, Integer>> counts = new HashMap<>();
            for (Site hit : primerHits) {
                int[] span = spans.get(hit.sequenceId());
                String sequence = sample.sequences.get(hit.sequenceId());
                if (span == null || sequence == null) {
                    continue;
                }
                boolean bounds = hit.plus() ? hit.fullStart() == span[0] : hit.fullEnd() == span[1];
                String flank = bounds ? flank(sequence, hit, flankLength(hit, shortest)) : null;
                if (flank != null) {
                    counts.computeIfAbsent(PrimerId.roleOf(hit.oligoId()), k -> new HashMap<>())
                            .merge(flank, 1, Integer::sum);
                }
            }
            Map<PrimerId.Role, List<String>> flanks = new HashMap<>();
            counts.forEach((role, byFlank) -> flanks.put(role, byFlank.entrySet().stream()
                    .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .limit(MAX_REFERENCE_WINDOWS).map(Map.Entry::getKey).toList()));
            return flanks;
        }
    }

    // The fragment of a lost read pair is first counted informative by its first primer site at the locus; its
    // other sites at the locus (the other mate's) are kept for the classing. ReadLevelCaller.call skips a fragment
    // already informative, which gives the same counts.

    static boolean atProductLocus(Site hit, String sequence, int shortest, List<String> flanks) {
        if (sequence == null || flanks == null || flanks.isEmpty()) {
            return true;
        }
        String flank = flank(sequence, hit, flankLength(hit, shortest));
        if (flank == null) {
            return true;
        }
        for (String reference : flanks) {
            int length = Math.min(flank.length(), reference.length());
            if (editDistance(flank, reference, length) <= (int) (maxLocusDivergence * length)) {
                return true;
            }
        }
        return false;
    }

    static int flankLength(Site hit, int shortest) {
        return Math.min(locusWindow, shortest - hit.oligoLength());
    }

    static String flank(String sequence, Site hit, int length) {
        if (length < minLocusWindow) {
            return null;
        }
        if (hit.plus()) {
            int from = hit.fullEnd();
            return from + length > sequence.length() ? null
                    : sequence.substring(from, from + length).toUpperCase(Locale.ROOT);
        }
        int to = hit.fullStart() - 1;
        return to - length < 0 || to > sequence.length() ? null
                : dnaReverseComplement(sequence.substring(to - length, to).toUpperCase(Locale.ROOT));
    }

    static int editDistance(String a, String b, int length) {
        int[] previous = new int[length + 1];
        int[] current = new int[length + 1];
        for (int j = 0; j <= length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= length; i++) {
            current[0] = i;
            for (int j = 1; j <= length; j++) {
                int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[length];
    }

    static List<Site> pcrPrimerHits(Hits reads, PrimerId.Assay group) {
        if (group == null) {
            return List.of();
        }
        List<String> ids = new ArrayList<>(group.forward());
        ids.addAll(group.reverse());
        return reads.of(ids);
    }

    static List<List<ReportRow>> splitBySize(List<ReportRow> rows) {
        List<ReportRow> sorted = new ArrayList<>(rows);
        sorted.sort(Comparator.comparingInt(ReportRow::size));
        List<List<ReportRow>> products = new ArrayList<>();
        int previous = Integer.MIN_VALUE;
        for (ReportRow row : sorted) {
            if (products.isEmpty() || row.size() - previous > GAP) {
                products.add(new ArrayList<>());
            }
            products.getLast().add(row);
            previous = row.size();
        }
        return products;
    }

    static boolean overlaps(Product a, Product b) {
        return a.sizes.stream().anyMatch(size -> ProductSizes.sameProduct(b.sizes, size));
    }

    /** report.tsv rows with read counts, by sample: {assay, size, supporting, informative, ProbeDetected}. */
    static Map<String, List<String[]>> reportRows(Path report) throws IOException {
        Map<String, List<String[]>> rows = new HashMap<>();
        List<String> lines = Files.readAllLines(report, StandardCharsets.UTF_8);
        List<String> header = List.of(lines.getFirst().split("\t", -1));
        int sample = header.indexOf("Sample");
        int assay = header.indexOf("Assay");
        int size = header.indexOf("AmpliconSize");
        int supporting = header.indexOf("ReadsSupporting");
        int informative = header.indexOf("ReadsInformative");
        int probe = header.indexOf("ProbeDetected");
        require(sample >= 0 && assay >= 0 && size >= 0 && supporting >= 0 && informative >= 0 && probe >= 0,
                "report.tsv lacks a column");
        for (String line : lines.subList(1, lines.size())) {
            String[] f = line.split("\t", -1);
            if (f.length == header.size() && !f[supporting].isEmpty()) {
                rows.computeIfAbsent(f[sample], k -> new ArrayList<>())
                        .add(new String[]{f[assay], f[size], f[supporting], f[informative], f[probe]});
            }
        }
        return rows;
    }

    static int fastqRecords(Path gz) throws IOException {
        int lines = 0;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new GZIPInputStream(
                Files.newInputStream(gz)), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                // Blank lines are skipped, as FastqRecords skips them.
                if (!line.isBlank()) {
                    lines++;
                }
            }
        }
        require(lines % 4 == 0, "not a FASTQ of 4-line records: " + gz);
        return lines / 4;
    }

    static int index(String type) {
        for (int i = 0; i < CLASSES.length; i++) {
            if (CLASSES[i].equals(type)) {
                return i;
            }
        }
        throw new IllegalArgumentException(type);
    }

    static boolean iupac(char code, char base) {
        String bases = switch (code) {
            case 'A' -> "A"; case 'C' -> "C"; case 'G' -> "G"; case 'T' -> "T";
            case 'R' -> "AG"; case 'Y' -> "CT"; case 'S' -> "CG"; case 'W' -> "AT"; case 'K' -> "GT";
            case 'M' -> "AC"; case 'B' -> "CGT"; case 'D' -> "AGT"; case 'H' -> "ACT"; case 'V' -> "ACG";
            case 'N' -> "ACGT";
            default -> "";
        };
        return bases.indexOf(base) >= 0;
    }

    /** As Dna.reverseComplement: any base but A, C, G, T becomes N. */
    static String dnaReverseComplement(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = s.length() - 1; i >= 0; i--) {
            out.append(switch (s.charAt(i)) {
                case 'A' -> 'T'; case 'T' -> 'A'; case 'C' -> 'G'; case 'G' -> 'C';
                default -> 'N';
            });
        }
        return out.toString();
    }

    /** A primer's reverse complement, its IUPAC codes kept. */
    static String iupacReverseComplement(String s) {
        StringBuilder out = new StringBuilder(s.length());
        for (int i = s.length() - 1; i >= 0; i--) {
            char c = s.charAt(i);
            out.append(switch (c) {
                case 'A' -> 'T'; case 'T' -> 'A'; case 'C' -> 'G'; case 'G' -> 'C';
                case 'R' -> 'Y'; case 'Y' -> 'R'; case 'K' -> 'M'; case 'M' -> 'K';
                case 'B' -> 'V'; case 'V' -> 'B'; case 'D' -> 'H'; case 'H' -> 'D';
                default -> c;
            });
        }
        return out.toString();
    }

    static void write(Path path, String header, List<String> lines) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write(header);
            writer.write('\n');
            for (String line : lines) {
                writer.write(line);
                writer.write('\n');
            }
        }
    }

    static int staticInt(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.getInt(null);
    }

    static double staticDouble(Class<?> type, String name) throws ReflectiveOperationException {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.getDouble(null);
    }

    static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalStateException(message);
        }
    }
}
