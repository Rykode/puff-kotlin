package rykode.puff

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin

/** Where an icon is while it plays. Offsets are shares of its size, [rotation] is in radians. */
@Immutable
data class PuffIconPose(val dx: Float = 0f, val dy: Float = 0f, val rotation: Float = 0f, val scaleX: Float = 1f, val scaleY: Float = 1f)

private val inOutCubic = CubicBezierEasing(0.645f, 0.045f, 0.355f, 1f)
private val inOutSine = CubicBezierEasing(0.445f, 0.05f, 0.55f, 0.95f)
private val easeIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)

/** The one short motion an icon plays. [seconds] is at speed 1. */
enum class PuffIconAnimation(val seconds: Float) {
    Pop(0.36f), Beat(0.52f), Spin(0.62f), TurnQuarter(0.42f), TurnEighth(0.42f), Ring(0.62f), Wiggle(0.48f), Hop(0.42f), Blink(0.38f), Tilt(0.42f),
    NudgeUp(0.38f), NudgeDown(0.38f), NudgeLeft(0.38f), NudgeRight(0.38f), Launch(0.52f), Rise(0.9f);

    /** [t] runs 0 to 1. Every motion starts and ends at rest. */
    fun pose(t: Float): PuffIconPose {
        val pi = PI.toFloat()
        val wave = sin(t * pi)
        val decay = (1 - t).pow(1.6f)
        return when (this) {
            Pop -> (1 + 0.22f * wave).let { PuffIconPose(scaleX = it, scaleY = it) }
            Beat -> (1 + 0.18f * abs(sin(t * pi * 2)) * (1 - t * 0.4f)).let { PuffIconPose(scaleX = it, scaleY = it) }
            Spin -> PuffIconPose(rotation = inOutCubic.transform(t) * pi * 2)
            TurnQuarter -> PuffIconPose(rotation = inOutCubic.transform(t) * pi / 2)
            TurnEighth -> PuffIconPose(rotation = inOutCubic.transform(t) * pi / 4)
            Ring -> PuffIconPose(rotation = sin(t * pi * 5) * 0.34f * decay)
            Wiggle -> PuffIconPose(rotation = sin(t * pi * 4) * 0.2f * decay, dx = sin(t * pi * 4) * 0.04f * decay)
            Hop -> PuffIconPose(dy = -0.18f * wave)
            Blink -> PuffIconPose(scaleY = 1 - 0.8f * wave * wave)
            Tilt -> PuffIconPose(rotation = -0.5f * wave)
            NudgeUp -> PuffIconPose(dy = -0.2f * wave)
            NudgeDown -> PuffIconPose(dy = 0.2f * wave)
            NudgeLeft -> PuffIconPose(dx = -0.2f * wave)
            NudgeRight -> PuffIconPose(dx = 0.2f * wave)
            // Off towards the top right, and back in from the bottom left.
            Launch -> if (t < 0.5f) (easeIn.transform(t) * 2).let { PuffIconPose(dx = 0.7f * it, dy = -0.7f * it) }
            else ((1 - t) * 2).let { PuffIconPose(dx = -0.7f * it, dy = 0.7f * it) }
            Rise -> inOutSine.transform(if (t < 0.5f) t * 2 else 2 - t * 2).let { PuffIconPose(dx = 0.1f * it, dy = -0.1f * it) }
        }
    }
}

/**
 * Plays [animation] on an icon. There is no pointer to hover on a phone, so it plays when the button
 * round it is pressed, given that button's [source], and each time [replay] changes.
 */
@Composable
fun Modifier.puffIcon(animation: PuffIconAnimation, source: InteractionSource? = null, replay: Any? = null): Modifier {
    val motion by rememberUpdatedState(LocalPuffMotion.current)
    val next by rememberUpdatedState(animation)
    val run = remember { Animatable(1f) }
    val plays = rememberCoroutineScope()
    // What began plays to its end, whatever the icon becomes meanwhile.
    var playing by remember { mutableStateOf(animation) }
    fun play() {
        if (motion.off) return
        plays.launch {
            run.snapTo(0f)
            playing = next
            run.animateTo(1f, motion.tween(playing.seconds, LinearEasing))
        }
    }
    var last by remember { mutableStateOf(replay) }
    LaunchedEffect(replay) {
        if (replay != last) {
            last = replay
            play()
        }
    }
    LaunchedEffect(source) {
        source?.interactions?.collect { if (it is PressInteraction.Press) play() }
    }
    return graphicsLayer {
        val t = run.value
        if (t <= 0f || t >= 1f) return@graphicsLayer
        val at = playing.pose(t)
        translationX = at.dx * size.width
        translationY = at.dy * size.height
        rotationZ = at.rotation * 180 / PI.toFloat()
        scaleX = at.scaleX
        scaleY = at.scaleY
    }
}
