package ovh.battistella.sillon.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.HeartRating
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.Rating
import androidx.media3.common.StarRating
import androidx.media3.common.ThumbRating
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import ovh.battistella.sillon.activity.ServerActivityWatch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import ovh.battistella.sillon.BuildConfig
import ovh.battistella.sillon.MainActivity
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.continuity.RemotePlaybackState
import ovh.battistella.sillon.data.network.NetworkMonitor
import ovh.battistella.sillon.data.rating.Rater
import ovh.battistella.sillon.data.rating.Stars
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.data.settings.PlaybackStateStore
import ovh.battistella.sillon.data.settings.SavedQueue
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.playback.cache.ListeningCache
import ovh.battistella.sillon.playback.cache.ListeningCacheKeys
import ovh.battistella.sillon.playback.continuity.Continuity
import ovh.battistella.sillon.playback.continuity.ContinuityPlayer
import ovh.battistella.sillon.playback.continuity.ContinuityRequest
import ovh.battistella.sillon.playback.continuity.ContinuityTrigger
import ovh.battistella.sillon.playback.continuity.PublishEvent
import ovh.battistella.sillon.playback.mystery.MysteryMask
import ovh.battistella.sillon.playback.mystery.MysterySession
import ovh.battistella.sillon.playback.mystery.MysteryWatcher
import ovh.battistella.sillon.playback.mystery.toSaved
import ovh.battistella.sillon.sonos.OutputNotice
import ovh.battistella.sillon.sonos.OutputRequest
import ovh.battistella.sillon.sonos.SonosHandover
import ovh.battistella.sillon.sonos.SonosLocks
import ovh.battistella.sillon.sonos.SonosOutput
import ovh.battistella.sillon.sonos.SonosPlayer
import ovh.battistella.sillon.sonos.SonosRefusal
import ovh.battistella.sillon.together.ListenTogether
import java.io.IOException
import javax.inject.Inject

@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {
    @Inject lateinit var libraryTree: MediaLibraryTree
    @Inject lateinit var repository: PlexRepository
    @Inject lateinit var playbackState: PlaybackStateStore
    @Inject lateinit var mystery: MysterySession
    @Inject lateinit var together: ListenTogether
    @Inject lateinit var neverPlayed: NeverPlayedRadio
    @Inject lateinit var sides: SideSession
    @Inject lateinit var listeningCache: ListeningCache
    @Inject lateinit var rater: Rater
    @Inject lateinit var settings: SettingsStore
    @Inject lateinit var sonosOutput: SonosOutput
    @Inject lateinit var activityWatch: ServerActivityWatch
    @Inject lateinit var continuity: Continuity
    @Inject lateinit var network: NetworkMonitor

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var mediaSession: MediaLibrarySession? = null
    private var timelineReporter: TimelineReporter? = null
    private var mysteryWatcher: MysteryWatcher? = null
    private var groupPlayer: ExoGroupPlayer? = null
    private var sidePlayer: SidePlayer? = null
    private var skipper: OneStarSkipper? = null
    @Volatile private var skipOneStar = true
    private var exo: ExoPlayer? = null
    private var sonos: SonosPlayer? = null
    private var sonosReporter: TimelineReporter? = null
    private var sonosHandover: SonosHandover? = null
    private val sonosLocks by lazy { SonosLocks(this) }
    private val heldQueue = HeldQueue()
    private var restoreMissed = false
    private val radio by lazy {
        TrackRadio(online = network::isOnline, draw = { key -> repository.playable(repository.trackRadioTracks(key)) })
    }
    private val sonosLockListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = sonosLocks.hold(playWhenReady)

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refreshButtons()

        override fun onRepeatModeChanged(repeatMode: Int) = refreshButtons()
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        activityWatch.playbackRunning(true)
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val dataSources = listeningCache.dataSourceFactory(DefaultDataSource.Factory(this))
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSources))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exo = player
        sonosHandover = SonosHandover(
            phone = player,
            scope = scope,
            client = sonosOutput.client,
            openAccess = repository::openSonosAccess,
            tracks = repository::sonosTracks,
            refuse = { items -> SonosRefusal.refuses(items, mystery.state.value) },
            togetherActive = { together.state.value.isActive },
            show = sonosOutput::set,
            tell = sonosOutput::tell,
            attach = ::attachSonos,
        )
        scope.launch { runCatching { repository.revokeLeftoverSpeakerToken() } }
        if (BuildConfig.DEBUG) player.addAnalyticsListener(EventLogger("SillonPlayer"))
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = recover(player, error)

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                applyGain(player, mediaItem)
                saveQueue(player)
                refreshButtons()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    heldQueue.release()
                    startQueueSaver(player)
                } else {
                    saveQueue(player)
                }
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason != Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) return
                restoreMissed = false
                heldQueue.queueChanged()
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) = refreshButtons()

            override fun onRepeatModeChanged(repeatMode: Int) = refreshButtons()
        })
        player.addListener(ShuffleKeeper(player))
        player.addListener(continuityListener(player))
        player.addListener(NeverPlayedRefill(player, scope, neverPlayed))
        val oneStar = { item: MediaItem -> rater.state.value.book.isOneStar(item.mediaId, MediaItems.ratingOf(item)) }
        skipper = OneStarSkipper(
            player = player,
            isOneStar = oneStar,
            enabled = { skipOneStar },
            grouped = { together.state.value.isActive },
            holding = { sides.state.value.ended != null || (player.pauseAtEndOfMediaItems && !player.playWhenReady) },
        ).also(player::addListener)
        sides.machine.skipped = { i -> skipOneStar && i < player.mediaItemCount && oneStar(player.getMediaItemAt(i)) }
        timelineReporter = TimelineReporter(player, scope, ::report).also { it.start() }
        groupPlayer = ExoGroupPlayer(player, afterExit = { sidePlayer?.sync() }).also(together::attach)
        mysteryWatcher = MysteryWatcher(player, mystery, scope, together.state.map { it.isActive }).also { it.start() }
        val sidePlayer = SidePlayer(
            base = TogetherPlayer(player, together),
            exo = player,
            grouped = { together.state.value.isActive },
            inGroupMode = { groupPlayer?.inGroupMode == true },
            sides = sides,
            pick = { index, seek -> skipper?.picking(index, seek) ?: seek() },
            describe = { end ->
                getString(R.string.side_end_title, end.ended) to getString(R.string.side_flip_hint, end.next)
            },
            onEndedChanged = {
                refreshButtons()
                scope.launch { runCatching { sides.save() } }
            },
        ).also { sidePlayer = it }
        mediaSession = MediaLibrarySession.Builder(this, sidePlayer, LibraryCallback())
            .setSessionActivity(openAppIntent())
            .build()
        scope.launch(Dispatchers.Main.immediate) {
            together.state.map { it.isActive }.distinctUntilChanged().collect { sidePlayer.sync() }
        }
        scope.launch {
            combine(rater.state, settings.skipOneStar) { ratings, skip -> ratings to skip }.collect { (_, skip) ->
                skipOneStar = skip
                sidePlayer.sync()
                refreshButtons()
            }
        }
        refreshButtons()
        scope.launch {
            sonosOutput.requests.collect { request ->
                when (request) {
                    is OutputRequest.PlayOn -> sonosHandover?.playOn(request.rooms)
                    OutputRequest.BackToPhone -> sonosHandover?.backToPhone(resume = true)
                }
            }
        }
        scope.launch {
            together.state.map { it.isActive }.distinctUntilChanged().collect { active ->
                if (active && sonos != null) {
                    sonosHandover?.backToPhone(resume = false)
                    sonosOutput.tell(OutputNotice.TOGETHER_ON_PHONE)
                }
            }
        }
        scope.launch {
            runCatching { sides.restore() }
            sides.planChanges.collect {
                sidePlayer.sync()
                runCatching { sides.save() }
            }
        }
        continuityBridge = ContinuityBridge(player, sidePlayer)
        watchContinuity()
        watchServer(player)
        restoreQueue(sidePlayer)
    }

    private suspend fun report(report: TimelineReport) {
        val server = report.server ?: runCatching { repository.endpoint() }.getOrNull() ?: return
        repository.reportPlayback(
            server = server,
            ratingKey = report.ratingKey,
            state = report.state,
            timeMs = report.timeMs,
            durationMs = report.durationMs,
            continuing = report.continuing,
        )
    }

    @OptIn(UnstableApi::class)
    private fun attachSonos(player: SonosPlayer?) {
        sonosReporter?.release()
        sonosReporter = null
        sonos?.removeListener(sonosLockListener)
        sonos = player
        if (player != null) {
            heldQueue.release()
            sides.setPlan(null)
            player.addListener(sonosLockListener)
            sonosLocks.hold(player.playWhenReady)
            mediaSession?.player = player
            sonosReporter = TimelineReporter(player, scope, ::report).also { it.start() }
        } else {
            sonosLocks.hold(false)
            sidePlayer?.let { mediaSession?.player = it }
        }
        refreshButtons()
    }

    @OptIn(UnstableApi::class)
    private fun flipButton(): CommandButton = CommandButton.Builder(CommandButton.ICON_SYNC)
        .setDisplayName(getString(R.string.side_flip))
        .setCustomIconResId(R.drawable.ic_side_flip)
        .setSessionCommand(SessionCommand(SideSession.ACTION_FLIP, Bundle.EMPTY))
        .build()

    @OptIn(UnstableApi::class)
    private fun refreshButtons() {
        val session = mediaSession ?: return
        val item = session.player.currentMediaItem
        val buttons = when {
            sides.state.value.ended != null -> listOf(flipButton())
            item == null || item.mediaId.isBlank() -> emptyList()
            MysteryMask.isMasked(item) -> listOf(repeatButton(session.player.repeatMode))
            else -> {
                val rating = rater.state.value.book.ratingOf(item.mediaId, MediaItems.ratingOf(item))
                listOfNotNull(
                    radioButton().takeIf { TrackRadio.seed(item.mediaId, masked = false) != null },
                    repeatButton(session.player.repeatMode),
                    loveButton(Stars.of(rating) == Stars.MAX),
                )
            }
        }
        session.setCustomLayout(buttons)
    }

    @OptIn(UnstableApi::class)
    private fun repeatButton(mode: Int): CommandButton {
        val (icon, drawable, label) = when (mode) {
            Player.REPEAT_MODE_ALL -> Triple(CommandButton.ICON_REPEAT_ALL, R.drawable.ic_auto_repeat, R.string.auto_repeat_all)
            Player.REPEAT_MODE_ONE -> Triple(CommandButton.ICON_REPEAT_ONE, R.drawable.ic_auto_repeat_one, R.string.auto_repeat_one)
            else -> Triple(CommandButton.ICON_REPEAT_OFF, R.drawable.ic_auto_repeat_off, R.string.auto_repeat_off)
        }
        return CommandButton.Builder(icon)
            .setDisplayName(getString(label))
            .setCustomIconResId(drawable)
            .setSessionCommand(SessionCommand(PlaybackConnection.ACTION_REPEAT, Bundle.EMPTY))
            .build()
    }

    @OptIn(UnstableApi::class)
    private fun radioButton(): CommandButton = CommandButton.Builder(CommandButton.ICON_RADIO)
        .setDisplayName(getString(R.string.auto_radio))
        .setCustomIconResId(R.drawable.ic_auto_radio)
        .setSessionCommand(SessionCommand(PlaybackConnection.ACTION_RADIO, Bundle.EMPTY))
        .build()

    @OptIn(UnstableApi::class)
    private fun startRadio(session: MediaSession, controller: MediaSession.ControllerInfo): ListenableFuture<SessionResult> =
        scope.future {
            val item = session.player.currentMediaItem
            val outcome = radio.start(
                seed = TrackRadio.seed(item?.mediaId, MysteryMask.isMasked(item)),
                current = { session.player.currentMediaItem?.mediaId },
                apply = { tracks ->
                    sides.setPlan(null)
                    TrackRadio.replaceUpcoming(session.player, tracks)
                },
            )
            val message = TrackRadio.messageOf(outcome)
            if (message != null && controller.packageName != packageName) {
                val target = session.mediaNotificationControllerInfo ?: controller
                session.sendError(target, SessionError(TrackRadio.errorCodeOf(outcome), getString(message)))
            }
            TrackRadio.resultOf(outcome)
        }

    @OptIn(UnstableApi::class)
    private fun loveButton(rated: Boolean): CommandButton =
        CommandButton.Builder(if (rated) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(getString(if (rated) R.string.rating_love_undo else R.string.rating_love))
            .setCustomIconResId(if (rated) R.drawable.ic_auto_love_filled else R.drawable.ic_auto_love)
            .setSessionCommand(SessionCommand(PlaybackConnection.ACTION_LOVE, Bundle.EMPTY))
            .build()

    private fun rate(key: String, stars: Int?) {
        rater.rate(key, stars)
        val player = mediaSession?.player ?: return
        if (stars == 1 && key == player.currentMediaItem?.mediaId) {
            OneStarSkip.moveOn(speaker = sonos, skipCurrent = { skipper?.skipCurrent() })
        }
    }

    private fun applyGain(player: Player, item: MediaItem?) {
        val gain = item?.mediaMetadata?.extras
            ?.takeIf { it.containsKey(MediaItems.EXTRA_GAIN_DB) }
            ?.getFloat(MediaItems.EXTRA_GAIN_DB)
        player.volume = MediaItems.volumeFor(gain)
        if (BuildConfig.DEBUG) Log.d(TAG, "gain ${item?.mediaId}: $gain dB -> volume ${player.volume}")
    }

    private var queueSaver: Job? = null

    private fun startQueueSaver(player: Player) {
        if (queueSaver?.isActive == true) return
        queueSaver = scope.launch {
            while (player.isPlaying) {
                delay(QUEUE_SAVE_INTERVAL_MS)
                saveQueue(player)
                publish(player, PublishEvent.TICK)
            }
        }
    }

    private var saving: Job? = null

    private fun saveQueue(player: Player) {
        val queue = queueOf(player) ?: return
        val previous = saving
        saving = scope.launch(Dispatchers.IO) {
            previous?.join()
            runCatching { playbackState.save(queue) }
        }
    }

    private fun queueOf(player: Player): SavedQueue? {
        val current = player.currentMediaItem
        val held = heldQueue.from(current?.mediaId, player.currentPosition.coerceAtLeast(0)) ?: return snapshot(player)
        if (current == null || held.index == heldQueue.full?.index) return held
        return held.copy(
            title = current.mediaMetadata.title?.toString().orEmpty(),
            artist = current.mediaMetadata.artist?.toString().orEmpty(),
        )
    }

    private fun snapshot(player: Player): SavedQueue? {
        if (player.mediaItemCount == 0) return null
        val window = QueueRestore.window(player.currentMediaItemIndex, player.mediaItemCount, MAX_SAVED_TRACKS)
        val named = window.map { it to player.getMediaItemAt(it).mediaId }.filter { (_, key) -> key.isNotBlank() }
        val keys = named.map { (_, key) -> key }
        if (keys.isEmpty()) return null
        val current = player.currentMediaItem
        return SavedQueue(
            keys = keys,
            index = named.count { (index, _) -> index < player.currentMediaItemIndex }.coerceAtMost(keys.lastIndex),
            positionMs = player.currentPosition.coerceAtLeast(0),
            title = current?.mediaMetadata?.title?.toString().orEmpty(),
            artist = current?.mediaMetadata?.artist?.toString().orEmpty(),
            mystery = mystery.state.value?.takeIf { m -> keys.any(m::contains) }?.toSaved(),
        )
    }

    private fun restoreWanted(player: Player): Boolean =
        QueueRestore.wanted(player.mediaItemCount, together.state.value.isActive, sonos != null)

    private fun restoreQueue(player: Player) {
        if (!restoreWanted(player)) return
        scope.launch {
            continuityBridge?.let { continuity.coordinator.check(ContinuityTrigger.OPEN, it) }
            restoreSaved(player)
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun restoreSaved(player: Player) {
        if (!restoreWanted(player)) return
        val saved = playbackState.load() ?: return
        val restored = runCatching { libraryTree.resumption(saved) { restoreWanted(player) } }
            .onFailure { Log.w(TAG, "queue restore failed", it) }
            .getOrNull()
        val applies = QueueRestore.applies(
            restored = restored?.mediaItems?.size ?: 0,
            queued = player.mediaItemCount,
            grouped = together.state.value.isActive,
            onSpeaker = sonos != null,
        )
        restoreMissed = !applies && restoreWanted(player)
        if (restored != null && applies) place(saved, restored, player)
    }

    @OptIn(UnstableApi::class)
    private fun place(saved: SavedQueue, restored: MediaItemsWithStartPosition, player: Player) {
        heldQueue.place(saved, restored.mediaItems.map { it.mediaId }, restored.startIndex) {
            player.setMediaItems(restored.mediaItems, restored.startIndex, restored.startPositionMs)
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun completeRestore(bridge: ContinuityBridge, player: Player) {
        if (restoreMissed) {
            restoreSaved(player)
            return
        }
        if (bridge.isBusy()) return
        if (heldQueue.full == null) return
        val held = queueOf(player) ?: return
        val restored = runCatching { libraryTree.resumption(held) { !bridge.isBusy() } }
            .onFailure { Log.w(TAG, "queue completion failed", it) }
            .getOrNull() ?: return
        if (bridge.isBusy() || heldQueue.full == null || restored.mediaItems.size <= player.mediaItemCount) return
        place(held, restored, player)
    }

    private fun watchServer(player: ExoPlayer) {
        scope.launch {
            var known: String? = null
            repository.session.map { (it as? Session.Ready)?.server?.machineId }.distinctUntilChanged().collect { server ->
                val left = known != null && known != server
                known = server
                if (left) runCatching { leaveServer(player) }.onFailure { Log.w(TAG, "leaving the server failed", it) }
            }
        }
    }

    private suspend fun leaveServer(player: ExoPlayer) {
        continuity.publisher.reset()
        continuity.dismiss()
        if (together.state.value.isActive) together.leave()
        if (sonos != null) {
            runCatching { sonosHandover?.backToPhone(resume = false) }.onFailure { Log.w(TAG, "leaving the speaker failed", it) }
        }
        neverPlayed.stop()
        sides.setPlan(null)
        restoreMissed = false
        heldQueue.release()
        player.pause()
        player.clearMediaItems()
        player.stop()
        saving?.join()
        playbackState.clear()
    }

    private var continuityBridge: ContinuityBridge? = null

    private fun continuityListener(player: Player) = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED && !player.playWhenReady) return
            publish(player, PublishEvent.TRANSITION)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                continuity.coordinator.accepted()
                publish(player, PublishEvent.PLAY)
            } else if (!player.playWhenReady) {
                publish(player, PublishEvent.PAUSE, playing = false)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) publish(player, PublishEvent.STOP, playing = false)
        }
    }

    private fun publish(player: Player, event: PublishEvent, playing: Boolean = player.playWhenReady) {
        if (together.state.value.isActive || sonos != null) return
        continuity.publisher.publish(event, queueOf(player), playing)
    }

    private fun watchContinuity() {
        scope.launch {
            continuity.requests.collect { request ->
                val bridge = continuityBridge ?: return@collect
                when (request) {
                    ContinuityRequest.FOREGROUND -> {
                        continuity.coordinator.check(ContinuityTrigger.FOREGROUND, bridge)
                        sidePlayer?.let { completeRestore(bridge, it) }
                    }
                    ContinuityRequest.CANCEL -> continuity.coordinator.cancel(bridge)
                }
            }
        }
        scope.launch {
            continuity.online.distinctUntilChanged().drop(1).collect { online ->
                val bridge = continuityBridge ?: return@collect
                if (!online) return@collect
                continuity.coordinator.check(ContinuityTrigger.RECONNECT, bridge)
                sidePlayer?.let { completeRestore(bridge, it) }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun continuedResumption(session: Player): MediaItemsWithStartPosition {
        continuityBridge?.let { continuity.coordinator.check(ContinuityTrigger.AUTO, it) }
        if (session.mediaItemCount > 0) {
            val items = (0 until session.mediaItemCount).map(session::getMediaItemAt)
            return MediaItemsWithStartPosition(items, session.currentMediaItemIndex, session.currentPosition)
        }
        return libraryTree.resumption()
    }

    private inner class ContinuityBridge(private val phone: Player, private val session: Player) : ContinuityPlayer {
        override fun isBusy(): Boolean =
            isPlaying(session) || isPlaying(phone) || together.state.value.isActive || sonos != null

        private fun isPlaying(player: Player): Boolean =
            player.playWhenReady && player.playbackState != Player.STATE_ENDED

        override fun current(): SavedQueue? = queueOf(phone)

        override suspend fun saved(): SavedQueue? = runCatching { playbackState.load() }.getOrNull()

        @OptIn(UnstableApi::class)
        override suspend fun adopt(remote: RemotePlaybackState): Boolean {
            val restored = runCatching { libraryTree.remoteResumption(remote) { !isBusy() } }
                .onFailure { Log.w(TAG, "continuity adopt failed", it) }
                .getOrNull() ?: return false
            if (restored.mediaItems.isEmpty() || isBusy()) return false
            val plan = runCatching { libraryTree.sidePlanOf(restored.mediaItems) }.getOrNull()
            if (isBusy()) return false
            sides.setPlan(plan)
            session.pause()
            restoreMissed = false
            place(remote.toSavedQueue(), restored, session)
            return true
        }

        @OptIn(UnstableApi::class)
        override suspend fun restore(queue: SavedQueue?) {
            if (queue == null) {
                sides.setPlan(null)
                session.clearMediaItems()
                return
            }
            val restored = runCatching { libraryTree.resumption(queue) { !isBusy() } }
                .onFailure { Log.w(TAG, "continuity undo failed", it) }
                .getOrNull() ?: return
            if (isBusy()) return
            sides.setPlan(runCatching { libraryTree.sidePlanOf(restored.mediaItems) }.getOrNull())
            if (restored.mediaItems.isEmpty()) {
                session.clearMediaItems()
            } else {
                session.pause()
                place(queue, restored, session)
            }
        }
    }

    private fun grantArtwork(browser: MediaSession.ControllerInfo, items: List<MediaItem>) {
        val uris = items.mapNotNull { it.mediaMetadata.artworkUri }
        runCatching { ArtworkProvider.grant(this, browser.packageName, uris) }
            .onFailure { Log.w(TAG, "artwork grant to ${browser.packageName} failed", it) }
    }

    private fun grantSleeve(browser: MediaSession.ControllerInfo) {
        runCatching { ArtworkProvider.grant(this, browser.packageName, listOf(ArtworkProvider.SLEEVE_URI)) }
            .onFailure { Log.w(TAG, "sleeve grant to ${browser.packageName} failed", it) }
    }

    private val recovery = SourceRecovery()

    @OptIn(UnstableApi::class)
    private fun recover(player: Player, error: PlaybackException) {
        val item = player.currentMediaItem ?: return
        val uri = item.localConfiguration?.uri?.toString() ?: return
        val action = recovery.decide(item.mediaId, uri, error.errorCode, SystemClock.elapsedRealtime())
        Log.w(TAG, "playback error ${error.errorCodeName} on ${item.mediaId}: $action", error)
        if (action == SourceRecovery.Action.GIVE_UP) return
        val index = player.currentMediaItemIndex
        scope.launch {
            val fresh = runCatching {
                val track = repository.metadata(item.mediaId) ?: return@runCatching null
                when (action) {
                    SourceRecovery.Action.REFRESH -> repository.playable(listOf(track)).firstOrNull()
                        ?.let { MediaItems.withStreamOf(item, MediaItems.from(it)) }
                    else -> repository.streamUrl(repository.endpoint(), track)?.let { original ->
                        val cacheKey = runCatching { ListeningCacheKeys.track(repository.currentServerId(), item.mediaId) }.getOrNull()
                        item.buildUpon().setUri(original).setMimeType(null).setCustomCacheKey(cacheKey).build()
                    }
                }
            }.onFailure { Log.w(TAG, "recovery of ${item.mediaId} failed", it) }.getOrNull() ?: return@launch
            if (player.currentMediaItem?.mediaId != item.mediaId || player.currentMediaItemIndex != index) return@launch
            if (sonos != null) return@launch
            SourceRecovery.resume(player, index, fresh)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        activityWatch.playbackRunning(false)
        exo?.let { publish(it, PublishEvent.STOP, playing = false) }
        continuityBridge = null
        mediaSession?.player?.let { player ->
            queueOf(player)?.let { queue -> runBlocking { runCatching { playbackState.save(queue) } } }
        }
        timelineReporter?.release()
        timelineReporter = null
        mysteryWatcher?.release()
        mysteryWatcher = null
        groupPlayer?.let(together::detach)
        groupPlayer = null
        sidePlayer = null
        skipper = null
        sonosHandover?.let { handover -> runBlocking { withTimeoutOrNull(ACCESS_CLOSE_MS) { handover.release() } } }
        sonosHandover = null
        sonosLocks.hold(false)
        scope.cancel()
        mediaSession?.release()
        exo?.release()
        exo = null
        mediaSession = null
        super.onDestroy()
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this,
            SESSION_ACTIVITY_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    @OptIn(UnstableApi::class)
    private fun isTrustedRater(session: MediaSession, controller: MediaSession.ControllerInfo): Boolean =
        libraryTree.isCallerTrusted(controller) ||
            session.isMediaNotificationController(controller) ||
            session.isAutoCompanionController(controller) ||
            session.isAutomotiveController(controller)

    private inner class LibraryCallback : MediaLibrarySession.Callback {
        @OptIn(UnstableApi::class)
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            if (session.isAutoCompanionController(controller) || session.isAutomotiveController(controller)) {
                continuityBridge?.let { bridge -> scope.launch { continuity.coordinator.check(ContinuityTrigger.AUTO, bridge) } }
            }
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(RatingGate.commands(isTrustedRater(session, controller)))
                .build()
        }

        @OptIn(UnstableApi::class)
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val current = session.player.currentMediaItem
            val trusted = isTrustedRater(session, controller)
            when (customCommand.customAction) {
                SideSession.ACTION_FLIP -> sidePlayer?.flip()
                PlaybackConnection.ACTION_REPEAT -> session.player.repeatMode = RepeatCycle.next(session.player.repeatMode)
                PlaybackConnection.ACTION_RADIO -> return startRadio(session, controller)
                PlaybackConnection.ACTION_RATE -> {
                    val key = when (val verdict = RatingGate.check(trusted, args.getString(PlaybackConnection.RATE_KEY), current)) {
                        is RatingGate.Verdict.Rate -> verdict.key
                        is RatingGate.Verdict.Refuse -> return Futures.immediateFuture(SessionResult(verdict.error))
                    }
                    rate(key, args.getInt(PlaybackConnection.RATE_STARS).takeIf { it in 1..Stars.MAX })
                }
                PlaybackConnection.ACTION_LOVE, PlaybackConnection.ACTION_DISLIKE -> {
                    val key = when (val verdict = RatingGate.check(trusted, null, current)) {
                        is RatingGate.Verdict.Rate -> verdict.key
                        is RatingGate.Verdict.Refuse -> return Futures.immediateFuture(SessionResult(verdict.error))
                    }
                    val stars = if (customCommand.customAction == PlaybackConnection.ACTION_DISLIKE) {
                        1
                    } else {
                        val loved = Stars.isFiveStars(rater.state.value.book.ratingOf(key, MediaItems.ratingOf(current)))
                        if (loved) null else Stars.MAX
                    }
                    rate(key, stars)
                }
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        @OptIn(UnstableApi::class)
        override fun onSetRating(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            rating: Rating,
        ): ListenableFuture<SessionResult> {
            val key = when (val verdict = RatingGate.check(isTrustedRater(session, controller), null, session.player.currentMediaItem)) {
                is RatingGate.Verdict.Rate -> verdict.key
                is RatingGate.Verdict.Refuse -> return Futures.immediateFuture(SessionResult(verdict.error))
            }
            val stars = when (rating) {
                is StarRating -> if (rating.isRated) Math.round(rating.starRating * Stars.MAX / rating.maxStars).coerceIn(1, Stars.MAX) else null
                is HeartRating -> if (rating.isRated && rating.isHeart) Stars.MAX else null
                is ThumbRating -> if (!rating.isRated) null else if (rating.isThumbsUp) Stars.MAX else 1
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            rate(key, stars)
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        @OptIn(UnstableApi::class)
        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future(Dispatchers.IO) {
            when {
                !libraryTree.isCallerTrusted(browser) -> {
                    Log.w(TAG, "browse root denied to ${browser.packageName}")
                    LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
                }
                params?.isRecent == true -> libraryTree.recentRoot()
                    .also { grantSleeve(browser) }
                    ?.let { LibraryResult.ofItem(it, libraryTree.rootParams()) }
                    ?: LibraryResult.ofError(SessionError.ERROR_NOT_SUPPORTED)
                else -> LibraryResult.ofItem(libraryTree.root(), libraryTree.rootParams())
                    .also { grantSleeve(browser) }
            }
        }

        @OptIn(UnstableApi::class)
        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String,
        ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
            if (!libraryTree.isCallerTrusted(browser)) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            runCatching { libraryTree.item(mediaId) }.fold(
                onSuccess = { item ->
                    item?.let { grantArtwork(browser, listOf(it)) }
                    item?.let { LibraryResult.ofItem(it, null) }
                        ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                },
                onFailure = {
                    Log.w(TAG, "onGetItem failed", it)
                    LibraryResult.ofError(SessionError.ERROR_IO)
                },
            )
        }

        @OptIn(UnstableApi::class)
        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            if (!libraryTree.isCallerTrusted(browser)) {
                return@future LibraryResult.ofItemList(ImmutableList.of<MediaItem>(), null)
            }
            runCatching { libraryTree.children(parentId, page, pageSize) }.fold(
                onSuccess = {
                    grantArtwork(browser, it)
                    LibraryResult.ofItemList(ImmutableList.copyOf(it), null)
                },
                onFailure = {
                    Log.w(TAG, "onGetChildren failed", it)
                    LibraryResult.ofError(SessionError.ERROR_IO)
                },
            )
        }

        @OptIn(UnstableApi::class)
        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> = scope.future {
            if (!libraryTree.isCallerTrusted(browser)) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            val found = runCatching { libraryTree.search(query) }.getOrElse {
                Log.w(TAG, "onSearch failed", it)
                emptyList()
            }
            session.notifySearchResultChanged(browser, query, found.size, params)
            LibraryResult.ofVoid()
        }

        @OptIn(UnstableApi::class)
        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
            if (!libraryTree.isCallerTrusted(browser)) {
                return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
            }
            runCatching { libraryTree.search(query) }.fold(
                onSuccess = { all ->
                    val items = if (pageSize <= 0 || pageSize == Int.MAX_VALUE) all else all.drop(page * pageSize).take(pageSize)
                    grantArtwork(browser, items)
                    LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
                },
                onFailure = {
                    Log.w(TAG, "onGetSearchResult failed", it)
                    LibraryResult.ofError(SessionError.ERROR_IO)
                },
            )
        }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = scope.future {
            runCatching { libraryTree.resolveEach(mediaItems) }.getOrElse {
                Log.w(TAG, "onAddMediaItems failed", it)
                emptyList()
            }
        }

        @OptIn(UnstableApi::class)
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaItemsWithStartPosition> = scope.future {
            runCatching { continuedResumption(mediaSession.player) }.getOrElse {
                Log.w(TAG, "onPlaybackResumption failed", it)
                MediaItemsWithStartPosition(emptyList(), 0, 0L)
            }
        }

        @OptIn(UnstableApi::class)
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaItemsWithStartPosition> = scope.future {
            val resolved = runCatching { libraryTree.resolve(mediaItems, startIndex, startPositionMs) }
                .onFailure { Log.w(TAG, "onSetMediaItems failed", it) }
                .getOrThrow()
            if (resolved.mediaItems.isEmpty() && mediaItems.isNotEmpty()) throw IOException("Nothing to play")
            resolved
        }
    }

    private companion object {
        const val TAG = "SillonAuto"
        const val SESSION_ACTIVITY_REQUEST_CODE = 3_001
        const val QUEUE_SAVE_INTERVAL_MS = 15_000L
        const val MAX_SAVED_TRACKS = 500
        const val ACCESS_CLOSE_MS = 2_000L
    }
}
