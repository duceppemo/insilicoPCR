import ca.canada.inspection.thermo.Thal;
import java.io.*;
import java.util.*;

/** The Tm of an oligo on given stretches of template, with the release's own Tm code (as SiteScan does it).
 *  Reads lines "key TAB oligo TAB stretch" (the stretch in the oligo's sense, a few bases longer than it) and
 *  prints "key TAB best Tm over every window of the oligo's length in the stretch".
 *  Arguments: Mg2+ mM, dNTP mM, oligo nM. */
public class SiteTm {
    static String rc(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = s.length() - 1; i >= 0; i--) {
            char c = s.charAt(i);
            b.append(switch (c) { case 'A' -> 'T'; case 'C' -> 'G'; case 'G' -> 'C'; case 'T' -> 'A'; default -> 'N'; });
        }
        return b.toString();
    }
    static List<String> expand(String oligo) {
        Map<Character, String> m = Map.of('R', "AG", 'Y', "CT", 'K', "GT", 'M', "AC", 'S', "CG", 'W', "AT");
        List<String> out = new ArrayList<>(List.of(""));
        for (char c : oligo.toCharArray()) {
            String opts = m.getOrDefault(c, String.valueOf(c));
            List<String> next = new ArrayList<>();
            for (String p : out) for (char o : opts.toCharArray()) next.add(p + o);
            out = next;
        }
        return out;
    }
    public static void main(String[] a) throws Exception {
        Thal.Args args = new Thal.Args(Thal.Type.ANY, Thal.MAX_LOOP, 50, Double.parseDouble(a[0]),
                Double.parseDouble(a[1]), Double.parseDouble(a[2]), Thal.TEMP_KELVIN);
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
        for (String line; (line = in.readLine()) != null; ) {
            String[] f = line.split("\t");
            double best = -999;
            for (String oligo : expand(f[1].toUpperCase())) {
                int n = oligo.length();
                String stretch = f[2].toUpperCase();
                for (int s = 0; s + n <= stretch.length(); s++) {
                    Thal.Result r = Thal.placed(oligo, rc(stretch.substring(s, s + n)), n + 1, n + 1, args);
                    best = Math.max(best, r.found() && r.dH() < 0 ? r.tm() : Math.min(0, r.tm()));
                }
            }
            System.out.printf(Locale.ROOT, "%s\t%.1f%n", f[0], best);
        }
    }
}
