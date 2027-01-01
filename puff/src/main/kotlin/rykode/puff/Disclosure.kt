package rykode.puff

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

object PuffDisclosureTiming {
    const val OPEN = 0.4f
    const val CLOSE = 0.26f
}

/**
 * Something that folds open and shut. What is inside keeps its state while shut. Lines inside that
 * are to follow one another go in `PuffCascadeItem(role = PuffCascadeRole.Disclosure)`.
 */
@Composable
fun PuffDisclosure(open: Boolean, modifier: Modifier = Modifier, onClosed: () -> Unit = {}, content: @Composable () -> Unit) {
    val motion = LocalPuffMotion.current
    val length = PuffPresenceSpecs.disclosureItems.maxEnd
    val height = remember { Animatable(if (open) 1f else 0f) }
    val clock = remember { PuffClock(length) }
    val registry = remember { PuffRegistry() }
    var met by remember { mutableStateOf(open) }
    var first by remember { mutableStateOf(true) }
    if (open) met = true
    val closed by rememberUpdatedState(onClosed)
    // On their own, or shutting would stop the lines half way in.
    val lines = rememberCoroutineScope()
    LaunchedEffect(open) {
        if (first) {
            first = false
            return@LaunchedEffect
        }
        if (open) {
            if (height.value <= 0f) lines.launch { clock.enter(length, motion) }
            height.animateTo(1f, motion.tween(PuffDisclosureTiming.OPEN, PuffEase.out))
        } else {
            height.animateTo(0f, motion.tween(PuffDisclosureTiming.CLOSE, PuffEase.soft))
            closed()
        }
    }
    if (!met) return
    val parent = LocalPuffPresence.current
    val scope = remember(parent) { PuffPresenceScope(clock, PuffPresenceSpec(cascade = PuffPresenceSpecs.disclosureItems), registry, parent) }
    CompositionLocalProvider(LocalPuffPresence provides scope) {
        Box(
            modifier.then(if (height.isRunning || !open) Modifier.clipToBounds() else Modifier).layout { measurable, limits ->
                val t = height.value.coerceIn(0f, 1f)
                val it = measurable.measure(limits.copy(minHeight = 0))
                // Not placed while shut, so that it can't be read out or reached.
                layout(it.width, (it.height * t).roundToInt()) { if (t > 0f || open) it.place(0, 0) }
            }.graphicsLayer { alpha = height.value.coerceIn(0f, 1f) }.puffGone(!open),
        ) { content() }
    }
}
