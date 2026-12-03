#!/usr/bin/env bash
set -euo pipefail
bin="$1"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
mapfile -t model < <(python3 -c 'import json; m=next(x for x in json.load(open("brain/models.json"))["models"] if x.get("id")=="QWEN_CODER_Q4_K_M"); print(m["url"]); print(m["sha256"])')
[[ "${#model[@]}" == 2 ]]
[[ "${model[1]}" =~ ^[a-f0-9]{64}$ ]]
dir="${ELEANOR_SMOKE_MODELS:-$tmp}"
mkdir -p "$dir"
file="$dir/qwen-${model[1]}.gguf"
if ! [[ -f "$file" ]] || ! echo "${model[1]}  $file" | sha256sum -c -; then
  curl --fail --location --retry 3 --connect-timeout 20 --max-time 600 "${model[0]}" -o "$tmp/qwen.gguf"
  echo "${model[1]}  $tmp/qwen.gguf" | sha256sum -c -
  mv "$tmp/qwen.gguf" "$file"
fi
"$bin" "$file" qwen

if [[ -f "$dir/gemma-q4.gguf" ]]; then "$bin" "$dir/gemma-q4.gguf" "$file" switch; fi
