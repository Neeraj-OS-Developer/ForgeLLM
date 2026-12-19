package com.example.engine

import com.example.data.model.RamPressure
import com.example.data.model.RamTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Real-time OOM Guard backed by ActivityManager.MemoryInfo.
 * Streams RAM telemetry to the UI and can instantly halt native token generation
 * if free RAM drops below the configured critical threshold.
 */
class MemoryGuard(
    private val profiler: HardwareProfiler
) {
    private val _telemetry = MutableStateFlow(profiler.sampleRamTelemetry(512))
    val telemetry: StateFlow<RamTelemetry> = _telemetry.asStateFlow()

    @Volatile
    private var criticalMarginMb: Int = 512

    @Volatile
    private var monitorJob: Job? = null

    fun setCriticalMarginMb(marginMb: Int) {
        criticalMarginMb = marginMb.coerceIn(256, 2048)
        _telemetry.value = profiler.sampleRamTelemetry(criticalMarginMb)
    }

    fun startMonitoring(scope: CoroutineScope, intervalMs: Long = 1000L) {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            while (isActive) {
                _telemetry.value = profiler.sampleRamTelemetry(criticalMarginMb)
                delay(intervalMs)
            }
        }
    }

    fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
    }

    fun refreshNow(): RamTelemetry {
        val sample = profiler.sampleRamTelemetry(criticalMarginMb)
        _telemetry.value = sample
        return sample
    }

    /**
     * Returns a non-null warning string when free RAM drops to the critical threshold,
     * signaling the inference loop to pause/abort safely before Android's LMK fires.
     */
    fun checkCriticalAbortReason(): String? {
        val current = profiler.sampleRamTelemetry(criticalMarginMb)
        _telemetry.value = current
        return if (current.pressure == RamPressure.CRITICAL) {
            "Memory Guard stopped generation: Free RAM dropped to ${current.freeMb} MB " +
                "(threshold ${current.criticalThresholdMb} MB). Try Q4_0 KV cache or a smaller context window."
        } else {
            null
        }
    }
}
