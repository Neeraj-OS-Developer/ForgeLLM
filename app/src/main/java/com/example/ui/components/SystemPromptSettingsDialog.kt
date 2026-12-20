package com.example.ui.components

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.PromptTemplateEntity
import com.example.data.model.EngineConfig
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import kotlin.math.roundToInt

@Composable
fun SystemPromptSettingsDialog(
    engineConfig: EngineConfig,
    promptTemplates: List<PromptTemplateEntity>,
    onApply: (
        systemPrompt: String,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        maxTokens: Int
    ) -> Unit,
    onOpenTemplateLibrary: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftPrompt by remember(engineConfig) { mutableStateOf(engineConfig.systemPrompt) }
    var draftTemp by remember(engineConfig) { mutableFloatStateOf(engineConfig.temperature) }
    var draftTopP by remember(engineConfig) { mutableFloatStateOf(engineConfig.topP) }
    var draftTopK by remember(engineConfig) { mutableIntStateOf(engineConfig.topK) }
    var draftRepeatPenalty by remember(engineConfig) { mutableFloatStateOf(engineConfig.repeatPenalty) }
    var draftMaxTokens by remember(engineConfig) { mutableIntStateOf(engineConfig.maxTokens) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("system_prompt_settings_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = Color.Transparent,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.22f),
                        Color.White.copy(alpha = 0.08f)
                    )
                )
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF1E2534).copy(alpha = 0.96f),
                                SlateSurface.copy(alpha = 0.98f)
                            )
                        )
                    )
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MintContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MintPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "System Prompt & Sampling",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Persona, behavior & generation parameters",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_prompt_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close prompt settings",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(color = HairlineBorder, thickness = 1.dp)

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Quick Persona Chips
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PERSONA PRESET",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextMuted,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onOpenTemplateLibrary()
                                },
                                modifier = Modifier.testTag("dialog_open_template_library_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Bookmarks,
                                    contentDescription = null,
                                    tint = MintPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Library",
                                    color = MintPrimary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            promptTemplates.forEach { template ->
                                val selected = draftPrompt.trim() == template.prompt.trim()
                                PersonaChip(
                                    label = template.badge.ifBlank { template.title },
                                    selected = selected,
                                    onClick = { draftPrompt = template.prompt }
                                )
                            }
                        }
                    }

                    // System Prompt Editor
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "SYSTEM PROMPT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = TextMuted,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        OutlinedTextField(
                            value = draftPrompt,
                            onValueChange = { draftPrompt = it },
                            placeholder = {
                                Text(
                                    text = "Define the assistant's role, tone, formatting rules...",
                                    style = MaterialTheme.typography.bodySmall.copy(color = TextMuted)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dialog_system_prompt_input"),
                            minLines = 3,
                            maxLines = 6,
                            shape = RoundedCornerShape(14.dp),
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = VoidBlack.copy(alpha = 0.65f),
                                unfocusedContainerColor = VoidBlack.copy(alpha = 0.45f),
                                focusedBorderColor = MintPrimary.copy(alpha = 0.7f),
                                unfocusedBorderColor = HairlineBorder,
                                cursorColor = MintPrimary,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            )
                        )
                    }

                    HorizontalDivider(color = HairlineBorder.copy(alpha = 0.7f), thickness = 1.dp)

                    // Generation Parameters
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "GENERATION PARAMETERS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextMuted,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            TextButton(
                                onClick = {
                                    draftTemp = 0.7f
                                    draftTopP = 0.9f
                                    draftTopK = 40
                                    draftRepeatPenalty = 1.1f
                                    draftMaxTokens = 1024
                                },
                                modifier = Modifier.testTag("dialog_reset_sampling_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Defaults",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }

                        ParameterSliderRow(
                            label = "Temperature",
                            valueText = "%.2f".format(draftTemp),
                            hint = "Lower = focused & deterministic · Higher = creative",
                            value = draftTemp,
                            valueRange = 0f..2f,
                            steps = 39,
                            accent = MintPrimary,
                            onValueChange = { draftTemp = (it * 20f).roundToInt() / 20f },
                            testTag = "dialog_slider_temperature"
                        )

                        ParameterSliderRow(
                            label = "Top-P (Nucleus)",
                            valueText = "%.2f".format(draftTopP),
                            hint = "Cumulative probability cutoff for token sampling",
                            value = draftTopP,
                            valueRange = 0.05f..1f,
                            steps = 18,
                            accent = IndigoSecondary,
                            onValueChange = { draftTopP = (it * 20f).roundToInt() / 20f },
                            testTag = "dialog_slider_top_p"
                        )

                        ParameterSliderRow(
                            label = "Top-K",
                            valueText = "$draftTopK",
                            hint = "Max candidate tokens considered per step",
                            value = draftTopK.toFloat(),
                            valueRange = 1f..100f,
                            steps = 98,
                            accent = IndigoSecondary,
                            onValueChange = { draftTopK = it.roundToInt().coerceIn(1, 100) },
                            testTag = "dialog_slider_top_k"
                        )

                        ParameterSliderRow(
                            label = "Repeat Penalty",
                            valueText = "%.2f".format(draftRepeatPenalty),
                            hint = "Discourages repetitive phrases (> 1.0)",
                            value = draftRepeatPenalty,
                            valueRange = 1.0f..1.5f,
                            steps = 9,
                            accent = MintPrimary,
                            onValueChange = { draftRepeatPenalty = (it * 20f).roundToInt() / 20f },
                            testTag = "dialog_slider_repeat_penalty"
                        )

                        ParameterSliderRow(
                            label = "Max Output Tokens",
                            valueText = "$draftMaxTokens",
                            hint = "Upper limit for each generated reply",
                            value = draftMaxTokens.toFloat(),
                            valueRange = 128f..4096f,
                            steps = 30,
                            accent = MintPrimary,
                            onValueChange = {
                                draftMaxTokens = ((it / 128f).roundToInt() * 128).coerceIn(128, 4096)
                            },
                            testTag = "dialog_slider_max_tokens"
                        )
                    }
                }

                HorizontalDivider(color = HairlineBorder, thickness = 1.dp)

                // Footer Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("cancel_prompt_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, HairlineBorder)
                    ) {
                        Text("Cancel", color = TextPrimary)
                    }
                    Button(
                        onClick = {
                            onApply(
                                draftPrompt.trim(),
                                draftTemp,
                                draftTopP,
                                draftTopK,
                                draftRepeatPenalty,
                                draftMaxTokens
                            )
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("apply_prompt_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MintPrimary,
                            contentColor = VoidBlack
                        )
                    ) {
                        Text("Apply", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonaChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50.dp)
    val bgColor = if (selected) MintContainer else SlateSurfaceHigh.copy(alpha = 0.65f)
    val borderColor = if (selected) MintPrimary.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.12f)
    val textColor = if (selected) MintPrimary else TextSecondary

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = MintPrimary),
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = textColor,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun ParameterSliderRow(
    label: String,
    valueText: String,
    hint: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    accent: Color,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = accent,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = SlateSurfaceHigh
            )
        )
        Text(
            text = hint,
            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
