package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.data.local.ModelEntity
import com.example.data.model.CapabilitySupport
import com.example.data.model.EngineConfig
import com.example.data.model.KvCacheType
import com.example.data.model.RamPressure
import com.example.data.model.RamTelemetry
import com.example.ui.EngineStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.HairlineBorder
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

@Composable
fun ModelSelectorDialog(
    models: List<ModelEntity>,
    engineStatus: EngineStatus,
    engineConfig: EngineConfig,
    ramTelemetry: RamTelemetry,
    onSelectModel: (ModelEntity) -> Unit,
    onUnloadModel: () -> Unit,
    onKvCacheTypeChange: (KvCacheType) -> Unit,
    onManageModels: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeModelId = engineStatus.activeModel?.id
    val ramTint = when (ramTelemetry.pressure) {
        RamPressure.CRITICAL -> CoralCritical
        RamPressure.ELEVATED -> AmberWarning
        RamPressure.NORMAL -> MintPrimary
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("model_selector_dialog"),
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Switch Model",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "${models.size} local ${if (models.size == 1) "GGUF" else "GGUFs"} · ${FormatUtils.formatMbCompact(ramTelemetry.freeMb)} free RAM",
                            style = MaterialTheme.typography.labelSmall.copy(color = ramTint),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_model_selector_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close model selector",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(color = HairlineBorder, thickness = 1.dp)

                // Quick 4-bit / 8-bit / 16-bit KV cache toggle right in the model load dialog
                KvCacheLoadBar(
                    selectedKvCache = engineConfig.kvCacheType,
                    autoCompressEnabled = engineConfig.autoCompressOnLoad,
                    contextSize = engineConfig.contextSize,
                    onKvCacheChange = onKvCacheTypeChange,
                    compact = true
                )

                HorizontalDivider(color = HairlineBorder, thickness = 1.dp)

                // Body: model list or empty state
                if (models.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MintContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = MintPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "No local GGUF models yet",
                            style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                        )
                        Text(
                            text = "Import a quantized .gguf file in the Models tab to switch and run locally.",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary),
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(models, key = { it.id }) { model ->
                            val isActive = model.id == activeModelId
                            val estRamMb = model.estimatedRamMb(
                                engineConfig.contextSize,
                                engineConfig.kvCacheType
                            )
                            val fitsComfortably = estRamMb <= ramTelemetry.freeMb + 256L
                            val isBusyLoading = engineStatus.isLoadingModel && isActive

                            ModelOptionCard(
                                model = model,
                                isActive = isActive,
                                isLoading = isBusyLoading,
                                estRamMb = estRamMb,
                                fitsComfortably = fitsComfortably,
                                onClick = {
                                    if (!isActive && !engineStatus.isLoadingModel) {
                                        onSelectModel(model)
                                        onDismiss()
                                    }
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = HairlineBorder, thickness = 1.dp)

                // Compact backend capability probe readout for active loaded model
                if (engineStatus.activeModel != null) {
                    val caps = engineStatus.capabilities
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(VoidBlack.copy(alpha = 0.35f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (engineStatus.isProbingCapabilities) {
                                "AUTO-TEST: PROBING MODEL…"
                            } else {
                                "AUTO-TEST: ${caps.supportedCount} SUPPORTED · ${if (caps.canAttachAnyMedia) "UPLOAD ON" else "UPLOAD LOCKED"}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (engineStatus.isProbingCapabilities) AmberWarning else TextSecondary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        if (caps.isProbed) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                MiniBadge("TXT", if (caps.supportsText) MintPrimary else CoralCritical)
                                MiniBadge("IMG", if (caps.supportsImage) MintPrimary else if (caps.modelDeclaresVision) AmberWarning else TextMuted)
                                MiniBadge("VID", if (caps.supportsVideo) MintPrimary else TextMuted)
                                MiniBadge("AUD", if (caps.supportsAudio) MintPrimary else TextMuted)
                                MiniBadge("FILE", if (caps.supportsFiles) MintPrimary else TextMuted)
                                MiniBadge("THINK", if (caps.supportsThinking) IndigoSecondary else TextMuted)
                            }
                        }
                    }
                    HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
                }

                // Footer actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (engineStatus.activeModel != null) {
                        OutlinedButton(
                            onClick = {
                                onUnloadModel()
                                onDismiss()
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("selector_unload_model_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CoralCritical.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PowerSettingsNew,
                                contentDescription = null,
                                tint = CoralCritical,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Unload",
                                color = CoralCritical,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onDismiss()
                            onManageModels()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("selector_manage_models_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MintPrimary,
                            contentColor = VoidBlack
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (models.isEmpty()) "Import GGUF" else "Manage Models",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelOptionCard(
    model: ModelEntity,
    isActive: Boolean,
    isLoading: Boolean,
    estRamMb: Long,
    fitsComfortably: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val bgColor = if (isActive) MintContainer.copy(alpha = 0.55f) else SlateSurfaceHigh.copy(alpha = 0.65f)
    val borderColor = if (isActive) MintPrimary.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.08f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = MintPrimary),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag("model_selector_item_${model.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = if (isActive) MintPrimary else TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isActive) {
                    Text(
                        text = if (isLoading) "LOADING" else "ACTIVE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MintPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniBadge(
                    text = model.quantization,
                    color = IndigoSecondary
                )
                MiniBadge(
                    text = FormatUtils.formatBytes(model.fileSizeBytes),
                    color = TextSecondary
                )
                MiniBadge(
                    text = "~${FormatUtils.formatMbCompact(estRamMb)}",
                    color = if (fitsComfortably) MintPrimary else AmberWarning
                )
            }
        }

        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MintPrimary,
                strokeWidth = 2.dp
            )
        } else if (isActive) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Active model",
                tint = MintPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun MiniBadge(
    text: String,
    color: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(VoidBlack.copy(alpha = 0.45f))
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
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
