package ovh.battistella.sillon.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ovh.battistella.sillon.R

class TrackRadio(
    private val online: () -> Boolean,
    private val draw: suspend (String) -> List<PlayableTrack>,
) {
    enum class Outcome { STARTED, BUSY, NO_TRACK, OFFLINE, EMPTY, FAILED }

    private val _starting = MutableStateFlow(false)
    val starting: StateFlow<Boolean> = _starting.asStateFlow()

    suspend fun start(seed: String?, current: () -> String?, apply: (List<PlayableTrack>) -> Unit): Outcome {
        if (seed == null) return Outcome.NO_TRACK
        if (!_starting.compareAndSet(expect = false, update = true)) return Outcome.BUSY
        try {
            if (!online()) return Outcome.OFFLINE
            val drawn = try {
                draw(seed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return Outcome.FAILED
            }
            val next = upcoming(drawn, setOfNotNull(seed, current()))
            if (next.isEmpty()) return Outcome.EMPTY
            apply(next)
            return Outcome.STARTED
        } finally {
            _starting.value = false
        }
    }

    companion object {
        const val EXTRA_OUTCOME = "radio_outcome"

        fun seed(mediaId: String?, masked: Boolean): String? =
            mediaId?.takeIf { it.isNotBlank() && !masked && BrowseIds.parse(it) == null }

        fun upcoming(drawn: List<PlayableTrack>, exclude: Set<String>): List<PlayableTrack> =
            drawn.filter { it.ratingKey.isNotBlank() && it.ratingKey !in exclude }.distinctBy { it.ratingKey }

        fun replaceUpcoming(player: Player, tracks: List<PlayableTrack>) {
            val next = player.currentMediaItemIndex + 1
            if (next < player.mediaItemCount) player.removeMediaItems(next, player.mediaItemCount)
            player.shuffleModeEnabled = false
            player.addMediaItems(tracks.map(MediaItems::from))
        }

        @StringRes
        fun messageOf(outcome: Outcome): Int? = when (outcome) {
            Outcome.STARTED, Outcome.BUSY -> null
            Outcome.NO_TRACK -> R.string.radio_no_track
            Outcome.OFFLINE -> R.string.radio_offline
            Outcome.EMPTY -> R.string.radio_empty
            Outcome.FAILED -> R.string.radio_failed
        }

        @OptIn(UnstableApi::class)
        fun errorCodeOf(outcome: Outcome): Int = when (outcome) {
            Outcome.STARTED -> SessionResult.RESULT_SUCCESS
            Outcome.BUSY, Outcome.NO_TRACK, Outcome.EMPTY -> SessionError.ERROR_INVALID_STATE
            Outcome.OFFLINE, Outcome.FAILED -> SessionError.ERROR_IO
        }

        fun resultOf(outcome: Outcome): SessionResult =
            SessionResult(errorCodeOf(outcome), Bundle().apply { putString(EXTRA_OUTCOME, outcome.name) })

        fun outcomeOf(result: SessionResult?): Outcome =
            result?.extras?.getString(EXTRA_OUTCOME)
                ?.let { name -> Outcome.entries.firstOrNull { it.name == name } }
                ?: Outcome.FAILED
    }
}
