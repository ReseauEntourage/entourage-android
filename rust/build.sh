#!/usr/bin/env bash
# Builds the Rust "circle" module for the Android app.
#
#   ./build.sh bindings   regenerate the Kotlin bindings (needs only cargo)
#   ./build.sh android    cross-compile libentourage_circle.so into app/src/main/jniLibs
#                         (needs the Android NDK, cargo-ndk and the Android rust targets)
#   ./build.sh test       run the Rust tests
set -euo pipefail
cd "$(dirname "$0")/entourage-circle"
APP_MAIN="../../app/src/main"

case "${1:-}" in
  bindings)
    cargo build --features bindgen
    LIB="target/debug/libentourage_circle.$([ "$(uname)" = Darwin ] && echo dylib || echo so)"
    cargo run --features bindgen --bin uniffi-bindgen -- generate \
      --library "$LIB" --language kotlin --no-format --out-dir "$APP_MAIN/java"
    ;;
  android)
    command -v cargo-ndk >/dev/null || { echo "cargo-ndk missing: cargo install cargo-ndk"; exit 1; }
    : "${ANDROID_NDK_HOME:?set ANDROID_NDK_HOME to your NDK (e.g. \$ANDROID_HOME/ndk/<version>)}"
    rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
    cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o "$APP_MAIN/jniLibs" build --release
    ;;
  test)
    cargo test
    ;;
  *)
    sed -n '2,8p' "$0"; exit 1
    ;;
esac
