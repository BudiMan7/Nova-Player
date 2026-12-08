# 03 - libmpv build strategy

**Decision: build libmpv and FFmpeg from pinned sources in GitHub Actions, with upstream's proven recipe.**

Why not the alternatives:

| Option | Verdict |
|---|---|
| Prebuilt libmpv from Maven/other projects | rejected: I cannot inspect how it was built (licence, codecs, `--enable-jni`); the brief demands checking licences |
| Download upstream's release APK and take its `.so` files | rejected for the same reason, and its JNI class name would not match `app.nova.player.mpv.MpvLib` |
| Build on the phone (Termux) | rejected: no NDK for ARM hosts, very slow |
| Build in GitHub Actions from source | **chosen**: needs only a GitHub account and the phone browser |

## Pipeline (`native/build-native.sh`, run by `.github/workflows/build.yml`)

1. `sdk`: use the runner's Android SDK, install the pinned NDK r30.
2. `deps`: clone dependencies at **tags and verify the commit hash**; build them into `native/prefix/arm64`.
3. `mpv`: build libmpv 0.42.0 against that prefix.
4. `jni`: `ndk-build` compiles `libplayer.so`; every `.so` is staged into `app/src/main/jniLibs/arm64-v8a`; `tools/verify_native_layout.py` checks they are AArch64 and that every dependency is present.
5. Gradle builds the debug APK; the workflow checks the APK really contains the libraries and writes a report (including a 16 KB page-size check).

The prefix is cached. A cache hit skips steps 2-3. Cheap checks (names, constants, unit tests) run first so a mistake fails in about a minute, not after an hour.

## Known weaknesses of this strategy

* The native build has **never been run**. The recipe is upstream's, but the pinned versions (mpv 0.42.0 + FFmpeg n9.0.3 + libplacebo 7.387.0) are a combination upstream does not use today (it uses FFmpeg n9.1 in CI). Expect to fix at least one build error on the first run.
* Tarball-based dependencies (lua, libunibreak, harfbuzz, fribidi, freetype, mbedtls, libxml2, fontconfig, curl) are fetched by version without a checksum.
* Whether `ndk-build` installs all prebuilt libraries is handled by a staging copy plus the verifier, not by trust.

## Licence consequence (decision needed before any distribution)

FFmpeg is configured with `--enable-gpl --enable-version3` and mpv is built without `-Dgpl=false`, so the resulting libraries are **GPL**, and an APK containing them is a GPL-covered work. Fine for personal testing. Before sharing the app you must either publish NOVA under a GPL-compatible licence or change the recipe to an LGPL build, which drops some filters and codecs. See `NOTICE.md`.
