import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Kayama et al. 2021: the gel result of each of the 72 primer sets on each of the 31 templates, read twice from
 * the paper's two printings of it, which are pictures.
 *
 * <pre>
 *     java validation/level1/kayama2021/ReadResults.java &lt;folder holding Tab4.jpg and Tab7a.jpg&gt;
 * </pre>
 *
 * Table 4 prints a 0 or a 1 in each cell; Table 7A colours each cell by the result and the network's prediction
 * (red: result 1, prediction 1; pink: 1, 0; light blue: 0, 1; dark blue: 0, 0). The digit is told by its shape
 * (a 1 is one narrow stroke, a 0 two strokes side by side), the colour by the nearest of the four. Prints the
 * results (one row for each primer set, one column for each template) only when the two readings agree on every
 * cell and the colours add up to the paper's Table 5A (312, 242, 197 and 1,481); exits 1 otherwise.
 */
public class ReadResults {
    static final int SETS = 72;
    static final int TEMPLATES = 31;

    static int luminance(int rgb) {
        return ((rgb >> 16 & 255) * 299 + (rgb >> 8 & 255) * 587 + (rgb & 255) * 114) / 1000;
    }

    /** Table 4: columns from x = 38.8 every 20.17 pixels, rows ending at y = 989 every 13.33 pixels. */
    static int[][] digits(BufferedImage image) {
        int[][] read = new int[SETS][TEMPLATES];
        for (int set = 1; set <= SETS; set++) {
            for (int template = 1; template <= TEMPLATES; template++) {
                int xa = (int) Math.ceil(38.8 + (template - 1) * 20.17) + 2;
                int xb = (int) Math.floor(38.8 + template * 20.17) - 2;
                int ya = (int) Math.ceil(989 - (73 - set) * 13.33) + 2;
                int yb = (int) Math.floor(989 - (72 - set) * 13.33) - 2;
                Map<Integer, Integer> shades = new HashMap<>();
                for (int y = ya; y <= yb; y++) {
                    for (int x = xa; x <= xb; x++) {
                        shades.merge(luminance(image.getRGB(x, y)) / 16, 1, Integer::sum);
                    }
                }
                int background = Collections.max(shades.entrySet(), Map.Entry.comparingByValue()).getKey() * 16 + 8;
                int left = Integer.MAX_VALUE;
                int right = -1;
                int rowsWithTwoStrokes = 0;
                for (int y = ya; y <= yb; y++) {
                    int strokes = 0;
                    boolean inStroke = false;
                    for (int x = xa; x <= xb; x++) {
                        int shade = Math.abs(luminance(image.getRGB(x, y)) - background);
                        if (shade > 90) {
                            left = Math.min(left, x);
                            right = Math.max(right, x);
                        }
                        boolean ink = shade > 60;
                        if (ink && !inStroke) {
                            strokes++;
                        }
                        inStroke = ink;
                    }
                    if (strokes >= 2) {
                        rowsWithTwoStrokes++;
                    }
                }
                int width = right < 0 ? 0 : right - left + 1;
                read[set - 1][template - 1] = width <= 3 && rowsWithTwoStrokes <= 1 ? 1 : 0;
            }
        }
        return read;
    }

    static final String[] COLOURS = {"red", "pink", "light blue", "dark blue"};
    static final int[][] REFERENCE = {{240, 0, 0}, {240, 200, 200}, {120, 200, 240}, {10, 10, 160}};

    /** Table 7A: the coloured box from (29, 16) to (770, 989), divided evenly; the mean of each cell's coloured pixels. */
    static int[][] colours(BufferedImage image, int[] counts) {
        int[][] read = new int[SETS][TEMPLATES];
        double width = (770 - 29 + 1) / (double) TEMPLATES;
        double height = (989 - 16 + 1) / (double) SETS;
        for (int set = 0; set < SETS; set++) {
            for (int template = 0; template < TEMPLATES; template++) {
                int xa = (int) Math.ceil(29 + template * width) + 2;
                int xb = (int) Math.floor(29 + (template + 1) * width) - 3;
                int ya = (int) Math.ceil(16 + set * height) + 2;
                int yb = (int) Math.floor(16 + (set + 1) * height) - 3;
                long[] sum = new long[3];
                long n = 0;
                for (int y = ya; y <= yb; y++) {
                    for (int x = xa; x <= xb; x++) {
                        int rgb = image.getRGB(x, y);
                        int r = rgb >> 16 & 255;
                        int g = rgb >> 8 & 255;
                        int b = rgb & 255;
                        if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 50) {
                            sum[0] += r;
                            sum[1] += g;
                            sum[2] += b;
                            n++;
                        }
                    }
                }
                int nearest = 0;
                double best = Double.MAX_VALUE;
                for (int k = 0; k < REFERENCE.length; k++) {
                    double d = 0;
                    for (int i = 0; i < 3; i++) {
                        double diff = (n == 0 ? 255 : sum[i] / (double) n) - REFERENCE[k][i];
                        d += diff * diff;
                    }
                    if (d < best) {
                        best = d;
                        nearest = k;
                    }
                }
                counts[nearest]++;
                read[set][template] = nearest <= 1 ? 1 : 0;
            }
        }
        return read;
    }

    public static void main(String[] args) throws Exception {
        File folder = new File(args[0]);
        int[][] fromDigits = digits(ImageIO.read(new File(folder, "Tab4.jpg")));
        int[] counts = new int[4];
        int[][] fromColours = colours(ImageIO.read(new File(folder, "Tab7a.jpg")), counts);
        boolean ok = counts[0] == 312 && counts[1] == 242 && counts[2] == 197 && counts[3] == 1481;
        if (!ok) {
            System.err.printf("Table 7A colours: %d red, %d pink, %d light blue, %d dark blue; Table 5A gives 312,"
                    + " 242, 197, 1481%n", counts[0], counts[1], counts[2], counts[3]);
        }
        StringBuilder out = new StringBuilder("set");
        for (int template = 1; template <= TEMPLATES; template++) {
            out.append("\tT").append(template);
        }
        out.append('\n');
        for (int set = 0; set < SETS; set++) {
            out.append(set + 1);
            for (int template = 0; template < TEMPLATES; template++) {
                if (fromDigits[set][template] != fromColours[set][template]) {
                    System.err.printf("set %d, template %d: Table 4 reads %d, Table 7A %d%n", set + 1,
                            template + 1, fromDigits[set][template], fromColours[set][template]);
                    ok = false;
                }
                out.append('\t').append(fromColours[set][template]);
            }
            out.append('\n');
        }
        if (!ok) {
            System.exit(1);
        }
        System.out.print(out);
    }
}
