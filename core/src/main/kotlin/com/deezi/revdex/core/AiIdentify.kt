package com.deezi.revdex.core

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.beta.AnthropicBeta
import com.anthropic.models.beta.messages.BetaBase64ImageSource
import com.anthropic.models.beta.messages.BetaContentBlockParam
import com.anthropic.models.beta.messages.BetaImageBlockParam
import com.anthropic.models.beta.messages.BetaOutputConfig
import com.anthropic.models.beta.messages.BetaStopReason
import com.anthropic.models.beta.messages.MessageCreateParams
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Base64

/**
 * Optional cloud identification from a photo, with the user's own API key.
 * The photo goes only to the provider the user picks.
 */
object AiIdentify {
    enum class Provider(val label: String, val defaultModel: String, val keyHint: String) {
        CLAUDE("Claude (Anthropic)", "claude-opus-5-5", "Key from console.anthropic.com"),
        OPENAI("OpenAI", "gpt-4o-mini", "Key from platform.openai.com"),
        GEMINI("Google Gemini (free tier)", "gemini-3.5-flash-lite", "Free key from aistudio.google.com, no card needed"),
    }

    data class Result(
        val isVehicle: Boolean,
        /** Kind of vehicle, e.g. "Ambulance", "Pickup truck". */
        val type: String?,
        val make: String?,
        val model: String?,
        val yearFrom: Int?,
        val yearTo: Int?,
        val trim: String?,
        val body: String?,
        val color: String?,
        /** The model's own 0..1 estimate. */
        val confidence: Double,
        val notes: String?,
    ) {
        val yearText: String? get() = when {
            yearFrom == null -> null
            yearTo == null || yearTo == yearFrom -> yearFrom.toString()
            else -> "$yearFrom–$yearTo"
        }
    }

    class AiException(message: String) : Exception(message)

    const val PROMPT = """Identify the main vehicle in this photo.
Reply with one JSON object and nothing else, using these keys:
{"is_vehicle": true|false, "type": string|null, "make": string|null, "model": string|null, "year_from": int|null, "year_to": int|null,
 "trim": string|null, "body": string|null, "color": string|null, "confidence": number 0-1, "notes": string|null}
"type" is the kind of vehicle in plain words (e.g. "Ambulance", "Pickup truck", "Sedan", "SUV").
For a work vehicle such as an ambulance, give the make and model of the chassis it is built on.
Give a year range for the generation you see. Use null for anything you can't tell, and set confidence honestly:
below 0.5 if you are guessing between models. "notes" is one short sentence on what you based it on."""

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun identify(jpeg: ByteArray, provider: Provider, apiKey: String, model: String?): Result {
        require(apiKey.isNotBlank()) { "Add an API key in Settings first." }
        val m = model?.takeIf { it.isNotBlank() } ?: provider.defaultModel
        val text = when (provider) {
            Provider.CLAUDE -> claude(jpeg, apiKey, m)
            Provider.OPENAI -> openAi(jpeg, apiKey, m)
            Provider.GEMINI -> gemini(jpeg, apiKey, m)
        }
        return parse(text)
    }

    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    private fun claude(jpeg: ByteArray, key: String, model: String): String {
        val client = AnthropicOkHttpClient.builder().apiKey(key).build()
        try {
            val params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(4000L)
                .outputConfig(BetaOutputConfig.builder().effort(BetaOutputConfig.Effort.LOW).build())
                // Server-side fallback: if a safety check declines, the request is retried on a fallback model.
                .addBeta(AnthropicBeta.SERVER_SIDE_FALLBACK_2026_07_01)
                .fallbacksDefault()
                .addUserMessageOfContentBlockParams(
                    listOf(
                        BetaContentBlockParam.ofImage(
                            BetaImageBlockParam.builder().source(
                                BetaBase64ImageSource.builder()
                                    .mediaType(BetaBase64ImageSource.MediaType.IMAGE_JPEG)
                                    .data(b64(jpeg))
                                    .build()
                            ).build()
                        ),
                        BetaContentBlockParam.ofText(PROMPT),
                    )
                )
                .build()
            val msg = client.beta().messages().create(params)
            if (msg.stopReason().orElse(null) == BetaStopReason.REFUSAL) throw AiException("Claude declined to identify this photo.")
            return msg.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("\n")
        } finally {
            client.close()
        }
    }

    private fun openAi(jpeg: ByteArray, key: String, model: String): String {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 400)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject { put("type", "text"); put("text", PROMPT) })
                        add(buildJsonObject {
                            put("type", "image_url")
                            put("image_url", buildJsonObject { put("url", "data:image/jpeg;base64," + b64(jpeg)) })
                        })
                    })
                })
            })
        }
        val resp = Http.postJson("https://api.openai.com/v1/chat/completions", body.toString(), mapOf("Authorization" to "Bearer $key"))
        val root = json.parseToJsonElement(resp).jsonObject
        return root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")
            ?.jsonPrimitive?.contentOrNull ?: throw AiException("OpenAI sent no answer.")
    }

    private fun gemini(jpeg: ByteArray, key: String, model: String): String {
        val body = buildJsonObject {
            put("contents", buildJsonArray {
                add(buildJsonObject {
                    put("parts", buildJsonArray {
                        add(buildJsonObject { put("text", PROMPT) })
                        add(buildJsonObject {
                            put("inline_data", buildJsonObject { put("mime_type", "image/jpeg"); put("data", b64(jpeg)) })
                        })
                    })
                })
            })
        }
        val resp = Http.postJson(
            "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent",
            body.toString(), mapOf("x-goog-api-key" to key),
        )
        val root = json.parseToJsonElement(resp).jsonObject
        val parts = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts") as? JsonArray
        return parts?.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }?.joinToString("\n")
            ?: throw AiException("Gemini sent no answer.")
    }

    /** Pulls the first {...} object out of the reply and reads it leniently. */
    fun parse(text: String): Result {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("The AI reply wasn't in the expected format.")
        val o = json.parseToJsonElement(text.substring(start, end + 1)).jsonObject
        fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
        fun i(k: String) = s(k)?.filter { it.isDigit() }?.toIntOrNull()
        val conf = (o["confidence"] as? JsonPrimitive)?.doubleOrNull ?: 0.0
        return Result(
            isVehicle = s("is_vehicle")?.toBooleanStrictOrNull() ?: (s("make") != null),
            type = s("type"),
            make = s("make")?.let { Nhtsa.titleCase(it) },
            model = s("model"),
            yearFrom = i("year_from"),
            yearTo = i("year_to"),
            trim = s("trim"),
            body = s("body"),
            color = s("color"),
            confidence = conf.coerceIn(0.0, 1.0),
            notes = s("notes"),
        )
    }
}
