#!/usr/bin/env bash
set -euo pipefail

NDK_HOME="${ANDROID_NDK_HOME:-/home/rd/Android/Sdk/ndk/28.2.13676358}"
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
