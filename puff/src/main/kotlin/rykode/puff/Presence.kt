package rykode.puff

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlin.math.max
import kotlin.math.min

enum class PuffCascadeRole { Part, MenuItem, Label, Disclosure }

internal fun tweenProgress(time: Float, start: Float, seconds: Float, ease: Easing) = when {
    time <= start -> 0f
    seconds <= 0f || time >= start + seconds -> 1f
    else -> ease.transform((time - start) / seconds)
}

@Immutable
data class PuffEnter(val from: PuffPose, val seconds: Float, val ease: Easing, val at: Float = 0f) {
    val end get() = at + seconds

    fun poseAt(time: Float) = PuffPose.lerp(from, PuffPose.Identity, tweenProgress(time, at, seconds, ease))
}

/** Leaving, from wherever it had got to. [to] says where to, given that place. */
@Immutable
data class PuffExit(val seconds: Float, val ease: Easing, val at: Float = 0f, val to: (PuffPose) -> PuffPose) {
    val end get() = at + seconds

    fun poseAt(start: PuffPose, time: Float) = PuffPose.lerp(start, to(start), tweenProgress(time, at, seconds, ease))
}

@Immutable
data class PuffLayer(val enter: PuffEnter? = null, val exit: PuffExit? = null) {
    val enterEnd get() = enter?.end ?: 0f
    val exitEnd get() = exit?.end ?: 0f

    internal fun poseAt(clock: PuffClock) = poseAt(clock.time, clock.exiting, clock.enteredAt)

    internal fun poseAt(time: Float, exiting: Boolean, enteredAt: Float): PuffPose {
        if (!exiting) return enter?.poseAt(time) ?: PuffPose.Identity
        val start = enter?.poseAt(enteredAt) ?: PuffPose.Identity
        return exit?.poseAt(start, time) ?: start
    }
}

/** Lines coming in one after another. */
@Immutable
data class PuffCascade(
    val role: PuffCascadeRole,
    val from: PuffPose,
    val seconds: Float,
    val ease: Easing,
    val at: Float = 0f,
    val perItem: Float,
    val atMost: Float,
    val limit: Int? = null,
) {
    private fun counted(registered: Int) = min(registered, limit ?: registered)

    val maxEnd get() = at + atMost + seconds

    fun startOf(index: Int, registered: Int): Float {
        val count = counted(registered)
        return at + staggerAmount(index, count, min(atMost, count * perItem))
    }

    fun poseAt(index: Int, registered: Int, time: Float) = if (index >= counted(registered)) PuffPose.Identity
    else PuffPose.lerp(from, PuffPose.Identity, tweenProgress(time, startOf(index, registered), seconds, ease))
}

/** How something comes and goes: itself, what is [inner] to it, and its lines. */
@Immutable
data class PuffPresenceSpec(val layer: PuffLayer = PuffLayer(), val inner: PuffLayer = PuffLayer(), val cascade: PuffCascade? = null) {
    val enterLength get() = max(max(layer.enterEnd, inner.enterEnd), cascade?.maxEnd ?: 0f)
    val exitLength get() = max(layer.exitEnd, inner.exitEnd)
}

object PuffPresenceSpecs {
    val modalPanel = PuffLayer(
        PuffEnter(PuffPose(opacity = 0f, y = 18f, scale = 0.96f), 0.36f, PuffEase.out),
        PuffExit(0.2f, PuffEase.easeIn) { it.copy(opacity = 0f, y = 12f, scale = 0.96f) },
    )

    val modal = PuffPresenceSpec(
        PuffLayer(PuffEnter(PuffPose(opacity = 0f), 0.2f, PuffEase.soft), PuffExit(0.22f, gsapEase("power2.out"), at = 0.02f) { it.copy(opacity = 0f) }),
        modalPanel,
        PuffCascade(PuffCascadeRole.Part, PuffPose(opacity = 0f, y = 8f), 0.3f, PuffEase.out, at = 0.05f, perItem = 0.02f, atMost = 0.12f, limit = 18),
    )

    private fun popover(y: Float) = PuffPresenceSpec(
        PuffLayer(
            PuffEnter(PuffPose(opacity = 0f, scale = 0.95f, y = y), 0.28f, PuffEase.out),
            PuffExit(0.15f, PuffEase.easeIn) { it.copy(opacity = 0f, scale = 0.96f, y = -4f) },
        ),
        cascade = PuffCascade(PuffCascadeRole.MenuItem, PuffPose(opacity = 0f, x = -6f), 0.24f, PuffEase.soft, at = 0.02f, perItem = 0.015f, atMost = 0.12f, limit = 16),
    )

    val popover = popover(-6f)

    /** A menu that opens upwards. */
    val popoverUp = popover(6f)

    val tooltip = PuffPresenceSpec(
        PuffLayer(PuffEnter(PuffPose(opacity = 0f, scale = 0.78f), 0.32f, PuffEase.pop), PuffExit(0.14f, PuffEase.easeIn) { it.copy(opacity = 0f, scale = 0.88f) }),
    )

    val panel = PuffPresenceSpec(
        PuffLayer(
            PuffEnter(PuffPose(opacity = 0f, xPercent = 110f), 0.7f, PuffEase.out),
            PuffExit(0.42f, gsapEase("power3.in")) { it.copy(opacity = 0.3f, xPercent = 110f) },
        ),
    )

    val backdrop = PuffPresenceSpec(
        PuffLayer(PuffEnter(PuffPose(opacity = 0f), 0.4f, PuffEase.soft), PuffExit(0.35f, PuffEase.default) { it.copy(opacity = 0f) }),
    )

    val toast = PuffPresenceSpec(
        PuffLayer(
            PuffEnter(PuffPose(opacity = 0f, x = 110f, scale = 0.8f, rotation = 8f), 0.8f, gsapEase("back.out(1.5)")),
            PuffExit(0.45f, gsapEase("power3.in")) { it.copy(opacity = 0f, x = 80f, scale = 0.9f) },
        ),
    )

    val sidebarLabels = PuffCascade(PuffCascadeRole.Label, PuffPose(opacity = 0f, x = -10f), 0.4f, PuffEase.out, at = 0.08f, perItem = 0.012f, atMost = 0.2f)

    val disclosureItems = PuffCascade(PuffCascadeRole.Disclosure, PuffPose(opacity = 0f, y = -6f), 0.32f, PuffEase.out, perItem = 0.012f, atMost = 0.1f, limit = 16)
}

/** Seconds at speed 1 since something began to come or go. */
@Stable
internal class PuffClock(start: Float) {
    private val run = Animatable(start)
    var exiting by mutableStateOf(false)
        private set
    var enteredAt = 0f
        private set
    val time get() = run.value

    suspend fun enter(length: Float, motion: PuffMotionData) {
        exiting = false
        play(length, motion)
    }

    suspend fun exit(length: Float, motion: PuffMotionData) {
        if (!exiting) enteredAt = time
        exiting = true
        play(length, motion)
    }

    suspend fun settle(length: Float) {
        exiting = false
        run.snapTo(length)
    }

    private suspend fun play(length: Float, motion: PuffMotionData) {
        if (motion.off || length <= 0f) {
            run.snapTo(length)
            return
        }
        run.snapTo(0f)
        run.animateTo(length, tween(motion.ms(length), easing = LinearEasing))
    }
}

/** Counts the lines, so that they share out the wait. */
internal class PuffRegistry {
    var count = 0
        private set

    fun register() = count++

    fun reset() {
        count = 0
    }
}

internal class PuffPresenceScope(val clock: PuffClock, val spec: PuffPresenceSpec, val registry: PuffRegistry, val parent: PuffPresenceScope?) {
    fun forRole(role: PuffCascadeRole): PuffPresenceScope? = generateSequence(this) { it.parent }.firstOrNull { it.spec.cascade?.role == role }
}

internal val LocalPuffPresence = compositionLocalOf<PuffPresenceScope?> { null }

/** What is leaving is no longer there to be pressed. */
internal fun Modifier.puffGone(gone: Boolean): Modifier = if (!gone) this else pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
    }
}.clearAndSetSemantics {}

/**
 * Something that comes and goes: a menu, a tooltip, a side panel, a toast. It stays up until it has
 * left, and [onExited] says when. Lines inside that are to follow one another go in a [PuffCascadeItem].
 */
@Composable
fun PuffPresence(
    visible: Boolean,
    spec: PuffPresenceSpec,
    modifier: Modifier = Modifier,
    origin: TransformOrigin = TransformOrigin.Center,
    /** False when it is already there at first. */
    appear: Boolean = true,
    onExited: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val motion = LocalPuffMotion.current
    val clock = remember { PuffClock(if (visible && !appear) spec.enterLength else 0f) }
    val registry = remember { PuffRegistry() }
    var shown by remember { mutableStateOf(visible) }
    var first by remember { mutableStateOf(true) }
    val exited by rememberUpdatedState(onExited)
    LaunchedEffect(visible) {
        val begins = first
        first = false
        if (visible) {
            shown = true
            if (begins && !appear) clock.settle(spec.enterLength) else clock.enter(spec.enterLength, motion)
        } else if (shown) {
            clock.exit(spec.exitLength, motion)
            shown = false
            registry.reset()
            exited()
        }
    }
    if (!shown) return
    val parent = LocalPuffPresence.current
    val scope = remember(spec, parent) { PuffPresenceScope(clock, spec, registry, parent) }
    CompositionLocalProvider(LocalPuffPresence provides scope) {
        Box(modifier.puffGone(clock.exiting).puffPose(origin) { spec.layer.poseAt(clock) }) { content() }
    }
}

/** One of the lines inside a [PuffPresence], a [PuffDialog] or a [PuffDisclosure], in the order built. */
@Composable
fun PuffCascadeItem(modifier: Modifier = Modifier, role: PuffCascadeRole = PuffCascadeRole.Part, content: @Composable () -> Unit) {
    Box(modifier.puffCascadeItem(role)) { content() }
}

/** [PuffCascadeItem] without a box of its own. */
@Composable
fun Modifier.puffCascadeItem(role: PuffCascadeRole = PuffCascadeRole.Part): Modifier {
    val scope = LocalPuffPresence.current?.forRole(role) ?: return this
    val index = remember(scope.registry) { scope.registry.register() }
    val cascade = scope.spec.cascade ?: return this
    return puffPose { cascade.poseAt(index, scope.registry.count, if (scope.clock.exiting) scope.clock.enteredAt else scope.clock.time) }
}
