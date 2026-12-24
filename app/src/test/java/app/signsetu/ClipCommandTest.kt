package app.signsetu

import app.signsetu.data.content.Clip
import app.signsetu.ui.avatar.clipCommand
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ClipCommandTest {
    private fun body(js: String) = Json.parseToJsonElement(js.removePrefix("signsetu.clip(").removeSuffix(")")).jsonObject

    @Test
    fun everyNumberReachesThePageUnchanged() {
        val frames = listOf(floatArrayOf(0.197f, -0.038f, 1.0E-5f), floatArrayOf(0f, -1f, 12345.678f))
        val face = listOf(floatArrayOf(), floatArrayOf(0.5f))
        val o = body(clipCommand(Clip("are you free today", 25f, frames, face), 7))
        assertEquals(frames.map { it.toList() }, o.getValue("frames").jsonArray.map { r -> r.jsonArray.map { it.jsonPrimitive.float } })
        assertEquals(face.map { it.toList() }, o.getValue("face").jsonArray.map { r -> r.jsonArray.map { it.jsonPrimitive.float } })
        assertEquals(25f, o.getValue("fps").jsonPrimitive.float)
        assertEquals(7, o.getValue("token").jsonPrimitive.int)
    }

    @Test
    fun aClipWithNoFaceSendsNone() {
        assertFalse("face" in body(clipCommand(Clip("yes", frames = listOf(floatArrayOf(1f))), 1)))
    }
}
