package app.ticked.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The scalloped "cookie" badge from the logo, as a Compose shape. */
class CookieShape(private val lobes: Int = 9, private val depth: Float = 0.075f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Generic(cookiePath(size, lobes, depth))
}

fun cookiePath(size: Size, lobes: Int = 9, depth: Float = 0.075f): Path {
    val r = min(size.width, size.height) / 2f / (1 + depth)
    val cx = size.width / 2f
    val cy = size.height / 2f
    return Path().apply {
        val n = 180
        for (i in 0..n) {
            val t = 2 * PI * i / n
            val rr = r * (1 + depth * cos(lobes * t)).toFloat()
            val x = cx + rr * cos(t - PI / 2).toFloat()
            val y = cy + rr * sin(t - PI / 2).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
}

private fun checkPath(s: Float, ox: Float = 0f, oy: Float = 0f) = Path().apply {
    moveTo(ox + s * 0.27f, oy + s * 0.52f)
    lineTo(ox + s * 0.43f, oy + s * 0.67f)
    lineTo(ox + s * 0.74f, oy + s * 0.35f)
}

/**
 * The tick box. Unticked it is a soft square outline; ticked it springs into a filled scalloped badge and the check
 * draws itself in. [fill] is the ticked colour and [checkColor] the check on top of it.
 */
@Composable
fun TickBox(
    checked: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 32.dp,
    fill: Color = Lime,
    checkColor: Color = Ink,
    outline: Color,
) {
    val t by animateFloatAsState(
        if (checked) 1f else 0f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "tick",
    )
    val draw by animateFloatAsState(if (checked) 1f else 0f, tween(if (checked) 260 else 120, delayMillis = if (checked) 60 else 0), label = "draw")
    val bg by animateColorAsState(if (checked) fill else Color.Transparent, tween(140), label = "bg")
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val grow = 1f + 0.12f * (t - t * t) * 4 // a quick swell mid-spring
        val inset = s * 0.06f
        val box = s - inset * 2
        val stroke = s * 0.085f
        if (t < 0.5f) {
            drawRoundRect(
                color = outline,
                topLeft = Offset(inset + stroke / 2, inset + stroke / 2),
                size = Size(box - stroke, box - stroke),
                cornerRadius = CornerRadius(box * 0.3f),
                style = Stroke(stroke),
                alpha = 1f - t * 2,
            )
        }
        if (t > 0.01f) {
            val k = t.coerceIn(0f, 1.2f) * grow
            val side = box * k
            val off = (s - side) / 2
            rotate(-18f * (1 - t.coerceAtMost(1f))) {
                drawPath(cookiePath(Size(side, side)).apply { translate(Offset(off, off)) }, bg)
            }
        }
        if (draw > 0f) {
            val p = checkPath(s)
            val m = PathMeasure().apply { setPath(p, false) }
            val part = Path()
            m.getSegment(0f, m.length * draw, part, true)
            drawPath(part, checkColor, style = Stroke(s * 0.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** A thick rounded bar that springs to its value. */
@Composable
fun ProgressBar(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier, height: Dp = 14.dp) {
    val f by animateFloatAsState(fraction, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow), label = "bar")
    Canvas(modifier.height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        val w = (size.width * f.coerceIn(0f, 1f)).coerceAtLeast(if (f > 0f) size.height else 0f)
        if (w > 0f) drawRoundRect(color, size = Size(w, size.height), cornerRadius = r)
    }
}

/** A ring that springs to its value, for list cards. */
@Composable
fun ProgressRing(fraction: Float, color: Color, track: Color, modifier: Modifier = Modifier, stroke: Dp = 5.dp) {
    val f by animateFloatAsState(fraction, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessLow), label = "ring")
    Canvas(modifier) {
        val w = stroke.toPx()
        val d = size.minDimension - w
        val tl = Offset((size.width - d) / 2, (size.height - d) / 2)
        drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(w))
        if (f > 0f) drawArc(color, -90f, 360f * f.coerceIn(0f, 1f), false, tl, Size(d, d), style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** The app mark: the logo's check on a scalloped badge, drawn so it matches the launcher icon. */
@Composable
fun Mark(modifier: Modifier = Modifier, size: Dp = 36.dp) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            drawPath(cookiePath(this.size), Tangerine)
            val s = this.size.minDimension
            drawPath(checkPath(s), Color(0xFFFFF4E6), style = Stroke(s * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private class Bit(val x: Float, val vx: Float, val vy: Float, val spin: Float, val color: Color, val w: Float, val h: Float, val round: Boolean)

/** A one-shot confetti burst from the bottom of the screen, about 2.4 seconds. Starts again when [key] changes. */
@Composable
fun Confetti(key: Any, colors: List<Color>, modifier: Modifier = Modifier) {
    val bits = remember(key) {
        val r = Random(key.hashCode())
        List(110) {
            Bit(
                x = r.nextFloat(),
                vx = (r.nextFloat() - 0.5f) * 0.9f,
                vy = 1.15f + r.nextFloat() * 0.75f,
                spin = (r.nextFloat() - 0.5f) * 1080f,
                color = colors[r.nextInt(colors.size)],
                w = 7f + r.nextFloat() * 7f,
                h = 10f + r.nextFloat() * 10f,
                round = r.nextInt(4) == 0,
            )
        }
    }
    val time = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { time.animateTo(1f, tween(3200, easing = LinearEasing)) }
    Canvas(modifier.fillMaxSize().graphicsLayer { alpha = if (time.value > 0.8f) (1f - time.value) * 5f else 1f }) {
        val t = time.value * 2.4f
        val g = 1.15f
        bits.forEach { b ->
            val x = size.width * (b.x + b.vx * t * 0.5f)
            val y = size.height * (1.02f - b.vy * t + 0.5f * g * t * t)
            val d = density
            rotate(b.spin * t, Offset(x, y)) {
                if (b.round) drawCircle(b.color, b.w * d / 2, Offset(x, y))
                else drawRect(b.color, Offset(x - b.w * d / 2, y - b.h * d / 2), Size(b.w * d, b.h * d))
            }
        }
    }
}

/** Haptics: a crisp confirm on a tick, a light tick on an untick, a rising buzz when a run is done. */
class Haptics(private val view: View) {
    private val vibrator: Vibrator? = run {
        val c: Context = view.context
        if (Build.VERSION.SDK_INT >= 31) c.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") c.getSystemService(Vibrator::class.java)
    }

    fun tick() {
        if (Build.VERSION.SDK_INT >= 30) view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        else view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

    fun untick() { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }

    fun press() { view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }

    fun sectionDone() = compose(
        VibrationEffect.Composition.PRIMITIVE_CLICK to 0.7f to 0,
        VibrationEffect.Composition.PRIMITIVE_CLICK to 1f to 70,
    )

    fun celebrate() = compose(
        VibrationEffect.Composition.PRIMITIVE_QUICK_RISE to 0.8f to 0,
        VibrationEffect.Composition.PRIMITIVE_CLICK to 1f to 40,
        VibrationEffect.Composition.PRIMITIVE_TICK to 0.8f to 90,
        VibrationEffect.Composition.PRIMITIVE_TICK to 0.6f to 70,
        VibrationEffect.Composition.PRIMITIVE_TICK to 0.4f to 70,
    )

    private fun compose(vararg steps: Pair<Pair<Int, Float>, Int>) {
        val v = vibrator ?: return
        val ids = steps.map { it.first.first }.toIntArray()
        if (Build.VERSION.SDK_INT >= 30 && v.areAllPrimitivesSupported(*ids)) {
            val c = VibrationEffect.startComposition()
            steps.forEach { (p, delay) -> c.addPrimitive(p.first, p.second, delay) }
            v.vibrate(c.compose())
        } else {
            v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        }
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
