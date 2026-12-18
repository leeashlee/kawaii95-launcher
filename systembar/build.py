#!/usr/bin/env python3
"""Builds the Kawaii95 system bar: an LSPosed module for SystemUI, wrapped in a Magisk zip.

    source scripts/env.sh && python3 systembar/build.py

Out: systembar/out/Kawaii95Bar.apk (the LSPosed module) and
     systembar/out/kawaii95-systembar-magisk.zip (installs that APK as a system app + the Action
     button that switches themes).

Plain javac + d8 against android.jar and the compile-only Xposed API 82 stubs in
subdisplay/hook/stubs, like the outer-screen hook: no Gradle, no download. Nothing here comes
from a paid pack: the art is code (TrayView.java, QsGlyphs.java from the CC0 Lucid pack) and the fonts are SIL OFL, so the zip can be shared.
"""
import glob
import os
import shutil
import subprocess
import zipfile

HERE = os.path.dirname(os.path.abspath(__file__)); REPO = os.path.dirname(HERE)
SDK = os.path.expanduser(os.environ.get("ANDROID_HOME", "~/Library/Android/sdk"))
BT = os.path.join(SDK, "build-tools", "34.0.0")
AAPT2, ZIPALIGN, APKSIGNER, D8 = (os.path.join(BT, n) for n in ("aapt2", "zipalign", "apksigner", "d8"))
ANDROID_JAR = os.path.join(SDK, "platforms", "android-34", "android.jar")
STUBS = os.path.join(REPO, "subdisplay", "hook", "stubs")
FONTS = [os.path.join(REPO, "app", "src", "main", "res", "font", f)
         for f in ("vt323.ttf", "dotgothic16.ttf", "pixelify_sans_semibold.ttf")]
OUT = os.path.join(HERE, "out"); WORK = os.path.join(HERE, "work")
KEY = os.path.join(HERE, "k95-systembar.jks")  # git-ignored; keep it so updates install over the old APK
PKG = "com.kawaii95.systembar"
VERSION = (1, "1.0")


def run(cmd):
    subprocess.run(cmd, check=True)


def java(d):
    return [os.path.join(r, f) for r, _, fs in os.walk(d) for f in fs if f.endswith(".java")]


def build_apk():
    wd = WORK; shutil.rmtree(wd, ignore_errors=True); os.makedirs(wd + "/dex")
    run(["javac", "-source", "8", "-target", "8", "-nowarn", "-Xlint:-options", "-cp", ANDROID_JAR,
         "-d", wd + "/stubs", *java(STUBS)])
    run(["jar", "cf", wd + "/stubs.jar", "-C", wd + "/stubs", "."])
    run(["javac", "-source", "8", "-target", "8", "-Xlint:-options", "-cp", f"{ANDROID_JAR}:{wd}/stubs.jar",
         "-d", wd + "/classes", *java(os.path.join(HERE, "hook", "src"))])
    classes = [os.path.join(r, f) for r, _, fs in os.walk(wd + "/classes") for f in fs]
    run([D8, "--release", "--min-api", "34", "--lib", ANDROID_JAR, "--classpath", wd + "/stubs.jar",
         "--output", wd + "/dex", *classes])
    os.makedirs(wd + "/res/values")
    with open(wd + "/AndroidManifest.xml", "w") as f:
        f.write(f'''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{PKG}"
    android:versionCode="{VERSION[0]}" android:versionName="{VERSION[1]}">
    <application android:label="Kawaii95 status bar" android:hasCode="true">
        <meta-data android:name="xposedmodule" android:value="true"/>
        <meta-data android:name="xposeddescription"
            android:value="Win95 status bar with pixel icons and the VT323 clock, in Cozy Camp or Retro Girly colours"/>
        <meta-data android:name="xposedminversion" android:value="82"/>
        <meta-data android:name="xposedscope" android:resource="@array/xposed_scope"/>
    </application>
</manifest>
''')
    with open(wd + "/res/values/arrays.xml", "w") as f:
        f.write('<?xml version="1.0" encoding="utf-8"?>\n<resources><string-array name="xposed_scope">'
                '<item>com.android.systemui</item></string-array></resources>\n')
    run([AAPT2, "compile", "--dir", wd + "/res", "-o", wd + "/res.zip"])
    run([AAPT2, "link", "-I", ANDROID_JAR, "--manifest", wd + "/AndroidManifest.xml", "-o", wd + "/unsigned.apk",
         "--min-sdk-version", "34", "--target-sdk-version", "34", wd + "/res.zip"])
    with zipfile.ZipFile(wd + "/unsigned.apk", "a", zipfile.ZIP_DEFLATED) as zf:
        zf.write(wd + "/dex/classes.dex", "classes.dex")
        zf.writestr("assets/xposed_init", "com.kawaii95.systembar.Hook\n")
    # stored, not deflated: Typeface.createFromAsset reads it straight from the APK
    with zipfile.ZipFile(wd + "/unsigned.apk", "a", zipfile.ZIP_STORED) as zf:
        for font in FONTS:
            zf.write(font, "assets/" + os.path.basename(font))
        # The SIL OFL travels with the fonts it covers.
        for lic in sorted(glob.glob(os.path.join(REPO, "licenses", "fonts", "*.txt"))):
            zf.write(lic, "assets/licenses/" + os.path.basename(lic))
    run([ZIPALIGN, "-f", "-p", "4", wd + "/unsigned.apk", wd + "/aligned.apk"])
    apk = os.path.join(OUT, "Kawaii95Bar.apk")
    run([APKSIGNER, "sign", "--ks", KEY, "--ks-pass", "pass:kawaii95", "--out", apk, wd + "/aligned.apk"])
    return apk


def make_module(apk):
    z = os.path.join(OUT, "kawaii95-systembar-magisk.zip")
    if os.path.exists(z):
        os.remove(z)
    mod = os.path.join(HERE, "module")
    with zipfile.ZipFile(z, "w", zipfile.ZIP_DEFLATED) as zf:
        for root, _, files in os.walk(mod):
            for f in files:
                if f != ".DS_Store":
                    p = os.path.join(root, f)
                    zf.write(p, os.path.relpath(p, mod))
        # inert unless LSPosed is installed and the module is enabled for SystemUI
        zf.write(apk, "system/product/app/Kawaii95Bar/Kawaii95Bar.apk")
        for lic in sorted(glob.glob(os.path.join(REPO, "licenses", "fonts", "*.txt"))):
            zf.write(lic, "licenses/" + os.path.basename(lic))
    return z


def main():
    if not os.path.exists(KEY):
        run(["keytool", "-genkeypair", "-keystore", KEY, "-storepass", "kawaii95", "-keypass", "kawaii95",
             "-alias", "k95", "-keyalg", "RSA", "-keysize", "2048", "-validity", "10000",
             "-dname", "CN=Kawaii95 System Bar"])
    os.makedirs(OUT, exist_ok=True)
    apk = build_apk()
    print("built", apk)
    print("module", make_module(apk))


if __name__ == "__main__":
    main()
