package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.BubbleAccentPreset
import com.example.data.model.EngineConfig
import com.example.data.model.HardwareProfile
import com.example.data.model.KvCacheType
import com.example.data.model.RamTelemetry
import com.example.ui.EngineStatus
import com.example.ui.components.AppearanceSettingsCard
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.util.FormatUtils
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    config: EngineConfig,
    hardwareProfile: HardwareProfile,
    ramTelemetry: RamTelemetry,
    engineStatus: EngineStatus,
    onContextSizeChange: (Int) -> Unit,
    onBatchSizeChange: (Int) -> Unit,
    onCpuThreadsChange: (Int) -> Unit,
    onGpuLayersChange: (Int) -> Unit,
    onKvCacheTypeChange: (KvCacheType) -> Unit,
    onAutoCompressChange: (Boolean) -> Unit,
    onFlashAttentionChange: (Boolean) -> Unit,
    onTemperatureChange: (Float) -> Unit,
    onTopPChange: (Float) -> Unit,
    onTopKChange: (Int) -> Unit,
    onCriticalRamMarginChange: (Int) -> Unit,
    onBubbleAccentPresetChange: (BubbleAccentPreset) -> Unit,
    onCustomBubbleAccentHexChange: (String) -> Unit,
    onFontScaleChange: (Float) -> Unit,
    onResetAppearance: () -> Unit,
    onResetRecommended: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 780.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Engine & Tuning",
                        style = MaterialTheme.typography.headlineSmall.copy(color = TextPrimary)
                    )
                    Text(
                        text = "Changes apply cleanly on next model load or prompt turn.",
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                }
            }

            // Hardware Profiler Card
            item {
                HardwareProfilerCard(
                    profile = hardwareProfile,
                    ramTelemetry = ramTelemetry,
                    engineStatus = engineStatus,
                    onResetRecommended = onResetRecommended
                )
            }

            // Appearance & Readability (bubble accent color + chat font scaling)
            item {
                AppearanceSettingsCard(
                    config = config,
                    onBubbleAccentPresetChange = onBubbleAccentPresetChange,
                    onCustomBubbleAccentHexChange = onCustomBubbleAccentHexChange,
                    onFontScaleChange = onFontScaleChange,
                    onResetAppearance = onResetAppearance
                )
            }

            // Memory & Acceleration
            item {
                SettingsSectionCard(
                    title = "Memory & Acceleration",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = MintPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    Text(
                        text = "KV Cache Quantization",
                        style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                    )
                    Text(
                        text = config.kvCacheType.description,
                        style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(KvCacheType.Q4_0, KvCacheType.Q8_0, KvCacheType.F16).forEach { kv ->
                            val selected = config.kvCacheType == kv
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onKvCacheTypeChange(kv) }
                                    .testTag("kv_type_${kv.label.lowercase()}"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MintContainer else SlateSurfaceHigh,
                                border = BorderStroke(1.dp, if (selected) MintPrimary else HairlineBorder)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = kv.shortLabel,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = if (selected) MintPrimary else TextPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Text(
                                        text = kv.label + if (kv.savingsPercentVsF16 > 0) " (-${kv.savingsPercentVsF16}%)" else "",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (selected) MintPrimary else TextSecondary
                                        )
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Universal Auto-Compress Loader",
                                style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                            )
                            Text(
                                text = "Auto-compresses ctx/batch when RAM is tight and retries with universal safe profiles so any GGUF loads.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )
                        }
                        Switch(
                            checked = config.autoCompressOnLoad,
                            onCheckedChange = onAutoCompressChange,
                            modifier = Modifier.testTag("settings_auto_compress_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VoidBlack,
                                checkedTrackColor = MintPrimary,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = SlateSurfaceHigh
                            )
                        )
                    }

                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Flash Attention",
                                style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                            )
                            Text(
                                text = "Reduces attention buffer RAM and speeds up prompt prefill.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                            )
                        }
                        Switch(
                            checked = config.flashAttention,
                            onCheckedChange = onFlashAttentionChange,
                            modifier = Modifier.testTag("flash_attention_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VoidBlack,
                                checkedTrackColor = MintPrimary,
                                uncheckedThumbColor = TextMuted,
                                uncheckedTrackColor = SlateSurfaceHigh
                            )
                        )
                    }

                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 12.dp))

                    LabeledSlider(
                        label = "Context Window (n_ctx)",
                        valueText = "${config.contextSize} tok",
                        value = config.contextSize.toFloat(),
                        valueRange = 512f..8192f,
                        steps = 14, // 512-step snaps
                        onValueChange = { raw ->
                            val snapped = ((raw / 512f).roundToInt() * 512).coerceIn(512, 8192)
                            onContextSizeChange(snapped)
                        },
                        hint = "Auto-context shifting protects against overflow",
                        testTag = "slider_n_ctx"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LabeledSlider(
                        label = "Batch Size (n_batch)",
                        valueText = "${config.batchSize}",
                        value = config.batchSize.toFloat(),
                        valueRange = 64f..1024f,
                        steps = 14,
                        onValueChange = { raw ->
                            val snapped = ((raw / 64f).roundToInt() * 64).coerceIn(64, 1024)
                            onBatchSizeChange(snapped)
                        },
                        hint = "Lower values reduce peak prefill RAM spikes",
                        testTag = "slider_n_batch"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LabeledSlider(
                        label = "CPU Threads (n_threads)",
                        valueText = "${config.cpuThreads} / ${hardwareProfile.totalCpuCores}",
                        value = config.cpuThreads.toFloat(),
                        valueRange = 1f..hardwareProfile.totalCpuCores.coerceAtLeast(2).toFloat(),
                        steps = (hardwareProfile.totalCpuCores - 2).coerceAtLeast(0),
                        onValueChange = { onCpuThreadsChange(it.roundToInt()) },
                        hint = "Recommended: ${hardwareProfile.performanceCores} big/perf cores",
                        testTag = "slider_n_threads"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LabeledSlider(
                        label = "GPU Offload Layers (Vulkan)",
                        valueText = if (config.gpuLayers == 0) "CPU Only" else "${config.gpuLayers} layers",
                        value = config.gpuLayers.toFloat(),
                        valueRange = 0f..64f,
                        steps = 15,
                        onValueChange = { onGpuLayersChange(it.roundToInt()) },
                        accent = IndigoSecondary,
                        hint = "Bundled prebuilt llama.cpp AAR runs CPU SIMD (arm64 dotprod/i8mm & x86_64)",
                        testTag = "slider_gpu_layers"
                    )
                }
            }

            // Sampling Parameters
            item {
                SettingsSectionCard(
                    title = "Sampling Parameters",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = null,
                            tint = IndigoSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    LabeledSlider(
                        label = "Temperature",
                        valueText = String.format(Locale.US, "%.2f", config.temperature),
                        value = config.temperature,
                        valueRange = 0f..1.8f,
                        steps = 35,
                        onValueChange = { onTemperatureChange(((it * 20f).roundToInt() / 20f)) },
                        hint = "0.0 = greedy deterministic · 0.7 = balanced",
                        testTag = "slider_temperature"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LabeledSlider(
                        label = "Top-P (Nucleus)",
                        valueText = String.format(Locale.US, "%.2f", config.topP),
                        value = config.topP,
                        valueRange = 0.1f..1.0f,
                        steps = 17,
                        onValueChange = { onTopPChange(((it * 20f).roundToInt() / 20f)) },
                        testTag = "slider_top_p"
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    LabeledSlider(
                        label = "Top-K",
                        valueText = "${config.topK}",
                        value = config.topK.toFloat(),
                        valueRange = 1f..100f,
                        steps = 98,
                        onValueChange = { onTopKChange(it.roundToInt()) },
                        testTag = "slider_top_k"
                    )
                }
            }

            // OS Crash Protection
            item {
                SettingsSectionCard(
                    title = "OOM Guard & Runtime Flags",
                    icon = {
                        Icon(
                            imageVector = Icons.Outlined.Security,
                            contentDescription = null,
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                ) {
                    LabeledSlider(
                        label = "Critical RAM Abort Floor",
                        valueText = "${config.criticalRamMarginMb} MB",
                        value = config.criticalRamMarginMb.toFloat(),
                        valueRange = 256f..2048f,
                        steps = 13,
                        accent = AmberWarning,
                        onValueChange = { raw ->
                            val snapped = ((raw / 128f).roundToInt() * 128).coerceIn(256, 2048)
                            onCriticalRamMarginChange(snapped)
                        },
                        hint = "Safely stops generation before Android kills the process",
                        testTag = "slider_ram_guard"
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlagPill("use_mmap = true", MintPrimary, Modifier.weight(1f))
                        FlagPill("use_mlock = false", TextSecondary, Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlagPill("largeHeap = true", MintPrimary, Modifier.weight(1f))
                        FlagPill("FGS dataSync", IndigoSecondary, Modifier.weight(1f))
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

@Composable
private fun HardwareProfilerCard(
    profile: HardwareProfile,
    ramTelemetry: RamTelemetry,
    engineStatus: EngineStatus,
    onResetRecommended: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, MintPrimary.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeveloperBoard,
                        contentDescription = null,
                        tint = MintPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Auto Hardware Profiler",
                            style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                        )
                        Text(
                            text = "${profile.socName} · ${profile.primaryAbi}",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MintContainer
                ) {
                    Text(
                        text = profile.profileTier,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MintPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProfileCell("RAM (FREE/TOT)", "${FormatUtils.formatMbCompact(ramTelemetry.freeMb)} / ${FormatUtils.formatMbCompact(profile.totalRamMb)}", Modifier.weight(1f))
                ProfileCell("CPU TOPOLOGY", "${profile.performanceCores}P + ${profile.efficiencyCores}E cores", Modifier.weight(1f))
                ProfileCell("BACKEND", if (engineStatus.isNativeAvailable) "PREBUILT" else "UNAVAIL", Modifier.weight(0.75f))
            }

            OutlinedButton(
                onClick = onResetRecommended,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("reset_recommended_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MintPrimary.copy(alpha = 0.65f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MintPrimary)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reset to Auto-Recommended Settings", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                icon()
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                )
            }
            content()
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    accent: Color = MintPrimary,
    hint: String? = null,
    testTag: String = ""
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
            )
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = SlateSurfaceHigh
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = accent,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth().testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = SlateSurfaceHigh,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent
            )
        )
        if (!hint.isNullOrBlank()) {
            Text(
                text = hint,
                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
            )
        }
    }
}

@Composable
private fun ProfileCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(SlateSurfaceHigh, RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
            maxLines = 1
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun FlagPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(SlateSurfaceHigh, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = color,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1
        )
    }
}
