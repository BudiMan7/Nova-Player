package app.nova.player.playback

/** Coarse lifecycle of the engine as seen by the UI. */
enum class PlaybackPhase {
    /** Engine object exists but native player has not been created yet. */
    NOT_STARTED,

    /** Native player is running and has nothing loaded. */
    IDLE,

    /** A source was handed to the player and the file is not open yet. */
    LOADING,

    /** The file is open (playing or paused). */
    READY,

    /** Playback reached the end of the file (the last frame is kept). */
    ENDED,

    /** Start-up or loading failed; see [PlaybackState.error]. */
    ERROR,

    /** [PlaybackEngine.release] was called. */
    RELEASED,
}

/** A failure with the numeric code it came from and a human-readable message. */
data class PlaybackError(
    val code: Int,
    val message: String,
    val detail: String? = null,
)

/** Result of an engine operation. Native error codes are never thrown as exceptions. */
sealed class EngineResult {
    object Ok : EngineResult()
    data class Failure(val error: PlaybackError) : EngineResult()

    val isOk: Boolean get() = this is Ok
}

data class PlaybackState(
    val phase: PlaybackPhase = PlaybackPhase.NOT_STARTED,
    val paused: Boolean = true,
    /** True while mpv reports that it is waiting for data (paused-for-cache). */
    val buffering: Boolean = false,
    val positionSec: Double = 0.0,
    /** Null while unknown (live streams, or before the file is open). */
    val durationSec: Double? = null,
    val title: String? = null,
    val surfaceAttached: Boolean = false,
    val error: PlaybackError? = null,
)

enum class EndReason { EOF, STOP, QUIT, ERROR, REDIRECT, UNKNOWN }

sealed class PlaybackEvent {
    object FileLoaded : PlaybackEvent()
    object PlaybackRestarted : PlaybackEvent()
    data class FileEnded(val reason: EndReason, val error: PlaybackError?) : PlaybackEvent()
    object Shutdown : PlaybackEvent()
}

/** One line of libmpv's log (level uses the MpvLogLevel scale). */
data class LogLine(
    val timeMs: Long,
    val level: Int,
    val prefix: String,
    val text: String,
)

/** One row of the diagnostics panel. [value] is null if mpv said the property is unavailable. */
data class DiagnosticEntry(val label: String, val value: String?)
