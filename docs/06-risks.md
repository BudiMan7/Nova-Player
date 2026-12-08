# 06 - Technical risks

Status: **open** = nothing verified yet, **mitigated** = reduced but unproven, **decided** = needs the user.

| # | Risk | Status | Mitigation / next step |
|---|---|---|---|
| R1 | Surface detach race: libmpv's video output may still use the Surface when it is released (upstream calls this a FIXME) | mitigated | poll `vo-configured` before detaching, log a warning if it times out; test rotating, backgrounding, locking the screen repeatedly on the device |
| R2 | The native build has never run; mpv 0.42.0 + FFmpeg n9.0.3 + libplacebo 7.387.0 is not upstream's current combination | open | first CI run; expect a build fix; fall back to the versions upstream CI uses (FFmpeg n9.1) |
| R3 | `gpu` + `opengl-es` on the phone's GPU (Infinix Note 30 is believed to use a MediaTek/Mali GPU - not verified) may fail or show artifacts | open | the diagnostics panel shows `current-vo`, `hwdec-current` and the mpv log; `gpu-next` stays an experiment |
| R4 | Hardware decoding may silently fall back to software (`hwdec-current` = `no`) | open | diagnostics shows the value; an HEVC/10-bit test file is part of the test plan |
| R5 | `content://` access: FFmpeg's `content` protocol needs `--enable-jni` and the Java context from `av_jni_set_android_app_ctx` | open | the source route used is printed in diagnostics; a real path is preferred when readable |
| R6 | AGP 9.2.1 / Kotlin 2.2.21 / Gradle 9.4.1 Kotlin-DSL syntax and the built-in-Kotlin setup were copied from upstream but never resolved | open | first CI run; error text is in the workflow log |
| R7 | GPL licensing of the bundled libraries (FFmpeg `--enable-gpl --enable-version3`, mpv `gpl=true`) | decided by user | fine for personal testing; resolve before sharing the APK (see NOTICE.md) |
| R8 | Dependency tarballs (lua, harfbuzz, freetype, ...) are downloaded without checksums | open | add SHA-256 pins in phase 6 |
| R9 | The ELF parser and the layout check cannot prove that libraries *load*; only the phone can (missing symbols, version mismatch) | open | on a load failure the screen shows `UnsatisfiedLinkError` text |
| R10 | ARM64 only: devices with 32-bit userland will not install the app | accepted | the Note 30 is ARM64; ARM32 is a phase-6 decision |
| R11 | CI minutes: the first native build is long; private repositories on a free plan have a monthly minute limit | open | use a public repository, or expect to spend 40-80 min of the quota once, then little |
| R12 | `keep-open=yes` means END_FILE is not sent at end of file; the UI relies on `eof-reached` | open | covered by unit tests with a fake; confirm on the device |
| R13 | Audio output list `audiotrack,opensles` is copied from upstream; whether OpenSL ES is compiled into this build is decided by meson auto-detection | open | `audio output` in diagnostics shows what mpv chose |
| R14 | The SDK/NDK step installs packages into the runner's preinstalled Android SDK (same approach as upstream's CI); if the runner image changes its permissions or layout, the `sdk` step fails | open | the log shows it at once; fix is `sudo` or a separate SDK root |
