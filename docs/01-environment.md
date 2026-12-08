# 01 - Environment check

Checked on the authoring machine (a cloud Linux sandbox), not on the target phone.

| Item | Found | Consequence |
|---|---|---|
| OS / CPU | Linux x86_64, 2 cores, 7 GB RAM | cannot run ARM64 binaries |
| JDK | OpenJDK 21 | enough to run Gradle 8.14.3 locally |
| Gradle | 8.14.3 (bundled with the sandbox) | the project wants Gradle 9.4.1 (wrapper), which could not be downloaded |
| Android SDK / NDK | **not installed** (`ANDROID_HOME` empty) | no APK can be built here |
| Network | only an allow-list: `dl.google.com`, `services.gradle.org` and Maven Central all refused the connection | SDK, NDK, AGP and Gradle cannot be fetched here |
| Python 3.13, clang, lld, cmake, ninja | present | used for the host checks below |
| Device (`adb`) | none | **no playback test is possible here** |

## Versions the project is pinned to

| Component | Version | Source of the pin |
|---|---|---|
| Gradle | 9.4.1 | copied from upstream mpv-android's wrapper |
| Android Gradle Plugin | 9.2.1 | upstream mpv-android `build.gradle` |
| Kotlin | 2.2.21 | upstream mpv-android |
| compileSdk / targetSdk / minSdk | 36 / 36 / 23 | upstream; minSdk 23 matches the native `APP_PLATFORM android-23` |
| NDK | r30 (30.0.16248370) | upstream `depinfo.sh` |
| mpv | v0.42.0, commit-verified | chosen: newest tag whose build files and headers I could read |
| FFmpeg | n9.0.3, commit-verified | chosen to match mpv 0.42.0 (reasoned from release dates, **not built**) |
| libplacebo / libass / dav1d | v7.387.0 / 0.17.5 / 1.5.5, commit-verified | upstream recipe versions, pinned to commits |
| coroutines | 1.10.2 (app), 1.6.4 (host tests only) | 1.6.4 is what the sandbox's Gradle ships |

AGP, KGP, coroutines 1.10.2 and the Gradle Kotlin-DSL syntax for AGP 9 were **not resolved or run** anywhere.
The first CI run is their first test.

## What was actually verified on the authoring machine

* C++ JNI sources compile (syntax-only, `-Werror`-clean for the UTF-8 test) against the **real** mpv 0.42.0 `client.h` and FFmpeg n9.0.3 `libavcodec/jni.h` (`tools/run_host_checks.sh`).
* The UTF-8 converter passes its host unit test.
* 30 JUnit tests for the engine and time formatting pass on a plain JVM against a fake libmpv (`tools/run_kotlin_unit_tests.sh`). Breaking the engine on purpose makes 3 of them fail, so they do test something.
* Kotlin compiles against Android 34 **stub** jars (type-check only), including the Activity and views.
* Every numeric constant copied from `client.h` equals the header (`tools/verify_mpv_constants.py`, with a failing test case).
* Every mpv option / property / command / driver name in `MpvNames.kt` exists in the mpv 0.42.0 manual or sources (`tools/verify_mpv_names.py`, also with a failing test case). The check found that the manual does not list the Android audio drivers; their names come from the C sources instead.
* The native-layout verifier works on real AArch64 shared libraries (good set passes; a missing lib, an unmet dependency and an x86-64 lib each fail).
* The GitHub Actions workflow passes `actionlint`; the shell scripts pass `shellcheck`.

## What was NOT verified

Everything that needs the Android SDK/NDK or a phone: the native build itself, Gradle/AGP resolution, the APK, installation, rendering, hardware decoding, audio, seeking, the Surface lifecycle, and `content://` access.
