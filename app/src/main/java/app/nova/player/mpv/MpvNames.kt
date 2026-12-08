package app.nova.player.mpv

// Every mpv option, property and command name NOVA uses lives here, so that
// tools/verify_mpv_names.py can check each one against the mpv manual of the pinned version.
// Do not write mpv names as string literals anywhere else.

object MpvOpt {
    const val VO = "vo"
    const val GPU_CONTEXT = "gpu-context"
    const val OPENGL_ES = "opengl-es"
    const val HWDEC = "hwdec"
    const val HWDEC_CODECS = "hwdec-codecs"
    const val AO = "ao"
    const val AUDIO_SET_MEDIA_ROLE = "audio-set-media-role"
    const val IDLE = "idle"
    const val KEEP_OPEN = "keep-open"
    const val FORCE_WINDOW = "force-window"
}

object MpvProp {
    // playback state
    const val TIME_POS = "time-pos"
    const val DURATION = "duration"
    const val PAUSE = "pause"
    const val PAUSED_FOR_CACHE = "paused-for-cache"
    const val EOF_REACHED = "eof-reached"
    const val MEDIA_TITLE = "media-title"

    // surface handling
    const val VO_CONFIGURED = "vo-configured"
    const val ANDROID_SURFACE_SIZE = "android-surface-size"

    // diagnostics
    const val MPV_VERSION = "mpv-version"
    const val FFMPEG_VERSION = "ffmpeg-version"
    const val FILE_FORMAT = "file-format"
    const val HWDEC_CURRENT = "hwdec-current"
    const val CURRENT_VO = "current-vo"
    const val CURRENT_AO = "current-ao"
    const val VIDEO_CODEC = "current-tracks/video/codec"
    const val AUDIO_CODEC = "current-tracks/audio/codec"
    const val DWIDTH = "dwidth"
    const val DHEIGHT = "dheight"
    const val CONTAINER_FPS = "container-fps"
    const val ESTIMATED_VF_FPS = "estimated-vf-fps"
    const val FRAME_DROP_COUNT = "frame-drop-count"
    const val DECODER_FRAME_DROP_COUNT = "decoder-frame-drop-count"
}

object MpvCmd {
    const val LOADFILE = "loadfile"
    const val SEEK = "seek"
}
