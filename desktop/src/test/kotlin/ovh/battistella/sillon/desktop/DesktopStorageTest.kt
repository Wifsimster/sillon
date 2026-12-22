package ovh.battistella.sillon.desktop

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import ovh.battistella.sillon.data.local.DownloadEntity
import ovh.battistella.sillon.data.local.DownloadState
import ovh.battistella.sillon.desktop.platform.DesktopStorage
import ovh.battistella.sillon.desktop.platform.JsonDownloadDao
import java.io.File

class DesktopStorageTest {
    @get:Rule val folder = TemporaryFolder()

    private val install get() = File(folder.root, "Sillon")
    private val data get() = File(folder.root, "SillonData")

    private fun storage(installRoot: File? = install) = DesktopStorage(File(folder.root, "roaming"), data, installRoot)

    private fun downloaded(root: File): File {
        val song = File(root, "files/music/s/a.flac").apply {
            parentFile.mkdirs()
            writeText("music")
        }
        val row = DownloadEntity(
            serverId = "s", ratingKey = "a", title = "Title", artist = null, album = null, albumKey = null, albumArtist = null,
            trackNumber = null, discNumber = null, durationMs = null, partKey = "/part/a.flac", thumb = null,
            state = DownloadState.DONE, filePath = song.absolutePath,
        )
        runBlocking { JsonDownloadDao(File(root, "files/downloads.json")).insert(listOf(row)) }
        return song
    }

    @Test
    fun `downloads leave the folder the installer erases and still play`() = runBlocking {
        downloaded(install)
        File(install, "cache/images").mkdirs()
        File(install, "Sillon.exe").writeText("app")

        storage().leaveInstallFolder()

        assertEquals(listOf("Sillon.exe"), install.list().orEmpty().toList())
        val row = JsonDownloadDao(File(storage().filesDir, "downloads.json")).all().single()
        assertEquals(File(data, "files/music/s/a.flac").absolutePath, row.filePath)
        assertEquals("music", File(row.filePath.orEmpty()).readText())
    }

    @Test
    fun `downloads already moved are not replaced`() {
        downloaded(data)
        File(install, "files").mkdirs()
        storage().leaveInstallFolder()
        assertEquals("music", File(data, "files/music/s/a.flac").readText())
    }

    @Test
    fun `nothing moves where the data is not in the install folder`() {
        val song = downloaded(data)
        storage(installRoot = null).leaveInstallFolder()
        storage(installRoot = data).leaveInstallFolder()
        assertTrue(song.isFile)
        assertFalse(install.exists())
    }
}
