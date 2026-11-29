package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class SmartKhataFinanceColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val due: Color,
    val dueContainer: Color,
    val info: Color,
    val infoContainer: Color,
    val gold: Color,
    val goldContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val cardBorder: Color
)

private val LightFinanceColors = SmartKhataFinanceColors(
    income = IncomeGreenLight,
    incomeContainer = IncomeGreenBgLight,
    expense = ExpenseRedLight,
    expenseContainer = ExpenseRedBgLight,
    due = DueAmberLight,
    dueContainer = DueAmberBgLight,
    info = InfoBlueLight,
    infoContainer = InfoBlueBgLight,
    gold = WarmGold,
    goldContainer = WarmGoldSoft,
    heroStart = DeepEmerald,
    heroEnd = EmeraldTeal,
    cardBorder = BorderLight
)

private val DarkFinanceColors = SmartKhataFinanceColors(
    income = IncomeGreenDark,
    incomeContainer = IncomeGreenBgDark,
    expense = ExpenseRedDark,
    expenseContainer = ExpenseRedBgDark,
    due = DueAmberDark,
    dueContainer = DueAmberBgDark,
    info = InfoBlueDark,
    infoContainer = InfoBlueBgDark,
    gold = WarmGold,
    goldContainer = WarmGoldContainerDark,
    heroStart = DeepEmeraldDark,
    heroEnd = Color(0xFF0A4D46),
    cardBorder = DarkBorder
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }

private val SmartKhataLightColorScheme = lightColorScheme(
    primary = DeepEmerald,
    onPrimary = PureWhite,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = DeepEmerald,
    secondary = EmeraldTeal,
    onSecondary = PureWhite,
    secondaryContainer = EmeraldSoft,
    onSecondaryContainer = DeepEmeraldDark,
    tertiary = WarmGoldDark,
    onTertiary = PureWhite,
    tertiaryContainer = WarmGoldSoft,
    onTertiaryContainer = Color(0xFF4A360A),
    background = WarmIvory,
    onBackground = CharcoalText,
    surface = PureWhite,
    onSurface = CharcoalText,
    surfaceVariant = WarmIvoryVariant,
    onSurfaceVariant = SlateMuted,
    outline = BorderLight,
    outlineVariant = Color(0xFFEDE7DC),
    error = ExpenseRedLight,
    onError = PureWhite,
    errorContainer = ExpenseRedBgLight,
    onErrorContainer = Color(0xFF7F1D1D)
)

private val SmartKhataDarkColorScheme = darkColorScheme(
    primary = LightEmeraldAccent,
    onPrimary = DeepEmeraldDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldSoft,
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF032D27),
    secondaryContainer = Color(0xFF103F3B),
    onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = WarmGold,
    onTertiary = Color(0xFF2D2105),
    tertiaryContainer = WarmGoldContainerDark,
    onTertiaryContainer = WarmGoldSoft,
    background = DarkForestBackground,
    onBackground = DarkIvoryText,
    surface = DarkForestSurface,
    onSurface = DarkIvoryText,
    surfaceVariant = DarkForestSurfaceElevated,
    onSurfaceVariant = DarkMutedText,
    outline = DarkBorder,
    outlineVariant = Color(0xFF18382F),
    error = ExpenseRedDark,
    onError = Color(0xFF450A0A),
    errorContainer = ExpenseRedBgDark,
    onErrorContainer = Color(0xFFFECACA)
)

val SmartKhataShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

enum class AppThemeMode {
    LIGHT, DARK, SYSTEM
}

@Composable
fun SmartKhataTheme(
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (isDark) SmartKhataDarkColorScheme else SmartKhataLightColorScheme
    val financeColors = if (isDark) DarkFinanceColors else LightFinanceColors

    CompositionLocalProvider(LocalFinanceColors provides financeColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SmartKhataTypography,
            shapes = SmartKhataShapes,
            content = content
        )
    }
}
