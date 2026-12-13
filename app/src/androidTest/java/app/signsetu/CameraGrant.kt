package app.signsetu

import android.Manifest
import android.app.Instrumentation
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

/**
 * Camera access for a device test. Some phones (realme UI on Android 16) refuse permission grants from adb, so a
 * grant the app already holds is used as it is; only a missing one is asked of adb.
 */
internal fun ensureCameraGranted(instrumentation: Instrumentation) {
    val app = instrumentation.targetContext
    if (ContextCompat.checkSelfPermission(app, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) return
    try {
        instrumentation.uiAutomation.grantRuntimePermission(app.packageName, Manifest.permission.CAMERA)
    } catch (e: SecurityException) {
        throw AssertionError("this phone refuses camera grants from adb: open the app once and allow the camera", e)
    }
}
