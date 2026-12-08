package app.nova.player.poc

import android.content.ContentResolver
import android.net.Uri
import java.io.File
import java.io.FileInputStream

/** What to hand to mpv for a picked URI, and which route was taken (shown in diagnostics). */
data class ResolvedSource(val source: String, val route: String)

/**
 * Same idea as mpv-android (MIT): for a `content://` URI, try to find a plain file path behind
 * the file descriptor, because mpv reads real files fastest and with full seeking. If that is not
 * possible, give mpv the `content://` URI itself, which FFmpeg opens through its `content`
 * protocol (the FFmpeg build enables `--enable-jni`; this still has to be confirmed on the device).
 */
object UriResolver {
    fun resolve(resolver: ContentResolver, uri: Uri): ResolvedSource {
        return when (uri.scheme) {
            ContentResolver.SCHEME_CONTENT -> resolveContent(resolver, uri)
            ContentResolver.SCHEME_FILE -> ResolvedSource(uri.path ?: uri.toString(), "file path from file: URI")
            else -> ResolvedSource(uri.toString(), "passed through (${uri.scheme})")
        }
    }

    private fun resolveContent(resolver: ContentResolver, uri: Uri): ResolvedSource {
        try {
            resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val path = findRealPath(pfd.fd)
                if (path != null) return ResolvedSource(path, "real file path behind content: URI")
            }
        } catch (e: Exception) {
            return ResolvedSource(uri.toString(), "content: URI via FFmpeg (fd probe failed: ${e.javaClass.simpleName})")
        }
        return ResolvedSource(uri.toString(), "content: URI via FFmpeg (no readable real path)")
    }

    /** Returns the file path behind [fd] if the app itself can read it. */
    private fun findRealPath(fd: Int): String? {
        try {
            val path = File("/proc/self/fd/$fd").canonicalPath
            if (!path.startsWith("/proc") && File(path).canRead()) {
                FileInputStream(path).use { it.read() } // double check that it really opens
                return path
            }
        } catch (_: Exception) {
        }
        return null
    }
}
