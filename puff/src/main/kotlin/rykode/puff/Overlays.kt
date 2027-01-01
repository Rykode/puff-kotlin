package rykode.puff

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.SecureFlagPolicy

/** True from when something opens until it has left. */
@Composable
private fun staysUp(open: Boolean): Pair<Boolean, () -> Unit> {
    var up by remember { mutableStateOf(open) }
    if (open && !up) up = true
    return up to { up = false }
}

/**
 * A menu under what it is placed in, or above it where there is no room. It grows from the corner it
 * hangs on. The look is [content]'s; its lines go in `PuffCascadeItem(role = PuffCascadeRole.MenuItem)`.
 */
@Composable
fun PuffPopover(open: Boolean, onDismissRequest: () -> Unit, gap: Dp = 8.dp, content: @Composable () -> Unit) {
    val (up, left) = staysUp(open)
    if (!up) return
    val space = with(LocalDensity.current) { gap.roundToPx() }
    val place = remember(space) { UnderOrAbove(space) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Popup(place, { if (open) onDismissRequest() }, PopupProperties(focusable = open)) {
        PuffPresence(
            open,
            if (place.above) PuffPresenceSpecs.popoverUp else PuffPresenceSpecs.popover,
            origin = TransformOrigin(if (rtl) 1f else 0f, if (place.above) 1f else 0f),
            onExited = left,
            content = content,
        )
    }
}

internal class UnderOrAbove(private val gap: Int) : PopupPositionProvider {
    var above by mutableStateOf(false)
        private set

    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val under = anchorBounds.bottom + gap
        val over = anchorBounds.top - gap - popupContentSize.height
        above = under + popupContentSize.height > windowSize.height && over >= 0
        val x = if (layoutDirection == LayoutDirection.Rtl) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val y = if (above) over else under.coerceAtMost((windowSize.height - popupContentSize.height).coerceAtLeast(0))
        return IntOffset(x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)), y)
    }
}

/**
 * A dialog: the dimming, the box and its parts on one clock. The box is [content]'s; Puff only moves
 * it. Its parts go in [PuffCascadeItem]. It keeps clear of the keyboard and the system bars.
 */
@Composable
fun PuffDialog(
    open: Boolean,
    onDismissRequest: () -> Unit,
    scrim: Color = Color(0xB3000000),
    dismissOnClickOutside: Boolean = true,
    padding: Dp = 16.dp,
    /** Whether it may be seen in screenshots and recordings. */
    securePolicy: SecureFlagPolicy = SecureFlagPolicy.Inherit,
    content: @Composable BoxScope.() -> Unit,
) {
    val (up, left) = staysUp(open)
    if (!up) return
    val dismiss by rememberUpdatedState(onDismissRequest)
    Dialog({ if (open) dismiss() }, DialogProperties(dismissOnClickOutside = false, securePolicy = securePolicy, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Android's own dimming and window animation would play on top of Puff's.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
        }
        PuffPresence(open, PuffPresenceSpecs.modal, Modifier.fillMaxSize(), onExited = left) {
            Box(
                Modifier.fillMaxSize().background(scrim).pointerInput(dismissOnClickOutside) { detectTapGestures { if (dismissOnClickOutside) dismiss() } },
            )
            Box(Modifier.fillMaxSize().safeDrawingPadding().padding(padding), Alignment.Center) {
                val clock = LocalPuffPresence.current?.clock
                // Swallows a tap between its parts, which would close it.
                Box(Modifier.puffPose { clock?.let(PuffPresenceSpecs.modalPanel::poseAt) ?: PuffPose.Identity }.pointerInput(Unit) { detectTapGestures {} }, content = content)
            }
        }
    }
}
