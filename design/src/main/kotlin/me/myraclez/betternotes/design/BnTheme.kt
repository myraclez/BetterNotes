package me.myraclez.betternotes.design

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val LocalBnColors = staticCompositionLocalOf { BnColors.Default }

/** True when the window is narrower than 600 dp (phones, narrow split screen). See docs/decisions/0004. */
val LocalCompact = staticCompositionLocalOf { false }

/** Width below which layouts collapse to their phone form. */
val CompactWidth = 600.dp

@Composable
fun isCompact(): Boolean = LocalCompact.current

/** Sizes from docs/design/README.md. */
object BnSizes {
    val tabBarHeight = 40.dp
    val toolbarHeight = 46.dp
    val toolButtonWidth = 38.dp
    val toolButtonHeight = 34.dp
    val toolButtonRadius = 9.dp
    val iconSize = 20.dp
    val subButtonWidth = 32.dp
    val subButtonHeight = 30.dp
    val subButtonRadius = 8.dp
    val settingsRowHeight = 46.dp
    val settingsPanePadding = PaddingValues(horizontal = 48.dp, vertical = 40.dp)
    val settingsCompactPanePadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    val settingsPaneMaxWidth = 720.dp
    val settingsGroupSpacing = 28.dp
    val settingsHeaderSpacing = 20.dp
    val groupRadius = 12.dp
    val dialogRadius = 14.dp
    val menuHeight = 36.dp
    val menuRadius = 10.dp
    val menuItemHeight = 28.dp
    val coverWidth = 124.dp
    val coverHeight = 156.dp
    val sidebarWidth = 220.dp
    val libraryHeaderHeight = 56.dp
    val searchRowHeight = 48.dp
    val searchPadding = 14.dp
    val searchSpacing = 10.dp
    val searchGroupSpacing = 16.dp
    val searchDividerHeight = 1.dp
    val notebookSearchWidth = 300.dp
    val notebookSearchPhoneHeight = 240.dp
}

/**
 * Type scale from the design. Inter is the design font; until it is bundled (see docs/STATUS.md)
 * the system sans-serif is used, which has the same metrics class.
 */
object BnType {
    val family: FontFamily = FontFamily.SansSerif

    private fun style(size: TextUnit, weight: FontWeight = FontWeight.Normal, spacing: TextUnit = 0.sp) =
        TextStyle(fontFamily = family, fontSize = size, fontWeight = weight, letterSpacing = spacing)

    val libraryTitle = style(34.sp, FontWeight.Bold, (-0.8).sp)
    val settingsTitle = style(30.sp, FontWeight.Bold, (-0.6).sp)
    val sidebarTitle = style(28.sp, FontWeight.Bold, (-0.6).sp)
    val groupTitle = style(17.sp, FontWeight.SemiBold)
    val row = style(15.sp)
    val body = style(14.sp)
    val label = style(13.sp)
    val small = style(12.sp)
    val caption = style(11.sp)
    val button = style(14.sp, FontWeight.SemiBold)
}

@Composable
fun BnTheme(primary: Color = BnColors.Default.primary, accent: Color = BnColors.Default.accent, content: @Composable () -> Unit) {
    val colors = remember(primary, accent) { BnColors(primary, accent) }
    val scheme = remember(colors) {
        darkColorScheme(
            primary = colors.primary,
            onPrimary = Color.White,
            secondary = colors.link,
            background = colors.bgLibrary,
            onBackground = colors.text,
            surface = colors.bgMenu,
            onSurface = colors.text,
            surfaceVariant = colors.bgGroup,
            onSurfaceVariant = colors.textMuted,
            outline = colors.divider,
            error = colors.danger,
        )
    }
    val selection = remember(colors) { TextSelectionColors(handleColor = colors.link, backgroundColor = colors.link.copy(alpha = 0.35f)) }
    MaterialTheme(colorScheme = scheme) {
        BoxWithConstraints {
            val compact = maxWidth < CompactWidth
            CompositionLocalProvider(
                LocalBnColors provides colors,
                LocalTextSelectionColors provides selection,
                LocalCompact provides compact,
                content = content,
            )
        }
    }
}

object Bn {
    val colors: BnColors
        @Composable get() = LocalBnColors.current
}
