package app.signsetu

import app.signsetu.camera.CameraView
import app.signsetu.camera.SkeletonOverlay
import org.junit.Assert.assertEquals
import org.junit.Test

/** The officer menu's camera window switch: three states, a tap steps right and wraps, a swipe stops at the ends. */
class CameraViewTest {

    @Test
    fun theWindowStartsAsThePictureWithoutASkeleton() {
        assertEquals(CameraView.SELFIE, SkeletonOverlay.view.value)
    }

    @Test
    fun aTapStepsRightAndWrapsRound() {
        assertEquals(CameraView.SKELETON, CameraView.SELFIE.next())
        assertEquals(CameraView.HIDDEN, CameraView.SKELETON.next())
        assertEquals(CameraView.SELFIE, CameraView.HIDDEN.next())
    }

    @Test
    fun aSwipeMovesOneStepAndStopsAtTheEnds() {
        assertEquals(CameraView.HIDDEN, CameraView.SELFIE.step(-1))
        assertEquals(CameraView.SKELETON, CameraView.SELFIE.step(1))
        assertEquals(CameraView.HIDDEN, CameraView.HIDDEN.step(-1))
        assertEquals(CameraView.SKELETON, CameraView.SKELETON.step(1))
    }
}
