import ca.canada.inspection.thermo.Thal;
import java.nio.file.*;
import java.util.*;

/** For each primer of a FASTA file and each sequence of a folder: the best placed Tm over every window of the
 *  primer's length on either strand, among windows whose last five bases pair with the primer's 3' end, and over all.
 *  java SiteScan.java primers.fasta folder mg dntp oligo_nM [decimals]: the Tms with one decimal, or as many as given
 *  (a Tm of 50.9986 is 51.0 with one decimal, and does not reach 51). */
public class SiteScan {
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
        double na = 50, mg = Double.parseDouble(a[2]), dntp = Double.parseDouble(a[3]), conc = Double.parseDouble(a[4]);
        int decimals = a.length > 5 ? Integer.parseInt(a[5]) : 1;
        String line = "%s\t%s\t%." + decimals + "f\t%." + decimals + "f%n";
        Thal.Args args = new Thal.Args(Thal.Type.ANY, Thal.MAX_LOOP, na, mg, dntp, conc, Thal.TEMP_KELVIN);
        List<String> lines = Files.readAllLines(Path.of(a[0]));
        Map<String, String> primers = new LinkedHashMap<>();
        for (int i = 0; i + 1 < lines.size(); i += 2) primers.put(lines.get(i).substring(1).split(" ")[0], lines.get(i + 1).trim().toUpperCase());
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(Path.of(a[1]), "*.fasta")) {
            List<Path> files = new ArrayList<>(); ds.forEach(files::add); Collections.sort(files);
            for (Path f : files) {
                List<String> fl = Files.readAllLines(f);
                String sample = fl.get(0).substring(1).split(" ")[0];
                StringBuilder sb = new StringBuilder(); for (int i = 1; i < fl.size(); i++) sb.append(fl.get(i).trim().toUpperCase());
                String plus = sb.toString(), minus = rc(plus);
                for (var e : primers.entrySet()) {
                    double bestAny = -999, best3 = -999;
                    for (String oligo : expand(e.getValue())) {
                        int n = oligo.length();
                        for (String strand : new String[] {plus, minus}) {
                            for (int s = 0; s + n <= strand.length(); s++) {
                                String site = strand.substring(s, s + n);
                                boolean end = site.regionMatches(n - 5, oligo, n - 5, 5);
                                Thal.Result r = Thal.placed(oligo, rc(site), n + 1, n + 1, args);
                                double tm = r.found() && r.dH() < 0 ? r.tm() : Math.min(0, r.tm());
                                if (tm > bestAny) bestAny = tm;
                                if (end && tm > best3) best3 = tm;
                            }
                        }
                    }
                    System.out.printf(Locale.ROOT, line, sample, e.getKey(), bestAny, best3);
                }
            }
        }
    }
}
