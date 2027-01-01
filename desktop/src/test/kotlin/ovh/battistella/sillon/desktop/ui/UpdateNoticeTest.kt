package ovh.battistella.sillon.desktop.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import ovh.battistella.sillon.desktop.i18n.EnglishStrings
import ovh.battistella.sillon.desktop.ui.UpdateNotice.Kind
import ovh.battistella.sillon.desktop.update.Release
import ovh.battistella.sillon.desktop.update.UpdateState
import java.io.File

class UpdateNoticeTest {
    private val release = Release("1.50.0", "", "page", null, null, 0)
    private val ready = UpdateState.Ready(release, File("x"))

    private fun notice(state: UpdateState, installed: Release? = null, restartFailed: Boolean = false) =
        updateNotice(state, installed, restartFailed, EnglishStrings)

    @Test
    fun `a download nobody asked for stays silent until it is ready`() {
        assertNull(notice(UpdateState.Downloading(release, 0.5f, quiet = true)))
        assertEquals(0.5f, notice(UpdateState.Downloading(release, 0.5f, quiet = false))?.progress)
        assertEquals(Kind.READY, notice(ready)?.kind)
    }

    @Test
    fun `nothing shows while there is nothing to do`() {
        listOf(UpdateState.Idle, UpdateState.Checking, UpdateState.UpToDate, UpdateState.Failed(null)).forEach { assertNull("$it", notice(it)) }
    }

    @Test
    fun `an installed version is announced until something newer takes its place`() {
        assertEquals(Kind.INSTALLED, notice(UpdateState.Idle, installed = release)?.kind)
        assertEquals(Kind.READY, notice(ready, installed = release)?.kind)
    }

    @Test
    fun `a restart that fails offers the download page instead`() {
        val failed = notice(ready, restartFailed = true)
        assertEquals(Kind.FAILED, failed?.kind)
        assertNotNull(failed?.pageUrl)
    }
}
