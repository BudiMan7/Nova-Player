package app.nova.player.poc

import android.content.Context
import android.view.SurfaceHolder
import android.view.SurfaceView
import app.nova.player.playback.EngineResult
import app.nova.player.playback.PlaybackEngine
import kotlinx.coroutines.runBlocking

/**
 * Hands the Surface to the engine. These callbacks block the UI thread on purpose: once
 * surfaceDestroyed() returns, Android may free the Surface, so mpv must be done with it by then;
 * and an asynchronous attach could run after the surface was already destroyed. Both engine calls
 * are short (the detach waits at most the engine's VO shutdown timeout).
 */
class MpvSurfaceView(
    context: Context,
    private val engine: PlaybackEngine,
    private val onProblem: (String) -> Unit,
) : SurfaceView(context), SurfaceHolder.Callback {

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val result = runBlocking {
            // start() is idempotent; it makes sure the player exists before the first attach.
            val started = engine.start()
            if (started is EngineResult.Failure) started else engine.attachSurface(holder.surface)
        }
        report("attach", result)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        report("surface size", runBlocking { engine.surfaceSizeChanged(width, height) })
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        report("detach", runBlocking { engine.detachSurface() })
    }

    private fun report(what: String, result: EngineResult) {
        if (result is EngineResult.Failure) onProblem("$what: ${result.error.message}")
    }
}
