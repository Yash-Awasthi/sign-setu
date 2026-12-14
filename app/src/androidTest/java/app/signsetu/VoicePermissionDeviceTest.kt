package app.signsetu

import android.Manifest
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.signsetu.ui.session.voiceHint
import app.signsetu.voice.VoiceCapture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/** The documented path when the officer refuses the microphone: the sheet asks for it in one line, no take starts,
 * nothing is recorded and nothing crashes. */
@RunWith(AndroidJUnit4::class)
class VoicePermissionDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext.applicationContext as SignSetuApp

    /** The app as it is with the microphone refused. Revoking it for real kills the app's process, this test's with it,
     * and some phones (realme UI on Android 16) never let adb grant it back. */
    private val refused = object : ContextWrapper(app) {
        override fun checkPermission(permission: String, pid: Int, uid: Int) =
            if (permission == Manifest.permission.RECORD_AUDIO) PackageManager.PERMISSION_DENIED else super.checkPermission(permission, pid, uid)
        override fun checkSelfPermission(permission: String) =
            if (permission == Manifest.permission.RECORD_AUDIO) PackageManager.PERMISSION_DENIED else super.checkSelfPermission(permission)
    }

    @Test
    fun aRefusedMicrophoneRecordsNothingAndSaysSo() {
        val capture = VoiceCapture(refused)
        assertFalse("the capture reports itself unusable", capture.permitted())
        assertFalse("no take starts", capture.start())
        assertEquals("no level is shown", 0f, capture.level, 0f)
        assertNull("no audio is handed over", capture.stop())
        assertEquals("the sheet says why, in one line", R.string.voice_no_permission, voiceHint(granted = false))
        assertEquals("and how to record once it is allowed", R.string.voice_hold, voiceHint(granted = true))
        assertEquals("no file was written for a take that never started", 0, app.filesDir.listFiles().orEmpty().count { it.name.startsWith("voice") })

        // Allowed, the same class follows the real permission with no restart.
        val granted = app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        assertEquals("the capture follows the app's own permission", granted, VoiceCapture(app).permitted())
    }
}