package rykode.puff

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import java.text.NumberFormat
import kotlin.math.floor
import kotlin.math.roundToInt

/** Rolling numbers keep this pace whatever the speed. */
object PuffNumberTiming {
    const val ROLL_MS = 900
    const val FADE_MS = 450

    val rollEase = CssLinearEase(
        0f, 0.005f, 0.019f, 0.039f, 0.066f, 0.096f, 0.129f, 0.165f, 0.202f, 0.24f, 0.278f, 0.316f, 0.354f, 0.39f, 0.426f, 0.461f, 0.494f, 0.526f, 0.557f, 0.586f, 0.614f, 0.64f, 0.665f, 0.689f, 0.711f, 0.731f, 0.751f, 0.769f, 0.786f, 0.802f, 0.817f, 0.831f, 0.844f, 0.856f, 0.867f, 0.877f, 0.887f, 0.896f, 0.904f, 0.912f, 0.919f, 0.925f, 0.931f, 0.937f, 0.942f, 0.947f, 0.951f, 0.955f, 0.959f, 0.962f, 0.965f, 0.968f, 0.971f, 0.973f, 0.976f, 0.978f, 0.98f, 0.981f, 0.983f, 0.984f, 0.986f, 0.987f, 0.988f, 0.989f, 0.99f, 0.991f, 0.992f, 0.992f, 0.993f, 0.994f, 0.994f, 0.995f, 0.995f, 0.996f, 0.996f, 0.9963f, 0.9967f, 0.9969f, 0.9972f, 0.9975f, 0.9977f, 0.9979f, 0.9981f, 0.9982f, 0.9984f, 0.9985f, 0.9987f, 0.9988f, 0.9989f, 1f,
    )
}

/** A whole number whose digits roll to what it becomes. */
@Composable
fun PuffAnimatedNumber(value: Long, modifier: Modifier = Modifier, style: TextStyle = TextStyle.Default, format: ((Long) -> String)? = null) {
    val locale = LocalLocale.current.platformLocale
    val write = format ?: remember(locale) { NumberFormat.getIntegerInstance(locale).let { f -> { n: Long -> f.format(n) } } }
    val words = write(value)
    val motion = LocalPuffMotion.current
    val measurer = rememberTextMeasurer()
    val last = remember { LastValue(value) }
    val trend = value.compareTo(last.value).let { if (it == 0) last.trend else it }
    last.value = value
    last.trend = trend
    // Each place by how far it is from the end, so that the units stay the units. Places that went stay while they fade.
    val gone = remember { mutableStateListOf<Int>() }
    val places = words.reversed()
    val first = remember { booleanArrayOf(true) }
    val before = remember { intArrayOf(places.length) }
    if (places.length < before[0]) for (at in places.length until before[0]) if (at !in gone) gone += at
    gone.removeAll { it < places.length }
    before[0] = places.length
    val rolling = remember { mutableIntStateOf(0) }
    val total = maxOf(places.length, (gone.maxOrNull() ?: -1) + 1)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier.clearAndSetSemantics { text = AnnotatedString(words) }.fadedEdges(with(LocalDensity.current) { (if (style.fontSize.isSp) style.fontSize else 14.sp).toPx() }) { rolling.intValue > 0 }) {
            for (at in total - 1 downTo 0) key(at) {
                Place(places.getOrNull(at), trend, motion.numbersOn, !first[0], measurer, style, rolling) { gone -= at }
            }
        }
    }
    LaunchedEffect(Unit) { first[0] = false }
}

/** While digits roll they fade out a little above and below the line, which stays as tall as its text. */
private fun Modifier.fadedEdges(em: Float, rolling: () -> Boolean): Modifier {
    val past = (em * 0.165f).roundToInt()
    return layout { measurable, limits ->
        val it = measurable.measure(limits.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        val line = it[FirstBaseline]
        layout(it.width, it.height - past * 2, if (line == AlignmentLine.Unspecified) emptyMap() else mapOf(FirstBaseline to line - past)) { it.place(0, -past) }
    }.graphicsLayer { if (rolling()) compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        if (!rolling()) return@drawWithContent
        val fade = (em * 0.25f / size.height).coerceAtMost(0.5f)
        drawRect(Brush.verticalGradient(0f to Color.Transparent, fade to Color.Black, 1 - fade to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }.layout { measurable, limits ->
        val it = measurable.measure(limits)
        val line = it[FirstBaseline]
        layout(it.width, it.height + past * 2, if (line == AlignmentLine.Unspecified) emptyMap() else mapOf(FirstBaseline to line + past)) { it.place(0, past) }
    }
}

private class LastValue(var value: Long, var trend: Int = 0)

/** Where a digit's reel has to turn to from [from], a place on an endless reel, going the way of [trend]. */
internal fun reelTarget(from: Float, digit: Int, trend: Int): Float {
    val now = floor(from + 0.5f).toInt()
    val at = now.mod(10)
    return (if (trend < 0) now - (at - digit).mod(10) else now + (digit - at).mod(10)).toFloat()
}

@Composable
private fun Place(char: Char?, trend: Int, moves: Boolean, fadesIn: Boolean, measurer: TextMeasurer, style: TextStyle, rolling: MutableIntState, onGone: () -> Unit) {
    val density = LocalDensity.current
    val shown = remember { arrayOf(char ?: '0') }
    if (char != null) shown[0] = char
    val digit = shown[0].digitToIntOrNull()
    // The nought of the script it is written in, or the sign itself.
    val base = shown[0] - (digit ?: 0)
    val glyphs = remember(measurer, style, density, base, digit == null) { List(if (digit == null) 1 else 10) { measurer.measure((base + it).toString(), style) } }
    val reel = remember { Animatable((digit ?: 0).toFloat()) }
    val there = remember { Animatable(if (fadesIn && moves) 0f else 1f) }
    val width = remember { Animatable(if (fadesIn && moves) 0f else 1f) }
    val roll = tween<Float>(PuffNumberTiming.ROLL_MS, easing = PuffNumberTiming.rollEase)
    LaunchedEffect(digit) {
        if (digit == null) return@LaunchedEffect
        if (!moves) {
            reel.snapTo(digit.toFloat())
            return@LaunchedEffect
        }
        rolling.intValue++
        try {
            reel.animateTo(reelTarget(reel.value, digit, trend), roll)
        } finally {
            rolling.intValue--
        }
    }
    LaunchedEffect(char == null) {
        val to = if (char == null) 0f else 1f
        if (moves) there.animateTo(to, tween(PuffNumberTiming.FADE_MS, easing = PuffEase.cssEaseOut)) else there.snapTo(to)
    }
    LaunchedEffect(char == null) {
        val to = if (char == null) 0f else 1f
        if (moves) width.animateTo(to, roll) else width.snapTo(to)
        if (char == null) onGone()
    }
    fun wide(): Float {
        if (glyphs.size == 1) return glyphs[0].size.width.toFloat()
        val low = floor(reel.value)
        val a = glyphs[low.toInt().mod(10)].size.width
        val b = glyphs[(low.toInt() + 1).mod(10)].size.width
        return a + (b - a) * (reel.value - low)
    }
    Box(
        Modifier.graphicsLayer { alpha = there.value.coerceIn(0f, 1f) }.layout { measurable, _ ->
            val w = (wide() * width.value).roundToInt().coerceAtLeast(0)
            val h = glyphs[0].size.height
            val it = measurable.measure(Constraints.fixed(w, h))
            layout(w, h, mapOf(FirstBaseline to glyphs[0].firstBaseline.roundToInt())) { it.place(0, 0) }
        }.drawBehind {
            if (glyphs.size == 1) {
                drawText(glyphs[0])
                return@drawBehind
            }
            val low = floor(reel.value)
            val past = reel.value - low
            for (step in -1..2) {
                // At rest there are no neighbours to be seen.
                if (past == 0f && step != 0) continue
                val glyph = glyphs[(low.toInt() + step).mod(10)]
                drawText(glyph, topLeft = Offset((size.width - glyph.size.width) / 2, (step - past) * size.height))
            }
        },
    )
}
