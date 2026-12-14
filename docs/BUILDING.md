# Building Kawaii 95

You need JDK 21 and the Android SDK (API 34).

```bash
source scripts/env.sh        # sets JAVA_HOME / ANDROID_HOME (edit the paths for your machine)
./gradlew :app:assembleFullRelease
adb install -r app/build/outputs/apk/full/release/app-full-release.apk
```

Then press the Home key and pick **Kawaii 95** as the default home app (or later, `Start › Home app…`).

The release build is signed with the debug key, so it installs over a debug build.
Measure performance on the release build with `scripts/measure.sh`.

## The art isn't in this repo

The icons, wallpapers, pets, stickers and weather icons come from purchased packs that can't be
redistributed, so `assets/` is gitignored. Both builds need it: put your own copy at the repo root.
The `scripts/Import*.java` and `scripts/import-theme-pictures.sh` scripts rebuild it from the
original pack folders. [ASSET-LICENSES.md](../ASSET-LICENSES.md) lists every pack, its license and
its folder. With no app icon, the build uses a plain pixel-heart icon.

`art-public/` *is* in the repo: the public build's Cozy Camp tiles and wallpapers, made from CC0 art
by `scripts/MakePublicArt.java`. The fonts are included too (SIL OFL, see `licenses/fonts`).

## Two builds: full and public

| Build | Command | What's in it |
|---|---|---|
| **full** | `./gradlew :app:assembleFullRelease` | Everything in `assets/`. For your own phone only: never share this APK |
| **public** | `./gradlew :app:assemblePublicRelease` | Only art whose license allows shipping it. This is the one to release |

In the public build, Cozy Camp uses tiles made from the CC0 *Lucid Icons* and gingham wallpapers
instead of the Cozy Bakery pack, and has no stickers. Everything else is the same. Retro Girly's
full icon set is packed encrypted, so it works in the app but can't simply be unzipped from the APK.
The key is made on the first build in `art-key.properties` (gitignored, never commit it).
`publicArt` in `app/build.gradle.kts` lists what is left out or encrypted, and why.

## Signing the public build

Android only installs an update signed with the same key as the installed version, so the public
build needs its own release key, kept safe forever. The full build stays on the debug key.

1. Make the key once, outside the repo. Pick a strong password and save it in your password
   manager. The `-dname` text shows in every APK, so it uses the app's name, not yours.
   ```bash
   mkdir -p ~/keys && keytool -genkeypair -v -keystore ~/keys/kawaii95-release.jks -storetype PKCS12 -alias kawaii95 -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Kawaii 95"
   ```
2. Create `keystore.properties` at the repo root (gitignored, never commit it):
   ```properties
   storeFile=~/keys/kawaii95-release.jks
   keyAlias=kawaii95
   storePassword=<your password>
   ```
3. Back up the `.jks` file and the password off this computer. If either is lost, people can't
   update the app without uninstalling it first.

Without `keystore.properties`, the public build falls back to the debug key.

Because the two builds use different keys, the public APK won't install over the full one.
Uninstall the full build first (this clears the launcher's settings and speed dial).

## GitHub check

`.github/workflows/check.yml` runs on every push to `main` and on every pull request. It builds
both flavors and runs `lintFullDebug`, which fails on lint errors such as **NewApi**. GitHub never
gets the art, so the check runs with an empty `assets/` folder and its APKs are thrown away.
Release APKs are still built and signed on your own computer, as described above. If the check fails, the
lint report is attached to the run as `lint-report`.

## Project layout

```
app/src/main/java/app/kawaii95/launcher/
  LauncherState.kt   pages, focus and keys
  home/  widgets/  photos/  programs/  settings/  status/  credits/
  components/        Win95 windows, bevels, pixel images
  theme/             the two themes (colors, fonts, art)
design/              tokens.json, icon-map.json, HTML mockups in reference/
scripts/             asset importers, env.sh, measure.sh
subdisplay/          outer-screen Magisk module and LSPosed hook
SPEC.md              full feature spec and the measured keymap
```
