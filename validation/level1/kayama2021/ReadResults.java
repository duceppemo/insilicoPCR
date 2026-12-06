import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * Kayama et al. 2021: the gel result of each of the 72 primer sets on each of the 31 templates, read three times from
 * the paper's three printings of it, which are pictures.
 *
 * <pre>
 *     java validation/level1/kayama2021/ReadResults.java &lt;download folder&gt; &lt;output file&gt;
 * </pre>
 *
 * Table 4 prints a 0 or a 1 in each cell. Table 7A colours each cell by the result and the network's prediction
 * (red: result 1, prediction 1; pink: 1, 0; light blue: 0, 1; dark blue: 0, 0); Table 7B colours them the same way
 * for the sets kept by under-sampling, the others white. The digit is told by its strokes (a 0 shows two side by
 * side on most of its rows, a 1 on one at most), a colour by the nearest of the reference colours.
 *
 * <p>The results (one row for each primer set, one column for each template) are written to the output file only
 * when: each picture has the size it was read at; no cell is blank or ambiguous (a blank cell read as a 1 in both
 * pictures, so that a grid shifted by a row in both passed); the digits and Table 7A agree on every cell; Table 7A's
 * colours add up to the paper's Table 5A (312, 242, 197 and 1,481); and Table 7B agrees: every 1 red or pink, every
 * 0 blue, light blue or white. The file is written beside its place and moved into it, so that a failed reading
 * leaves the file as it was. Exits 1, writing nothing, otherwise.</p>
 */
public class ReadResults {
    static final int SETS = 72;
    static final int TEMPLATES = 31;
    static final List<String> problems = new ArrayList<>();

    static int luminance(int rgb) {
        return ((rgb >> 16 & 255) * 299 + (rgb >> 8 & 255) * 587 + (rgb & 255) * 114) / 1000;
    }

    static BufferedImage picture(File folder, String name, int width, int height) throws IOException {
        BufferedImage image = ImageIO.read(new File(folder, name));
        if (image == null) {
            throw new IOException(name + " is not a picture");
        }
        if (image.getWidth() != width || image.getHeight() != height) {
            throw new IOException(name + " is " + image.getWidth() + "x" + image.getHeight() + ", not the " + width
                    + "x" + height + " the grid was measured on");
        }
        return image;
    }

    /**
     * Table 4: columns from x = 38.8 every 20.17 pixels, rows ending at y = 989 every 13.33 pixels. The digits stand
     * against the right edge of their cell: the window ends a pixel short of it, so that a 0's right stroke is in.
     */
    static int[][] digits(BufferedImage image) {
        int[][] read = new int[SETS][TEMPLATES];
        for (int set = 1; set <= SETS; set++) {
            for (int template = 1; template <= TEMPLATES; template++) {
                int xa = (int) Math.ceil(38.8 + (template - 1) * 20.17) + 2;
                int xb = (int) Math.floor(38.8 + template * 20.17) - 1;
                int ya = (int) Math.ceil(989 - (73 - set) * 13.33) + 2;
                int yb = (int) Math.floor(989 - (72 - set) * 13.33) - 2;
                Map<Integer, Integer> shades = new HashMap<>();
                for (int y = ya; y <= yb; y++) {
                    for (int x = xa; x <= xb; x++) {
                        shades.merge(luminance(image.getRGB(x, y)) / 16, 1, Integer::sum);
                    }
                }
                int background = Collections.max(shades.entrySet(), Map.Entry.comparingByValue()).getKey() * 16 + 8;
                int inked = 0;
                int rowsWithTwoStrokes = 0;
                for (int y = ya; y <= yb; y++) {
                    int strokes = 0;
                    boolean inStroke = false;
                    for (int x = xa; x <= xb; x++) {
                        boolean ink = Math.abs(luminance(image.getRGB(x, y)) - background) > 60;
                        if (ink) {
                            inked++;
                        }
                        if (ink && !inStroke) {
                            strokes++;
                        }
                        inStroke = ink;
                    }
                    if (strokes >= 2) {
                        rowsWithTwoStrokes++;
                    }
                }
                if (inked == 0) {
                    problems.add("Table 4, set " + set + ", template " + template + ": no digit");
                    read[set - 1][template - 1] = -1;
                } else if (rowsWithTwoStrokes == 2) {
                    problems.add("Table 4, set " + set + ", template " + template + ": neither a 0 nor a 1");
                    read[set - 1][template - 1] = -1;
                } else {
                    read[set - 1][template - 1] = rowsWithTwoStrokes >= 3 ? 0 : 1;
                }
            }
        }
        return read;
    }

    static final String[] COLOURS = {"red", "pink", "light blue", "dark blue"};
    static final int[][] REFERENCE = {{240, 0, 0}, {240, 200, 200}, {120, 200, 240}, {10, 10, 160}};

    /**
     * The nearest reference colour of each cell of the box from ({@code x0}, {@code y0}) to ({@code x1}, {@code y1})
     * divided evenly, by the mean of its coloured pixels; -1 for a white cell (fewer coloured pixels than half its
     * window), which only {@code whiteAllowed} accepts.
     */
    static int[][] colours(BufferedImage image, String table, int x0, int y0, int x1, int y1, boolean whiteAllowed) {
        int[][] read = new int[SETS][TEMPLATES];
        double width = (x1 - x0 + 1) / (double) TEMPLATES;
        double height = (y1 - y0 + 1) / (double) SETS;
        for (int set = 0; set < SETS; set++) {
            for (int template = 0; template < TEMPLATES; template++) {
                int xa = (int) Math.ceil(x0 + template * width) + 2;
                int xb = (int) Math.floor(x0 + (template + 1) * width) - 3;
                int ya = (int) Math.ceil(y0 + set * height) + 2;
                int yb = (int) Math.floor(y0 + (set + 1) * height) - 3;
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
                if (2 * n < (long) (xb - xa + 1) * (yb - ya + 1)) {
                    read[set][template] = -1;
                    if (!whiteAllowed) {
                        problems.add(table + ", set " + (set + 1) + ", template " + (template + 1) + ": no colour");
                    }
                    continue;
                }
                int nearest = 0;
                double best = Double.MAX_VALUE;
                for (int k = 0; k < REFERENCE.length; k++) {
                    double d = 0;
                    for (int i = 0; i < 3; i++) {
                        double diff = sum[i] / (double) n - REFERENCE[k][i];
                        d += diff * diff;
                    }
                    if (d < best) {
                        best = d;
                        nearest = k;
                    }
                }
                read[set][template] = nearest;
            }
        }
        return read;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: java ReadResults.java <download folder> <output file>");
            System.exit(2);
        }
        File folder = new File(args[0]);
        int[][] fromDigits = digits(picture(folder, "Tab4.jpg", 666, 991));
        int[][] table7a = colours(picture(folder, "Tab7a.jpg", 772, 991), "Table 7A", 29, 16, 770, 989, false);
        int[][] table7b = colours(picture(folder, "Tab7b.jpg", 658, 991), "Table 7B", 25, 15, 656, 989, true);
        int[] counts = new int[4];
        StringBuilder out = new StringBuilder("set");
        for (int template = 1; template <= TEMPLATES; template++) {
            out.append("\tT").append(template);
        }
        out.append('\n');
        for (int set = 0; set < SETS; set++) {
            out.append(set + 1);
            for (int template = 0; template < TEMPLATES; template++) {
                int colour = table7a[set][template];
                if (colour >= 0) {
                    counts[colour]++;
                }
                int result = colour < 0 ? -1 : colour <= 1 ? 1 : 0;
                int digit = fromDigits[set][template];
                if (digit >= 0 && result >= 0 && digit != result) {
                    problems.add("set " + (set + 1) + ", template " + (template + 1) + ": Table 4 reads " + digit
                            + ", Table 7A " + result);
                }
                int third = table7b[set][template];
                if (result == 1 && !(third == 0 || third == 1) || result == 0 && (third == 0 || third == 1)) {
                    problems.add("set " + (set + 1) + ", template " + (template + 1) + ": Table 7B reads "
                            + (third < 0 ? "white" : COLOURS[third]) + " beside " + result);
                }
                out.append('\t').append(result);
            }
            out.append('\n');
        }
        if (counts[0] != 312 || counts[1] != 242 || counts[2] != 197 || counts[3] != 1481) {
            problems.add(String.format("Table 7A colours: %d red, %d pink, %d light blue, %d dark blue; Table 5A"
                    + " gives 312, 242, 197, 1481", counts[0], counts[1], counts[2], counts[3]));
        }
        if (!problems.isEmpty()) {
            problems.forEach(System.err::println);
            System.exit(1);
        }
        Path target = Path.of(args[1]);
        Path part = target.resolveSibling(target.getFileName() + ".part");
        Files.writeString(part, out, StandardCharsets.US_ASCII);
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }
}
