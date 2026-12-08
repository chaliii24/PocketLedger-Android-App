package com.pocketledger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.pocketledger.app.R

/** Brand font used across the Compose screens. */
val Manrope = FontFamily(
    Font(R.font.manrope_regular, FontWeight.Normal),
    Font(R.font.manrope_medium, FontWeight.Medium),
    Font(R.font.manrope_semibold, FontWeight.SemiBold),
    Font(R.font.manrope_bold, FontWeight.Bold),
    Font(R.font.manrope_extrabold, FontWeight.ExtraBold)
)

private val Ivy = Color(0xFF6B4DFF)

private val LightScheme = lightColorScheme(
    primary = Ivy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE9E3FF),
    onPrimaryContainer = Color(0xFF3A2A99),
    inversePrimary = Color(0xFF8B6BFF),
    secondary = Color(0xFF5E5A73),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEFEBFF),
    onSecondaryContainer = Color(0xFF3A2A99),
    tertiary = Color(0xFF0E9F6E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCF7EC),
    onTertiaryContainer = Color(0xFF056445),
    background = Color(0xFFF7F6F9),
    onBackground = Color(0xFF111114),
    surface = Color(0xFFF7F6F9),
    onSurface = Color(0xFF111114),
    surfaceVariant = Color(0xFFF1EFF5),
    onSurfaceVariant = Color(0xFF615F68),
    surfaceTint = Ivy,
    inverseSurface = Color(0xFF1B1B21),
    inverseOnSurface = Color(0xFFF3F1F7),
    error = Color(0xFFD92D4B),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E9),
    onErrorContainer = Color(0xFF8C0F28),
    outline = Color(0xFFDEDCE5),
    outlineVariant = Color(0xFFE5E3EA),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFEFEDF3),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFAFD),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFF1EFF5)
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9B84FF),
    onPrimary = Color(0xFF23124F),
    primaryContainer = Color(0xFF2C2456),
    onPrimaryContainer = Color(0xFFCFC4FF),
    inversePrimary = Color(0xFF6B4DFF),
    secondary = Color(0xFFC9C4DA),
    onSecondary = Color(0xFF2C2838),
    secondaryContainer = Color(0xFF3B3552),
    onSecondaryContainer = Color(0xFFE7E1FF),
    tertiary = Color(0xFF34D399),
    onTertiary = Color(0xFF023928),
    tertiaryContainer = Color(0xFF123B2E),
    onTertiaryContainer = Color(0xFF6EE7B7),
    background = Color(0xFF121216),
    onBackground = Color(0xFFE9E7EE),
    surface = Color(0xFF121216),
    onSurface = Color(0xFFE9E7EE),
    surfaceVariant = Color(0xFF26262D),
    onSurfaceVariant = Color(0xFFA9A6B3),
    surfaceTint = Color(0xFF9B84FF),
    inverseSurface = Color(0xFFE9E7EE),
    inverseOnSurface = Color(0xFF1B1B21),
    error = Color(0xFFFF7A90),
    onError = Color(0xFF3A0A14),
    errorContainer = Color(0xFF3A1A22),
    onErrorContainer = Color(0xFFFFB3BF),
    outline = Color(0xFF4A4952),
    outlineVariant = Color(0xFF34343C),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF2C2C33),
    surfaceDim = Color(0xFF121216),
    surfaceContainerLowest = Color(0xFF0D0D10),
    surfaceContainerLow = Color(0xFF17171C),
    surfaceContainer = Color(0xFF1B1B21),
    surfaceContainerHigh = Color(0xFF232329),
    surfaceContainerHighest = Color(0xFF2A2A31)
)

/**
 * Semantic colours the budget / analytics screens rely on. They are not part of
 * the Material 3 colour scheme (which only carries primary / error tones) and
 * are tuned per theme so badges keep their contrast.
 */
@Immutable
data class LedgerPalette(
    val ok: Color,
    val okContainer: Color,
    val onOkContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val onWarnContainer: Color,
    val over: Color,
    val overContainer: Color,
    val onOverContainer: Color,
    val income: Color,
    val expense: Color,
    val chart: List<Color>
)

private val LightPalette = LedgerPalette(
    ok = Color(0xFF0E9F6E),
    okContainer = Color(0xFFDCF7EC),
    onOkContainer = Color(0xFF056445),
    warn = Color(0xFFB45309),
    warnContainer = Color(0xFFFDF0D5),
    onWarnContainer = Color(0xFF7A3E00),
    over = Color(0xFFD92D4B),
    overContainer = Color(0xFFFFE4E9),
    onOverContainer = Color(0xFF8C0F28),
    income = Color(0xFF0E9F6E),
    expense = Color(0xFFD92D4B),
    chart = listOf(
        Color(0xFF6B4DFF),
        Color(0xFF14CC9E),
        Color(0xFFFFA426),
        Color(0xFFFF4D6B),
        Color(0xFF4FA3FF),
        Color(0xFFFF8A65),
        Color(0xFF9C6BFF),
        Color(0xFF2BB3B1)
    )
)

private val DarkPalette = LedgerPalette(
    ok = Color(0xFF34D399),
    okContainer = Color(0xFF123B2E),
    onOkContainer = Color(0xFF6EE7B7),
    warn = Color(0xFFFBBF24),
    warnContainer = Color(0xFF3A2E12),
    onWarnContainer = Color(0xFFFCD34D),
    over = Color(0xFFFF7A90),
    overContainer = Color(0xFF3A1A22),
    onOverContainer = Color(0xFFFFB3BF),
    income = Color(0xFF34D399),
    expense = Color(0xFFFF7A90),
    chart = listOf(
        Color(0xFFA48BFF),
        Color(0xFF34D399),
        Color(0xFFFFC44D),
        Color(0xFFFF7A90),
        Color(0xFF6BB6FF),
        Color(0xFFFFA07A),
        Color(0xFFC4A6FF),
        Color(0xFF4FD1D9)
    )
)

private val BaseTypography = Typography()

private val LedgerTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = Manrope),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = Manrope),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = Manrope),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = Manrope),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = Manrope),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = Manrope),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = Manrope),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = Manrope),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = Manrope),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = Manrope),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = Manrope),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = Manrope),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = Manrope),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = Manrope),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = Manrope)
)

private val LocalLedgerPalette = staticCompositionLocalOf { LightPalette }

object LedgerTheme {
    val palette: LedgerPalette
        @Composable @ReadOnlyComposable get() = LocalLedgerPalette.current
}

@Composable
fun PocketLedgerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = LedgerTypography
    ) {
        CompositionLocalProvider(
            LocalLedgerPalette provides if (darkTheme) DarkPalette else LightPalette,
            content = content
        )
    }
}
