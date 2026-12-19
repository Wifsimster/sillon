package ovh.battistella.sillon.playback.continuity

import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class ContinuityRequestsTest {
    @Test
    fun `foreground requests piled up while nobody listens collapse into one`() = runTest {
        val requests = ContinuityRequests()
        repeat(5) { requests.foreground() }
        requests.cancel()

        val received = requests.flow.take(2).toList()

        assertEquals(listOf(ContinuityRequest.FOREGROUND, ContinuityRequest.CANCEL), received)
    }

    @Test
    fun `a cancel is never dropped between foreground requests`() = runTest {
        val requests = ContinuityRequests()
        requests.foreground()
        requests.cancel()
        requests.foreground()

        val received = requests.flow.take(3).toList()

        assertEquals(
            listOf(ContinuityRequest.FOREGROUND, ContinuityRequest.CANCEL, ContinuityRequest.FOREGROUND),
            received,
        )
    }

    @Test
    fun `a foreground request after the previous one was read is queued again`() = runTest {
        val requests = ContinuityRequests()
        requests.foreground()
        assertEquals(listOf(ContinuityRequest.FOREGROUND), requests.flow.take(1).toList())

        requests.foreground()

        assertEquals(listOf(ContinuityRequest.FOREGROUND), requests.flow.take(1).toList())
    }
}
