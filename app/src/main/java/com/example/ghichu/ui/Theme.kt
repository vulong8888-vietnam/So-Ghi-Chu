package com.example.ghichu.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.ghichu.R
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext

/** Bo góc lớn, mềm mại. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp), extraLarge = RoundedCornerShape(32.dp)
)

/** Chữ gọn: tiêu đề đậm, khít hơn một chút. */
private val base = Typography()
val AppTypography = Typography(
    headlineLarge = base.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
    headlineMedium = base.headlineMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = base.headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(lineHeight = 26.sp),
    labelLarge = base.labelLarge.copy(fontWeight = FontWeight.Medium)
)

/** Đang dùng giao diện tối không (theo lựa chọn của người dùng hoặc theo hệ thống). */
val LocalDark = staticCompositionLocalOf { false }

/** Một bộ màu giao diện: màu chính + màu nền (sáng / tối). */
class ThemeOption(
    val nameRes: Int,
    val primary: Long, val container: Long, val bgLight: Long,
    val darkPrimary: Long, val darkContainer: Long, val bgDark: Long
)

const val THEME_DYNAMIC = 0
const val MODE_SYSTEM = 0
const val MODE_LIGHT = 1
const val MODE_DARK = 2

/** Chỉ số 0 = màu theo hình nền (Android 12+); 1.. = các bộ màu cố định. */
val THEMES = listOf(
    ThemeOption(R.string.theme_dynamic, 0xFF6750A4, 0xFFEADDFF, 0xFFFFFBFE, 0xFFD0BCFF, 0xFF4F378B, 0xFF141218),
    ThemeOption(R.string.theme_purple, 0xFF6750A4, 0xFFEADDFF, 0xFFFFFBFE, 0xFFD0BCFF, 0xFF4F378B, 0xFF141218),
    ThemeOption(R.string.theme_blue, 0xFF1A73E8, 0xFFD3E3FD, 0xFFF8FAFF, 0xFFA8C7FA, 0xFF0842A0, 0xFF111418),
    ThemeOption(R.string.theme_green, 0xFF2E7D32, 0xFFC8E6C9, 0xFFF7FBF5, 0xFF81C784, 0xFF1B5E20, 0xFF121411),
    ThemeOption(R.string.theme_orange, 0xFFE65100, 0xFFFFDCC2, 0xFFFFFBF7, 0xFFFFB77C, 0xFF7A3000, 0xFF17130F),
    ThemeOption(R.string.theme_pink, 0xFFC2185B, 0xFFFFD9E3, 0xFFFFF8F9, 0xFFFFB1C8, 0xFF8C0F4A, 0xFF181214),
    ThemeOption(R.string.theme_gray, 0xFF455A64, 0xFFCFD8DC, 0xFFFAFAFA, 0xFFB0BEC5, 0xFF37474F, 0xFF121212)
)

@Composable
fun resolveDark(mode: Int): Boolean = when (mode) {
    MODE_LIGHT -> false
    MODE_DARK -> true
    else -> isSystemInDarkTheme()
}

private fun scheme(o: ThemeOption, dark: Boolean): ColorScheme {
    val white = Color.White
    return if (dark) {
        val bg = Color(o.bgDark)
        val p = Color(o.darkPrimary)
        darkColorScheme(
            primary = p, onPrimary = Color(0xFF1C1B1F), primaryContainer = Color(o.darkContainer), onPrimaryContainer = Color(0xFFF2EFF7),
            secondary = p, secondaryContainer = Color(o.darkContainer), onSecondaryContainer = Color(0xFFF2EFF7),
            tertiaryContainer = Color(o.darkContainer),
            background = bg, surface = bg,
            surfaceContainerLowest = lerp(bg, Color.Black, 0.3f),
            surfaceContainerLow = lerp(bg, white, 0.06f), surfaceContainer = lerp(bg, white, 0.09f),
            surfaceContainerHigh = lerp(bg, white, 0.12f), surfaceContainerHighest = lerp(bg, white, 0.16f),
            surfaceVariant = lerp(bg, white, 0.14f)
        )
    } else {
        val bg = Color(o.bgLight)
        val p = Color(o.primary)
        lightColorScheme(
            primary = p, onPrimary = white, primaryContainer = Color(o.container), onPrimaryContainer = Color(0xFF1C1B1F),
            secondary = p, secondaryContainer = Color(o.container), onSecondaryContainer = Color(0xFF1C1B1F),
            tertiaryContainer = Color(o.container),
            background = bg, surface = bg,
            surfaceContainerLowest = white,
            surfaceContainerLow = lerp(bg, p, 0.06f), surfaceContainer = lerp(bg, p, 0.09f),
            surfaceContainerHigh = lerp(bg, p, 0.12f), surfaceContainerHighest = lerp(bg, p, 0.15f),
            surfaceVariant = lerp(bg, p, 0.14f)
        )
    }
}

@Composable
fun NotesTheme(themeIndex: Int = THEME_DYNAMIC, mode: Int = MODE_SYSTEM, content: @Composable () -> Unit) {
    val dark = resolveDark(mode)
    val ctx = LocalContext.current
    val colors = if (themeIndex == THEME_DYNAMIC && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else scheme(THEMES[if (themeIndex in 1 until THEMES.size) themeIndex else 1], dark)
    CompositionLocalProvider(LocalDark provides dark) {
        MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
    }
}

/** Hộp thoại chọn giao diện: sáng / tối / theo hệ thống và bộ màu. */
@Composable
fun AppearanceDialog(
    themeIndex: Int, mode: Int, onTheme: (Int) -> Unit, onMode: (Int) -> Unit, onDismiss: () -> Unit
) {
    val modes = listOf(MODE_SYSTEM to R.string.mode_system, MODE_LIGHT to R.string.mode_light, MODE_DARK to R.string.mode_dark)
    val dark = LocalDark.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.appearance)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEach { (m, res) ->
                        FilterChip(selected = mode == m, onClick = { onMode(m) }, label = { Text(stringResource(res)) })
                    }
                }
                Text(stringResource(R.string.theme_color), style = MaterialTheme.typography.titleSmall)
                THEMES.forEachIndexed { i, o ->
                    if (i == THEME_DYNAMIC && Build.VERSION.SDK_INT < 31) return@forEachIndexed
                    Row(
                        Modifier.fillMaxWidth().clickable { onTheme(i) }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(28.dp).clip(CircleShape).background(Color(if (dark) o.darkPrimary else o.primary)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (i == themeIndex) Icon(Icons.Default.Check, null, Modifier.size(18.dp),
                                tint = if (dark) Color.Black else Color.White)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(o.nameRes))
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.ok)) } }
    )
}
