package ovh.battistella.sillon.download

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import com.google.common.util.concurrent.Futures
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ovh.battistella.sillon.data.local.DownloadDao
import ovh.battistella.sillon.data.local.DownloadEntity
import ovh.battistella.sillon.data.local.DownloadState
import ovh.battistella.sillon.data.plex.PlexHttpException
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.repository.PlexRepository
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class DownloadWorkerTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val dao = FakeDao()
    private val served = mutableListOf<String>()
    private var broken: Set<String> = emptySet()
    private var reachable = true
    private var onServed: suspend (String) -> Unit = {}

    private val repository = mockk<PlexRepository> {
        coEvery { endpoint() } returns ServerEndpoint("https://home.test", "token")
        coEvery { currentServerId() } returns "home"
        every { streamUrl(any(), any<String>()) } answers { "https://home.test${secondArg<String>()}" }
        every { artworkUrl(any(), any(), any()) } returns null
        coEvery { metadata(any()) } answers {
            if (reachable) PlexMetadata(ratingKey = firstArg()) else throw IOException("no route")
        }
    }
    private val client = OkHttpClient.Builder().addInterceptor { chain ->
        val key = chain.request().url.pathSegments.last().substringBefore('.')
        served += key
        if (!reachable || key in broken) throw IOException("cut")
        runBlocking { onServed(key) }
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
            .code(if (key == "gone") 404 else 200).message("").body("music".toResponseBody()).build()
    }.build()

    private fun row(key: String, server: String = "home") = DownloadEntity(
        serverId = server, ratingKey = key, title = key, artist = null, album = null, albumKey = null, albumArtist = null,
        trackNumber = null, discNumber = null, durationMs = null, partKey = "/parts/$key.flac", thumb = null, state = DownloadState.QUEUED,
    )

    private fun work(attempt: Int = 0): Result = runBlocking {
        val params = mockk<WorkerParameters>(relaxed = true) {
            every { runAttemptCount } returns attempt
            every { foregroundUpdater } returns ForegroundUpdater { _, _, _ -> Futures.immediateVoidFuture() }
        }
        DownloadWorker(context, params, dao, repository, client).doWork()
    }

    private fun state(key: String, server: String = "home") = dao.rows.value.first { it.serverId == server && it.ratingKey == key }.state

    @Test
    fun `the other server's downloads wait for it to come back`() {
        dao.rows.value = listOf(row("away", server = "holiday"), row("a"))

        assertEquals(Result.success(), work())

        assertEquals(DownloadState.DONE, state("a"))
        assertEquals(DownloadState.QUEUED, state("away", server = "holiday"))
    }

    @Test
    fun `a track that keeps breaking doesn't hold back the ones after it`() {
        broken = setOf("bad")
        dao.rows.value = listOf(row("bad"), row("gone"), row("good"))

        assertEquals(Result.success(), work())

        assertEquals(DownloadState.FAILED, state("bad"))
        assertEquals(DownloadState.FAILED, state("gone"))
        assertEquals(DownloadState.DONE, state("good"))
        assertEquals(3, served.count { it == "bad" })
    }

    @Test
    fun `with the server out of reach the queue waits, then shows as failed`() {
        reachable = false
        dao.rows.value = listOf(row("a"), row("b"))

        assertEquals(Result.retry(), work())
        assertEquals(listOf(DownloadState.QUEUED, DownloadState.QUEUED), listOf(state("a"), state("b")))

        assertEquals(Result.failure(), work(attempt = 5))
        assertEquals(listOf(DownloadState.FAILED, DownloadState.FAILED), listOf(state("a"), state("b")))
    }

    @Test
    fun `a download removed on its way leaves no file behind`() {
        dao.rows.value = listOf(row("a"))
        onServed = { dao.delete("home", listOf(it)) }

        assertEquals(Result.success(), work())

        assertTrue(dao.rows.value.isEmpty())
        assertFalse(DownloadFiles.target(context, "home", "a", "/parts/a.flac").exists())
        assertFalse(DownloadFiles.partFile(context, "home", "a").exists())
    }

    @Test
    fun `a server that refuses the question still answers`() {
        broken = setOf("bad")
        coEvery { repository.metadata("bad") } throws PlexHttpException(500, "Server error")
        dao.rows.value = listOf(row("bad"), row("good"))

        assertEquals(Result.success(), work())

        assertEquals(DownloadState.DONE, state("good"))
    }
}

private class FakeDao : DownloadDao {
    val rows = MutableStateFlow<List<DownloadEntity>>(emptyList())

    private val waiting = setOf(DownloadState.QUEUED, DownloadState.DOWNLOADING)

    private fun change(where: (DownloadEntity) -> Boolean, to: (DownloadEntity) -> DownloadEntity) =
        rows.update { all -> all.map { if (where(it)) to(it) else it } }

    override fun observe(serverId: String): Flow<List<DownloadEntity>> = rows.map { all -> all.filter { it.serverId == serverId } }

    override suspend fun get(serverId: String, keys: List<String>) = rows.value.filter { it.serverId == serverId && it.ratingKey in keys }

    override suspend fun album(serverId: String, albumKey: String) = rows.value.filter { it.serverId == serverId && it.albumKey == albumKey }

    override suspend fun next() = rows.value.firstOrNull { it.state in waiting }

    override suspend fun nextOf(serverId: String) = rows.value.firstOrNull { it.serverId == serverId && it.state in waiting }

    override suspend fun all() = rows.value

    override suspend fun insert(downloads: List<DownloadEntity>) = rows.update { it + downloads }

    override suspend fun setState(serverId: String, ratingKey: String, state: DownloadState, progress: Int) =
        change({ it.serverId == serverId && it.ratingKey == ratingKey }) { it.copy(state = state, progress = progress) }

    override suspend fun complete(serverId: String, ratingKey: String, filePath: String, sizeBytes: Long, artworkPath: String?) =
        change({ it.serverId == serverId && it.ratingKey == ratingKey }) {
            it.copy(state = DownloadState.DONE, filePath = filePath, sizeBytes = sizeBytes, artworkPath = artworkPath)
        }

    override suspend fun retryFailed() = change({ it.state == DownloadState.FAILED }) { it.copy(state = DownloadState.QUEUED) }

    override suspend fun retryFailed(serverId: String, keys: List<String>) =
        change({ it.serverId == serverId && it.ratingKey in keys && it.state == DownloadState.FAILED }) { it.copy(state = DownloadState.QUEUED) }

    override suspend fun giveUp(serverId: String) =
        change({ it.serverId == serverId && it.state in waiting }) { it.copy(state = DownloadState.FAILED) }

    override suspend fun delete(serverId: String, keys: List<String>) =
        rows.update { all -> all.filterNot { it.serverId == serverId && it.ratingKey in keys } }
}
