package com.michaelhrq.geradorextrato.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Azul da marca do modelo `Orcamento_Michael.pdf` (usado em detalhes decorativos). */
val BrandBlue = Color(0xFF29ABE2)

/**
 * Tom escurecido do azul da marca para botões e textos: branco sobre `#29ABE2` tem contraste ~2,7:1
 * (abaixo do mínimo WCAG AA de 4,5:1); sobre `#0A78A8` o contraste é ~5:1.
 */
private val PrimaryAccessible = Color(0xFF0A78A8)

private val LightColors = lightColorScheme(
    primary = PrimaryAccessible,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBFA),
    onPrimaryContainer = Color(0xFF00334A),
    secondary = Color(0xFF3F6275),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5E8F2),
    onSecondaryContainer = Color(0xFF0B2530),
    tertiary = BrandBlue,
    onTertiary = Color(0xFF00212F),
    background = Color(0xFFF7FBFD),
    onBackground = Color(0xFF14191C),
    surface = Color(0xFFF7FBFD),
    onSurface = Color(0xFF14191C),
    surfaceVariant = Color(0xFFDDE4E9),
    onSurfaceVariant = Color(0xFF40484D),
    error = Color(0xFFB3261E),
    onError = Color.White
)

@Composable
fun GeradorExtratoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, content = content)
}
