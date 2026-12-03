package ovh.battistella.sillon.playback

import android.app.Application
import android.content.Context
import android.os.Bundle
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaConstants
import androidx.test.core.app.ApplicationProvider
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ovh.battistella.sillon.R
import ovh.battistella.sillon.data.plex.PlexDirectory
import ovh.battistella.sillon.data.plex.PlexHub
import ovh.battistella.sillon.data.plex.PlexMetadata
import ovh.battistella.sillon.data.repository.PlexRepository
import ovh.battistella.sillon.data.settings.PlaybackStateStore

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AutoSearchTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repository = mockk<PlexRepository>(relaxed = true)
    private val playbackState = mockk<PlaybackStateStore>()
    private lateinit var tree: MediaLibraryTree

    private val artist = PlexMetadata(ratingKey = "ar1", type = "artist", title = "Synthetic Band")
    private val album = PlexMetadata(ratingKey = "al1", type = "album", title = "Night Drive", parentTitle = "Synthetic Band")
    private val song = PlexMetadata(ratingKey = "t1", type = "track", title = "Night Drive", parentRatingKey = "al1", grandparentTitle = "Synthetic Band")
    private val coverSong = PlexMetadata(ratingKey = "t2", type = "track", title = "Night Drive", parentRatingKey = "al9", grandparentTitle = "Cover Crew")

    @Before
    fun setUp() {
        every { repository.musicSectionKey } returns flowOf("1")
        coEvery { repository.currentMusicSection() } returns PlexDirectory("1", "Music", PlexDirectory.TYPE_MUSIC_SECTION)
        coEvery { repository.playable(any(), any()) } answers {
            firstArg<List<PlexMetadata>>().map {
                PlayableTrack(it.ratingKey, "https://example.invalid/${it.ratingKey}", it.title, it.trackArtist, it.parentTitle, it.index, null, null)
            }
        }
        coEvery { playbackState.load() } returns null
        tree = MediaLibraryTree(
            context, repository, playbackState,
            mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true), mockk(relaxed = true),
        )
    }

    private fun voice(query: String?, extras: Bundle? = null): MediaItem =
        MediaItem.Builder()
            .setMediaId(MediaItem.DEFAULT_MEDIA_ID)
            .setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(query).setExtras(extras).build())
            .build()

    private fun keys(items: List<MediaItem>) = items.map { it.mediaId }

    @Test
    fun `play music with no title shuffles the library when nothing was playing`() = runBlocking {
        coEvery { repository.libraryShuffleTracks() } returns listOf(song, coverSong)
        val result = tree.resolve(listOf(voice("")), C.INDEX_UNSET, C.TIME_UNSET)
        assertEquals(listOf("t1", "t2"), keys(result.mediaItems))
    }

    @Test
    fun `a request with no query at all is a voice request too`() = runBlocking {
        coEvery { repository.libraryShuffleTracks() } returns listOf(song)
        val result = tree.resolve(listOf(voice(null)), C.INDEX_UNSET, C.TIME_UNSET)
        assertEquals(listOf("t1"), keys(result.mediaItems))
    }

    @Test
    fun `a song by an artist searches the title and plays that artist's version`() = runBlocking {
        coEvery { repository.search("1", "Night Drive") } returns listOf(PlexHub(type = "track", metadata = listOf(coverSong, song)))
        val extras = Bundle().apply {
            putString(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Media.ENTRY_CONTENT_TYPE)
            putString(MediaStore.EXTRA_MEDIA_TITLE, "Night Drive")
            putString(MediaStore.EXTRA_MEDIA_ARTIST, "Synthetic Band")
        }
        val result = tree.resolve(listOf(voice("night drive by synthetic band", extras)), C.INDEX_UNSET, C.TIME_UNSET)
        assertEquals(listOf("t1"), keys(result.mediaItems))
    }

    @Test
    fun `an artist plays the artist's radio`() = runBlocking {
        coEvery { repository.search("1", "Synthetic Band") } returns listOf(
            PlexHub(type = "artist", metadata = listOf(artist)),
            PlexHub(type = "track", metadata = listOf(coverSong)),
        )
        coEvery { repository.artistRadioTracks("ar1") } returns listOf(song)
        val result = tree.resolve(listOf(voice("Synthetic Band")), C.INDEX_UNSET, C.TIME_UNSET)
        assertEquals(listOf("t1"), keys(result.mediaItems))
        coVerify { repository.artistRadioTracks("ar1") }
    }

    @Test
    fun `the car's search screen lists tracks, albums and artists under their headings`() = runBlocking {
        coEvery { repository.search("1", "night") } returns listOf(
            PlexHub(type = "artist", metadata = listOf(artist)),
            PlexHub(type = "album", metadata = listOf(album)),
            PlexHub(type = "track", metadata = listOf(song)),
        )
        val found = tree.search("night")
        assertEquals(
            listOf(
                BrowseIds.of(BrowseNode.Track(BrowseNode.Album("al1"), "t1")),
                BrowseIds.of(BrowseNode.Album("al1")),
                BrowseIds.of(BrowseNode.Artist("ar1")),
            ),
            keys(found),
        )
        val groups = found.map { it.mediaMetadata.extras?.getString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE) }
        assertEquals(
            listOf(R.string.library_tracks, R.string.library_albums, R.string.library_artists).map(context::getString),
            groups,
        )
        assertTrue(found.first().mediaMetadata.isPlayable == true)
    }

    @Test
    fun `a blank search on the car's screen finds nothing without asking the server`() = runBlocking {
        assertTrue(tree.search(" ").isEmpty())
        coVerify(exactly = 0) { repository.search(any(), any()) }
    }
}
