package rykode.puff

import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt

enum class PuffMotionIntensity { Full, Subtle, None }

enum class PuffViewEntrance { Fade, Slide, Scale, None }

/** What a user may choose about motion. */
@Immutable
data class PuffMotionPrefs(
    val intensity: PuffMotionIntensity = PuffMotionIntensity.Full,
    val speed: Float = 1.5f,
    val entrance: PuffViewEntrance = PuffViewEntrance.Slide,
    /** A page with more groups than this shows them at once. */
    val threshold: Int = 20,
    val scrollReveal: Boolean = true,
    val ripple: Boolean = true,
    val press: Boolean = true,
    val animatedNumbers: Boolean = true,
)

/** The settings at work: how long things take, and whether they move. */
@Immutable
data class PuffMotionData(val prefs: PuffMotionPrefs = PuffMotionPrefs(), val osReduced: Boolean = false) {
    val off get() = osReduced || prefs.intensity == PuffMotionIntensity.None
    val flourishes get() = !off && prefs.intensity == PuffMotionIntensity.Full
    val speed get() = (if (prefs.intensity == PuffMotionIntensity.Subtle) 1.8f else 1f) * prefs.speed.coerceAtLeast(0.01f)
    val entranceOn get() = !off && prefs.entrance != PuffViewEntrance.None
    val pressOn get() = !off && prefs.press
    val rippleOn get() = prefs.ripple && flourishes
    val numbersOn get() = prefs.animatedNumbers && !off

    /** Blur needs Android 12. */
    val blur get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /** A length of [seconds] at speed 1, in milliseconds at the chosen speed. */
    fun ms(seconds: Float): Int = if (off) 0 else (seconds * 1000 / speed).roundToInt()

    /** A tween of a Puff length and curve, for any of Compose's own animations. */
    fun <T> tween(seconds: Float, ease: Easing = PuffCurves.outExpo, delay: Float = 0f): TweenSpec<T> = TweenSpec(ms(seconds), ms(delay), ease)
}

/** The motion settings here. Outside a [PuffMotion], the usual ones. */
val LocalPuffMotion = compositionLocalOf { PuffMotionData() }

/** Goes round the whole app. [osReduced] left out follows the phone's "remove animations". */
@Composable
fun PuffMotion(prefs: PuffMotionPrefs = PuffMotionPrefs(), osReduced: Boolean? = null, content: @Composable () -> Unit) {
    val reduced = osReduced ?: systemReduced()
    CompositionLocalProvider(LocalPuffMotion provides remember(prefs, reduced) { PuffMotionData(prefs, reduced) }, content = content)
}

@Composable
private fun systemReduced(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun read() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var reduced by remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val watch = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = read()
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, watch)
        reduced = read()
        onDispose { resolver.unregisterContentObserver(watch) }
    }
    return reduced
}

internal fun staggerAmount(index: Int, count: Int, amount: Float) = if (count <= 1) 0f else index * amount / (count - 1)
