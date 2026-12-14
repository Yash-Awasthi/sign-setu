package app.signsetu

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.Log
import androidx.compose.ui.geometry.Offset
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.signsetu.camera.EverydayGestures
import app.signsetu.camera.FramePipeline
import app.signsetu.camera.LandmarkFrame
import app.signsetu.camera.landmarkTracker
import app.signsetu.sign.SignCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Nothing is read from the camera unless a person is in view: an empty ceiling and a body the face model does not
 * confirm give no hands, no cues and no sign, while a real signer is still read. */
@RunWith(AndroidJUnit4::class)
class PersonGateDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext

    @Test
    fun anEmptyCeilingGivesNothingToRead() {
        val ceiling = instrumentation.context.assets.open("person/ceiling.jpg").use(BitmapFactory::decodeStream)
        val tracker = landmarkTracker(app)
        assertNotNull("the landmark tracker opens", tracker)
        tracker!!
        tracker.warm()
        val pipeline = FramePipeline()
        val capture = SignCapture()
        val out = ArrayList<LandmarkFrame>()
        var rawBodies = 0
        // The camera drifts a little and the fan turns: each frame is a slightly shifted window of the ceiling.
        for (i in 0 until 90) {
            val dx = (i % 7) * 4
            val dy = (i % 5) * 3
            val bmp = Bitmap.createBitmap(ceiling, dx, dy, ceiling.width - 32, ceiling.height - 16).copy(Bitmap.Config.ARGB_8888, false)
            val raw = tracker.track(bmp, 1_000L + i * 33L) ?: LandmarkFrame(1_000L + i * 33L)
            if (raw.pose != null || raw.leftHand != null || raw.rightHand != null) rawBodies++
            out += pipeline.mark(raw, bmp.width.toFloat() / bmp.height, blurry = false)
        }
        tracker.close()
        Log.i(TAG, "ceiling: the trackers reported a body or hand on $rawBodies of ${out.size} frames")
        val read = out.filter { it.leftHand != null || it.rightHand != null || it.pose != null || it.face != null }
        assertEquals("landmarks passed on with no person in view", 0, read.size)
        val cues = out.filter { it.everyday != null || it.head != null || it.pointsAt != null || it.stopPalm || it.shrug }
        assertEquals("cues passed on with no person in view", 0, cues.size)
        val segments = out.flatMap { capture.add(it) } + capture.finish()
        assertEquals("a sign cut with no person in view", 0, segments.size)
    }

    /** A body alone, its head dipping: the bow detector takes it as a bow (logged as Namaste) unless a face confirms
     * the person. */
    @Test
    fun aBodyWithoutAFaceIsNotABow() {
        val frames = (0 until 40).map { i -> ghostBody(1_000L + i * 33L, noseY = if (i < 5) 0.30f else 0.47f) }
        val unguarded = EverydayGestures(holdMs = 420L)
        assertTrue("the ghost body bows without the gate", frames.any { unguarded.mark(it.copy(aspect = 0.75f)).everyday != null })
        val pipeline = FramePipeline()
        val marked = frames.map { pipeline.mark(it, 0.75f, blurry = false) }
        assertTrue("no courtesy from a body without a face", marked.none { it.everyday != null })
        assertTrue("no body passed on without a face", marked.none { it.pose != null })
    }

    @Test
    fun aRealSignerIsStillRead() {
        val file = File(app.cacheDir, "husband.mp4")
        instrumentation.context.assets.open("islrtc/husband.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
        val retriever = MediaMetadataRetriever().apply { setDataSource(file.path) }
        val tracker = landmarkTracker(app)!!
        tracker.warm()
        val pipeline = FramePipeline()
        var rawHands = 0
        var keptHands = 0
        val marked = ArrayList<LandmarkFrame>()
        try {
            val count = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)!!.toInt()
            for (i in 0 until count) {
                val full = retriever.getFrameAtIndex(i)!!
                val scale = 640f / maxOf(full.width, full.height)
                val small = Bitmap.createScaledBitmap(full, (full.width * scale).toInt(), (full.height * scale).toInt(), true)
                val raw = tracker.track(small, 1_000L + i * 40L) ?: LandmarkFrame(1_000L + i * 40L)
                if (raw.leftHand != null || raw.rightHand != null) rawHands++
                val f = pipeline.mark(raw, small.width.toFloat() / small.height, blurry = false)
                if (f.leftHand != null || f.rightHand != null) keptHands++
                marked += f
            }
        } finally {
            retriever.release()
            file.delete()
            tracker.close()
        }
        Log.i(TAG, "signer: hands on $rawHands raw frames, $keptHands after the gate")
        assertTrue("the signer's hands are kept ($keptHands of $rawHands)", rawHands > 0 && keptHands * 10 >= rawHands * 9)
        val capture = SignCapture()
        assertTrue("the signer's sign is cut", (marked.flatMap { capture.add(it) } + capture.finish()).isNotEmpty())
    }

    private fun ghostBody(ms: Long, noseY: Float): LandmarkFrame {
        val pose = MutableList(33) { Offset(0.5f, 0.6f) }
        pose[0] = Offset(0.5f, noseY)
        pose[11] = Offset(0.62f, 0.5f)
        pose[12] = Offset(0.38f, 0.5f)
        return LandmarkFrame(ms, pose = pose, aspect = 0.75f)
    }

    private companion object {
        const val TAG = "PersonGateDeviceTest"
    }
}
