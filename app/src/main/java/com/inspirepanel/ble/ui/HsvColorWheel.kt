package com.inspirepanel.ble.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun HsvColorWheel(
    hue: Float,
    saturation: Float,
    modifier: Modifier = Modifier,
    onHsChange: (hue: Float, saturation: Float) -> Unit,
) {
    val spectrum = remember {
        listOf(
            Color.Red,
            Color.Yellow,
            Color.Green,
            Color.Cyan,
            Color.Blue,
            Color.Magenta,
            Color.Red,
        )
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        updateFromOffset(offset, size.width.toFloat(), size.height.toFloat(), onHsChange)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        updateFromOffset(
                            change.position,
                            size.width.toFloat(),
                            size.height.toFloat(),
                            onHsChange,
                        )
                    },
                )
            },
    ) {
        val radius = min(size.width, size.height) / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            brush = Brush.sweepGradient(spectrum, center),
            radius = radius,
            center = center,
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color.Transparent),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )

        val angleRad = Math.toRadians(hue.toDouble())
        val satRadius = saturation.coerceIn(0f, 1f) * radius
        val handle = Offset(
            x = center.x + (satRadius * cos(angleRad)).toFloat(),
            y = center.y + (satRadius * sin(angleRad)).toFloat(),
        )
        drawCircle(color = Color.White, radius = 14.dp.toPx(), center = handle, style = Stroke(width = 3.dp.toPx()))
        drawCircle(color = Color.Black.copy(alpha = 0.35f), radius = 14.dp.toPx(), center = handle, style = Stroke(width = 1.dp.toPx()))
    }
}

private fun updateFromOffset(
    offset: Offset,
    width: Float,
    height: Float,
    onHsChange: (Float, Float) -> Unit,
) {
    val centerX = width / 2f
    val centerY = height / 2f
    val dx = offset.x - centerX
    val dy = offset.y - centerY
    val radius = min(width, height) / 2f
    val distance = sqrt(dx * dx + dy * dy).coerceAtMost(radius)
    var degrees = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
    if (degrees < 0f) degrees += 360f
    val saturation = (distance / radius).coerceIn(0f, 1f)
    onHsChange(degrees, saturation)
}
