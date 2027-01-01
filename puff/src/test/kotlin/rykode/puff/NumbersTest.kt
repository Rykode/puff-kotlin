package rykode.puff

import androidx.compose.animation.core.Easing
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The numbers must be those of the Flutter package, which wrote puff-numbers.json. */
class NumbersTest {
    private val numbers = JSONObject(javaClass.getResource("/puff-numbers.json")!!.readText())
    private val steps = List(21) { it / 20f }

    private fun JSONArray.floats() = List(length()) { getDouble(it).toFloat() }

    /** Flutter stops looking along a CSS curve within .001 of the place, so a steep one is a little off there. */
    private fun same(what: String, expected: JSONArray, actual: List<Float>, within: Float = 1.5e-3f) {
        assertEquals(what, expected.length(), actual.size)
        expected.floats().zip(actual).forEachIndexed { i, (a, b) -> assertEquals("$what [$i]", a, b, (kotlin.math.abs(a) * 1e-3f).coerceAtLeast(within)) }
    }

    private fun PuffPose.list() = listOf(opacity, x, y, xPercent, yPercent, scale, scaleX, scaleY, rotation, blur, clipBottom)

    private fun samePoses(what: String, expected: JSONArray, pose: (Int) -> PuffPose) = repeat(expected.length()) { same("$what at $it", expected.getJSONArray(it), pose(it).list()) }

    private fun Easing.sampled() = steps.map(::transform)

    @Test
    fun curves() {
        val css = mapOf(
            "css.spring" to PuffCurves.spring, "css.outExpo" to PuffCurves.outExpo, "css.easeIn" to PuffCurves.easeIn, "css.easeOut" to PuffCurves.easeOut,
            "css.easeInOut" to PuffCurves.easeInOut, "css.spin" to PuffCurves.spin, "css.drag" to PuffDragFeel.curve,
        )
        val curves = numbers.getJSONObject("curves")
        assertTrue(curves.length() > 30)
        for (name in curves.keys()) same(name, curves.getJSONArray(name), (css[name] ?: gsapEase(name)).sampled(), if (name in css) 6e-3f else 1.5e-3f)
    }

    private fun layer(what: String, expected: JSONObject, layer: PuffLayer) {
        assertEquals("$what enterEnd", expected.getDouble("enterEnd"), layer.enterEnd.toDouble(), 1e-5)
        assertEquals("$what exitEnd", expected.getDouble("exitEnd"), layer.exitEnd.toDouble(), 1e-5)
        samePoses("$what enter", expected.getJSONArray("enter")) { layer.poseAt(steps[it] * layer.enterEnd, false, 0f) }
        samePoses("$what exit", expected.getJSONArray("exit")) { layer.poseAt(steps[it] * layer.exitEnd, true, layer.enterEnd) }
        samePoses("$what cut short", expected.getJSONArray("cutShort")) { layer.poseAt(steps[it] * layer.exitEnd, true, layer.enterEnd / 3) }
    }

    private fun cascade(what: String, expected: JSONObject, cascade: PuffCascade) {
        assertEquals("$what maxEnd", expected.getDouble("maxEnd"), cascade.maxEnd.toDouble(), 1e-5)
        for (count in listOf(1, 5, 40)) {
            val lines = expected.getJSONArray("$count")
            assertTrue(lines.length() > 0)
            repeat(lines.length()) { i ->
                val line = lines.getJSONObject(i)
                val index = line.getInt("index")
                // A line past the limit is at rest at once, so when it "starts" means nothing.
                assertEquals("$what start of $index of $count", line.getDouble("start"), cascade.startOf(index, count).toDouble(), 1e-5)
                samePoses("$what $index of $count", line.getJSONArray("poses")) { cascade.poseAt(index, count, steps[it] * cascade.maxEnd) }
            }
        }
    }

    @Test
    fun presence() {
        val specs = with(PuffPresenceSpecs) {
            mapOf("modal" to modal, "popover" to popover, "popoverUp" to popoverUp, "tooltip" to tooltip, "panel" to panel, "backdrop" to backdrop, "toast" to toast)
        }
        val all = numbers.getJSONObject("presence")
        assertEquals(specs.keys, all.keys().asSequence().toSet())
        for ((name, spec) in specs) {
            val expected = all.getJSONObject(name)
            assertEquals(name, expected.getDouble("enterLength"), spec.enterLength.toDouble(), 1e-5)
            assertEquals(name, expected.getDouble("exitLength"), spec.exitLength.toDouble(), 1e-5)
            layer("$name layer", expected.getJSONObject("layer"), spec.layer)
            layer("$name inner", expected.getJSONObject("inner"), spec.inner)
            assertEquals(name, expected.has("cascade"), spec.cascade != null)
            spec.cascade?.let { cascade(name, expected.getJSONObject("cascade"), it) }
        }
        val cascades = numbers.getJSONObject("cascades")
        cascade("labels", cascades.getJSONObject("sidebarLabels"), PuffPresenceSpecs.sidebarLabels)
        cascade("fold", cascades.getJSONObject("disclosureItems"), PuffPresenceSpecs.disclosureItems)
    }

    @Test
    fun icons() {
        val curved = setOf(PuffIconAnimation.Spin, PuffIconAnimation.TurnQuarter, PuffIconAnimation.TurnEighth, PuffIconAnimation.Launch, PuffIconAnimation.Rise)
        val all = numbers.getJSONObject("icons")
        assertEquals(PuffIconAnimation.entries.size, all.length())
        for (icon in PuffIconAnimation.entries) {
            val expected = all.getJSONObject(icon.name.replaceFirstChar(Char::lowercase))
            assertEquals(icon.name, expected.getDouble("seconds"), icon.seconds.toDouble(), 1e-5)
            val poses = expected.getJSONArray("poses")
            repeat(poses.length()) { i -> same("$icon at $i", poses.getJSONArray(i), icon.pose(steps[i]).run { listOf(dx, dy, rotation, scaleX, scaleY) }, if (icon in curved) 2e-2f else 1e-4f) }
        }
    }

    @Test
    fun reveal() {
        val all = numbers.getJSONArray("reveal")
        assertEquals(48, all.length())
        repeat(all.length()) {
            val expected = all.getJSONObject(it)
            fun upper(key: String) = expected.getString(key).replaceFirstChar(Char::uppercase)
            val spec = puffRevealSpec(PuffRevealKind.valueOf(upper("kind")), PuffViewEntrance.valueOf(upper("entrance")), expected.getBoolean("fromScroll"), expected.getBoolean("blur"))
            same("$expected from", expected.getJSONArray("from"), spec.from.list())
            assertEquals(expected.getDouble("seconds"), spec.seconds.toDouble(), 1e-5)
            same("$expected ease", expected.getJSONArray("ease"), spec.ease.sampled())
        }
        same("delay", numbers.getJSONArray("revealDelay"), List(40) { PuffRevealTiming.delay(it, PuffRevealTiming.VIEW_DELAY) })
        same("scroll delay", numbers.getJSONArray("scrollDelay"), List(40) { PuffRevealTiming.scrollDelay(it) })
    }

    @Test
    fun pressAndFold() {
        val press = numbers.getJSONObject("press")
        for (width in listOf(10, 90, 91, 260, 261, 900)) assertEquals(press.getDouble("$width"), PuffPressTiming.pressScale(width.toFloat()).toDouble(), 1e-5)
        assertEquals(press.getDouble("down"), PuffPressTiming.PRESS.toDouble(), 1e-5)
        assertEquals(press.getDouble("release"), PuffPressTiming.RELEASE.toDouble(), 1e-5)
        assertEquals(press.getDouble("ripple"), PuffPressTiming.RIPPLE.toDouble(), 1e-5)
        assertEquals(press.getDouble("rippleAlpha"), PuffPressTiming.RIPPLE_ALPHA.toDouble(), 1e-5)
        same("down", press.getJSONArray("pressEase"), PuffPressTiming.pressEase.sampled())
        same("release", press.getJSONArray("releaseEase"), PuffPressTiming.releaseEase.sampled())
        same("ripple", press.getJSONArray("rippleEase"), PuffPressTiming.rippleEase.sampled())
        val fold = numbers.getJSONObject("disclosure")
        assertEquals(fold.getDouble("open"), PuffDisclosureTiming.OPEN.toDouble(), 1e-5)
        assertEquals(fold.getDouble("close"), PuffDisclosureTiming.CLOSE.toDouble(), 1e-5)
    }

    @Test
    fun speedAndReducedMotion() {
        val all = numbers.getJSONArray("motion")
        assertEquals(24, all.length())
        repeat(all.length()) {
            val expected = all.getJSONObject(it)
            val prefs = PuffMotionPrefs(PuffMotionIntensity.valueOf(expected.getString("intensity").replaceFirstChar(Char::uppercase)), expected.getDouble("speed").toFloat())
            val motion = PuffMotionData(prefs, expected.getBoolean("reduced"))
            assertEquals("$expected", expected.getBoolean("off"), motion.off)
            assertEquals("$expected", expected.getBoolean("press"), motion.pressOn)
            assertEquals("$expected", expected.getBoolean("ripple"), motion.rippleOn)
            assertEquals("$expected", expected.getBoolean("entrance"), motion.entranceOn)
            if (motion.off) {
                // Flutter takes less than a frame then; here it is none.
                assertEquals(0, motion.ms(0.3f))
                return@repeat
            }
            assertEquals("$expected", expected.getDouble("gsap"), motion.ms(0.3f).toDouble(), 0.51)
            assertEquals("$expected", expected.getDouble("css"), motion.ms(0.3f).toDouble(), 0.51)
        }
    }

    @Test
    fun limitsAndLengths() {
        val limits = numbers.getJSONObject("limits")
        val here = mapOf(
            "maxBatch" to PuffRevealTiming.MAX_BATCH, "blurLimit" to PuffRevealTiming.BLUR_LIMIT, "paneFade" to PuffRevealTiming.PANE_FADE, "viewDelay" to PuffRevealTiming.VIEW_DELAY,
            "rippleDiameter" to PuffPressTiming.rippleRadius(30f, 40f) * 2, "rippleMinWidth" to PuffPressTiming.RIPPLE_MIN_WIDTH, "rippleMinHeight" to PuffPressTiming.RIPPLE_MIN_HEIGHT,
            "liftScale" to PuffDragFeel.LIFT_SCALE, "lift" to PuffDragFeel.LIFT, "drop" to PuffDragFeel.DROP, "reflow" to PuffDragFeel.REFLOW, "ghost" to PuffDragFeel.GHOST_OPACITY,
            "color" to PuffDurations.COLOR, "interactive" to PuffDurations.INTERACTIVE, "progress" to PuffDurations.PROGRESS, "iconTransform" to PuffDurations.ICON_TRANSFORM,
            "iconPress" to PuffDurations.ICON_PRESS, "focusPop" to PuffDurations.FOCUS_POP,
        )
        assertEquals(here.keys, limits.keys().asSequence().toSet())
        for ((name, value) in here) assertEquals(name, limits.getDouble(name), value.toDouble(), 1e-5)
    }

    @Test
    fun reels() {
        assertEquals(3f, reelTarget(0f, 3, 1))
        assertEquals(-7f, reelTarget(0f, 3, -1))
        assertEquals(12f, reelTarget(9f, 2, 1))
        assertEquals(9f, reelTarget(9f, 9, 1))
        assertEquals(-11f, reelTarget(-7f, 9, -1))
    }
}
