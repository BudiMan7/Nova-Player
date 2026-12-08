# 07 - PoC test plan (what to try on the phone)

Do these in order and report the result of each as "ok / problem + what you saw". Do not skip a step
because the previous one worked - each tests something different.

1. **Install and start.** The screen shows `IDLE` at the top. If it shows `ERROR` or `PROBLEM`, tap **Info**, **Copy report**, and send it to me; that text says why.
2. **Open a normal video** (H.264 MP4, any local file). Expect: picture, sound, time moving.
3. **Tap Info.** Look at `hwdec in use`. `mediacodec` or `mediacodec-copy` = hardware decoding. `no` = software.
4. **Pause / Play, then drag the seek bar** to the middle and near the end. Expect picture to follow without a crash.
5. **Let a short video reach the end.** Expect phase `ENDED` and the last frame staying on screen.
6. **Press Home, wait 5 seconds, come back.** Expect the picture to return (the Surface is destroyed and re-created). Repeat 5 times quickly.
7. **Lock the screen, unlock.** Same expectation.
8. **Rotate the phone** (if rotation is allowed). Expect no crash.
9. **Open an HEVC (H.265) video, then a 10-bit one** if you have them, and a file with an MKV container. Note `hwdec in use` for each.
10. **Open a file from another app** (file manager "Open with" -> NOVA PoC). Note `source :` in Info (real path vs content URI).

The report (Info -> Copy report) contains the device, Android version, mpv and FFmpeg versions, codecs, decoder in use,
dropped frames and the last 40 mpv log lines. **Please send it after step 3 and again if anything fails.**

Success for Phase 0 = steps 1-5 ok with picture and sound. Steps 6-10 decide what Phase 1 must fix first.
