#!/usr/bin/env bash
set -euo pipefail

NDK_HOME="${ANDROID_NDK_HOME:-${ANDROID_NDK_LATEST_HOME:-${ANDROID_NDK_ROOT:-}}}"
if [ -z "$NDK_HOME" ] || [ ! -d "$NDK_HOME" ]; then
  if [ -n "${ANDROID_HOME:-}" ] && [ -d "${ANDROID_HOME}/ndk" ]; then
    NDK_HOME="$(ls -d "${ANDROID_HOME}"/ndk/* | sort -V | tail -n 1)"
  elif [ -d "/home/rd/Android/Sdk/ndk/28.2.13676358" ]; then
    NDK_HOME="/home/rd/Android/Sdk/ndk/28.2.13676358"
  fi
fi
if [ -z "$NDK_HOME" ] || [ ! -d "$NDK_HOME" ]; then
  echo "Android NDK not found!" >&2
  exit 1
fi
echo "Using NDK: $NDK_HOME"
TOOLCHAIN="$NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
CRATE_DIR="$(cd "$(dirname "$0")/pawcompress_core" && pwd)"
JNI_LIBS_DIR="$(cd "$(dirname "$0")/.." && pwd)/app/src/main/jniLibs"

mkdir -p "$JNI_LIBS_DIR/arm64-v8a"

cd "$CRATE_DIR"
CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$TOOLCHAIN/aarch64-linux-android24-clang" \
CC_aarch64_linux_android="$TOOLCHAIN/aarch64-linux-android24-clang" \
AR_aarch64_linux_android="$TOOLCHAIN/llvm-ar" \
RUSTFLAGS="-C link-arg=-Wl,-z,max-page-size=16384" \
cargo build --release --target aarch64-linux-android

cp target/aarch64-linux-android/release/libpawcompress_core.so "$JNI_LIBS_DIR/arm64-v8a/libpawcompress_core.so"
ls -lh "$JNI_LIBS_DIR/arm64-v8a/libpawcompress_core.so"
