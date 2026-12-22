package ovh.battistella.sillon.ui.screens.activity

import org.junit.Assert.assertEquals
import org.junit.Test
import ovh.battistella.sillon.data.activity.ActiveListen
import ovh.battistella.sillon.data.activity.ActivityState
import ovh.battistella.sillon.data.activity.ListenKind
import ovh.battistella.sillon.data.activity.ListenState
import ovh.battistella.sillon.playback.PlayableTrack
import ovh.battistella.sillon.playback.mystery.Mystery
import ovh.battistella.sillon.playback.mystery.MysteryTrack

class HiddenSleeveTest {
    private fun listen(title: String, mine: Boolean) = ActiveListen(
        id = "$title-$mine", listenerKey = "k", user = "u", device = "Phone", title = title, subtitle = "Band", artwork = "/cover",
        state = ListenState.PLAYING, positionMs = 0, durationMs = 1, kind = ListenKind.MUSIC, transcoding = false, mine = mine,
    )

    private val sleeve = Mystery(
        albumKey = "al",
        tracks = listOf(MysteryTrack(PlayableTrack("t1", "https://s.test/t1", "Secret", null, null, null, null, null), 1, 1)),
    )

    @Test
    fun `the sleeve you're listening to stays hidden until it is revealed`() {
        val live = ActivityState.Live(listOf(listen("Secret", mine = true), listen("Secret", mine = false), listen("Other", mine = true)))

        val shown = (live.hiding(sleeve, "Mystery sleeve") as ActivityState.Live).listens

        assertEquals(listOf("Mystery sleeve", "Secret", "Other"), shown.map { it.title })
        assertEquals(listOf(null, "Band", "Band"), shown.map { it.subtitle })
        assertEquals(listOf(null, "/cover", "/cover"), shown.map { it.artwork })
        assertEquals(live, live.hiding(sleeve.copy(revealed = true), "Mystery sleeve"))
        assertEquals(live, live.hiding(null, "Mystery sleeve"))
    }
}
