package app.signsetu.ui.components

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import java.util.WeakHashMap

private class Held(var screens: Int, val before: Boolean)

private val held = WeakHashMap<Activity, Held>()

/** Light status-bar icons while an ink header is on screen. Counted, because the next screen appears before the last
 * one is disposed: restoring on every disposal left dark icons on the new screen's band. */
@Composable
fun InkStatusBar() {
    val view = LocalView.current
    DisposableEffect(view) {
        val activity = view.context as? Activity
        val controller = activity?.window?.let { WindowCompat.getInsetsController(it, view) }
        if (activity != null && controller != null) {
            held.getOrPut(activity) { Held(0, controller.isAppearanceLightStatusBars) }.screens++
            controller.isAppearanceLightStatusBars = false
        }
        onDispose {
            val h = activity?.let { held[it] }
            if (h != null && controller != null && --h.screens == 0) {
                controller.isAppearanceLightStatusBars = h.before
                held.remove(activity)
            }
        }
    }
}
