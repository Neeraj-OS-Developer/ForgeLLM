package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.KvCacheType
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack

/**
 * Reusable 16-bit / 8-bit / 4-bit quantized KV cache toggle bar with optional
 * Universal Smart-Compress loader switch.
 */
@Composable
fun KvCacheLoadBar(
    selectedKvCache: KvCacheType,
    autoCompressEnabled: Boolean,
    contextSize: Int,
    onKvCacheChange: (KvCacheType) -> Unit,
    onAutoCompressChange: ((Boolean) -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val content: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)) {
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
                        imageVector = Icons.Outlined.Compress,
                        contentDescription = null,
                        tint = MintPrimary,
                        modifier = Modifier.size(if (compact) 15.dp else 18.dp)
                    )
                    Text(
                        text = if (compact) "KV Cache Mode" else "KV Cache Quantization",
                        style = (if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall)
                            .copy(color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    )
                }

                val savings = selectedKvCache.savingsPercentVsF16
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (savings > 0) MintContainer else SlateSurfaceHigh
                ) {
                    Text(
                        text = if (savings > 0) "-$savings% KV RAM" else "$contextSize ctx",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (savings > 0) MintPrimary else TextSecondary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Present 4-bit, 8-bit, and F16 cleanly for quick RAM-reduction toggling
                listOf(KvCacheType.Q4_0, KvCacheType.Q8_0, KvCacheType.F16).forEach { kv ->
                    val selected = selectedKvCache == kv
                    val tagPrefix = if (compact) "dialog_kv" else "load_kv"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) MintContainer else SlateSurfaceHigh)
                            .border(
                                width = 1.dp,
                                color = if (selected) MintPrimary else HairlineBorder,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = MintPrimary),
                                onClick = { onKvCacheChange(kv) }
                            )
                            .padding(vertical = if (compact) 6.dp else 9.dp, horizontal = 4.dp)
                            .testTag("${tagPrefix}_${kv.label.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = kv.shortLabel,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) MintPrimary else TextPrimary,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                            Text(
                                text = kv.label + if (kv.savingsPercentVsF16 > 0) " · -${kv.savingsPercentVsF16}%" else "",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (selected) MintPrimary.copy(alpha = 0.85f) else TextMuted
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (onAutoCompressChange != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Universal Auto-Compress Loader",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Auto-tunes context/batch with safe fallback retries so any GGUF loads without OOM.",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
                            softWrap = true
                        )
                    }
                    Switch(
                        checked = autoCompressEnabled,
                        onCheckedChange = onAutoCompressChange,
                        modifier = Modifier.testTag("auto_compress_loader_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = VoidBlack,
                            checkedTrackColor = MintPrimary,
                            uncheckedThumbColor = TextMuted,
                            uncheckedTrackColor = SlateSurfaceHigh
                        )
                    )
                }
            }

            if (!compact) {
                Text(
                    text = "Applies native KV flags when supported by runtime; prebuilt AAR enforces mmap + adaptive ctx/batch compression.",
                    style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
                    softWrap = true
                )
            }
        }
    }

    if (compact) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(VoidBlack.copy(alpha = 0.35f))
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            content()
        }
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SlateSurface,
            border = BorderStroke(1.dp, MintPrimary.copy(alpha = 0.28f))
        ) {
            Box(modifier = Modifier.padding(14.dp)) {
                content()
            }
        }
    }
}
