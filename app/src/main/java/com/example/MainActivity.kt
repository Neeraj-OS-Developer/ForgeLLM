package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AppScreen
import com.example.ui.MainViewModel
import com.example.ui.components.ChatHistoryDrawerSheet
import com.example.ui.components.LiveTelemetryBar
import com.example.ui.components.ModelSelectorDialog
import com.example.ui.components.PromptTemplateDrawerSheet
import com.example.ui.components.SystemPromptSettingsDialog
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ModelManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.CoralCritical
import com.example.ui.theme.ForgeLlmTheme
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintPrimary
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoidBlack
import com.example.ui.theme.resolveChatAppearance
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as ForgeLlmApp
        MainViewModel.Factory(app, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            val configForTheme by viewModel.engineConfig.collectAsStateWithLifecycle()
            val chatAppearance = remember(
                configForTheme.bubbleAccentPreset,
                configForTheme.customBubbleAccentHex,
                configForTheme.fontScale
            ) {
                resolveChatAppearance(configForTheme)
            }
            ForgeLlmTheme(chatAppearance = chatAppearance) {
                ForgeLlmRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun ForgeLlmRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val templateDrawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }
    var showModelSelector by remember { mutableStateOf(false) }
    var showPromptSettings by remember { mutableStateOf(false) }

    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val searchedConversations by viewModel.searchedConversations.collectAsStateWithLifecycle()
    val historySearchQuery by viewModel.historySearchQuery.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeMessages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val promptTemplates by viewModel.promptTemplates.collectAsStateWithLifecycle()
    val storageSummary by viewModel.storageSummary.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val engineStatus by viewModel.engineStatus.collectAsStateWithLifecycle()
    val engineConfig by viewModel.engineConfig.collectAsStateWithLifecycle()
    val ramTelemetry by viewModel.ramTelemetry.collectAsStateWithLifecycle()
    val bannerMessage by viewModel.bannerMessage.collectAsStateWithLifecycle()

    // Request POST_NOTIFICATIONS cleanly on Android 13+ so Foreground Service notification displays
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Gracefully continue regardless of choice */ }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(bannerMessage?.id) {
        bannerMessage?.let { msg ->
            snackbarHostState.showSnackbar(
                message = msg.text,
                duration = if (msg.isError) SnackbarDuration.Long else SnackbarDuration.Short
            )
            viewModel.dismissBanner()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        drawerContent = {
            ChatHistoryDrawerSheet(
                conversations = searchedConversations,
                searchQuery = historySearchQuery,
                activeConversationId = activeConversationId,
                onSearchQueryChange = viewModel::updateHistorySearchQuery,
                onNewChat = {
                    viewModel.startNewChat()
                    viewModel.navigateTo(AppScreen.CHAT)
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = { conv ->
                    viewModel.selectConversation(conv)
                    scope.launch { drawerState.close() }
                },
                onDeleteConversation = { id ->
                    viewModel.deleteConversation(id)
                }
            )
        }
    ) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            ModalNavigationDrawer(
                drawerState = templateDrawerState,
                scrimColor = Color.Black.copy(alpha = 0.65f),
                drawerContent = {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        PromptTemplateDrawerSheet(
                            templates = promptTemplates,
                            activeSystemPrompt = engineConfig.systemPrompt,
                            onInsertTemplate = { template ->
                                viewModel.applyPromptTemplate(template)
                                scope.launch { templateDrawerState.close() }
                            },
                            onSaveTemplate = { id, title, badge, prompt, applyNow ->
                                viewModel.savePromptTemplate(id, title, badge, prompt, applyNow)
                            },
                            onDeleteTemplate = { template ->
                                viewModel.deletePromptTemplate(template)
                            },
                            onCloseDrawer = {
                                scope.launch { templateDrawerState.close() }
                            }
                        )
                    }
                }
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = VoidBlack,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (useRail) 12.dp else 4.dp)
                    ) { data ->
                        val isErr = bannerMessage?.isError == true
                        Snackbar(
                            snackbarData = data,
                            containerColor = if (isErr) CoralContainer else SlateSurface,
                            contentColor = if (isErr) CoralCritical else TextPrimary
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        Column(modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)) {
                            HorizontalDivider(color = HairlineBorder, thickness = 1.dp)
                            NavigationBar(
                                containerColor = SlateSurface,
                                tonalElevation = 0.dp
                            ) {
                                AppScreen.entries.forEach { screen ->
                                    val selected = currentScreen == screen
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateTo(screen) },
                                        modifier = Modifier.testTag("nav_${screen.name.lowercase()}"),
                                        icon = {
                                            Icon(
                                                imageVector = navIcon(screen, selected),
                                                contentDescription = screen.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = screen.label,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MintPrimary,
                                            selectedTextColor = MintPrimary,
                                            indicatorColor = MintContainer,
                                            unselectedIconColor = TextMuted,
                                            unselectedTextColor = TextMuted
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = SlateSurface,
                            modifier = Modifier
                                .windowInsetsPadding(WindowInsets.statusBars)
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            AppScreen.entries.forEach { screen ->
                                val selected = currentScreen == screen
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.navigateTo(screen) },
                                    modifier = Modifier.testTag("rail_${screen.name.lowercase()}"),
                                    icon = {
                                        Icon(
                                            imageVector = navIcon(screen, selected),
                                            contentDescription = screen.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = screen.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = MintPrimary,
                                        selectedTextColor = MintPrimary,
                                        indicatorColor = MintContainer,
                                        unselectedIconColor = TextMuted,
                                        unselectedTextColor = TextMuted
                                    )
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .windowInsetsPadding(WindowInsets.statusBars)
                    ) {
                        LiveTelemetryBar(
                            engineStatus = engineStatus,
                            ramTelemetry = ramTelemetry,
                            onOpenDrawer = {
                                scope.launch { drawerState.open() }
                            },
                            onOpenModelSelector = {
                                showModelSelector = true
                            },
                            onOpenTemplateLibrary = {
                                scope.launch { templateDrawerState.open() }
                            }
                        )

                        Box(modifier = Modifier.weight(1f)) {
                            Crossfade(targetState = currentScreen, label = "screenFade") { screen ->
                                when (screen) {
                                    AppScreen.CHAT -> ChatScreen(
                                        messages = activeMessages,
                                        promptTemplates = promptTemplates,
                                        engineStatus = engineStatus,
                                        engineConfig = engineConfig,
                                        hardwareProfile = viewModel.hardwareProfile,
                                        onSendMessage = viewModel::sendMessage,
                                        onStopGeneration = viewModel::stopGeneration,
                                        onNewChat = viewModel::startNewChat,
                                        onToggleAutoScroll = viewModel::toggleAutoScroll,
                                        onToggleThinkMode = viewModel::toggleThinkMode,
                                        onToggleResearchMode = viewModel::toggleResearchMode,
                                        onOpenTemplateLibrary = {
                                            showPromptSettings = true
                                        },
                                        onGoToModels = { viewModel.navigateTo(AppScreen.MODELS) },
                                        onGoToSettings = { viewModel.navigateTo(AppScreen.SETTINGS) }
                                    )
                                    AppScreen.MODELS -> ModelManagerScreen(
                                        models = models,
                                        engineStatus = engineStatus,
                                        engineConfig = engineConfig,
                                        ramTelemetry = ramTelemetry,
                                        storageSummary = storageSummary,
                                        importProgress = importProgress,
                                        onImportUri = viewModel::importModelFromUri,
                                        onCancelImport = viewModel::cancelImport,
                                        onLoadModel = viewModel::loadModel,
                                        onUnloadModel = viewModel::unloadModel,
                                        onKvCacheTypeChange = viewModel::updateKvCacheType,
                                        onAutoCompressChange = viewModel::updateAutoCompressOnLoad,
                                        onRerunCapabilityProbe = viewModel::rerunCapabilityProbe,
                                        onDeleteModel = viewModel::deleteModel,
                                        onBack = { viewModel.navigateTo(AppScreen.CHAT) }
                                    )
                                    AppScreen.SETTINGS -> SettingsScreen(
                                        config = engineConfig,
                                        hardwareProfile = viewModel.hardwareProfile,
                                        ramTelemetry = ramTelemetry,
                                        engineStatus = engineStatus,
                                        onContextSizeChange = viewModel::updateContextSize,
                                        onBatchSizeChange = viewModel::updateBatchSize,
                                        onCpuThreadsChange = viewModel::updateCpuThreads,
                                        onGpuLayersChange = viewModel::updateGpuLayers,
                                        onKvCacheTypeChange = viewModel::updateKvCacheType,
                                        onAutoCompressChange = viewModel::updateAutoCompressOnLoad,
                                        onFlashAttentionChange = viewModel::updateFlashAttention,
                                        onTemperatureChange = viewModel::updateTemperature,
                                        onTopPChange = viewModel::updateTopP,
                                        onTopKChange = viewModel::updateTopK,
                                        onCriticalRamMarginChange = viewModel::updateCriticalRamMargin,
                                        onBubbleAccentPresetChange = viewModel::updateBubbleAccentPreset,
                                        onCustomBubbleAccentHexChange = viewModel::updateCustomBubbleAccentHex,
                                        onFontScaleChange = viewModel::updateFontScale,
                                        onResetAppearance = viewModel::resetAppearanceSettings,
                                        onResetRecommended = viewModel::resetToRecommendedSettings,
                                        onBack = { viewModel.navigateTo(AppScreen.CHAT) }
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

    if (showModelSelector) {
        ModelSelectorDialog(
            models = models,
            engineStatus = engineStatus,
            engineConfig = engineConfig,
            ramTelemetry = ramTelemetry,
            onSelectModel = viewModel::loadModel,
            onUnloadModel = viewModel::unloadModel,
            onKvCacheTypeChange = viewModel::updateKvCacheType,
            onManageModels = { viewModel.navigateTo(AppScreen.MODELS) },
            onDismiss = { showModelSelector = false }
        )
    }

    if (showPromptSettings) {
        SystemPromptSettingsDialog(
            engineConfig = engineConfig,
            promptTemplates = promptTemplates,
            onApply = viewModel::updateSystemPromptSettings,
            onOpenTemplateLibrary = {
                scope.launch { templateDrawerState.open() }
            },
            onDismiss = { showPromptSettings = false }
        )
    }
}

private fun navIcon(screen: AppScreen, selected: Boolean) = when (screen) {
    AppScreen.CHAT -> if (selected) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline
    AppScreen.MODELS -> if (selected) Icons.Filled.Memory else Icons.Outlined.Memory
    AppScreen.SETTINGS -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
}
