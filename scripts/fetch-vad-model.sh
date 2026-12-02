#!/usr/bin/env bash
set -euo pipefail
out="$1"
sha=29940d98d42b91fbd05ce489f3ecf7c72f0a42f027e4875919a28fb4c04ea2cf
mkdir -p "$(dirname "$out")"
if [[ -f "$out" ]] && echo "$sha  $out" | sha256sum -c -; then exit 0; fi
tmp="$out.part"
trap 'rm -f "$tmp"' EXIT
curl -fsSL --retry 3 --connect-timeout 20 --max-time 120 'https://huggingface.co/ggml-org/silero-v5.1.2/resolve/main/ggml-silero-v5.1.2.bin' -o "$tmp"
echo "$sha  $tmp" | sha256sum -c -
mv "$tmp" "$out"
