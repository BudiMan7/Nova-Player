package app.nova.player.poc

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import app.nova.player.mpv.MpvExecutor
import app.nova.player.mpv.MpvLogLevel
import app.nova.player.mpv.MpvPlaybackEngine
import app.nova.player.mpv.NativeMpvBackend
import app.nova.player.playback.EngineResult
import app.nova.player.playback.PlaybackEngine
import app.nova.player.playback.PlaybackState
import app.nova.player.playback.formatTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Proof-of-concept screen: pick a video, play it through libmpv, show what is really happening.
 * Plain Android views on purpose; the Compose UI is a later phase and must not hide engine bugs.
 */
class MainActivity : Activity() {
    private val executor = MpvExecutor()
    private lateinit var engine: PlaybackEngine
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var status: TextView
    private lateinit var time: TextView
    private lateinit var playPause: Button
    private lateinit var seekBar: SeekBar
    private lateinit var panel: ScrollView
    private lateinit var panelText: TextView

    private var userSeeking = false
    private var lastSourceRoute = "none yet"
    private var lastProblem: String? = null
    private var currentState = PlaybackState()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        engine = MpvPlaybackEngine(NativeMpvBackend(this), executor.dispatcher)
        setContentView(buildUi())

        scope.launch { engine.state.collect { render(it) } }
        scope.launch {
            // Shows the reason on screen if libmpv cannot start (e.g. native libraries missing).
            val result = engine.start()
            if (result is EngineResult.Failure) lastProblem = result.error.message
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        scope.launch { engine.setPaused(true) }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        runBlocking { engine.release() }
        executor.close()
    }

    @Deprecated("kept simple for the PoC; the real app uses the Activity Result API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PICK && resultCode == RESULT_OK) data?.data?.let { open(it) }
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) intent.data?.let { open(it) }
    }

    private fun open(uri: Uri) {
        scope.launch {
            val resolved = withContext(Dispatchers.IO) { UriResolver.resolve(contentResolver, uri) }
            lastSourceRoute = resolved.route
            lastProblem = null
            val result = engine.load(resolved.source)
            if (result is EngineResult.Failure) lastProblem = result.error.message
        }
    }

    // ------------------------------------------------------------------ UI

    private fun buildUi(): View {
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(
            MpvSurfaceView(this, engine) { lastProblem = it },
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
        )

        status = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(24, 24, 24, 8)
            setShadowLayer(4f, 0f, 0f, Color.BLACK)
        }
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xAA000000.toInt())
            setPadding(16, 8, 16, 16)
        }
        time = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
        }
        seekBar = SeekBar(this).apply {
            max = SEEK_STEPS
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) = Unit
                override fun onStartTrackingTouch(bar: SeekBar) {
                    userSeeking = true
                }

                override fun onStopTrackingTouch(bar: SeekBar) {
                    userSeeking = false
                    val duration = currentState.durationSec ?: return
                    scope.launch { engine.seekTo(duration * bar.progress / SEEK_STEPS) }
                }
            })
        }
        val buttons = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val openButton = Button(this).apply {
            text = "Open video"
            setOnClickListener {
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*"),
                    REQUEST_PICK,
                )
            }
        }
        playPause = Button(this).apply {
            text = "Pause"
            setOnClickListener { scope.launch { engine.setPaused(!currentState.paused) } }
        }
        val infoButton = Button(this).apply {
            text = "Info"
            setOnClickListener { togglePanel() }
        }
        for (b in listOf(openButton, playPause, infoButton)) {
            buttons.addView(b, LinearLayout.LayoutParams(0, -2, 1f))
        }
        controls.addView(time)
        controls.addView(seekBar)
        controls.addView(buttons)
        root.addView(controls, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))

        panelText = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 11f
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setPadding(24, 24, 24, 24)
        }
        val copyButton = Button(this).apply {
            text = "Copy report"
            setOnClickListener {
                val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("NOVA report", panelText.text))
                Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
            }
        }
        val panelBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(copyButton)
            addView(panelText)
        }
        panel = ScrollView(this).apply {
            setBackgroundColor(0xEE000000.toInt())
            visibility = View.GONE
            addView(panelBody)
        }
        root.addView(panel, FrameLayout.LayoutParams(-1, -1).apply {
            topMargin = 120
            bottomMargin = 330
        })
        return root
    }

    private fun render(state: PlaybackState) {
        currentState = state
        val lines = mutableListOf<String>()
        val title = state.title?.let { " - $it" } ?: ""
        lines += "${state.phase}${if (state.buffering) " (buffering)" else ""}$title"
        state.error?.let {
            lines += "ERROR: ${it.message}"
            it.detail?.let { d -> lines += d }
        }
        lastProblem?.let { lines += "PROBLEM: $it" }
        status.text = lines.joinToString("\n")
        time.text = "${formatTime(state.positionSec)} / ${formatTime(state.durationSec)}"
        playPause.text = if (state.paused) "Play" else "Pause"
        val duration = state.durationSec
        if (!userSeeking && duration != null && duration > 0) {
            seekBar.progress = (state.positionSec / duration * SEEK_STEPS).toInt().coerceIn(0, SEEK_STEPS)
        }
    }

    private fun togglePanel() {
        if (panel.visibility == View.VISIBLE) {
            panel.visibility = View.GONE
            return
        }
        panel.visibility = View.VISIBLE
        scope.launch {
            while (isActive && panel.visibility == View.VISIBLE) {
                panelText.text = buildReport()
                delay(1000)
            }
        }
    }

    private suspend fun buildReport(): String = buildString {
        appendLine("NOVA PoC report")
        appendLine("device : ${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("android: ${Build.VERSION.RELEASE} (sdk ${Build.VERSION.SDK_INT})")
        appendLine("abis   : ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("source : $lastSourceRoute")
        appendLine("phase  : ${currentState.phase}  paused=${currentState.paused}  surface=${currentState.surfaceAttached}")
        appendLine("time   : ${formatTime(currentState.positionSec)} / ${formatTime(currentState.durationSec)}")
        currentState.error?.let { appendLine("error  : ${it.message} ${it.detail.orEmpty()}") }
        lastProblem?.let { appendLine("problem: $it") }
        appendLine()
        val entries = engine.diagnostics()
        if (entries.isEmpty()) appendLine("(player not running)")
        for (e in entries) appendLine("%-18s %s".format(e.label, e.value ?: "n/a"))
        appendLine()
        val all = engine.logs.value
        appendLine("-- decoder lines (hwdec / mediacodec / vd) --")
        for (l in all.filter { Regex("hwdec|mediacodec|vd|ffmpeg", RegexOption.IGNORE_CASE).containsMatchIn(it.prefix + it.text) }.takeLast(25)) {
            appendLine("[${MpvLogLevel.label(l.level)}] ${l.prefix}: ${l.text}")
        }
        appendLine()
        appendLine("-- mpv log (last 25) --")
        for (l in all.takeLast(25)) {
            appendLine("[${MpvLogLevel.label(l.level)}] ${l.prefix}: ${l.text}")
        }
    }

    private companion object {
        const val REQUEST_PICK = 1
        const val SEEK_STEPS = 1000
    }
}
