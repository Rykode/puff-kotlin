package rykode.puff

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private typealias EaseFn = (Double) -> Double

private fun outFromIn(easeIn: EaseFn): EaseFn = { p -> 1 - easeIn(1 - p) }

private fun inOutFromIn(easeIn: EaseFn): EaseFn = { p -> if (p < .5) easeIn(p * 2) / 2 else 1 - easeIn((1 - p) * 2) / 2 }

private fun inOutFromOut(easeOut: EaseFn): EaseFn = { p -> if (p < .5) (1 - easeOut(1 - p * 2)) / 2 else .5 + easeOut((p - .5) * 2) / 2 }

private fun expoIn(p: Double) = 2.0.pow(10 * (p - 1)) * p + p.pow(6) * (1 - p)

private fun backOut(overshoot: Double): EaseFn = { p ->
    val q = p - 1
    if (p == 0.0) 0.0 else q * q * ((overshoot + 1) * q + overshoot) + 1
}

private fun elasticOut(amplitude: Double, period: Double?, inOut: Boolean): EaseFn {
    val p1 = if (amplitude >= 1) amplitude else 1.0
    val raw = (period ?: if (inOut) .45 else .3) / (if (amplitude < 1) amplitude else 1.0)
    val p3 = raw / (2 * PI) * asin(1 / p1)
    val p2 = 2 * PI / raw
    return { p -> if (p == 1.0) 1.0 else p1 * 2.0.pow(-10 * p) * sin((p - p3) * p2) + 1 }
}

private val spec = Regex("""^([a-zA-Z0-9]+)(?:\.(in|out|inOut))?(?:\(([^)]*)\))?$""")
private val parsed = ConcurrentHashMap<String, Easing>()

/** An ease by its GSAP name, such as `expo.out` or `back.out(1.8)`. */
fun gsapEase(name: String): Easing = parsed.getOrPut(name) {
    val run = parse(name)
    Easing { t -> if (t <= 0f) 0f else if (t >= 1f) 1f else run(t.toDouble()).toFloat() }
}

private fun parse(name: String): EaseFn {
    val match = requireNotNull(spec.find(name.trim())) { "unknown GSAP ease: $name" }
    val (family, kind, list) = match.destructured
    val args = list.split(',').mapNotNull { it.trim().ifEmpty { null }?.toDouble() }

    fun fromIn(easeIn: EaseFn) = when (kind) {
        "in" -> easeIn
        "inOut" -> inOutFromIn(easeIn)
        else -> outFromIn(easeIn)
    }

    fun fromOut(easeOut: EaseFn) = when (kind) {
        "in" -> outFromIn(easeOut)
        "inOut" -> inOutFromOut(easeOut)
        else -> easeOut
    }

    return when (family.lowercase()) {
        "none", "linear", "power0" -> { p -> p }
        "power1", "quad" -> fromIn { it.pow(2) }
        "power2", "cubic" -> fromIn { it.pow(3) }
        "power3", "quart" -> fromIn { it.pow(4) }
        "power4", "quint", "strong" -> fromIn { it.pow(5) }
        "expo" -> fromIn(::expoIn)
        "sine" -> fromIn { p -> if (p == 1.0) 1.0 else 1 - cos(p * PI / 2) }
        "circ" -> fromIn { p -> -(sqrt(1 - p * p) - 1) }
        "back" -> fromOut(backOut(args.getOrElse(0) { 1.70158 }))
        "elastic" -> fromOut(elasticOut(args.getOrElse(0) { 1.0 }, args.getOrNull(1), kind == "inOut"))
        else -> throw IllegalArgumentException("unknown GSAP ease: $name")
    }
}

/** CSS `linear()`: straight lines between evenly spaced points. */
class CssLinearEase(private vararg val points: Float) : Easing {
    override fun transform(fraction: Float): Float {
        if (fraction <= 0f) return points.first()
        if (fraction >= 1f) return points.last()
        val at = fraction * (points.size - 1)
        val low = at.toInt().coerceAtMost(points.size - 2)
        return points[low] + (points[low + 1] - points[low]) * (at - low)
    }
}

/** The eases of things that arrive, leave and spring. */
object PuffEase {
    val out = gsapEase("expo.out")
    val soft = gsapEase("power3.out")
    val easeIn = gsapEase("power2.in")
    val spring = gsapEase("back.out(1.8)")
    val pop = gsapEase("back.out(2.6)")
    val elastic = gsapEase("elastic.out(1.1, 0.4)")
    val default = gsapEase("power1.out")
    val cssEaseOut: Easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)
}

/** The curves of state changes: colour, border, size, icons. */
object PuffCurves {
    val spring: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
    val outExpo: Easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val easeIn: Easing = CubicBezierEasing(0.4f, 0f, 1f, 1f)
    val easeOut: Easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)
    val easeInOut: Easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
    val spin: Easing = CubicBezierEasing(0.55f, 0.15f, 0.45f, 0.85f)
}

/** The lengths of state changes, in seconds at speed 1. */
object PuffDurations {
    const val COLOR = 0.26f
    const val INTERACTIVE = 0.28f
    const val PROGRESS = 0.6f
    const val ICON_TRANSFORM = 0.5f
    const val ICON_PRESS = 0.12f
    const val FOCUS_POP = 0.45f
}
