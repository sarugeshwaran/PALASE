package com.example.data

import android.util.Log
import com.example.model.AiSearchRecommendation
import com.example.model.RentalProperty
import com.example.model.SupportedLanguage
import com.example.model.TranslationResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "PalaseAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class PalaseAiService {

    private val recommendationSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "Helpful 1-2 sentence recommendation explaining top matches"),
            "recommendedIds" to Schema.array(
                items = Schema.string(),
                description = "Ordered list of matching property IDs from the provided list"
            ),
            "suggestedMaxBudget" to Schema.integer(description = "Parsed monthly rent budget in INR if mentioned", nullable = true),
            "suggestedBhk" to Schema.integer(description = "Parsed BHK count if mentioned", nullable = true),
            "alternativeNeighborhoodTip" to Schema.string(description = "Suggestion for expanding radius or nearby area if matches are scarce")
        ),
        optionalProperties = listOf("suggestedMaxBudget", "suggestedBhk")
    )

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "translatedText" to Schema.string(description = "Natural, polite translation in the target language"),
            "pronunciationHint" to Schema.string(description = "Short Latin-script phonetic reading guide for spoken clarity")
        )
    )

    private val assistantSystemInstruction = content {
        text(
            "You are PALASE AI, a helpful, concise smart house rental assistant. " +
                "Answer questions accurately using ONLY the disclosed property details provided in the prompt " +
                "(monthly rent, advance, maintenance, parking, water, facilities, availability). " +
                "If a detail is not disclosed, state that clearly and suggest confirming with the owner via Voice AI or Visit Scheduling. " +
                "Respond warmly in the user's preferred language."
        )
    }

    private fun createRecommendationModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = recommendationSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun createTranslationModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = translationSchema
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private fun createChatModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = assistantSystemInstruction,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = level }
            }
        )

    private val primaryRecommendModel by lazy {
        createRecommendationModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }
    private val fallbackRecommendModel by lazy {
        createRecommendationModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primaryTranslateModel by lazy {
        createTranslationModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }
    private val fallbackTranslateModel by lazy {
        createTranslationModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private val primaryChatModel by lazy {
        createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }
    private val fallbackChatModel by lazy {
        createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun recommendProperties(
        userQuery: String,
        properties: List<RentalProperty>,
        radiusKm: Long,
        preferredLanguage: SupportedLanguage
    ): Result<AiSearchRecommendation> {
        return try {
            val catalogSummary = properties.joinToString("\n") { p ->
                "- id=${p.id} | title=${p.title} | locality=${p.locality} | ${p.bhk}BHK | " +
                    "rent=₹${p.monthlyRent} | advance=₹${p.advanceAmount} | maint=₹${p.maintenanceMonthly} | " +
                    "furnishing=${p.furnishing} | facilities=${p.facilities.joinToString(",")}"
            }
            val prompt = """
                User search query (may be in English, Tamil, Hindi, etc.): "$userQuery"
                Current search radius: $radiusKm km
                Respond in: ${preferredLanguage.displayName}

                Available rental listings:
                $catalogSummary

                Rank the best matching property IDs and suggest any parsed budget/BHK or alternative neighborhood tip.
            """.trimIndent()

            val jsonString = runWithFallback(primaryRecommendModel, fallbackRecommendModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty recommendation."))
            }

            val obj = JSONObject(jsonString)
            val idsArray = obj.optJSONArray("recommendedIds")
            val ids = if (idsArray != null) {
                (0 until idsArray.length()).map { idsArray.getString(it) }
            } else {
                emptyList()
            }
            val budget = if (obj.has("suggestedMaxBudget") && !obj.isNull("suggestedMaxBudget")) {
                obj.optLong("suggestedMaxBudget")
            } else null
            val bhk = if (obj.has("suggestedBhk") && !obj.isNull("suggestedBhk")) {
                obj.optLong("suggestedBhk")
            } else null

            Result.success(
                AiSearchRecommendation(
                    summary = obj.optString("summary", "Here are the closest matching homes."),
                    recommendedIds = ids,
                    suggestedMaxBudget = budget,
                    suggestedBhk = bhk,
                    alternativeNeighborhoodTip = obj.optString(
                        "alternativeNeighborhoodTip",
                        "Try expanding your search radius to discover more homes nearby."
                    )
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI recommendation timed out", e)
            Result.failure(Exception("AI recommendation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI recommendation failed", e)
            Result.failure(e)
        }
    }

    suspend fun translateMessage(
        text: String,
        sourceLang: SupportedLanguage,
        targetLang: SupportedLanguage,
        propertyContext: String = ""
    ): Result<TranslationResult> {
        return try {
            val prompt = """
                Translate this house rental conversation message naturally and politely for an owner/tenant.
                Source language: ${sourceLang.displayName} (${sourceLang.code})
                Target language: ${targetLang.displayName} (${targetLang.code})
                ${if (propertyContext.isNotBlank()) "Property context: $propertyContext" else ""}
                Message: "$text"
                Provide the translated text in ${targetLang.displayName} script and a concise Latin-script pronunciationHint.
            """.trimIndent()

            val jsonString = runWithFallback(primaryTranslateModel, fallbackTranslateModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Translation returned empty text."))
            }

            val obj = JSONObject(jsonString)
            Result.success(
                TranslationResult(
                    originalText = text,
                    sourceLanguage = sourceLang.code,
                    translatedText = obj.optString("translatedText", text),
                    targetLanguage = targetLang.code,
                    pronunciationHint = obj.optString("pronunciationHint", "")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI translation timed out", e)
            Result.failure(Exception("Translation timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI translation failed", e)
            Result.failure(e)
        }
    }

    fun streamRentalAssistant(
        question: String,
        propertyContext: String,
        preferredLanguage: SupportedLanguage,
        history: List<Content>
    ): Flow<String> = flow {
        val fullQuestion = buildString {
            append("Respond in ${preferredLanguage.displayName}.\n")
            if (propertyContext.isNotBlank()) {
                append("Disclosed property details:\n$propertyContext\n\n")
            }
            append("User question: $question")
        }
        val emitted = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val buffer = StringBuilder()
            chat.sendMessageStream(fullQuestion).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    emit(buffer.toString())
                }
            }
            buffer.toString()
        }
        if (emitted.isBlank()) {
            throw IllegalStateException("AI assistant returned an empty reply.")
        }
    }
}
