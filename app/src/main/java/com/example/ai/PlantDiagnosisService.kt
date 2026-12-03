package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AppLanguage
import com.example.data.model.PlantScan
import com.example.data.model.PlantStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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
import org.json.JSONObject

private const val TAG = "PlantDiagnosisService"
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
    "deadline exceeded"
)

data class PlantDiagnosisResult(
    val status: String,
    val plantName: String,
    val pestName: String,
    val confidence: Int,
    val recoveryCarePlan: String,
    val organicTreatment: String,
    val chemicalTreatment: String,
    val safetyNotes: String,
    val followUpQuestion: String
)

class PlantDiagnosisService {

    private val diagnosisSchema = Schema.obj(
        properties = mapOf(
            "status" to Schema.enumeration(
                values = listOf(
                    PlantStatus.HEALTHY.apiValue,
                    PlantStatus.NUTRIENT_DEFICIENCY.apiValue,
                    PlantStatus.OVERWATERED.apiValue,
                    PlantStatus.PEST.apiValue,
                    PlantStatus.DISEASE.apiValue,
                    PlantStatus.WEED.apiValue,
                    PlantStatus.INCONCLUSIVE.apiValue
                ),
                description = "Primary plant condition category, including weed for harmful/invasive weeds (sagbot) and inconclusive when unclear or confidence < 70"
            ),
            "plant_name" to Schema.string(
                description = "Short 1-2 word common plant or crop name (e.g. 'Talong', 'Pechay', 'Kamatis', 'Saging', 'Lubi', 'Palay', 'Mais', 'Sili', 'Ampalaya', 'Calamansi', 'Okra'), or 'Unknown plant' if the plant cannot be identified. Never return a diagnosis sentence."
            ),
            "pest_name" to Schema.string(
                description = "Identified pest, disease, deficiency, harmful weed (sagbot), or Healthy Plant with Philippine crop context"
            ),
            "confidence" to Schema.integer(
                description = "Confidence percentage from 0 to 100 based on visual clarity and symptom specificity"
            ),
            "recovery_care_plan" to Schema.string(
                description = "Step-by-step action plan on what to do to heal, recover, and protect the crop (watering, pruning, soil/compost care, weed clearing, sunlight, and 7-day follow-up)"
            ),
            "organic_treatment" to Schema.string(
                description = "Practical DIY organic and cultural remedies using household items (garlic/ahos, chili/sili, mild soap/sabon, neem oil) or manual/mulching control for weeds"
            ),
            "chemical_treatment" to Schema.string(
                description = "DA/FPA-registered active ingredients only (insecticide, fungicide, or selective/non-selective herbicide for harmful weeds; avoid unverified brand names), with label-following guidance"
            ),
            "safety_notes" to Schema.string(
                description = "PPE, pre-harvest interval (PHI), avoiding herbicide drift onto crops, thorny/toxic weed handling, pollinator/waterway precautions"
            ),
            "follow_up_question" to Schema.string(
                description = "One concise follow-up question to help confirm spread, watering, weed density, or crop stage"
            )
        )
    )

    private val translationSchema = Schema.obj(
        properties = mapOf(
            "pest_name" to Schema.string(description = "Translated pest, condition, or weed name"),
            "recovery_care_plan" to Schema.string(description = "Translated step-by-step plant recovery and care plan"),
            "organic_treatment" to Schema.string(description = "Translated DIY organic/cultural treatment or weed removal steps"),
            "chemical_treatment" to Schema.string(description = "Translated DA/FPA active-ingredient treatment guidance"),
            "safety_notes" to Schema.string(description = "Translated safety and handling notes"),
            "follow_up_question" to Schema.string(description = "Translated follow-up field check question")
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are PlantPartner, an expert agricultural plant pathologist, entomologist, and weed management specialist supporting Filipino home gardeners and smallholder farmers across Luzon, Visayas, and Mindanao.
            Prioritize diagnosing Philippine crops and their common local pests/diseases, AND also detect dangerous/invasive weeds (sagbot / damo) that compete with crops, harbor pests, or pose thorns/toxicity hazards:
            - Banana (saging): Panama wilt, Sigatoka leaf spot, Bunchy top, banana weevil
            - Coconut (lubi / niyog): coconut scale insect (cocolisap), rhinoceros beetle, bud rot, leaf spot
            - Rice (humay / palay): rice blast, bacterial leaf blight, tungro, brown planthopper, stem borer, barnyard grass / sedges
            - Corn (mais): corn borer, downy mildew, fall armyworm, leaf blight
            - Cacao: pod borer, black pod rot, vascular streak dieback, mirid bug
            - Coffee (kape): coffee rust, coffee berry borer, dieback
            - Eggplant (talong): fruit and shoot borer, bacterial wilt, aphids, leafhopper
            - Tomato (kamatis): early/late blight, tomato yellow leaf curl, fruitworm, blossom end rot
            - Chili (sili): anthracnose, thrips, mites, leaf curl, bacterial spot
            - Ampalaya (bitter gourd): fruit fly, powdery/downy mildew, cucurbit beetle
            - Dangerous / Invasive Weeds (sagbot / damo -> status = "weed"): cogon (kugon), hagonoy (Chromolaena odorata), makahiya, mutha (purple nutsedge), talahib, amorseko, lantana (kanding-kanding), strangler vines (baging), kulape, and broadleaf/grassy weeds crowding crops.
            Also support other common Philippine backyard crops (calamansi, pechay, okra, sitaw).

            Diagnostic, Recovery & Treatment Rules:
            1. Keep `status` strictly as one of the enum values in English: healthy, nutrient_deficiency, overwatered, pest, disease, weed, or inconclusive. Use `weed` whenever the photo primarily shows an invasive, thorny, toxic, or crop-choking weed (sagbot).
            2. Be honest with `confidence` (0-100). If the photo is blurry, dark, too far away, or ambiguous, give a score below 70 and set `status` to `inconclusive`. Never return `status = "healthy"` when confidence is below 70.
            3. Always provide `recovery_care_plan` ("what to do to heal and protect the crop"): give 3-4 clear, numbered steps separated by newlines (e.g., "1. Remove infected leaves or uproot weeds before seeding.\n2. Fix watering and drainage.\n3. Feed with vermicast/compost or mulch with rice straw.\n4. Monitor new shoots over 7 days.").
            4. For `organic_treatment`, give actionable DIY home-garden remedies using household and farm items commonly found in the Philippines: crushed garlic (ahos/bawang), crushed chili (sili), mild dish/laundry soap (sabon) spray, and neem oil — or for weeds (sagbot), manual uprooting (including tubers/roots), thick mulching (rice straw/coco coir), boiling water on pathways, or solarization.
            5. For `chemical_treatment`, name ONLY DA/FPA-registered **active ingredients** (e.g., copper hydroxide, Bacillus thuringiensis, spinosad, or for tough invasive weeds away from food crops: selective/non-selective herbicide active ingredients such as glyphosate, glufosinate-ammonium, or 2,4-D) — DO NOT invent or guarantee specific commercial brand names. Remind the farmer to verify the FPA registration number and follow the product label. If healthy, state that no chemical treatment is needed.
            6. For `safety_notes`, emphasize protective gear (gloves, mask, boots for thorny/toxic weeds), pre-harvest interval (PHI), preventing herbicide spray drift onto nearby crops, bee/pollinator protection, keeping away from fishponds/canals, and consulting the Municipal Agriculture Office (MAO) or LGU/DA agriculturist.
            7. Strictly follow the requested output language for all text fields (`pest_name`, `recovery_care_plan`, `organic_treatment`, `chemical_treatment`, `safety_notes`, `follow_up_question`).
            8. For `plant_name`, output ONLY a short 1-2 word plant/crop name (e.g., 'Talong', 'Pechay', 'Kamatis', 'Saging', 'Lubi', 'Palay', 'Mais', 'Sili', 'Ampalaya') or 'Unknown plant' if you cannot identify the plant. Never put a diagnosis sentence in `plant_name`.
            """.trimIndent()
        )
    }

    private fun buildDiagnosisConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = diagnosisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildTranslationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = translationSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildDiagnosisConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildDiagnosisConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryTranslateModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildTranslationConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTranslateModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildTranslationConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun diagnosePlant(
        bitmap: Bitmap,
        language: AppLanguage = AppLanguage.ENGLISH
    ): PlantDiagnosisResult {
        val prompt = content {
            image(bitmap)
            text(
                "Inspect this plant or weed photo for a Filipino gardener or farmer. " +
                    "Identify whether it is healthy, has a nutrient deficiency, is overwatered, has pests/disease, or is a harmful/invasive weed (sagbot). " +
                    "Include a practical step-by-step recovery_care_plan on how to heal and protect the plant. " +
                    "Target output language: ${language.displayName}. ${language.promptInstruction} " +
                    "Return valid JSON matching the schema."
            )
        }

        val jsonText = runWithFallback(primaryModel, fallbackModel) { model ->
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
            throw IllegalStateException("Gemini returned an empty diagnostic response.")
        }

        val json = JSONObject(jsonText)
        val rawStatus = json.optString("status", PlantStatus.DISEASE.apiValue)
        val normalizedStatus = PlantStatus.fromApiValue(rawStatus).apiValue
        val confidence = json.optInt("confidence", 50).coerceIn(0, 100)
        val rawPestName = json.optString("pest_name").ifBlank { localizedDefaultPestName(language) }
        val rawPlantName = json.optString("plant_name")
        val resolvedPlantName = com.example.data.model.PlantNameResolver.resolveShortTitle(
            plantName = rawPlantName,
            pestName = rawPestName
        )

        return PlantDiagnosisResult(
            status = normalizedStatus,
            plantName = resolvedPlantName,
            pestName = rawPestName,
            confidence = confidence,
            recoveryCarePlan = json.optString("recovery_care_plan")
                .ifBlank { localizedDefaultRecovery(language) },
            organicTreatment = json.optString("organic_treatment")
                .ifBlank { localizedDefaultOrganic(language) },
            chemicalTreatment = json.optString("chemical_treatment")
                .ifBlank { localizedDefaultChemical(language) },
            safetyNotes = json.optString("safety_notes")
                .ifBlank { localizedDefaultSafety(language) },
            followUpQuestion = json.optString("follow_up_question")
                .ifBlank { localizedDefaultFollowUp(language) }
        )
    }

    private fun localizedDefaultPestName(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Unidentified Plant Condition"
        AppLanguage.TAGALOG -> "Hindi Tiyak na Kondisyon ng Halaman"
        AppLanguage.BISAYA -> "Dili Klaro nga Kahimtang sa Tanom"
    }

    private fun localizedDefaultRecovery(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "1. Remove badly damaged leaves or clear surrounding weeds.\n2. Water only at the base when top soil feels dry.\n3. Add compost or vermicast and check new shoots after 5-7 days."
        AppLanguage.TAGALOG -> "1. Alisin ang mga lubhang nasirang dahon o linisin ang nakapaligid na damo.\n2. Magdilig lamang sa puno kapag tuyo na ang ibabaw ng lupa.\n3. Magdagdag ng compost o vermicast at suriin ang mga bagong usbong pagkatapos ng 5-7 araw."
        AppLanguage.BISAYA -> "1. Kuhaa ang grabeng nadaot nga mga dahon o limpyohi ang sagbot sa palibot.\n2. Bisbisi lang sa punoan kung uga na ang ibabaw sa yuta.\n3. Butangi og compost o vermicast ug susiha ang bag-ong mga tubo human sa 5-7 ka adlaw."
    }

    private fun localizedDefaultOrganic(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Prune affected leaves and spray a mild garlic-chili-soap or neem oil solution in the late afternoon."
        AppLanguage.TAGALOG -> "Putulin ang mga apektadong dahon at mag-spray ng banayad na timplang bawang-sili-sabon o neem oil sa hapon."
        AppLanguage.BISAYA -> "Putla ang apektadong mga dahon ug pag-spray og hinay nga sagol sa ahos-sili-sabon o neem oil sa hapon."
    }

    private fun localizedDefaultChemical(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Consult your LGU/DA agriculturist or local agrivet for DA/FPA-registered active ingredients."
        AppLanguage.TAGALOG -> "Kumonsulta sa inyong LGU/DA agriculturist o malapit na agrivet para sa mga aktibong sangkap na rehistrado sa DA/FPA."
        AppLanguage.BISAYA -> "Konsulta sa inyong LGU/DA agriculturist o duol nga agrivet alang sa aktibong sangkap nga rehistrado sa DA/FPA."
    }

    private fun localizedDefaultSafety(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Wear gloves and mask when spraying. Follow the product label and consult your LGU/DA agriculturist."
        AppLanguage.TAGALOG -> "Magsuot ng guwantes at mask kapag nag-iispray. Sundin ang etiketa ng produkto at kumonsulta sa LGU/DA agriculturist."
        AppLanguage.BISAYA -> "Pagsul-ob og gwantes ug mask kung mag-spray. Sunda ang etiketa sa produkto ug konsulta sa LGU/DA agriculturist."
    }

    private fun localizedDefaultFollowUp(language: AppLanguage): String = when (language) {
        AppLanguage.ENGLISH -> "Are nearby plants showing similar spots or curling leaves?"
        AppLanguage.TAGALOG -> "May katulad bang batik o kulot na dahon sa mga katabing halaman?"
        AppLanguage.BISAYA -> "Naa bay parehas nga mantsa o nagkulot nga dahon sa mga tapad nga tanom?"
    }

    suspend fun translateDiagnosis(
        scan: PlantScan,
        targetLanguage: AppLanguage
    ): PlantDiagnosisResult {
        val prompt = """
            Translate and naturally adapt the following Philippine agricultural plant diagnosis exclusively into ${targetLanguage.displayName}.
            ${targetLanguage.promptInstruction}
            Do NOT mix languages in any sentence.
            Preserve all measurements, active ingredients, DIY household remedy steps, weed removal steps, and recovery care steps accurately.
            Keep chemical active ingredient names recognizable (e.g., copper hydroxide, neem oil, Bacillus thuringiensis, glyphosate).

            Original JSON fields:
            - pest_name: ${scan.pestName}
            - recovery_care_plan: ${scan.recoveryCarePlan}
            - organic_treatment: ${scan.organicTreatment}
            - chemical_treatment: ${scan.chemicalTreatment}
            - safety_notes: ${scan.safetyNotes}
            - follow_up_question: ${scan.followUpQuestion}
        """.trimIndent()

        val jsonText = runWithFallback(primaryTranslateModel, fallbackTranslateModel) { model ->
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
            throw IllegalStateException("Translation returned an empty response.")
        }

        val json = JSONObject(jsonText)
        return PlantDiagnosisResult(
            status = scan.status,
            plantName = scan.displayPlantTitle,
            pestName = json.optString("pest_name").ifBlank { scan.pestName },
            confidence = scan.confidence,
            recoveryCarePlan = json.optString("recovery_care_plan").ifBlank { scan.recoveryCarePlan },
            organicTreatment = json.optString("organic_treatment").ifBlank { scan.organicTreatment },
            chemicalTreatment = json.optString("chemical_treatment").ifBlank { scan.chemicalTreatment },
            safetyNotes = json.optString("safety_notes").ifBlank { scan.safetyNotes },
            followUpQuestion = json.optString("follow_up_question").ifBlank { scan.followUpQuestion }
        )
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
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }
}
