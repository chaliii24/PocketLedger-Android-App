package com.pocketledger.app.ui.home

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.pocketledger.app.ui.compose.BudgetCardModel
import com.pocketledger.app.ui.compose.EditMonthlyCapSheet
import com.pocketledger.app.ui.compose.Pill
import com.pocketledger.app.ui.compose.RoundedProgress
import com.pocketledger.app.ui.compose.TintedIcon
import com.pocketledger.app.ui.compose.categoryAccent
import com.pocketledger.app.ui.compose.formatPercent
import com.pocketledger.app.ui.compose.tabularNumbers
import com.pocketledger.app.ui.compose.thresholdTone
import com.pocketledger.app.util.FormatUtils

/**
 * Non-scrollable 3-row bento grid for the Home screen's Monthly Budgets
 * section: one hero card, then two split rows of compact tiles.
 */
@Composable
fun HomeBudgetsSection(
    cards: List<BudgetCardModel>,
    availableBalance: Double,
    totalCaps: Double,
    onSaveCap: (categoryId: Long, monthKey: String, limit: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    if (cards.isEmpty()) return

    val sorted = remember(cards) { cards.sortedByDescending { it.usage } }
    var editing by remember { mutableStateOf<BudgetCardModel?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HeroBudgetCard(card = sorted[0], onClick = { editing = it })

        if (sorted.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                sorted.getOrNull(1)?.let {
                    CompactBudgetTile(it, Modifier.weight(1f)) { card -> editing = card }
                }
                sorted.getOrNull(2)?.let {
                    CompactBudgetTile(it, Modifier.weight(1f)) { card -> editing = card }
                }
            }
        }

        if (sorted.size > 3) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                sorted.getOrNull(3)?.let {
                    CompactBudgetTile(it, Modifier.weight(1f)) { card -> editing = card }
                }
                sorted.getOrNull(4)?.let {
                    CompactBudgetTile(it, Modifier.weight(1f)) { card -> editing = card }
                }
            }
        }
    }

    editing?.let { target ->
        EditMonthlyCapSheet(
            target = target,
            availableBalance = availableBalance,
            totalCapsThisMonth = totalCaps,
            onDismiss = { editing = null },
            onSave = { categoryId, monthKey, limit ->
                onSaveCap(categoryId, monthKey, limit)
                editing = null
            }
        )
    }
}

@Composable
private fun HeroBudgetCard(card: BudgetCardModel, onClick: (BudgetCardModel) -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val tone = thresholdTone(card.percent)
    val accent = categoryAccent(card.categoryId)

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
                    size = 40.dp,
                    iconSize = 20.dp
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
                    Text(
                        text = if (card.remaining >= 0.0) {
                            "${FormatUtils.peso(card.remaining)} left"
                        } else {
                            "${FormatUtils.peso(-card.remaining)} over"
                        },
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                Pill(
                    text = formatPercent(card.percent),
                    contentColor = tone.content,
                    containerColor = tone.container
                )
            }

            Spacer(Modifier.height(14.dp))

            RoundedProgress(
                progress = card.percent / 100f,
                color = tone.content,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                height = 8.dp
            )

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${FormatUtils.peso(card.spent)} spent",
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = "of ${FormatUtils.peso(card.limit)}",
                    style = MaterialTheme.typography.labelMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun CompactBudgetTile(
    card: BudgetCardModel,
    modifier: Modifier = Modifier,
    onClick: (BudgetCardModel) -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val tone = thresholdTone(card.percent)
    val accent = categoryAccent(card.categoryId)

    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(shape)
            .clickable { onClick(card) }
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TintedIcon(
                    iconName = card.iconName,
                    accent = accent,
                    size = 34.dp,
                    iconSize = 17.dp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = formatPercent(card.percent),
                    style = MaterialTheme.typography.titleSmall
                        .tabularNumbers()
                        .copy(fontWeight = FontWeight.Bold),
                    color = tone.content,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = card.name,
                style = MaterialTheme.typography.titleSmall
                    .copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = "${FormatUtils.pesoShort(card.spent)} / " +
                    FormatUtils.pesoShort(card.limit),
                style = MaterialTheme.typography.labelSmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(10.dp))

            RoundedProgress(
                progress = card.percent / 100f,
                color = tone.content,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                height = 6.dp
            )
        }
    }
}
