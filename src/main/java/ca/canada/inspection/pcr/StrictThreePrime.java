package ca.canada.inspection.pcr;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * The assays of a primer file that rely on a mismatch at a primer's 3' end to stay negative, as a header declares
 * with {@code 3p=strict} after a primer's ID ({@code >BA-F ta=62 3p=strict}), since 3.1. An allele-specific or
 * species-discriminating assay is read that way: its 3' mismatch is what tells two templates apart. None of such an
 * assay's sites is kept by the flag line ({@code --3p-flag-penalty}, {@link AmpliconOptions#flags}): a product the 3'
 * rule refuses is no product of it, as up to 3.0.
 */
public final class StrictThreePrime {
    /** The header word that declares it. */
    static final String KEY = "3p";
    /** Its one value. */
    static final String STRICT = "strict";

    private StrictThreePrime() {
    }

    /**
     * Reads {@code 3p=strict} from the primers' header descriptions: an assay's on any of its primers. Each assay on
     * its own: assays sharing a reaction ({@code mix=}) may be read differently.
     *
     * @param descriptions header text following the primer ID, per primer ID as written in the file
     * @return the assays that declare it
     * @throws IllegalArgumentException for a value other than {@code strict}
     */
    public static Set<String> fromHeaders(Map<String, String> descriptions) {
        Set<String> strict = new TreeSet<>();
        HeaderLabels.forEach(descriptions, Set.of(KEY), label -> {
            if (!label.value().toLowerCase(Locale.ROOT).equals(STRICT)) {
                throw new IllegalArgumentException("Primer " + label.primerId() + " declares " + label.word()
                        + ": " + KEY + "= takes one value, " + STRICT + " (" + KEY + "=" + STRICT + ": the assay"
                        + " relies on a 3' mismatch, and the 3' rule alone refusing a product is no product of it)");
            }
            strict.add(label.assay());
        });
        return Set.copyOf(strict);
    }
}
