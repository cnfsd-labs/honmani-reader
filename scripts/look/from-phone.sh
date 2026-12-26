#!/usr/bin/env bash
# Copies the test app's data (words, books, covers, settings) from the phone, for look.sh.
# The copy holds a reader's data: it stays outside the repository.
set -euo pipefail
package=app.honmani.reader.debug
dir="${HONMANI_LOOK_DIR:-$HOME/.cache/honmani-look}"
tmp=$(mktemp -d "$dir.XXXX"); trap 'rm -rf "$tmp"' EXIT
adb exec-out run-as $package tar cf - --exclude='files/auto-backup*' --exclude='files/audiobook' \
  --exclude='files/books/*' databases files shared_prefs | tar xf - -C "$tmp"
mkdir -p "$dir/fonts" "$tmp/data"
mv "$tmp"/files/* "$tmp"/databases/* "$tmp/data"
python3 -I "$(dirname "$0")/prefs.py" "$tmp/shared_prefs/settings.xml" "$tmp/data/settings.json"
python3 -I "$(dirname "$0")/prefs.py" "$tmp/shared_prefs/device.xml" "$tmp/data/device.json"
rm -rf "$dir/data"; mv "$tmp/data" "$dir/data"
for font in Roboto-Regular.ttf NotoSansCJK-Regular.ttc NotoSerifCJK-Regular.ttc; do
  [ -f "$dir/fonts/$font" ] || adb pull -q "/system/fonts/$font" "$dir/fonts/"
done
