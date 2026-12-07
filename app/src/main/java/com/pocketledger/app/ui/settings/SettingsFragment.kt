package com.pocketledger.app.ui.settings

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.pocketledger.app.R
import com.pocketledger.app.BuildConfig
import com.pocketledger.app.data.AppDatabase
import com.pocketledger.app.data.Category
import com.pocketledger.app.data.TYPE_EXPENSE
import com.pocketledger.app.data.TYPE_INCOME
import com.pocketledger.app.data.TransactionWithCategory
import com.pocketledger.app.databinding.FragmentSettingsBinding
import com.pocketledger.app.util.AppUpdater
import com.pocketledger.app.util.AppUpdateInfo
import com.pocketledger.app.util.BackupManager
import com.pocketledger.app.util.DateUtils
import com.pocketledger.app.util.IconUtils
import com.pocketledger.app.util.Prefs
import com.pocketledger.app.util.ReportExporter
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private val db by lazy { AppDatabase.getInstance(requireContext()) }

    private var reportMonthKey: String = DateUtils.currentMonthKey()

    // In-app updater (GitHub Releases)
    private var updateJob: Job? = null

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
        viewLifecycleOwner.lifecycleScope.launch {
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
                val msg = when (pending.kind) {
                    Kind.CSV -> "CSV report saved"
                    Kind.PDF -> "PDF report saved"
                    Kind.BACKUP -> "Backup saved (${rows.size} transactions)"
                    Kind.RESTORE -> "Restore complete — restart the app to refresh"
                }
                Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG).show()
                if (pending.kind == Kind.RESTORE) {
                    Toast.makeText(
                        requireContext(),
                        "Data restored from backup",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (e: Exception) {
                Snackbar.make(
                    binding.root,
                    "Failed: ${e.message ?: "unknown error"}",
                    Snackbar.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        setupBiometric()
        setupTheme()
        setupCategories()
        setupExport()
        setupBackup()
        setupUpdates()
        updateReportMonthLabel()
    }

    // ---------- Biometric ----------

    private fun setupBiometric() {
        val available = BiometricManager.from(requireContext()).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) == BiometricManager.BIOMETRIC_SUCCESS

        binding.biometricSwitch.isChecked =
            available && Prefs.isBiometricEnabled(requireContext())

        if (!available) {
            binding.biometricSwitch.isEnabled = false
            binding.biometricSubtitle.text =
                "No fingerprint or screen lock set up on this device"
        }

        binding.biometricSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked && !available) {
                binding.biometricSwitch.isChecked = false
                toast("Set up a fingerprint or screen lock in system settings first")
                return@setOnCheckedChangeListener
            }
            Prefs.setBiometricEnabled(requireContext(), checked)
            toast(if (checked) "App lock enabled" else "App lock disabled")
        }
    }

    // ---------- Appearance ----------

    private fun setupTheme() {
        binding.darkModeSwitch.isChecked = Prefs.isDarkMode(requireContext())
        binding.darkModeSwitch.setOnCheckedChangeListener { _, checked ->
            if (checked == Prefs.isDarkMode(requireContext())) return@setOnCheckedChangeListener
            Prefs.setDarkMode(requireContext(), checked)
            // Recreates the activity and re-applies the colour resources.
            AppCompatDelegate.setDefaultNightMode(
                if (checked) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }

    // ---------- Categories ----------

    private fun setupCategories() {
        val adapter = CategoryAdapter(
            onDelete = { cat -> confirmDeleteCategory(cat) }
        )
        binding.categoryList.layoutManager = LinearLayoutManager(requireContext())
        binding.categoryList.adapter = adapter

        viewLifecycleOwner.lifecycleScope.launch {
            db.categoryDao().getAll().collectLatest { cats ->
                adapter.submitList(cats)
            }
        }

        binding.addCategoryButton.setOnClickListener { showAddCategoryDialog() }
    }

    private fun showAddCategoryDialog() {
        val ctx = requireContext()
        val density = resources.displayMetrics.density

        // Only the TextInputLayout carries the hint: the EditText must not have
        // one too, otherwise the label and the placeholder are drawn on top of
        // each other and the input looks unreadable.
        val nameInput = TextInputEditText(ctx).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT
            textSize = 15f
        }
        val nameLayout = TextInputLayout(ctx).apply {
            hint = "Category name"
            boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
            val radius = 12f * density
            setBoxCornerRadii(radius, radius, radius, radius)
            addView(
                nameInput,
                android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        var selectedIcon = IconUtils.selectable.first().first
        val iconNames = IconUtils.selectable.map { it.first }
        val iconLabels = IconUtils.selectable.map {
            it.first.removePrefix("ic_").replace('_', ' ')
                .replaceFirstChar { c -> c.uppercase() }
        }

        // Expense / Income choice: custom categories are type-scoped, so a
        // custom "Business" only appears on the tab it belongs to.
        val typeGroup = android.widget.RadioGroup(ctx).apply {
            orientation = android.widget.RadioGroup.HORIZONTAL
            addView(android.widget.RadioButton(ctx).apply {
                id = TYPE_EXPENSE_ID
                text = "Expense"
                isChecked = true
            })
            addView(android.widget.RadioButton(ctx).apply {
                id = TYPE_INCOME_ID
                text = "Income"
            })
        }
        val typeLabel = android.widget.TextView(ctx).apply {
            text = "Type"
            textSize = 12f
            setTextColor(ContextCompat.getColor(ctx, R.color.gray))
        }

        val iconLabel = android.widget.TextView(ctx).apply {
            text = "Icon"
            textSize = 12f
            setTextColor(ContextCompat.getColor(ctx, R.color.gray))
        }
        val iconSpinner = android.widget.Spinner(ctx).apply {
            adapter = android.widget.ArrayAdapter(
                ctx,
                android.R.layout.simple_spinner_item,
                iconLabels
            ).apply {
                setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(
                    parent: android.widget.AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    selectedIcon = iconNames[position]
                }

                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            }
        }

        val box = android.widget.LinearLayout(ctx).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val h = (24 * density).toInt()
            setPadding(h, 0, h, 0)
            addView(nameLayout, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * density).toInt() })
            addView(typeLabel, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * density).toInt() })
            addView(typeGroup)
            addView(iconLabel, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * density).toInt() })
            addView(iconSpinner, android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (4 * density).toInt() })
        }

        MaterialAlertDialogBuilder(ctx)
            .setTitle("New category")
            .setView(box)
            .setPositiveButton("Create") { _, _ ->
                val name = nameInput.text?.toString()?.trim().orEmpty()
                if (name.isEmpty()) {
                    toast("Name cannot be empty")
                    return@setPositiveButton
                }
                val type = if (typeGroup.checkedRadioButtonId == TYPE_INCOME_ID)
                    TYPE_INCOME else TYPE_EXPENSE
                viewLifecycleOwner.lifecycleScope.launch {
                    db.categoryDao().insert(
                        Category(
                            name = name,
                            icon_name = selectedIcon,
                            is_custom = true,
                            type = type
                        )
                    )
                    toast("Category \"$name\" created")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDeleteCategory(cat: Category) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete category?")
            .setMessage(
                "\"${cat.name}\" and all its transactions and budgets " +
                    "will be permanently removed."
            )
            .setPositiveButton("Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    db.categoryDao().delete(cat)
                    toast("Deleted \"${cat.name}\"")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Export ----------

    private fun setupExport() {
        binding.reportMonthLabel.setOnClickListener { pickReportMonth() }

        binding.exportCsvButton.setOnClickListener {
            launchExport(Kind.CSV)
        }
        binding.exportPdfButton.setOnClickListener {
            launchExport(Kind.PDF)
        }
    }

    private fun pickReportMonth() {
        val months = DateUtils.lastNMonthKeys(24).reversed()
        val labels = months.map {
            DateUtils.formatMonthLabel(it)
        }.toTypedArray()
        val current = months.indexOf(reportMonthKey).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Report month")
            .setSingleChoiceItems(labels, current) { dialog, which ->
                reportMonthKey = months[which]
                updateReportMonthLabel()
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun updateReportMonthLabel() {
        binding.reportMonthLabel.text = DateUtils.formatMonthLabel(reportMonthKey)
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

    private fun setupBackup() {
        binding.backupButton.setOnClickListener {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/json"
                putExtra(
                    Intent.EXTRA_TITLE,
                    "PocketLedger-backup-${DateUtils.fileStamp()}.json"
                )
            }
            pendingExport = PendingExport(
                Kind.BACKUP,
                DateUtils.currentMonthKey(),
                ""
            )
            exportLauncher.launch(intent)
        }

        binding.restoreButton.setOnClickListener {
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
                    pendingExport = PendingExport(
                        Kind.RESTORE,
                        DateUtils.currentMonthKey(),
                        ""
                    )
                    exportLauncher.launch(intent)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    // ---------- App updates (GitHub Releases) ----------

    private fun setupUpdates() {
        binding.updateVersionLabel.text = "Installed version · v${BuildConfig.VERSION_NAME}"
        binding.updateStatus.text = "Checks GitHub Releases for a newer APK"
        binding.checkUpdateButton.setOnClickListener { checkForUpdates() }
    }

    private fun checkForUpdates() {
        if (updateJob?.isActive == true) return

        binding.checkUpdateButton.isEnabled = false
        binding.updateStatus.text = "Checking for updates…"
        binding.updateProgress.visibility = View.VISIBLE
        binding.updateProgress.isIndeterminate = true

        updateJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val info = AppUpdater.check()
                if (AppUpdater.isNewer(info.version)) {
                    binding.updateStatus.text = "New version available: ${info.tag}"
                    showUpdateDialog(info)
                } else {
                    binding.updateStatus.text =
                        "You're on the latest version (v${BuildConfig.VERSION_NAME})"
                }
            } catch (e: AppUpdater.UpdateException) {
                binding.updateStatus.text = e.message ?: "Update check failed"
            } catch (e: Exception) {
                binding.updateStatus.text =
                    "Update check failed: ${e.message ?: "unknown error"}"
            } finally {
                binding.updateProgress.visibility = View.GONE
                binding.checkUpdateButton.isEnabled = true
            }
        }
    }

    private fun showUpdateDialog(info: AppUpdateInfo) {
        val ctx = requireContext()
        val dialogView = LayoutInflater.from(ctx)
            .inflate(R.layout.dialog_update, null, false)

        dialogView.findViewById<TextView>(R.id.updateNewVersion).text =
            "${info.tag}  ·  installed v${BuildConfig.VERSION_NAME}"
        dialogView.findViewById<TextView>(R.id.updateNotes).text =
            info.notes.ifBlank { "No release notes were provided for this version." }

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle("Update available")
            .setView(dialogView)
            .setPositiveButton("Download & Install", null)
            .setNegativeButton("Later", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                startUpdateDownload(info, dialogView, dialog)
            }
        }
        dialog.show()
    }

    private fun startUpdateDownload(
        info: AppUpdateInfo,
        dialogView: View,
        dialog: AlertDialog
    ) {
        val ctx = requireContext()

        // Android 8+: the user must allow this app to install unknown apps.
        if (!AppUpdater.canInstall(ctx)) {
            toast("Allow installing unknown apps, then tap Download & Install again")
            AppUpdater.requestInstallPermission(ctx)
            return
        }

        val progress = dialogView.findViewById<ProgressBar>(R.id.dialogDownloadProgress)
        val status = dialogView.findViewById<TextView>(R.id.dialogDownloadStatus)
        val button = dialog.getButton(AlertDialog.BUTTON_POSITIVE)

        progress.visibility = View.VISIBLE
        progress.isIndeterminate = false
        status.visibility = View.VISIBLE
        status.text = "Downloading… 0%"
        button.isEnabled = false
        button.text = "Downloading…"

        updateJob = viewLifecycleOwner.lifecycleScope.launch {
            try {
                val apk = AppUpdater.download(ctx, info.apkUrl) { fraction ->
                    val percent = (fraction * 100).toInt()
                    dialogView.post {
                        progress.progress = percent
                        status.text = "Downloading… $percent%"
                    }
                }
                status.text = "Launching installer…"
                AppUpdater.install(ctx, apk)
                dialog.dismiss()
                binding.updateStatus.text = "Downloaded ${info.tag} — finish the install"
            } catch (e: AppUpdater.UpdateException) {
                progress.visibility = View.GONE
                status.text = "Failed: ${e.message ?: "unknown error"}"
                button.isEnabled = true
                button.text = "Download & Install"
            } catch (e: Exception) {
                progress.visibility = View.GONE
                status.text = "Failed: ${e.message ?: "unknown error"}"
                button.isEnabled = true
                button.text = "Download & Install"
            }
        }
    }

    // ---------- Data helpers ----------

    private suspend fun rowsForMonth(monthKey: String): List<TransactionWithCategory> {
        val start = DateUtils.monthStartIso(monthKey)
        val end = DateUtils.monthEndIso(monthKey)
        return db.transactionDao().getBetweenOnce(start, end)
    }

    private suspend fun sumsForMonth(monthKey: String): Pair<Double, Double> {
        val rows = rowsForMonth(monthKey)
        val income = rows.filter { it.type == com.pocketledger.app.data.TYPE_INCOME }
            .sumOf { it.amount }
        val expense = rows.filter { it.type == com.pocketledger.app.data.TYPE_EXPENSE }
            .sumOf { it.amount }
        return income to expense
    }

    private fun toast(msg: String) {
        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        updateJob?.cancel()
        updateJob = null
        _binding = null
    }

    private enum class Kind { CSV, PDF, BACKUP, RESTORE }
    private data class PendingExport(val kind: Kind, val monthKey: String, val label: String)

    private companion object {
        const val TYPE_EXPENSE_ID = 1
        const val TYPE_INCOME_ID = 2
    }
}
