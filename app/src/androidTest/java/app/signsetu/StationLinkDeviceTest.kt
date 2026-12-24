package app.signsetu

import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import app.signsetu.net.BrainClient
import app.signsetu.net.IrohBrain
import app.signsetu.net.TokenVault
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeNotNull
import org.junit.Test

/** This phone against a running station, over iroh: pair, hear the heartbeat, have a sign read, survive a network
 * change. Runs only when given one: `-e ticket <ticket> -e token <token>` (docs/18-station.md). */
class StationLinkDeviceTest {
    private class Memory : TokenVault {
        private var held: String? = null
        override fun get() = held
        override fun put(token: String): Boolean { held = token; return true }
        override fun clear() { held = null }
        override fun stored() = held != null
    }

    @Test
    fun theStationReadsASignAndTheLinkComesBackAfterANetworkChange() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val ticket = args.getString("ticket")
        val token = args.getString("token")
        assumeNotNull(ticket, token)
        val client = BrainClient(Memory())
        try {
            assertTrue("paired: ${IrohBrain.lastError}", client.pair(ticket!!, token!!, ""))
            client.setOn(true)
            withTimeout(20_000) { client.state.first { it.uses(BrainClient.Feature.ISL) } }
            val hand = { x: Float -> (0 until 21).joinToString(",") { "${x + 0.01f * (it % 5)},${0.6f + 0.01f * (it / 5)}" } }
            val pose = (0 until 33).joinToString(",") { if (it == 11) "0.65,0.45" else if (it == 12) "0.35,0.45" else "0.5,0.3" }
            // The face points this station's readers take, if any, as the app sends them.
            val face = client.facePoints
            val mesh = if (face.isEmpty()) "" else face.joinToString(",", ",\"face\":[", "]") { "${0.4f + it / 5000f},0.35" }
            val frames = Json.parseToJsonElement((0 until 60).joinToString(",", "[", "]") { "{\"left\":[${hand(0.6f)}],\"right\":[${hand(0.3f + it * 0.002f)}],\"pose\":[$pose]$mesh}" }).jsonArray
            val warm = SystemClock.elapsedRealtime()
            val first = client.sign(frames, 0.75f, 20_000, face)
            Log.i("StationLink", "${face.size} face points, first sign ${SystemClock.elapsedRealtime() - warm} ms, error ${IrohBrain.lastError}, guesses ${first?.size}")
            assertNotNull("the first sign: ${IrohBrain.lastError}", first)
            val took = (1..10).map {
                val t = SystemClock.elapsedRealtime()
                assertNotNull("sign $it: ${IrohBrain.lastError}", client.sign(frames, 0.75f, 2_500, face))
                SystemClock.elapsedRealtime() - t
            }.sorted()
            Log.i("StationLink", "sign round trip ms: median ${took[5]}, worst ${took.last()}")
            client.networkChanged()
            assertEquals("nothing is offered while the link is redialled", null, client.state.value.offered)
            val t = SystemClock.elapsedRealtime()
            withTimeout(20_000) { client.state.first { it.uses(BrainClient.Feature.ISL) } }
            Log.i("StationLink", "back after a network change in ${SystemClock.elapsedRealtime() - t} ms")
            assertNotNull("signs are read again", client.sign(frames, 0.75f, 2_500, face))
        } finally {
            client.setOn(false)
        }
    }
}