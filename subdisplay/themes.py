# Colours from design/reference/SubScreen.dc.html + design/tokens.json.
# ground/ink/soft/cool/accent feed the OEM colour overrides; charge/low are the launcher's
# battery fills (bar1Shade/bar2Shade in K95Theme.kt) for the status glyphs (glyphs.py).
THEMES = {
 "camp":  dict(label="Cozy Camp", frame="#4A3426", cream="#FBF5E8", ink="#4A3426", soft="#8C7560",
               bevel="#C9B596", bar="#B9CC92", petbox="#A9C1DE",
               accent="#C97A5C", good="#8EA466", cool="#5E7D3E",
               charge="#8EA466", low="#C97A5C",
               pet="cat1", title="hello!"),
 "girly": dict(label="Retro Girly", frame="#5B3A7A", cream="#FFF3F8", ink="#5B3A7A", soft="#9A7DD8",
               bevel="#D9B8E6", bar="#F7A8C8", petbox="#CDE3FA",
               accent="#D9739E", good="#9A7DD8", cool="#8A5CC7",
               charge="#D9739E", low="#9A7DD8",
               pet="cat1", title="hello!"),
}

# Layout sizes in design px (284x240 outer screen). dp_px = px per dp on the outer display
# (measured with `dumpsys display`; see SPEC.md > Outer screen).
# 2026-12-07, second pass after photos: the pet gets its own line (3x the 32 px GIF) with the
# clock centred under it; the date moved into the title bar. Mode screens: numbers up, labels
# down, so a count reads first and its label second. clock_pull pulls the clock's line up under
# the pet box (VT323 leaves ~1/4 em empty above the digits).
LAYOUT = dict(dp_px=1.375, title_h=32, title_px=20, heart_px=26, strip_h=26, status_icon=22,
              battery_icon=22, battery_w=28, mode_icon=24, clock_px=64, clock_pull=6, clock_top=6, date_px=16,
              num_scale=1.2, label_scale=0.5, marquee_scale=0.8, pet_px=96, petbox_px=100,
              # music (iPod-style): art_px = 2x the hook's 32 px pixelated cover, so blocks stay square
              art_px=64, music_app_px=14, music_title_px=24, music_artist_px=18, time_px=22, bar_h=10)
