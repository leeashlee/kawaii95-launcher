"""Generates the overlay's res/layout/activity_main.xml from the OEM layout.

The OEM code binds this layout with AndroidX data binding: 67 views found by `binding_N` tag and
7 by id (bg, battery_bar_layout, sim_bar_layout, sound_mode, status_bar_layout, tv_content,
music_icon). It only sets text and visibility on them. So we may move and restyle any view, but
must keep every tagged/id'd view with its class. Decorative views we add get no id or tag.

New structure (design/reference/SubScreen.dc.html):
  ConstraintLayout#main
    ImageView#bg                      full screen, @color/black = theme frame colour
    LinearLayout (window, 10px inset, bevel)
      LinearLayout title bar          heart icon + date ... _ [] x buttons
      RelativeLayout#tv_content       every OEM mode group (idle pet + clock, calls, music, ...)
      LinearLayout bottom strip       status icons left, sound/sim/battery right

References: OEM ids/attrs keep their names (targetres.py declares them so the idmap maps them
onto the OEM numbers); OEM strings are inlined; our own resources are named `k95_*`.
"""
import re
import xml.etree.ElementTree as ET

A = "http://schemas.android.com/apk/res/android"
APP = "http://schemas.android.com/apk/res-auto"
TARGET = "com.hnlens.app.subdisplay"
ET.register_namespace("android", A)
ET.register_namespace("app", APP)


def a(name):
    return f"{{{A}}}{name}"


def normalise(src, dump_res):
    """Decompiled XML -> parseable XML with named refs (hex ids -> @id/name or @id/h7f......)."""
    by_id = {v["id"]: f'{v["type"]}/{v["name"]}' for v in dump_res.values()}

    def hexref(m):
        h = m.group(1)
        n = by_id.get(h)
        if n is None:
            return f'"@id/k95_h{h[2:]}"'
        return f'"@{n}"'
    src = re.sub(r'"(0x7f[0-9a-f]{6})"', hexref, src)
    src = src.replace('"@+id/', '"@id/')
    # app:bodeStyle="?0x7f08012e": jadx printed the enum's (stripped) name id; 0x7f08012e = value 2
    src = re.sub(r'app:bodeStyle="\?0x7f08012e"', 'app:bodeStyle="v2"', src)
    src = re.sub(r'app:bodeStyle="\?0x7f080165"', 'app:bodeStyle="v1"', src)
    return src


NUMBER_VIEWS = ("TextClock", "com.hnlens.app.subdisplay.view.BoldTextClock",
                "com.hnlens.app.subdisplay.view.BoldTextView")
LABEL_VIEWS = ("TextView", "com.hnlens.app.subdisplay.view.MarqueeTextView")
MARQUEE = "com.hnlens.app.subdisplay.view.SimpleMarqueeView"


def scale_dim(v, f):
    m = re.fullmatch(r"([\d.]+)(dp|sp)", v or "")
    if not m:
        return v
    return f"{round(float(m.group(1)) * f):d}dp"


def px(n, t):
    """Design px -> dp string for the outer display's density."""
    return f"{n / t['dp_px']:g}dp"


def restyle_content(tv, t):
    """Fonts and sizes for the mode groups inside tv_content."""
    tv.set(a("paddingTop"), "0dp")
    for el in tv.iter():
        tag = el.tag
        if tag in NUMBER_VIEWS:
            el.set(a("fontFamily"), "@font/k95_vt323")
            el.set(a("includeFontPadding"), "false")
            el.set(a("textSize"), scale_dim(el.get(a("textSize")), t["num_scale"]))
        elif tag in LABEL_VIEWS:
            el.set(a("fontFamily"), "@font/k95_dotgothic16")
            el.set(a("textSize"), scale_dim(el.get(a("textSize")), t["label_scale"]))
        elif tag == MARQUEE:   # draws with its own Paint: only size and colour apply
            k = f"{{{APP}}}textSize"
            el.set(k, scale_dim(el.get(k), t["marquee_scale"]))
            # bodeStyle 2 strokes the (system-font) text 0.7 px, which reads as bold next to
            # the pixel fonts; 1 = plain fill. Its typeface can't be changed from resources.
            el.set(f"{{{APP}}}bodeStyle", "v1")
        # app-icon slots in the mode rows (ic_call, ic_message, ...): fixed size so pack PNGs
        # land on whole pixels instead of wrap_content at their own size
        if tag == "ImageView" and (el.get(a("src")) or "").startswith("@drawable/ic_") \
                and el.get(a("layout_width")) == "wrap_content" and el.get(a("id")) != "@id/h7f0800ff":
            el.set(a("layout_width"), px(t["mode_icon"], t))
            el.set(a("layout_height"), px(t["mode_icon"], t))
            el.set(a("scaleType"), "fitCenter")

    # idle screen: the pet box on its own line as the clock's drawableTop (so it hides with the
    # clock whenever another mode shows), the clock centred under it. The date goes to the title
    # bar (build() moves it).
    for el in tv:
        if el.get(a("id")) == "@id/clock_time":
            el.set(a("layout_width"), "match_parent")
            el.set(a("layout_marginTop"), px(t["clock_top"], t))
            el.set(a("gravity"), "center_horizontal")
            el.set(a("textSize"), px(t["clock_px"], t))
            el.set(a("drawableTop"), "@drawable/k95_petbox")
            el.set(a("drawablePadding"), px(-t["clock_pull"], t))
    return tv


def music_panel(tv, t):
    """iPod-style now-playing: pixel album art box | title / artist, then elapsed, bar, remaining.

    The OEM binds sv_music_name (47), sv_music_singer (46) and the icon row (48: music_icon + app
    name 49) and shows them together in music mode. All of them go inside 48, so they hide with it,
    and so do our time row and bar. Those start GONE: only the LSPosed hook (subdisplay/hook) knows
    the song's position and length. It finds them by their k95_* tags (data binding only reads
    binding_*/layout tags, and clears those).
    """
    kids = {el.get(a("tag")): el for el in tv}
    name, singer, row = kids["binding_47"], kids["binding_46"], kids["binding_48"]
    tv.remove(name); tv.remove(singer)
    icon = next(c for c in row if c.get(a("id")) == "@id/music_icon")
    app = next(c for c in row if c.get(a("tag")) == "binding_49")
    for c in list(row):
        row.remove(c)
    row.attrib = {k: v for k, v in row.attrib.items() if k in (a("tag"),)}
    row.attrib.update({a("orientation"): "vertical", a("layout_width"): "match_parent",
                       a("layout_height"): "wrap_content", a("layout_centerVertical"): "true",
                       a("paddingStart"): px(10, t), a("paddingEnd"): px(10, t)})

    top = ET.SubElement(row, "LinearLayout", {
        a("orientation"): "horizontal", a("layout_width"): "match_parent",
        a("layout_height"): "wrap_content", a("gravity"): "center_vertical"})
    box = ET.SubElement(top, "FrameLayout", {
        a("layout_width"): px(t["art_px"] + 4, t), a("layout_height"): px(t["art_px"] + 4, t),
        a("background"): "@drawable/k95_artbox", a("padding"): px(2, t)})
    icon.attrib = {a("id"): "@id/music_icon", a("layout_width"): "match_parent",
                   a("layout_height"): "match_parent", a("scaleType"): "fitCenter",
                   a("src"): "@drawable/ic_music"}
    box.append(icon)
    # the text column is exactly as tall as the art box; title and artist split it, so the block
    # lines up with the cover's top and bottom edges
    col = ET.SubElement(top, "LinearLayout", {
        a("tag"): "k95_music_text", a("orientation"): "vertical", a("layout_width"): "0dp",
        a("layout_height"): px(t["art_px"] + 4, t), a("layout_weight"): "1", a("layout_marginStart"): px(14, t)})
    # the player's name (binding_49): the OEM only sets its text, so it can stay hidden. Kept as the
    # column's first child: the hook takes DotGothic16 from it for the song names.
    app.attrib = {a("tag"): "binding_49", a("visibility"): "gone",
                  a("layout_width"): "match_parent", a("layout_height"): "wrap_content",
                  a("textSize"): px(t["music_app_px"], t), a("textColor"): "@color/text_gray",
                  a("fontFamily"): "@font/k95_dotgothic16", a("includeFontPadding"): "false",
                  a("singleLine"): "true", a("ellipsize"): "end"}
    col.append(app)
    for m, size, colour in ((name, "music_title_px", "@color/text_white"),
                            (singer, "music_artist_px", "@color/text_gray")):
        for k in list(m.attrib):
            if k.startswith(f"{{{A}}}layout_") or k in (a("paddingStart"), a("paddingEnd")):
                del m.attrib[k]
        m.set(a("layout_width"), "match_parent")
        m.set(a("layout_height"), "0dp")
        m.set(a("layout_weight"), "1")
        m.set(f"{{{APP}}}textSize", px(t[size], t))
        m.set(f"{{{APP}}}textColor", colour)
        m.set(f"{{{APP}}}gravity", "v1")   # 1 = start (default 2 centres short names)
        col.append(m)

    times = ET.SubElement(row, "LinearLayout", {
        a("tag"): "k95_times", a("visibility"): "gone", a("orientation"): "horizontal",
        a("layout_width"): "match_parent", a("layout_height"): "wrap_content",
        a("gravity"): "center_vertical", a("layout_marginTop"): px(10, t)})
    num = {a("layout_width"): "wrap_content", a("layout_height"): "wrap_content",
           a("textSize"): px(t["time_px"], t), a("textColor"): "@color/text_white",
           a("fontFamily"): "@font/k95_vt323", a("includeFontPadding"): "false"}
    ET.SubElement(times, "TextView", {a("tag"): "k95_elapsed", a("text"): "0:00", **num})
    ET.SubElement(times, "ProgressBar", {
        a("tag"): "k95_progress", "style": "?android:attr/progressBarStyleHorizontal",
        a("layout_width"): "0dp", a("layout_height"): px(t["bar_h"], t), a("layout_weight"): "1",
        a("minHeight"): px(t["bar_h"], t), a("maxHeight"): px(t["bar_h"], t),
        a("layout_marginStart"): px(6, t), a("layout_marginEnd"): px(6, t),
        a("indeterminate"): "false", a("max"): "1000", a("progress"): "0",
        a("progressDrawable"): "@drawable/k95_progress"})
    ET.SubElement(times, "TextView", {a("tag"): "k95_remain", a("text"): "-0:00", **num})
    return tv


def date_for_title(tv, t):
    """Take the idle date TextClock (binding_15) out of tv_content, sized for the title bar."""
    date = next(el for el in tv if el.get(a("tag")) == "binding_15")
    tv.remove(date)
    for k in list(date.attrib):
        if k.startswith(f"{{{A}}}layout_"):
            del date.attrib[k]
    date.set(a("layout_width"), "wrap_content")
    date.set(a("layout_height"), "wrap_content")
    date.set(a("textSize"), px(t["date_px"], t))
    date.set(a("fontFamily"), "@font/k95_dotgothic16")
    date.set(a("includeFontPadding"), "false")
    return date


def status_icon(el, t, size):
    el.set(a("layout_width"), px(size, t))
    el.set(a("layout_height"), px(size, t))
    el.set(a("scaleType"), "fitCenter")
    for k in ("layout_marginBottom", "layout_marginHorizontal", "layout_marginStart", "layout_marginEnd"):
        el.attrib.pop(a(k), None)
    for k in list(el.attrib):
        if k.startswith(f"{{{APP}}}layout_constraint"):
            del el.attrib[k]
    el.set(a("layout_marginEnd"), px(2, t))
    return el


def strip_constraints(el):
    for k in list(el.attrib):
        if k.startswith(f"{{{APP}}}layout_constraint") or k in (a("layout_marginBottom"), a("layout_marginEnd"),
                                                                a("layout_marginHorizontal"), a("layout_marginStart"),
                                                                a("layout_marginTop")):
            del el.attrib[k]
    el.set(a("layout_gravity"), "center_vertical")
    return el


OWN_STRINGS = ("format_date",)


def inline_strings(root, dump_res):
    """@string/x -> the OEM's English text (declaring x would replace it in every language)."""
    for el in root.iter():
        for k, v in list(el.attrib.items()):
            m = re.fullmatch(r"@string/(\w+)", v)
            if m and m.group(1) not in OWN_STRINGS:
                e = dump_res.get(f"string/{m.group(1)}")
                if e is None or e["default"] is None:
                    raise SystemExit(f"no default text for @string/{m.group(1)}")
                el.set(k, e["default"].replace('\\"', '"').replace("\\'", "'"))


def build(src, dump_res, t):
    root = ET.fromstring(normalise(src, dump_res))
    kids = list(root)
    byid = {k.get(a("id")): k for k in kids}
    bytag = {k.get(a("tag")): k for k in kids}
    bg = byid["@id/bg"]
    status = [bytag[f"binding_{i}"] for i in (1, 2, 3, 4)]
    right = [byid[i] for i in ("@id/sound_mode", "@id/status_bar_layout", "@id/sim_bar_layout",
                               "@id/battery_bar_layout")]
    tv = byid["@id/tv_content"]
    accounted = {id(x) for x in [bg, tv, *status, *right]}
    rest = [k for k in kids if id(k) not in accounted]
    if rest:
        raise SystemExit(f"unplaced root views: {[k.attrib for k in rest]}")

    new = ET.Element(root.tag, {k: v for k, v in root.attrib.items()})
    new.append(bg)
    win = ET.SubElement(new, "LinearLayout", {
        a("orientation"): "vertical", a("layout_width"): "0dp", a("layout_height"): "0dp",
        a("layout_margin"): px(10, t), a("background"): "@drawable/k95_window",
        a("padding"): px(2, t),
        f"{{{APP}}}layout_constraintTop_toTopOf": "parent",
        f"{{{APP}}}layout_constraintBottom_toBottomOf": "parent",
        f"{{{APP}}}layout_constraintStart_toStartOf": "parent",
        f"{{{APP}}}layout_constraintEnd_toEndOf": "parent"})

    title = ET.SubElement(win, "LinearLayout", {
        a("orientation"): "horizontal", a("layout_width"): "match_parent",
        a("layout_height"): px(t["title_h"], t), a("gravity"): "center_vertical",
        a("background"): "@drawable/k95_titlebar", a("paddingStart"): px(8, t),
        a("paddingEnd"): px(8, t), a("paddingBottom"): px(2, t)})
    ET.SubElement(title, "ImageView", {
        a("layout_width"): px(t["heart_px"], t), a("layout_height"): px(t["heart_px"], t),
        a("layout_marginEnd"): px(5, t), a("src"): "@drawable/k95_heart", a("scaleType"): "fitCenter"})
    # mini Win95 title bar on every screen: heart icon, the date as the window title, _ [] x.
    # The date is our own TextClock: the OEM's (binding_15) only shows in idle mode. Theirs must
    # stay in the layout, so it sits in a container that is always hidden.
    ET.SubElement(title, "TextClock", {
        a("layout_width"): "wrap_content", a("layout_height"): "wrap_content",
        a("format12Hour"): "@string/format_date", a("format24Hour"): "@string/format_date",
        a("textColor"): "@color/text_white", a("textSize"): px(t["date_px"], t),
        a("fontFamily"): "@font/k95_dotgothic16", a("includeFontPadding"): "false",
        a("singleLine"): "true"})
    ET.SubElement(title, "View", {a("layout_width"): "0dp", a("layout_height"): "1dp",
                                  a("layout_weight"): "1"})
    ET.SubElement(title, "ImageView", {
        a("layout_width"): "wrap_content", a("layout_height"): "wrap_content",
        a("src"): "@drawable/k95_winbtns", a("scaleType"): "center"})
    hidden = ET.SubElement(title, "FrameLayout", {a("layout_width"): "0dp", a("layout_height"): "0dp",
                                                  a("visibility"): "gone"})
    hidden.append(date_for_title(tv, t))

    for k in list(tv.attrib):
        if k.startswith(f"{{{APP}}}layout_constraint") or k in (a("layout_marginTop"), a("layout_marginBottom")):
            del tv.attrib[k]
    tv.set(a("layout_width"), "match_parent")
    tv.set(a("layout_height"), "0dp")
    tv.set(a("layout_weight"), "1")
    win.append(music_panel(restyle_content(tv, t), t))

    strip = ET.SubElement(win, "LinearLayout", {
        a("orientation"): "horizontal", a("layout_width"): "match_parent",
        a("layout_height"): px(t["strip_h"], t), a("gravity"): "center_vertical",
        a("background"): "@drawable/k95_strip", a("paddingTop"): px(2, t),
        a("paddingStart"): px(8, t), a("paddingEnd"): px(8, t)})
    for s in status:
        strip.append(status_icon(s, t, t["status_icon"]))
    ET.SubElement(strip, "View", {a("layout_width"): "0dp", a("layout_height"): "1dp",
                                  a("layout_weight"): "1"})
    for grp in right:
        strip_constraints(grp)
        for c in grp:
            if c.tag == "ImageView":
                size = t["battery_icon"] if grp.get(a("id")) == "@id/battery_bar_layout" else t["status_icon"]
                if c.get(a("tag")) == "binding_8":   # small charging bolt: keep its own size
                    continue
                # the battery is the launcher's 26 px wide one (glyphs.py), so its slot is wider
                wide = grp.get(a("id")) == "@id/battery_bar_layout"
                c.set(a("layout_width"), px(t["battery_w"] if wide else size, t))
                c.set(a("layout_height"), px(size, t))
                c.set(a("scaleType"), "fitCenter")
                c.attrib.pop(a("layout_marginStart"), None)
                c.set(a("layout_marginStart"), px(2, t))
        strip.append(grp)

    inline_strings(new, dump_res)
    # aapt2 needs ids declared before use; targetres.declarations() declares them all
    return '<?xml version="1.0" encoding="utf-8"?>\n' + ET.tostring(new, encoding="unicode") + "\n"


def check_bindings(orig_norm, out_xml):
    """Every tag and id in the original must survive with the same view class."""
    def index(x):
        r = ET.fromstring(x)
        out = {}
        for el in r.iter():
            for key in (el.get(a("tag")), el.get(a("id"))):
                if key:
                    out[key] = el.tag
        return out
    o, n = index(orig_norm), index(out_xml)
    bad = {k: (v, n.get(k)) for k, v in o.items() if n.get(k) != v}
    if bad:
        raise SystemExit(f"binding views lost or retyped: {bad}")
    return len(o)
