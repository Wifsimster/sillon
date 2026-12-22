package ovh.battistella.sillon.playback

import ovh.battistella.sillon.data.settings.SavedQueue

object QueueRestore {
    fun wanted(queued: Int, grouped: Boolean, onSpeaker: Boolean): Boolean =
        queued == 0 && !grouped && !onSpeaker

    fun applies(restored: Int, queued: Int, grouped: Boolean, onSpeaker: Boolean): Boolean =
        restored > 0 && wanted(queued, grouped, onSpeaker)

    fun window(index: Int, size: Int, max: Int): IntRange {
        if (size <= max) return 0 until size
        val start = (index - max / PAST_SHARE).coerceIn(0, size - max)
        return start until start + max
    }

    private const val PAST_SHARE = 5
}

class HeldQueue {
    @Volatile var full: SavedQueue? = null
        private set
    private var shown: String? = null
    private var placing = false

    fun place(saved: SavedQueue, restored: List<String>, startIndex: Int, set: () -> Unit) {
        val present = restored.toSet()
        full = saved.takeIf { restored.isNotEmpty() && it.keys.any { key -> key !in present } }
        shown = restored.getOrNull(startIndex)
        placing = true
        try {
            set()
        } finally {
            placing = false
        }
    }

    fun queueChanged() {
        if (!placing) release()
    }

    fun release() {
        full = null
        shown = null
    }

    fun from(current: String?, positionMs: Long): SavedQueue? {
        val saved = full ?: return null
        if (current == null) return saved
        if (current == saved.keys.getOrNull(saved.index)) return saved.copy(positionMs = positionMs)
        val index = saved.keys.indexOf(current)
        return if (current == shown || index < 0) saved else saved.copy(index = index, positionMs = positionMs)
    }
}
