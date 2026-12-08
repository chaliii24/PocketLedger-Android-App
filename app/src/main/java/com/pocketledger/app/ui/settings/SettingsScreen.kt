package com.pocketledger.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketledger.app.BuildConfig
import com.pocketledger.app.R
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.ui.compose.Pill
import com.pocketledger.app.ui.compose.TintedIcon
import com.pocketledger.app.ui.compose.categoryAccent
import com.pocketledger.app.ui.compose.tabularNumbers
import com.pocketledger.app.ui.theme.LedgerTheme
import com.pocketledger.app.util.AppUpdateInfo
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.IconUtils

/** In-app updater state rendered by the App Updates card. */
sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object Checking : UpdateUiState
    data class UpToDate(val version: String) : UpdateUiState
    data class Available(
        val info: AppUpdateInfo,
        val downloading: Boolean = false,
        val progress: Float = 0f,
        val error: String? = null
    ) : UpdateUiState

    data class Failed(val message: String) : UpdateUiState
}

@Composable
fun SettingsScreen(
    userName: String,
    categories: List<Category>,
    biometricEnabled: Boolean,
    biometricAvailable: Boolean,
    darkMode: Boolean,
    updateState: UpdateUiState,
    /** Epoch millis of the last successful update check, 0 when never checked. */
    lastCheckedAt: Long,
    reportMonthLabel: String,
    onEditName: (String) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onAddCategory: (name: String, type: String, iconName: String) -> Unit,
    onDeleteCategory: (Category) -> Unit,
    onChangeReportMonth: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onCheckUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showNameDialog by remember { mutableStateOf(false) }
    var showCategoriesSheet by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }

    val incomeCount = categories.count { it.type == TYPE_INCOME }
    val expenseCount = categories.count { it.type == TYPE_EXPENSE }

    val availableTag = (updateState as? UpdateUiState.Available)?.info?.tag
    LaunchedEffect(availableTag) {
        if (availableTag != null) showUpdateSheet = true
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 20.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SettingsHeader()

        ProfileCard(
            userName = userName,
            onEdit = { showNameDialog = true }
        )

        SectionHeader("SECURITY & APPEARANCE")

        SecurityAppearanceCard(
            biometricEnabled = biometricEnabled,
            biometricAvailable = biometricAvailable,
            darkMode = darkMode,
            onToggleBiometric = onToggleBiometric,
            onToggleDarkMode = onToggleDarkMode
        )

        SectionHeader("CATEGORIES")

        ManageCategoriesCard(
            total = categories.size,
            income = incomeCount,
            expense = expenseCount,
            onManage = { showCategoriesSheet = true }
        )

        SectionHeader("APP UPDATES")

        AppUpdatesCard(
            updateState = updateState,
            lastCheckedAt = lastCheckedAt,
            onCheck = onCheckUpdates,
            onOpenSheet = { showUpdateSheet = true }
        )

        SectionHeader("REPORTS & BACKUP")

        ReportsCard(
            reportMonthLabel = reportMonthLabel,
            onChangeReportMonth = onChangeReportMonth,
            onExportCsv = onExportCsv,
            onExportPdf = onExportPdf,
            onBackup = onBackup,
            onRestore = onRestore
        )
    }

    if (showNameDialog) {
        NameDialog(
            currentName = userName,
            onDismiss = { showNameDialog = false },
            onSave = { name ->
                onEditName(name)
                showNameDialog = false
            }
        )
    }

    if (showCategoriesSheet) {
        ManageCategoriesSheet(
            categories = categories,
            onDismiss = { showCategoriesSheet = false },
            onAddCategory = onAddCategory,
            onDeleteCategory = onDeleteCategory
        )
    }

    if (showUpdateSheet) {
        val available = updateState as? UpdateUiState.Available
        if (available != null) {
            UpdateSheet(
                state = available,
                onDismiss = { showUpdateSheet = false },
                onDownload = onDownloadUpdate
            )
        }
    }
}

@Composable
private fun SettingsHeader() {
    val palette = LedgerTheme.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
            maxLines = 1
        )
        Pill(
            text = "100% Offline",
            contentColor = palette.onOkContainer,
            containerColor = palette.okContainer
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.padding(top = 6.dp)
    )
}

@Composable
private fun ProfileCard(userName: String, onEdit: () -> Unit) {
    val displayName = userName.ifBlank { "PocketLedger" }
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initialsOf(userName),
                    style = MaterialTheme.typography.titleMedium
                        .copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "PocketLedger • PHP (₱)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onEdit,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Edit", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun SecurityAppearanceCard(
    biometricEnabled: Boolean,
    biometricAvailable: Boolean,
    darkMode: Boolean,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            ToggleRow(
                iconRes = R.drawable.ic_lock,
                title = "Biometric app lock",
                subtitle = if (biometricAvailable) {
                    "Unlock with fingerprint or screen lock"
                } else {
                    "No fingerprint or screen lock set up"
                },
                checked = biometricEnabled,
                enabled = biometricAvailable,
                onCheckedChange = onToggleBiometric
            )
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(start = 68.dp)
            )
            ToggleRow(
                iconRes = R.drawable.ic_dark_mode,
                title = "Dark mode",
                subtitle = "Use the dark Material 3 palette",
                checked = darkMode,
                enabled = true,
                onCheckedChange = onToggleDarkMode
            )
        }
    }
}

@Composable
private fun ToggleRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
                    .copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
private fun ManageCategoriesCard(
    total: Int,
    income: Int,
    expense: Int,
    onManage: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable { onManage() }
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_list),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Manage categories",
                    style = MaterialTheme.typography.titleSmall
                        .copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = "$total categories ($income Income, $expense Expense)",
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = onManage,
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("Manage", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun AppUpdatesCard(
    updateState: UpdateUiState,
    lastCheckedAt: Long,
    onCheck: () -> Unit,
    onOpenSheet: () -> Unit
) {
    val palette = LedgerTheme.palette
    // "just now", "4m ago" … straight from the timestamp cached in Prefs.
    val checkedLabel = if (lastCheckedAt > 0L) DateUtils.since(lastCheckedAt) else null
    val statusText = when (updateState) {
        UpdateUiState.Idle -> if (checkedLabel == null) {
            "Check GitHub Releases for a newer build"
        } else {
            "Last checked $checkedLabel • tap Check to look again"
        }

        UpdateUiState.Checking -> "Checking for updates…"
        is UpdateUiState.UpToDate ->
            "Up to date • v${updateState.version}" +
                (checkedLabel?.let { " • checked $it" } ?: "")

        is UpdateUiState.Available ->
            "New version available • ${updateState.info.tag}" +
                (checkedLabel?.let { " • checked $it" } ?: "")

        is UpdateUiState.Failed -> updateState.message
    }
    val statusColor = when (updateState) {
        is UpdateUiState.UpToDate -> palette.ok
        is UpdateUiState.Available -> palette.warn
        is UpdateUiState.Failed -> palette.over
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_download),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "PocketLedger Updates",
                        style = MaterialTheme.typography.titleSmall
                            .copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "Installed: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                    modifier = Modifier.weight(1f),
                    maxLines = 2
                )
                Spacer(Modifier.width(8.dp))
                if (updateState is UpdateUiState.Available) {
                    FilledTonalButton(
                        onClick = onOpenSheet,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text("View", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(Modifier.width(6.dp))
                }
                FilledTonalButton(
                    onClick = onCheck,
                    enabled = updateState !is UpdateUiState.Checking,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text("Check", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ReportsCard(
    reportMonthLabel: String,
    onChangeReportMonth: () -> Unit,
    onExportCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onBackup: () -> Unit,
    onRestore: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onChangeReportMonth() }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Report month",
                        style = MaterialTheme.typography.titleSmall
                            .copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = reportMonthLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "Choose month",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onExportCsv,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export CSV", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onExportPdf,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export PDF", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onBackup,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Back up", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onRestore,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Restore", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun NameDialog(currentName: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var draft by remember { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Display name") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it.take(24) },
                label = { Text("Your name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft.trim()) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageCategoriesSheet(
    categories: List<Category>,
    onDismiss: () -> Unit,
    onAddCategory: (name: String, type: String, iconName: String) -> Unit,
    onDeleteCategory: (Category) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var filter by remember { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }

    val incomeCount = categories.count { it.type == TYPE_INCOME }
    val expenseCount = categories.count { it.type == TYPE_EXPENSE }
    val filtered = when (filter) {
        "Income" -> categories.filter { it.type == TYPE_INCOME }
        "Expense" -> categories.filter { it.type == TYPE_EXPENSE }
        else -> categories
    }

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Manage categories",
                        style = MaterialTheme.typography.titleLarge
                            .copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = "${categories.size} categories • $incomeCount Income • " +
                            "$expenseCount Expense",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = { showAddDialog = true },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text("+ Add", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Expense", "Income").forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (filtered.isEmpty()) {
                    Text(
                        text = "No categories in this filter yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                }
                filtered.forEach { category ->
                    CategoryRow(
                        category = category,
                        onDelete = { onDeleteCategory(category) }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddCategoryDialog(
            onDismiss = { showAddDialog = false },
            onCreate = { name, type, iconName ->
                onAddCategory(name, type, iconName)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun CategoryRow(category: Category, onDelete: () -> Unit) {
    val palette = LedgerTheme.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TintedIcon(
            iconName = category.icon_name,
            accent = categoryAccent(category.id),
            size = 36.dp,
            iconSize = 18.dp
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = category.name,
                style = MaterialTheme.typography.titleSmall
                    .copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Pill(
                text = (if (category.is_custom) "Custom" else "Default") +
                    " • " + (if (category.type == TYPE_INCOME) "Income" else "Expense"),
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onDelete, enabled = category.is_custom) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = "Delete ${category.name}",
                tint = if (category.is_custom) {
                    palette.over
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                },
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun AddCategoryDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, type: String, iconName: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TYPE_EXPENSE) }
    var iconName by remember { mutableStateOf(IconUtils.selectable.first().first) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Category name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == TYPE_EXPENSE,
                        onClick = { type = TYPE_EXPENSE },
                        label = { Text("Expense") }
                    )
                    FilterChip(
                        selected = type == TYPE_INCOME,
                        onClick = { type = TYPE_INCOME },
                        label = { Text("Income") }
                    )
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconUtils.selectable.forEach { (candidate, res) ->
                        val selected = candidate == iconName
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .clickable { iconName = candidate },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(res),
                                contentDescription = null,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name.trim(), type, iconName) },
                enabled = name.isNotBlank()
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpdateSheet(
    state: UpdateUiState.Available,
    onDismiss: () -> Unit,
    onDownload: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val palette = LedgerTheme.palette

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_download),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "${state.info.tag} available",
                        style = MaterialTheme.typography.titleLarge
                            .copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Installed: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.info.notes.ifBlank {
                        "No release notes were provided for this version."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .heightIn(max = 180.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                )
            }

            if (state.downloading || state.progress > 0f) {
                LinearProgressIndicator(
                    progress = { state.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            state.error?.let { message ->
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.over
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Later") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onDownload,
                    enabled = !state.downloading,
                    shape = RoundedCornerShape(50)
                ) {
                    Text(
                        text = if (state.downloading) "Downloading…" else "Download & Install",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

private fun initialsOf(name: String): String {
    val parts = name.trim().split(" ").filter { it.isNotBlank() }
    if (parts.isEmpty()) return "PL"
    return if (parts.size == 1) {
        parts[0].take(2).uppercase()
    } else {
        (parts[0].take(1) + parts[1].take(1)).uppercase()
    }
}
