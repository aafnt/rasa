#!/usr/bin/env bash
# دانلود فونت Vazirmatn (مجوز OFL) داخل assets برنامه
set -euo pipefail
DEST="$(dirname "$0")/../app/src/main/assets/fonts"
VER="v33.003"
BASE="https://github.com/rastikerdar/vazirmatn/raw/${VER}/fonts/ttf"
mkdir -p "$DEST"
for w in Regular Medium Bold; do
  if [ ! -s "$DEST/Vazirmatn-$w.ttf" ]; then
    curl -fL --retry 3 -o "$DEST/Vazirmatn-$w.ttf" "$BASE/Vazirmatn-$w.ttf"
  fi
done
echo "Vazirmatn fonts ready in $DEST"
