// Builds the launcher's adaptive app icon from the Retro Girly "computer" icon (purchased pack).
// Output goes to assets/app-icon/res (gitignored: the art must not be redistributed).
// Run: source scripts/env.sh && java scripts/MakeAppIcon.java <path to 001-computer.png (256 px)>
// Or:  java scripts/MakeAppIcon.java --legacy [res dir]   rebuilds only the Android 5–7 icons
//      (mipmap-*/ic_launcher.png) from the adaptive layers already in assets/app-icon/res.
import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;

public class MakeAppIcon {
    static final int MASTER = 432; // 108 dp at xxxhdpi
    static final Color GROUND = new Color(0xFFD6E7); // girly bar3
    static final Color DOTS = new Color(0xF7A8C8);   // girly bar1_main
    static final Color SHADOW = new Color(0xD9739E); // girly bar1_shade

    public static void main(String[] a) throws Exception {
        if (a[0].equals("--legacy")) {
            File out = new File(a.length > 1 ? a[1] : "assets/app-icon/res");
            File master = new File(out, "mipmap-xxxhdpi");
            writeLegacy(ImageIO.read(new File(master, "ic_launcher_background.png")),
                    ImageIO.read(new File(master, "ic_launcher_foreground.png")), out);
            return;
        }
        BufferedImage art = ImageIO.read(new File(a[0]));
        File out = new File(a.length > 1 ? a[1] : "assets/app-icon/res");

        // Background: pink with a dotted grid (spacing divides every density cleanly).
        BufferedImage bg = new BufferedImage(MASTER, MASTER, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bg.createGraphics();
        g.setColor(GROUND); g.fillRect(0, 0, MASTER, MASTER);
        g.setColor(DOTS);
        for (int y = 12; y < MASTER; y += 24) for (int x = 12; x < MASTER; x += 24) g.fillRect(x - 3, y - 3, 6, 6);
        g.dispose();

        // Foreground: the computer at 1:1 (it fills ~220 px of the 264 px safe zone), with a hard
        // Win95-style drop shadow of its silhouette.
        int ox = (MASTER - art.getWidth()) / 2, oy = (MASTER - art.getHeight()) / 2;
        int sh = 10;
        BufferedImage fg = new BufferedImage(MASTER, MASTER, BufferedImage.TYPE_INT_ARGB);
        BufferedImage mono = new BufferedImage(MASTER, MASTER, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < art.getHeight(); y++) for (int x = 0; x < art.getWidth(); x++) {
            int alpha = (art.getRGB(x, y) >>> 24);
            if (alpha > 128) {
                fg.setRGB(ox + x + sh, oy + y + sh, (0xFF << 24) | (SHADOW.getRGB() & 0xFFFFFF));
                mono.setRGB(ox + x, oy + y, 0xFF000000);
            }
        }
        Graphics2D f = fg.createGraphics();
        f.drawImage(art, ox, oy, null);
        f.dispose();

        String[] dens = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] size = {108, 162, 216, 324, 432};
        for (int i = 0; i < dens.length; i++) {
            File dir = new File(out, "mipmap-" + dens[i]);
            dir.mkdirs();
            write(bg, size[i], new File(dir, "ic_launcher_background.png"));
            write(fg, size[i], new File(dir, "ic_launcher_foreground.png"));
            write(mono, size[i], new File(dir, "ic_launcher_monochrome.png"));
        }
        writeLegacy(bg, fg, out);
        // Adaptive icons need Android 8 (API 26); older phones use the legacy PNGs.
        File any = new File(out, "mipmap-anydpi-v26");
        any.mkdirs();
        new File(new File(out, "mipmap-anydpi"), "ic_launcher.xml").delete();
        new File(out, "mipmap-anydpi").delete();
        String xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
                <background android:drawable="@mipmap/ic_launcher_background" />
                <foreground android:drawable="@mipmap/ic_launcher_foreground" />
                <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />
            </adaptive-icon>
            """;
        java.nio.file.Files.writeString(new File(any, "ic_launcher.xml").toPath(), xml);
        // A flat preview (squircle-ish crop) to eyeball the result.
        BufferedImage prev = new BufferedImage(MASTER, MASTER, BufferedImage.TYPE_INT_ARGB);
        Graphics2D p = prev.createGraphics();
        p.setClip(new java.awt.geom.RoundRectangle2D.Float(36, 36, 360, 360, 120, 120));
        p.drawImage(bg, 0, 0, null); p.drawImage(fg, 0, 0, null); p.dispose();
        ImageIO.write(prev, "png", new File(out.getParentFile(), "preview.png"));
    }

    /**
     * Android 5–7 icons: the adaptive icon's visible 72 dp middle (background + foreground), as a
     * rounded square, at 48 dp per density.
     */
    static void writeLegacy(BufferedImage bg, BufferedImage fg, File out) throws Exception {
        int inset = MASTER / 6, side = MASTER - 2 * inset; // 72 of 108 dp
        BufferedImage flat = new BufferedImage(side, side, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = flat.createGraphics();
        g.setClip(new java.awt.geom.RoundRectangle2D.Float(0, 0, side, side, side / 4f, side / 4f));
        g.drawImage(bg, -inset, -inset, null);
        g.drawImage(fg, -inset, -inset, null);
        g.dispose();
        String[] dens = {"mdpi", "hdpi", "xhdpi", "xxhdpi", "xxxhdpi"};
        int[] size = {48, 72, 96, 144, 192};
        for (int i = 0; i < dens.length; i++) {
            File dir = new File(out, "mipmap-" + dens[i]);
            dir.mkdirs();
            BufferedImage dst = new BufferedImage(size[i], size[i], BufferedImage.TYPE_INT_ARGB);
            Graphics2D d = dst.createGraphics();
            d.drawImage(flat.getScaledInstance(size[i], size[i], Image.SCALE_AREA_AVERAGING), 0, 0, null);
            d.dispose();
            ImageIO.write(dst, "png", new File(dir, "ic_launcher.png"));
        }
        File any = new File(out, "mipmap-anydpi");
        File any26 = new File(out, "mipmap-anydpi-v26");
        if (new File(any, "ic_launcher.xml").exists()) {
            any26.mkdirs();
            java.nio.file.Files.move(new File(any, "ic_launcher.xml").toPath(), new File(any26, "ic_launcher.xml").toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            any.delete();
        }
    }

    static void write(BufferedImage src, int size, File f) throws Exception {
        BufferedImage dst = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        // Downscaling: area-average looks cleaner than nearest for pixel art at non-integer ratios.
        g.drawImage(src.getScaledInstance(size, size, size == MASTER ? Image.SCALE_FAST : Image.SCALE_AREA_AVERAGING), 0, 0, null);
        g.dispose();
        ImageIO.write(dst, "png", f);
    }
}
