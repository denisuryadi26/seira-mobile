package bot.seira.companion.ui

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import bot.seira.companion.briefing.BriefBinding
import bot.seira.companion.core.BriefingCard
import bot.seira.companion.core.BriefingOpen
import bot.seira.companion.core.BriefingThread
import bot.seira.companion.core.BriefingView
import bot.seira.companion.core.Session
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BriefingScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val act = BriefingCard(id = "a", kind = "email", title = "Invoice question", text = "Dewi waits.", why = "2 days", swipe = "act", accept = "Draft a reply")
    private val question = BriefingCard(
        id = "q", kind = "question", title = "Which plan?", text = "A bot waits.", swipe = "open",
        open = BriefingOpen(botId = "b", threadId = "t"),
    )

    private val skipped = mutableListOf<String>()
    private val later = mutableListOf<String>()
    private val primary = mutableListOf<String>()
    private val primaryBindings = mutableListOf<BriefBinding>()
    private val skippedBindings = mutableListOf<BriefBinding>()
    private val opened = mutableListOf<BriefBinding>()
    private val first = BriefBinding(Session.AccessBinding(Session.RuntimeBinding("c1", 1), 1), 0)
    private val second = BriefBinding(Session.AccessBinding(Session.RuntimeBinding("c1", 1), 1), 1)
    private var rendered by mutableStateOf<BriefBinding?>(first)
    private val snackbar = SnackbarHostState()
    private val undone = mutableListOf<Boolean>()

    private fun show(view: BriefingView?, loaded: Boolean = true, offerUndo: Boolean = false) {
        compose.setContent {
            CompanionTheme {
                BriefingDeckContent(
                    view = view,
                    binding = rendered,
                    loaded = loaded,
                    busy = false,
                    failed = false,
                    attempt = 0,
                    onBack = {},
                    onSkip = { card, bound -> skipped += card.id; skippedBindings += bound },
                    onLater = { card, _ -> later += card.id },
                    onPrimary = { card, bound -> primary += card.id; primaryBindings += bound },
                    onOpenBrief = { _, bound -> opened += bound },
                    undoBar = { BriefingUndoBar(snackbar) },
                )
                if (offerUndo) LaunchedEffect(Unit) { undone += snackbar.offerUndo("Skipped", "Undo") }
            }
        }
    }

    @Test
    fun showsTheFirstCardWithSkipLaterAndTheMainButton() {
        show(BriefingView(summary = listOf("2 emails wait"), cards = listOf(act, question)))

        compose.onNodeWithText("Your morning").assertIsDisplayed()
        compose.onNodeWithText("2 emails wait").assertIsDisplayed()
        compose.onNodeWithText("Invoice question").assertIsDisplayed()
        compose.onNodeWithText("Which plan?").assertDoesNotExist()
        compose.onNodeWithTag(BRIEFING_PRIMARY_TAG).assertIsDisplayed()
        compose.onNodeWithText("Draft a reply").assertExists()
        compose.onNodeWithTag(BRIEFING_SKIP_TAG).assertIsDisplayed()
        compose.onNodeWithTag(BRIEFING_LATER_TAG).assertIsDisplayed()
    }

    @Test
    fun theButtonsReachTheirHandlers() {
        show(BriefingView(cards = listOf(act)))

        compose.onNodeWithTag(BRIEFING_PRIMARY_TAG).performClick()
        compose.onNodeWithTag(BRIEFING_SKIP_TAG).performClick()
        compose.onNodeWithTag(BRIEFING_LATER_TAG).performClick()

        assertEquals(listOf("a"), primary)
        assertEquals(listOf("a"), skipped)
        assertEquals(listOf("a"), later)
    }

    @Test
    fun aQuestionCardsMainButtonOnlyOpens() {
        show(BriefingView(cards = listOf(question)))
        compose.onNodeWithText("Open").assertExists()
    }

    @Test
    fun aLongSwipeRightTakesTheMainAction() {
        show(BriefingView(cards = listOf(act)))
        compose.onNodeWithTag(BRIEFING_CARD_TAG).performTouchInput { swipeRight(startX = width * 0.2f, endX = width * 0.9f) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(listOf("a"), primary)
        assertEquals(emptyList<String>(), skipped)
    }

    @Test
    fun aLongSwipeLeftSkips() {
        show(BriefingView(cards = listOf(act)))
        compose.onNodeWithTag(BRIEFING_CARD_TAG).performTouchInput { swipeLeft(startX = width * 0.8f, endX = width * 0.1f) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertEquals(listOf("a"), skipped)
        assertEquals(emptyList<String>(), primary)
    }

    @Test
    fun anEmptyDeckSaysAllCaughtUpAndOffersTheBrief() {
        show(BriefingView(cards = emptyList(), home = BriefingThread("b", "t")))
        compose.onNodeWithTag(BRIEFING_DONE_TAG).assertIsDisplayed()
        compose.onNodeWithText("You're all caught up").assertIsDisplayed()
        compose.onNodeWithTag(BRIEFING_OPEN_BRIEF_TAG).assertIsDisplayed()
    }

    @Test
    fun anEmptyDeckWithoutAHomeOffersNoBriefButton() {
        show(BriefingView(cards = emptyList()))
        compose.onNodeWithTag(BRIEFING_OPEN_BRIEF_TAG).assertDoesNotExist()
    }

    @Test
    fun aButtonHandsBackTheBindingTheCardWasRenderedWith() {
        show(BriefingView(cards = listOf(act)))

        compose.onNodeWithTag(BRIEFING_PRIMARY_TAG).performClick()
        compose.onNodeWithTag(BRIEFING_SKIP_TAG).performClick()

        assertEquals(listOf(first), primaryBindings)
        assertEquals(listOf(first), skippedBindings)
    }

    @Test
    fun aNewBindingRendersTheCardAgainForTheNewBinding() {
        show(BriefingView(cards = listOf(act)))
        rendered = second
        compose.waitForIdle()

        compose.onNodeWithTag(BRIEFING_PRIMARY_TAG).performClick()

        assertEquals(listOf(second), primaryBindings)
    }

    @Test
    fun aSwipeStartedForOneBindingNeverActsForAnother() {
        show(BriefingView(cards = listOf(act)))
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(BRIEFING_CARD_TAG).performTouchInput { swipeRight(startX = width * 0.2f, endX = width * 0.9f) }
        rendered = second
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        assertEquals(emptyList<BriefBinding>(), primaryBindings.filter { it != first })
    }

    @Test
    fun theBriefButtonHandsBackTheBindingOfTheEmptyDeck() {
        show(BriefingView(cards = emptyList(), home = BriefingThread("b", "t")))

        compose.onNodeWithTag(BRIEFING_OPEN_BRIEF_TAG).performClick()

        assertEquals(listOf(first), opened)
    }

    @Test
    fun theUndoOfferLeavesTheButtonsOfTheNextCardFree() {
        show(BriefingView(cards = listOf(act)), offerUndo = true)

        compose.onNodeWithText("Skipped").assertIsDisplayed()
        val offer = compose.onNodeWithTag(BRIEFING_UNDO_TAG).getUnclippedBoundsInRoot()
        val main = compose.onNodeWithTag(BRIEFING_PRIMARY_TAG).getUnclippedBoundsInRoot()
        assertTrue("offer ends at ${offer.bottom}, button starts at ${main.top}", offer.bottom <= main.top)
        compose.onNodeWithTag(BRIEFING_SKIP_TAG).performClick()
        assertEquals(listOf("a"), skipped)
    }

    @Test
    fun aSwipeTakesTheUndoOfferAwayWithoutUndoing() {
        show(BriefingView(cards = listOf(act)), offerUndo = true)

        compose.onNodeWithTag(BRIEFING_UNDO_TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()

        compose.onNodeWithText("Skipped").assertDoesNotExist()
        assertEquals(listOf(false), undone)
    }

    @Test
    fun theUndoOfferEndsByItselfAfterTenSeconds() {
        compose.mainClock.autoAdvance = false
        show(BriefingView(cards = listOf(act)), offerUndo = true)
        compose.mainClock.advanceTimeBy(9_000)
        compose.onNodeWithText("Skipped").assertExists()

        compose.mainClock.advanceTimeBy(2_500)

        compose.onNodeWithText("Skipped").assertDoesNotExist()
        assertEquals(listOf(false), undone)
    }

    @Test
    fun theUndoButtonTakesTheOffer() {
        show(BriefingView(cards = listOf(act)), offerUndo = true)
        compose.onNodeWithText("Undo").performClick()
        compose.waitForIdle()
        assertEquals(listOf(true), undone)
    }
}
