package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.data.model.BubbleAccentPreset
import com.example.data.model.EngineConfig
import java.util.Locale

private val ForgeDarkColorScheme = darkColorScheme(
    primary = MintPrimary,
    onPrimary = MintPrimaryDark,
    primaryContainer = MintContainer,
    onPrimaryContainer = MintOnContainer,
    secondary = IndigoSecondary,
    onSecondary = VoidBlack,
    secondaryContainer = IndigoContainer,
    onSecondaryContainer = IndigoOnContainer,
    tertiary = AmberWarning,
    onTertiary = VoidBlack,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarning,
    error = CoralCritical,
    onError = VoidBlack,
    errorContainer = CoralContainer,
    onErrorContainer = CoralCritical,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceHigh,
    surfaceContainerHigh = SlateSurfaceHighest,
    surfaceContainerHighest = SlateSurfaceHighest,
    outline = HairlineBorder,
    outlineVariant = SubtleDivider
)

val ForgeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Immutable
data class ChatAppearance(
    val accent: Color = IndigoSecondary,
    val container: Color = IndigoContainer,
    val border: Color = IndigoSecondary.copy(alpha = 0.40f),
    val onContainer: Color = IndigoOnContainer,
    val fontScale: Float = 1.0f
)

val LocalChatAppearance = staticCompositionLocalOf { ChatAppearance() }

fun parseHexColorOrNull(raw: String): Color? {
    val clean = raw.trim().removePrefix("#")
    if (clean.length != 6) return null
    val rgb = clean.toLongOrNull(16) ?: return null
    return Color((0xFF000000L or rgb).toInt())
}

fun formatColorHex(color: Color): String {
    val rgb = color.toArgb() and 0xFFFFFF
    return String.format(Locale.US, "#%06X", rgb)
}

fun resolveChatAppearance(
    preset: BubbleAccentPreset,
    customHex: String,
    fontScale: Float
): ChatAppearance {
    val safeScale = fontScale.coerceIn(0.80f, 1.40f)
    return when (preset) {
        BubbleAccentPreset.INDIGO -> ChatAppearance(
            accent = IndigoSecondary,
            container = IndigoContainer,
            border = IndigoSecondary.copy(alpha = 0.38f),
            onContainer = IndigoOnContainer,
            fontScale = safeScale
        )
        BubbleAccentPreset.MINT -> deriveChatAppearance(MintPrimary, safeScale)
        BubbleAccentPreset.CYAN -> deriveChatAppearance(Color(0xFF38BDF8), safeScale)
        BubbleAccentPreset.VIOLET -> deriveChatAppearance(Color(0xFFA78BFA), safeScale)
        BubbleAccentPreset.AMBER -> deriveChatAppearance(Color(0xFFFBBF24), safeScale)
        BubbleAccentPreset.ROSE -> deriveChatAppearance(Color(0xFFFB7185), safeScale)
        BubbleAccentPreset.CUSTOM -> {
            val base = parseHexColorOrNull(customHex) ?: IndigoSecondary
            deriveChatAppearance(base, safeScale)
        }
    }
}

fun resolveChatAppearance(config: EngineConfig): ChatAppearance =
    resolveChatAppearance(
        preset = config.bubbleAccentPreset,
        customHex = config.customBubbleAccentHex,
        fontScale = config.fontScale
    )

fun deriveChatAppearance(accent: Color, fontScale: Float): ChatAppearance {
    // Mix accent into obsidian surface for balanced dark-mode contrast without blinding saturation
    val container = lerp(SlateSurface, accent, 0.22f)
    val border = accent.copy(alpha = 0.42f)
    val onContainer = lerp(TextPrimary, accent, 0.26f)
    return ChatAppearance(
        accent = accent,
        container = container,
        border = border,
        onContainer = onContainer,
        fontScale = fontScale.coerceIn(0.80f, 1.40f)
    )
}

@Composable
fun ForgeLlmTheme(
    chatAppearance: ChatAppearance = ChatAppearance(),
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalChatAppearance provides chatAppearance) {
        MaterialTheme(
            colorScheme = ForgeDarkColorScheme,
            typography = Typography,
            shapes = ForgeShapes,
            content = content
        )
    }
}
