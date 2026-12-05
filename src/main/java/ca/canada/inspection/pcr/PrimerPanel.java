package ca.canada.inspection.pcr;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * The primers of a run, read once: each oligo's sequence by its ID (a degenerate primer as
 * it is written, with its IUPAC codes), the assays they form, which of them have
 * a probe, and the product sizes, reactions and annealing temperatures the primer file declares.
 */
public final class PrimerPanel {

    private final Map<String, String> sequences;
    /** Each sequence searched, by the name it is searched under ({@link #expanded}). */
    private final Map<String, Searched> searched;
    private final Map<String, PrimerId.Assay> assays;
    private final Set<String> assaysWithProbe;
    private final ExpectedSizes expectedSizes;
    private final MixGroups mixGroups;
    private final AnnealTemps annealTemps;
    /** The assays that declare {@code 3p=strict} ({@link StrictThreePrime}). */
    private final Set<String> strictThreePrime;

    private PrimerPanel(Map<String, String> sequences, ExpectedSizes expectedSizes, MixGroups mixGroups,
                        AnnealTemps annealTemps, Set<String> strictThreePrime) {
        this.sequences = Collections.unmodifiableMap(new LinkedHashMap<>(sequences));
        Map<String, Searched> each = new LinkedHashMap<>();
        this.sequences.forEach((id, sequence) -> {
            String bases = sequence.toUpperCase(java.util.Locale.ROOT);
            if (!ca.canada.inspection.util.Iupac.isDegenerate(bases)) {
                each.put(id, new Searched(id, sequence));
                return;
            }
            List<String> all = ca.canada.inspection.util.Iupac.expand(bases);
            for (int i = 0; i < all.size(); i++) {
                String name = id + "_" + i;
                while (this.sequences.containsKey(name) || each.containsKey(name)) {
                    name += "_";
                }
                each.put(name, new Searched(id, all.get(i)));
            }
        });
        this.searched = Collections.unmodifiableMap(each);
        // Read-only all the way down: every step shares these groups.
        Map<String, PrimerId.Assay> grouped = new LinkedHashMap<>();
        PrimerId.byAssay(this.sequences.keySet()).forEach((assay, primers) -> grouped.put(assay, new PrimerId.Assay(
                List.copyOf(primers.forward()), List.copyOf(primers.reverse()), List.copyOf(primers.probe()))));
        // Those that can give a product, a forward and a reverse primer: PrimerService rejects a primer file with
        // any other, and a panel built in a test may hold fewer primers (two maps, of all and of these, differed
        // in tests only, and the steps used either).
        grouped.values().removeIf(primers -> !primers.isComplete());
        this.assays = Collections.unmodifiableMap(grouped);
        Set<String> withProbe = new TreeSet<>();
        assays.forEach((assay, primers) -> {
            if (primers.hasProbe()) {
                withProbe.add(assay);
            }
        });
        this.assaysWithProbe = Collections.unmodifiableSet(withProbe);
        this.expectedSizes = Objects.requireNonNull(expectedSizes, "expectedSizes");
        this.mixGroups = Objects.requireNonNull(mixGroups, "mixGroups");
        this.annealTemps = Objects.requireNonNull(annealTemps, "annealTemps");
        this.strictThreePrime = Set.copyOf(strictThreePrime);
    }

    /** A panel declaring no product sizes. */
    public static PrimerPanel of(Map<String, String> sequences) {
        return of(sequences, ExpectedSizes.NONE);
    }

    /** A panel whose assays are each run on their own. */
    public static PrimerPanel of(Map<String, String> sequences, ExpectedSizes expectedSizes) {
        return of(sequences, expectedSizes, MixGroups.NONE);
    }

    public static PrimerPanel of(Map<String, String> sequences, ExpectedSizes expectedSizes, MixGroups mixGroups) {
        return of(sequences, expectedSizes, mixGroups, AnnealTemps.NONE);
    }

    public static PrimerPanel of(Map<String, String> sequences, ExpectedSizes expectedSizes, MixGroups mixGroups,
                                 AnnealTemps annealTemps) {
        return of(sequences, expectedSizes, mixGroups, annealTemps, Set.of());
    }

    /** As the primer file declares it, {@code 3p=strict} included ({@link StrictThreePrime}). */
    public static PrimerPanel of(Map<String, String> sequences, ExpectedSizes expectedSizes, MixGroups mixGroups,
                                 AnnealTemps annealTemps, Set<String> strictThreePrime) {
        return new PrimerPanel(sequences, expectedSizes, mixGroups, annealTemps, strictThreePrime);
    }

    /** The primer file as it was when this panel was read from it; {@code null} for a panel not read from a file. */
    private ca.canada.inspection.util.FileStamp source;

    /** This panel, read from {@code source}: its path, size, time of last change and checksum then. */
    public PrimerPanel readFrom(ca.canada.inspection.util.FileStamp source) {
        this.source = source;
        return this;
    }

    /** The primer file as it was when the panel was read from it, or {@code null}. */
    public ca.canada.inspection.util.FileStamp source() {
        return source;
    }

    /** Sequences by oligo ID, in the order of the primer file. */
    public Map<String, String> sequences() {
        return sequences;
    }

    /**
     * One of the sequences an oligo stands for, as it is searched for: an oligo of A, C, G and T has one, itself.
     *
     * @param oligoId  the oligo, by its ID in the primer file
     * @param sequence the sequence, of A, C, G and T
     */
    public record Searched(String oligoId, String sequence) {
    }

    /**
     * The sequences the oligos stand for, each as an oligo of A, C, G and T, by the name it is searched under:
     * what the search for primer sites looks for, and what the read bait takes. Each sequence is judged as an
     * oligo of its own. An oligo without a degenerate base is under its own ID; the sequences of a degenerate one
     * under its ID and {@code _0}, {@code _1}, and so on, in the order of
     * {@link ca.canada.inspection.util.Iupac#expand} (with further {@code _} where another oligo has that ID).
     */
    public Map<String, String> expanded() {
        Map<String, String> expanded = new LinkedHashMap<>();
        searched.forEach((name, one) -> expanded.put(name, one.sequence()));
        return expanded;
    }

    /** The sequence searched under {@code name} ({@link #expanded}), with its oligo; {@code null} for a name that is none. */
    public Searched searched(String name) {
        return searched.get(name);
    }

    /** The degenerate oligos, in the order of the primer file, each with how many sequences it stands for. */
    public Map<String, Long> degenerate() {
        Map<String, Long> folds = new LinkedHashMap<>();
        sequences.forEach((id, sequence) -> {
            long fold = ca.canada.inspection.util.Iupac.sequences(sequence.toUpperCase(java.util.Locale.ROOT));
            if (fold > 1) {
                folds.put(id, fold);
            }
        });
        return folds;
    }

    public Set<String> ids() {
        return sequences.keySet();
    }

    /** The sequence of an oligo, or {@code null} when the panel has none of that ID. */
    public String sequence(String id) {
        return sequences.get(id);
    }

    /** The length of an oligo, 0 when the panel has none of that ID. */
    public int length(String id) {
        String sequence = sequences.get(id);
        return sequence == null ? 0 : sequence.length();
    }

    /** The assays that can give a product (a forward and a reverse primer), by name in name order, with their oligo IDs by role. */
    public Map<String, PrimerId.Assay> assays() {
        return assays;
    }

    /**
     * Assays with a probe in the primer file. Such an assay needs its probe within the product,
     * while an assay without one is reported on its primers alone, so both kinds can be mixed.
     */
    public Set<String> assaysWithProbe() {
        return assaysWithProbe;
    }

    /** Whether the report has probe columns: at least one assay has a probe. */
    public boolean anyProbe() {
        return !assaysWithProbe.isEmpty();
    }

    /** The product sizes the primer file declares ({@code size=}, {@code other=}). */
    public ExpectedSizes expectedSizes() {
        return expectedSizes;
    }

    /** Which assays share a reaction ({@code mix=}), and so pair across assays. */
    public MixGroups mixGroups() {
        return mixGroups;
    }

    /** The annealing temperatures the primer file declares ({@code ta=}), by assay. */
    public AnnealTemps annealTemps() {
        return annealTemps;
    }

    /** The assays whose primer file declares {@code 3p=strict} (since 3.1, {@link StrictThreePrime}). */
    public Set<String> strictThreePrime() {
        return strictThreePrime;
    }
}
