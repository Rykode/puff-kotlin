package rykode.puff

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class PuffRevealKind { Standard, Tile, Heading, Fade }

object PuffRevealTiming {
    const val MAX_BATCH = 120
    const val BLUR_LIMIT = 24
    const val PANE_FADE = 0.4f
    const val VIEW_DELAY = 0.05f

    /** When item [index] of a page that opens starts. */
    fun delay(index: Int, base: Float = 0f) = base + (index * 0.035f).coerceAtMost(0.8f)

    /** When item [index] of those scrolled to together starts. */
    fun scrollDelay(index: Int) = (index * 0.06f).coerceAtMost(0.5f)
}

@Immutable
data class PuffRevealSpec(val from: PuffPose, val seconds: Float, val ease: Easing)

fun puffRevealSpec(kind: PuffRevealKind, entrance: PuffViewEntrance, fromScroll: Boolean = false, blur: Boolean = true): PuffRevealSpec {
    val from = PuffPose(opacity = 0f)
    if (kind == PuffRevealKind.Fade || entrance == PuffViewEntrance.Fade) return PuffRevealSpec(from, 0.75f, PuffEase.out)
    return when {
        kind == PuffRevealKind.Tile -> PuffRevealSpec(from.copy(scale = 0.3f, rotation = -16f), 0.85f, PuffEase.pop)
        kind == PuffRevealKind.Heading -> PuffRevealSpec(if (entrance == PuffViewEntrance.Slide) from.copy(y = 20f, clipBottom = 1f) else from.copy(scale = 0.96f), 0.75f, PuffEase.out)
        entrance == PuffViewEntrance.Scale -> PuffRevealSpec(from.copy(scale = 0.92f), 0.75f, PuffEase.spring)
        else -> PuffRevealSpec(from.copy(y = if (fromScroll) 40f else 26f, scale = 0.96f, blur = if (blur) 4f else 0f), 0.75f, PuffEase.out)
    }
}

/**
 * A page whose items arrive one after another as it opens, and as they are scrolled to. Mark each
 * with [puffReveal]. Nothing outside one of these arrives.
 */
@Composable
fun PuffRevealScope(modifier: Modifier = Modifier, fadePane: Boolean = true, content: @Composable () -> Unit) {
    val motion = LocalPuffMotion.current
    val scope = rememberCoroutineScope()
    val state = remember { PuffRevealState(scope) }
    state.motion = motion
    val pane = remember { Animatable(if (fadePane && motion.entranceOn) 0f else 1f) }
    LaunchedEffect(Unit) {
        withFrameNanos {}
        state.open()
        pane.animateTo(1f, state.motion.tween(PuffRevealTiming.PANE_FADE, PuffEase.soft))
    }
    SideEffect {
        if (!motion.entranceOn) state.showAll() else if (!motion.prefs.scrollReveal) state.showWaiting()
    }
    CompositionLocalProvider(LocalPuffReveal provides state) {
        Box(
            modifier.pointerInput(Unit) {
                awaitPointerEventScope { while (true) state.held = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed } }
            }.graphicsLayer { alpha = pane.value },
        ) { content() }
    }
}

/**
 * One of the items of a [PuffRevealScope], in the order built. Give rows of a lazy list an [id], or
 * they arrive again each time they are scrolled back to. Pages with many [group]s show them at once.
 */
@Composable
fun Modifier.puffReveal(kind: PuffRevealKind = PuffRevealKind.Standard, id: Any? = null, group: Any? = null): Modifier {
    val scope = LocalPuffReveal.current ?: return this
    val item = remember(scope, id) { RevealItem(kind, id, group) }
    DisposableEffect(item) {
        scope.add(item)
        onDispose { scope.remove(item) }
    }
    return onGloballyPositioned {
        if (item.begun) return@onGloballyPositioned
        item.place = it.boundsInWindow()
        item.flat = it.size.width == 0 || it.size.height == 0
        if (item.waiting && (item.flat || !item.place.isEmpty)) scope.seen()
    }.puffPose { item.pose }
}

internal val LocalPuffReveal = compositionLocalOf<PuffRevealState?> { null }

internal class RevealItem(val kind: PuffRevealKind, val id: Any?, val group: Any?) {
    /** What of it is to be seen. Empty while it is scrolled out. */
    var place = Rect.Zero

    /** It has no size of its own, so it never comes into view. */
    var flat = false
    var waiting = false

    /** It is on its way or there: where it is no longer matters. */
    var begun = false
    var job: Job? = null
    var from by mutableStateOf<PuffPose?>(PuffPose(opacity = 0f))
    val run = Animatable(0f)
    val pose get() = from?.let { PuffPose.lerp(it, PuffPose.Identity, run.value) } ?: PuffPose.Identity

    fun show() {
        begun = true
        waiting = false
        job?.cancel()
        from = null
    }
}

internal class PuffRevealState(private val scope: CoroutineScope) {
    var motion = PuffMotionData()
    var held = false
    private var opened = false
    private var looking = false
    private val met = mutableSetOf<Any>()
    private val fresh = mutableListOf<RevealItem>()
    private val waiting = mutableListOf<RevealItem>()
    private val playing = mutableListOf<RevealItem>()

    /** How many have yet to begin. */
    val left get() = fresh.size + waiting.size

    fun add(item: RevealItem) {
        val known = item.id != null && !met.add(item.id)
        if (known || !motion.entranceOn) return item.show()
        // A row that comes up under a finger is being read, not met.
        if (opened && held) return item.show()
        fresh += item
        if (opened) look()
    }

    fun remove(item: RevealItem) {
        item.job?.cancel()
        fresh -= item
        waiting -= item
        playing -= item
    }

    fun open() {
        opened = true
        arrive(PuffRevealTiming.VIEW_DELAY)
    }

    fun showAll() {
        (fresh + waiting + playing).forEach(RevealItem::show)
        fresh.clear()
        waiting.clear()
        playing.clear()
    }

    fun showWaiting() {
        waiting.forEach(RevealItem::show)
        waiting.clear()
    }

    fun seen() = look()

    /** Once a frame: all that came into view in it start together. */
    private fun look() {
        if (looking) return
        looking = true
        scope.launch {
            withFrameNanos {}
            looking = false
            arrive(0f)
            waiting.filter { it.flat }.forEach(RevealItem::show)
            waiting.removeAll { it.flat }
            val met = waiting.filter { !it.place.isEmpty }
            waiting -= met.toSet()
            met.forEachIndexed { i, item -> play(item, PuffRevealTiming.scrollDelay(i), fromScroll = true, blur = i < PuffRevealTiming.BLUR_LIMIT) }
        }
    }

    private fun arrive(base: Float) {
        var items = fresh.toList()
        fresh.clear()
        if (items.mapNotNull { it.group }.toSet().size > motion.prefs.threshold) {
            items.filter { it.group != null }.forEach(RevealItem::show)
            items = items.filter { it.group == null }
        }
        items.drop(PuffRevealTiming.MAX_BATCH).forEach(RevealItem::show)
        var index = 0
        for (item in items.take(PuffRevealTiming.MAX_BATCH)) {
            if (item.flat) {
                item.show()
            } else if (!item.place.isEmpty) {
                play(item, PuffRevealTiming.delay(index, base), fromScroll = false, blur = index < PuffRevealTiming.BLUR_LIMIT)
                index++
            } else if (motion.prefs.scrollReveal) {
                item.waiting = true
                waiting += item
            } else {
                item.show()
            }
        }
    }

    private fun play(item: RevealItem, delay: Float, fromScroll: Boolean, blur: Boolean) {
        item.begun = true
        item.waiting = false
        val spec = puffRevealSpec(item.kind, motion.prefs.entrance, fromScroll, blur)
        item.from = spec.from
        playing += item
        item.job = scope.launch {
            item.run.animateTo(1f, motion.tween(spec.seconds, spec.ease, delay))
            item.from = null
            playing -= item
        }
    }
}
