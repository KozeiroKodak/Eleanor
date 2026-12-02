#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
out="$1"; work="$2"; sdk="$3"
sha=a8d002cfd879315632a579e73f0148d06959de36
src="$root/vendor/whisper.cpp"
mkdir -p "$src" "$out" "$work"
if [[ ! -d "$src/.git" ]]; then
  git init "$src"
  git -C "$src" remote add origin https://github.com/ggml-org/whisper.cpp.git
fi
if [[ "$(git -C "$src" rev-parse HEAD 2>/dev/null || true)" != "$sha" ]]; then
  git -C "$src" fetch --depth=1 origin "$sha"
  git -C "$src" checkout --detach "$sha"
fi
[[ "$(git -C "$src" rev-parse HEAD)" == "$sha" ]]
cmake="$sdk/cmake/3.22.1/bin/cmake"
launcher=()
if [[ "${ELEANOR_CCACHE:-}" == 1 ]]; then launcher=(-DCMAKE_C_COMPILER_LAUNCHER=ccache -DCMAKE_CXX_COMPILER_LAUNCHER=ccache); fi
for abi in arm64-v8a armeabi-v7a x86_64 x86; do
  b="$work/$abi";mkdir -p "$out/$abi"
  "$cmake" -S "$root/brain/whisper" -B "$b" -G Ninja "${launcher[@]}" \
    -DCMAKE_MAKE_PROGRAM="$sdk/cmake/3.22.1/bin/ninja" \
    -DCMAKE_TOOLCHAIN_FILE="$sdk/ndk/28.2.13676358/build/cmake/android.toolchain.cmake" \
    -DANDROID_ABI="$abi" -DANDROID_PLATFORM=android-29 -DANDROID_STL=c++_static \
    -DCMAKE_BUILD_TYPE=Release -DWHISPER_SOURCE_DIR="$src"
  "$cmake" --build "$b" --target eleanor_whisper -j 2
  cp "$b/libeleanor_whisper.so" "$out/$abi/libeleanor_whisper.so"
  readelf="$(find "$sdk/ndk/28.2.13676358/toolchains/llvm/prebuilt" -name llvm-readelf -print -quit)"
  test -x "$readelf"
  "$readelf" --dyn-syms --wide "$out/$abi/libeleanor_whisper.so" > "$b/symbols.txt"
  grep -q Java_io_github_kozeirokodak_eleanor_WhisperEngine_decode "$b/symbols.txt"
  if grep -E "GLOBAL +DEFAULT +[0-9]+ +ggml_" "$b/symbols.txt"; then echo "Exported GGML symbol"; exit 1; fi
done
