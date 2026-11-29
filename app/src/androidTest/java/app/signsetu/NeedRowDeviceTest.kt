package app.signsetu

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
import app.signsetu.ui.session.NEED_IDS
import app.signsetu.ui.session.Pending
import app.signsetu.ui.session.SessionUi
import app.signsetu.ui.session.Stage
import app.signsetu.ui.session.StagePaths
import app.signsetu.ui.theme.SignSetuTheme
import app.signsetu.ui.theme.SubjectTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The needs and the way out sit at the bottom of every state: never faded away, never buried by a panel. */
@RunWith(AndroidJUnit4::class)
class NeedRowDeviceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as SignSetuApp
    private lateinit var content: ContentBundle

    @Before
    fun load() {
        content = runBlocking { app.container.content.load() }
    }

    private fun ui(pending: Pending?) = SessionUi(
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

    private fun showStage(pending: Pending?, onNeed: (String) -> Unit = {}) {
        val ui = ui(pending)
        rule.setContent {
            CompositionLocalProvider(LocalContentRepository provides app.container.content, LocalOnlineAssistant provides app.container.onlineAssistant) {
                SignSetuTheme {
                    SubjectTheme {
                        Box(Modifier) {
                            Stage(
                                ui, content, tracker = null, cameraOn = false, gestureSpeed = 1f, askModes = CAPTION_MODES,
                                onCard = {}, onYesNo = {}, onLanguage = {}, onDrawing = {}, onWritten = {},
                                onSignFrame = {}, onStartSigning = {}, onDoneSigning = {}, onOfficer = null, onNeed = onNeed,
                            )
                        }
                    }
                }
            }
        }
    }

    /** A question with pictures, so the stage opens its picture panel over the footer. */
    private fun pictureQuestion() = Pending.Ask(
        Question(id = "row251", group = "safety", text = mapOf("en" to "What do you need?"), cards = listOf("water", "food")),
    )

    private fun spokenQuestion() = Pending.Ask(Question(id = "row251b", group = "safety", text = mapOf("en" to "Are you okay?")))

    private fun count(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        rule.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun assertAllTiles() {
        NEED_IDS.forEach { id -> assertEquals("tile " + id, 1, count(hasTestTag("stage.need." + id))) }
        assertEquals("tile stop", 1, count(hasTestTag(StagePaths.EXIT)))
    }

    @Test
    fun theRowAndItsTilesAreOnEveryCall() {
        showStage(pictureQuestion())

        assertEquals("one need row", 1, count(hasTestTag("stage.needs")))
        assertAllTiles()
    }

    @Test
    fun theRowNeverFadesAway() {
        rule.mainClock.autoAdvance = false
        showStage(spokenQuestion())
        rule.mainClock.advanceTimeBy(100)

        assertEquals("answers up at once", 1, count(hasTestTag(StagePaths.ANSWERS)))
        assertAllTiles()

        // The idle time that used to hide the answers leaves both rows where they are.
        rule.mainClock.advanceTimeBy(10_000)
        assertEquals("the answers stay", 1, count(hasTestTag(StagePaths.ANSWERS)))
        assertEquals("the need row stays", 1, count(hasTestTag("stage.needs")))
        assertAllTiles()
    }

    @Test
    fun tappingWaterSendsItAsTheSubjectsOwnMessage() {
        val needs = mutableListOf<String>()
        showStage(spokenQuestion(), onNeed = { needs += it })

        rule.onNode(hasTestTag("stage.need.water"), useUnmergedTree = true).performClick()
        rule.waitForIdle()

        assertEquals("one request, for water", listOf("water"), needs)
    }

    @Test
    fun anOpenPanelDoesNotBuryTheRowOrItsOwnButtons() {
        showStage(pictureQuestion())

        assertEquals("the need row is still there", 1, count(hasTestTag("stage.needs")))
        assertAllTiles()

        // The picture panel opens folded, as a strip; opening it keeps the row and makes its tiles reachable.
        val strip = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.stage_show_answers)
        rule.onNode(hasContentDescription(strip), useUnmergedTree = true).assertExists().performClick()
        rule.waitForIdle()

        assertEquals("the panel is open, not folded", 1, count(hasTestTag("stage.needs"))) // still pinned above it
        assertEquals("stop stays with the row, out of the panel", 1, count(hasTestTag(StagePaths.EXIT)))
        val water = content.cards.getValue("water").label.getValue("en")
        assertEquals("panel tile and need tile", 2, count(hasContentDescription(water)))
        rule.onAllNodes(hasContentDescription(water), useUnmergedTree = true)[0].assertIsDisplayed()
        rule.onAllNodes(hasContentDescription(water), useUnmergedTree = true)[1].assertIsDisplayed().assertHasClickAction()
    }
}
