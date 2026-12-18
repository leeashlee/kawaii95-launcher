package com.kawaii95.systembar;


import java.util.HashMap;
import java.util.Map;

/**
 * Pixel versions of more SystemUI status icons. SystemUI still decides when each one shows
 * (Hook.OnIconVisible passes that on); TrayView draws them. Same grid style as the launcher's
 * StatusStrip: '#' ink, 'r' accent, drawn at 2 art px per cell.
 */
final class Glyphs {
    /** Left-to-right order in the tray. */
    static final String[] ORDER = {"status_bar_key_fm_radio_play_state", "screen_record", "cast", "hotspot",
            "bluetooth", "location", "data_saver"};
    static final Map<String, String[]> BY_SLOT = new HashMap<>();

    static {
        BY_SLOT.put("bluetooth", new String[]{
                "..#....",
                "..##...",
                "#.#.#..",
                ".###...",
                "#.#.#..",
                "..##...",
                "..#....",
        });
        BY_SLOT.put("location", new String[]{
                "..###..",
                ".#...#.",
                ".#.#.#.",
                ".#...#.",
                "..#.#..",
                "..#.#..",
                "...#...",
        });
        BY_SLOT.put("hotspot", new String[]{
                ".#...#.",
                "#..#..#",
                "#.###.#",
                ".#.#.#.",
                "...#...",
                "...#...",
                "..###..",
        });
        BY_SLOT.put("cast", new String[]{
                "#######",
                "#.....#",
                "......#",
                "##....#",
                "..#...#",
                "#..#..#",
                "##.####",
        });
        // RECORD from subdisplay/glyphs.py
        BY_SLOT.put("screen_record", new String[]{
                "..rrr..",
                ".rrrrr.",
                "rrrrrrr",
                "rrrrrrr",
                "rrrrrrr",
                ".rrrrr.",
                "..rrr..",
        });
        BY_SLOT.put("data_saver", new String[]{
                "..###..",
                ".#...#.",
                "#..#..#",
                "#.###.#",
                "#..#..#",
                ".#...#.",
                "..###..",
        });
        BY_SLOT.put("status_bar_key_fm_radio_play_state", new String[]{
                "......#..",
                "#########",
                "#.......#",
                "#.##.##.#",
                "#.##....#",
                "#.......#",
                "#########",
        });
    }

    private Glyphs() {}
}
