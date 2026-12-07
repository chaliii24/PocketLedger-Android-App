package com.pocketledger.app.util

import androidx.annotation.DrawableRes
import com.pocketledger.app.R

object IconUtils {

    private val byName = mapOf(
        "ic_food" to R.drawable.ic_food,
        "ic_transport" to R.drawable.ic_transport,
        "ic_utilities" to R.drawable.ic_utilities,
        "ic_entertainment" to R.drawable.ic_entertainment,
        "ic_health" to R.drawable.ic_health,
        "ic_salary" to R.drawable.ic_salary,
        "ic_freelance" to R.drawable.ic_freelance,
        "ic_business" to R.drawable.ic_business
    )

    /** Available icons when creating a custom category. */
    val selectable: List<Pair<String, Int>> = listOf(
        "ic_food" to R.drawable.ic_food,
        "ic_transport" to R.drawable.ic_transport,
        "ic_utilities" to R.drawable.ic_utilities,
        "ic_entertainment" to R.drawable.ic_entertainment,
        "ic_health" to R.drawable.ic_health,
        "ic_salary" to R.drawable.ic_salary,
        "ic_freelance" to R.drawable.ic_freelance,
        "ic_business" to R.drawable.ic_business,
        "ic_category_default" to R.drawable.ic_category_default
    )

    @DrawableRes
    fun resolve(iconName: String?): Int =
        byName[iconName] ?: R.drawable.ic_category_default
}
