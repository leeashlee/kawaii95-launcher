import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Makes the Cozy Camp art for the *public* build (see ASSET-LICENSES.md): the Cozy Bakery pack
 * is personal-use only, so the public APK uses these instead. Everything here is drawn from the
 * CC0 Lucid Icons (Midhil M) plus a few glyphs drawn below, so the output may be published.
 *
 *   java scripts/MakePublicArt.java "<Lucid V1.2>/PNG/Flat/16"
 *
 * Writes art-public/ at the repo root:
 *   icons/cozy/<app>.png     one tile per name in design/icon-map.json (96 px)
 *   icons/cozy-all/*.png     every Lucid glyph as a tile, for the icon picker
 *   wallpapers/wall-cozy.jpg and wallpapers/cozy/ (+ thumb/), pixel gingham, 480×800
 */
public class MakePublicArt {
    static final int INK = 0x4A3426, CREAM = 0xFBF5E8, BEVEL = 0xC9B596;
    // fill, shade: sage, peach, butter, cream (design/tokens.json, Cozy Camp)
    static final int[][] COLORS = {
        {0xB9CC92, 0x8EA466}, {0xF2A88E, 0xC97A5C}, {0xF2D27A, 0xC9A84A}, {0xF4EAD5, BEVEL},
    };
    static final int SAGE = 0, PEACH = 1, BUTTER = 2, OAT = 3;

    // Glyphs Lucid doesn't have, 12×12, '#' = ink.
    static final Map<String, String[]> DRAWN = Map.of(
        "phone", new String[]{
            ".###........", ".####.......", ".####.......", "..##........",
            "..##........", "...##.......", "...###......", "....###.....",
            ".....####.##", "......######", ".......#####", "........###."},
        "camera", new String[]{
            "............", "....####....", ".##########.", ".#........#.",
            ".#..####..#.", ".#.##..##.#.", ".#.#....#.#.", ".#.##..##.#.",
            ".#..####..#.", ".#........#.", ".##########.", "............"},
        "globe", new String[]{
            "....####....", "..##.##.##..", ".#..#..#..#.", ".#..#..#..#.",
            "############", ".#..#..#..#.", ".#..#..#..#.", "############",
            ".#..#..#..#.", ".#..#..#..#.", "..##.##.##..", "....####...."},
        "sun", new String[]{
            ".....##.....", ".#...##...#.", "..#......#..", "....####....",
            "...######...", "##.######.##", "##.######.##", "...######...",
            "....####....", "..#......#..", ".#...##...#.", ".....##....."});

    /** App tiles: file name (as in design/icon-map.json) → glyph, color. */
    static final Object[][] APPS = {
        {"phone", "phone", SAGE}, {"a-phone", "phone", PEACH}, {"messages", "Message", PEACH},
        {"camera", "camera", BUTTER}, {"contacts", "People", SAGE}, {"clock", "Clock", BUTTER},
        {"photos", "File-Image", PEACH}, {"magnifier", "Magnifying-Glass-Add", OAT},
        {"radio", "Signal-0", SAGE}, {"calculator", "Percentage", OAT}, {"pedometer", "Heart", PEACH},
        {"voice", "Microphone", BUTTER}, {"simple", "Bulleted-List", OAT}, {"mode-switch", "Redo", SAGE},
        {"settings", "Gear", OAT}, {"play-store", "Bag", SAGE}, {"maps", "Location", PEACH},
        {"files", "Folder", BUTTER}, {"find-hub", "Magnifying-Glass", SAGE},
        {"aurora-store", "Download", BUTTER}, {"brave", "globe", PEACH}, {"safety", "Exclamation-Mark", PEACH},
        {"wa-business", "Message-Three-Dots", SAGE}, {"tt9", "Grid", BUTTER}, {"obsidian", "Bookmark", OAT},
        {"signal", "Lock-Closed", SAGE}, {"music", "Music-0", PEACH}, {"apps", "Stack", BUTTER},
        {"notes", "File-Text", BUTTER},
        // Role icons used by programs/AppRoles.kt (they live in cozy-all)
        {"mail", "Mail", PEACH}, {"calender", "Calender", SAGE}, {"safari", "globe", SAGE},
        {"weather", "sun", BUTTER}, {"fitness", "Heart", PEACH},
    };

    static File lucid, out;

    public static void main(String[] args) throws Exception {
        lucid = new File(args[0]);
        out = new File("art-public");
        File cozy = new File(out, "icons/cozy"), all = new File(out, "icons/cozy-all");
        cozy.mkdirs(); all.mkdirs();

        int n = 0;
        for (Object[] a : APPS) {
            BufferedImage tile = tile(glyph((String) a[1]), (int) a[2]);
            String name = a[0] + ".png";
            ImageIO.write(tile, "png", new File(all, name));
            boolean role = Map.of("mail", 1, "calender", 1, "safari", 1, "weather", 1, "fitness", 1).containsKey(a[0]);
            if (!role) ImageIO.write(tile, "png", new File(cozy, name));
            n++;
        }
        int i = 0;
        File[] files = lucid.listFiles((d, f) -> f.endsWith(".png"));
        java.util.Arrays.sort(files);
        for (File f : files) {
            String id = f.getName().replace(".png", "");
            ImageIO.write(tile(glyph(id), i++ % 4), "png", new File(all, "lucid-" + id.toLowerCase() + ".png"));
            n++;
        }
        for (String id : DRAWN.keySet()) {
            ImageIO.write(tile(glyph(id), i++ % 4), "png", new File(all, "drawn-" + id + ".png"));
            n++;
        }

        File walls = new File(out, "wallpapers/cozy"), thumbs = new File(walls, "thumb");
        thumbs.mkdirs();
        Map<String, int[]> gingham = new LinkedHashMap<>();
        gingham.put("gingham-sage", new int[]{0xE4ECD2, 0xCCDAB0});
        gingham.put("gingham-peach", new int[]{0xF9DDD0, 0xF2C2AE});
        gingham.put("gingham-butter", new int[]{0xF8EBC0, 0xF0D98E});
        for (var e : gingham.entrySet()) {
            BufferedImage w = gingham(e.getValue()[0], e.getValue()[1]);
            jpg(w, new File(walls, e.getKey() + ".jpg"));
            jpg(shrink(w, 5), new File(thumbs, e.getKey() + ".jpg"));
        }
        jpg(gingham(0xE4ECD2, 0xCCDAB0), new File(out, "wallpapers/wall-cozy.jpg"));
        System.out.println(n + " tiles, " + gingham.size() + " wallpapers -> " + out.getAbsolutePath());
    }

    /** Glyph as a boolean mask: a Lucid PNG (opaque pixels) or one of the DRAWN ones. */
    static boolean[][] glyph(String id) throws Exception {
        String[] rows = DRAWN.get(id);
        if (rows != null) {
            boolean[][] m = new boolean[rows.length][rows[0].length()];
            for (int y = 0; y < rows.length; y++)
                for (int x = 0; x < rows[y].length(); x++) m[y][x] = rows[y].charAt(x) == '#';
            return m;
        }
        BufferedImage src = ImageIO.read(new File(lucid, id + ".png"));
        if (src == null) throw new IllegalArgumentException("no Lucid glyph " + id);
        boolean[][] m = new boolean[src.getHeight()][src.getWidth()];
        for (int y = 0; y < src.getHeight(); y++)
            for (int x = 0; x < src.getWidth(); x++) m[y][x] = (src.getRGB(x, y) >>> 24) > 127;
        return m;
    }

    /**
     * A 24×24 pixel tile drawn at 4× (96 px): ink outline with stepped corners, a Win95-ish bevel
     * (light top-left, shade bottom-right), and the glyph in ink with a cream highlight under it.
     */
    static BufferedImage tile(boolean[][] g, int color) {
        int fill = COLORS[color][0], shade = COLORS[color][1];
        int[][] px = new int[24][24]; // 0 = transparent, else 0xFFrrggbb
        for (int y = 1; y <= 22; y++)
            for (int x = 1; x <= 22; x++) {
                int dx = Math.min(x - 1, 22 - x), dy = Math.min(y - 1, 22 - y);
                if (dx + dy < 2) continue; // stepped corner
                boolean edge = x == 1 || x == 22 || y == 1 || y == 22 || dx + dy == 2;
                int c = edge ? INK : fill;
                if (!edge && (x == 2 || y == 2) && dx + dy > 2) c = mix(fill, 0xFFFFFF, 0.55);
                if (!edge && (x == 21 || y == 21) && dx + dy > 2) c = shade;
                px[y][x] = 0xFF000000 | c;
            }
        int gh = g.length, gw = g[0].length;
        int ox = 12 - (gw + 1) / 2, oy = 12 - (gh + 1) / 2;
        for (int y = 0; y < gh; y++)
            for (int x = 0; x < gw; x++)
                if (g[y][x]) {
                    // highlight one pixel down-right, then the glyph itself
                    int hx = ox + x + 1, hy = oy + y + 1;
                    if (hy < 21 && hx < 21 && (hy - oy >= gh || hx - ox >= gw || !g[hy - oy][hx - ox]))
                        px[hy][hx] = 0xFF000000 | mix(fill, 0xFFFFFF, 0.6);
                }
        for (int y = 0; y < gh; y++)
            for (int x = 0; x < gw; x++)
                if (g[y][x]) px[oy + y][ox + x] = 0xFF000000 | INK;
        return scale(px, 4);
    }

    /** Pixel gingham at 4× (120×200 logical → 480×800), with a tiny heart now and then. */
    static BufferedImage gingham(int band, int cross) {
        int w = 120, h = 200, cell = 10;
        int[][] px = new int[h][w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                boolean bx = (x / cell) % 2 == 0, by = (y / cell) % 2 == 0;
                int c = bx && by ? cross : (bx || by ? band : CREAM);
                px[y][x] = 0xFF000000 | c;
            }
        String[] heart = {".#.#.", "#####", ".###.", "..#.."};
        for (int cy = 0; cy < h / (cell * 2); cy++)
            for (int cx = 0; cx < w / (cell * 2); cx++) {
                if ((cx * 7 + cy * 3) % 5 != 0) continue;
                int x0 = cx * cell * 2 + cell + 2, y0 = cy * cell * 2 + cell + 3;
                for (int y = 0; y < 4; y++)
                    for (int x = 0; x < 5; x++)
                        if (heart[y].charAt(x) == '#') px[y0 + y][x0 + x] = 0xFF000000 | 0xF2A88E;
            }
        return scale(px, 4);
    }

    static BufferedImage scale(int[][] px, int k) {
        int h = px.length, w = px[0].length;
        BufferedImage img = new BufferedImage(w * k, h * k, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h * k; y++)
            for (int x = 0; x < w * k; x++) img.setRGB(x, y, px[y / k][x / k]);
        return img;
    }

    static BufferedImage shrink(BufferedImage src, int k) {
        BufferedImage img = new BufferedImage(src.getWidth() / k, src.getHeight() / k, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < img.getHeight(); y++)
            for (int x = 0; x < img.getWidth(); x++) img.setRGB(x, y, src.getRGB(x * k + k / 2, y * k + k / 2));
        return img;
    }

    static void jpg(BufferedImage src, File f) throws Exception {
        BufferedImage rgb = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        rgb.getGraphics().drawImage(src, 0, 0, null);
        ImageWriter wr = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam p = wr.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(0.95f);
        try (ImageOutputStream os = ImageIO.createImageOutputStream(f)) {
            wr.setOutput(os);
            wr.write(null, new IIOImage(rgb, null, null), p);
        }
        wr.dispose();
    }

    static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
