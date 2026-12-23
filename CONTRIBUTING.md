# Contributing

This is a personal build of [Wupp](README.md), so the fastest way to get a change in is a small,
focused pull request against `main`.

## Build and test

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
cd rustbridge && cargo check --lib   # only when the bridge changes
```

You need JDK 17, the Android SDK with platform 37 and build-tools 36, and a Rust toolchain.

## Rules that keep the app installable

- The signing key, the `applicationId` (`com.mohammed.wuppbuild`) and the version scheme must not
  change. A build that changes any of them stops installing over the last one.
- Do not change a Room `@Entity` without bumping the database version and adding a migration, plus
  a test in `app/src/test/java/com/wa/beastclient/data/db` that starts one version back and opens
  the database with the migration. Every older migration test has to carry the new step too.
- Keep keystores, `local.properties`, compiled `.so` files and any `.apk` out of Git.
- Never pull in upstream work after commit `731dc64`: from there on it is PolyForm Strict, not MIT.
  See `FORK.md`.

## Pull requests

1. Branch from `main`.
2. Keep one change per pull request, and say in the description what a person sees that changed.
3. The build has to pass. Every push runs the build, the unit tests and, on `main`, an emulator
   smoke test.
