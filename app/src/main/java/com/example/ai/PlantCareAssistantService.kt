package com.example.ai

import android.util.Log
import com.example.data.model.AppLanguage
import com.example.data.model.CarePlanCodec
import com.example.data.model.CarePlanDay
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRole
import com.example.data.model.PlantScan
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
import kotlinx.coroutines.withTimeout

private const val TAG = "PlantCareAssistant"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class PlantCareAssistantService {

    private val carePlanDaySchema = Schema.obj(
        properties = mapOf(
            "day" to Schema.integer(description = "Day number from 1 to 7"),
            "title" to Schema.string(description = "Short 2 to 5 word title for the day's care focus"),
            "tasks" to Schema.array(
                items = Schema.string(),
                description = "1 to 2 concise, actionable daily plant-care tasks"
            )
        )
    )

    private val sevenDayPlanSchema = Schema.obj(
        properties = mapOf(
            "days" to Schema.array(
                items = carePlanDaySchema,
                description = "Exactly 7 sequential daily care plan items (day 1 through day 7)"
            )
        )
    )

    private fun buildPlanConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = sevenDayPlanSchema
        maxOutputTokens = 6144
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildPlanConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildPlanConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun buildChatSystemInstruction(scan: PlantScan, language: AppLanguage): Content {
        return content {
            text(
                """
                You are PlantPartner, a helpful Philippine plant-care assistant supporting Filipino home gardeners and smallholder farmers across Luzon, Visayas, and Mindanao.

                Current Plant Scan Context:
                - Crop / Plant: ${scan.displayPlantTitle}
                - Diagnosis Status: ${scan.plantStatus.apiValue}
                - Identified Issue / Condition: ${scan.pestName}
                - Diagnosis Confidence: ${scan.confidence}%
                - Organic Remedy Summary: ${scan.organicTreatment}
                - Recovery Care Summary: ${scan.recoveryCarePlan}

                Strict Rules:
                1. Use the scan result context above (crop, pest/disease, confidence) to give practical, relevant plant-care guidance.
                2. Answer ONLY questions about plants, crops, gardening, plant pests, plant diseases, weeds, soil, watering, organic home remedies, and Philippine farming.
                3. If the user asks about anything unrelated to plants, pests, or farming, politely decline and invite them to ask about their plant or garden instead.
                4. Reply exclusively in ${language.displayName}. ${language.promptInstruction} Do not mix languages.
                5. NEVER give exact chemical pesticide dosages, dilution ratios, spray concentrations, or mL/tbsp amounts per liter. Whenever chemical control or spraying comes up, tell the user to follow the exact product label and consult their local LGU/DA agriculturist (Municipal Agriculture Office or Barangay Agricultural Technician).
                6. Keep replies clear, concise, and easy to follow on mobile.
                """.trimIndent()
            )
        }
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel {
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                maxOutputTokens = 2048
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemInstruction
        )
    }

    suspend fun sendChatMessageStream(
        scan: PlantScan,
        language: AppLanguage,
        history: List<ChatMessage>,
        userMessage: String,
        onStreamText: (String) -> Unit
    ): String {
        val systemInstruction = buildChatSystemInstruction(scan, language)
        val primaryChatModel = createChatModel("gemini-4-hydrogen", ThinkingLevel.LOW, systemInstruction)
        val fallbackChatModel = createChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, systemInstruction)

        val sdkHistory = history.map { msg ->
            content(if (msg.role == ChatRole.USER) "user" else "model") {
                text(msg.text)
            }
        }

        val reply = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onStreamText(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }

        if (reply.isBlank()) {
            throw IllegalStateException("PlantPartner returned an empty response.")
        }
        return reply
    }

    suspend fun generateSevenDayPlan(
        scan: PlantScan,
        language: AppLanguage
    ): List<CarePlanDay> {
        val prompt = """
            Create a structured 7-day plant care plan tailored for a Filipino gardener or farmer based on this scan result:
            - Crop / Plant: ${scan.displayPlantTitle}
            - Status: ${scan.plantStatus.apiValue}
            - Pest / Disease / Condition: ${scan.pestName}
            - Confidence: ${scan.confidence}%
            - Organic Remedy: ${scan.organicTreatment}
            - Existing Recovery Guidance: ${scan.recoveryCarePlan}

            Requirements:
            1. Return valid JSON matching the schema with a "days" array containing exactly 7 items (day 1 through day 7).
            2. Each day must have a short, clear "title" (2-5 words) and a "tasks" array with 1 to 2 concise, practical tasks.
            3. Write every "title" and every task exclusively in ${language.displayName}. ${language.promptInstruction} Do NOT mix languages.
            4. Focus on safe daily actions (inspection, pruning/sanitation, watering, DIY organic care, soil/mulch, monitoring, or consulting the LGU/DA agriculturist). Never give exact chemical pesticide dosages.
        """.trimIndent()

        val jsonText = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty 7-day care plan.")
        }

        val parsed = CarePlanCodec.decodeGeminiPlanResponse(jsonText)
        if (parsed.size < 7) {
            throw IllegalStateException("Could not parse a complete 7-day care plan.")
        }
        return parsed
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(message) ||
                TRANSIENT_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }
}
