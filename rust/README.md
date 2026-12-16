# Rust + UniFFI: layout of the "Mon cercle" view

`entourage-circle/` is a small Rust crate exposed to Kotlin with [UniFFI](https://mozilla.github.io/uniffi-rs/).
It places the people returned by `GET /api/v1/users/me/circle` in three clouds
(close / events / neighborhood group) on a canvas of a given size, deterministically for a given seed.
Kotlin only draws the result (`app/.../circle/CircleScreen.kt`).

- Source of truth: `entourage-circle/src/lib.rs` (types and `compute_layout`), with unit tests.
- Kotlin bindings are **generated**, then committed: `app/src/main/java/uniffi/entourage_circle/entourage_circle.kt`.
  Regenerate them after any change to the Rust API: `./build.sh bindings`.
- The native library (`libentourage_circle.so`) is committed for the three ABIs (about 1 MB). If missing, the screen shows its
  error state instead of crashing (the app catches the `UnsatisfiedLinkError`).

## Build the native library

One-time setup: Android NDK (Android Studio > SDK Manager > SDK Tools > NDK), then

```bash
cargo install cargo-ndk
export ANDROID_NDK_HOME="$HOME/Library/Android/sdk/ndk/<version>"
./build.sh android
```

This writes `app/src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/libentourage_circle.so` (committed on this experimental branch so that CI/Bitrise builds work; rebuild them after any change to the Rust code).
`./build.sh test` runs the Rust tests on your machine.
