#!/usr/bin/env python3
"""Builds the Kawaii95 outer-screen overlays (camp + girly) and the Magisk module zip.

Each overlay replaces com.hnlens.app.subdisplay's activity_main layout with the design's window
(title bar, VT323 clock, pet box, status strip), adds the pixel fonts and the pet, swaps the OEM
icons for icon-pack pictures and the status glyphs for our own.

Inputs (none of them are committed: OEM files and paid packs):
  K95_TARGET_APK  the phone's ls_app_subdisplay.apk   (default: subdisplay/target/, then ../../)
  K95_DECOMPILED  jadx output of that APK             (default: ../../decompiled)
  K95_RETRO       Retro Girly pack folders, ':'-sep.  (default: ~/Documents/Retro-Girly-Icons-0*-v2)
  assets/         the launcher's imported packs (icons, deco, pets)
Run: python3 subdisplay/build.py   (needs Pillow and Android build-tools 34)

Status glyphs (battery, SIM, sound, airplane, recorder…) are our own, in the launcher's style
(glyphs.py), in both builds.
--public builds the version that may be shared (out/public/kawaii95-subdisplay-magisk-public.zip):
camp icons come from art-public/ (CC0 Lucid tiles) instead of the personal-use Cozy Bakery pack.
"""
import glob, os, re, shutil, subprocess, sys, zipfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__)); REPO = os.path.dirname(HERE)
sys.path.insert(0, HERE)
from themes import THEMES, LAYOUT
from icons import ICONS, PUBLIC_CAMP
import glyphs
import layout, targetres

TARGET = "com.hnlens.app.subdisplay"
SDK = os.path.expanduser(os.environ.get("ANDROID_HOME", "~/Library/Android/sdk"))
BT = os.path.join(SDK, "build-tools", "34.0.0")
AAPT2, ZIPALIGN, APKSIGNER = (os.path.join(BT, n) for n in ("aapt2", "zipalign", "apksigner"))
ANDROID_JAR = os.path.join(SDK, "platforms", "android-34", "android.jar")
PUBLIC = "--public" in sys.argv
OUT = os.path.join(HERE, "out", "public" if PUBLIC else ""); WORK = os.path.join(HERE, "work", "public" if PUBLIC else "")
KEY = os.path.join(HERE, "k95-overlay.jks")


def first(*paths):
    for p in paths:
        if p and os.path.exists(p):
            return p
    raise SystemExit(f"missing input, tried: {paths}")


TARGET_APK = first(os.environ.get("K95_TARGET_APK"), os.path.join(HERE, "target", "ls_app_subdisplay.apk"),
                   os.path.join(REPO, "..", "ls_app_subdisplay.apk"))
DECOMPILED = first(os.environ.get("K95_DECOMPILED"), os.path.join(REPO, "..", "decompiled"))
RETRO = (os.environ.get("K95_RETRO", "").split(":") if os.environ.get("K95_RETRO")
         else sorted(glob.glob(os.path.expanduser("~/Documents/Retro-Girly-Icons-0*-v2"))))
FONTS = {"k95_vt323": "vt323.ttf", "k95_dotgothic16": "dotgothic16.ttf", "k95_pixelify": "pixelify_sans.ttf"}

def run(c):
    subprocess.run(c, check=True)


def w(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    open(path, "w").write(text)


def px(n):
    return f"{n / LAYOUT['dp_px']:g}dp"


def icon_png(key, theme, size, dst):
    """Pack picture -> PNG at exactly `size` device px (drawable-nodpi, so Android never rescales)."""
    _, camp, retro = ICONS[key]
    if PUBLIC and theme == "camp" and key in PUBLIC_CAMP:
        # art-public tiles: a 24-cell pixel grid drawn at 4x (96 px), the tile itself in cells 1..22.
        # Back to 1 px per cell, then crop the transparent edge for the 22 px slots.
        im = Image.open(os.path.join(REPO, PUBLIC_CAMP[key])).convert("RGBA").resize((24, 24), Image.NEAREST)
        if size < 24:
            m = (24 - size) // 2
            im = im.crop((m, m, m + size, m + size))
        elif size > 24:
            k = size // 24
            big = Image.new("RGBA", (size, size), (0, 0, 0, 0))
            big.alpha_composite(im.resize((24 * k, 24 * k), Image.NEAREST), ((size - 24 * k) // 2,) * 2)
            im = big
        im.save(dst)
        return
    if theme == "girly":
        src = None
        for s in [n for n in (32, 24, 16) if n <= size] or [16]:
            for d in RETRO:
                p = os.path.join(d, "PNG", str(s), retro + ".png")
                if os.path.exists(p):
                    src = p; break
            if src: break
        if not src:
            raise SystemExit(f"Retro Girly icon {retro} not found in {RETRO}")
    else:
        src = os.path.join(REPO, camp)
    if src.endswith(".svg") or theme == "girly":
        # pixel art: biggest whole-number scale that fits the slot, centred
        art = pixel_svg(src) if src.endswith(".svg") else Image.open(src).convert("RGBA")
        k = max(1, size // max(art.size))
        art = art.resize((art.width * k, art.height * k), Image.NEAREST)
        im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        im.alpha_composite(art, ((size - art.width) // 2, (size - art.height) // 2))
        im.save(dst)
        return
    im = Image.open(src).convert("RGBA")
    if im.size != (size, size):
        # integer shrink of pixel art keeps blocks; anything else box-filters like the launcher does
        f = im.width / size
        im = im.resize((size, size), Image.NEAREST if f == int(f) and f < 1 else Image.BOX)
    im.save(dst)


def pixel_svg(path):
    """SVG made of equal <rect> cells (assets/icons/lucid) -> image with one pixel per cell."""
    rects = [tuple(map(int, r[:4])) + (r[4],) for r in re.findall(
        r'<rect x="(\d+)" y="(\d+)" width="(\d+)" height="(\d+)" fill="(#[0-9A-Fa-f]{6})"', open(path).read())]
    cell = min(r[2] for r in rects)
    wdt = max(r[0] + r[2] for r in rects) // cell; hgt = max(r[1] + r[3] for r in rects) // cell
    im = Image.new("RGBA", (wdt, hgt), (0, 0, 0, 0))
    for x, y, rw, rh, fill in rects:
        rgb = tuple(int(fill[i:i + 2], 16) for i in (1, 3, 5))
        for dx in range(rw // cell):
            for dy in range(rh // cell):
                im.putpixel((x // cell + dx, y // cell + dy), rgb + (255,))
    return im


def pet_gif(name, size, dst):
    """32 px pet GIF -> `size` px with nearest-neighbour, same frame timing, looping."""
    src = Image.open(os.path.join(REPO, "assets", "pets", f"{name}-idle.gif"))
    frames, durs = [], []
    for i in range(src.n_frames):
        src.seek(i)
        frames.append(src.convert("RGBA").resize((size, size), Image.NEAREST))
        durs.append(src.info.get("duration", 130))
    frames[0].save(dst, save_all=True, append_images=frames[1:], duration=durs, loop=0, disposal=2,
                   optimize=False)


def winbtns(t, dst):
    """Win95 minimise / maximise / close buttons, drawn pixel by pixel at device size."""
    W, H, GAP = 22, 20, 2
    hexc = lambda c: tuple(int(c[i:i + 2], 16) for i in (1, 3, 5)) + (255,)
    face, ink, soft, white = hexc(t["cream"]), hexc(t["ink"]), hexc(t["bevel"]), (255, 255, 255, 255)
    img = Image.new("RGBA", (3 * W + 2 * GAP, H), (0, 0, 0, 0))
    def rect(x0, y0, x1, y1, c):   # inclusive
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                img.putpixel((x, y), c)
    for i in range(3):
        o = i * (W + GAP)
        rect(o, 0, o + W - 1, H - 1, ink)                   # outer shadow (bottom/right)
        rect(o, 0, o + W - 2, H - 2, white)                 # highlight (top/left)
        rect(o + 1, 1, o + W - 2, H - 2, soft)              # inner shadow
        rect(o + 1, 1, o + W - 3, H - 3, face)
        if i == 0:                                          # _
            rect(o + 6, 13, o + 14, 14, ink)
        elif i == 1:                                        # []
            rect(o + 5, 4, o + 15, 14, ink)
            rect(o + 6, 7, o + 14, 13, face)
        else:                                               # x
            for k in range(9):
                rect(o + 6 + k, 5 + k, o + 7 + k, 5 + k, ink)
                rect(o + 14 - k, 5 + k, o + 15 - k, 5 + k, ink)
    img.save(dst)


def drawables(t, res):
    d = res + "/drawable"
    # window: 2px white edge all round, 3px bevel inside bottom/right, cream fill
    w(d + "/k95_window.xml", f'''<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
  <item><shape><solid android:color="#FFFFFF"/></shape></item>
  <item android:left="{px(2)}" android:top="{px(2)}" android:right="{px(2)}" android:bottom="{px(2)}"><shape><solid android:color="{t['bevel']}"/></shape></item>
  <item android:left="{px(2)}" android:top="{px(2)}" android:right="{px(5)}" android:bottom="{px(5)}"><shape><solid android:color="{t['cream']}"/></shape></item>
</layer-list>
''')
    w(d + "/k95_titlebar.xml", f'''<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
  <item><shape><solid android:color="{t['ink']}"/></shape></item>
  <item android:bottom="{px(2)}"><shape><solid android:color="{t['bar']}"/></shape></item>
</layer-list>
''')
    w(d + "/k95_strip.xml", f'''<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
  <item android:height="{px(2)}" android:gravity="top|fill_horizontal"><shape><solid android:color="{t['bevel']}"/></shape></item>
</layer-list>
''')
    w(d + "/k95_artbox.xml", f'''<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
  <item><shape><solid android:color="{t['ink']}"/></shape></item>
  <item android:left="{px(2)}" android:top="{px(2)}" android:right="{px(2)}" android:bottom="{px(2)}"><shape><solid android:color="{t['petbox']}"/></shape></item>
</layer-list>
''')
    # song progress: inked track, cream inside, filled with the title-bar colour
    w(d + "/k95_progress.xml", f'''<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
  <item android:id="@android:id/background"><layer-list>
    <item><shape><solid android:color="{t['ink']}"/></shape></item>
    <item android:left="{px(2)}" android:top="{px(2)}" android:right="{px(2)}" android:bottom="{px(2)}"><shape><solid android:color="{t['cream']}"/></shape></item>
  </layer-list></item>
  <item android:id="@android:id/progress" android:left="{px(2)}" android:top="{px(2)}" android:right="{px(2)}" android:bottom="{px(2)}">
    <clip><shape><solid android:color="{t['bar']}"/></shape></clip>
  </item>
</layer-list>
''')
    b, p = LAYOUT["petbox_px"], LAYOUT["pet_px"]
    inset = (b - p) // 2
    w(d + "/k95_petbox.xml", f'''<layer-list xmlns:android="http://schemas.android.com/apk/res/android">
  <item android:width="{px(b)}" android:height="{px(b)}"><shape><solid android:color="{t['ink']}"/></shape></item>
  <item android:width="{px(b - 4)}" android:height="{px(b - 4)}" android:left="{px(2)}" android:top="{px(2)}"><shape><solid android:color="{t['petbox']}"/></shape></item>
  <item android:width="{px(p)}" android:height="{px(p)}" android:left="{px(inset)}" android:top="{px(b - 2 - p)}">
    <animated-image android:src="@raw/k95_pet" android:autoStart="true" android:repeatCount="-1"/>
  </item>
</layer-list>
''')


def build_theme(key, dump_res, layout_xml):
    t = dict(THEMES[key]); pkg = f"com.kawaii95.subdisplay.{key}"
    wd = os.path.join(WORK, key); shutil.rmtree(wd, ignore_errors=True)
    res = wd + "/res"
    w(wd + "/AndroidManifest.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}"
    android:versionCode="2" android:versionName="2.0">
    <overlay android:targetPackage="{TARGET}" android:priority="95"
        android:resourcesMap="@xml/k95_overlays"/>
    <application android:label="Kawaii95 outer screen: {t['label']}" android:hasCode="false"/>
</manifest>
''')
    w(res + "/values/colors.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="black">{t['frame']}</color>
    <color name="text_white">{t['ink']}</color>
    <color name="text_gray">{t['soft']}</color>
    <color name="text_purple">{t['cool']}</color>
    <color name="text_yellow">{t['accent']}</color>
</resources>
''')
    w(res + "/values/strings.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="format_date">EEE · MMM dd</string>
</resources>
''')
    w(res + "/layout/activity_main.xml", layout_xml)
    os.makedirs(res + "/font"); os.makedirs(res + "/raw"); os.makedirs(res + "/drawable-nodpi")
    for rn, fn in FONTS.items():
        shutil.copy(os.path.join(REPO, "app/src/main/res/font", fn), f"{res}/font/{rn}.ttf")
    pet_gif(t["pet"], LAYOUT["pet_px"], res + "/raw/k95_pet.gif")
    drawables(t, res)
    winbtns(t, res + "/drawable-nodpi/k95_winbtns.png")
    for n, (size_key, _, _) in ICONS.items():
        icon_png(n, key, LAYOUT[size_key], f"{res}/drawable-nodpi/{n}.png")
    # status glyphs in the launcher's style (glyphs.py): our own art, in both builds
    glyphs.write_all(t, res + "/drawable-nodpi", LAYOUT["battery_w"])

    own = set()
    for root, _, files in os.walk(res):
        typ = os.path.basename(root).split("-")[0]
        for f in files:
            if typ == "values":
                own |= {f"{tt}/{nn}" for tt, nn in re.findall(r'<(color|string|dimen)\s+name="(\w+)"', open(os.path.join(root, f)).read())}
            else:
                own.add(f"{typ}/{os.path.splitext(f)[0]}")
    decls = targetres.declarations(layout_xml, dump_res, own)
    w(res + "/values/k95_target_decls.xml", decls)
    declared = set()
    for m in re.finditer(r'<item type="id" name="(\w+)"|<attr name="(\w+)"', decls):
        declared.add(f"id/{m.group(1)}" if m.group(1) else f"attr/{m.group(2)}")
    w(res + "/xml/k95_overlays.xml", targetres.resources_map(dump_res, own | declared))
    run([AAPT2, "compile", "--dir", res, "-o", wd + "/res.zip"])
    run([AAPT2, "link", "-I", ANDROID_JAR, "--manifest", wd + "/AndroidManifest.xml",
         "-o", wd + "/unsigned.apk", "--no-auto-version", "--no-resource-removal", "-0", "gif",
         "--min-sdk-version", "33", "--target-sdk-version", "34", wd + "/res.zip"])
    run([ZIPALIGN, "-f", "-p", "4", wd + "/unsigned.apk", wd + "/aligned.apk"])
    apk = os.path.join(OUT, f"Kawaii95Sub_{key}.apk")
    run([APKSIGNER, "sign", "--ks", KEY, "--ks-pass", "pass:kawaii95", "--out", apk, wd + "/aligned.apk"])
    return apk


HOOK_PKG = "com.kawaii95.subdisplay.hook"


def build_hook():
    """LSPosed module (hook/): song time, progress bar, pixel album art, pixel font on song names.

    Plain javac + d8 against android.jar and our compile-only stubs of the Xposed API 82, so no
    Gradle and no download; LSPosed supplies the real API classes at runtime.
    """
    src = os.path.join(HERE, "hook"); wd = os.path.join(WORK, "hook"); shutil.rmtree(wd, ignore_errors=True)
    java = lambda d: [os.path.join(r, f) for r, _, fs in os.walk(d) for f in fs if f.endswith(".java")]
    run(["javac", "-source", "8", "-target", "8", "-nowarn", "-Xlint:-options", "-cp", ANDROID_JAR,
         "-d", wd + "/stubs", *java(src + "/stubs")])
    run(["jar", "cf", wd + "/stubs.jar", "-C", wd + "/stubs", "."])
    run(["javac", "-source", "8", "-target", "8", "-Xlint:-options", "-cp", f"{ANDROID_JAR}:{wd}/stubs.jar",
         "-d", wd + "/classes", *java(src + "/src")])
    classes = [os.path.join(r, f) for r, _, fs in os.walk(wd + "/classes") for f in fs]
    os.makedirs(wd + "/dex")
    run([os.path.join(BT, "d8"), "--release", "--min-api", "33", "--lib", ANDROID_JAR,
         "--classpath", wd + "/stubs.jar", "--output", wd + "/dex", *classes])
    w(wd + "/AndroidManifest.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{HOOK_PKG}"
    android:versionCode="1" android:versionName="1.0">
    <application android:label="Kawaii95 outer screen music">
        <meta-data android:name="xposedmodule" android:value="true"/>
        <meta-data android:name="xposeddescription"
            android:value="Song time, progress bar and pixel album art on the outer screen; pixel font for song names"/>
        <meta-data android:name="xposedminversion" android:value="82"/>
        <meta-data android:name="xposedscope" android:resource="@array/xposed_scope"/>
    </application>
</manifest>
''')
    w(wd + f"/res/values/arrays.xml", f'''<?xml version="1.0" encoding="utf-8"?>
<resources><string-array name="xposed_scope"><item>{TARGET}</item></string-array></resources>
''')
    run([AAPT2, "compile", "--dir", wd + "/res", "-o", wd + "/res.zip"])
    run([AAPT2, "link", "-I", ANDROID_JAR, "--manifest", wd + "/AndroidManifest.xml", "-o", wd + "/unsigned.apk",
         "--min-sdk-version", "33", "--target-sdk-version", "34", wd + "/res.zip"])
    with zipfile.ZipFile(wd + "/unsigned.apk", "a", zipfile.ZIP_DEFLATED) as zf:
        zf.write(wd + "/dex/classes.dex", "classes.dex")
        zf.writestr("assets/xposed_init", "com.kawaii95.subdisplay.hook.Hook\n")
    run([ZIPALIGN, "-f", "-p", "4", wd + "/unsigned.apk", wd + "/aligned.apk"])
    apk = os.path.join(OUT, "Kawaii95SubHook.apk")
    run([APKSIGNER, "sign", "--ks", KEY, "--ks-pass", "pass:kawaii95", "--out", apk, wd + "/aligned.apk"])
    return apk


def make_module():
    z = os.path.join(OUT, "kawaii95-subdisplay-magisk-public.zip" if PUBLIC else "kawaii95-subdisplay-magisk.zip")
    if os.path.exists(z):
        os.remove(z)
    mod = os.path.join(HERE, "module")
    with zipfile.ZipFile(z, "w", zipfile.ZIP_DEFLATED) as zf:
        for root, _, files in os.walk(mod):
            for f in files:
                if f == ".DS_Store":
                    continue
                p = os.path.join(root, f)
                zf.write(p, os.path.relpath(p, mod))
        for k in THEMES:
            zf.write(os.path.join(OUT, f"Kawaii95Sub_{k}.apk"), f"system/product/overlay/Kawaii95Sub_{k}.apk")
        # inert unless LSPosed is installed and the module is enabled for the outer-screen app
        zf.write(os.path.join(OUT, "Kawaii95SubHook.apk"), "system/product/app/Kawaii95SubHook/Kawaii95SubHook.apk")
    print("module", z)


def main():
    if not os.path.exists(KEY):
        run(["keytool", "-genkeypair", "-keystore", KEY, "-storepass", "kawaii95", "-keypass", "kawaii95",
             "-alias", "k95", "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
             "-dname", "CN=Kawaii95 Overlay"])
    os.makedirs(OUT, exist_ok=True); os.makedirs(WORK, exist_ok=True)
    dump = subprocess.run([AAPT2, "dump", "resources", TARGET_APK], check=True, capture_output=True,
                          text=True).stdout
    res = targetres.parse_dump(dump)
    orig = open(os.path.join(DECOMPILED, "resources/res/layout/activity_main.xml")).read()
    xml = layout.build(orig, res, LAYOUT)
    n = layout.check_bindings(layout.normalise(orig, res), xml)
    print(f"layout: {n} bound views kept")
    for k in THEMES:
        print("built", build_theme(k, res, xml))
    print("built", build_hook())
    make_module()


if __name__ == "__main__":
    main()
