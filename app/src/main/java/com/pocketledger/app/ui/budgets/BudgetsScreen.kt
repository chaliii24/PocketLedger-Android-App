package com.pocketledger.app.ui.budgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketledger.app.ui.compose.BudgetCardModel
import com.pocketledger.app.ui.compose.CircularProgressRing
import com.pocketledger.app.ui.compose.EditMonthlyCapSheet
import com.pocketledger.app.ui.compose.MonthSwitcher
import com.pocketledger.app.ui.compose.RoundedProgress
import com.pocketledger.app.ui.compose.ThresholdLegend
import com.pocketledger.app.ui.compose.TintedIcon
import com.pocketledger.app.ui.compose.categoryAccent
import com.pocketledger.app.ui.compose.formatPercent
import com.pocketledger.app.ui.compose.tabularNumbers
import com.pocketledger.app.ui.compose.thresholdTone
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.FormatUtils
import kotlin.math.abs

/** Budgets tab: monthly overview ring plus usage-sorted category cards. */
@Composable
fun BudgetsScreen(
    state: BudgetsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSaveCap: (categoryId: Long, monthKey: String, limit: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val cards = remember(state.rows, state.monthKey) {
        state.rows
            .map { row ->
                BudgetCardModel(
                    categoryId = row.category.id,
                    name = row.category.name,
                    iconName = row.category.icon_name,
                    spent = row.spent,
                    limit = row.budget?.monthly_limit ?: 0.0,
                    monthKey = state.monthKey
                )
            }
            .sortedByDescending { it.usage }
    }
    var editing by remember { mutableStateOf<BudgetCardModel?>(null) }

    val capped = cards.filter { it.limit > 0.0 }
    val totalCap = capped.sumOf { it.limit }
    val totalSpent = capped.sumOf { it.spent }
    // What is actually left to spend, straight from the account balance —
    // summing caps would promise money the user may not have.
    val balance = state.availableBalance
    val utilization = if (totalCap > 0.0) (totalSpent / totalCap).toFloat() else 0f

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp, bottom = 110.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Budgets",
                style = MaterialTheme.typography.headlineMedium
                    .copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
                maxLines = 1
            )
            Spacer(Modifier.width(8.dp))
            MonthSwitcher(
                label = DateUtils.formatMonthLabel(state.monthKey),
                onPrevious = onPreviousMonth,
                onNext = onNextMonth
            )
        }

        Spacer(Modifier.height(16.dp))

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "TOTAL REMAINING",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (balance >= 0.0) {
                            "${FormatUtils.peso(balance)} left"
                        } else {
                            "${FormatUtils.peso(abs(balance))} over"
                        },
                        style = MaterialTheme.typography.headlineSmall
                            .tabularNumbers()
                            .copy(fontWeight = FontWeight.Bold),
                        color = if (balance >= 0.0) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            thresholdTone(100f).content
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (totalCap > 0.0) {
                            "Spent ${FormatUtils.peso(totalSpent)} of " +
                                FormatUtils.peso(totalCap)
                        } else {
                            "No budgets set for this month"
                        },
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(14.dp))
                CircularProgressRing(
                    progress = utilization,
                    color = thresholdTone(utilization * 100f).content,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    diameter = 64.dp,
                    strokeWidth = 7.dp
                ) {
                    Text(
                        text = formatPercent(utilization * 100f),
                        style = MaterialTheme.typography.labelLarge
                            .tabularNumbers()
                            .copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "CATEGORIES (SORTED BY USAGE)",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            ThresholdLegend()
        }

        Spacer(Modifier.height(10.dp))

        if (cards.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No expense categories yet. Add one from Settings → Manage categories.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                cards.forEach { card ->
                    BudgetCategoryCard(card = card, onClick = { editing = card })
                }
            }
        }
    }

    editing?.let { target ->
        EditMonthlyCapSheet(
            target = target,
            availableBalance = state.availableBalance,
            totalCapsThisMonth = totalCap,
            onDismiss = { editing = null },
            onSave = { categoryId, monthKey, limit ->
                onSaveCap(categoryId, monthKey, limit)
                editing = null
            }
        )
    }
}

@Composable
private fun BudgetCategoryCard(card: BudgetCardModel, onClick: (BudgetCardModel) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val tone = thresholdTone(card.percent)
    val accent = categoryAccent(card.categoryId)
    val overCap = card.limit > 0.0 && card.percent >= 100f

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { onClick(card) }
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintedIcon(
                    iconName = card.iconName,
                    accent = accent,
                    size = 42.dp,
                    iconSize = 21.dp
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = card.name,
                        style = MaterialTheme.typography.titleMedium
                            .copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when {
                            card.limit <= 0.0 -> "No cap set"
                            overCap -> "${FormatUtils.peso(abs(card.remaining))} over cap"
                            else -> "${FormatUtils.peso(card.remaining)} remaining"
                        },
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = if (overCap) tone.content else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (card.limit > 0.0) {
                            "${FormatUtils.peso(card.spent)} / ${FormatUtils.peso(card.limit)}"
                        } else {
                            "${FormatUtils.peso(card.spent)} / —"
                        },
                        style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (card.limit > 0.0) formatPercent(card.percent) else "—",
                        style = MaterialTheme.typography.titleSmall
                            .tabularNumbers()
                            .copy(fontWeight = FontWeight.Bold),
                        color = if (card.limit > 0.0) {
                            tone.content
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            RoundedProgress(
                progress = if (card.limit > 0.0) card.percent / 100f else 0f,
                color = tone.content,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                height = 8.dp
            )
        }
    }
}
