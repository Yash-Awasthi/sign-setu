package app.signsetu.camera

import android.graphics.Bitmap

/** The per-frame stages that turn a tracker's raw landmarks into what the app reads, in their fixed order. */
internal class FramePipeline {
    private val person = PersonGate()
    private var marks = Marks()

    /** Without a person in view the frame carries no landmarks and no cues, so nothing can be read from it. */
    fun mark(raw: LandmarkFrame, aspect: Float, blurry: Boolean): LandmarkFrame {
        val frame = raw.copy(aspect = aspect, blurry = blurry)
        if (person.see(frame)) return marks.mark(frame)
        // The next person starts fresh: a bow measured against the last one's height would fire at once.
        marks = Marks()
        return LandmarkFrame(frame.timestampMs, aspect = aspect, blurry = blurry)
    }

    private class Marks {
        private val stable = Stabilizer()
        private val cues = FaceCueTracker()
        // 1.3 s: a shake made while signing is slower than one made alone, and 900 ms missed it on the phone.
        private val heads = HeadGestures(windowMs = 1300L, swing = 0.10f)
        private val thumbs = ThumbGestures(holdMs = 280L)
        private val pointing = BodyPointing(holdMs = 320L)
        private val palms = PalmGestures(holdMs = 380L)
        private val shrugs = ShrugGestures(holdMs = 350L)
        private val courtesies = EverydayGestures(holdMs = 420L)

        fun mark(frame: LandmarkFrame): LandmarkFrame =
            frame.let(stable::mark).let(cues::mark).let(heads::mark)
                .let(thumbs::mark).let(pointing::mark).let(palms::mark).let(shrugs::mark).let(courtesies::mark)
    }
}

/** A person is in view once a body and a face agree on where the head is. Body and hand models both report shapes on
 * a bare ceiling; a face that sits on the body's nose is far rarer. A face hidden by signing hands keeps the person
 * for [holdMs] while the body stays. */
internal class PersonGate(private val holdMs: Long = 2_000L) {
    private var confirmedMs = Long.MIN_VALUE / 2

    fun see(frame: LandmarkFrame): Boolean {
        if (frame.pose == null) return false
        if (bodyAndFaceAgree(frame)) confirmedMs = frame.timestampMs
        return frame.timestampMs - confirmedMs <= holdMs
    }
}

internal fun bodyAndFaceAgree(frame: LandmarkFrame): Boolean {
    val p = frame.pose?.takeIf { it.size >= 13 } ?: return false
    val f = frame.face?.takeIf { it.size > 1 } ?: return false
    fun u(o: androidx.compose.ui.geometry.Offset) = androidx.compose.ui.geometry.Offset(o.x * frame.aspect, o.y)
    val shoulders = (u(p[11]) - u(p[12])).getDistance()
    if (shoulders < MIN_SHOULDERS) return false
    return (u(f[1]) - u(p[0])).getDistance() < NOSE_AGREE * shoulders
}

/** Narrowest believable shoulder span, as a share of the frame's height. */
private const val MIN_SHOULDERS = 0.05f
/** How far apart, in shoulder widths, the face's nose tip and the body's nose may be. */
private const val NOSE_AGREE = 0.6f

/** Judges whether a camera picture is smeared, from its own edges: the variance of a Laplacian over the centre
 * of the frame. */
internal class BlurMeter {
    private var peak = 0f
    private var buf = IntArray(0)

    fun blurry(bitmap: Bitmap): Boolean {
        val w = bitmap.width / 2
        val h = bitmap.height / 2
        if (w < 8 || h < 8) return false
        if (buf.size < w * h) buf = IntArray(w * h)
        bitmap.getPixels(buf, 0, w, bitmap.width / 4, bitmap.height / 4, w, h)
        return judge(laplacianVariance(buf, w, h))
    }

    internal fun judge(sharpness: Float): Boolean {
        peak = maxOf(sharpness, peak * PEAK_DECAY)
        return peak >= MIN_PEAK && sharpness < peak * BLUR_RATIO
    }

    companion object {
        // Calibration knobs; tune on device. A flat wall has no edges to lose, so a low peak never reads as blur.
        const val BLUR_RATIO = 0.4f
        const val PEAK_DECAY = 0.995f
        const val MIN_PEAK = 20f
    }
}

/** Variance of the 4-neighbour Laplacian of the luma of ARGB [px], row-major [w] by [h], sampling every second pixel. */
internal fun laplacianVariance(px: IntArray, w: Int, h: Int): Float {
    fun luma(i: Int): Int { val c = px[i]; return (((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8 }
    var n = 0
    var sum = 0.0
    var sumSq = 0.0
    for (y in 1 until h - 1 step 2) for (x in 1 until w - 1 step 2) {
        val i = y * w + x
        val l = (luma(i - 1) + luma(i + 1) + luma(i - w) + luma(i + w) - 4 * luma(i)).toDouble()
        sum += l; sumSq += l * l; n++
    }
    if (n == 0) return 0f
    val mean = sum / n
    return (sumSq / n - mean * mean).toFloat()
}
