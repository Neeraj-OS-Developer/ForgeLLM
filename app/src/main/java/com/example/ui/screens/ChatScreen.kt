package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.MessageEntity
import com.example.data.local.PromptTemplateEntity
import com.example.data.model.EngineConfig
import com.example.data.model.HardwareProfile
import com.example.ui.EngineStatus
import com.example.ui.components.MarkdownText
import com.example.ui.components.ThinkingBlockCard
import com.example.ui.components.parseAssistantMessage
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.IndigoContainer
import com.example.ui.theme.IndigoOnContainer
import com.example.ui.theme.IndigoSecondary
import com.example.ui.theme.LocalChatAppearance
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
import kotlinx.coroutines.launch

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
    onToggleAutoScroll: () -> Unit,
    onToggleThinkMode: () -> Unit,
    onToggleResearchMode: () -> Unit,
    onOpenTemplateLibrary: () -> Unit,
    onGoToModels: () -> Unit,
    onGoToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    var showAttachSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val appearance = LocalChatAppearance.current
    val capabilities = engineStatus.capabilities
    val canAttach = capabilities.canAttachAnyMedia && !engineStatus.isProbingCapabilities

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { /* Wired only when model + runtime pass vision probe */ }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { /* Wired only when model + runtime pass audio/file probe */ }

    val isAtBottom by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()
            if (lastVisible == null || layoutInfo.totalItemsCount == 0) {
                true
            } else {
                lastVisible.index >= layoutInfo.totalItemsCount - 1 &&
                    lastVisible.offset + lastVisible.size <= layoutInfo.viewportEndOffset + 48
            }
        }
    }

    // Strict manual-by-default scrolling: only auto-scroll when the user explicitly turns Auto-Scroll ON.
    LaunchedEffect(
        engineConfig.autoScrollEnabled,
        messages.size,
        messages.lastOrNull()?.content?.length
    ) {
        if (engineConfig.autoScrollEnabled && messages.isNotEmpty() && !listState.isScrollInProgress) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    val activeTemplate = remember(engineConfig.systemPrompt, promptTemplates) {
        promptTemplates.firstOrNull { it.prompt.trim() == engineConfig.systemPrompt.trim() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF141D2E).copy(alpha = 0.55f),
                        VoidBlack
                    ),
                    radius = 900f
                )
            )
            .imePadding()
    ) {
        // Layer 1: Full-height chat canvas behind the floating translucent glass composer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 820.dp)
                .align(Alignment.TopCenter)
        ) {
            AnimatedVisibility(visible = !engineStatus.isNativeAvailable && messages.isEmpty()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = AmberContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, AmberWarning.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Engine status notice",
                            tint = AmberWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = engineStatus.nativeUnavailableReason
                                ?: "Precompiled llama.cpp runtime unavailable on this device ABI.",
                            style = MaterialTheme.typography.bodySmall.copy(color = AmberWarning),
                            softWrap = true,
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
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 176.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 10.dp,
                        bottom = 192.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        val isLastStreaming =
                            engineStatus.isGenerating &&
                                msg.id == messages.lastOrNull()?.id &&
                                msg.role == "assistant"
                        MessageRow(
                            message = msg,
                            isStreaming = isLastStreaming
                        )
                    }
                }
            }
        }

        // Layer 2: Soft translucent gradient fade so messages glide under the floating glass composer
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(200.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            VoidBlack.copy(alpha = 0.65f),
                            VoidBlack.copy(alpha = 0.90f)
                        )
                    )
                )
        )

        // Layer 3: Floating utility strip + ultra-realistic translucent glass composer card
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .widthIn(max = 820.dp)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Compact floating strip: Template pill | Auto-scroll toggle | Jump-to-latest
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlassUtilityChip(
                    icon = Icons.Outlined.Tune,
                    label = activeTemplate?.badge ?: "Custom",
                    active = false,
                    activeColor = MintPrimary,
                    onClick = onOpenTemplateLibrary,
                    testTag = "system_prompt_selector"
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassUtilityChip(
                        icon = Icons.Outlined.VerticalAlignBottom,
                        label = if (engineConfig.autoScrollEnabled) "Auto-scroll ON" else "Auto-scroll",
                        active = engineConfig.autoScrollEnabled,
                        activeColor = MintPrimary,
                        onClick = onToggleAutoScroll,
                        testTag = "auto_scroll_toggle"
                    )

                    AnimatedVisibility(
                        visible = messages.isNotEmpty() && !isAtBottom,
                        enter = fadeIn() + scaleIn(initialScale = 0.8f),
                        exit = fadeOut() + scaleOut(targetScale = 0.8f)
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1F2737).copy(alpha = 0.72f))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, color = MintPrimary),
                                    onClick = {
                                        scope.launch {
                                            if (messages.isNotEmpty()) {
                                                listState.animateScrollToItem(messages.lastIndex)
                                            }
                                        }
                                    }
                                )
                                .testTag("jump_to_bottom_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowDownward,
                                contentDescription = "Scroll to latest message",
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Ultra-realistic translucent frosted glass composer (DeepSeek-inspired)
            val composerShape = RoundedCornerShape(26.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 18.dp,
                        shape = composerShape,
                        ambientColor = Color.Black.copy(alpha = 0.65f),
                        spotColor = appearance.accent.copy(alpha = 0.22f)
                    )
                    .clip(composerShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF262E3E).copy(alpha = 0.56f),
                                Color(0xFF141923).copy(alpha = 0.72f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.08f)
                            )
                        ),
                        shape = composerShape
                    )
            ) {
                // Subtle top inner glass specular sheen
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .padding(horizontal = 24.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.30f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)
                ) {
                    TextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = if (engineStatus.activeModel != null) {
                                    "Message ${engineStatus.activeModel.displayName}..."
                                } else {
                                    "Type a message (load a .gguf model to run)..."
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = Color(0xFFB5C0D4).copy(alpha = 0.65f)
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("chat_input_field"),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = appearance.accent
                        ),
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = TextPrimary,
                            fontSize = (14f * appearance.fontScale).sp,
                            lineHeight = (21f * appearance.fontScale).sp
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 2.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Bottom-left transparent Think & Research toggle pills
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GlassModePill(
                                icon = Icons.Outlined.Psychology,
                                label = "Think",
                                active = engineConfig.thinkModeEnabled,
                                onClick = onToggleThinkMode,
                                testTag = "think_mode_toggle"
                            )
                            GlassModePill(
                                icon = Icons.Outlined.Language,
                                label = "Research",
                                active = engineConfig.researchModeEnabled,
                                onClick = onToggleResearchMode,
                                testTag = "research_mode_toggle"
                            )
                        }

                        // Bottom-right actions: Gated Upload/Attach + New Chat + Send/Stop
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            // Strictly disabled unless automatic backend probe verified media/file support
                            IconButton(
                                onClick = {
                                    if (canAttach) {
                                        showAttachSheet = true
                                    }
                                },
                                enabled = canAttach,
                                modifier = Modifier.testTag("attach_media_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AttachFile,
                                    contentDescription = if (canAttach) {
                                        "Attach supported media or file"
                                    } else {
                                        "Attachments disabled: ${capabilities.disabledAttachmentReason}"
                                    },
                                    tint = if (canAttach) {
                                        appearance.accent
                                    } else {
                                        TextMuted.copy(alpha = 0.34f)
                                    },
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = onNewChat,
                                modifier = Modifier.testTag("new_chat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AddComment,
                                    contentDescription = "Start new chat",
                                    tint = TextPrimary.copy(alpha = 0.82f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (engineStatus.isGenerating) {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(CoralCritical.copy(alpha = 0.90f))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = ripple(bounded = true, color = Color.White),
                                            onClick = onStopGeneration
                                        )
                                        .testTag("stop_generation_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "Stop generation",
                                        tint = VoidBlack,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                val canSend = inputText.isNotBlank()
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (canSend) MintPrimary else Color.White.copy(alpha = 0.12f)
                                        )
                                        .border(
                                            width = 1.dp,
                                            color = if (canSend) Color.Transparent else Color.White.copy(alpha = 0.16f),
                                            shape = CircleShape
                                        )
                                        .clickable(
                                            enabled = canSend,
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = ripple(bounded = true, color = VoidBlack),
                                            onClick = {
                                                val msg = inputText
                                                inputText = ""
                                                onSendMessage(msg)
                                            }
                                        )
                                        .testTag("send_message_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = "Send prompt",
                                        tint = if (canSend) VoidBlack else TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet && canAttach) {
        AlertDialog(
            onDismissRequest = { showAttachSheet = false },
            containerColor = SlateSurface,
            title = {
                Text(
                    text = "Attach to Prompt",
                    style = MaterialTheme.typography.titleMedium.copy(color = TextPrimary)
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (capabilities.supportsImage) {
                        AttachOptionRow(
                            icon = Icons.Outlined.Image,
                            label = "Photo",
                            subtitle = "Verified vision input",
                            onClick = {
                                showAttachSheet = false
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        )
                    }
                    if (capabilities.supportsVideo) {
                        AttachOptionRow(
                            icon = Icons.Outlined.Videocam,
                            label = "Video",
                            subtitle = "Verified video input",
                            onClick = {
                                showAttachSheet = false
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }
                        )
                    }
                    if (capabilities.supportsAudio) {
                        AttachOptionRow(
                            icon = Icons.Outlined.AudioFile,
                            label = "Audio",
                            subtitle = "Verified audio input",
                            onClick = {
                                showAttachSheet = false
                                filePicker.launch(arrayOf("audio/*"))
                            }
                        )
                    }
                    if (capabilities.supportsFiles) {
                        AttachOptionRow(
                            icon = Icons.Outlined.Description,
                            label = "Document / File",
                            subtitle = "Verified file input",
                            onClick = {
                                showAttachSheet = false
                                filePicker.launch(arrayOf("*/*"))
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAttachSheet = false }) {
                    Text("Close", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun AttachOptionRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val appearance = LocalChatAppearance.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .background(SlateSurfaceHigh)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = appearance.accent,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall.copy(color = TextPrimary)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(color = TextMuted)
            )
        }
    }
}

@Composable
private fun GlassModePill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val appearance = LocalChatAppearance.current
    val pillShape = RoundedCornerShape(50.dp)
    val bgBrush = if (active) {
        Brush.verticalGradient(
            colors = listOf(
                appearance.accent.copy(alpha = 0.30f),
                appearance.accent.copy(alpha = 0.18f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.09f),
                Color.White.copy(alpha = 0.03f)
            )
        )
    }
    val borderColor = if (active) appearance.accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f)
    val contentColor = if (active) appearance.onContainer else TextSecondary

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(pillShape)
            .background(bgBrush)
            .border(1.dp, borderColor, pillShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = appearance.accent),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = contentColor,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 12.sp
                ),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun GlassUtilityChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val shape = RoundedCornerShape(50.dp)
    val bgColor = if (active) activeColor.copy(alpha = 0.18f) else Color(0xFF1A202E).copy(alpha = 0.56f)
    val borderColor = if (active) activeColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.13f)
    val fgColor = if (active) activeColor else TextSecondary

    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .background(bgColor)
            .border(1.dp, borderColor, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true, color = activeColor),
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = fgColor,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
            shape = RoundedCornerShape(22.dp),
            color = SlateSurface.copy(alpha = 0.80f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(158.dp)
            ) {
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
                        text = if (activeModelName != null) "Where would you like to begin?" else "Zero-OOM On-Device Engine",
                        style = MaterialTheme.typography.titleLarge.copy(color = TextPrimary)
                    )
                    Text(
                        text = "mmap smart loading · ${engineConfig.kvCacheType.label} KV · ${if (engineConfig.autoScrollEnabled) "Auto-scroll ON" else "Manual scroll"}",
                        style = MaterialTheme.typography.labelMedium.copy(color = MintPrimary)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SlateSurface.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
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
                        style = MaterialTheme.typography.labelMedium.copy(color = TextPrimary),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MintContainer
                ) {
                    Text(
                        text = if (hardwareProfile.primaryAbi.contains("arm64")) "ARM64" else "x86_64",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = MintPrimary,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onGoToModels,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("empty_import_models_button"),
                shape = RoundedCornerShape(14.dp),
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
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("empty_engine_settings_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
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
    val appearance = LocalChatAppearance.current
    var copiedText by remember { mutableStateOf(false) }

    LaunchedEffect(copiedText) {
        if (copiedText) {
            delay(1500L)
            copiedText = false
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
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = 20.dp,
                        bottomEnd = 6.dp
                    ),
                    color = appearance.container.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, appearance.border),
                    modifier = Modifier.widthIn(max = 310.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = appearance.onContainer,
                                fontSize = (14f * appearance.fontScale).sp,
                                lineHeight = (21f * appearance.fontScale).sp
                            ),
                            softWrap = true,
                            overflow = TextOverflow.Clip,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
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
                        modifier = Modifier
                            .size(18.dp)
                            .padding(top = 2.dp)
                    )
                    MarkdownText(
                        markdown = message.content,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        else -> {
            val parsed = remember(message.content, isStreaming) {
                parseAssistantMessage(message.content, isStreaming)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Separate DeepSeek-style Thinking Box with its own Copy button
                if (parsed.thinkingText.isNotEmpty()) {
                    ThinkingBlockCard(
                        thinkingText = parsed.thinkingText,
                        isStreamingThinking = parsed.isThinkingInProgress,
                        initiallyExpanded = true
                    )
                }

                // Separate Answer Box (Markdown prose + separate Code Block cards each with own Copy)
                if (parsed.answerMarkdown.isNotEmpty() || (parsed.thinkingText.isEmpty() && isStreaming)) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SlateSurface.copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 4.dp)
                        ) {
                            if (parsed.answerMarkdown.isEmpty() && isStreaming) {
                                Text(
                                    text = "Thinking… ▍",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = appearance.accent,
                                        fontSize = (14f * appearance.fontScale).sp,
                                        lineHeight = (21f * appearance.fontScale).sp
                                    )
                                )
                            } else {
                                MarkdownText(
                                    markdown = parsed.answerMarkdown,
                                    isStreaming = isStreaming && !parsed.isThinkingInProgress
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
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
                                    ),
                                    maxLines = 1
                                )

                                // Dedicated Copy Text button (copies ONLY answer text, separate from Thinking & Code)
                                val copyPayload = parsed.plainAnswerText.ifBlank { parsed.answerMarkdown }
                                if (copyPayload.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = ripple(bounded = true, color = MintPrimary),
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(copyPayload))
                                                    copiedText = true
                                                }
                                            )
                                            .padding(horizontal = 8.dp, vertical = 6.dp)
                                            .testTag("copy_message_${message.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (copiedText) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                                contentDescription = if (copiedText) "Copied text" else "Copy answer text",
                                                tint = if (copiedText) MintPrimary else TextSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = if (copiedText) {
                                                    "Copied"
                                                } else if (parsed.hasCodeBlocks) {
                                                    "Copy text"
                                                } else {
                                                    "Copy"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = if (copiedText) MintPrimary else TextSecondary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
