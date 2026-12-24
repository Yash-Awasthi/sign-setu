package app.signsetu

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.signsetu.ui.avatar.AvatarWebView
import app.signsetu.ui.avatar.VrmAvatar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test

/** The 3D character is one view for the process: it moves to the newest screen that shows it, goes back to the
 * screen underneath when that one leaves, and is never built twice. */
class AvatarSharedViewDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun oneViewMovesToTheTopScreenAndBack() {
        var second by mutableStateOf(false)
        rule.setContent {
            Box {
                Box(Modifier.size(100.dp).testTag("first")) { VrmAvatar(null, Unit, Modifier.size(100.dp)) }
                if (second) Box(Modifier.size(120.dp).testTag("second")) { VrmAvatar(null, Unit, Modifier.size(120.dp)) }
            }
        }
        // The first view of the process is built only once the screen has been drawn.
        rule.waitUntil(15_000) { rule.runOnUiThread { webViews().isNotEmpty() } }
        val first = rule.runOnIdle { webViews().single() }
        val firstFrame = rule.runOnIdle { first.parent }

        second = true
        rule.waitForIdle()
        rule.runOnIdle {
            assertSame(first, webViews().single())
            assertEquals(120f * rule.activity.resources.displayMetrics.density, (first.parent as View).width.toFloat(), 1f)
        }

        second = false
        rule.waitForIdle()
        rule.runOnIdle {
            assertSame(first, webViews().single())
            assertSame(firstFrame, first.parent)
        }
    }

    private fun webViews(): List<AvatarWebView> {
        val found = ArrayList<AvatarWebView>()
        fun walk(v: View) {
            if (v is AvatarWebView) found += v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(rule.activity.window.decorView)
        return found
    }
}
