package io.github.h7night.screentime.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.h7night.screentime.R

private val Light = lightColorScheme(
    surfaceContainerLow = Color(0xFFF3F4F6),
    secondary = Color(0xFF6B7280), tertiary = Color(0xFF6B7280),
    primary = Color(0xFF5E6AD2), onPrimary = Color.White, primaryContainer = Color(0xFFE8EAFB), onPrimaryContainer = Color(0xFF2F3764),
    background = Color.White, surface = Color.White, onBackground = Color(0xFF0E0E10), onSurface = Color(0xFF0E0E10),
    onSurfaceVariant = Color(0xFF6B7280), outline = Color(0xFFB8BDC4), outlineVariant = Color(0xFFD0D5DD), error = Color(0xFFEF4444),
)
private val Dark = darkColorScheme(
    surfaceContainerLow = Color(0xFF101319),
    secondary = Color(0xFF8A8F98), tertiary = Color(0xFF8A8F98),
    primary = Color(0xFF7C83FD), onPrimary = Color(0xFF080A0E), primaryContainer = Color(0xFF1A1D3A), onPrimaryContainer = Color(0xFFC2C8FD),
    background = Color(0xFF080A0E), surface = Color(0xFF080A0E), onBackground = Color(0xFFF7F8F8), onSurface = Color(0xFFF7F8F8),
    onSurfaceVariant = Color(0xFF8A8F98), outline = Color(0xFF333845), outlineVariant = Color(0xFF2A2E38), error = Color(0xFFF87171),
)
private val Heading = FontFamily(Font(R.font.darker_grotesque))
private val Body = FontFamily.SansSerif
private val Type = Typography(
    headlineLarge = TextStyle(fontFamily = Heading, fontWeight = FontWeight.SemiBold, fontSize = 38.sp, lineHeight = 40.sp),
    headlineSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontSize = 14.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontSize = 13.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Body, fontSize = 11.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = Body, fontSize = 12.sp, lineHeight = 18.sp),
    labelSmall = TextStyle(fontFamily = Body, fontSize = 11.sp, lineHeight = 14.sp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable fun AppTheme(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type,
        shapes = Shapes(RoundedCornerShape(6.dp), RoundedCornerShape(8.dp), RoundedCornerShape(10.dp), RoundedCornerShape(12.dp), RoundedCornerShape(14.dp)),
        content = content)
}
