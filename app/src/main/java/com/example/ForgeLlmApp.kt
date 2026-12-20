package com.example

import android.app.Application
import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.model.HardwareProfile
import com.example.data.repository.ChatRepository
import com.example.data.repository.ModelRepository
import com.example.data.repository.PromptTemplateRepository
import com.example.data.repository.SettingsRepository
import com.example.engine.HardwareProfiler
import com.example.engine.LlamaBridge
import com.example.engine.MemoryGuard
import com.example.engine.ModelStorageManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.getInstance(appContext) }
    val hardwareProfiler: HardwareProfiler by lazy { HardwareProfiler(appContext) }
    val initialHardwareProfile: HardwareProfile by lazy { hardwareProfiler.captureProfile() }
    val memoryGuard: MemoryGuard by lazy { MemoryGuard(hardwareProfiler) }
    val storageManager: ModelStorageManager by lazy { ModelStorageManager(appContext) }
    val llamaBridge: LlamaBridge by lazy { LlamaBridge(appContext) }

    val chatRepository: ChatRepository by lazy { ChatRepository(database.chatDao()) }
    val modelRepository: ModelRepository by lazy { ModelRepository(database.modelDao()) }
    val promptTemplateRepository: PromptTemplateRepository by lazy {
        PromptTemplateRepository(database.promptTemplateDao())
    }
    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(appContext, initialHardwareProfile)
    }
}

class ForgeLlmApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        container.llamaBridge.shutdown()
        super.onTerminate()
    }
}
