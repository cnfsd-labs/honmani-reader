#!/usr/bin/env bash
# Makes the background sounds (shared-ui/src/commonMain/composeResources/files/ambience/*.wav) from
# field recordings that their makers put in the public domain (CC0 1.0), checked on their Freesound pages:
#   rain    "long_easy_rain_08.wav" by joedeshon            https://freesound.org/s/430765/
#   stream  "Running Stream with rocks splashing" by EverydayEldritch   https://freesound.org/s/610726/
#   sea     "Binaural Beach Waves 4.wav" by Benbojangles    https://freesound.org/s/457149/
# They are fetched from the Internet Archive's copies, as Freesound itself wants an account.
# A calm stretch of each, without its rumble and hiss, evened out, all about as loud; then IMA ADPCM,
# which AmbienceRecording unpacks. AmbienceSound makes an endless sound of it.
# Usage: scripts/sounds/ambience.sh [output directory]   (needs ffmpeg and curl)
set -euo pipefail
out=${1:-shared-ui/src/commonMain/composeResources/files/ambience}
cache=${XDG_CACHE_HOME:-$HOME/.cache}/honmani-ambience
mkdir -p "$out" "$cache"

make() { # name, archive item, file, start, seconds, filters, gain in dB after evening out
  local source="$cache/$3"
  [ -s "$source" ] || curl -fsSL --retry 3 -o "$source" "https://archive.org/download/$2/$(printf %s "$3" | sed 's/ /%20/g')"
  ffmpeg -v error -y -ss "$4" -t "$5" -i "$source" -ac 2 \
    -af "$6,volume=$7dB,alimiter=limit=0.89:attack=2:release=60:level=0,aresample=24000:resampler=soxr" \
    -c:a adpcm_ima_wav -fflags +bitexact -flags:a +bitexact -map_metadata -1 "$out/$1.wav"
}

make rain soundica-fs-430765-long-easy-rain-08-wav 430765.mp3 83 60 \
  "highpass=f=90:p=2,equalizer=f=270:t=q:w=1.2:g=-5,equalizer=f=4200:t=q:w=1.4:g=-2,treble=g=-9:f=4500:t=q:w=0.6,acompressor=threshold=-34dB:ratio=2:attack=25:release=250" 12.5 &
make stream soundica-fs-610726-running-stream-with-rocks-splashing-rubbing-grav 610726.mp3 90 60 \
  "highpass=f=130:p=2,equalizer=f=220:t=q:w=0.9:g=2,treble=g=-9:f=4500:t=q:w=0.6,volume=12dB,acompressor=threshold=-28dB:ratio=2.2:attack=15:release=200" 9.5 &
wait
# The loudest waves are held back, over a second or so, as an open sea is not a quiet thing.
make sea soundica-fs-457149-binaural-beach-waves-4-wav 457149.mp3 560 110 \
  "highpass=f=110:p=2,treble=g=-11:f=4000:t=q:w=0.6,acompressor=threshold=-36dB:ratio=4:attack=150:release=900:knee=6" 11
