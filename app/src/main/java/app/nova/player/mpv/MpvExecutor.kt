package app.nova.player.mpv

import java.io.Closeable
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher

/**
 * The one thread that talks to libmpv. libmpv's client API is thread-safe, but NOVA's JNI layer
 * keeps a single global handle and the surface detach sequence is order-sensitive, so every
 * native call is serialized here and never runs on the UI thread.
 */
class MpvExecutor : Closeable {
    private val dispatcherImpl: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "nova-mpv").apply { isDaemon = true }
        }.asCoroutineDispatcher()

    val dispatcher: CoroutineDispatcher get() = dispatcherImpl

    override fun close() = dispatcherImpl.close()
}
