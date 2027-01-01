package rykode.puff

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.hypot

object PuffPressTiming {
    /** How far something [width] dp wide dips: the smaller, the further. */
    fun pressScale(width: Float) = if (width > 260) 0.985f else if (width > 90) 0.955f else 0.88f

    const val PRESS = 0.14f
    val pressEase = gsapEase("power2.out")
    const val RELEASE = 0.8f
    val releaseEase = gsapEase("elastic.out(1.15, 0.32)")
    const val RIPPLE = 0.6f
    val rippleEase = gsapEase("power2.out")
    const val RIPPLE_ALPHA = 0.18f
    const val FOCUS_ALPHA = 0.1f
    const val HOVER_ALPHA = 0.08f
    const val RIPPLE_MIN_WIDTH = 18f
    const val RIPPLE_MIN_HEIGHT = 14f

    /** A ripple grows until it covers the whole, wherever it began. */
    fun rippleRadius(width: Float, height: Float) = hypot(width, height)
}

/** Clickable, with Puff's press in place of Android's own indication. */
@Composable
fun Modifier.puffClickable(
    shape: Shape = RectangleShape,
    rippleColor: Color = Color.Gray,
    enabled: Boolean = true,
    ripple: Boolean = true,
    role: Role? = Role.Button,
    onClickLabel: String? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    onClick: () -> Unit,
): Modifier = puffPress(interactionSource, shape, rippleColor, ripple)
    .puffFocus(interactionSource, shape, rippleColor)
    .clickable(interactionSource, indication = null, enabled = enabled, onClickLabel = onClickLabel, role = role, onClick = onClick)

/** A tint while the keyboard is on it or a pointer over it, for a click of your own that has no indication. Material's buttons have theirs. */
@Composable
fun Modifier.puffFocus(source: InteractionSource, shape: Shape = RectangleShape, color: Color = Color.Gray): Modifier {
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val alpha = if (focused) PuffPressTiming.FOCUS_ALPHA else if (hovered) PuffPressTiming.HOVER_ALPHA else return this
    return drawWithContent {
        drawContent()
        drawOutline(shape.createOutline(size, layoutDirection, this), color.copy(alpha = color.alpha * alpha))
    }
}

/** What a press does: down, back past its size, and a ripple from the finger. A scroll lets go of it. */
@Composable
fun Modifier.puffPress(source: InteractionSource, shape: Shape = RectangleShape, rippleColor: Color = Color.Gray, ripple: Boolean = true): Modifier {
    val motion by rememberUpdatedState(LocalPuffMotion.current)
    val ripples by rememberUpdatedState(ripple)
    val density = LocalDensity.current.density
    val scale = remember { Animatable(1f) }
    val rings = remember { mutableStateListOf<Ring>() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(source, density) {
        var down: Job? = null
        var up: Job? = null
        val rippling = mutableListOf<Job>()
        // Another source took over from one still pressed.
        if (scale.value != 1f) up = launch { scale.animateTo(1f, motion.tween(PuffPressTiming.RELEASE, PuffPressTiming.releaseEase)) }
        source.interactions.collect { touch ->
            when (touch) {
                is PressInteraction.Press -> {
                    up?.cancel()
                    val width = size.width / density
                    val height = size.height / density
                    if (motion.pressOn) down = launch { scale.animateTo(PuffPressTiming.pressScale(width), motion.tween(PuffPressTiming.PRESS, PuffPressTiming.pressEase)) }
                    if (ripples && motion.rippleOn && width >= PuffPressTiming.RIPPLE_MIN_WIDTH && height >= PuffPressTiming.RIPPLE_MIN_HEIGHT) {
                        rippling.removeAll { it.isCompleted }
                        rippling += launch {
                            val ring = Ring(touch.pressPosition)
                            rings += ring
                            try {
                                ring.run.animateTo(1f, motion.tween(PuffPressTiming.RIPPLE, PuffPressTiming.rippleEase))
                            } finally {
                                rings -= ring
                            }
                        }
                    }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    // In a list Android tells of a quick tap only once it is over: the dip is still shown.
                    val going = down.takeIf { touch is PressInteraction.Release }
                    if (touch is PressInteraction.Cancel) {
                        down?.cancel()
                        rippling.forEach { it.cancel() }
                    }
                    up = launch {
                        going?.join()
                        scale.animateTo(1f, motion.tween(PuffPressTiming.RELEASE, PuffPressTiming.releaseEase))
                    }
                }
            }
        }
    }
    return onSizeChanged { size = it }.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }.drawWithContent {
        drawContent()
        if (rings.isEmpty()) return@drawWithContent
        val edge = Path().apply { addOutline(shape.createOutline(this@drawWithContent.size, layoutDirection, this@drawWithContent)) }
        clipPath(edge) {
            for (ring in rings) {
                val t = ring.run.value
                drawCircle(rippleColor.copy(alpha = rippleColor.alpha * PuffPressTiming.RIPPLE_ALPHA * (1 - t)), PuffPressTiming.rippleRadius(this.size.width, this.size.height) * t, ring.at)
            }
        }
    }
}

private class Ring(val at: Offset, val run: Animatable<Float, AnimationVector1D> = Animatable(0f))
