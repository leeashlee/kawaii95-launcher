import javax.imageio.ImageIO;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Copies one icon per weather state into assets/weather/<theme>/<state>.png (128 px), which the
 * weather widget reads. To use a different icon for a state, change the tables below and re-run.
 *
 *   java scripts/ImportWeatherIcons.java <Skyward Forecast folder> <Cute Weather Icons folder>
 *
 * Camp: "Skyward Forecast" by GG Studio (64 px pixel art, scaled 2x nearest-neighbour).
 * Girly: "Cute Weather Icons" by LUCCO2912 (256 px, scaled to 128 px with area averaging).
 * Both are purchased packs: assets/ stays out of any public repo (see ASSET-LICENSES.md).
 */
public class ImportWeatherIcons {
    // state -> file in <Skyward>/PNG/64
    static final Map<String, String> CAMP = new LinkedHashMap<>();
    // state -> file in <Cute>/PNG_256
    static final Map<String, String> GIRLY = new LinkedHashMap<>();
    static {
        CAMP.put("clear-day", "clear_sun");        GIRLY.put("clear-day", "sunshine/sunshine-01");
        CAMP.put("clear-night", "crescent_moon");  GIRLY.put("clear-night", "night/night-01");
        CAMP.put("partly-day", "fair_cloud");      GIRLY.put("partly-day", "sunshine/sunshine-11");
        CAMP.put("partly-night", "crescent_moon"); GIRLY.put("partly-night", "night/night-16");
        CAMP.put("cloudy", "overcast");            GIRLY.put("cloudy", "clouds/clouds-06");
        CAMP.put("fog", "fog");                    GIRLY.put("fog", "clouds/clouds-17");
        CAMP.put("drizzle", "drizzle");            GIRLY.put("drizzle", "rain/rain-02");
        CAMP.put("rain", "downpour");              GIRLY.put("rain", "rain/rain-04");
        CAMP.put("heavy-rain", "downpour");        GIRLY.put("heavy-rain", "rain/rain-07");
        CAMP.put("sleet", "sleet");                GIRLY.put("sleet", "snow-ice/snow-ice-20");
        CAMP.put("snow", "snowfall");              GIRLY.put("snow", "snow-ice/snow-ice-06");
        CAMP.put("thunder", "thunderstorm");       GIRLY.put("thunder", "storms/storms-06");
        CAMP.put("hail", "hail");                  GIRLY.put("hail", "snow-ice/snow-ice-17");
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) {
            System.err.println("usage: ImportWeatherIcons <Skyward folder> <Cute Weather folder>");
            System.exit(1);
        }
        File camp = new File("assets/weather/camp"), girly = new File("assets/weather/girly");
        camp.mkdirs();
        girly.mkdirs();
        for (var e : CAMP.entrySet()) {
            BufferedImage src = ImageIO.read(new File(args[0], "PNG/64/" + e.getValue() + ".png"));
            ImageIO.write(scale(src, Image.SCALE_REPLICATE), "png", new File(camp, e.getKey() + ".png"));
        }
        for (var e : GIRLY.entrySet()) {
            BufferedImage src = ImageIO.read(new File(args[1], "PNG_256/" + e.getValue() + ".png"));
            ImageIO.write(scale(src, Image.SCALE_AREA_AVERAGING), "png", new File(girly, e.getKey() + ".png"));
        }
        System.out.println("weather icons: " + CAMP.size() + " camp, " + GIRLY.size() + " girly");
    }

    private static BufferedImage scale(BufferedImage src, int hint) {
        BufferedImage out = new BufferedImage(128, 128, BufferedImage.TYPE_INT_ARGB);
        out.getGraphics().drawImage(src.getScaledInstance(128, 128, hint), 0, 0, null);
        return out;
    }
}
