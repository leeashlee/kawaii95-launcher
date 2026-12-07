#!/bin/sh
# Theme pictures for the photo frames, from the purchased packs (never pushed, see ASSET-LICENSES.md).
# Writes assets/photos-sample/<theme>/<shape>/*.jpg, small enough for the frames (macOS `sips`).
#   cozy:  Cozy Bakery "medium widget" (wide) and "square widget" pictures
#   girly: the Retro Girly wallpapers (wide; the pack has no square art). girly/wide/photo-g*.jpg are
#          the pack's sample photos, copied in by hand once: this script leaves them alone.
set -e
cd "$(dirname "$0")/.."
DOCS="$HOME/Documents"
OUT=assets/photos-sample
BAKERY="$DOCS/Sweet Pixel Collection_ Cozy Bakery 300+ App Icon Pack/Cozy Bakery Widgets"
GIRLY_WALLS="$DOCS/Retro-Girly-Wallpapers-v1/Wallpapers"

rm -rf "$OUT/cozy"
mkdir -p "$OUT/cozy/wide" "$OUT/cozy/square" "$OUT/girly/wide"

jpg() { # src dest longSide
  sips -s format jpeg -s formatOptions 88 -Z "$3" "$1" --out "$2" >/dev/null
}

i=0
for f in "$BAKERY"/medium\ widget*.png; do i=$((i + 1)); jpg "$f" "$OUT/cozy/wide/bakery-$(printf %02d $i).jpg" 640; done
i=0
for f in "$BAKERY"/square\ widget*.png; do i=$((i + 1)); jpg "$f" "$OUT/cozy/square/bakery-$(printf %02d $i).jpg" 600; done

for f in "$GIRLY_WALLS"/*.png; do
  name=$(basename "$f" .png | sed -e 's/-1920x1080-upscaled//' -e 's/-wallpaper-desktop//')
  jpg "$f" "$OUT/girly/wide/$name.jpg" 640
done
find "$OUT" -name '*.jpg' | sort
du -sh "$OUT"
