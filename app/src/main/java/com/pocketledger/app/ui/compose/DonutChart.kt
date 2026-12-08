package com.pocketledger.app.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.min

data class DonutSlice(
    val label: String,
    val value: Float,
    val color: Color
)

/**
 * Segmented donut ring with rounded caps, visible gaps and tap selection.
 * [onSelect] receives the tapped slice index, or null when it is already selected.
 */
@Composable
fun SegmentedDonut(
    slices: List<DonutSlice>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    diameter: Dp,
    strokeWidth: Dp,
    trackColor: Color,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit
) {
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val total = slices.sumOf { it.value.toDouble() }.toFloat().coerceAtLeast(0.0001f)
    val gap = if (slices.size > 1) 3.2f else 0f

    Box(
        modifier = modifier
            .size(diameter)
            .onSizeChanged { boxSize = it }
            .pointerInput(slices, selectedIndex) {
                detectTapGestures { offset ->
                    if (boxSize.width == 0) return@detectTapGestures
                    val centerPoint = Offset(boxSize.width / 2f, boxSize.height / 2f)
                    val delta = offset - centerPoint
                    val radius = min(boxSize.width, boxSize.height) / 2f
                    if (delta.getDistance() < radius * 0.42f) return@detectTapGestures

                    var angle = Math.toDegrees(
                        atan2(delta.y.toDouble(), delta.x.toDouble())
                    ).toFloat()
                    angle = (angle + 90f + 360f) % 360f

                    var start = 0f
                    slices.forEachIndexed { index, slice ->
                        val sweep = slice.value / total * 360f
                        if (angle >= start && angle < start + sweep) {
                            onSelect(if (index == selectedIndex) null else index)
                            return@detectTapGestures
                        }
                        start += sweep
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(diameter)) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(size.width - stroke, size.height - stroke),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )

            var start = -90f
            slices.forEachIndexed { index, slice ->
                val fullSweep = slice.value / total * 360f
                val selected = selectedIndex == index
                val segmentStroke = if (selected) stroke + 5.dp.toPx() else stroke
                val segmentInset = segmentStroke / 2f
                val sweep = if (fullSweep > gap * 1.6f) fullSweep - gap else fullSweep

                drawArc(
                    color = slice.color,
                    startAngle = start + gap / 2f,
                    sweepAngle = sweep.coerceAtLeast(0.4f),
                    useCenter = false,
                    topLeft = Offset(segmentInset, segmentInset),
                    size = Size(size.width - segmentStroke, size.height - segmentStroke),
                    alpha = if (selectedIndex == null || selected) 1f else 0.45f,
                    style = Stroke(width = segmentStroke, cap = StrokeCap.Round)
                )
                start += fullSweep
            }
        }
        center()
    }
}
