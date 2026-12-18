package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Immutable
data class SkStatusPalette(
    val present: Color,
    val presentContainer: Color,
    val absent: Color,
    val absentContainer: Color,
    val late: Color,
    val lateContainer: Color,
    val halfDay: Color,
    val halfDayContainer: Color,
    val leave: Color,
    val leaveContainer: Color,
    val pending: Color,
    val pendingContainer: Color
)

private val LightStatusPalette = SkStatusPalette(
    present = PresentGreen,
    presentContainer = PresentGreenBg,
    absent = AbsentRed,
    absentContainer = AbsentRedBg,
    late = LateOrange,
    lateContainer = LateOrangeBg,
    halfDay = HalfDayIndigo,
    halfDayContainer = HalfDayIndigoBg,
    leave = LeaveTeal,
    leaveContainer = LeaveTealBg,
    pending = PendingBlue,
    pendingContainer = PendingBlueBg
)

private val DarkStatusPalette = SkStatusPalette(
    present = Color(0xFF4ADE80),
    presentContainer = Color(0xFF14532D),
    absent = Color(0xFFFCA5A5),
    absentContainer = Color(0xFF7F1D1D),
    late = Color(0xFFFBBF24),
    lateContainer = Color(0xFF78350F),
    halfDay = Color(0xFFA5B4FC),
    halfDayContainer = Color(0xFF312E81),
    leave = Color(0xFF5EEAD4),
    leaveContainer = Color(0xFF134E4A),
    pending = Color(0xFF93C5FD),
    pendingContainer = Color(0xFF1E3A8A)
)

val LocalSkStatusColors = staticCompositionLocalOf { LightStatusPalette }

private val DarkColorScheme = darkColorScheme(
    primary = RoyalBluePrimaryDark,
    onPrimary = RoyalBlueOnPrimaryDark,
    primaryContainer = RoyalBlueContainerDark,
    onPrimaryContainer = RoyalBlueContainer,
    secondary = GoldenYellowBright,
    onSecondary = Color(0xFF2B1E00),
    secondaryContainer = Color(0xFF5E4400),
    onSecondaryContainer = GoldenContainer,
    tertiary = Color(0xFF38BDF8),
    onTertiary = Color(0xFF062C43),
    tertiaryContainer = Color(0xFF0C4A6E),
    onTertiaryContainer = CyanContainer,
    background = MidnightNavyBackground,
    onBackground = Color(0xFFEAF0FF),
    surface = DeepNavySurface,
    onSurface = Color(0xFFEAF0FF),
    surfaceVariant = NavySurfaceVariant,
    onSurfaceVariant = Color(0xFFAEAEB2),
    outline = NavyOutlineDark,
    outlineVariant = Color(0xFF2C2C2E),
    error = Color(0xFFFF6961),
    errorContainer = Color(0xFF4A1818)
)

private val LightColorScheme = lightColorScheme(
    primary = RoyalBluePrimary,
    onPrimary = Color.White,
    primaryContainer = RoyalBlueContainer,
    onPrimaryContainer = OnRoyalBlueContainer,
    secondary = GoldenYellowSecondary,
    onSecondary = Color(0xFF1F1600),
    secondaryContainer = GoldenContainer,
    onSecondaryContainer = OnGoldenContainer,
    tertiary = CyanHighlightTertiary,
    onTertiary = Color.White,
    tertiaryContainer = CyanContainer,
    onTertiaryContainer = OnCyanContainer,
    background = CrispIceBackground,
    onBackground = Color(0xFF1C1C1E),
    surface = PureWhiteSurface,
    onSurface = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFEEEEF3),
    onSurfaceVariant = Color(0xFF636366),
    outline = CoolSlateOutline,
    outlineVariant = HairlineOutline,
    error = AbsentRed,
    errorContainer = AbsentRedBg
)

val SkShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun SkNamkeenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val statusPalette = if (darkTheme) DarkStatusPalette else LightStatusPalette

    CompositionLocalProvider(LocalSkStatusColors provides statusPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = SkShapes,
            content = content
        )
    }
}
