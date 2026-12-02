#!/usr/bin/env bash
set -euo pipefail
out="$1"
sha=64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff
mkdir -p "$(dirname "$out")"
if [[ -f "$out" ]] && echo "$sha  $out" | sha256sum -c -; then exit 0; fi
tmp="$out.part"
trap 'rm -f "$tmp"' EXIT
curl -fsSL --retry 3 --connect-timeout 20 --max-time 180 'https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task' -o "$tmp"
echo "$sha  $tmp" | sha256sum -c -
mv "$tmp" "$out"
