# NOVA Player - Phase 0 proof of concept

A premium Android video player built on **libmpv**. This delivery is only the proof of concept:
can libmpv play a real local video on your phone, and what exactly is it doing while it does?
The full app (Compose UI, library, settings) starts after you confirm playback works.

**Status honesty:** the C++ bridge, the engine and its tests were checked on the authoring machine.
The native build, the APK and playback on a phone have **not** been run by me. The first GitHub Actions run is the first real test.

## Build it (from your phone)

1. Put the contents of this folder in a GitHub repository, the same way you did for your previous projects.
   Make sure `.github/workflows/build.yml` and the `gradle/wrapper/gradle-wrapper.jar` file arrive too (hidden folders are easy to miss).
   A **public** repository is best: the first native build takes 40-80 minutes of runner time.
2. Open the **Actions** tab, choose **build-poc**, press **Run workflow** (it also starts on each push to `main`).
3. When it finishes (green), open the run and download the artifact **nova-poc-debug-apk** (and **build-report**).
4. Install the APK (allow "install unknown apps" for your browser if asked).
5. If the run is red: open the failing step, copy the last ~40 lines of its log and send them to me. Expect that the first run may fail somewhere in the native build; that is normal for an unrun build and the log tells what to fix.

## Test it

Follow `docs/07-poc-test-plan.md`. The most useful thing you can send me: the screen's **Info -> Copy report** text after playing a video.

## What is in the box

| Path | What |
|---|---|
| `app/src/main/jni` | C++ bridge to libmpv (derived from mpv-android, MIT) |
| `app/src/main/java/app/nova/player/playback` | engine-neutral API (no libmpv inside) |
| `app/src/main/java/app/nova/player/mpv` | libmpv engine, thread model, verified names and constants |
| `app/src/main/java/app/nova/player/poc` | the test screen |
| `native/` | scripts that build libmpv and FFmpeg for arm64 |
| `tools/` | verification scripts (names, constants, native layout, host checks) |
| `docs/` | environment, review of mpv-android, build strategy, architecture, roadmap, risks, test plan |

## Licence note

The libraries the CI builds are **GPL**. Fine for testing on your own phone. Read `NOTICE.md` before you share the APK with anyone.
