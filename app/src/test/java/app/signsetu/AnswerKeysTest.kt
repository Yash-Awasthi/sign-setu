package app.signsetu

import app.signsetu.data.settings.SwitchAccess
import app.signsetu.ui.session.AnswerAction
import app.signsetu.ui.session.AnswerKey
import app.signsetu.ui.session.AnswerOrder
import app.signsetu.ui.session.DONT_UNDERSTAND
import app.signsetu.ui.session.SWITCH_DWELL_MS
import app.signsetu.ui.session.SWITCH_HOLD_MS
import app.signsetu.ui.session.SwitchAction
import app.signsetu.ui.session.SwitchScan
import app.signsetu.ui.session.answerBarIds
import app.signsetu.ui.session.choiceIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The person's answer flow walked by key events alone: the same [AnswerOrder] and [SwitchScan] the
 * stage uses, with no Android frame. The Compose layer only turns a key into one of these and applies it.
 */
class AnswerKeysTest {

    /** The first row: the three ways to say something and the way out. */
    private val FIRST_ROW = listOf("emoji", "typing", "drawing", "stop")

    /** The second row, after the answers: water and food. */
    private val NEEDS = listOf("water", "food")

    /** Feed [keys] to the order, recording what each did. */
    private fun walk(order: AnswerOrder, from: String, keys: List<AnswerKey>): List<AnswerAction> {
        var at = from
        return keys.map { key ->
            val action = order.key(at, key)
            if (action is AnswerAction.Move) at = action.id
            action
        }
    }

    @Test
    fun theAnswerBarIsWalkedInTheOrderItIsDrawn() {
        // Every control StageFooter draws: emoji, type, draw and Stop, then Yes, No, water and food.
        val ids = answerBarIds(signing = false, statement = false, next = false, rights = false)
        assertEquals(FIRST_ROW + listOf("yes", "no") + NEEDS, ids)
        assertEquals("an id must not appear twice, or two controls share one stop", ids.size, ids.distinct().size)
    }

    @Test
    fun aStatementOffersOnlyItsNextAndTheNeeds() {
        assertEquals(FIRST_ROW + listOf("next") + NEEDS, answerBarIds(signing = false, statement = true, next = true, rights = false))
        assertEquals(
            "a statement never offers yes or no",
            FIRST_ROW + NEEDS,
            answerBarIds(signing = false, statement = true, next = false, rights = false),
        )
        assertEquals(FIRST_ROW + listOf("done") + NEEDS, answerBarIds(signing = true, statement = false, next = false, rights = false))
    }

    @Test
    fun theIntroductionOffersNextAndLanguageThenYesAndNo() {
        assertEquals(
            FIRST_ROW + listOf("next", "language") + NEEDS,
            answerBarIds(signing = false, statement = true, next = true, rights = false, language = true),
        )
        assertEquals(
            "after the introduction the same places hold yes and no",
            FIRST_ROW + listOf("yes", "no") + NEEDS,
            answerBarIds(signing = false, statement = false, next = false, rights = false, language = true),
        )
    }

    @Test
    fun dontUnderstandIsOnTheRowOnlyWhenItCanBeAnswered() {
        val plain = answerBarIds(signing = false, statement = false, next = false, rights = false)
        assertTrue("no rights notice, so no unsure answer", DONT_UNDERSTAND !in plain)
        val rights = answerBarIds(signing = false, statement = false, next = false, rights = true)
        assertEquals("right after No, where the footer draws it", "no", rights[rights.indexOf(DONT_UNDERSTAND) - 1])
    }

    @Test
    fun everyAnswerOnTheBarIsReachedByTabAloneAndTabLeavesAtTheEnd() {
        val ids = answerBarIds(signing = false, statement = false, next = false, rights = false)
        val order = AnswerOrder(ids, 4)
        val actions = walk(order, ids.first(), List(ids.size - 1) { AnswerKey.NEXT })
        assertEquals("every control, in reading order", ids.drop(1), actions.map { (it as AnswerAction.Move).id })
        assertEquals("Tab leaves the bar instead of trapping the person on it", AnswerAction.Ignore, order.key(ids.last(), AnswerKey.NEXT))
    }

    @Test
    fun shiftTabGoesBackOneAnswerAndLeavesAtTheStart() {
        val order = AnswerOrder(listOf("yes", "no", "water"), 3)
        assertEquals(AnswerAction.Move("no"), order.key("water", AnswerKey.PREVIOUS))
        assertEquals(AnswerAction.Move("yes"), order.key("no", AnswerKey.PREVIOUS))
        assertEquals("Shift-Tab leaves the bar from its first control", AnswerAction.Ignore, order.key("yes", AnswerKey.PREVIOUS))
    }

    @Test
    fun thePictureGridIsWalkedRowByRowWithTheArrows() {
        // Six pictures drawn three to a row, the way ChoiceGrid lays them out.
        val order = choiceIds(listOf("p1", "p2", "p3", "p4", "p5", "p6"), numbers = false)
        assertEquals(AnswerAction.Move("p2"), order.key("p1", AnswerKey.RIGHT))
        assertEquals("right at the end of a row stays on it", AnswerAction.Move("p3"), order.key("p3", AnswerKey.RIGHT))
        assertEquals(AnswerAction.Move("p6"), order.key("p3", AnswerKey.DOWN))
        assertEquals(AnswerAction.Move("p2"), order.key("p5", AnswerKey.UP))
        assertEquals("left at the start of a row stays on it", AnswerAction.Move("p4"), order.key("p4", AnswerKey.LEFT))
        assertEquals("down from the last row lands on the last tile", AnswerAction.Move("p6"), order.key("p4", AnswerKey.DOWN))
        assertEquals(AnswerAction.Move("p4"), order.key("p3", AnswerKey.NEXT))
    }

    @Test
    fun everyPictureIsReachedByArrowKeysAlone() {
        val ids = listOf("p1", "p2", "p3", "p4", "p5", "p6")
        val order = choiceIds(ids, numbers = false)
        val seen = linkedSetOf("p1")
        var at = "p1"
        // Right along the row, down a row, left back, down again: the whole grid without Tab.
        for (key in listOf(
            AnswerKey.RIGHT, AnswerKey.RIGHT, AnswerKey.DOWN, AnswerKey.LEFT, AnswerKey.RIGHT,
            AnswerKey.DOWN, AnswerKey.LEFT, AnswerKey.LEFT, AnswerKey.UP, AnswerKey.UP,
        )) {
            val action = order.key(at, key)
            if (action is AnswerAction.Move) { at = action.id; seen += at }
        }
        assertEquals(ids.toSet(), seen)
    }

    @Test
    fun theNumberGridIsWalkedAlongItsFiveColumns() {
        val order = choiceIds(listOf("n1", "n2", "n3", "n4", "n5", "n6", "n7"), numbers = true)
        assertEquals(5, order.columns)
        assertEquals(AnswerAction.Move("n6"), order.key("n1", AnswerKey.DOWN))
        assertEquals(AnswerAction.Move("n7"), order.key("n6", AnswerKey.NEXT))
        assertEquals("Tab leaves the grid after the last tile", AnswerAction.Ignore, order.key("n7", AnswerKey.NEXT))
        assertEquals("down from a short last row lands on the last digit", AnswerAction.Move("n7"), order.key("n2", AnswerKey.DOWN))
    }

    @Test
    fun enterAndSpaceChooseWhatIsFocusedAndEscapeLeaves() {
        val order = AnswerOrder(listOf("yes", "no", "water"), 3)
        assertEquals(AnswerAction.Choose("no"), order.key("no", AnswerKey.SELECT))
        assertEquals(AnswerAction.Leave, order.key("yes", AnswerKey.ESCAPE))
        assertEquals("a key the flow does not know is handed back", AnswerAction.Ignore, order.key("nothing", AnswerKey.SELECT))
    }

    @Test
    fun theWholeBarIsWalkedByKeysToAnAnswer() {
        val ids = answerBarIds(signing = false, statement = false, next = false, rights = true)
        val order = AnswerOrder(ids, 4)
        // Tab past No to Don't understand, then Space chooses it.
        val keys = List(2) { AnswerKey.NEXT } + listOf(AnswerKey.SELECT)
        val actions = walk(order, "yes", keys)
        assertEquals(AnswerAction.Choose(DONT_UNDERSTAND), actions.last())
        assertEquals(2, actions.count { it is AnswerAction.Move })
    }

    @Test
    fun theUnsureAnswerIsReachedFromNo() {
        val order = AnswerOrder(answerBarIds(signing = false, statement = false, next = false, rights = true), 4)
        assertEquals(AnswerAction.Move("no"), order.key("yes", AnswerKey.NEXT))
        assertEquals(AnswerAction.Move(DONT_UNDERSTAND), order.key("no", AnswerKey.NEXT))
        assertEquals(AnswerAction.Choose(DONT_UNDERSTAND), order.key(DONT_UNDERSTAND, AnswerKey.SELECT))
    }

    @Test
    fun dwellMovesOneControlAtATimeAndNeverSkips() {
        val order = AnswerOrder(listOf("yes", "no", "water"), 3)
        val scan = SwitchScan(order, SwitchAccess.DWELL)
        val start = scan.start(0)
        val (early, none) = scan.tick(start, SWITCH_DWELL_MS - 1)
        assertNull("a dwell that has not finished leaves the highlight alone", none)
        assertEquals(0, early.at)

        val (second, first) = scan.tick(early, SWITCH_DWELL_MS)
        assertEquals(SwitchAction.Move("no"), first)
        val (third, next) = scan.tick(second, SWITCH_DWELL_MS * 2)
        assertEquals(SwitchAction.Move("water"), next)
        val (_, wrapped) = scan.tick(third, SWITCH_DWELL_MS * 3)
        assertEquals("after the last control the scan starts again", SwitchAction.Move("yes"), wrapped)
    }

    @Test
    fun aDwellPressChoosesWhatIsLit() {
        val order = AnswerOrder(listOf("yes", "no", "water"), 3)
        val scan = SwitchScan(order, SwitchAccess.DWELL)
        val (lit, chosen) = scan.press(scan.start(0), 10)
        assertEquals(SwitchAction.Choose("yes"), chosen)
        val (moved, _) = scan.tick(lit, SWITCH_DWELL_MS)
        assertEquals(1, moved.at)
        assertEquals("after the dwell the next press chooses the next control", SwitchAction.Choose("no"), scan.press(moved, SWITCH_DWELL_MS + 1).second)
    }

    @Test
    fun aStepSwitchTapAdvancesAndAHoldChooses() {
        val order = AnswerOrder(listOf("yes", "no", "water"), 3)
        val scan = SwitchScan(order, SwitchAccess.STEP)
        val (pressed, none) = scan.press(scan.start(0), 100)
        assertNull(none)
        val (advanced, tap) = scan.up(pressed, 200)
        assertEquals(SwitchAction.Move("no"), tap)
        assertEquals(1, advanced.at)

        val (heldDown, _) = scan.press(advanced, 1_000)
        val (_, hold) = scan.up(heldDown, 1_000 + SWITCH_HOLD_MS)
        assertEquals(SwitchAction.Choose("no"), hold)
    }

    @Test
    fun aSwitchOffIgnoresTheSwitch() {
        val order = AnswerOrder(listOf("yes", "no"), 2)
        val scan = SwitchScan(order, SwitchAccess.OFF)
        assertNull(scan.press(scan.start(0), 10).second)
        assertNull(scan.tick(scan.start(0), SWITCH_DWELL_MS * 4).second)
    }

    @Test
    fun theSwitchWalksTheSameBarTheKeyboardDoes() {
        val ids = answerBarIds(signing = false, statement = false, next = false, rights = false)
        val order = AnswerOrder(ids, 4)
        val scan = SwitchScan(order, SwitchAccess.STEP)
        var state = scan.start(0)
        val seen = mutableListOf(scan.id(state))
        // Four taps of one switch, each press and release, one control at a time.
        repeat(4) { i ->
            val (down, _) = scan.press(state, i * 1_000L + 10)
            val (up, action) = scan.up(down, i * 1_000L + 100)
            state = up
            assertTrue("a tap moves exactly one control: ${action}", action is SwitchAction.Move)
            seen += scan.id(state)
        }
        assertEquals(ids.take(5), seen)
    }
}
