package com.example.engine

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.model.EngineConfig
import com.example.data.model.HardwareProfile
import com.example.data.model.KvCacheType
import com.example.data.model.RamPressure
import com.example.data.model.RamTelemetry
import java.io.File

/**
 * Inspects real device RAM, CPU topology (big.LITTLE max frequencies), and Vulkan capability
 * to compute safe zero-OOM default parameters for llama.cpp.
 */
class HardwareProfiler(private val context: Context) {

    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager

    fun captureProfile(): HardwareProfile {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val totalRamMb = memInfo.totalMem / (1024L * 1024L)
        val availableRamMb = memInfo.availMem / (1024L * 1024L)

        val topology = detectCpuTopology()
        val vulkanSupported = detectVulkanSupport()
        val socName = resolveSocName()
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown"

        val (tier, config) = buildRecommendedConfig(
            totalRamMb = totalRamMb,
            perfCores = topology.performanceCores,
            totalCores = topology.totalCores,
            vulkanSupported = vulkanSupported
        )

        return HardwareProfile(
            totalRamMb = totalRamMb,
            availableRamMb = availableRamMb,
            totalCpuCores = topology.totalCores,
            performanceCores = topology.performanceCores,
            efficiencyCores = topology.efficiencyCores,
            maxCpuFreqMhz = topology.maxFreqMhz,
            socName = socName,
            primaryAbi = primaryAbi,
            vulkanSupported = vulkanSupported,
            recommendedConfig = config,
            profileTier = tier
        )
    }

    fun sampleRamTelemetry(criticalMarginMb: Int): RamTelemetry {
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val totalMb = memInfo.totalMem / (1024L * 1024L)
        val freeMb = memInfo.availMem / (1024L * 1024L)
        val usedMb = (totalMb - freeMb).coerceAtLeast(0L)
        val effectiveCritical = criticalMarginMb.toLong()
            .coerceAtLeast(memInfo.threshold / (1024L * 1024L))
            .coerceAtMost((totalMb * 0.25).toLong().coerceAtLeast(256L))

        val pressure = when {
            memInfo.lowMemory || freeMb <= effectiveCritical -> RamPressure.CRITICAL
            freeMb <= effectiveCritical * 1.65 -> RamPressure.ELEVATED
            else -> RamPressure.NORMAL
        }

        return RamTelemetry(
            usedMb = usedMb,
            freeMb = freeMb,
            totalMb = totalMb,
            criticalThresholdMb = effectiveCritical,
            isLowMemoryFlag = memInfo.lowMemory,
            pressure = pressure
        )
    }

    private data class CpuTopology(
        val totalCores: Int,
        val performanceCores: Int,
        val efficiencyCores: Int,
        val maxFreqMhz: Int
    )

    private fun detectCpuTopology(): CpuTopology {
        val totalCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val maxFreqs = mutableListOf<Long>()

        for (cpuIdx in 0 until totalCores) {
            val freqFile = File("/sys/devices/system/cpu/cpu$cpuIdx/cpufreq/cpuinfo_max_freq")
            val freqKhz = runCatching {
                if (freqFile.exists()) freqFile.readText().trim().toLong() else -1L
            }.getOrDefault(-1L)
            if (freqKhz > 0L) {
                maxFreqs.add(freqKhz)
            }
        }

        if (maxFreqs.isEmpty()) {
            val fallbackPerf = (totalCores / 2).coerceIn(2, 4).coerceAtMost(totalCores)
            return CpuTopology(
                totalCores = totalCores,
                performanceCores = fallbackPerf,
                efficiencyCores = (totalCores - fallbackPerf).coerceAtLeast(0),
                maxFreqMhz = 0
            )
        }

        val highest = maxFreqs.maxOrNull() ?: 0L
        val lowest = maxFreqs.minOrNull() ?: highest
        val maxMhz = (highest / 1000L).toInt()

        // Cores within 80% of peak frequency are classified as performance/prime (big) cores
        val perfCount = if (highest - lowest < 150_000L) {
            // Homogeneous cluster (e.g., emulators or older SoCs)
            (totalCores / 2).coerceAtLeast(2).coerceAtMost(totalCores)
        } else {
            val threshold = (highest * 0.78).toLong()
            maxFreqs.count { it >= threshold }.coerceIn(1, totalCores)
        }

        return CpuTopology(
            totalCores = totalCores,
            performanceCores = perfCount,
            efficiencyCores = (totalCores - perfCount).coerceAtLeast(0),
            maxFreqMhz = maxMhz
        )
    }

    private fun detectVulkanSupport(): Boolean {
        val pm = context.packageManager
        return pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_VERSION) ||
            pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
    }

    private fun resolveSocName(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val soc = Build.SOC_MODEL.orEmpty()
            if (soc.isNotBlank() && !soc.equals("unknown", ignoreCase = true)) {
                soc
            } else {
                Build.HARDWARE.orEmpty().ifBlank { Build.BOARD }
            }
        } else {
            Build.HARDWARE.orEmpty().ifBlank { Build.BOARD }
        }
    }

    private fun buildRecommendedConfig(
        totalRamMb: Long,
        perfCores: Int,
        totalCores: Int,
        vulkanSupported: Boolean
    ): Pair<String, EngineConfig> {
        val genThreads = perfCores.coerceIn(2, 6)
        val batchThreads = totalCores.coerceIn(genThreads, 8)
        val defaultGpuLayers = if (vulkanSupported && totalRamMb >= 6144L) 8 else 0

        return when {
            totalRamMb >= 10_500L -> "Flagship (12GB+)" to EngineConfig(
                contextSize = 4096,
                batchSize = 512,
                cpuThreads = genThreads,
                cpuThreadsBatch = batchThreads,
                gpuLayers = if (vulkanSupported) 16 else 0,
                kvCacheType = KvCacheType.Q8_0,
                flashAttention = true,
                criticalRamMarginMb = 768
            )
            totalRamMb >= 7_000L -> "Performance (8GB)" to EngineConfig(
                contextSize = 2048,
                batchSize = 256,
                cpuThreads = genThreads,
                cpuThreadsBatch = batchThreads,
                gpuLayers = defaultGpuLayers,
                kvCacheType = KvCacheType.Q8_0,
                flashAttention = true,
                criticalRamMarginMb = 640
            )
            totalRamMb >= 5_000L -> "Balanced (6GB)" to EngineConfig(
                contextSize = 2048,
                batchSize = 192,
                cpuThreads = genThreads.coerceAtMost(4),
                cpuThreadsBatch = batchThreads.coerceAtMost(6),
                gpuLayers = 0,
                kvCacheType = KvCacheType.Q4_0,
                flashAttention = true,
                criticalRamMarginMb = 512
            )
            else -> "Low-RAM Safe (<5GB)" to EngineConfig(
                contextSize = 1024,
                batchSize = 128,
                cpuThreads = genThreads.coerceAtMost(3),
                cpuThreadsBatch = batchThreads.coerceAtMost(4),
                gpuLayers = 0,
                kvCacheType = KvCacheType.Q4_0,
                flashAttention = true,
                criticalRamMarginMb = 384
            )
        }
    }
}
