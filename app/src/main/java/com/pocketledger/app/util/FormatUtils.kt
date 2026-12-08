package com.pocketledger.app.util

import java.text.NumberFormat
import java.util.Locale

object FormatUtils {

    private val pesoFormat: NumberFormat =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-PH")).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 2
        }

    /** Formats as Philippine Peso, e.g. ₱1,250.50 */
    fun peso(amount: Double): String = pesoFormat.format(amount)

    private val pesoShortFormat: NumberFormat =
        NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-PH")).apply {
            maximumFractionDigits = 0
            minimumFractionDigits = 0
        }

    /** Whole-peso money for tight bento labels, e.g. ₱2,000 */
    fun pesoShort(amount: Double): String = pesoShortFormat.format(amount)

    /** Signed money for cash-flow lines, e.g. "+₱3,000.00" / "-₱250.50" */
    fun signedPeso(amount: Double, type: String): String {
        val sign = if (type == com.pocketledger.app.data.TYPE_INCOME) "+" else "-"
        return sign + pesoFormat.format(kotlin.math.abs(amount))
    }

    fun percent(spent: Double, limit: Double): Int {
        if (limit <= 0) return 0
        return ((spent / limit) * 100).toInt()
    }
}
