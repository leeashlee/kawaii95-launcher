import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.FileImageOutputStream;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Arrays;

/**
 * Copies every wallpaper of the two theme packs into assets/wallpapers/<cozy|girly>/, cropped to
 * fill the screen (480×800, centre crop) plus a small thumbnail (96×160) for the Settings picker.
 *
 *   java scripts/ImportWallpapers.java <Cozy Bakery Wallpapers folder> <Retro Girly Wallpapers folder>
 *
 * Both are purchased packs: assets/ stays out of any public repo (see ASSET-LICENSES.md).
 */
public class ImportWallpapers {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: ImportWallpapers <cozy folder> <girly folder>");
            System.exit(1);
        }
        int n = run(new File(args[0]), "cozy") + run(new File(args[1]), "girly");
        System.out.println("wallpapers: " + n);
    }

    static int run(File src, String theme) throws Exception {
        File out = new File("assets/wallpapers/" + theme), thumbs = new File(out, "thumb");
        thumbs.mkdirs();
        File[] files = src.listFiles((d, name) -> name.toLowerCase().matches(".*\\.(png|jpe?g)"));
        Arrays.sort(files);
        for (File f : files) {
            BufferedImage img = ImageIO.read(f);
            String name = f.getName().replaceAll("(?i)-?\\d+x\\d+|-upscaled|-wallpaper-desktop|\\.(png|jpe?g)$", "")
                .toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
            writeJpg(cover(img, 480, 800), new File(out, name + ".jpg"));
            writeJpg(cover(img, 96, 160), new File(thumbs, name + ".jpg"));
        }
        return files.length;
    }

    /** Scales to fill w×h and crops the middle. */
    static BufferedImage cover(BufferedImage src, int w, int h) {
        double s = Math.max((double) w / src.getWidth(), (double) h / src.getHeight());
        int sw = (int) Math.ceil(src.getWidth() * s), sh = (int) Math.ceil(src.getHeight() * s);
        Image scaled = src.getScaledInstance(sw, sh, Image.SCALE_AREA_AVERAGING);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        out.getGraphics().drawImage(scaled, (w - sw) / 2, (h - sh) / 2, null);
        return out;
    }

    static void writeJpg(BufferedImage img, File f) throws Exception {
        ImageWriter w = ImageIO.getImageWritersByFormatName("jpg").next();
        ImageWriteParam p = w.getDefaultWriteParam();
        p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
        p.setCompressionQuality(0.92f);
        f.delete();
        try (FileImageOutputStream o = new FileImageOutputStream(f)) {
            w.setOutput(o);
            w.write(null, new IIOImage(img, null, null), p);
        }
        w.dispose();
    }
}
