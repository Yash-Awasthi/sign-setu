package app.signsetu

import androidx.compose.ui.geometry.Offset
import app.signsetu.camera.LandmarkFrame
import app.signsetu.export.StationExport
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
    fun onlyTheFacePointsAskedForAreSentAndNoneAreExported() {
        val mesh = List(478) { Offset(it / 1000f, 0.5f) }
        val frame = LandmarkFrame(7, face = mesh)
        assertEquals("[0.263,0.5,0.033,0.5]", StationExport.signFrame(frame, listOf(263, 33))["face"].toString())
        assertNull(StationExport.signFrame(frame, emptyList())["face"])
        assertNull(StationExport.signFrame(LandmarkFrame(7), listOf(33))["face"])
        assertNull(StationExport.signFrame(LandmarkFrame(7, face = mesh.take(20)), listOf(33))["face"])
        assertNull(StationExport.frameJson(frame)["face"])
    }

    @Test
    fun aStationThatAsksForNoFacePointsOrBadOnesIsSentNone() {
        assertEquals(listOf(61, 0), BrainClient.wantedFace("{\"face\":[61,0,61,478,-1]}"))
        assertEquals(emptyList<Int>(), BrainClient.wantedFace("{\"gzip\":true}"))
        assertEquals(emptyList<Int>(), BrainClient.wantedFace("{\"face\":\"all\"}"))
        assertEquals(emptyList<Int>(), BrainClient.wantedFace("not json"))
    }

    @Test
    fun aPackedBodyUnpacksToTheSameBytes() {
        val body = "{\"frames\":[${"0.1234,".repeat(5_000)}0]}".toByteArray()
        assertArrayEquals(body, GZIPInputStream(BrainClient.gzip(body).inputStream()).readBytes())
    }
}