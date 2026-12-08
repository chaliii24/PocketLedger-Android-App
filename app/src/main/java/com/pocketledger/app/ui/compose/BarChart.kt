package com.pocketledger.app.ui.compose

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** Compact peso label for chart caps, e.g. ₱1.2k / ₱850. */
fun compactPeso(value: Double): String = when {
    value >= 1_000_000 -> "₱" + ((value / 100_000.0).roundToInt() / 10.0) + "m"
    value >= 1_000 -> "₱" + ((value / 100.0).roundToInt() / 10.0) + "k"
    else -> "₱" + value.roundToInt()
}

/** Rounded-top bar chart with dashed gridlines and value labels above active bars. */
@Composable
fun CashFlowBars(
    labels: List<String>,
    values: List<Double>,
    modifier: Modifier = Modifier
) {
    val maxValue = values.maxOrNull() ?: 0.0
    val hasData = maxValue > 0.0
    val barColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(190.dp)
    ) {
        Canvas(Modifier.matchParentSize()) {
            val dash = PathEffect.dashPathEffect(
                floatArrayOf(6.dp.toPx(), 8.dp.toPx()),
                0f
            )
            val step = size.height / 4f
            for (index in 1..3) {
                val y = size.height - index * step
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dash
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            labels.forEachIndexed { index, label ->
                val value = values.getOrElse(index) { 0.0 }
                val fraction = if (hasData) (value / maxValue).toFloat() else 0f

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (value > 0.0) compactPeso(value) else "",
                        style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.height(16.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height((fraction * 130f).dp)
                            .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                            .background(barColor)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
