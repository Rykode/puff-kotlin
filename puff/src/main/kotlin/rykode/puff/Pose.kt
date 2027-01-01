package rykode.puff

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** How something is drawn away from rest. [x], [y] and [blur] are in dp, [rotation] in degrees. */
@Immutable
data class PuffPose(
    val opacity: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val xPercent: Float = 0f,
    val yPercent: Float = 0f,
    val scale: Float = 1f,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotation: Float = 0f,
    val blur: Float = 0f,
    /** How much is cut off from below, 0 to 1. */
    val clipBottom: Float = 0f,
) {
    /** Sideways moves the other way round, for right-to-left. */
    fun mirrored(rtl: Boolean) = if (rtl) copy(x = -x, xPercent = -xPercent, rotation = -rotation) else this

    companion object {
        val Identity = PuffPose()

        fun lerp(a: PuffPose, b: PuffPose, t: Float): PuffPose {
            fun l(from: Float, to: Float) = from + (to - from) * t
            return PuffPose(
                l(a.opacity, b.opacity), l(a.x, b.x), l(a.y, b.y), l(a.xPercent, b.xPercent), l(a.yPercent, b.yPercent), l(a.scale, b.scale),
                l(a.scaleX, b.scaleX), l(a.scaleY, b.scaleY), l(a.rotation, b.rotation), l(a.blur, b.blur), l(a.clipBottom, b.clipBottom),
            )
        }
    }
}

/** Draws at [pose], read while drawing, so a moving pose never composes again. */
@Composable
fun Modifier.puffPose(origin: TransformOrigin = TransformOrigin.Center, pose: () -> PuffPose): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val blurs = LocalPuffMotion.current.blur
    return graphicsLayer {
        val at = pose().mirrored(rtl)
        if (at == PuffPose.Identity) return@graphicsLayer
        transformOrigin = origin
        alpha = at.opacity.coerceIn(0f, 1f)
        translationX = at.x.dp.toPx() + at.xPercent / 100 * size.width
        translationY = at.y.dp.toPx() + at.yPercent / 100 * size.height
        scaleX = at.scale * at.scaleX
        scaleY = at.scale * at.scaleY
        rotationZ = at.rotation
        // Android blurs by a radius, which it turns into a sigma this way; Puff's is a sigma, as on the web.
        val radius = (at.blur.dp.toPx() - 0.5f) / 0.57735f
        if (blurs && radius > 0f) renderEffect = BlurEffect(radius, radius, TileMode.Decal)
    }.drawWithContent {
        val cut = pose().clipBottom.coerceIn(0f, 1f)
        // Only from below: what stands out on the other sides stays.
        if (cut > 0f) clipRect(-size.width, -size.height, size.width * 2, size.height * (1 - cut)) { this@drawWithContent.drawContent() } else drawContent()
    }
}
