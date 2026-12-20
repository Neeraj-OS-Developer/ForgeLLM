package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BubbleAccentPreset
import com.example.data.model.EngineConfig
import com.example.ui.theme.CodeBackground
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalChatAppearance
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.formatColorHex
import com.example.ui.theme.parseHexColorOrNull
import java.util.Locale
import kotlin.math.roundToInt

private val FONT_SCALE_PRESETS = listOf(
    "Compact" to 0.85f,
    "Default" to 1.00f,
    "Large" to 1.15f,
    "XL" to 1.30f
)

private val HUE_SPECTRUM_COLORS = listOf(
    Color(0xFFFF4D4D),
    Color(0xFFFFB84D),
    Color(0xFFE5E539),
    Color(0xFF39E5B6),
    Color(0xFF38BDF8),
    Color(0xFF6C8CFF),
    Color(0xFFA78BFA),
    Color(0xFFFB7185),
    Color(0xFFFF4D4D)
)

@Composable
fun AppearanceSettingsCard(
    config: EngineConfig,
    onBubbleAccentPresetChange: (BubbleAccentPreset) -> Unit,
    onCustomBubbleAccentHexChange: (String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onResetAppearance: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = LocalChatAppearance.current
    val isModified = config.bubbleAccentPreset != BubbleAccentPreset.INDIGO ||
        kotlin.math.abs(config.fontScale - 1.0f) > 0.005f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Palette,
                        contentDescription = null,
                        tint = appearance.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Appearance & Readability",
                        style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                    )
                }

                if (isModified) {
                    TextButton(
                        onClick = onResetAppearance,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reset_appearance_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.RestartAlt,
                            contentDescription = "Reset appearance",
                            tint = appearance.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Reset",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = appearance.accent,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            // Live Chat Bubble Preview
            LiveAppearancePreview(
                accentLabel = if (config.bubbleAccentPreset == BubbleAccentPreset.CUSTOM) {
                    config.customBubbleAccentHex
                } else {
                    config.bubbleAccentPreset.label
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Bubble Accent Swatches
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chat Bubble Accent",
                    style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SlateSurfaceHigh
                ) {
                    Text(
                        text = if (config.bubbleAccentPreset == BubbleAccentPreset.CUSTOM) {
                            config.customBubbleAccentHex
                        } else {
                            config.bubbleAccentPreset.label
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = appearance.accent,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BubbleAccentPreset.entries.forEach { preset ->
                    val selected = config.bubbleAccentPreset == preset
                    val swatchColor = if (preset == BubbleAccentPreset.CUSTOM) {
                        parseHexColorOrNull(config.customBubbleAccentHex) ?: appearance.accent
                    } else {
                        parseHexColorOrNull(preset.accentHex) ?: appearance.accent
                    }
                    AccentSwatchButton(
                        preset = preset,
                        color = swatchColor,
                        selected = selected,
                        onClick = { onBubbleAccentPresetChange(preset) }
                    )
                }
            }

            AnimatedVisibility(
                visible = config.bubbleAccentPreset == BubbleAccentPreset.CUSTOM,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                CustomAccentColorEditor(
                    currentHex = config.customBubbleAccentHex,
                    onHexChange = onCustomBubbleAccentHexChange,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }

            HorizontalDivider(
                color = HairlineBorder,
                modifier = Modifier.padding(vertical = 14.dp)
            )

            // Font Scaling Section
            val scalePct = (config.fontScale * 100f).roundToInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TextFields,
                        contentDescription = null,
                        tint = appearance.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Chat Font Scale",
                        style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = SlateSurfaceHigh
                ) {
                    Text(
                        text = String.format(Locale.US, "%d%% · %.2f×", scalePct, config.fontScale),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = appearance.accent,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FONT_SCALE_PRESETS.forEach { (label, presetScale) ->
                    val selected = kotlin.math.abs(config.fontScale - presetScale) < 0.025f
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = appearance.accent),
                                onClick = { onFontScaleChange(presetScale) }
                            )
                            .testTag("font_scale_preset_${label.lowercase()}"),
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) appearance.container else SlateSurfaceHigh,
                        border = BorderStroke(
                            1.dp,
                            if (selected) appearance.accent else HairlineBorder
                        )
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 11.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) appearance.onContainer else TextSecondary,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Slider(
                value = config.fontScale.coerceIn(0.80f, 1.40f),
                onValueChange = { raw ->
                    val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.80f, 1.40f)
                    onFontScaleChange(snapped)
                },
                valueRange = 0.80f..1.40f,
                steps = 11,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("slider_font_scale"),
                colors = SliderDefaults.colors(
                    thumbColor = appearance.accent,
                    activeTrackColor = appearance.accent,
                    inactiveTrackColor = SlateSurfaceHigh,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )
            Text(
                text = "Scales chat bubbles, reasoning blocks, composer input, and code blocks.",
                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
            )
        }
    }
}

@Composable
private fun LiveAppearancePreview(accentLabel: String) {
    val appearance = LocalChatAppearance.current
    val scale = appearance.fontScale

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = VoidBlack.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = 16.dp,
                        bottomEnd = 5.dp
                    ),
                    color = appearance.container.copy(alpha = 0.90f),
                    border = BorderStroke(1.dp, appearance.border),
                    modifier = Modifier.widthIn(max = 260.dp)
                ) {
                    Text(
                        text = "Explain KV cache in one sentence.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = appearance.onContainer,
                            fontSize = (14f * scale).sp,
                            lineHeight = (20f * scale).sp
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateSurfaceHigh.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "• Stores past attention keys & values so tokens reuse prior context.",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = TextPrimary,
                            fontSize = (14f * scale).sp,
                            lineHeight = (20f * scale).sp
                        )
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CodeBackground
                    ) {
                        Text(
                            text = "kv_cache = \"Q8_0\" // $accentLabel accent",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = (12f * scale).sp,
                            lineHeight = (16f * scale).sp,
                            color = appearance.accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccentSwatchButton(
    preset: BubbleAccentPreset,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = color),
                onClick = onClick
            )
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("accent_swatch_${preset.storageKey}")
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier.border(2.dp, TextPrimary, CircleShape)
                    } else {
                        Modifier.border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    }
                )
                .padding(3.dp)
                .clip(CircleShape)
                .background(
                    if (preset == BubbleAccentPreset.CUSTOM) {
                        Brush.sweepGradient(HUE_SPECTRUM_COLORS)
                    } else {
                        Brush.linearGradient(listOf(color, color))
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "${preset.label} selected",
                    tint = VoidBlack,
                    modifier = Modifier.size(16.dp)
                )
            } else if (preset == BubbleAccentPreset.CUSTOM) {
                Icon(
                    imageVector = Icons.Rounded.Colorize,
                    contentDescription = "Custom color",
                    tint = VoidBlack.copy(alpha = 0.85f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = preset.label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = if (selected) TextPrimary else TextMuted,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun CustomAccentColorEditor(
    currentHex: String,
    onHexChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val parsedColor = remember(currentHex) { parseHexColorOrNull(currentHex) ?: Color(0xFF38BDF8) }
    val initialHsv = remember(currentHex) {
        FloatArray(3).also { AndroidColor.colorToHSV(parsedColor.toArgb(), it) }
    }

    var hue by remember { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0.35f, 1.0f)) }
    var hexInput by remember { mutableStateOf(currentHex.uppercase(Locale.US)) }
    var hexError by remember { mutableStateOf(false) }

    LaunchedEffect(currentHex) {
        if (!hexInput.equals(currentHex, ignoreCase = true)) {
            hexInput = currentHex.uppercase(Locale.US)
            hexError = false
            val hsv = FloatArray(3)
            AndroidColor.colorToHSV(parsedColor.toArgb(), hsv)
            hue = hsv[0]
            saturation = hsv[1].coerceIn(0.35f, 1.0f)
        }
    }

    fun emitHsv(newHue: Float, newSat: Float) {
        val colorInt = AndroidColor.HSVToColor(floatArrayOf(newHue, newSat, 0.96f))
        val hex = formatColorHex(Color(colorInt))
        hexInput = hex
        hexError = false
        onHexChange(hex)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SlateSurfaceHigh.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, parsedColor.copy(alpha = 0.35f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Hue",
                style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary)
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(HUE_SPECTRUM_COLORS))
            )
            Slider(
                value = hue,
                onValueChange = {
                    hue = it
                    emitHsv(it, saturation)
                },
                valueRange = 0f..360f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_accent_hue_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = parsedColor,
                    activeTrackColor = parsedColor.copy(alpha = 0.55f),
                    inactiveTrackColor = SlateSurface
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Vibrance",
                    style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary)
                )
                Text(
                    text = "${(saturation * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall.copy(color = parsedColor)
                )
            }
            Slider(
                value = saturation,
                onValueChange = {
                    saturation = it
                    emitHsv(hue, it)
                },
                valueRange = 0.35f..1.0f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_accent_saturation_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = parsedColor,
                    activeTrackColor = parsedColor,
                    inactiveTrackColor = SlateSurface
                )
            )

            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val filtered = raw.uppercase(Locale.US)
                        .filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }
                        .take(7)
                    hexInput = filtered
                    val valid = filtered.matches(Regex("^#[0-9A-F]{6}$"))
                    hexError = filtered.isNotEmpty() && !valid
                    if (valid) {
                        val c = parseHexColorOrNull(filtered)
                        if (c != null) {
                            val hsv = FloatArray(3)
                            AndroidColor.colorToHSV(c.toArgb(), hsv)
                            hue = hsv[0]
                            saturation = hsv[1].coerceIn(0.35f, 1.0f)
                            onHexChange(filtered)
                        }
                    }
                },
                label = { Text("Hex Color (#RRGGBB)") },
                isError = hexError,
                singleLine = true,
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(parsedColor)
                            .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                    )
                },
                supportingText = if (hexError) {
                    { Text("Enter a valid 6-digit hex code, e.g. #38BDF8") }
                } else {
                    null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_accent_hex_input"),
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = parsedColor,
                    unfocusedBorderColor = HairlineBorder,
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedLabelColor = parsedColor,
                    unfocusedLabelColor = TextMuted
                )
            )
        }
    }
}
