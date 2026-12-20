package com.example

import com.example.data.model.GgufMetadata
import com.example.data.model.KvCacheType
import com.example.data.model.ModelCapabilities
import com.example.ui.components.parseAssistantMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun parseClosedThinkAndCodeBlocksSeparately() {
    val raw = """
      <think>
      Let's analyze the time complexity carefully.
      </think>
      Here is a clean Kotlin helper:
      ```kotlin
      fun greet(name: String) = "Hi ${'$'}name"
      ```
      It runs in O(1) time.
    """.trimIndent()

    val parsed = parseAssistantMessage(raw, isStreaming = false)
    assertFalse(parsed.isThinkingInProgress)
    assertEquals("Let's analyze the time complexity carefully.", parsed.thinkingText)
    assertTrue(parsed.hasCodeBlocks)
    assertTrue(parsed.answerMarkdown.contains("```kotlin"))
    assertFalse(parsed.plainAnswerText.contains("```"))
    assertFalse(parsed.plainAnswerText.contains("fun greet"))
    assertTrue(parsed.plainAnswerText.contains("Here is a clean Kotlin helper:"))
    assertTrue(parsed.plainAnswerText.contains("It runs in O(1) time."))
  }

  @Test
  fun parseLiveUnclosedThinkWhileStreaming() {
    val raw = "<think>Checking edge cases for empty input"
    val parsed = parseAssistantMessage(raw, isStreaming = true)
    assertTrue(parsed.isThinkingInProgress)
    assertEquals("Checking edge cases for empty input", parsed.thinkingText)
    assertEquals("", parsed.answerMarkdown)
  }

  @Test
  fun attachmentButtonStrictlyDisabledUnlessVerifiedEndToEnd() {
    // No model loaded
    assertFalse(ModelCapabilities().canAttachAnyMedia)

    // Loaded but still probing
    assertFalse(
      ModelCapabilities(isModelLoaded = true, isProbed = false, supportsImage = true).canAttachAnyMedia
    )

    // Text-only probed model
    assertFalse(
      ModelCapabilities(isModelLoaded = true, isProbed = true, supportsText = true).canAttachAnyMedia
    )

    // Vision model without runtime multimodal API
    val blockedVision = ModelCapabilities(
      isModelLoaded = true,
      isProbed = true,
      supportsText = true,
      modelDeclaresVision = true,
      runtimeSupportsMultimodal = false,
      supportsImage = false
    )
    assertFalse(blockedVision.canAttachAnyMedia)
    assertTrue(blockedVision.disabledAttachmentReason.contains("multimodal", ignoreCase = true))

    // Verified end-to-end vision support
    assertTrue(
      ModelCapabilities(
        isModelLoaded = true,
        isProbed = true,
        supportsText = true,
        modelDeclaresVision = true,
        runtimeSupportsMultimodal = true,
        supportsImage = true
      ).canAttachAnyMedia
    )
  }

  @Test
  fun kvCacheQuantizationReducesEstimatedRam() {
    val meta = GgufMetadata(
      modelName = "Test-7B",
      architecture = "llama",
      quantization = "Q4_K_M",
      ggufVersion = 3,
      tensorCount = 291,
      contextLength = 8192,
      blockCount = 32,
      embeddingLength = 4096,
      headCount = 32,
      headCountKv = 8,
      fileSizeBytes = 4L * 1024 * 1024 * 1024
    )
    val f16 = meta.estimateKvCacheMb(4096, KvCacheType.F16)
    val q8 = meta.estimateKvCacheMb(4096, KvCacheType.Q8_0)
    val q4 = meta.estimateKvCacheMb(4096, KvCacheType.Q4_0)
    assertTrue("Expected Q8_0 < F16", q8 < f16 * 0.55)
    assertTrue("Expected Q4_0 < Q8_0", q4 < q8 * 0.56)
    assertTrue("Expected Q4_0 < 30% of F16", q4 < f16 * 0.30)
  }
}
