# This fork

Base: `hanzalaramz/Wupp` at `731dc6467c0fd0fc217ea1b05afdf4acc2855e1d`
(2026-12-07), the last upstream commit published under the MIT License.
Read `NOTICE` for the attribution and the licence boundary.

## Licence check (done, 2026-12-21)

- `LICENSE` at that commit is the MIT text: "MIT License / Copyright (c) 2026
  Wupp Contributors". Verified by reading the file at the commit.
- The next commits switch to PolyForm Strict 1.0.0, which forbids derivative
  works. The working tree is the pinned commit only; later history is not
  present and must never be merged.
- Upstream ships no NOTICE file at that commit, so attribution rests on the MIT
  notice in `LICENSE`. `NOTICE` in this repo adds the credit and the fork
  statement.
- Engine: `rustbridge/` pins `hanzalaramz/whatsapp-rust` at
  `d1e0791fa3722f9d1664cefc4b0d51beef104aa0`. Its `LICENSE` at that revision is
  also the MIT text ("Copyright (c) 2025 Joao Lucas de Oliveira Lopes"), so the
  pin is permissive and stays.

## What is ours

- `applicationId` is `com.mohammed.wuppbuild`; upstream is `com.wupp.app`. The
  Kotlin namespace (`com.wa.beastclient`) is unchanged, so no source file had to
  be renamed.
- One CI workflow, `.github/workflows/build-apk.yml`, which builds the engine
  library for arm64-v8a and then the debug APK. The upstream workflows that
  published releases, auto-merged and ran screenshot tests were removed: this
  is a personal build, not a distribution.
- `NOTICE`, this file, and the provenance section in `README.md`.

## Toolchain

JDK 21, Gradle 9.6.1 (wrapper pinned), AGP 9.5.3, Kotlin 2.3.21, KSP 2.3.14,
compileSdk 37.2 (`release(37) { minorApiLevel = 2 }`), targetSdk 36, minSdk 26,
NDK 27.0.12077973, Rust stable with the `aarch64-linux-android` target.

## Building

CI is the intended path: push, then take the `wupp-debug-apk` artifact from the
run. Locally, with the SDK and NDK installed:

```bash
export ANDROID_NDK_HOME=<sdk>/ndk/27.0.12077973
export WUPP_RUST_ABIS=arm64-v8a
bash rustbridge/build-android.sh
./gradlew assembleDebug -PWUPP_GITHUB_REPO=<owner>/<repo>
```

The native library needs a machine with at least 4 GB of RAM; the engine's
generated protobuf crate (`waproto`) is killed by the OOM killer below that.

## Note on leftover upstream refs

The clone this repository was built from still has the upstream remote and its
other branches as remote-tracking refs. A `git fetch` will therefore bring
post-fork upstream branches (PolyForm Strict) into `refs/remotes/origin/*`.
Nothing here may merge, cherry-pick or copy from them. Only `main` is pushed,
and its ancestry stops at the MIT fork commit.

## Still to do (owner's requests, not started)

1. Theme system: colour tokens, type scale, radii, glass intensity, light and
   dark variants, two built-in themes plus a settings screen, so user themes can
   be added later without touching screen code.
2. iOS-like layout: bubbles with tails, bottom tab bar, large collapsing titles,
   iOS-style switches and sheets.
3. Liquid Glass surfaces: RenderEffect/RenderNode blur on API 31+ with a real
   fallback below it, specular edge highlights, layered depth, fluid motion.
   Our own assets and drawing code only; no Apple or WhatsApp artwork or names.
