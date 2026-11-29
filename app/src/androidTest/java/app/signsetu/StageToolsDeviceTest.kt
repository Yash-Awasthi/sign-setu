package app.signsetu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.signsetu.data.content.CAPTION_MODES
import app.signsetu.data.content.ContentBundle
import app.signsetu.data.content.Question
import app.signsetu.data.session.Profile
import app.signsetu.data.session.Session
import app.signsetu.ui.components.LocalContentRepository
import app.signsetu.ui.components.LocalOnlineAssistant
import app.signsetu.ui.session.Mode
import app.signsetu.ui.session.Pending
import app.signsetu.ui.session.SessionUi
import app.signsetu.ui.session.Stage
import app.signsetu.ui.session.StagePaths
import app.signsetu.ui.session.StageTool
import app.signsetu.ui.theme.SignSetuTheme
import app.signsetu.ui.theme.SubjectTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The stage's footer as one layout: one primary action, a four-wide grid, and two path groups. */
@RunWith(AndroidJUnit4::class)
class StageToolsDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SignSetuApp
    private lateinit var content: ContentBundle

    @Before
    fun load() {
        content = runBlocking { app.container.content.load() }
    }

    private fun ui(pending: Pending? = null) = SessionUi(
        session = Session("test", 0L, Profile.NOT_SURE, "en"),
        selectedGroup = "safety",
        sensitiveUnlocked = false,
        pending = pending,
        mode = Mode.SHOW,
        rotated = false,
        answeredCard = null,
        answeredYes = null,
        chosenLanguage = null,
        events = emptyList(),
        reading = null,
        signed = emptyMap(),
    )

    private fun showStage(pending: Pending? = null) {
        val ui = ui(pending)
        rule.setContent {
            CompositionLocalProvider(LocalContentRepository provides app.container.content, LocalOnlineAssistant provides app.container.onlineAssistant) {
                SignSetuTheme {
                    SubjectTheme {
                        Box(Modifier) {
                            Stage(ui, content, tracker = null, cameraOn = false, gestureSpeed = 1f, askModes = CAPTION_MODES, {}, {}, {}, {}, {}, {}, {}, {}, onOfficer = null)
                        }
                    }
                }
            }
        }
    }

    private fun count(matcher: SemanticsMatcher) = rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size

    /** Every distinct path tag on the stage: the row must expose exactly the three groups, never a fourth. */
    private fun pathTags(): Set<String> =
        rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .mapNotNull { node -> runCatching { node.config[SemanticsProperties.TestTag] }.getOrNull() }
            .filter { it.startsWith("stage.path.") }
            .toSet()

    @Test
    fun onePrimaryActionAndExactlyTwoPaths() {
        showStage(Pending.Ask(Question(id = "row248", group = "safety", text = mapOf("en" to "Are you okay?"))))

        assertEquals("one primary action", 1, count(hasTestTag("stage.primary")))
        assertEquals("answers and exit, and no third path", StagePaths.all.toSet(), pathTags())
    }

    @Test
    fun theFooterHoldsYesNoEmojiTypeAndDrawAlways() {
        showStage(Pending.Ask(Question(id = "row248b", group = "safety", text = mapOf("en" to "Are you okay?"))))

        assertEquals("one primary action", 1, count(hasTestTag("stage.primary")))
        StageTool.entries.forEach { tool -> assertEquals("tool " + tool.key, 1, count(hasTestTag("stage.tool." + tool.key))) }
        assertEquals("type is on screen without a tap", 1, count(hasTestTag("stage.tool.typing")))
        assertEquals("draw is on screen without a tap", 1, count(hasTestTag("stage.tool.drawing")))
        assertEquals("four tiles to the first row", 1, count(hasTestTag(StagePaths.ANSWERS)))
        assertEquals("four tiles to the second row", 1, count(hasTestTag("stage.needs")))
        assertEquals("and nothing hides behind a More control", 0, count(hasTestTag("stage.more")))
    }
}
