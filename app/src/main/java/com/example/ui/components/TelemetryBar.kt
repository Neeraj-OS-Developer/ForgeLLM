package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RamPressure
import com.example.data.model.RamTelemetry
import com.example.ui.EngineStatus
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBlack
import com.example.ui.util.FormatUtils
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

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
        targetValue = if (engineStatus.isGenerating || engineStatus.isLoadingModel || engineStatus.isProbingCapabilities) 0.35f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val dotColor = when {
        engineStatus.isLoadingModel || engineStatus.isProbingCapabilities -> AmberWarning
        engineStatus.isGenerating -> MintPrimary
        engineStatus.activeModel != null -> MintPrimary
        else -> TextMuted
    }

    val showSpeedStrip = engineStatus.isGenerating || engineStatus.generatedTokens > 0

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
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryChip(
                        label = "RAM",
                        value = "${FormatUtils.formatMbCompact(ramTelemetry.usedMb)}/${FormatUtils.formatMbCompact(ramTelemetry.freeMb)}",
                        accent = ramColor
                    )
                    if (engineStatus.isProbingCapabilities) {
                        TelemetryChip(
                            label = "TEST",
                            value = "Probing…",
                            accent = AmberWarning
                        )
                    } else {
                        TelemetryChip(
                            label = "SPD",
                            value = FormatUtils.formatSpeed(engineStatus.tokensPerSec),
                            accent = if (engineStatus.isGenerating) MintPrimary else TextSecondary
                        )
                    }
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

        // Live t/s Speedometer & Token Count HUD Strip (shown during generation & holds last run summary)
        AnimatedVisibility(
            visible = showSpeedStrip,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            GenerationSpeedometerStrip(
                tokensPerSec = engineStatus.tokensPerSec,
                peakTokensPerSec = engineStatus.peakTokensPerSec,
                generatedTokens = engineStatus.generatedTokens,
                isGenerating = engineStatus.isGenerating,
                pulseAlpha = pulseAlpha,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 7.dp)
                    .testTag("live_speedometer_strip")
            )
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
private fun GenerationSpeedometerStrip(
    tokensPerSec: Double,
    peakTokensPerSec: Double,
    generatedTokens: Int,
    isGenerating: Boolean,
    pulseAlpha: Float,
    modifier: Modifier = Modifier
) {
    // Dynamic speedometer ceiling so both slow 2 t/s and fast 40+ t/s models look expressive
    val gaugeCeiling = remember(peakTokensPerSec) {
        maxOf(15.0, (peakTokensPerSec * 1.25)).coerceAtMost(120.0)
    }
    val rawFraction = (tokensPerSec / gaugeCeiling).toFloat().coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = rawFraction,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "speedometerSweep"
    )
    val gaugeAccent by animateColorAsState(
        targetValue = when {
            !isGenerating -> TextSecondary
            tokensPerSec >= 18.0 -> MintPrimary
            tokensPerSec >= 6.0 -> IndigoSecondary
            else -> AmberWarning
        },
        label = "gaugeAccent"
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(SlateSurfaceHigh.copy(alpha = 0.72f))
            .border(
                width = 1.dp,
                color = if (isGenerating) gaugeAccent.copy(alpha = 0.40f) else HairlineBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: Canvas Radial Speedometer Arc + live t/s readout
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SpeedometerArcGauge(
                fraction = animatedFraction,
                accent = gaugeAccent,
                modifier = Modifier.size(width = 38.dp, height = 24.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(
                    text = String.format(Locale.US, "%.1f t/s", tokensPerSec),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (isGenerating) gaugeAccent else TextPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    maxLines = 1,
                    modifier = Modifier.testTag("live_tps_readout")
                )
                Text(
                    text = if (isGenerating) "LIVE SPEED" else "AVG SPEED",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = TextMuted,
                        fontSize = 9.sp,
                        letterSpacing = 0.5.sp
                    ),
                    maxLines = 1
                )
            }
        }

        // Divider dot
        Box(
            modifier = Modifier
                .width(1.dp)
                .height(22.dp)
                .background(HairlineBorder)
        )

        // Center: Live Token Counter
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isGenerating) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(MintPrimary)
                )
            }
            Column(horizontalAlignment = Alignment.Start) {
                Text(
                    text = "$generatedTokens tok",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = TextPrimary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    ),
                    maxLines = 1,
                    modifier = Modifier.testTag("live_token_counter")
                )
                Text(
                    text = if (isGenerating) "STREAMING" else "TOKENS OUT",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = TextMuted,
                        fontSize = 9.sp,
                        letterSpacing = 0.5.sp
                    ),
                    maxLines = 1
                )
            }
        }

        // Right: Peak speed pill
        if (peakTokensPerSec > 0.0) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(Locale.US, "%.1f", peakTokensPerSec),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = IndigoSecondary,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp
                    ),
                    maxLines = 1
                )
                Text(
                    text = "PEAK t/s",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = TextMuted,
                        fontSize = 9.sp,
                        letterSpacing = 0.4.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun SpeedometerArcGauge(
    fraction: Float,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 4.dp.toPx()
        val inset = strokeWidth / 2f
        val diameter = (size.width - strokeWidth).coerceAtMost((size.height - inset) * 2f)
        val arcTopLeft = Offset((size.width - diameter) / 2f, size.height - diameter / 2f - inset)
        val arcSize = Size(diameter, diameter)

        // Track semicircle (180 deg)
        drawArc(
            color = HairlineBorder,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = arcTopLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        // Active sweep arc
        val sweep = (180f * fraction.coerceIn(0f, 1f)).coerceAtLeast(if (fraction > 0f) 4f else 0f)
        if (sweep > 0f) {
            drawArc(
                color = accent,
                startAngle = 180f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }

        // Indicator needle
        val angleRad = ((180f + sweep) * PI / 180.0)
        val cx = arcTopLeft.x + diameter / 2f
        val cy = arcTopLeft.y + diameter / 2f
        val r = diameter / 2f - 2.dp.toPx()
        val tip = Offset(
            x = cx + (r * cos(angleRad)).toFloat(),
            y = cy + (r * sin(angleRad)).toFloat()
        )
        drawLine(
            color = TextPrimary,
            start = Offset(cx, cy),
            end = tip,
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round
        )
        drawCircle(
            color = accent,
            radius = 2.6.dp.toPx(),
            center = Offset(cx, cy)
        )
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
