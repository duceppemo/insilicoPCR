package ca.canada.inspection.pcr;

import ca.canada.inspection.util.Numbers;

import java.util.Set;

/**
 * Parameters controlling which primer and probe sites are accepted and which
 * forward/reverse site pairs are reported as amplicons.
 *
 * @param threePrimeWindow      number of bases at the primer 3' end checked separately
 * @param maxThreePrimePenalty  maximum weighted 3' penalty tolerated inside the window
 *                              (see {@link ca.canada.inspection.model.Site#threePrimePenalty(int)})
 * @param threePrimeFlagPenalty the flag line ({@code --3p-flag-penalty}, since 3.1): a primer's site that the Tm
 *                              rule accepts and whose 3' penalty is above {@code maxThreePrimePenalty} and at most
 *                              this is kept as a flagged site ({@link #flags}): its products are reported as the 3'
 *                              rule alone refusing them, neither positive nor negative. 0, or a value at or below
 *                              {@code maxThreePrimePenalty}: none is
 * @param strictThreePrime      the assays whose primer file declares {@code 3p=strict}: they rely on a 3' mismatch
 *                              to stay negative, and none of their sites is flagged
 * @param minAmpliconLength     minimum reported amplicon length in bp (0 = no limit)
 * @param maxAmpliconLength     maximum reported amplicon length in bp (0 = no limit)
 * @param tmGate                the Tm rule a primer or probe site must pass ({@code --anneal-temp}, since 2.0):
 *                              the Tm of the oligo where the site's alignment puts it ({@link TmGate.Placement},
 *                              since 3.0)
 */
public record AmpliconOptions(
        int threePrimeWindow,
        int maxThreePrimePenalty,
        int threePrimeFlagPenalty,
        int minAmpliconLength,
        int maxAmpliconLength,
        TmGate tmGate,
        Set<String> strictThreePrime
) {
    public static final int DEFAULT_THREE_PRIME_WINDOW = 5;
    public static final int DEFAULT_THREE_PRIME_PENALTY = 0;
    /**
     * The flag line of the command line and the application: none (0) since 3.1.1, so that the 3' rule is that of 3.0
     * unless a run asks for the call. 3.1.0 had 3 (any single mismatch in the 3' window but a G/C one on the
     * terminal base, or two away from the last base); the data set held to judge the call (Kayama et al. 2021,
     * validation/results/2026-12-05_v3.1.0_kayama2021) held too few such products to judge it, and the validation
     * protocol turns the call off by default until another data set does.
     */
    public static final int DEFAULT_THREE_PRIME_FLAG_PENALTY = 0;
    /**
     * The 5' bases of a primer whose differences from the template are reported as unpaired 5' bases, not as
     * mismatches (the {@code 5PrimeUnpaired} columns): up to 2.x BLAST trimmed terminal mismatches, so a single SNP
     * near the 5' end showed up as several unaligned bases. They do not decide whether a site is accepted, its Tm
     * does; the FASTQ bait leaves them out of its k-mers. The 1.x option {@code --5p-truncation}, at its default.
     */
    public static final int FIVE_PRIME_FREE = 5;
    public static final int DEFAULT_MIN_AMPLICON_LENGTH = 0;
    public static final int DEFAULT_MAX_AMPLICON_LENGTH = 5_000;

    public AmpliconOptions {
        // Named as the command line names them: the window's dialogs check their values first.
        Numbers.requireNonNegative(threePrimeWindow, "--3p-window");
        Numbers.requireNonNegative(maxThreePrimePenalty, "--3p-penalty");
        Numbers.requireNonNegative(threePrimeFlagPenalty, "--3p-flag-penalty");
        Numbers.requireNonNegative(minAmpliconLength, "--min-length");
        Numbers.requireNonNegative(maxAmpliconLength, "-l (--max-length)");
        if (!lengthsInOrder(minAmpliconLength, maxAmpliconLength)) {
            throw new IllegalArgumentException("--min-length (" + minAmpliconLength + ") is larger than -l"
                    + " (--max-length, " + maxAmpliconLength + "): no product could be reported");
        }
        if (tmGate == null) {
            throw new IllegalArgumentException("The Tm rule (--anneal-temp, --tm-margin) must be given");
        }
        strictThreePrime = strictThreePrime == null ? Set.of() : Set.copyOf(strictThreePrime);
    }

    /** Options without a flag line ({@code --3p-flag-penalty 0}): the 3' rule as up to 3.0. */
    public AmpliconOptions(int threePrimeWindow, int maxThreePrimePenalty, int minAmpliconLength,
                           int maxAmpliconLength, TmGate tmGate) {
        this(threePrimeWindow, maxThreePrimePenalty, 0, minAmpliconLength, maxAmpliconLength, tmGate, Set.of());
    }

    /** These options with the Tm gate {@code gate}. */
    public AmpliconOptions withTmGate(TmGate gate) {
        return new AmpliconOptions(threePrimeWindow, maxThreePrimePenalty, threePrimeFlagPenalty, minAmpliconLength,
                maxAmpliconLength, gate, strictThreePrime);
    }

    /** These options with {@code assays} declaring {@code 3p=strict}: none of their sites is flagged. */
    public AmpliconOptions withStrictThreePrime(Set<String> assays) {
        return new AmpliconOptions(threePrimeWindow, maxThreePrimePenalty, threePrimeFlagPenalty, minAmpliconLength,
                maxAmpliconLength, tmGate, assays);
    }

    /**
     * These options without a flag line: what the read-level steps judge sites by until they report flagged
     * products themselves (their products are those of the 3' rule as up to 3.0).
     */
    public AmpliconOptions withoutThreePrimeFlag() {
        return threePrimeFlagPenalty == 0 ? this : new AmpliconOptions(threePrimeWindow, maxThreePrimePenalty, 0,
                minAmpliconLength, maxAmpliconLength, tmGate, strictThreePrime);
    }

    /** Whether some site can be flagged: a flag line above {@code --3p-penalty}. */
    public boolean flagsAny() {
        return threePrimeFlagPenalty > maxThreePrimePenalty;
    }

    /**
     * Whether a site of primer {@code oligoId} of 3' penalty {@code penalty} is a flagged one: refused by the 3' rule,
     * at most the flag line, and of an assay that does not declare {@code 3p=strict}. Never a probe's: a probe does
     * not extend.
     */
    public boolean flags(String oligoId, int penalty) {
        return penalty > maxThreePrimePenalty && penalty <= threePrimeFlagPenalty && flagsSitesOf(oligoId);
    }

    /**
     * Whether a site of {@code oligoId} can be flagged at all: a primer (not a probe) of an assay that does not
     * declare {@code 3p=strict}, under a flag line above {@code --3p-penalty}.
     */
    public boolean flagsSitesOf(String oligoId) {
        if (!flagsAny() || PrimerId.isProbe(oligoId)) {
            return false;
        }
        PrimerId parsed = PrimerId.parse(oligoId);
        return !strictThreePrime.contains(parsed == null ? oligoId : parsed.assay());
    }

    /** Whether a product length range is one: the minimum at most the maximum, 0 being no maximum. */
    public static boolean lengthsInOrder(int minLength, int maxLength) {
        return maxLength <= 0 || minLength <= maxLength;
    }

    /** The defaults of the command line and the application. */
    public static AmpliconOptions defaults() {
        return builder().build();
    }

    /** Options starting from the defaults, each set by name: ints by position are easily swapped. */
    public static Builder builder() {
        return new Builder();
    }

    /** The one place the defaults are applied, for the command line and the application alike. */
    public static final class Builder {
        private int threePrimeWindow = DEFAULT_THREE_PRIME_WINDOW;
        private int threePrimePenalty = DEFAULT_THREE_PRIME_PENALTY;
        private int threePrimeFlagPenalty = DEFAULT_THREE_PRIME_FLAG_PENALTY;
        private int minLength = DEFAULT_MIN_AMPLICON_LENGTH;
        private int maxLength = DEFAULT_MAX_AMPLICON_LENGTH;
        private TmGate tmGate = TmGate.DEFAULT;

        private Builder() {
        }

        public Builder threePrimeWindow(int threePrimeWindow) {
            this.threePrimeWindow = threePrimeWindow;
            return this;
        }

        public Builder threePrimePenalty(int threePrimePenalty) {
            this.threePrimePenalty = threePrimePenalty;
            return this;
        }

        /** The flag line ({@code --3p-flag-penalty}); 0: none. */
        public Builder threePrimeFlagPenalty(int threePrimeFlagPenalty) {
            this.threePrimeFlagPenalty = threePrimeFlagPenalty;
            return this;
        }

        public Builder minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /** 0: no limit. */
        public Builder maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** Default: {@link TmGate#DEFAULT}. */
        public Builder tmGate(TmGate tmGate) {
            this.tmGate = tmGate;
            return this;
        }

        /** @throws IllegalArgumentException for a negative value, or a minimum above the maximum */
        public AmpliconOptions build() {
            return new AmpliconOptions(threePrimeWindow, threePrimePenalty, threePrimeFlagPenalty, minLength,
                    maxLength, tmGate, Set.of());
        }
    }
}
