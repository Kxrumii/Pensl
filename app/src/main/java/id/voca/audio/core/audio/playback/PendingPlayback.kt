package id.voca.audio.core.audio.playback

import id.voca.engine.GraphSpec
import java.io.File

/**
 * Tanpa callback audio, antrean native tidak dikuras. Gabungkan edit selama jeda
 * dan kirim hanya keadaan akhirnya sebelum play, termasuk setelah suspendOutput.
 */
internal class PendingPlayback(private val delegate: EnginePort) : EnginePort by delegate {
    private var playing = false
    private var latest: GraphSpec? = null
    private var pendingGraph = false
    private var seekFrame: Long? = null
    private var original: Boolean? = null
    private var loopPending: Boolean = false
    private var loopRange: Pair<Long, Long>? = null

    override fun loadSource(file: File) {
        delegate.loadSource(file)
        seekFrame = null
        latest = null
        pendingGraph = false
        loopPending = false
        loopRange = null
    }

    override fun setGraph(spec: GraphSpec) {
        if (playing && !updateSingleNode(spec)) delegate.setGraph(spec)
        pendingGraph = !playing
        latest = spec
    }

    private fun updateSingleNode(next: GraphSpec): Boolean {
        val before = latest ?: return false
        if (before == next) return true
        if (before.edges != next.edges || before.nodes.size != next.nodes.size) return false
        val index = next.nodes.indices.singleOrNull { next.nodes[it] != before.nodes[it] } ?: return false
        val a = before.nodes[index]
        val b = next.nodes[index]
        if (a.type != b.type || a.id != b.id) return false
        if (a.bypass != b.bypass) {
            return a.params.contentEquals(b.params) && delegate.setNodeBypass(b.id, b.bypass)
        }
        return b.params.indices.all { a.params[it] == b.params[it] || delegate.setParam(b.id, it, b.params[it]) }
    }

    override fun setParam(id: Int, index: Int, value: Float): Boolean {
        val current = latest ?: return false
        val node = current.nodes.find { it.id == id && index in it.params.indices } ?: return false
        if (playing && !delegate.setParam(id, index, value)) return false
        val changed = node.copy(params = node.params.copyOf().also { it[index] = value })
        latest = current.copy(nodes = current.nodes.map { if (it.id == id) changed else it })
        pendingGraph = !playing
        return true
    }

    override fun seek(frame: Long) {
        seekFrame = if (playing && delegate.trySeek(frame)) null else frame
    }

    override fun setGlobalBypass(bypass: Boolean) {
        original = if (playing && delegate.tryBypass(bypass)) null else bypass
    }

    override fun setLoop(start: Long, end: Long): Boolean {
        if (playing && delegate.setLoop(start, end)) {
            loopPending = false
            loopRange = null
        } else {
            loopPending = true
            loopRange = start to end
        }
        return true
    }

    override fun clearLoop(): Boolean {
        if (playing && delegate.clearLoop()) {
            loopPending = false
            loopRange = null
        } else {
            loopPending = true
            loopRange = null
        }
        return true
    }

    private fun flush() {
        seekFrame?.let { if (delegate.trySeek(it)) seekFrame = null }
        original?.let { if (delegate.tryBypass(it)) original = null }
        if (loopPending) {
            val range = loopRange
            val sent = if (range != null) delegate.setLoop(range.first, range.second) else delegate.clearLoop()
            if (sent) {
                loopPending = false
                loopRange = null
            }
        }
    }

    override fun play() {
        if (pendingGraph) {
            delegate.setGraph(checkNotNull(latest))
            pendingGraph = false
        }
        flush()
        delegate.play()
        playing = true
    }

    override fun position(): EnginePosition {
        val requested = seekFrame
        flush()
        return if (requested != null) EnginePosition(requested, false) else delegate.position()
    }

    override fun pause() {
        delegate.pause()
        playing = false
    }

    override fun suspendOutput() {
        delegate.suspendOutput()
        playing = false
    }
}
