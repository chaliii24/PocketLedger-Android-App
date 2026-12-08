package com.pocketledger.app.ui.analytics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketledger.app.data.CategoryTotal
import com.pocketledger.app.ui.compose.CashFlowBars
import com.pocketledger.app.ui.compose.DonutSlice
import com.pocketledger.app.ui.compose.MonthSwitcher
import com.pocketledger.app.ui.compose.Pill
import com.pocketledger.app.ui.compose.RoundedProgress
import com.pocketledger.app.ui.compose.SegmentedDonut
import com.pocketledger.app.ui.compose.TintedIcon
import com.pocketledger.app.ui.compose.categoryAccent
import com.pocketledger.app.ui.compose.tabularNumbers
import com.pocketledger.app.ui.theme.LedgerTheme
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.FormatUtils
import java.util.Locale
import kotlin.math.abs

private const val TAB_SPENDING = 0
private const val TAB_CASH_FLOW = 1

/** Analytics tab: compact donut + ranked breakdown, or the cash-flow view. */
@Composable
fun AnalyticsScreen(
    state: AnalyticsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tab by remember { mutableStateOf(TAB_SPENDING) }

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
                text = "Analytics",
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

        Spacer(Modifier.height(12.dp))

        AnalyticsTabStrip(selected = tab, onSelect = { tab = it })

        Spacer(Modifier.height(16.dp))

        if (tab == TAB_SPENDING) {
            SpendingTab(state)
        } else {
            CashFlowTab(state)
        }
    }
}

/** Two primary tabs with a crisp Material 3 indicator under the active one. */
@Composable
private fun AnalyticsTabStrip(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnalyticsTab(
                label = "Spending by Category",
                selected = selected == TAB_SPENDING,
                modifier = Modifier.weight(1f)
            ) { onSelect(TAB_SPENDING) }
            AnalyticsTab(
                label = "Cash Flow",
                selected = selected == TAB_CASH_FLOW,
                modifier = Modifier.weight(1f)
            ) { onSelect(TAB_CASH_FLOW) }
        }
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    }
}

@Composable
private fun AnalyticsTab(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(vertical = 12.dp)
        )
        Box(
            modifier = Modifier
                .height(3.dp)
                .fillMaxWidth(if (selected) 0.72f else 0f)
                .clip(RoundedCornerShape(50))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                )
        )
    }
}

@Composable
private fun SpendingTab(state: AnalyticsUiState) {
    if (state.categoryTotals.isEmpty()) {
        EmptyCard(
            text = "No spending recorded for ${DateUtils.formatMonthLabel(state.monthKey)}."
        )
        return
    }

    var selected by remember(state.monthKey) { mutableStateOf<Int?>(null) }
    val palette = LedgerTheme.palette
    val total = state.totalExpense
    val slices = state.categoryTotals.mapIndexed { index, item ->
        DonutSlice(
            label = item.category_name,
            value = item.total.toFloat(),
            color = palette.chart[index % palette.chart.size]
        )
    }
    val selectedItem = selected?.let { state.categoryTotals.getOrNull(it) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(vertical = 22.dp, horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SegmentedDonut(
                slices = slices,
                selectedIndex = selected,
                onSelect = { index -> selected = index },
                diameter = 182.dp,
                strokeWidth = 22.dp,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Column(
                    modifier = Modifier.width(118.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (selectedItem == null) "TOTAL SPENT" else selectedItem.category_name,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = FormatUtils.peso(selectedItem?.total ?: total),
                        style = MaterialTheme.typography.titleLarge
                            .tabularNumbers()
                            .copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (selectedItem == null) {
                            val count = state.categoryTotals.size
                            "$count ${if (count == 1) "category" else "categories"}"
                        } else {
                            String.format(
                                Locale.US,
                                "%.1f%% of total",
                                if (total > 0.0) selectedItem.total / total * 100.0 else 0.0
                            )
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(20.dp))

    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "CATEGORY BREAKDOWN",
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.6.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        Text(
            text = "Sorted by amount",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }

    Spacer(Modifier.height(10.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        state.categoryTotals.forEachIndexed { index, item ->
            val share = if (total > 0.0) (item.total / total).toFloat() else 0f
            CategoryBreakdownCard(
                item = item,
                count = state.transactionCounts[item.category_id] ?: 0,
                share = share,
                accent = palette.chart[index % palette.chart.size],
                selected = selected == index,
                onClick = { selected = if (selected == index) null else index }
            )
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    item: CategoryTotal,
    count: Int,
    share: Float,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            if (selected) 1.5.dp else 1.dp,
            if (selected) accent else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable { onClick() }
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintedIcon(
                    iconName = item.icon_name,
                    accent = accent,
                    size = 38.dp,
                    iconSize = 19.dp
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = item.category_name,
                        style = MaterialTheme.typography.titleSmall
                            .copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$count ${if (count == 1) "transaction" else "transactions"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = FormatUtils.peso(item.total),
                        style = MaterialTheme.typography.titleSmall
                            .tabularNumbers()
                            .copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.height(4.dp))
                    Pill(
                        text = String.format(Locale.US, "%.1f%%", share * 100f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            RoundedProgress(
                progress = share,
                color = accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                height = 5.dp
            )
        }
    }
}

@Composable
private fun CashFlowTab(state: AnalyticsUiState) {
    val palette = LedgerTheme.palette
    val net = state.netCashFlow

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Text(
                text = "NET CASH FLOW",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = (if (net >= 0.0) "+" else "-") + FormatUtils.peso(abs(net)),
                style = MaterialTheme.typography.headlineSmall
                    .tabularNumbers()
                    .copy(fontWeight = FontWeight.Bold),
                color = if (net >= 0.0) palette.ok else palette.over,
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatPill(
                    label = "Total Income",
                    amount = FormatUtils.peso(state.totalIncome),
                    contentColor = palette.onOkContainer,
                    containerColor = palette.okContainer,
                    modifier = Modifier.weight(1f)
                )
                StatPill(
                    label = "Total Expenses",
                    amount = FormatUtils.peso(state.totalExpense),
                    contentColor = palette.onOverContainer,
                    containerColor = palette.overContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    Spacer(Modifier.height(14.dp))

    var monthly by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (monthly) "Monthly expenses" else "Weekly expenses",
                    style = MaterialTheme.typography.titleSmall
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(3.dp)
                ) {
                    SegmentPill("Weekly", !monthly) { monthly = false }
                    SegmentPill("Monthly", monthly) { monthly = true }
                }
            }

            Spacer(Modifier.height(18.dp))

            val labels: List<String>
            val values: List<Double>
            if (monthly) {
                val keys = DateUtils.lastNMonthKeys(6)
                val byMonth = state.monthlyTotals.associate { it.month to it.total }
                labels = keys.map { DateUtils.formatShortMonth(it) }
                values = keys.map { byMonth[it] ?: 0.0 }
            } else {
                labels = state.weeklyTotals.map { it.label }
                values = state.weeklyTotals.map { it.total }
            }

            if (values.isEmpty() || values.sum() <= 0.0) {
                Text(
                    text = "No expenses recorded yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                CashFlowBars(labels = labels, values = values)
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    amount: String,
    contentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(containerColor)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.8f),
                maxLines = 1,
                softWrap = false
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = amount,
                style = MaterialTheme.typography.titleSmall
                    .tabularNumbers()
                    .copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SegmentPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium
                .copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun EmptyCard(text: String) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}
