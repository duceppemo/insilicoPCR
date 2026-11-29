package ca.canada.inspection.util;

import java.util.ArrayList;
import java.util.List;

/**
 * The IUPAC letters of an oligo: {@code A}, {@code C}, {@code G} and {@code T}, and the degenerate codes that
 * stand for two, three or four of them ({@code R}, {@code Y}, {@code S}, {@code W}, {@code K}, {@code M},
 * {@code B}, {@code D}, {@code H}, {@code V}, {@code N}).
 */
public final class Iupac {

    /**
     * The bases of each degenerate code, in the order its sequences are numbered: as the primer file's page of the
     * documentation lists them.
     */
    private static final String[] ORDER = new String[128];

    static {
        ORDER['R'] = "AG";
        ORDER['Y'] = "TC";
        ORDER['S'] = "GC";
        ORDER['W'] = "AT";
        ORDER['K'] = "TG";
        ORDER['M'] = "AC";
        ORDER['B'] = "TGC";
        ORDER['D'] = "ATG";
        ORDER['H'] = "ATC";
        ORDER['V'] = "ACG";
        ORDER['N'] = "ATCG";
    }

    private Iupac() {
    }

    /** Whether {@code letter} is a code of more than one base. */
    public static boolean isDegenerate(char letter) {
        return letter < ORDER.length && ORDER[letter] != null;
    }

    /** Whether {@code oligo} (upper case) holds a degenerate code. */
    public static boolean isDegenerate(String oligo) {
        for (int i = 0; i < oligo.length(); i++) {
            if (isDegenerate(oligo.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    /** The bases a degenerate {@code letter} stands for, in the order its sequences are numbered; itself otherwise. */
    public static String bases(char letter) {
        return isDegenerate(letter) ? ORDER[letter] : String.valueOf(letter);
    }

    /** How many sequences {@code oligo} (upper case) stands for; {@link Long#MAX_VALUE} when more than that. */
    public static long sequences(String oligo) {
        long count = 1;
        for (int i = 0; i < oligo.length(); i++) {
            int bases = bases(oligo.charAt(i)).length();
            if (count > Long.MAX_VALUE / bases) {
                return Long.MAX_VALUE;
            }
            count *= bases;
        }
        return count;
    }

    /**
     * Every sequence {@code oligo} (upper case) stands for. The degenerate base nearest the 5' end changes slowest
     * and the one nearest the 3' end fastest, each code's bases in the order of {@link #bases}.
     */
    public static List<String> expand(String oligo) {
        List<String> expanded = new ArrayList<>();
        expand(oligo.toCharArray(), 0, expanded);
        return expanded;
    }

    private static void expand(char[] sequence, int start, List<String> output) {
        for (int i = start; i < sequence.length; i++) {
            char original = sequence[i];
            if (!isDegenerate(original)) {
                continue;
            }
            for (char replacement : ORDER[original].toCharArray()) {
                sequence[i] = replacement;
                expand(sequence, i + 1, output);
            }
            sequence[i] = original;
            return;
        }
        output.add(new String(sequence));
    }
}
