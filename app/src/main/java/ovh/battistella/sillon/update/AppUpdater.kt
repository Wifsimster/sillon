package ovh.battistella.sillon.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.update.Release
import ovh.battistella.sillon.data.update.ReleaseFiles
import ovh.battistella.sillon.data.update.UpdateFeed
import ovh.battistella.sillon.data.update.Versions
import java.io.File
import java.io.IOException

sealed interface AppUpdate {
    sealed interface Found : AppUpdate {
        val release: Release
    }

    data object Idle : AppUpdate
    data object Checking : AppUpdate
    data object UpToDate : AppUpdate
    data object CheckFailed : AppUpdate
    data class Available(override val release: Release) : Found
    data class Downloading(override val release: Release, val progress: Float) : Found
    data class Ready(override val release: Release, val file: File) : Found
    data class Failed(override val release: Release) : Found
}

class AppUpdater(
    private val feed: UpdateFeed,
    private val client: OkHttpClient,
    private val settings: SettingsStore,
    private val dir: File,
    val currentVersion: String,
    fromStore: Boolean,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val enabled: Boolean = Versions.isRelease(currentVersion) && !fromStore

    private val _state = MutableStateFlow<AppUpdate>(AppUpdate.Idle)
    val state = _state.asStateFlow()

    val notice: Flow<AppUpdate.Found?> = combine(_state, settings.dismissedUpdate, settings.updateNotices) { now, dismissed, wanted ->
        (now as? AppUpdate.Found)?.takeIf { wanted && it.release.version != dismissed }
    }

    private val _downloaded = MutableSharedFlow<File>(extraBufferCapacity = 1)
    val downloaded = _downloaded.asSharedFlow()

    private val working = Mutex()
    private var checkedAt: Long? = null

    fun foreground() {
        if (!enabled) return
        scope.launch {
            val last = checkedAt
            if (settings.updateNotices.first() && (last == null || clock() - last >= CHECK_EVERY_MS)) check(manual = false)
        }
    }

    fun checkNow() {
        if (enabled) scope.launch { check(manual = true) }
    }

    fun dismiss() {
        val found = _state.value as? AppUpdate.Found ?: return
        scope.launch { remember(found.release.version) }
    }

    fun download() {
        scope.launch {
            working.withLock {
                val found = _state.value as? AppUpdate.Found ?: return@withLock
                if (found is AppUpdate.Ready) return@withLock
                remember(null)
                fetch(found.release)
            }
        }
    }

    private suspend fun remember(dismissed: String?) {
        try {
            settings.setDismissedUpdate(dismissed)
        } catch (_: IOException) {
        }
    }

    internal suspend fun check(manual: Boolean) = working.withLock {
        val before = _state.value
        if (before is AppUpdate.Ready) return@withLock
        if (manual) _state.value = AppUpdate.Checking
        val latest = try {
            feed.latest()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.value = if (manual && before !is AppUpdate.Found) AppUpdate.CheckFailed else before
            return@withLock
        }
        checkedAt = clock()
        _state.value = if (latest?.installerUrl != null && latest.checksumUrl != null && Versions.isNewer(latest.version, currentVersion)) {
            AppUpdate.Available(latest)
        } else {
            withContext(Dispatchers.IO) { dir.listFiles()?.forEach { it.delete() } }
            AppUpdate.UpToDate
        }
    }

    private suspend fun fetch(release: Release) {
        val target = File(dir, "sillon-${release.version}.apk")
        _state.value = AppUpdate.Downloading(release, 0f)
        _state.value = try {
            val expected = ReleaseFiles.checksum(client, release, UpdateFeed.ANDROID_INSTALLER)
            if (!matches(target, expected)) {
                var shown = 0f
                withContext(Dispatchers.IO) { dir.listFiles()?.forEach { it.delete() } }
                ReleaseFiles.download(client, release, target) { progress ->
                    if (progress - shown >= PROGRESS_STEP) {
                        shown = progress
                        _state.value = AppUpdate.Downloading(release, progress)
                    }
                }
                if (!matches(target, expected)) {
                    target.delete()
                    throw IOException("Checksum mismatch")
                }
            }
            _downloaded.tryEmit(target)
            AppUpdate.Ready(release, target)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppUpdate.Failed(release)
        }
    }

    private suspend fun matches(file: File, expected: String): Boolean =
        withContext(Dispatchers.IO) { file.isFile && ReleaseFiles.sha256(file) == expected }

    companion object {
        const val CHECK_EVERY_MS = 6 * 60 * 60_000L
        const val DIR = "updates"
        private const val PROGRESS_STEP = 0.02f
    }
}
