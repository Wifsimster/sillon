package ovh.battistella.sillon.data.repository

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ovh.battistella.sillon.data.jellyfin.JellyfinApi
import ovh.battistella.sillon.data.plex.PlexApi
import ovh.battistella.sillon.data.plex.PlexJson
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.plex.ServerEndpoint
import ovh.battistella.sillon.data.plex.ServerKind
import ovh.battistella.sillon.data.session.SelectedServer
import ovh.battistella.sillon.data.session.Session
import ovh.battistella.sillon.data.session.SessionStore

@RunWith(RobolectricTestRunner::class)
class PlaylistEditTest {
    private val plex = mockk<PlexApi>(relaxed = true)
    private val jellyfin = mockk<JellyfinApi>(relaxed = true)
    private val keys = (1..120).map { "$it" }

    private fun repository(kind: ServerKind): PlexRepository {
        val server = SelectedServer("m1", "Home", ServerEndpoint("https://server", "token", kind, "user-1"))
        val session = mockk<SessionStore>(relaxed = true) {
            every { session } returns flowOf(Session.Ready("user-token", server))
            coEvery { clientId() } returns "client"
        }
        return PlexRepository(
            plex, session, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
            jellyfin, mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
        )
    }

    @Test
    fun `a long list is added to a Plex playlist in order, in batches`() = runTest {
        repository(ServerKind.PLEX).addToPlaylist("p1", keys)
        coVerifyOrder {
            plex.addToPlaylist("client", any(), "m1", "p1", keys.subList(0, 50).joinToString(","))
            plex.addToPlaylist("client", any(), "m1", "p1", keys.subList(50, 100).joinToString(","))
            plex.addToPlaylist("client", any(), "m1", "p1", keys.subList(100, 120).joinToString(","))
        }
    }

    @Test
    fun `a new Plex playlist starts with the first batch and gets the rest`() = runTest {
        coEvery { plex.createPlaylist(any(), any(), any(), any(), any()) } returns "new"
        repository(ServerKind.PLEX).createPlaylist("Long", keys)
        coVerifyOrder {
            plex.createPlaylist("client", any(), "m1", "Long", keys.take(50).joinToString(","))
            plex.addToPlaylist("client", any(), "m1", "new", keys.subList(50, 100).joinToString(","))
            plex.addToPlaylist("client", any(), "m1", "new", keys.subList(100, 120).joinToString(","))
        }
    }

    @Test
    fun `a Jellyfin playlist is created in one go`() = runTest {
        repository(ServerKind.JELLYFIN).createPlaylist("Long", keys)
        coVerify(exactly = 1) { jellyfin.createPlaylist(any(), any(), "Long", keys) }
        coVerify(exactly = 0) { jellyfin.addToPlaylist(any(), any(), any(), any()) }
    }

    @Test
    fun `a smart playlist is recognised however Plex writes it`() {
        fun playlist(smart: String) =
            PlexJson.decodeFromString(PlexMetadata.serializer(), """{"ratingKey":"1","title":"x"$smart}""").isSmartPlaylist
        assertEquals(listOf(true, true, true), listOf(""","smart":"1"""", ""","smart":true""", ""","smart":1""").map(::playlist))
        assertFalse(playlist(""))
        assertFalse(playlist(""","smart":"0""""))
        assertTrue(playlist(""","smart":"true""""))
    }
}
