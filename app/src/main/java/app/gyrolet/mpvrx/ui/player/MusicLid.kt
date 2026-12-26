package app.gyrolet.mpvrx.ui.player

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Only a complete pair of attached browser windows belonging to one host can suspend polling. */
internal object MusicLid {
    private data class Window(val host: Any, val side: LidAudioWindowKind, val visible: Boolean)
    private val windows = mutableMapOf<Any, Window>()
    private val state = MutableStateFlow(false)
    val hidden = state.asStateFlow()
    @Volatile var revision = 0L
        private set

    // Main thread only. Missing windows (including during recreation) fail open.
    fun window(token: Any, host: Any, side: LidAudioWindowKind, visible: Boolean?) {
        if (visible == null) windows.remove(token) else windows[token] = Window(host, side, visible)
        val pair = windows.values
        val known = pair.size == 2 && pair.first().host === pair.last().host && pair.first().side != pair.last().side
        val next = known && pair.none { it.visible }
        if (next != state.value) {
            MusicTrace.edge(next, known)
            revision++
            state.value = next
        }
    }
}

internal data class MusicStamp(
    val elapsed: Long,
    val uptime: Long,
    val cpu: Long,
    val lock: Long,
    @Volatile var route: String = "?",
)

/** Debug-only in-memory interval. No periodic sampling. Counts are split by event time. */
internal object MusicTrace {
    private val sources = AtomicInteger()
    private var stamp: (() -> MusicStamp)? = null
    private var clock: (() -> Long)? = null
    @Volatile private var start: MusicStamp? = null
    private var end: MusicStamp? = null
    private val counts = sortedMapOf<String, IntArray>()
    private var initialSources = 0
    private var finalSources = 0
    private var lastCallback = -1L
    private var last = "Insufficient sample"

    @Synchronized
    fun reset(now: (() -> Long)? = null, snapshot: (() -> MusicStamp)? = null) {
        start = null
        end = null
        stamp = snapshot
        clock = now
        last = "Insufficient sample"
    }

    @Synchronized
    fun edge(hidden: Boolean, known: Boolean) {
        val snapshot = stamp ?: return
        if (hidden) {
            end = null
            counts.clear()
            lastCallback = -1L
            initialSources = sources.get()
            start = snapshot()
        } else if (start != null) {
            val first = start!!
            start = null
            if (!known) {
                last = "Insufficient sample (window lost)"
                end = null
                return
            }
            finalSources = sources.get()
            val after = snapshot()
            end = after
            val duration = after.elapsed - first.elapsed
            last = if (duration <= LID_AUDIO_HIDDEN_SETTLE_MS) {
                "Insufficient sample (${duration}ms)"
            } else {
                val events = counts.entries.joinToString("  ") { (name, n) -> "$name=${n[0]}/${n[1]}" }
                "Elapsed ${duration}ms, uptime ${after.uptime - first.uptime}ms, CPU ${after.cpu - first.cpu}ms, " +
                    "lock ${after.lock - first.lock}ms\nSources $initialSources → $finalSources, " +
                    "last FFT +${lastCallback.takeIf { it >= 0 } ?: "—"}ms\n" +
                    "First 2s / stable (omitted = 0)\n$events"
            }
            routeBefore = first
        }
    }

    private var routeBefore: MusicStamp? = null

    @Synchronized
    fun summary(): String = if (start != null) "Sampling…" else {
        val route = end?.let { "\nMedia route ${routeBefore?.route} → ${it.route}, codec ?" }.orEmpty()
        last + route
    }

    fun source(opened: Boolean) {
        if (opened) sources.incrementAndGet() else sources.decrementAndGet()
        hit(if (opened) "start" else "stop")
    }

    fun hit(name: String) {
        val first = start ?: return
        synchronized(this) {
            if (first !== start) return
            val at = clock!!() - first.elapsed
            if (name == "FFT") lastCallback = at
            counts.getOrPut(name) { IntArray(2) }[if (at < LID_AUDIO_HIDDEN_SETTLE_MS) 0 else 1]++
        }
    }
}

internal fun canIdleMusicTimeline(
    original: String,
    playable: String,
    audio: Boolean,
    plainLocal: Boolean,
    generation: Long,
    activeGeneration: Long,
    preciseWork: Boolean,
): Boolean {
    fun local(uri: String) = uri.startsWith("/") || uri.startsWith("file:///") || uri.startsWith("content://media/")
    return audio && plainLocal && !preciseWork && generation > 0 && generation == activeGeneration &&
        local(original) && local(playable)
}
