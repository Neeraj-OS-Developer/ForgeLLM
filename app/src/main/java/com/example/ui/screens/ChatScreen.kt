package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.MessageEntity
import com.example.data.local.PromptTemplateEntity
import com.example.data.model.EngineConfig
import com.example.data.model.HardwareProfile
import com.example.ui.EngineStatus
import com.example.ui.components.MarkdownText
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoOnContainer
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
import kotlinx.coroutines.delay

@Composable
fun ChatScreen(
    messages: List<MessageEntity>,
    promptTemplates: List<PromptTemplateEntity>,
    engineStatus: EngineStatus,
    engineConfig: EngineConfig,
    hardwareProfile: HardwareProfile,
    onSendMessage: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onNewChat: () -> Unit,
    onOpenTemplateLibrary: () -> Unit,
    onGoToModels: () -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size, messages.lastOrNull()?.content?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val activeTemplate = remember(engineConfig.systemPrompt, promptTemplates) {
        promptTemplates.firstOrNull { it.prompt.trim() == engineConfig.systemPrompt.trim() }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .widthIn(max = 780.dp)
                .align(Alignment.Center)
        ) {
            // Live warning strip (OOM guard or missing NDK build info)
            AnimatedVisibility(visible = !engineStatus.isNativeAvailable && messages.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = AmberContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Build status notice",
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = engineStatus.nativeUnavailableReason
                                ?: "Precompiled llama.cpp runtime unavailable on this device ABI.",
                            style = MaterialTheme.typography.bodySmall.copy(color = AmberWarning),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (messages.isEmpty()) {
                EmptyConsoleState(
                    hardwareProfile = hardwareProfile,
                    engineConfig = engineConfig,
                    activeModelName = engineStatus.activeModel?.displayName,
                    onGoToModels = onGoToModels,
                    onGoToSettings = onGoToSettings,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isLastStreaming =
                            engineStatus.isGenerating && msg.id == messages.lastOrNull()?.id && msg.role == "assistant"
                        MessageRow(
                            message = msg,
                            isStreaming = isLastStreaming
                        )
                    }
                }
            }

            // Bottom Composer Bar
            HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SlateSurface)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        onClick = onOpenTemplateLibrary,
                        shape = RoundedCornerShape(10.dp),
                        color = SlateSurfaceHigh,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier.testTag("system_prompt_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                tint = MintPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Template: ${activeTemplate?.badge ?: "Custom"}",
                                style = MaterialTheme.typography.labelMedium.copy(color = TextSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${engineConfig.kvCacheType.label} · ${engineConfig.contextSize} ctx",
                            style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
                        )
                        IconButton(
                            onClick = onNewChat,
                            modifier = Modifier.testTag("new_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AddComment,
                                contentDescription = "Start new chat",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = if (engineStatus.activeModel != null) {
                                    "Prompt ${engineStatus.activeModel.displayName}..."
                                } else {
                                    "Enter a prompt (load a .gguf model to run)..."
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(color = TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .testTag("chat_input_field"),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = VoidBlack,
                            unfocusedContainerColor = VoidBlack,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = MintPrimary
                        ),
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary)
                    )

                    if (engineStatus.isGenerating) {
                        Surface(
                            onClick = onStopGeneration,
                            shape = CircleShape,
                            color = CoralCritical,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("stop_generation_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop generation",
                                    tint = VoidBlack,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    } else {
                        val canSend = inputText.isNotBlank()
                        Surface(
                            onClick = {
                                if (canSend) {
                                    val msg = inputText
                                    inputText = ""
                                    onSendMessage(msg)
                                }
                            },
                            shape = CircleShape,
                            color = if (canSend) MintPrimary else SlateSurfaceHigh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("send_message_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send prompt",
                                    tint = if (canSend) VoidBlack else TextMuted,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyConsoleState(
    hardwareProfile: HardwareProfile,
    engineConfig: EngineConfig,
    activeModelName: String?,
    onGoToModels: () -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SlateSurface,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.fillMaxWidth().height(164.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.img_engine_banner_1797694376510),
                    contentDescription = "On-device neural tensor mapping banner",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, VoidBlack.copy(alpha = 0.88f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = if (activeModelName != null) "Ready for Local Inference" else "Zero-OOM On-Device Engine",
                        style = MaterialTheme.typography.titleLarge.copy(color = TextPrimary)
                    )
                    Text(
                        text = "mmap smart loading · ${engineConfig.kvCacheType.label} KV · ${if (engineConfig.flashAttention) "Flash Attn ON" else "Flash Attn OFF"}",
                        style = MaterialTheme.typography.labelMedium.copy(color = MintPrimary)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Hardware summary strip
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SlateSurface,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hardwareProfile.socName.uppercase(),
                        style = MaterialTheme.typography.labelSmall.copy(color = TextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FormatUtils.formatMbLong(hardwareProfile.totalRamMb)} RAM · ${hardwareProfile.performanceCores}P+${hardwareProfile.efficiencyCores}E Cores",
                        style = MaterialTheme.typography.labelMedium.copy(color = TextPrimary)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MintContainer
                ) {
                    Text(
                        text = if (hardwareProfile.vulkanSupported) "VULKAN" else "CPU",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MintPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onGoToModels,
                modifier = Modifier.weight(1f).height(48.dp).testTag("empty_import_models_button"),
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
                Text("Models", fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = onGoToSettings,
                modifier = Modifier.weight(1f).height(48.dp).testTag("empty_engine_settings_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, HairlineBorder)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Tune Engine", color = TextPrimary)
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun MessageRow(
    message: MessageEntity,
    isStreaming: Boolean
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1500L)
            copied = false
        }
    }

    when (message.role) {
        "user" -> {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 4.dp
                    ),
                    color = IndigoContainer,
                    border = BorderStroke(1.dp, IndigoSecondary.copy(alpha = 0.35f)),
                    modifier = Modifier.widthIn(max = 310.dp)
                ) {
                    Text(
                        text = message.content,
                        style = MaterialTheme.typography.bodyMedium.copy(color = IndigoOnContainer),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
        "system_notice" -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = AmberContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = AmberWarning,
                        modifier = Modifier.size(18.dp).padding(top = 2.dp)
                    )
                    MarkdownText(
                        markdown = message.content,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SlateSurface,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 6.dp)
                ) {
                    if (message.content.isEmpty() && isStreaming) {
                        Text(
                            text = "Thinking… ▍",
                            style = MaterialTheme.typography.bodyMedium.copy(color = MintPrimary)
                        )
                    } else {
                        MarkdownText(
                            markdown = message.content,
                            isStreaming = isStreaming
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (message.tokensPerSec > 0.0) {
                                FormatUtils.formatSpeed(message.tokensPerSec)
                            } else {
                                if (isStreaming) "Streaming…" else "Local"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isStreaming) MintPrimary else TextMuted
                            )
                        )
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(message.content))
                                copied = true
                            },
                            modifier = Modifier.testTag("copy_message_${message.id}")
                        ) {
                            Icon(
                                imageVector = if (copied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                contentDescription = if (copied) "Copied response" else "Copy response",
                                tint = if (copied) MintPrimary else TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
