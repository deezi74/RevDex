package com.deezi.revdex.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiModelsTest {
    @Test fun geminiPicksStableFlashLite() {
        val body = """{"models":[
          {"name":"models/gemini-2.5-flash","supportedGenerationMethods":["generateContent"]},
          {"name":"models/gemini-3.8-flash","supportedGenerationMethods":["generateContent","countTokens"]},
          {"name":"models/gemini-3.5-flash-lite","supportedGenerationMethods":["generateContent"]},
          {"name":"models/gemini-3.9-flash-lite-preview","supportedGenerationMethods":["generateContent"]},
          {"name":"models/gemini-3.1-flash-image","supportedGenerationMethods":["generateContent"]},
          {"name":"models/text-embedding-004","supportedGenerationMethods":["embedContent"]}]}"""
        val ranked = AiIdentify.rankGemini(AiIdentify.parseGeminiModels(body))
        assertEquals(listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-2.5-flash", "gemini-3.9-flash-lite-preview"), ranked)
    }

    @Test fun openAiPrefersMini() {
        val ranked = AiIdentify.rankOpenAi(listOf("gpt-4o-mini", "gpt-5", "gpt-5-mini", "gpt-4o-realtime-preview", "gpt-5-mini-2025-08-07", "whisper-1", "gpt-3.5-turbo"))
        assertEquals("gpt-5-mini", ranked.first())
        assertFalse("whisper-1" in ranked)
    }

    @Test fun claudeOrder() = assertEquals(
        listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5"),
        AiIdentify.rankClaude(listOf("claude-haiku-5-5", "claude-opus-5-5", "claude-sonnet-5-5")),
    )

    @Test fun errorsArePlain() {
        val gone = HttpError(404, """{"error":{"code":404,"message":"This model models/gemini-2.0-flash is no longer available."}}""")
        assertTrue(AiIdentify.isModelMissing(gone))
        val badKey = HttpError(400, """{"error":{"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}""")
        assertFalse(AiIdentify.isModelMissing(badKey))
        val msg = AiIdentify.friendly(badKey, AiIdentify.Provider.GEMINI).message!!
        assertTrue(msg, msg.contains("API key") && !msg.contains("{"))
        assertTrue(AiIdentify.friendly(HttpError(429, "{}"), AiIdentify.Provider.GEMINI).message!!.contains("limit"))
    }
}
