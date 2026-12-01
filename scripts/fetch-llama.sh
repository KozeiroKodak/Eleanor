#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
sha=a7a98e0fffed794396b3fbad4dcdbbc184963645
mkdir -p vendor
if [[ ! -d vendor/llama.cpp/.git ]]; then
  git init vendor/llama.cpp
  git -C vendor/llama.cpp remote add origin https://github.com/ggml-org/llama.cpp.git
fi
git -C vendor/llama.cpp fetch --depth=1 origin "$sha"
git -C vendor/llama.cpp checkout --detach "$sha"
[[ "$(git -C vendor/llama.cpp rev-parse HEAD)" == "$sha" ]]
