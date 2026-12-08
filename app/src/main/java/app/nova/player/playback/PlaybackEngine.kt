package app.nova.player.playback

import android.view.Surface
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * What the UI needs from a video engine. The UI never sees libmpv; swapping the backend (or
 * faking it in tests) does not touch UI code.
 *
 * All suspend functions are main-safe: they switch to the engine's own thread internally.
 */
interface PlaybackEngine {
    val state: StateFlow<PlaybackState>

    /** One-shot events. Dropped (not buffered) if nobody collects. */
    val events: SharedFlow<PlaybackEvent>

    /** Most recent engine log lines, oldest first (bounded ring buffer). */
    val logs: StateFlow<List<LogLine>>

    /** Creates and initializes the native player. Safe to call again after success (no-op). */
    suspend fun start(): EngineResult

    /** The Surface must stay valid until [detachSurface] returns. */
    suspend fun attachSurface(surface: Surface): EngineResult
    suspend fun surfaceSizeChanged(width: Int, height: Int): EngineResult
    suspend fun detachSurface(): EngineResult

    /**
     * Opens [source] (a `content://`, `file://`, `http(s)://`, or `fd://` string).
     * If no surface is attached yet, the load is queued and runs when one attaches.
     */
    suspend fun load(source: String): EngineResult
    suspend fun setPaused(paused: Boolean): EngineResult
    suspend fun seekTo(positionSec: Double): EngineResult

    /** Reads facts about the running player (versions, decoder in use, ...). */
    suspend fun diagnostics(): List<DiagnosticEntry>

    /** Destroys the native player. The engine cannot be used afterwards. */
    suspend fun release()
}
