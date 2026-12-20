package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.RamPressure
import com.example.data.model.RamTelemetry
import com.example.ui.EngineStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.util.FormatUtils

@Composable
fun LiveTelemetryBar(
    engineStatus: EngineStatus,
    ramTelemetry: RamTelemetry,
    onOpenDrawer: () -> Unit,
    onOpenModelSelector: () -> Unit,
    onOpenTemplateLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ramColor by animateColorAsState(
        targetValue = when (ramTelemetry.pressure) {
            RamPressure.CRITICAL -> CoralCritical
            RamPressure.ELEVATED -> AmberWarning
            RamPressure.NORMAL -> MintPrimary
        },
        label = "ramColor"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (engineStatus.isGenerating || engineStatus.isLoadingModel) 0.35f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val dotColor = when {
        engineStatus.isLoadingModel -> AmberWarning
        engineStatus.isGenerating -> MintPrimary
        engineStatus.activeModel != null -> MintPrimary
        else -> TextMuted
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SlateSurface, VoidBlack.copy(alpha = 0.96f))
                )
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenDrawer,
                modifier = Modifier.testTag("open_history_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Menu,
                    contentDescription = "Open chat history drawer",
                    tint = TextPrimary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = MintPrimary),
                        onClick = onOpenModelSelector
                    )
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("open_model_selector_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .alpha(pulseAlpha)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = engineStatus.activeModel?.displayName ?: "Select Model",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Switch local GGUF model",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryChip(
                        label = "RAM",
                        value = "${FormatUtils.formatMbCompact(ramTelemetry.usedMb)}/${FormatUtils.formatMbCompact(ramTelemetry.freeMb)} free",
                        accent = ramColor
                    )
                    TelemetryChip(
                        label = "SPD",
                        value = FormatUtils.formatSpeed(engineStatus.tokensPerSec),
                        accent = if (engineStatus.isGenerating) MintPrimary else TextSecondary
                    )
                    TelemetryChip(
                        label = "CTX",
                        value = "${engineStatus.contextUsagePercent}%",
                        accent = if (engineStatus.contextUsagePercent > 80) AmberWarning else IndigoSecondary
                    )
                }
            }

            IconButton(
                onClick = onOpenTemplateLibrary,
                modifier = Modifier.testTag("open_template_drawer_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Bookmarks,
                    contentDescription = "Open prompt template library",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        LinearProgressIndicator(
            progress = { engineStatus.contextUsagePercent / 100f },
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
            color = if (ramTelemetry.pressure == RamPressure.CRITICAL) CoralCritical else MintPrimary,
            trackColor = SlateSurfaceHigh
        )
        HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
    }
}

@Composable
private fun TelemetryChip(
    label: String,
    value: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(SlateSurfaceHigh)
            .border(0.5.dp, HairlineBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
        )
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(
                color = accent,
                fontWeight = FontWeight.Medium
            )
        )
    }
}
