package com.pocketledger.app.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketledger.app.util.BudgetRules
import com.pocketledger.app.util.FormatUtils
import kotlin.math.roundToInt

/** One budget category, normalised for the Compose budget cards. */
data class BudgetCardModel(
    val categoryId: Long,
    val name: String,
    val iconName: String?,
    val spent: Double,
    val limit: Double,
    val monthKey: String
) {
    /** `spent / cap`, used for the usage-descending sort. */
    val usage: Double get() = if (limit > 0.0) spent / limit else 0.0

    val percent: Float get() = (usage * 100.0).toFloat()

    val remaining: Double get() = limit - spent
}

fun formatPercent(percent: Float): String = "${percent.roundToInt()}%"

internal fun trimNumber(value: Double): String {
    val rounded = (value * 100.0).roundToInt() / 100.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
}

private val CAP_PRESETS = listOf(250 to "₱250", 500 to "₱500", 1000 to "₱1k", 2000 to "₱2k", 5000 to "₱5k")

/**
 * Material 3 modal sheet used by both the Home bento grid and the Budgets tab
 * to edit a single category's monthly cap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditMonthlyCapSheet(
    target: BudgetCardModel,
    monthlyIncome: Double,
    totalCapsThisMonth: Double = 0.0,
    onDismiss: () -> Unit,
    onSave: (categoryId: Long, monthKey: String, limit: Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var capText by remember(target.categoryId, target.limit) {
        mutableStateOf(if (target.limit > 0.0) trimNumber(target.limit) else "")
    }
    val capValue = capText.toDoubleOrNull() ?: 0.0
    // A cap is only fundable while this category and the other categories' caps
    // together stay within the month's income — not the running balance, which
    // would shrink every time an expense is logged. A month with no income yet
    // leaves the cap unrestricted.
    val otherCaps = (totalCapsThisMonth - target.limit).coerceAtLeast(0.0)
    val maxCap = BudgetRules.maxCapFor(monthlyIncome, totalCapsThisMonth, target.limit)
    val exceedsBalance = capValue > 0.0 && capValue > maxCap
    val incomeText = FormatUtils.peso(monthlyIncome.coerceAtLeast(0.0))
    // Every cap the month already holds, this category's saved one included, so
    // the message states where the budgets stand before the edit; the total the
    // edit would produce counts the other categories plus the typed amount,
    // because the typed amount replaces this category's saved cap rather than
    // stacking on top of it.
    val currentTotalAllCategories = totalCapsThisMonth.coerceAtLeast(0.0)
    val newCombinedTotal = otherCaps + capValue
    val blockReason = if (!exceedsBalance) {
        null
    } else {
        "Your current budgets already total ${FormatUtils.peso(currentTotalAllCategories)} " +
            "of your $incomeText monthly income. Setting ${target.name} to " +
            "${FormatUtils.peso(capValue)} brings the total to " +
            "${FormatUtils.peso(newCombinedTotal)} (max ${FormatUtils.peso(maxCap)})."
    }
    val livePercent = if (capValue > 0.0) ((target.spent / capValue) * 100.0).toFloat() else 0f
    val tone = thresholdTone(livePercent)
    val accent = categoryAccent(target.categoryId)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintedIcon(
                    iconName = target.iconName,
                    accent = accent,
                    size = 44.dp,
                    iconSize = 22.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${target.name} Budget",
                        style = MaterialTheme.typography.titleLarge
                            .copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (capValue > 0.0) {
                            "Spent ${FormatUtils.peso(target.spent)} of " +
                                "${FormatUtils.peso(capValue)} (${formatPercent(livePercent)})"
                        } else {
                            "Spent ${FormatUtils.peso(target.spent)} • no cap set"
                        },
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                    )
                }
                Spacer(Modifier.width(8.dp))
                if (capValue > 0.0) {
                    val label = when (budgetStatus(livePercent)) {
                        BudgetStatus.OVER_CAP -> "Over Cap"
                        BudgetStatus.NEAR_CAP -> "${formatPercent(livePercent)} • Near Cap"
                        BudgetStatus.ON_TRACK -> "On Track"
                    }
                    Pill(text = label, contentColor = tone.content, containerColor = tone.container)
                } else {
                    Pill(
                        text = "No cap",
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Monthly Cap (₱)",
                            style = MaterialTheme.typography.titleSmall
                                .copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.width(118.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "₱",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(6.dp))
                                BasicTextField(
                                    value = capText,
                                    onValueChange = { raw ->
                                        val filtered = raw
                                            .filter { it.isDigit() || it == '.' }
                                            .take(8)
                                        if (filtered.count { it == '.' } <= 1) capText = filtered
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.titleMedium
                                        .tabularNumbers()
                                        .copy(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // The slider stops at the most this category can be given
                    // without pushing the month's budgets past its income.
                    // Below ₱200 the stepper is meaningless, so it keeps its
                    // full range and the message below does the explaining —
                    // this also guarantees a non-zero width for the track.
                    val sliderTop = if (maxCap >= 200.0) {
                        // maxCap is Double.MAX_VALUE for a month with no income.
                        maxCap.coerceAtMost(10_000.0).toInt().toFloat()
                    } else {
                        10_000f
                    }
                    val sliderSteps =
                        (((sliderTop - 100f) / 100f).toInt() - 1).coerceAtLeast(0)

                    Slider(
                        value = capValue.coerceIn(100.0, sliderTop.toDouble()).toFloat(),
                        onValueChange = { capText = it.roundToInt().toString() },
                        valueRange = 100f..sliderTop,
                        steps = sliderSteps,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                            activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.35f),
                            inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                        )
                    )

                    Spacer(Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CAP_PRESETS.forEach { (value, label) ->
                            val selected = capValue > 0.0 && capValue == value.toDouble()
                            val overLimit = value > maxCap
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                border = if (selected) {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .clickable(enabled = !overLimit) { capText = value.toString() }
                            ) {
                                Text(
                                    text = label,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium
                                        .copy(fontWeight = FontWeight.SemiBold),
                                    color = when {
                                        selected -> MaterialTheme.colorScheme.onPrimaryContainer
                                        overLimit ->
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                .copy(alpha = 0.35f)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                )
                            }
                        }
                    }

                    if (blockReason != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = blockReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 6
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onSave(target.categoryId, target.monthKey, capValue) },
                    enabled = !exceedsBalance,
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Save Cap", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
