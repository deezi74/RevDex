package com.deezi.revdex.core

import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.NotFoundException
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
import java.io.IOException
import java.util.Base64

/**
 * Optional cloud identification from a photo, with the user's own API key.
 * The photo goes only to the provider the user picks.
 *
 * Providers retire model names over time, so a lookup never depends on one name: if the
 * provider says the model is gone, the app asks the provider which models this key can use,
 * picks the best current one, and reports it back so it can be remembered.
 */
object AiIdentify {
    enum class Provider(val label: String, val defaultModel: String, val keyHint: String, val fallbacks: List<String>) {
        CLAUDE("Claude (Anthropic)", "claude-opus-5-5", "Key from console.anthropic.com",
            listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5")),
        OPENAI("OpenAI", "gpt-5-mini", "Key from platform.openai.com",
            listOf("gpt-5-mini", "gpt-5", "gpt-4.1-mini", "gpt-4o-mini")),
        GEMINI("Google Gemini (free tier)", "gemini-3.5-flash-lite", "Free key from aistudio.google.com, no card needed",
            listOf("gemini-3.5-flash-lite", "gemini-flash-lite-latest", "gemini-3.6-flash", "gemini-flash-latest", "gemini-3.8-flash")),
    }

    /** Names that were defaults in earlier builds and are known to be shut down; ignored if still saved. */
    val RETIRED = setOf("gemini-2.0-flash", "gemini-2.0-flash-lite", "gemini-1.5-flash", "gemini-1.5-pro", "gemini-pro-vision")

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
        /** The AI model that answered (may differ from the one asked for, after a fallback). */
        val modelUsed: String? = null,
    ) {
        val yearText: String? get() = when {
            yearFrom == null -> null
            yearTo == null || yearTo == yearFrom -> yearFrom.toString()
            else -> "$yearFrom–$yearTo"
        }
    }

    /** A failure with a message written for the user. */
    class AiException(message: String) : Exception(message)

    const val PROMPT = """Identify the main vehicle in this photo, even if it is small or far away.
Reply with one JSON object and nothing else, using these keys:
{"is_vehicle": true|false, "type": string|null, "make": string|null, "model": string|null, "year_from": int|null, "year_to": int|null,
 "trim": string|null, "body": string|null, "color": string|null, "confidence": number 0-1, "notes": string|null}
"type" is the kind of vehicle in plain words (e.g. "Ambulance", "Pickup truck", "Sedan", "SUV").
For a work vehicle such as an ambulance, give the make and model of the chassis it is built on.
Give a year range for the generation you see. Use null for anything you can't tell, and set confidence honestly:
below 0.5 if you are guessing between models. "notes" is one short sentence on what you based it on."""

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun identify(jpeg: ByteArray, provider: Provider, apiKey: String, model: String?): Result {
        if (apiKey.isBlank()) throw AiException("Add an API key in Settings first.")
        val first = model?.trim()?.takeIf { it.isNotEmpty() && it !in RETIRED } ?: provider.defaultModel
        val tried = LinkedHashSet<String>()
        var queue = listOf(first)
        var discovered = false
        while (tried.size < 5) {
            val m = queue.firstOrNull { it !in tried } ?: break
            tried += m
            try {
                val text = when (provider) {
                    Provider.CLAUDE -> claude(jpeg, apiKey, m)
                    Provider.OPENAI -> openAi(jpeg, apiKey, m)
                    Provider.GEMINI -> gemini(jpeg, apiKey, m)
                }
                return parse(text).copy(modelUsed = m)
            } catch (e: Throwable) {
                if (!isModelMissing(e)) throw friendly(e, provider)
                if (!discovered) {
                    discovered = true
                    val live = runCatching { availableModels(provider, apiKey) }.getOrDefault(emptyList())
                    queue = live + provider.fallbacks
                }
            }
        }
        throw AiException("${provider.label} has no photo model this key can use right now (tried ${tried.joinToString()}). Type a current model name in Settings.")
    }

    // ---- model discovery -------------------------------------------------------------------

    /** Models this key can use, best first. */
    fun availableModels(provider: Provider, key: String): List<String> = when (provider) {
        Provider.GEMINI -> rankGemini(parseGeminiModels(
            Http.get("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200", headers = mapOf("x-goog-api-key" to key))))
        Provider.OPENAI -> rankOpenAi(parseOpenAiModels(
            Http.get("https://api.openai.com/v1/models", headers = mapOf("Authorization" to "Bearer $key"))))
        Provider.CLAUDE -> {
            val client = AnthropicOkHttpClient.builder().apiKey(key).build()
            try { rankClaude(client.models().list().data().map { it.id() }) } finally { client.close() }
        }
    }

    fun parseGeminiModels(body: String): List<String> =
        (json.parseToJsonElement(body).jsonObject["models"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val methods = (o["supportedGenerationMethods"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            if ("generateContent" !in methods) return@mapNotNull null
            (o["name"] as? JsonPrimitive)?.contentOrNull?.removePrefix("models/")
        }

    fun parseOpenAiModels(body: String): List<String> =
        (json.parseToJsonElement(body).jsonObject["data"] as? JsonArray).orEmpty()
            .mapNotNull { ((it as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull }

    private val EXCLUDE = Regex("image|tts|audio|live|embed|transcribe|realtime|search|thinking|vision-exp|robotics|computer|codex|nano-banana|veo|imagen")

    private fun version(id: String): Double =
        Regex("(\\d+(?:\\.\\d+)?)").find(id)?.value?.toDoubleOrNull() ?: 0.0

    /** Stable Flash-Lite, then stable Flash, newest version first; previews last. */
    fun rankGemini(ids: List<String>): List<String> = ids
        .filter { it.startsWith("gemini") && it.contains("flash") && !EXCLUDE.containsMatchIn(it) }
        .sortedWith(compareBy<String>(
            { if (it.contains("preview") || it.contains("exp")) 1 else 0 },
            { if (it.contains("lite")) 0 else 1 },
            { -version(it) },
            { it.length },
        ))

    /** Small current GPT models first (gpt-N-mini), then full ones. */
    fun rankOpenAi(ids: List<String>): List<String> = ids
        .filter { it.startsWith("gpt-") && !EXCLUDE.containsMatchIn(it) && !Regex("\\d{4}-\\d{2}-\\d{2}").containsMatchIn(it) }
        .filter { !it.contains("instruct") && !it.contains("3.5") }
        .sortedWith(compareBy<String>(
            { if (it.endsWith("-mini")) 0 else if (it.contains("nano")) 2 else 1 },
            { -version(it) },
            { it.length },
        ))

    /** Opus, then Sonnet, then Haiku; the API lists newest first within each. */
    fun rankClaude(ids: List<String>): List<String> {
        val tier = { id: String -> when { "opus" in id -> 0; "sonnet" in id -> 1; "haiku" in id -> 2; else -> 3 } }
        return ids.withIndex().sortedWith(compareBy({ tier(it.value) }, { it.index })).map { it.value }
    }

    // ---- errors ----------------------------------------------------------------------------

    fun isModelMissing(e: Throwable): Boolean = when (e) {
        is NotFoundException -> true
        is AnthropicServiceException -> e.statusCode() == 400 && e.message.orEmpty().contains("model", ignoreCase = true)
        is HttpError -> e.code == 404 || (e.code == 400 && Regex("(?i)model.*(not found|not supported|no longer|does not exist|unknown)|(not found|unknown|invalid).*model").containsMatchIn(e.body))
        else -> false
    }

    /** Turns any failure into one plain sentence; raw JSON never reaches the screen. */
    fun friendly(e: Throwable, p: Provider): AiException {
        if (e is AiException) return e
        val code = when (e) {
            is HttpError -> e.code
            is AnthropicServiceException -> e.statusCode()
            else -> null
        }
        val body = (e as? HttpError)?.body.orEmpty() + " " + (e.message ?: "")
        val msg = when {
            code == 400 && Regex("(?i)api[_ ]?key").containsMatchIn(body) -> "${p.label} says the API key isn't valid. Check it in Settings."
            code == 401 || code == 403 -> "${p.label} rejected the API key. Check it in Settings."
            code == 429 -> "${p.label} says you've hit its limit for now. Wait a minute and scan again."
            code == 402 || Regex("(?i)billing|credit balance|insufficient_quota").containsMatchIn(body) ->
                "${p.label} says this key has no credit left. Check billing, or switch to Gemini's free tier in Settings."
            code != null && code >= 500 -> "${p.label} is having trouble right now. Try again in a moment."
            code == 400 -> "${p.label} couldn't use this photo. Try again with the vehicle larger in the frame."
            e is AnthropicIoException || e is IOException -> "Couldn't reach ${p.label}. Check your internet connection."
            else -> "${p.label} lookup failed. Try again."
        }
        return AiException(msg)
    }

    // ---- providers -------------------------------------------------------------------------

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
            put("max_completion_tokens", 2000)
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
            ?.jsonPrimitive?.contentOrNull ?: throw AiException("OpenAI sent no answer. Try again.")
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
            ?: throw AiException("Gemini sent no answer for this photo. Try again.")
    }

    /** Pulls the first {...} object out of the reply and reads it leniently. */
    fun parse(text: String): Result {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) throw AiException("The AI's answer wasn't readable. Try again.")
        val o = runCatching { json.parseToJsonElement(text.substring(start, end + 1)).jsonObject }
            .getOrElse { throw AiException("The AI's answer wasn't readable. Try again.") }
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
