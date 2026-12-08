package app.nova.player.mpv

// Numeric values copied from include/mpv/client.h of the pinned libmpv (v0.42.0).
// tools/verify_mpv_constants.py compares every constant below with the header, both here
// and in CI against the header of the freshly built prefix, so a libmpv bump cannot
// silently change their meaning.

/** `mpv_format` */
object MpvFormat {
    const val NONE: Int = 0
    const val STRING: Int = 1
    const val OSD_STRING: Int = 2
    const val FLAG: Int = 3
    const val INT64: Int = 4
    const val DOUBLE: Int = 5
    const val NODE: Int = 6
    const val NODE_ARRAY: Int = 7
    const val NODE_MAP: Int = 8
    const val BYTE_ARRAY: Int = 9
}

/** `mpv_event_id` (only the ids NOVA handles) */
object MpvEvent {
    const val NONE: Int = 0
    const val SHUTDOWN: Int = 1
    const val LOG_MESSAGE: Int = 2
    const val GET_PROPERTY_REPLY: Int = 3
    const val SET_PROPERTY_REPLY: Int = 4
    const val COMMAND_REPLY: Int = 5
    const val START_FILE: Int = 6
    const val END_FILE: Int = 7
    const val FILE_LOADED: Int = 8
    const val CLIENT_MESSAGE: Int = 16
    const val VIDEO_RECONFIG: Int = 17
    const val AUDIO_RECONFIG: Int = 18
    const val SEEK: Int = 20
    const val PLAYBACK_RESTART: Int = 21
    const val PROPERTY_CHANGE: Int = 22
    const val QUEUE_OVERFLOW: Int = 24
    const val HOOK: Int = 25
}

/** `mpv_end_file_reason` */
object MpvEndFileReason {
    const val EOF: Int = 0
    const val STOP: Int = 2
    const val QUIT: Int = 3
    const val ERROR: Int = 4
    const val REDIRECT: Int = 5
}

/** `mpv_error` */
object MpvErrorCode {
    const val SUCCESS: Int = 0
    const val EVENT_QUEUE_FULL: Int = -1
    const val NOMEM: Int = -2
    const val UNINITIALIZED: Int = -3
    const val INVALID_PARAMETER: Int = -4
    const val OPTION_NOT_FOUND: Int = -5
    const val OPTION_FORMAT: Int = -6
    const val OPTION_ERROR: Int = -7
    const val PROPERTY_NOT_FOUND: Int = -8
    const val PROPERTY_FORMAT: Int = -9
    const val PROPERTY_UNAVAILABLE: Int = -10
    const val PROPERTY_ERROR: Int = -11
    const val COMMAND: Int = -12
    const val LOADING_FAILED: Int = -13
    const val AO_INIT_FAILED: Int = -14
    const val VO_INIT_FAILED: Int = -15
    const val NOTHING_TO_PLAY: Int = -16
    const val UNKNOWN_FORMAT: Int = -17
    const val UNSUPPORTED: Int = -18
}

/** `mpv_log_level` */
object MpvLogLevel {
    const val NONE: Int = 0
    const val FATAL: Int = 10
    const val ERROR: Int = 20
    const val WARN: Int = 30
    const val INFO: Int = 40
    const val V: Int = 50
    const val DEBUG: Int = 60
    const val TRACE: Int = 70

    fun label(level: Int): String = when {
        level <= NONE -> "none"
        level <= FATAL -> "fatal"
        level <= ERROR -> "error"
        level <= WARN -> "warn"
        level <= INFO -> "info"
        level <= V -> "v"
        level <= DEBUG -> "debug"
        else -> "trace"
    }
}

/**
 * Codes produced by NOVA's own bridge, never by libmpv. They are outside libmpv's range and
 * mirror the NOVA_ERR_* macros in app/src/main/jni/globals.h.
 */
object NovaErrorCode {
    const val NATIVE_UNAVAILABLE: Int = -1000
    const val ALREADY_CREATED: Int = -1001
    const val NOT_CREATED: Int = -1002
    const val BAD_ARGUMENT: Int = -1003
    const val ENVIRONMENT: Int = -1004
}
