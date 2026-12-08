package app.nova.player.mpv

import android.view.Surface
import app.nova.player.playback.DiagnosticEntry
import app.nova.player.playback.EndReason
import app.nova.player.playback.EngineResult
import app.nova.player.playback.LogLine
import app.nova.player.playback.PlaybackEngine
import app.nova.player.playback.PlaybackError
import app.nova.player.playback.PlaybackEvent
import app.nova.player.playback.PlaybackPhase
import app.nova.player.playback.PlaybackState
import java.util.Locale
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * [PlaybackEngine] on top of an [MpvBackend].
 *
 * Threading: every backend call runs on [dispatcher] (one thread). Backend callbacks come from
 * libmpv's event thread and only touch the thread-safe flows below. Fields marked "engine thread"
 * are only read or written inside [onNative] blocks.
 */
class MpvPlaybackEngine(
    private val backend: MpvBackend,
    private val dispatcher: CoroutineDispatcher,
    private val config: MpvEngineConfig = MpvEngineConfig(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    /** Blocking sleep used while waiting for the video output to shut down. */
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
    /** How long [detachSurface] waits for the video output to release the Surface. */
    private val voShutdownTimeoutMs: Long = 750,
) : PlaybackEngine, MpvEventListener {

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PlaybackEvent>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

    private val _logs = MutableStateFlow<List<LogLine>>(emptyList())
    override val logs: StateFlow<List<LogLine>> = _logs.asStateFlow()

    // ---- engine thread only ----
    private var started = false
    private var released = false
    private var surfaceAttached = false
    private var voDisabledByDetach = false
    private var pendingSource: String? = null
    private val rejectedOptions = mutableListOf<String>()

    private suspend fun <T> onNative(block: () -> T): T = withContext(dispatcher) { block() }

    // ------------------------------------------------------------------ lifecycle

    override suspend fun start(): EngineResult = onNative {
        if (released) return@onNative fail(NovaErrorCode.NOT_CREATED, "Engine was released")
        if (started) return@onNative EngineResult.Ok

        var code = backend.create()
        if (code != MpvErrorCode.SUCCESS) {
            val detail = backend.nativeLoadError()
            return@onNative startFailed(code, "libmpv could not be created", detail)
        }
        backend.listener = this

        for ((name, value) in config.preInitOptions()) {
            val result = backend.setOption(name, value)
            if (result != MpvErrorCode.SUCCESS) {
                val msg = "option $name=$value rejected: ${errorText(result)}"
                rejectedOptions += msg
                appendLog(MpvLogLevel.ERROR, "nova", msg)
            }
        }

        code = backend.init()
        if (code != MpvErrorCode.SUCCESS) {
            backend.listener = null
            backend.destroy()
            return@onNative startFailed(code, "libmpv could not be initialized", null)
        }

        for ((name, format) in OBSERVED) {
            val result = backend.observe(name, format)
            if (result != MpvErrorCode.SUCCESS) {
                appendLog(MpvLogLevel.ERROR, "nova", "observe $name failed: ${errorText(result)}")
            }
        }
        started = true
        _state.update { it.copy(phase = PlaybackPhase.IDLE, error = null) }
        EngineResult.Ok
    }

    override suspend fun release() {
        onNative {
            if (released) return@onNative
            if (started && surfaceAttached) detachNow()
            // Clear the listener first so that teardown callbacks do not touch the state.
            backend.listener = null
            if (started) backend.destroy()
            started = false
            released = true
            pendingSource = null
            _state.value = PlaybackState(phase = PlaybackPhase.RELEASED)
        }
    }

    // ------------------------------------------------------------------ surface

    override suspend fun attachSurface(surface: Surface): EngineResult = onNative {
        if (!started) return@onNative notStarted()
        if (surfaceAttached) {
            return@onNative fail(NovaErrorCode.ALREADY_CREATED, "A surface is already attached")
        }
        val code = backend.attachSurface(surface)
        if (code != MpvErrorCode.SUCCESS) {
            return@onNative fail(code, "Could not attach the surface")
        }
        surfaceAttached = true
        // Make mpv draw into the surface even before a file is loaded.
        logIfFailed("force-window", backend.setOption(MpvOpt.FORCE_WINDOW, "yes"))
        if (voDisabledByDetach) {
            // detachSurface() switched the video output off; switch it back on.
            logIfFailed("vo", backend.setPropertyString(MpvOpt.VO, config.vo))
            voDisabledByDetach = false
        }
        _state.update { it.copy(surfaceAttached = true) }

        val pending = pendingSource
        pendingSource = null
        if (pending != null) return@onNative loadNow(pending)
        // A paused video does not redraw into a new Surface by itself (seen on the Note 30).
        // A zero-length exact seek makes mpv render the current frame again.
        val phase = _state.value.phase
        if (_state.value.paused && (phase == PlaybackPhase.READY || phase == PlaybackPhase.ENDED)) {
            logIfFailed("redraw seek", backend.command(listOf(MpvCmd.SEEK, "0", "relative+exact")))
        }
        EngineResult.Ok
    }

    override suspend fun surfaceSizeChanged(width: Int, height: Int): EngineResult = onNative {
        if (!started) return@onNative notStarted()
        if (!surfaceAttached) return@onNative EngineResult.Ok
        val code = backend.setPropertyString(MpvProp.ANDROID_SURFACE_SIZE, "${width}x$height")
        if (code != MpvErrorCode.SUCCESS) fail(code, "Could not set the surface size") else EngineResult.Ok
    }

    override suspend fun detachSurface(): EngineResult = onNative {
        if (!started) return@onNative notStarted()
        if (!surfaceAttached) return@onNative EngineResult.Ok
        detachNow()
    }

    /**
     * The order matters: the video output has to stop using the Surface before the native side
     * releases it. mpv has no event for "VO is gone", so this polls `vo-configured`; if the VO is
     * still up after the timeout we detach anyway and log it (documented risk R1).
     */
    private fun detachNow(): EngineResult {
        logIfFailed("vo=null", backend.setPropertyString(MpvOpt.VO, "null"))
        logIfFailed("force-window", backend.setPropertyString(MpvOpt.FORCE_WINDOW, "no"))
        voDisabledByDetach = true

        val deadline = clock() + voShutdownTimeoutMs
        while (backend.getPropertyBoolean(MpvProp.VO_CONFIGURED) == true) {
            if (clock() >= deadline) {
                appendLog(MpvLogLevel.WARN, "nova", "video output still configured after ${voShutdownTimeoutMs} ms; detaching anyway")
                break
            }
            sleeper(10)
        }

        val code = backend.detachSurface()
        surfaceAttached = false
        _state.update { it.copy(surfaceAttached = false) }
        return if (code != MpvErrorCode.SUCCESS) fail(code, "Could not detach the surface") else EngineResult.Ok
    }

    // ------------------------------------------------------------------ playback

    override suspend fun load(source: String): EngineResult = onNative {
        if (!started) return@onNative notStarted()
        if (source.isBlank()) return@onNative fail(NovaErrorCode.BAD_ARGUMENT, "Empty source")
        if (!surfaceAttached) {
            pendingSource = source
            _state.update { it.copy(phase = PlaybackPhase.LOADING, error = null, positionSec = 0.0, durationSec = null) }
            return@onNative EngineResult.Ok
        }
        loadNow(source)
    }

    private fun loadNow(source: String): EngineResult {
        _state.update {
            it.copy(phase = PlaybackPhase.LOADING, error = null, positionSec = 0.0, durationSec = null, title = null)
        }
        val code = backend.command(listOf(MpvCmd.LOADFILE, source, "replace"))
        if (code != MpvErrorCode.SUCCESS) {
            val error = playbackError(code, "Could not start loading the file")
            _state.update { it.copy(phase = PlaybackPhase.ERROR, error = error) }
            return EngineResult.Failure(error)
        }
        return EngineResult.Ok
    }

    override suspend fun setPaused(paused: Boolean): EngineResult = onNative {
        if (!started) return@onNative notStarted()
        val code = backend.setPropertyBoolean(MpvProp.PAUSE, paused)
        if (code != MpvErrorCode.SUCCESS) fail(code, "Could not change pause state") else EngineResult.Ok
    }

    override suspend fun seekTo(positionSec: Double): EngineResult = onNative {
        if (!started) return@onNative notStarted()
        if (positionSec.isNaN() || positionSec.isInfinite()) {
            return@onNative fail(NovaErrorCode.BAD_ARGUMENT, "Seek position is not a number")
        }
        val target = String.format(Locale.ROOT, "%.3f", positionSec.coerceAtLeast(0.0))
        val code = backend.command(listOf(MpvCmd.SEEK, target, "absolute"))
        if (code != MpvErrorCode.SUCCESS) fail(code, "Seek failed") else EngineResult.Ok
    }

    // ------------------------------------------------------------------ diagnostics

    override suspend fun diagnostics(): List<DiagnosticEntry> = onNative {
        if (!started) return@onNative emptyList()
        fun prop(label: String, name: String) = DiagnosticEntry(label, backend.getPropertyString(name))
        val size = listOf(MpvProp.DWIDTH, MpvProp.DHEIGHT).map { backend.getPropertyString(it) }
        buildList {
            add(prop("mpv", MpvProp.MPV_VERSION))
            add(prop("FFmpeg", MpvProp.FFMPEG_VERSION))
            add(prop("container", MpvProp.FILE_FORMAT))
            add(prop("video codec", MpvProp.VIDEO_CODEC))
            add(prop("audio codec", MpvProp.AUDIO_CODEC))
            add(DiagnosticEntry("video size", if (size.all { it != null }) "${size[0]}x${size[1]}" else null))
            add(prop("container fps", MpvProp.CONTAINER_FPS))
            add(prop("display fps", MpvProp.ESTIMATED_VF_FPS))
            add(prop("hwdec in use", MpvProp.HWDEC_CURRENT))
            add(prop("video output", MpvProp.CURRENT_VO))
            add(prop("audio output", MpvProp.CURRENT_AO))
            add(prop("dropped (vo)", MpvProp.FRAME_DROP_COUNT))
            add(prop("dropped (decoder)", MpvProp.DECODER_FRAME_DROP_COUNT))
            rejectedOptions.forEach { add(DiagnosticEntry("rejected option", it)) }
        }
    }

    // ------------------------------------------------------------------ callbacks (mpv event thread)

    override fun onProperty(name: String) {
        when (name) {
            MpvProp.DURATION -> _state.update { it.copy(durationSec = null) }
            MpvProp.MEDIA_TITLE -> _state.update { it.copy(title = null) }
        }
    }

    override fun onProperty(name: String, value: Boolean) {
        when (name) {
            MpvProp.PAUSE -> _state.update { it.copy(paused = value) }
            MpvProp.PAUSED_FOR_CACHE -> _state.update { it.copy(buffering = value) }
            MpvProp.EOF_REACHED -> _state.update {
                when {
                    value && it.phase == PlaybackPhase.READY -> it.copy(phase = PlaybackPhase.ENDED)
                    !value && it.phase == PlaybackPhase.ENDED -> it.copy(phase = PlaybackPhase.READY)
                    else -> it
                }
            }
        }
    }

    override fun onProperty(name: String, value: Long) = Unit

    override fun onProperty(name: String, value: Double) {
        when (name) {
            MpvProp.TIME_POS -> _state.update { it.copy(positionSec = value) }
            MpvProp.DURATION -> _state.update { it.copy(durationSec = value) }
        }
    }

    override fun onProperty(name: String, value: String) {
        if (name == MpvProp.MEDIA_TITLE) _state.update { it.copy(title = value) }
    }

    override fun onEvent(eventId: Int) {
        when (eventId) {
            MpvEvent.START_FILE ->
                _state.update { it.copy(phase = PlaybackPhase.LOADING, error = null) }
            MpvEvent.FILE_LOADED -> {
                _state.update { it.copy(phase = PlaybackPhase.READY, error = null) }
                _events.tryEmit(PlaybackEvent.FileLoaded)
            }
            MpvEvent.PLAYBACK_RESTART -> _events.tryEmit(PlaybackEvent.PlaybackRestarted)
            MpvEvent.SHUTDOWN -> _events.tryEmit(PlaybackEvent.Shutdown)
        }
    }

    override fun onEndFile(reason: Int, error: Int) {
        val mapped = when (reason) {
            MpvEndFileReason.EOF -> EndReason.EOF
            MpvEndFileReason.STOP -> EndReason.STOP
            MpvEndFileReason.QUIT -> EndReason.QUIT
            MpvEndFileReason.ERROR -> EndReason.ERROR
            MpvEndFileReason.REDIRECT -> EndReason.REDIRECT
            else -> EndReason.UNKNOWN
        }
        var failure: PlaybackError? = null
        if (mapped == EndReason.ERROR) {
            val built = playbackError(error, "The file could not be played")
            failure = built
            _state.update { it.copy(phase = PlaybackPhase.ERROR, error = built) }
        }
        // STOP also happens when a new file replaces the old one; START_FILE follows and wins.
        _events.tryEmit(PlaybackEvent.FileEnded(mapped, failure))
    }

    override fun onLog(prefix: String, level: Int, text: String) {
        appendLog(level, prefix, text.trimEnd('\n', '\r'))
    }

    // ------------------------------------------------------------------ helpers

    private fun appendLog(level: Int, prefix: String, text: String) {
        val line = LogLine(clock(), level, prefix, text)
        _logs.update { (it + line).takeLast(MAX_LOG_LINES) }
    }

    private fun logIfFailed(what: String, code: Int) {
        if (code != MpvErrorCode.SUCCESS) appendLog(MpvLogLevel.ERROR, "nova", "$what failed: ${errorText(code)}")
    }

    private fun errorText(code: Int): String = when (code) {
        NovaErrorCode.NATIVE_UNAVAILABLE -> "native libraries are not available"
        NovaErrorCode.ALREADY_CREATED -> "already created"
        NovaErrorCode.NOT_CREATED -> "not created"
        NovaErrorCode.BAD_ARGUMENT -> "bad argument"
        NovaErrorCode.ENVIRONMENT -> "JNI environment problem"
        else -> if (code <= NovaErrorCode.NATIVE_UNAVAILABLE) {
            "NOVA error $code"
        } else {
            "${backend.errorString(code)} ($code)"
        }
    }

    private fun playbackError(code: Int, what: String, detail: String? = null) =
        PlaybackError(code, "$what: ${errorText(code)}", detail)

    private fun fail(code: Int, what: String): EngineResult.Failure =
        EngineResult.Failure(playbackError(code, what))

    private fun notStarted(): EngineResult.Failure =
        fail(NovaErrorCode.NOT_CREATED, "Engine is not started")

    private fun startFailed(code: Int, what: String, detail: String?): EngineResult.Failure {
        val error = playbackError(code, what, detail)
        _state.update { it.copy(phase = PlaybackPhase.ERROR, error = error) }
        return EngineResult.Failure(error)
    }

    private companion object {
        const val MAX_LOG_LINES = 1500

        val OBSERVED = listOf(
            MpvProp.TIME_POS to MpvFormat.DOUBLE,
            MpvProp.DURATION to MpvFormat.DOUBLE,
            MpvProp.PAUSE to MpvFormat.FLAG,
            MpvProp.PAUSED_FOR_CACHE to MpvFormat.FLAG,
            MpvProp.EOF_REACHED to MpvFormat.FLAG,
            MpvProp.MEDIA_TITLE to MpvFormat.STRING,
        )
    }
}
