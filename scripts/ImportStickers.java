import javax.imageio.ImageIO;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Copies every sticker of the PIXEL ICONS set into assets/deco/deco-<name>.png at 128 px
 * (the pack's 256 px PNGs halved, nearest-neighbour so the pixels stay crisp).
 *
 *   java scripts/ImportStickers.java "<PIXEL ICONS set>/COMPUTER ICONS/PNG"
 *
 * Purchased pack: assets/ stays out of any public repo (see ASSET-LICENSES.md).
 */
public class ImportStickers {
    public static void main(String[] args) throws Exception {
        File out = new File("assets/deco");
        out.mkdirs();
        int n = 0;
        for (File f : new File(args[0]).listFiles((d, name) -> name.endsWith(".png"))) {
            BufferedImage src = ImageIO.read(f);
            BufferedImage img = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
            img.getGraphics().drawImage(src.getScaledInstance(128, 128, Image.SCALE_REPLICATE), 0, 0, null);
            String name = f.getName().replace(".png", "").replace(' ', '-');
            ImageIO.write(img, "png", new File(out, "deco-" + name + ".png"));
            n++;
        }
        System.out.println("stickers: " + n);
    }
}
