package ovh.battistella.sillon.update

import android.app.Application
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ovh.battistella.sillon.data.settings.SettingsStore
import ovh.battistella.sillon.data.storage.AppStorage
import ovh.battistella.sillon.data.update.UpdateFeed
import ovh.battistella.sillon.ui.screens.update.installIntent
import ovh.battistella.sillon.ui.share.CardFiles
import java.io.File
import java.io.IOException
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AppUpdaterTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val settingsDir = File(context.cacheDir, "settings-${System.nanoTime()}")
    private val settings = SettingsStore(
        object : AppStorage {
            override fun preferences(name: String) =
                PreferenceDataStoreFactory.create(scope = storeScope) { File(settingsDir, "$name.preferences_pb") }
            override val privateDir = settingsDir
            override val filesDir = settingsDir
        },
    )
    private val dir = File(context.cacheDir, AppUpdater.DIR)
    private val apk = ByteArray(300_000) { (it % 251).toByte() }
    private var checksum = MessageDigest.getInstance("SHA-256").digest(apk).joinToString("") { "%02x".format(it) }
    private var published = "1.51.0"
    private var online = true
    private var now = 0L

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                !online -> MockResponse().setResponseCode(503)
                request.path == "/repo/releases/latest" -> MockResponse().setBody(release())
                request.path == "/app-release.apk" -> MockResponse().setBody(Buffer().write(apk))
                request.path == "/SHA256SUMS.txt" -> MockResponse().setBody("$checksum  app-release.apk\n")
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()
    }

    @After
    fun tearDown() {
        scope.cancel()
        storeScope.cancel()
        server.shutdown()
        dir.deleteRecursively()
    }

    private fun release() =
        """{"tag_name":"v$published","body":"","html_url":"https://example.org/v$published","assets":[
          {"name":"app-release.apk","browser_download_url":"${server.url("/app-release.apk")}","size":${apk.size}},
          {"name":"SHA256SUMS.txt","browser_download_url":"${server.url("/SHA256SUMS.txt")}","size":89}]}"""

    private fun updater(current: String = "1.50.0", fromStore: Boolean = false) = AppUpdater(
        feed = UpdateFeed(OkHttpClient(), UpdateFeed.ANDROID_INSTALLER, UpdateFeed.ANDROID_CHECKSUMS, server.url("/repo/")),
        client = OkHttpClient(),
        settings = settings,
        dir = dir,
        currentVersion = current,
        fromStore = fromStore,
        scope = scope,
        clock = { now },
    )

    private suspend inline fun <reified T : AppUpdate> AppUpdater.until(): T = withTimeout(10_000) { state.first { it is T } as T }

    @Test
    fun `a newer version is downloaded, checked and handed to the installer`() = runBlocking {
        val updater = updater()
        updater.foreground()
        assertEquals("1.51.0", updater.until<AppUpdate.Available>().release.version)
        val handed = async { withTimeout(10_000) { updater.downloaded.first() } }
        yield()

        updater.download()

        val ready = updater.until<AppUpdate.Ready>()
        assertEquals(ready.file, handed.await())
        assertArrayEquals(apk, ready.file.readBytes())
        assertEquals(listOf(ready.file.name), dir.list()!!.toList())
    }

    @Test
    fun `a file that doesn't match its checksum is thrown away, and a retry works`() = runBlocking {
        val good = checksum
        checksum = "0".repeat(64)
        val updater = updater()
        updater.check(manual = true)
        updater.download()
        updater.until<AppUpdate.Failed>()
        assertEquals(emptyList<String>(), dir.list()!!.toList())

        checksum = good
        updater.download()
        assertTrue(updater.until<AppUpdate.Ready>().file.isFile)
    }

    @Test
    fun `hiding a version lasts until the next one`() = runBlocking {
        val updater = updater()
        updater.check(manual = false)
        val card = updater.notice.stateIn(scope)
        assertNotNull(card.value)

        updater.dismiss()
        withTimeout(10_000) { card.first { it == null } }
        assertTrue(updater.state.value is AppUpdate.Available)

        published = "1.52.0"
        updater.check(manual = false)
        assertEquals("1.52.0", withTimeout(10_000) { card.first { it != null } }?.release?.version)
    }

    @Test
    fun `settings that can't be written don't stop the update`() = runBlocking {
        settings.setDismissedUpdate("1.49.0")
        settingsDir.deleteRecursively()
        settingsDir.writeText("")
        val refused = runCatching { settings.setDismissedUpdate("1.48.0") }.exceptionOrNull()
        assertTrue("$refused", refused is IOException)

        val updater = updater()
        updater.check(manual = false)
        updater.dismiss()
        updater.download()
        assertTrue(updater.until<AppUpdate.Ready>().file.isFile)
    }

    @Test
    fun `nothing newer clears old downloads`() = runBlocking {
        dir.mkdirs()
        File(dir, "sillon-1.50.0.apk").writeText("old")
        val updater = updater("1.51.0")
        updater.check(manual = true)
        assertEquals(AppUpdate.UpToDate, updater.state.value)
        assertNull(updater.notice.first())
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }

    @Test
    fun `a failed check is only told when it was asked for`() = runBlocking {
        online = false
        val updater = updater()
        updater.check(manual = false)
        assertEquals(AppUpdate.Idle, updater.state.value)
        updater.check(manual = true)
        assertEquals(AppUpdate.CheckFailed, updater.state.value)
    }

    @Test
    fun `coming back to the app asks again only after six hours`() = runBlocking {
        val updater = updater()
        updater.check(manual = false)
        now = AppUpdater.CHECK_EVERY_MS - 1
        updater.foreground()
        delay(300)
        assertEquals(1, server.requestCount)
        now = AppUpdater.CHECK_EVERY_MS
        updater.foreground()
        withTimeout(10_000) { while (server.requestCount < 2) delay(20) }
    }

    @Test
    fun `turned off, a store install and a development build ask nothing`() = runBlocking {
        settings.setUpdateNotices(false)
        updater().foreground()
        delay(300)
        settings.setUpdateNotices(true)
        listOf(updater(fromStore = true), updater("0.0.0")).forEach {
            assertFalse(it.enabled)
            it.foreground()
            it.checkNow()
        }
        delay(300)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `the installer may read the downloaded file`() {
        dir.mkdirs()
        val file = File(dir, "sillon-1.51.0.apk").apply { writeText("apk") }
        val intent = installIntent(FileProvider.getUriForFile(context, CardFiles.AUTHORITY, file))
        assertEquals("content", intent.data?.scheme)
        assertEquals("application/vnd.android.package-archive", intent.type)
        assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }
}
