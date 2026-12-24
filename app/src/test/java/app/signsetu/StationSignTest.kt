package app.signsetu

import app.signsetu.net.BrainClient
import app.signsetu.ui.session.surest
import java.util.zip.GZIPInputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StationSignTest {
    private val asSeen = listOf("water" to 0.31f, "food" to 0.30f)
    private val mirrored = listOf("help" to 0.92f, "water" to 0.02f)

    @Test
    fun theSurerWayRoundIsKept() {
        assertEquals(mirrored, surest(listOf(asSeen, mirrored)))
        assertEquals(asSeen, surest(listOf(asSeen)))
    }

    @Test
    fun aViewThatWentUnreadLeavesTheSignToThePhone() {
        assertNull(surest(listOf(asSeen, null)))
        assertNull(surest(listOf(null)))
        assertNull(surest(emptyList()))
    }

    @Test
    fun aPackedBodyUnpacksToTheSameBytes() {
        val body = "{\"frames\":[${"0.1234,".repeat(5_000)}0]}".toByteArray()
        assertArrayEquals(body, GZIPInputStream(BrainClient.gzip(body).inputStream()).readBytes())
    }
}