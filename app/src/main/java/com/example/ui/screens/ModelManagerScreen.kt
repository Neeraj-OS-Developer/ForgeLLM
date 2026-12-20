package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ModelEntity
import com.example.data.model.CapabilitySupport
import com.example.data.model.EngineConfig
import com.example.data.model.ImportProgress
import com.example.data.model.KvCacheType
import com.example.data.model.ModelCapabilities
import com.example.data.model.RamTelemetry
import com.example.data.model.StorageSummary
import com.example.ui.EngineStatus
import com.example.ui.components.KvCacheLoadBar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoOnContainer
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
fun ModelManagerScreen(
    models: List<ModelEntity>,
    engineStatus: EngineStatus,
    engineConfig: EngineConfig,
    ramTelemetry: RamTelemetry,
    storageSummary: StorageSummary,
    importProgress: ImportProgress,
    onImportUri: (Uri) -> Unit,
    onCancelImport: () -> Unit,
    onLoadModel: (ModelEntity) -> Unit,
    onUnloadModel: () -> Unit,
    onKvCacheTypeChange: (KvCacheType) -> Unit,
    onAutoCompressChange: (Boolean) -> Unit,
    onRerunCapabilityProbe: () -> Unit,
    onDeleteModel: (ModelEntity) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    var pendingDelete by remember { mutableStateOf<ModelEntity?>(null) }

    val safPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            onImportUri(uri)
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { safPicker.launch(arrayOf("*/*")) },
                containerColor = MintPrimary,
                contentColor = VoidBlack,
                modifier = Modifier.testTag("import_gguf_fab"),
                icon = {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null
                    )
                },
                text = {
                    Text(
                        text = "Import .GGUF Model",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Local Models",
                            style = MaterialTheme.typography.headlineSmall.copy(color = TextPrimary)
                        )
                        Text(
                            text = "Private storage · Smart mmap enabled · Zero copy to RAM",
                            style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                        )
                    }
                }

                item {
                    StorageSummaryCard(storageSummary = storageSummary, modelCount = models.size)
                }

                item {
                    KvCacheLoadBar(
                        selectedKvCache = engineConfig.kvCacheType,
                        autoCompressEnabled = engineConfig.autoCompressOnLoad,
                        contextSize = engineConfig.contextSize,
                        onKvCacheChange = onKvCacheTypeChange,
                        onAutoCompressChange = onAutoCompressChange,
                        compact = false
                    )
                }

                item {
                    AnimatedVisibility(
                        visible = importProgress is ImportProgress.Copying || importProgress is ImportProgress.Parsing
                    ) {
                        ImportProgressCard(
                            progress = importProgress,
                            onCancel = onCancelImport
                        )
                    }
                }

                if (models.isEmpty()) {
                    item {
                        EmptyModelsCard(
                            onImportClick = { safPicker.launch(arrayOf("*/*")) }
                        )
                    }
                } else {
                    items(models, key = { it.id }) { model ->
                        val isActive = engineStatus.activeModel?.id == model.id
                        val estRamMb = model.estimatedRamMb(engineConfig.contextSize, engineConfig.kvCacheType)
                        ModelCard(
                            model = model,
                            isActive = isActive,
                            isLoading = engineStatus.isLoadingModel && !isActive,
                            isProbing = isActive && engineStatus.isProbingCapabilities,
                            capabilities = if (isActive) engineStatus.capabilities else null,
                            estimatedRamMb = estRamMb,
                            freeRamMb = ramTelemetry.freeMb,
                            kvLabel = engineConfig.kvCacheType.label,
                            onLoad = { onLoadModel(model) },
                            onUnload = onUnloadModel,
                            onRerunProbe = onRerunCapabilityProbe,
                            onDelete = { pendingDelete = model }
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = SlateSurface,
            title = { Text("Delete Model?", color = TextPrimary) },
            text = {
                Text(
                    "Remove \"${target.displayName}\" (${FormatUtils.formatBytes(target.fileSizeBytes)}) from private app storage? This cannot be undone.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteModel(target)
                        pendingDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_model_button")
                ) {
                    Text("Delete", color = CoralCritical, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun StorageSummaryCard(
    storageSummary: StorageSummary,
    modelCount: Int
) {
    val fraction = if (storageSummary.deviceTotalBytes > 0L) {
        (storageSummary.modelsUsedBytes.toFloat() / storageSummary.deviceTotalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        imageVector = Icons.Outlined.Storage,
                        contentDescription = null,
                        tint = MintPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Private Vault ($modelCount models)",
                        style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
                    )
                }
                Text(
                    text = "${FormatUtils.formatBytes(storageSummary.deviceFreeBytes)} free",
                    style = MaterialTheme.typography.labelMedium.copy(color = MintPrimary)
                )
            }

            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(6.dp),
                color = MintPrimary,
                trackColor = SlateSurfaceHigh
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Models: ${FormatUtils.formatBytes(storageSummary.modelsUsedBytes)}",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                )
                Text(
                    text = "Dir: getExternalFilesDir/models",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                )
            }
        }
    }
}

@Composable
private fun ImportProgressCard(
    progress: ImportProgress,
    onCancel: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = IndigoContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, IndigoOnContainer.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MintPrimary
                    )
                    Text(
                        text = when (progress) {
                            is ImportProgress.Copying -> "Importing ${progress.fileName}"
                            is ImportProgress.Parsing -> "Parsing GGUF header…"
                            else -> "Working…"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("cancel_import_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancel import",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            when (progress) {
                is ImportProgress.Copying -> {
                    if (progress.totalBytes > 0) {
                        LinearProgressIndicator(
                            progress = { progress.percent / 100f },
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = MintPrimary,
                            trackColor = SlateSurfaceHigh
                        )
                        Text(
                            text = "${FormatUtils.formatBytes(progress.bytesCopied)} / ${FormatUtils.formatBytes(progress.totalBytes)} (${progress.percent}%)",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(5.dp),
                            color = MintPrimary,
                            trackColor = SlateSurfaceHigh
                        )
                        Text(
                            text = "${FormatUtils.formatBytes(progress.bytesCopied)} copied",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                        )
                    }
                }
                is ImportProgress.Parsing -> {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(5.dp),
                        color = MintPrimary,
                        trackColor = SlateSurfaceHigh
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun ModelCard(
    model: ModelEntity,
    isActive: Boolean,
    isLoading: Boolean,
    isProbing: Boolean,
    capabilities: ModelCapabilities?,
    estimatedRamMb: Long,
    freeRamMb: Long,
    kvLabel: String,
    onLoad: () -> Unit,
    onUnload: () -> Unit,
    onRerunProbe: () -> Unit,
    onDelete: () -> Unit
) {
    val mayBeTight = estimatedRamMb > freeRamMb

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) MintContainer.copy(alpha = 0.28f) else SlateSurface,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MintPrimary.copy(alpha = 0.75f) else HairlineBorder
        ),
        modifier = Modifier.fillMaxWidth().testTag("model_card_${model.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isActive) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Active model",
                                tint = MintPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = model.displayName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = if (isActive) MintPrimary else TextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = model.fileName,
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BadgePill(text = model.quantization, accent = MintPrimary, bg = MintContainer)
                    BadgePill(
                        text = model.architecture.uppercase(),
                        accent = IndigoOnContainer,
                        bg = IndigoContainer
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetaMetric(
                    label = "DISK",
                    value = FormatUtils.formatBytes(model.fileSizeBytes),
                    modifier = Modifier.weight(1f)
                )
                MetaMetric(
                    label = "EST. RAM ($kvLabel)",
                    value = FormatUtils.formatMbLong(estimatedRamMb),
                    valueColor = if (mayBeTight) AmberWarning else TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                MetaMetric(
                    label = "LAYERS",
                    value = "${model.blockCount}",
                    modifier = Modifier.weight(0.75f)
                )
            }

            if (isActive && (isProbing || capabilities?.isProbed == true)) {
                CapabilityProbePanel(
                    isProbing = isProbing,
                    capabilities = capabilities,
                    onRerunProbe = onRerunProbe
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isActive) {
                    OutlinedButton(
                        onClick = onUnload,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("unload_model_${model.id}"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MintPrimary.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.StopCircle,
                            contentDescription = null,
                            tint = MintPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unload & Free RAM", color = MintPrimary)
                    }
                } else {
                    Button(
                        onClick = onLoad,
                        enabled = !isLoading,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("load_model_${model.id}"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MintPrimary,
                            contentColor = VoidBlack
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Load via mmap", fontWeight = FontWeight.SemiBold)
                    }
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_model_${model.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Delete model",
                        tint = CoralCritical.copy(alpha = 0.9f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyModelsCard(onImportClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = SlateSurface,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.img_engine_banner_1797694376510),
                    contentDescription = "Local GGUF storage illustration",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, SlateSurface)
                            )
                        )
                )
            }
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Memory,
                    contentDescription = null,
                    tint = MintPrimary,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = "No .GGUF Models Imported",
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                )
                Text(
                    text = "Select any quantized .gguf file (Q4_K_M, Q5_K_M, Q8_0, IQ4_XS) using Android's Storage Access Framework. Weights stay on disk via mmap so RAM stays protected.",
                    style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary)
                )
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onImportClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MintPrimary.copy(alpha = 0.6f)),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = MintPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Browse Device Storage", color = MintPrimary)
                }
            }
        }
    }
}

@Composable
private fun BadgePill(text: String, accent: Color, bg: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                color = accent,
                fontWeight = FontWeight.SemiBold
            ),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun MetaMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = TextPrimary
) {
    Column(
        modifier = modifier
            .background(SlateSurfaceHigh, RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                color = valueColor,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CapabilityProbePanel(
    isProbing: Boolean,
    capabilities: ModelCapabilities?,
    onRerunProbe: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = VoidBlack.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("capability_probe_panel")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
                        imageVector = Icons.Outlined.VerifiedUser,
                        contentDescription = null,
                        tint = if (isProbing) AmberWarning else MintPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isProbing) {
                            "Testing model capabilities…"
                        } else {
                            "Backend Capability Test"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                TextButton(
                    onClick = onRerunProbe,
                    enabled = !isProbing,
                    modifier = Modifier.testTag("rerun_capability_probe_button")
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = AmberWarning
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Re-run model test",
                            tint = MintPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "Re-test",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = MintPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }

            if (capabilities != null && capabilities.isProbed) {
                capabilities.checks.forEach { check ->
                    val (badgeText, badgeColor) = when (check.status) {
                        CapabilitySupport.SUPPORTED -> "PASS" to MintPrimary
                        CapabilitySupport.RUNTIME_MISSING -> "NO-RT" to AmberWarning
                        CapabilitySupport.UNSUPPORTED -> "OFF" to TextMuted
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = check.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = check.detail,
                                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = badgeColor,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
