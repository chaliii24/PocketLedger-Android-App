package com.pocketledger.app.ui.settings

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.pocketledger.app.BuildConfig
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.data.TransactionWithCategory
import com.pocketledger.app.ui.theme.PocketLedgerTheme
import com.pocketledger.app.util.AppUpdateConfig
import com.pocketledger.app.util.AppUpdateInfo
import com.pocketledger.app.util.AppUpdater
import com.pocketledger.app.util.BackupManager
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.Prefs
import com.pocketledger.app.util.ReportExporter
import com.pocketledger.app.util.ThemeTransition
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private val db by lazy { AppDatabase.getInstance(requireContext()) }

    private var reportMonthKey: String = DateUtils.currentMonthKey()

    // In-app updater (GitHub Releases)
    private var updateJob: Job? = null

    // Compose-observed state
    private var userName by mutableStateOf("")
    private var darkMode by mutableStateOf(false)
    private var biometricEnabled by mutableStateOf(false)
    private var biometricAvailable by mutableStateOf(false)
    private var reportMonthLabel by mutableStateOf("")
    private var updateState by mutableStateOf<UpdateUiState>(UpdateUiState.Idle)
    private var lastUpdateCheckAt by mutableStateOf(0L)

    // ---- Export targets ----
    private var pendingExport: PendingExport? = null
    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingExport ?: return@registerForActivityResult
        pendingExport = null
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val uri = result.data?.data
        if (uri == null) {
            toast("Export cancelled")
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            try {
                val rows = rowsForMonth(pending.monthKey)
                val (income, expense) = sumsForMonth(pending.monthKey)
                when (pending.kind) {
                    Kind.CSV -> ReportExporter.exportCsv(
                        requireContext(), uri, pending.label, rows, income, expense
                    )
                    Kind.PDF -> ReportExporter.exportPdf(
                        requireContext(), uri, pending.label, rows, income, expense
                    )
                    Kind.BACKUP -> BackupManager.backup(requireContext(), uri)
                    Kind.RESTORE -> BackupManager.restore(requireContext(), uri)
                }
                val message = when (pending.kind) {
                    Kind.CSV -> "CSV report saved"
                    Kind.PDF -> "PDF report saved"
                    Kind.BACKUP -> "Backup saved (${rows.size} transactions)"
                    Kind.RESTORE -> "Restore complete — restart the app to refresh"
                }
                toast(message)
            } catch (e: Exception) {
                toast("Failed: ${e.message ?: "unknown error"}")
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val context = requireContext()
        userName = Prefs.userName(context) ?: ""
        darkMode = Prefs.isDarkMode(context)
        biometricEnabled = Prefs.isBiometricEnabled(context)
        biometricAvailable = BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS
        reportMonthLabel = DateUtils.formatMonthLabel(reportMonthKey)
        lastUpdateCheckAt = Prefs.lastUpdateCheckAt(context)

        return ComposeView(context).apply {
            setContent {
                PocketLedgerTheme {
                    val categories by db.categoryDao()
                        .getAll()
                        .collectAsState(initial = emptyList())

                    SettingsScreen(
                        userName = userName,
                        categories = categories,
                        biometricEnabled = biometricEnabled,
                        biometricAvailable = biometricAvailable,
                        darkMode = darkMode,
                        updateState = updateState,
                        lastCheckedAt = lastUpdateCheckAt,
                        reportMonthLabel = reportMonthLabel,
                        onEditName = ::saveUserName,
                        onToggleBiometric = ::applyBiometricEnabled,
                        onToggleDarkMode = ::applyDarkMode,
                        onAddCategory = ::addCategory,
                        onDeleteCategory = ::confirmDeleteCategory,
                        onChangeReportMonth = ::pickReportMonth,
                        onExportCsv = { launchExport(Kind.CSV) },
                        onExportPdf = { launchExport(Kind.PDF) },
                        onBackup = ::backup,
                        onRestore = ::restore,
                        onCheckUpdates = ::checkForUpdates,
                        onDownloadUpdate = ::downloadUpdate
                    )
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        updateJob?.cancel()
        updateJob = null
    }

    // ---------- Profile / appearance ----------

    private fun saveUserName(name: String) {
        Prefs.setUserName(requireContext(), name)
        userName = Prefs.userName(requireContext()) ?: ""
    }

    private fun applyBiometricEnabled(enabled: Boolean) {
        if (enabled && !biometricAvailable) {
            toast("Set up a fingerprint or screen lock in system settings first")
            return
        }
        Prefs.setBiometricEnabled(requireContext(), enabled)
        biometricEnabled = enabled
        toast(if (enabled) "App lock enabled" else "App lock disabled")
    }

    private fun applyDarkMode(enabled: Boolean) {
        if (enabled == Prefs.isDarkMode(requireContext())) return
        Prefs.setDarkMode(requireContext(), enabled)
        darkMode = enabled
        // Snapshots the screen, recreates the activity with the new night mode
        // and cross-fades, so the theme blends instead of hard-cutting.
        val activity = activity ?: return
        ThemeTransition.crossfade(activity) {
            AppCompatDelegate.setDefaultNightMode(
                if (enabled) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }

    // ---------- Categories ----------

    private fun addCategory(name: String, type: String, iconName: String) {
        lifecycleScope.launch {
            db.categoryDao().insert(
                Category(
                    name = name,
                    icon_name = iconName,
                    is_custom = true,
                    type = if (type == TYPE_INCOME) TYPE_INCOME else TYPE_EXPENSE
                )
            )
            toast("Category \"$name\" created")
        }
    }

    private fun confirmDeleteCategory(category: Category) {
        if (!category.is_custom) {
            toast("Default categories can't be deleted")
            return
        }
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete category?")
            .setMessage(
                "\"${category.name}\" and all its transactions and budgets " +
                    "will be permanently removed."
            )
            .setPositiveButton("Delete") { _, _ ->
                lifecycleScope.launch {
                    db.categoryDao().delete(category)
                    toast("Deleted \"${category.name}\"")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Export ----------

    private fun pickReportMonth() {
        val months = DateUtils.lastNMonthKeys(24).reversed()
        val labels = months.map { DateUtils.formatMonthLabel(it) }.toTypedArray()
        val current = months.indexOf(reportMonthKey).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Report month")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                reportMonthKey = months[which]
                reportMonthLabel = DateUtils.formatMonthLabel(reportMonthKey)
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun launchExport(kind: Kind) {
        val label = DateUtils.formatMonthLabel(reportMonthKey)
        val stamp = reportMonthKey
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = when (kind) {
                Kind.CSV -> "text/csv"
                Kind.PDF -> "application/pdf"
                else -> "application/json"
            }
            putExtra(
                Intent.EXTRA_TITLE,
                when (kind) {
                    Kind.CSV -> "PocketLedger-$stamp.csv"
                    Kind.PDF -> "PocketLedger-$stamp.pdf"
                    else -> "PocketLedger-backup-$stamp.json"
                }
            )
        }
        pendingExport = PendingExport(kind, reportMonthKey, label)
        exportLauncher.launch(intent)
    }

    // ---------- Backup / Restore ----------

    private fun backup() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(
                Intent.EXTRA_TITLE,
                "PocketLedger-backup-${DateUtils.fileStamp()}.json"
            )
        }
        pendingExport = PendingExport(Kind.BACKUP, DateUtils.currentMonthKey(), "")
        exportLauncher.launch(intent)
    }

    private fun restore() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Restore backup?")
            .setMessage(
                "Restoring REPLACES all current data (categories, budgets " +
                    "and transactions) with the contents of the backup file. " +
                    "This cannot be undone."
            )
            .setPositiveButton("Choose file") { _, _ ->
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(
                        Intent.EXTRA_MIME_TYPES,
                        arrayOf("application/json", "text/plain", "*/*")
                    )
                }
                pendingExport = PendingExport(Kind.RESTORE, DateUtils.currentMonthKey(), "")
                exportLauncher.launch(intent)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- App updates (GitHub Releases) ----------

    private fun checkForUpdates() {
        if (updateJob?.isActive == true) return

        val context = requireContext()
        updateState = UpdateUiState.Checking
        updateJob = lifecycleScope.launch {
            updateState = try {
                val info = AppUpdater.check(context)
                // The timestamp is written by the updater; surface it so the
                // card can show when the last real check happened.
                lastUpdateCheckAt = Prefs.lastUpdateCheckAt(context)
                if (AppUpdater.isNewer(info.version)) {
                    UpdateUiState.Available(info)
                } else {
                    UpdateUiState.UpToDate(BuildConfig.VERSION_NAME)
                }
            } catch (e: AppUpdater.UpdateException) {
                UpdateUiState.Failed(e.message ?: "Update check failed")
            } catch (e: Exception) {
                UpdateUiState.Failed(e.message ?: "Update check failed")
            }
        }
    }

    private fun downloadUpdate() {
        val available = updateState as? UpdateUiState.Available ?: return
        if (available.downloading) return

        val context = requireContext()

        // Android 8+: the user must allow this app to install unknown apps.
        if (!AppUpdater.canInstall(context)) {
            toast("Allow installing unknown apps, then tap Download & Install again")
            AppUpdater.requestInstallPermission(context)
            return
        }

        updateState = available.copy(downloading = true, progress = 0f, error = null)
        updateJob = lifecycleScope.launch {
            try {
                val apk = AppUpdater.download(
                    context = context,
                    apkUrl = available.info.apkUrl,
                    expectedSha256 = available.info.sha256,
                    onProgress = { fraction ->
                        updateState = available.copy(
                            downloading = true,
                            progress = fraction,
                            error = null
                        )
                    }
                )
                updateState = available.copy(downloading = false, progress = 1f)
                AppUpdater.install(context, apk)
            } catch (e: AppUpdater.SignatureMismatchException) {
                // Android can never install this build over the current one;
                // walk the user through backup → reinstall → restore instead.
                updateState = available.copy(
                    downloading = false,
                    error = e.message ?: "Signature mismatch"
                )
                showReinstallDialog(available.info)
            } catch (e: AppUpdater.UpdateException) {
                updateState = available.copy(
                    downloading = false,
                    error = e.message ?: "Download failed"
                )
            } catch (e: Exception) {
                updateState = available.copy(
                    downloading = false,
                    error = e.message ?: "Download failed"
                )
            }
        }
    }

    /** Explains the one-time backup → reinstall → restore flow when signatures differ. */
    private fun showReinstallDialog(info: AppUpdateInfo) {
        if (!isAdded) return
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("One-time reinstall needed")
            .setMessage(
                "The new version is signed with a different key than the copy of " +
                    "PocketLedger on this device, so Android will not install it as an " +
                    "update. This only happens when the signing key changes — it will " +
                    "not happen again.\n\n" +
                    "1. Back up your data (button below).\n" +
                    "2. Uninstall PocketLedger.\n" +
                    "3. Install the new version from the release page, then restore " +
                    "your backup.\n\n" +
                    "From then on, every update installs from inside the app."
            )
            .setPositiveButton("Back up data") { _, _ -> backup() }
            .setNeutralButton("Open release page") { _, _ -> openReleasePage(info) }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun openReleasePage(info: AppUpdateInfo) {
        val url = AppUpdateConfig.releasePageUrl(info.tag)
        val launched = runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
        if (launched.isFailure) toast("Could not open $url")
    }

    // ---------- Data helpers ----------

    private suspend fun rowsForMonth(monthKey: String): List<TransactionWithCategory> {
        val start = DateUtils.monthStartIso(monthKey)
        val end = DateUtils.monthEndIso(monthKey)
        return db.transactionDao().getBetweenOnce(start, end)
    }

    private suspend fun sumsForMonth(monthKey: String): Pair<Double, Double> {
        val rows = rowsForMonth(monthKey)
        val income = rows.filter { it.type == TYPE_INCOME }.sumOf { it.amount }
        val expense = rows.filter { it.type == TYPE_EXPENSE }.sumOf { it.amount }
        return income to expense
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    private enum class Kind { CSV, PDF, BACKUP, RESTORE }

    private data class PendingExport(
        val kind: Kind,
        val monthKey: String,
        val label: String
    )
}
