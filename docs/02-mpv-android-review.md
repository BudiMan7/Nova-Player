# 02 - Review of mpv-android's libmpv integration

Reviewed from a fresh clone of upstream mpv-android (MIT). What NOVA keeps, changes and why.

## How upstream integrates libmpv

* **Build**: `buildscripts/` downloads sources and cross-compiles mbedtls, dav1d, libxml2, FFmpeg, freetype, fontconfig, fribidi, harfbuzz, libunibreak, libass, lua, libplacebo, curl and finally libmpv with meson, per ABI, into `prefix/<arch>`.
* **JNI bridge**: `app/src/main/jni` is built with `ndk-build` into `libplayer.so`, linking prebuilt `libmpv.so` and FFmpeg. `libc++_shared.so` is the C++ runtime.
* **Rendering**: no frame copies. The Android `Surface` is passed to mpv as a JNI global reference through the `wid` option; mpv draws with `vo=gpu`, `gpu-context=android`, `opengl-es=yes`.
* **Decoding**: `hwdec=mediacodec,mediacodec-copy` (MediaCodec), software fallback via FFmpeg.
* **Events**: one native thread runs `mpv_wait_event` and calls static Kotlin callbacks (`eventProperty`, `event`, `logMessage`).
* **Files**: `content://` URIs are resolved to a real path when possible, otherwise passed to mpv and opened through FFmpeg's `content` protocol (needs `--enable-jni`).

## What NOVA changes

| Upstream | NOVA | Reason |
|---|---|---|
| Kotlin `object MPVLib` plus view code calling it everywhere | `PlaybackEngine` interface, `MpvBackend` seam, `MpvLib` used by one class only | UI and tests never touch JNI |
| Native `die()` aborts the process on many errors | JNI functions return error codes; `die()` only for unrecoverable cases | an error must be reported, not crash the app |
| Calls from any thread | all native calls on one thread (`MpvExecutor`) | the global mpv handle and the detach order are sequence-sensitive |
| Surface detach: set `vo=null` then detach at once (upstream's own comment says "FIXME: race condition") | after `vo=null`, poll `vo-configured` (up to 750 ms), log if it never turns false | narrows the race; **not proven to remove it** (risk R1) |
| `idle=once` | `idle=yes` and `keep-open=yes` | the player stays alive after a file ends |
| numeric constants typed by hand | constants verified against `client.h` by a script | no invented values |
| mpv option names as scattered strings | all names in `MpvNames.kt`, verified against the manual | no invented names |
| 3 ABIs, thumbnail generator, Java/XML UI | arm64-v8a only, no thumbnails yet | scope of the PoC |
| CI downloads a prebuilt tarball of dependencies | everything built from commit-pinned sources | reproducible; slower first build |

## What was not copied

Upstream's UI, preferences, MediaSession code and resources are not used. The build scripts and the JNI files are derived from upstream under the MIT licence (see `NOTICE.md`).
