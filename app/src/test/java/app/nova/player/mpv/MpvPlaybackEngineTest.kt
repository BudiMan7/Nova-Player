package app.nova.player.mpv

import android.view.Surface
import app.nova.player.playback.EndReason
import app.nova.player.playback.EngineResult
import app.nova.player.playback.PlaybackEvent
import app.nova.player.playback.PlaybackPhase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MpvPlaybackEngineTest {
    private lateinit var backend: FakeMpvBackend
    private lateinit var executor: MpvExecutor
    private lateinit var engine: MpvPlaybackEngine
    private var now = 1_000L

    /** A Surface without running its (stubbed) constructor; the fake backend never touches it. */
    private val surface: Surface = run {
        val f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe")
        f.isAccessible = true
        val unsafe = f.get(null) as sun.misc.Unsafe
        unsafe.allocateInstance(Surface::class.java) as Surface
    }

    @Before
    fun setUp() {
        backend = FakeMpvBackend()
        executor = MpvExecutor()
        engine = MpvPlaybackEngine(
            backend = backend,
            dispatcher = executor.dispatcher,
            clock = { now },
            sleeper = { now += it },
            voShutdownTimeoutMs = 100,
        )
    }

    @After
    fun tearDown() = executor.close()

    private fun started() = runBlocking {
        assertTrue(engine.start().isOk)
    }

    private fun startedWithSurface() = runBlocking {
        assertTrue(engine.start().isOk)
        assertTrue(engine.attachSurface(surface).isOk)
    }

    // ---- start ----

    @Test
    fun startAppliesOptionsBeforeInitAndObservesProperties() {
        started()
        val calls = backend.calls
        val firstInit = calls.indexOf("init")
        assertTrue(firstInit > 0)
        assertEquals("create", calls.first())
        assertTrue(calls.indexOf("option:gpu-context=android") in 1 until firstInit)
        assertTrue(calls.indexOf("option:hwdec=mediacodec,mediacodec-copy") in 1 until firstInit)
        assertTrue(calls.indexOf("observe:time-pos") > firstInit)
        assertEquals(6, backend.observed.size)
        assertEquals(MpvFormat.DOUBLE, backend.observed.first { it.first == "time-pos" }.second)
        assertEquals(PlaybackPhase.IDLE, engine.state.value.phase)
    }

    @Test
    fun startTwiceIsANoOp() {
        started()
        started()
        assertEquals(1, backend.calls.count { it == "create" })
    }

    @Test
    fun createFailureReportsNativeLoadError() = runBlocking {
        backend.createResult = NovaErrorCode.NATIVE_UNAVAILABLE
        backend.loadError = "dlopen failed: library libmpv.so not found"
        val result = engine.start()
        assertTrue(result is EngineResult.Failure)
        val error = (result as EngineResult.Failure).error
        assertEquals(NovaErrorCode.NATIVE_UNAVAILABLE, error.code)
        assertEquals("dlopen failed: library libmpv.so not found", error.detail)
        assertEquals(PlaybackPhase.ERROR, engine.state.value.phase)
        assertFalse(backend.calls.contains("init"))
    }

    @Test
    fun initFailureDestroysTheHandle() = runBlocking {
        backend.initResult = MpvErrorCode.UNSUPPORTED
        val result = engine.start()
        assertTrue(result is EngineResult.Failure)
        assertTrue(backend.destroyed)
        assertEquals(PlaybackPhase.ERROR, engine.state.value.phase)
        // a later call must not reach the native layer
        assertTrue(engine.load("content://x") is EngineResult.Failure)
    }

    @Test
    fun rejectedOptionIsReportedNotHidden() = runBlocking {
        backend.rejectOption = "opengl-es"
        assertTrue(engine.start().isOk)
        val rejected = engine.diagnostics().filter { it.label == "rejected option" }
        assertEquals(1, rejected.size)
        assertTrue(rejected[0].value!!.contains("opengl-es"))
        assertTrue(engine.logs.value.any { it.text.contains("opengl-es") })
    }

    // ---- surface and loading ----

    @Test
    fun loadBeforeSurfaceIsQueuedUntilAttach() = runBlocking {
        started()
        assertTrue(engine.load("content://media/1").isOk)
        assertFalse(backend.calls.any { it.startsWith("cmd:") })
        assertEquals(PlaybackPhase.LOADING, engine.state.value.phase)

        assertTrue(engine.attachSurface(surface).isOk)
        val attach = backend.calls.indexOf("attach")
        val force = backend.calls.indexOf("option:force-window=yes")
        val load = backend.calls.indexOf("cmd:loadfile content://media/1 replace")
        assertTrue(attach in 0 until force)
        assertTrue(force < load)
        assertTrue(engine.state.value.surfaceAttached)
        // First attach: the video output was never disabled, so it is not touched.
        assertFalse(backend.calls.any { it == "set:vo=gpu" })
    }

    @Test
    fun loadWithSurfaceRunsImmediately() = runBlocking {
        startedWithSurface()
        assertTrue(engine.load("file:///a.mkv").isOk)
        assertTrue(backend.calls.contains("cmd:loadfile file:///a.mkv replace"))
    }

    @Test
    fun blankSourceIsRejected() = runBlocking {
        started()
        val r = engine.load("  ")
        assertTrue(r is EngineResult.Failure)
        assertEquals(NovaErrorCode.BAD_ARGUMENT, (r as EngineResult.Failure).error.code)
    }

    @Test
    fun loadCommandFailureMovesToErrorPhase() = runBlocking {
        startedWithSurface()
        backend.commandResult = MpvErrorCode.INVALID_PARAMETER
        val r = engine.load("content://bad")
        assertTrue(r is EngineResult.Failure)
        assertEquals(PlaybackPhase.ERROR, engine.state.value.phase)
        assertNotNull(engine.state.value.error)
        assertTrue(engine.state.value.error!!.message.contains("fake error -4"))
    }

    @Test
    fun detachDisablesVoWaitsForItThenReleasesSurface() = runBlocking {
        startedWithSurface()
        backend.voConfiguredReads = 3
        assertTrue(engine.detachSurface().isOk)
        val c = backend.calls
        val vo = c.indexOf("set:vo=null")
        val fw = c.indexOf("set:force-window=no")
        val detach = c.indexOf("detach")
        assertTrue(vo >= 0 && vo < detach && fw < detach)
        assertEquals(4, c.count { it == "getbool:vo-configured" })
        assertFalse(engine.state.value.surfaceAttached)
    }

    @Test
    fun detachStillHappensWhenVoNeverShutsDownButItIsLogged() = runBlocking {
        startedWithSurface()
        backend.neverUnconfigureVo = true
        assertTrue(engine.detachSurface().isOk)
        assertTrue(backend.calls.contains("detach"))
        assertTrue(engine.logs.value.any { it.level == MpvLogLevel.WARN && it.text.contains("still configured") })
    }

    @Test
    fun reattachRestoresVoBeforeQueuedLoad() = runBlocking {
        startedWithSurface()
        engine.detachSurface()
        engine.load("content://again")
        backend.calls.clear()
        assertTrue(engine.attachSurface(surface).isOk)
        val vo = backend.calls.indexOf("set:vo=gpu")
        val load = backend.calls.indexOf("cmd:loadfile content://again replace")
        assertTrue(vo in 0 until load)
    }

    @Test
    fun doubleAttachIsRefused() = runBlocking {
        startedWithSurface()
        assertTrue(engine.attachSurface(surface) is EngineResult.Failure)
        assertEquals(1, backend.calls.count { it == "attach" })
    }

    @Test
    fun attachFailureLeavesStateUnattached() = runBlocking {
        started()
        backend.attachResult = MpvErrorCode.INVALID_PARAMETER
        assertTrue(engine.attachSurface(surface) is EngineResult.Failure)
        assertFalse(engine.state.value.surfaceAttached)
    }

    @Test
    fun surfaceSizeIsForwardedOnlyWhileAttached() = runBlocking {
        started()
        engine.surfaceSizeChanged(10, 10)
        assertNull(backend.properties["android-surface-size"])
        engine.attachSurface(surface)
        engine.surfaceSizeChanged(1080, 2400)
        assertEquals("1080x2400", backend.properties["android-surface-size"])
    }

    // ---- controls ----

    @Test
    fun seekIsFormattedWithDotAndAbsolute() = runBlocking {
        started()
        assertTrue(engine.seekTo(12.5).isOk)
        assertTrue(backend.calls.contains("cmd:seek 12.500 absolute"))
        assertTrue(engine.seekTo(-4.0).isOk)
        assertTrue(backend.calls.contains("cmd:seek 0.000 absolute"))
        assertTrue(engine.seekTo(Double.NaN) is EngineResult.Failure)
    }

    @Test
    fun pauseCallsGoToTheBackend() = runBlocking {
        started()
        assertTrue(engine.setPaused(true).isOk)
        assertTrue(backend.calls.contains("setbool:pause=true"))
    }

    // ---- callbacks ----

    @Test
    fun propertyCallbacksUpdateState() {
        started()
        engine.onProperty("time-pos", 12.5)
        engine.onProperty("duration", 90.0)
        engine.onProperty("pause", false)
        engine.onProperty("paused-for-cache", true)
        engine.onProperty("media-title", "Sample")
        val s = engine.state.value
        assertEquals(12.5, s.positionSec, 0.0)
        assertEquals(90.0, s.durationSec!!, 0.0)
        assertFalse(s.paused)
        assertTrue(s.buffering)
        assertEquals("Sample", s.title)
        engine.onProperty("duration")
        assertNull(engine.state.value.durationSec)
    }

    @Test
    fun fileLoadedEventMovesToReadyAndEmits() = runBlocking {
        started()
        val seen = mutableListOf<PlaybackEvent>()
        val job = engine.events.onEach { seen += it }.launchIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        engine.onEvent(MpvEvent.START_FILE)
        assertEquals(PlaybackPhase.LOADING, engine.state.value.phase)
        engine.onEvent(MpvEvent.FILE_LOADED)
        assertEquals(PlaybackPhase.READY, engine.state.value.phase)
        assertEquals(listOf<PlaybackEvent>(PlaybackEvent.FileLoaded), seen)
        job.cancel()
    }

    @Test
    fun eofFlagTogglesEndedAndReady() {
        started()
        engine.onEvent(MpvEvent.FILE_LOADED)
        engine.onProperty("eof-reached", true)
        assertEquals(PlaybackPhase.ENDED, engine.state.value.phase)
        engine.onProperty("eof-reached", false)
        assertEquals(PlaybackPhase.READY, engine.state.value.phase)
    }

    @Test
    fun eofFlagIsIgnoredWhileLoading() {
        started()
        engine.onEvent(MpvEvent.START_FILE)
        engine.onProperty("eof-reached", true)
        assertEquals(PlaybackPhase.LOADING, engine.state.value.phase)
    }

    @Test
    fun endFileWithErrorSurfacesTheMpvMessage() = runBlocking {
        started()
        val seen = mutableListOf<PlaybackEvent>()
        val job = engine.events.onEach { seen += it }.launchIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined))
        engine.onEndFile(MpvEndFileReason.ERROR, MpvErrorCode.UNKNOWN_FORMAT)
        val s = engine.state.value
        assertEquals(PlaybackPhase.ERROR, s.phase)
        assertEquals(MpvErrorCode.UNKNOWN_FORMAT, s.error!!.code)
        assertTrue(s.error!!.message.contains("fake error -17"))
        val ended = seen.single() as PlaybackEvent.FileEnded
        assertEquals(EndReason.ERROR, ended.reason)
        job.cancel()
    }

    @Test
    fun endFileStopDoesNotChangePhase() = runBlocking {
        started()
        engine.onEvent(MpvEvent.FILE_LOADED)
        engine.onEndFile(MpvEndFileReason.STOP, 0)
        assertEquals(PlaybackPhase.READY, engine.state.value.phase)
    }

    @Test
    fun logBufferIsBoundedAndTrimmed() {
        started()
        repeat(2000) { engine.onLog("cplayer", MpvLogLevel.INFO, "line $it\n") }
        val logs = engine.logs.value
        assertEquals(1500, logs.size)
        assertEquals("line 1999", logs.last().text)
        assertEquals("line 500", logs.first().text)
    }

    // ---- release ----

    @Test
    fun releaseDetachesDestroysAndBlocksFurtherUse() = runBlocking {
        startedWithSurface()
        engine.release()
        val c = backend.calls
        assertTrue(c.indexOf("detach") in 0 until c.indexOf("destroy"))
        assertEquals(PlaybackPhase.RELEASED, engine.state.value.phase)
        assertTrue(engine.start() is EngineResult.Failure)
        assertTrue(engine.load("content://x") is EngineResult.Failure)
        engine.release() // idempotent
        assertEquals(1, c.count { it == "destroy" })
    }

    @Test
    fun configDefaultsMatchTheDocumentedAndroidSetup() {
        val options = MpvEngineConfig().preInitOptions().toMap()
        assertEquals("gpu", options["vo"])
        assertEquals("android", options["gpu-context"])
        assertEquals("yes", options["opengl-es"])
        assertEquals("no", options["force-window"])
    }

    @Test
    fun reattachWhilePausedForcesARedraw() = runBlocking {
        startedWithSurface()
        engine.onEvent(MpvEvent.FILE_LOADED)
        engine.detachSurface()
        backend.calls.clear()
        engine.attachSurface(surface)
        assertTrue(backend.calls.contains("cmd:seek 0 relative+exact"))
    }
}
