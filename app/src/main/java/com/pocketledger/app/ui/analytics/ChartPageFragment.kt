package com.pocketledger.app.ui.analytics

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.github.mikephil.charting.formatter.ValueFormatter
import com.pocketledger.app.R
import com.pocketledger.app.databinding.PageChartBinding
import com.pocketledger.app.util.FormatUtils

/**
 * One page of the Analytics pager.
 * position 0 = pie/donut of expenses by category (this month)
 * position 1 = bar chart of monthly expense trend (last 6 months)
 */
class ChartPageFragment : Fragment() {

    private var _binding: PageChartBinding? = null
    private val binding get() = _binding!!
    private val viewModel: AnalyticsViewModel by activityViewModels()
    private val position: Int by lazy {
        requireArguments().getInt(ARG_POSITION)
    }

    private var lastState: AnalyticsUiState? = null

    /** Which series the bar page shows. The spec asks for weekly *and* monthly. */
    private var barMode: Int = MODE_MONTHLY

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = PageChartBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (position == 0) {
            setupPie()
        } else {
            setupBar()
            setupBarToggle()
        }
        viewModel.state.value.let { submit(it) }
    }

    fun submit(state: AnalyticsUiState) {
        lastState = state
        if (_binding == null) return
        if (position == 0) renderPie(state) else renderBar(state)
    }

    // ---------- Weekly / monthly switch ----------

    private fun setupBarToggle() {
        binding.barModeToggle.visibility = View.VISIBLE
        binding.weeklyToggle.setOnClickListener { setBarMode(MODE_WEEKLY) }
        binding.monthlyToggle.setOnClickListener { setBarMode(MODE_MONTHLY) }
        renderToggle()
    }

    private fun setBarMode(mode: Int) {
        if (barMode == mode) return
        barMode = mode
        renderToggle()
        lastState?.let { renderBar(it) }
    }

    private fun renderToggle() {
        val ctx = requireContext()
        val selectedBg = android.content.res.ColorStateList.valueOf(
            ContextCompat.getColor(ctx, R.color.ivy)
        )
        val unselectedBg = android.content.res.ColorStateList.valueOf(
            android.graphics.Color.TRANSPARENT
        )
        val weekly = barMode == MODE_WEEKLY
        binding.weeklyToggle.backgroundTintList = if (weekly) selectedBg else unselectedBg
        binding.monthlyToggle.backgroundTintList = if (weekly) unselectedBg else selectedBg
        binding.weeklyToggle.setTextColor(
            ContextCompat.getColor(ctx, if (weekly) R.color.white else R.color.gray)
        )
        binding.monthlyToggle.setTextColor(
            ContextCompat.getColor(ctx, if (weekly) R.color.gray else R.color.white)
        )
    }

    // ---------- Pie ----------

    private fun setupPie() {
        binding.pieChart.apply {
            visibility = View.VISIBLE
            binding.barChart.visibility = View.GONE
            setUsePercentValues(true)
            description.isEnabled = false
            isRotationEnabled = true
            setDrawHoleEnabled(true)
            holeRadius = 45f
            transparentCircleRadius = 50f
            // Match the card surface so the centre total stays readable in both
            // themes (a transparent circle would still be drawn with an alpha).
            val hole = ContextCompat.getColor(requireContext(), R.color.surface)
            setHoleColor(hole)
            setTransparentCircleColor(hole)
            setDrawEntryLabels(false)
            setEntryLabelTextSize(11f)
            setCenterTextSize(15f)
            setCenterTextColor(ContextCompat.getColor(requireContext(), R.color.black))
            legend.apply {
                isEnabled = true
                textColor = ContextCompat.getColor(requireContext(), R.color.gray)
                verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
                horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
                orientation = Legend.LegendOrientation.HORIZONTAL
                isWordWrapEnabled = true
            }
        }
    }

    private fun renderPie(state: AnalyticsUiState) {
        binding.chartTitle.text =
            "Expenses by category — " +
                com.pocketledger.app.util.DateUtils.formatMonthLabel(state.monthKey)

        if (state.categoryTotals.isEmpty()) {
            binding.pieChart.visibility = View.GONE
            binding.emptyText.visibility = View.VISIBLE
            return
        }
        binding.emptyText.visibility = View.GONE
        binding.pieChart.visibility = View.VISIBLE

        val entries = state.categoryTotals.map {
            PieEntry(it.total.toFloat(), it.category_name)
        }
        val colors = listOf(
            R.color.chart_1, R.color.chart_2, R.color.chart_3, R.color.chart_4,
            R.color.chart_5, R.color.chart_6, R.color.chart_7, R.color.chart_7b
        ).map { ContextCompat.getColor(requireContext(), it) }
        val dataSet = PieDataSet(entries, "").apply {
            this.colors = colors
            sliceSpace = 2f
            valueTextSize = 12f
            valueTextColor = Color.WHITE
        }
        binding.pieChart.data = PieData(dataSet).apply {
            setValueFormatter(PercentFormatter(binding.pieChart))
        }
        binding.pieChart.centerText =
            FormatUtils.peso(state.totalExpense)
        binding.pieChart.animateY(600)
        binding.pieChart.invalidate()
    }

    // ---------- Bar ----------

    private fun setupBar() {
        binding.barChart.apply {
            visibility = View.VISIBLE
            binding.pieChart.visibility = View.GONE
            description.isEnabled = false
            setDrawGridBackground(false)
            legend.apply {
                isEnabled = true
                verticalAlignment = Legend.LegendVerticalAlignment.TOP
                horizontalAlignment = Legend.LegendHorizontalAlignment.RIGHT
            }
            axisRight.isEnabled = false
            val grid = ContextCompat.getColor(requireContext(), R.color.outline)
            val label = ContextCompat.getColor(requireContext(), R.color.gray)
            axisLeft.textColor = label
            axisLeft.gridColor = grid
            axisLeft.axisLineColor = grid
            xAxis.textColor = label
            xAxis.gridColor = Color.TRANSPARENT
            xAxis.axisLineColor = grid
            legend.textColor = label
            axisLeft.valueFormatter = object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    return if (value >= 1000)
                        "%.0fk".format(value / 1000)
                    else "%.0f".format(value)
                }
            }
            axisLeft.granularity = 1f
            xAxis.position =
                com.github.mikephil.charting.components.XAxis.XAxisPosition.BOTTOM
            setTouchEnabled(true)
            isDragEnabled = true
            setScaleEnabled(false)
            animateY(600)
        }
    }

    private fun renderBar(state: AnalyticsUiState) {
        val weekly = barMode == MODE_WEEKLY
        binding.chartTitle.text = if (weekly)
            "Weekly expenses — last ${state.weeklyTotals.size} weeks"
        else
            "Monthly expenses — last 6 months"

        val labels: List<String>
        val values: List<Float>
        if (weekly) {
            labels = state.weeklyTotals.map { it.label }
            values = state.weeklyTotals.map { it.total.toFloat() }
        } else {
            val keys = com.pocketledger.app.util.DateUtils.lastNMonthKeys(6)
            val byMonth = state.monthlyTotals.associate { it.month to it.total }
            labels = keys.map { com.pocketledger.app.util.DateUtils.formatShortMonth(it) }
            values = keys.map { (byMonth[it] ?: 0.0).toFloat() }
        }

        if (labels.isEmpty() || values.sum() <= 0f) {
            binding.barChart.visibility = View.GONE
            binding.emptyText.visibility = View.VISIBLE
            return
        }
        binding.emptyText.visibility = View.GONE
        binding.barChart.visibility = View.VISIBLE

        val entries = values.mapIndexed { index, value ->
            com.github.mikephil.charting.data.BarEntry(index.toFloat(), value)
        }

        val dataSet = com.github.mikephil.charting.data.BarDataSet(entries, "Expenses")
            .apply {
                color = ContextCompat.getColor(requireContext(), R.color.chart_1)
                valueTextSize = 10f
                setDrawValues(true)
                // Empty weeks/months would otherwise print a row of "0" labels.
                valueFormatter = object : ValueFormatter() {
                    override fun getFormattedValue(value: Float): String =
                        if (value <= 0f) "" else "%,.0f".format(value.toDouble())
                }
            }
        binding.barChart.data =
            com.github.mikephil.charting.data.BarData(dataSet).apply {
                barWidth = 0.6f
            }
        binding.barChart.xAxis.valueFormatter =
            object : ValueFormatter() {
                override fun getFormattedValue(value: Float): String {
                    val i = value.toInt()
                    return labels.getOrNull(i) ?: ""
                }
            }
        binding.barChart.xAxis.granularity = 1f
        binding.barChart.xAxis.labelCount = labels.size
        binding.barChart.setFitBars(true)
        binding.barChart.invalidate()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val ARG_POSITION = "position"
        private const val MODE_WEEKLY = 0
        private const val MODE_MONTHLY = 1

        fun newInstance(position: Int): ChartPageFragment =
            ChartPageFragment().apply {
                arguments = Bundle().apply { putInt(ARG_POSITION, position) }
            }
    }
}
