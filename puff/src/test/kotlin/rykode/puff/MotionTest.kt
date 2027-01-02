package rykode.puff

import android.content.Context
import android.graphics.Insets
import android.provider.Settings
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w400dp-h800dp")
class MotionTest {
    @get:Rule
    val rule = createComposeRule()

    private fun width(tag: String) = rule.onNodeWithTag(tag).getBoundsInRoot().width.value

    private fun top(tag: String) = rule.onNodeWithTag(tag).getBoundsInRoot().top.value

    /** A change made while the clock stands still. */
    private fun change(what: () -> Unit) {
        rule.runOnUiThread(what)
        Snapshot.sendApplyNotifications()
    }

    /** A jump of the clock lays nothing out on the way, which what waits to come into view needs. */
    private fun frames(count: Int) = repeat(count) {
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
    }

    private fun gone(tag: String) = rule.onNodeWithTag(tag).assertDoesNotExist()

    @Test
    fun aMenuStaysUntilItHasLeft() {
        var open by mutableStateOf(true)
        var exits = 0
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PuffMotion { PuffPresence(open, PuffPresenceSpecs.popover, onExited = { exits++ }) { Box(Modifier.size(100.dp).testTag("menu")) } }
        }
        rule.mainClock.advanceTimeByFrame()
        assertTrue("starts small, was ${width("menu")}", width("menu") < 96.5f)
        rule.mainClock.advanceTimeBy(600)
        assertEquals(100f, width("menu"), 0.1f)
        change { open = false }
        rule.mainClock.advanceTimeBy(64)
        // Still drawn, but no longer there to be read or pressed.
        gone("menu")
        assertEquals(0, exits)
        rule.mainClock.advanceTimeBy(200)
        assertEquals(1, exits)
    }

    @Test
    fun aMenuReopenedAsItLeavesComesBack() {
        var open by mutableStateOf(true)
        rule.setContent { PuffMotion { PuffPresence(open, PuffPresenceSpecs.popover) { Box(Modifier.size(100.dp).testTag("menu")) } } }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        change { open = false }
        rule.mainClock.advanceTimeBy(48)
        change { open = true }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(100f, width("menu"), 0.1f)
    }

    @Test
    fun withMotionOffThingsComeAndGoAtOnce() {
        var open by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PuffMotion(osReduced = true) { PuffPresence(open, PuffPresenceSpecs.toast) { Box(Modifier.size(100.dp).testTag("toast")) } }
        }
        change { open = true }
        frames(3)
        assertEquals(100f, width("toast"), 0.1f)
        change { open = false }
        frames(3)
        gone("toast")
    }

    /** The colour of the middle of [tag]. */
    private fun colour(tag: String) = rule.onNodeWithTag(tag).captureToImage().toPixelMap().let { it[it.width / 2, it.height / 2] }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theKeyboardShowsWhereItIs() {
        val source = MutableInteractionSource()
        val focus = FocusInteraction.Focus()
        rule.setContent { PuffMotion { Box(Modifier.size(50.dp).testTag("button").puffClickable(rippleColor = Color.Black, interactionSource = source) {}.background(Color.White)) } }
        rule.waitForIdle()
        assertEquals(Color.White, colour("button"))
        change { source.tryEmit(focus) }
        rule.waitForIdle()
        assertEquals(0.9f, colour("button").red, 0.01f)
        change { source.tryEmit(FocusInteraction.Unfocus(focus)) }
        rule.waitForIdle()
        assertEquals(Color.White, colour("button"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun realFocusStaysAndShows() {
        val ask = FocusRequester()
        lateinit var keys: InputModeManager
        rule.setContent {
            keys = LocalInputModeManager.current
            PuffMotion { Box(Modifier.size(50.dp).testTag("button").focusRequester(ask).puffClickable(rippleColor = Color.Black) {}.background(Color.White)) }
        }
        rule.runOnIdle { assertTrue(keys.requestInputMode(InputMode.Keyboard)) }
        rule.runOnIdle { ask.requestFocus() }
        frames(5)
        rule.onNodeWithTag("button").assertIsFocused()
        assertEquals(0.9f, colour("button").red, 0.01f)
    }

    @Test
    fun aPressDipsAndComesBack() {
        var clicks = 0
        rule.mainClock.autoAdvance = false
        rule.setContent { PuffMotion { Box(Modifier.puffClickable { clicks++ }) { Box(Modifier.size(50.dp).testTag("button")) } } }
        rule.onNodeWithTag("button", useUnmergedTree = true).performTouchInput { down(center) }
        rule.mainClock.advanceTimeBy(300)
        assertEquals(44f, rule.onNodeWithTag("button", useUnmergedTree = true).getBoundsInRoot().width.value, 0.2f)
        rule.onNodeWithTag("button", useUnmergedTree = true).performTouchInput { up() }
        rule.mainClock.advanceTimeBy(80)
        assertTrue("springs past its size", rule.onNodeWithTag("button", useUnmergedTree = true).getBoundsInRoot().width.value > 50.5f)
        rule.mainClock.advanceTimeBy(800)
        assertEquals(50f, rule.onNodeWithTag("button", useUnmergedTree = true).getBoundsInRoot().width.value, 0.1f)
        assertEquals(1, clicks)
    }

    @Test
    fun aDisabledButtonDoesNothing() {
        var clicks = 0
        rule.setContent { PuffMotion { Box(Modifier.puffClickable(enabled = false) { clicks++ }.testTag("button")) { Box(Modifier.size(50.dp)) } } }
        rule.onNodeWithTag("button").performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun aFoldKeepsWhatIsInIt() {
        var open by mutableStateOf(false)
        var built = 0
        var closed = 0
        rule.setContent {
            PuffMotion {
                Column(Modifier.testTag("page")) {
                    PuffDisclosure(open, onClosed = { closed++ }) {
                        remember { built++ }
                        Box(Modifier.size(100.dp).testTag("inside"))
                    }
                }
            }
        }
        rule.onNodeWithTag("page").assertHeightIsEqualTo(0.dp)
        assertEquals(0, built)
        open = true
        rule.onNodeWithTag("page").assertHeightIsEqualTo(100.dp)
        open = false
        rule.onNodeWithTag("page").assertHeightIsEqualTo(0.dp)
        gone("inside")
        assertEquals(1, closed)
        open = true
        rule.onNodeWithTag("inside").assertIsDisplayed()
        assertEquals(1, built)
    }

    @Test
    fun aPagesItemsArriveInOrderAndTheRestWhenScrolledTo() {
        val scroll = ScrollState(0)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PuffMotion {
                PuffRevealScope {
                    Column(Modifier.verticalScroll(scroll)) {
                        repeat(12) { Box(Modifier.puffReveal()) { Box(Modifier.fillMaxWidth().height(100.dp).testTag("row$it")) } }
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(150)
        assertTrue("row0 is ahead of row6", top("row0") < top("row6") - 600f)
        rule.mainClock.advanceTimeBy(1500)
        repeat(7) { assertEquals(100f * it, top("row$it"), 0.1f) }
        change { scroll.dispatchRawDelta(10000f) }
        frames(4)
        assertTrue("one scrolled to arrives then", width("row11") < 399f)
        rule.mainClock.advanceTimeBy(1500)
        assertEquals(400f, width("row11"), 0.1f)
    }

    @Test
    fun aRowOfALazyListArrivesOnce() {
        val states = mutableListOf<LazyListState>()
        var target by mutableIntStateOf(0)
        rule.setContent {
            PuffMotion {
                PuffRevealScope {
                    val list = rememberLazyListState().also { states += it }
                    LaunchedEffect(target) { list.scrollToItem(target) }
                    LazyColumn(state = list) {
                        items(60) { Box(Modifier.puffReveal(id = it)) { Box(Modifier.fillMaxWidth().height(100.dp).testTag("row$it")) } }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        change { target = 40 }
        frames(4)
        assertTrue("a new row arrives", width("row40") < 399f)
        rule.mainClock.advanceTimeBy(2000)
        assertEquals(400f, width("row40"), 0.1f)
        change { target = 0 }
        frames(4)
        assertEquals("one met before is just there", 400f, width("row0"), 0.1f)
    }

    @Test
    fun aDialogComesAndGoes() {
        var open by mutableStateOf(false)
        rule.setContent { PuffMotion { PuffDialog(open, { open = false }) { PuffCascadeItem { BasicText("Hello", Modifier.testTag("hello")) } } } }
        gone("hello")
        open = true
        rule.onNodeWithTag("hello").assertIsDisplayed()
        open = false
        rule.waitForIdle()
        gone("hello")
    }

    @Test
    fun aDialogRisesAboveTheKeyboard() {
        var view: View? = null
        rule.setContent { PuffMotion { PuffDialog(true, {}) { view = LocalView.current; Box(Modifier.size(100.dp).testTag("box")) } } }
        val before = top("box")
        rule.runOnUiThread {
            val keyboard = WindowInsets.Builder().setInsets(WindowInsets.Type.ime(), Insets.of(0, 0, 0, 300)).setVisible(WindowInsets.Type.ime(), true).build()
            view!!.rootView.dispatchApplyWindowInsets(keyboard)
        }
        assertEquals(before - 150, top("box"), 1f)
    }

    @Test
    fun aDialogCanKeepOutOfScreenshots() {
        fun secure(policy: SecureFlagPolicy): Boolean {
            val window = mutableStateOf<android.view.Window?>(null)
            shown = { PuffDialog(true, {}, securePolicy = policy) { window.value = (LocalView.current.parent as DialogWindowProvider).window; Box(Modifier.size(100.dp)) } }
            rule.waitForIdle()
            return window.value!!.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0
        }
        rule.setContent { PuffMotion { key(shown) { shown() } } }
        assertEquals(false, secure(SecureFlagPolicy.Inherit))
        assertEquals(true, secure(SecureFlagPolicy.SecureOn))
    }

    private var shown by mutableStateOf<@Composable () -> Unit>({})

    @Test
    fun aMenuUnderItsButtonComesAndGoes() {
        var open by mutableStateOf(false)
        rule.setContent { PuffMotion { Box(Modifier.size(50.dp)) { PuffPopover(open, { open = false }) { Box(Modifier.size(100.dp).testTag("menu")) } } } }
        open = true
        rule.onNodeWithTag("menu").assertIsDisplayed()
        open = false
        rule.waitForIdle()
        gone("menu")
    }

    @Test
    fun aNumberReadsAsWhatItIs() {
        var value by mutableLongStateOf(999)
        rule.setContent { PuffMotion { PuffAnimatedNumber(value, Modifier.testTag("number"), format = { "%,d".format(java.util.Locale.US, it) }) } }
        rule.onNodeWithTag("number").assertTextEquals("999")
        val narrow = width("number")
        value = 1204
        rule.onNodeWithTag("number").assertTextEquals("1,204")
        assertTrue(width("number") > narrow)
        value = 7
        rule.onNodeWithTag("number").assertTextEquals("7")
        assertTrue(width("number") < narrow)
    }

    @Test
    fun aFoldReopenedHalfWayShowsItsLines() {
        var clock: PuffClock? = null
        var open by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PuffMotion { PuffDisclosure(open) { clock = LocalPuffPresence.current!!.clock; Column { repeat(5) { PuffCascadeItem(Modifier.testTag("line$it"), PuffCascadeRole.Disclosure) { Box(Modifier.size(40.dp, 20.dp)) } } } } }
        }
        change { open = true }
        frames(3)
        change { open = false }
        frames(2)
        change { open = true }
        frames(60)
        val lines = List(5) { rule.onNodeWithTag("line$it").getBoundsInRoot().top.value }
        assertEquals(listOf(0f, 20f, 40f, 60f, 80f), lines)
        assertEquals(1f, clock!!.time / PuffPresenceSpecs.disclosureItems.maxEnd, 0.001f)
    }

    @Test
    fun anIconThatChangesAsItPlaysStillComesToRest() {
        var on by mutableStateOf(false)
        rule.mainClock.autoAdvance = false
        rule.setContent { PuffMotion { Box(Modifier.puffIcon(if (on) PuffIconAnimation.Tilt else PuffIconAnimation.Pop, replay = on)) { Box(Modifier.size(100.dp).testTag("icon")) } } }
        frames(2)
        change { on = true }
        frames(5)
        change { on = false }
        frames(5)
        assertTrue("it plays", width("icon") > 101f)
        frames(60)
        assertEquals(100f, width("icon"), 0.1f)
    }

    @Test
    fun aTapOutsideADialogCallsWhatItWasGivenLast() {
        var turn by mutableIntStateOf(1)
        val calls = mutableListOf<Int>()
        rule.setContent {
            val now = turn
            PuffMotion { PuffDialog(true, { calls += now }) { Box(Modifier.size(100.dp).testTag("box")) } }
        }
        fun outside() = rule.onNodeWithTag("box").performTouchInput { down(Offset(-40f, -40f)); up() }
        outside()
        rule.runOnIdle { turn = 2 }
        outside()
        rule.runOnIdle { assertEquals(listOf(1, 2), calls) }
    }

    @Test
    fun anItemWithNoSizeIsNotKeptWaiting() {
        var state: PuffRevealState? = null
        rule.setContent {
            PuffMotion {
                PuffRevealScope {
                    state = LocalPuffReveal.current
                    Column { Box(Modifier.puffReveal()); Box(Modifier.size(50.dp).puffReveal()) }
                }
            }
        }
        rule.runOnIdle { assertEquals(0, state!!.left) }
    }

    @Test
    fun turningScrollRevealOffShowsWhatWaits() {
        var prefs by mutableStateOf(PuffMotionPrefs())
        var state: PuffRevealState? = null
        rule.setContent {
            PuffMotion(prefs) {
                PuffRevealScope {
                    state = LocalPuffReveal.current
                    Column(Modifier.verticalScroll(ScrollState(0))) { repeat(12) { Box(Modifier.puffReveal().fillMaxWidth().height(100.dp)) } }
                }
            }
        }
        rule.runOnIdle { assertEquals(4, state!!.left) }
        prefs = prefs.copy(scrollReveal = false)
        rule.runOnIdle { assertEquals(0, state!!.left) }
    }

    @Test
    fun removingAnimationsInThePhonesSettingsCountsAtOnce() {
        var off: Boolean? = null
        rule.setContent { PuffMotion { off = LocalPuffMotion.current.off } }
        rule.runOnIdle { assertEquals(false, off) }
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        resolver.notifyChange(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), null)
        rule.runOnIdle { assertEquals(true, off) }
    }

    @Test
    fun aPressWhoseSourceIsSwappedLetsGo() {
        var source by mutableStateOf(MutableInteractionSource())
        rule.mainClock.autoAdvance = false
        rule.setContent { PuffMotion { Box(Modifier.puffPress(source)) { Box(Modifier.size(50.dp).testTag("button")) } } }
        frames(1)
        change { source.tryEmit(PressInteraction.Press(Offset.Zero)) }
        frames(15)
        assertEquals(44f, width("button"), 0.1f)
        change { source = MutableInteractionSource() }
        frames(80)
        assertEquals(50f, width("button"), 0.1f)
    }
}
