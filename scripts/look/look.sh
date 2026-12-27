#!/usr/bin/env bash
# Pictures of the app's screens without a phone: look.sh <output folder> [--light] [--wide] [--large] [--build] <steps file>...
# See README.md here.
set -euo pipefail
root=$(cd "$(dirname "$0")/../.." && pwd)
dir="${HONMANI_LOOK_DIR:-$HOME/.cache/honmani-look}"
out=$1; shift
args=()
for a in "$@"; do
  if [ "$a" = --build ]; then
    (cd "$root" && ./gradlew :desktop:lookClasspath --no-daemon --max-workers=1 -q)
  else args+=("$a"); fi
done
# Each run starts from the same data. Hard links: only what changes takes room, the database is copied.
run=$(mktemp -d "$dir/run.XXXX"); trap 'rm -rf "$run"' EXIT
cp -r --reflink=auto "$dir/data" "$run/data"
python3 -I "$root/scripts/look/change.py" "$run/data"
cat > "$run/fonts.conf" <<X
<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd">
<fontconfig><dir>$dir/fonts</dir><cachedir>$dir/fontcache</cachedir>
<alias><family>sans-serif</family><prefer><family>Roboto</family><family>Noto Sans CJK JP</family></prefer></alias>
<alias><family>serif</family><prefer><family>Noto Serif CJK JP</family></prefer></alias></fontconfig>
X
FONTCONFIG_FILE="$run/fonts.conf" java -Djava.awt.headless=true -Xmx1500m \
  -cp "$(cat "$root/desktop/build/look-classpath.txt")" app.honmani.reader.desktop.look.LookKt "$run/data" "$out" "${args[@]}"
