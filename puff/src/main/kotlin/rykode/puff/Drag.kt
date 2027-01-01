package rykode.puff

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

object PuffDragFeel {
    val curve: Easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    const val LIFT_SCALE = 1.02f
    const val LIFT = 0.24f
    const val DROP = 0.26f

    /** The others making room. */
    const val REFLOW = 0.22f

    /** What a dragged thing leaves in its place is drawn this faintly. */
    const val GHOST_OPACITY = 0.22f
}

/** Picked up, it swells a touch; put down, it settles. */
@Composable
fun Modifier.puffDragLift(dragging: Boolean, scale: Float = PuffDragFeel.LIFT_SCALE): Modifier {
    val motion = LocalPuffMotion.current
    val size by animateFloatAsState(
        if (dragging) scale else 1f,
        if (dragging) motion.tween(PuffDragFeel.LIFT, PuffCurves.spring) else motion.tween(PuffDragFeel.DROP, PuffDragFeel.curve),
        label = "puffDragLift",
    )
    return graphicsLayer {
        scaleX = size
        scaleY = size
    }
}
