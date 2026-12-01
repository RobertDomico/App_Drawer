package com.example.appdrawer.model

import android.graphics.Path as AndroidPath
import android.graphics.RectF
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class ThemedIconPalette(
    val backgroundColor: Int,
    val foregroundColor: Int,
)

enum class IconShape(val displayName: String) {
    CIRCLE("Circle (Pixel default)"),
    ROUNDED_SQUARE("Square"),
    SQUIRCLE("Squircle"),
    COOKIE_4("4-sided cookie"),
    COOKIE_7("7-sided cookie"),
    ARCH("Arch"),
}

fun IconShape.createAndroidPath(sizePx: Float): AndroidPath {
    val path = AndroidPath()
    val s = sizePx
    val half = s / 2f

    when (this) {
        IconShape.CIRCLE -> {
            path.addCircle(half, half, half, AndroidPath.Direction.CW)
        }

        IconShape.ROUNDED_SQUARE -> {
            val radius = s * 0.26f
            path.addRoundRect(RectF(0f, 0f, s, s), radius, radius, AndroidPath.Direction.CW)
        }

        IconShape.SQUIRCLE -> {
            // Smooth continuous-curvature squircle
            val k = 0.08f * s
            path.moveTo(half, 0f)
            path.cubicTo(s - k, 0f, s, k, s, half)
            path.cubicTo(s, s - k, s - k, s, half, s)
            path.cubicTo(k, s, 0f, s - k, 0f, half)
            path.cubicTo(0f, k, k, 0f, half, 0f)
            path.close()
        }

        IconShape.COOKIE_4 -> {
            buildScallopedCookiePath(
                path = path,
                sizePx = s,
                lobes = 4,
                amplitude = 0.095f,
                phaseRad = PI / 4.0,
            )
        }

        IconShape.COOKIE_7 -> {
            buildScallopedCookiePath(
                path = path,
                sizePx = s,
                lobes = 7,
                amplitude = 0.075f,
                phaseRad = -PI / 2.0,
            )
        }

        IconShape.ARCH -> {
            val bottomRadius = s * 0.16f
            // Semicircle top from left (0, half) clockwise over top to right (s, half)
            path.moveTo(0f, half)
            path.arcTo(RectF(0f, 0f, s, s), 180f, 180f, false)
            // Straight down right side to bottom-right curve
            path.lineTo(s, s - bottomRadius)
            path.quadTo(s, s, s - bottomRadius, s)
            // Flat bottom to bottom-left curve
            path.lineTo(bottomRadius, s)
            path.quadTo(0f, s, 0f, s - bottomRadius)
            path.close()
        }
    }

    return path
}

fun IconShape.toComposeShape(): Shape = GenericShape { size, _ ->
    val side = minOf(size.width, size.height)
    addPath(createAndroidPath(side).asComposePath())
}

private fun buildScallopedCookiePath(
    path: AndroidPath,
    sizePx: Float,
    lobes: Int,
    amplitude: Float,
    phaseRad: Double,
) {
    val steps = 160
    val xs = FloatArray(steps)
    val ys = FloatArray(steps)
    var minX = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY

    for (i in 0 until steps) {
        val theta = (2.0 * PI * i) / steps
        val r = 1.0 + amplitude * cos(lobes * (theta - phaseRad))
        val x = (r * cos(theta)).toFloat()
        val y = (r * sin(theta)).toFloat()
        xs[i] = x
        ys[i] = y
        if (x < minX) minX = x
        if (x > maxX) maxX = x
        if (y < minY) minY = y
        if (y > maxY) maxY = y
    }

    val span = maxOf(maxX - minX, maxY - minY).coerceAtLeast(0.001f)
    val scale = sizePx / span
    val offsetX = (sizePx - (maxX - minX) * scale) / 2f - minX * scale
    val offsetY = (sizePx - (maxY - minY) * scale) / 2f - minY * scale

    for (i in 0 until steps) {
        val px = xs[i] * scale + offsetX
        val py = ys[i] * scale + offsetY
        if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
}
