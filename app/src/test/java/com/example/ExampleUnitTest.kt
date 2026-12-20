package com.example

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
}
