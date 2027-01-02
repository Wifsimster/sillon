package ovh.battistella.sillon.ui.screens.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import ovh.battistella.sillon.data.rating.RatingSend
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.wear.SleeveWearRepository
import ovh.battistella.sillon.playback.PlaybackConnection
import ovh.battistella.sillon.playback.TrackRadio
import ovh.battistella.sillon.playback.mystery.MysteryLauncher
import ovh.battistella.sillon.playback.mystery.MysteryMask
import ovh.battistella.sillon.playback.mystery.MysterySession
import ovh.battistella.sillon.ui.components.Wear

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val playback: PlaybackConnection,
    private val repository: PlexRepository,
    private val mysterySession: MysterySession,
    private val mysteryLauncher: MysteryLauncher,
    sleeveWear: SleeveWearRepository,
) : ViewModel(), PlayerControls {
    val state = playback.state
    val sides = playback.sideState

    /** Listen together runs on Jellyfin SyncPlay; Plex has no equivalent, so the button is not offered there. */
    val together = repository.isJellyfin.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val wear: StateFlow<Wear?> = combine(sleeveWear.levels, state.map { it.albumKey }.distinctUntilChanged()) { levels, album ->
        Wear.of(levels, album, intensity = PLAYER_WEAR_INTENSITY)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val rating: StateFlow<RatingUi?> = combine(state, playback.ratings, repository.isJellyfin) { now, ratings, jellyfin ->
        val key = now.currentKey?.takeIf { it != MysteryMask.HIDDEN_KEY } ?: return@combine null
        RatingUi(key, ratings.book.starsOf(key, now.serverRating), ratings.book.sendState(key)?.takeIf { it != RatingSend.SENDING }, jellyfin)
    }.distinctUntilChanged().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The page of the artist playing, once the server said which one it is. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val artistKey: StateFlow<String?> = state.map { now -> now.currentKey?.takeIf { it != MysteryMask.HIDDEN_KEY } }
        .distinctUntilChanged()
        .transformLatest { key ->
            emit(null)
            if (key == null) return@transformLatest
            val artist = try {
                repository.artistKeyOf(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (artist != null) emit(artist)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val lyrics: StateFlow<List<String>> = state.map { now -> now.currentKey?.takeIf { it != MysteryMask.HIDDEN_KEY } }
        .distinctUntilChanged()
        .transformLatest { key ->
            emit(emptyList())
            if (key == null) return@transformLatest
            val lines = try {
                repository.lyrics(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return@transformLatest
            }
            if (lines.isNotEmpty()) emit(lines)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val mystery = mysterySession.state
    val mysteryStarting = mysteryLauncher.starting
    val keeping = mysteryLauncher.keeping
    val keep = mysteryLauncher.keep

    private val _startingRadio = MutableStateFlow(false)
    val startingRadio = _startingRadio.asStateFlow()

    private val _radioMessages = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val radioMessages = _radioMessages.asSharedFlow()

    override fun radioFromCurrent() {
        if (state.value.currentKey?.takeIf { it != MysteryMask.HIDDEN_KEY } == null) return
        if (_startingRadio.value) return
        _startingRadio.value = true
        playback.startRadio { outcome ->
            _startingRadio.value = false
            TrackRadio.messageOf(outcome)?.let(_radioMessages::tryEmit)
        }
    }

    override fun reveal() = mysterySession.reveal()
    override fun revealSeen() = mysterySession.markRevealSeen()
    override fun keepSurprise() = mysteryLauncher.keep()
    override fun anotherSurprise() = mysteryLauncher.start()

    override fun flipSide() = playback.flipSide()
    override fun playPause() = playback.playPause()
    override fun next() = playback.next()
    override fun previous() = playback.previous()
    override fun seekTo(positionMs: Long) = playback.seekTo(positionMs)
    override fun toggleShuffle() = playback.toggleShuffle()
    override fun cycleRepeat() = playback.cycleRepeat()

    override fun rate(stars: Int?) {
        val key = rating.value?.key ?: return
        playback.rate(key, stars)
    }

    override fun retryRating() {
        val current = rating.value ?: return
        playback.rate(current.key, current.stars)
    }

    private companion object {
        const val PLAYER_WEAR_INTENSITY = 0.6f
    }
}
