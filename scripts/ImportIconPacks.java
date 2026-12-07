import javax.imageio.ImageIO;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;

/**
 * Copies the full purchased icon packs into assets/ so the in-app icon picker can offer all of them.
 * (assets/ is gitignored: the packs must not be redistributed, see ASSET-LICENSES.md.)
 *
 *   java scripts/ImportIconPacks.java <cozy png folder> <retro PNG/48 folder> [<retro PNG/48 folder> ...]
 *
 * Cozy Bakery icons come as 1024 px PNGs and are scaled to 96 px (area average, like assets/icons/cozy).
 * Retro Girly icons are used as-is at 48 px; their "001-" number prefix is dropped.
 * Output: assets/icons/cozy-all and assets/icons/retro-all, file names lowercase with dashes.
 */
public class ImportIconPacks {
    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("usage: ImportIconPacks <cozy dir> <retro 48 dir>...");
            System.exit(1);
        }
        File cozyOut = new File("assets/icons/cozy-all");
        File retroOut = new File("assets/icons/retro-all");
        cozyOut.mkdirs();
        retroOut.mkdirs();

        int cozy = 0;
        for (File f : pngs(new File(args[0]))) {
            BufferedImage src = ImageIO.read(f);
            if (src == null) continue;
            Image scaled = src.getScaledInstance(96, 96, Image.SCALE_AREA_AVERAGING);
            BufferedImage out = new BufferedImage(96, 96, BufferedImage.TYPE_INT_ARGB);
            out.getGraphics().drawImage(scaled, 0, 0, null);
            ImageIO.write(out, "png", new File(cozyOut, clean(f.getName(), false)));
            cozy++;
        }
        int retro = 0;
        for (int i = 1; i < args.length; i++) {
            for (File f : pngs(new File(args[i]))) {
                java.nio.file.Files.copy(f.toPath(), new File(retroOut, clean(f.getName(), true)).toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                retro++;
            }
        }
        System.out.println("cozy-all: " + cozy + " icons, retro-all: " + retro + " icons");
    }

    private static File[] pngs(File dir) {
        File[] fs = dir.listFiles((d, n) -> n.toLowerCase(Locale.ROOT).endsWith(".png"));
        if (fs == null) throw new IllegalArgumentException("not a folder: " + dir);
        java.util.Arrays.sort(fs);
        return fs;
    }

    /** "Prime Video-1.png" -> "prime-video-1.png"; with stripNumber, "001-computer.png" -> "computer.png". */
    private static String clean(String name, boolean stripNumber) {
        String n = name.toLowerCase(Locale.ROOT).trim();
        if (stripNumber) n = n.replaceFirst("^\\d+-", "");
        return n.replaceAll("[^a-z0-9.]+", "-").replaceAll("-+", "-");
    }
}
