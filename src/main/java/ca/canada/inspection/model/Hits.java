package ca.canada.inspection.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * The accepted primer and probe sites on a set of sequences, with those sequences' descriptions: a
 * sample's contigs, or the reads a FASTQ-mode search looks at. What the amplicon calling
 * works on; a {@link Sample} holds the hits on its own sequences, and the read searches
 * make one of their own, without making a sample of their reads.
 */
public final class Hits {
    private final HashMap<String, ArrayList<Site>> byOligo = new HashMap<>();
    private final HashMap<String, String> descriptions = new HashMap<>();
    /** Primer hits whose 3' end runs off the end of a contig, by oligo: for the split warning only. */
    private final HashMap<String, ArrayList<Site>> cutByEnd = new HashMap<>();
    /** The circular sequences, each with its length as a circle ({@link ca.canada.inspection.util.Circles}). */
    private final HashMap<String, Integer> circles = new HashMap<>();
    /** The length of each sequence searched, by ID: what the split check asks of contig ends. */
    private final HashMap<String, Integer> lengths = new HashMap<>();
    /** The best site each oligo has that the Tm rule rejected, by oligo: why an assay made no product. */
    private final HashMap<String, NearMiss> nearMisses = new HashMap<>();
    /** Of each oligo's rejected sites that pass the 3' rule, the one that melts highest. */
    private final HashMap<String, NearMiss> nearestToAccepted = new HashMap<>();
    /** The sites of each probe the rules rejected, by oligo: a contig's, for the products without their probe. */
    private final HashMap<String, ArrayList<Site>> rejectedProbes = new HashMap<>();
    /** Results worked out from the hits and descriptions (the products), until either changes. */
    private final HashMap<Key<?>, Object> derived = new HashMap<>();

    /** Adds an accepted hit of oligo {@code oligoId}. */
    public synchronized void add(String oligoId, Site hit) {
        byOligo.computeIfAbsent(oligoId, ignored -> new ArrayList<>()).add(hit);
        derived.clear();
    }

    /** Adds an accepted hit of oligo {@code oligoId} whose site melts at {@code tm} °C (the Tm rule's). */
    public void add(String oligoId, Site hit, double tm) {
        add(oligoId, hit.withTm(tm));
    }

    /** Records a site of {@code oligoId} the Tm rule rejected; kept when closer to passing than the one kept so far. */
    public synchronized void nearMiss(String oligoId, NearMiss miss) {
        nearMisses.merge(oligoId, miss, (kept, offered) -> offered.closerThan(kept) ? offered : kept);
        if (!miss.failsThreePrimeRule()) {
            nearestToAccepted.merge(oligoId, miss, (kept, offered) -> offered.nearerToAcceptedThan(kept) ? offered : kept);
        }
    }

    /** The best rejected site of each oligo ({@link #nearMiss}), by oligo ID; a copy. */
    public synchronized Map<String, NearMiss> nearMisses() {
        return Map.copyOf(nearMisses);
    }

    /**
     * Of each oligo's rejected sites that pass the 3' rule, the one that melts highest, by oligo ID; a copy. It
     * need not be the oligo's best rejected site ({@link #nearMisses}), which is the one most like the oligo.
     */
    public synchronized Map<String, NearMiss> nearestToAccepted() {
        return Map.copyOf(nearestToAccepted);
    }

    /**
     * Keeps a site of probe {@code oligoId} the rules rejected: for a product without an accepted site of its
     * probe, whose best rejected site in it the report gives.
     */
    public synchronized void addRejectedProbe(String oligoId, Site site) {
        rejectedProbes.computeIfAbsent(oligoId, ignored -> new ArrayList<>()).add(site);
        derived.clear();
    }

    /** The rejected sites kept of each probe ({@link #addRejectedProbe}), by oligo ID; a copy. */
    public synchronized Map<String, List<Site>> rejectedProbes() {
        HashMap<String, List<Site>> copy = new HashMap<>();
        rejectedProbes.forEach((key, value) -> copy.put(key, List.copyOf(value)));
        return Map.copyOf(copy);
    }

    /** Records the description of sequence {@code id} (the FASTA header after the ID). */
    public synchronized void describe(String id, String description) {
        descriptions.put(id, description);
        derived.clear();
    }

    /** Records the descriptions and lengths of the sequences searched (a {@code FastaSummary} of them). */
    public synchronized void describeAll(Map<String, String> descriptions, Map<String, Integer> lengths) {
        this.descriptions.putAll(descriptions);
        this.lengths.putAll(lengths);
        derived.clear();
    }

    /** The length of each sequence searched, by ID ({@link #describeAll}); a copy, empty when none was recorded. */
    public synchronized Map<String, Integer> lengths() {
        return Map.copyOf(lengths);
    }

    /**
     * Adds a hit of oligo {@code oligoId} whose 3' end runs off the end of its contig: not a site a product is
     * made from, but where one could span the break ({@code SplitAcrossContigs}).
     */
    public synchronized void addCutByEnd(String oligoId, Site hit) {
        cutByEnd.computeIfAbsent(oligoId, ignored -> new ArrayList<>()).add(hit);
    }

    /** The hits of {@code oligoIds} cut by a contig end ({@link #addCutByEnd}), in that order. */
    public synchronized List<Site> cutByEnd(Collection<String> oligoIds) {
        List<Site> hits = new ArrayList<>();
        for (String id : oligoIds) {
            hits.addAll(cutByEnd.getOrDefault(id, new ArrayList<>()));
        }
        return hits;
    }

    /** Records that sequence {@code id} is a circle of {@code length} bases: its products may cross its origin. */
    public synchronized void circular(String id, int length) {
        circles.put(id, length);
        derived.clear();
    }

    /** The circular sequences' lengths as circles, by sequence ID; a copy. */
    public synchronized Map<String, Integer> circles() {
        return Map.copyOf(circles);
    }

    /** The hits of each oligo, by oligo ID; a copy, in no particular order. */
    public synchronized Map<String, List<Site>> byOligo() {
        HashMap<String, List<Site>> copy = new HashMap<>();
        byOligo.forEach((key, value) -> copy.put(key, List.copyOf(value)));
        return Map.copyOf(copy);
    }

    /** Sequence descriptions, by sequence ID; a copy. */
    public synchronized Map<String, String> descriptions() {
        return Map.copyOf(descriptions);
    }

    /** The hits of {@code oligoIds}, in that order. */
    public synchronized List<Site> of(Collection<String> oligoIds) {
        List<Site> hits = new ArrayList<>();
        for (String id : oligoIds) {
            List<Site> ofId = byOligo.get(id);
            if (ofId != null) {
                hits.addAll(ofId);
            }
        }
        return hits;
    }

    /** The hits {@code keep} keeps, with every description and length. */
    public synchronized Hits filtered(Predicate<Site> keep) {
        Hits kept = new Hits();
        kept.descriptions.putAll(descriptions);
        kept.lengths.putAll(lengths);
        kept.circles.putAll(circles);
        kept.nearMisses.putAll(nearMisses);
        kept.nearestToAccepted.putAll(nearestToAccepted);
        rejectedProbes.forEach((oligo, sites) -> kept.rejectedProbes.put(oligo, new ArrayList<>(sites)));
        byOligo.forEach((oligo, hits) -> hits.stream().filter(keep).forEach(hit -> kept.add(oligo, hit)));
        return kept;
    }

    /**
     * What a result worked out from the hits is found under: a key of its own type, so that what
     * is kept is given back as what was put, without a cast where it is asked for.
     *
     * @param <T> the result's type
     */
    public interface Key<T> {
    }

    /**
     * What {@code compute} gives for {@code key}, worked out once while the hits and
     * descriptions stay as they are: several steps of a run ask for the same products.
     */
    public synchronized <T> T derived(Key<T> key, Supplier<T> compute) {
        Object value = derived.get(key);
        if (value == null) {
            value = compute.get();
            derived.put(key, value);
        }
        @SuppressWarnings("unchecked") // put under its key, of its key's type
        T result = (T) value;
        return result;
    }
}
