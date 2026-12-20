package com.example

import com.example.ai.ActionTypes
import com.example.ai.LocalNluEngine
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.model.DetectedLanguage
import com.example.data.model.MemoryCategory
import com.example.data.model.TaskDomain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalNluEngineTest {

  private val engine = LocalNluEngine()

  @Test
  fun `compound thanglish command splits into calendar whatsapp and gmail steps`() {
    val prompt = "Tomorrow 10 AM meeting schedule pannu. Karthik-ku WhatsApp message send pannu. Meeting details Gmail-la send pannu."
    val plan = engine.plan(prompt)

    assertEquals(DetectedLanguage.THANGLISH, plan.detectedLanguage)
    assertEquals(3, plan.steps.size)

    assertEquals(TaskDomain.CALENDAR, plan.steps[0].domain)
    assertEquals(ActionTypes.CALENDAR_CREATE, plan.steps[0].actionType)
    assertFalse(plan.steps[0].isSensitive)

    assertEquals(TaskDomain.WHATSAPP, plan.steps[1].domain)
    assertEquals(ActionTypes.WHATSAPP_SEND, plan.steps[1].actionType)
    assertEquals("Karthik", plan.steps[1].targetDisplay)
    assertTrue(plan.steps[1].isSensitive)

    assertEquals(TaskDomain.GMAIL, plan.steps[2].domain)
    assertEquals(ActionTypes.GMAIL_COMPOSE, plan.steps[2].actionType)
    assertEquals("Karthik", plan.steps[2].targetDisplay)
    assertTrue(plan.steps[2].isSensitive)
  }

  @Test
  fun `tamil script input is detected and planned accurately`() {
    val prompt = "நாளைக்கு காலை 9 மணிக்கு அலாரம் வை"
    val plan = engine.plan(prompt)

    assertEquals(DetectedLanguage.TAMIL, plan.detectedLanguage)
    assertEquals(1, plan.steps.size)
    assertEquals(ActionTypes.SYSTEM_SET_ALARM, plan.steps[0].actionType)
  }

  @Test
  fun `contact alias in local memory resolves target name`() {
    val memories = listOf(
      MemoryItemEntity(
        id = 1L,
        category = MemoryCategory.CONTACT_ALIAS.name,
        memoryKey = "Anna",
        memoryValue = "Karthik"
      )
    )
    val plan = engine.plan("Anna-ku call pannu", memories = memories)

    assertEquals(1, plan.steps.size)
    assertEquals(ActionTypes.CALL_MAKE, plan.steps[0].actionType)
    assertEquals("Karthik", plan.steps[0].targetDisplay)
    assertTrue(plan.steps[0].isSensitive)
  }

  @Test
  fun `remember instruction and direct personal statement extract local memory fact`() {
    val plan = engine.plan("Remember that my office is in Chennai")
    assertEquals(DetectedLanguage.ENGLISH, plan.detectedLanguage)
    assertEquals(1, plan.steps.size)
    assertEquals(ActionTypes.MEMORY_SAVE, plan.steps[0].actionType)
    assertEquals("office" to "Chennai", plan.extractedMemoryFact)

    val directPlan = engine.plan("My office is in Chennai")
    assertEquals(1, directPlan.steps.size)
    assertEquals(ActionTypes.MEMORY_SAVE, directPlan.steps[0].actionType)
    assertEquals("office" to "Chennai", directPlan.extractedMemoryFact)
  }

  @Test
  fun `memory recall answers from persisted facts and recent conversation history`() {
    val memories = listOf(
      MemoryItemEntity(
        id = 1L,
        category = MemoryCategory.FACT.name,
        memoryKey = "office",
        memoryValue = "Chennai"
      )
    )
    val recentMessages = listOf(
      ConversationEntity(
        id = 10L,
        isFromUser = true,
        text = "Schedule team standup tomorrow",
        detectedLanguage = DetectedLanguage.ENGLISH.name
      )
    )

    val specificRecall = engine.plan(
      rawInput = "What is my office?",
      memories = memories,
      recentMessages = recentMessages,
      userName = "Rohith"
    )
    assertTrue(specificRecall.steps.isEmpty())
    assertTrue(specificRecall.assistantReply.contains("Chennai"))

    val overviewRecall = engine.plan(
      rawInput = "What do you remember?",
      memories = memories,
      recentMessages = recentMessages,
      userName = "Rohith"
    )
    assertTrue(overviewRecall.assistantReply.contains("Chennai"))
    assertTrue(overviewRecall.assistantReply.contains("Schedule team standup tomorrow"))
  }

  @Test
  fun `ai outgoing call extracts spoken script`() {
    val plan = engine.plan("Call Karthik and tell him meeting is at 10 AM")
    assertEquals(1, plan.steps.size)
    assertEquals(ActionTypes.CALL_MAKE, plan.steps[0].actionType)
    assertEquals("Karthik", plan.steps[0].targetDisplay)
    assertTrue(plan.steps[0].messageBody.contains("meeting is at 10 AM"))
  }

  @Test
  fun `web search marks requiresInternet true`() {
    val plan = engine.plan("Search latest 5G phone prices")
    assertTrue(plan.requiresInternet)
    assertEquals(TaskDomain.WEB_AGENT, plan.steps.first().domain)
  }

  @Test
  fun `personalized userName is included in greeting and multi-step replies`() {
    val enPlan = engine.plan("Hello", userName = "Rohith")
    assertTrue(enPlan.assistantReply.contains("Rohith"))

    val taPlan = engine.plan("வணக்கம்", userName = "ரோஹித்")
    assertTrue(taPlan.assistantReply.contains("ரோஹித்"))

    val tgPlan = engine.plan("Karthik-ku call pannu", userName = "Rohith")
    assertTrue(tgPlan.assistantReply.contains("Rohith"))
  }
}
