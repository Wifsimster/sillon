package ovh.battistella.sillon.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import kotlin.random.Random

@OptIn(UnstableApi::class)
class ShuffleKeeper(
    private val player: ExoPlayer,
    private val random: Random = Random.Default,
) : Player.Listener {
    private var windows: List<Any> = emptyList()
    private var order: List<Any> = emptyList()

    override fun onTimelineChanged(timeline: Timeline, reason: Int) = keep()

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = keep()

    private fun keep() {
        if (!player.shuffleModeEnabled) {
            windows = emptyList()
            order = emptyList()
            return
        }
        val timeline = player.currentTimeline
        val window = Timeline.Window()
        val uids = List(timeline.windowCount) { timeline.getWindow(it, window).uid }
        order = next(windows, order, uids, player.currentMediaItemIndex) { it.shuffled(random) }
        windows = uids
        val indexOf = uids.withIndex().associate { (index, uid) -> uid to index }
        val wanted = order.map(indexOf::getValue)
        if (wanted == playOrder(timeline)) return
        player.setShuffleOrder(DefaultShuffleOrder(wanted.toIntArray(), random.nextLong()))
    }

    private fun playOrder(timeline: Timeline): List<Int> {
        if (timeline.isEmpty) return emptyList()
        return generateSequence(timeline.getFirstWindowIndex(true)) { index ->
            timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true).takeIf { it != C.INDEX_UNSET }
        }.take(timeline.windowCount).toList()
    }

    companion object {
        fun <T> next(
            before: List<T>,
            order: List<T>,
            now: List<T>,
            currentIndex: Int,
            shuffle: (List<T>) -> List<T>,
        ): List<T> {
            val current = now.getOrNull(currentIndex) ?: return shuffle(now)
            val present = now.toSet()
            val renamed = if (before.size == now.size && before.any { it in present }) before.zip(now).toMap() else emptyMap()
            val kept = order.mapNotNull { uid -> if (uid in present) uid else renamed[uid] }.filter { it in present }.distinct()
            if (current !in kept) return listOf(current) + shuffle(now - current)
            val added = now - kept.toSet()
            if (added.isEmpty()) return kept
            val follows = now.subList(currentIndex + 1, now.size).takeWhile { it in added }
            val upNext = kept.indexOf(current) + 1
            return if (follows.size == added.size) {
                kept.take(upNext) + follows + kept.drop(upNext)
            } else {
                kept + shuffle(added)
            }
        }
    }
}
