package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PlantStatus(val apiValue: String) {
    HEALTHY("healthy"),
    NUTRIENT_DEFICIENCY("nutrient_deficiency"),
    OVERWATERED("overwatered"),
    PEST("pest"),
    DISEASE("disease"),
    WEED("weed"),
    INCONCLUSIVE("inconclusive");

    companion object {
        fun fromApiValue(value: String): PlantStatus =
            entries.firstOrNull { it.apiValue.equals(value.trim(), ignoreCase = true) } ?: INCONCLUSIVE
    }
}

enum class AppLanguage(val displayName: String, val promptInstruction: String) {
    ENGLISH(
        "English",
        "Write EVERY text field exclusively in clear, plain English. Do not mix Tagalog or Bisaya sentences."
    ),
    TAGALOG(
        "Tagalog",
        "Write EVERY text field (pest_name, recovery_care_plan, organic_treatment, chemical_treatment, safety_notes, follow_up_question) exclusively in natural, easy-to-understand Tagalog/Filipino. Do not mix English sentences or Bisaya words."
    ),
    BISAYA(
        "Bisaya",
        "Write EVERY text field (pest_name, recovery_care_plan, organic_treatment, chemical_treatment, safety_notes, follow_up_question) exclusively in natural, easy-to-understand Cebuano/Bisaya. Do not mix English sentences or Tagalog words."
    );

    companion object {
        fun fromName(value: String?): AppLanguage =
            entries.firstOrNull { it.name.equals(value?.trim(), ignoreCase = true) || it.displayName.equals(value?.trim(), ignoreCase = true) }
                ?: ENGLISH
    }
}

@Entity(tableName = "plant_scans")
data class PlantScan(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val imagePath: String,
    val status: String,
    val plantName: String = "",
    val pestName: String,
    val confidence: Int,
    val recoveryCarePlan: String = "",
    val organicTreatment: String,
    val chemicalTreatment: String,
    val safetyNotes: String,
    val followUpQuestion: String,
    val language: String = AppLanguage.ENGLISH.name,
    val sevenDayPlanJson: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    val plantStatus: PlantStatus
        get() = if (confidence < 70 || status.equals(PlantStatus.INCONCLUSIVE.apiValue, ignoreCase = true)) {
            PlantStatus.INCONCLUSIVE
        } else {
            PlantStatus.fromApiValue(status)
        }

    val appLanguage: AppLanguage
        get() = AppLanguage.fromName(language)

    val isLowConfidence: Boolean
        get() = confidence < 70

    val showChemicalAndCalculator: Boolean
        get() = confidence >= 70 && (
            plantStatus == PlantStatus.PEST ||
                plantStatus == PlantStatus.DISEASE ||
                plantStatus == PlantStatus.NUTRIENT_DEFICIENCY
            )

    val displayPlantTitle: String
        get() = PlantNameResolver.resolveShortTitle(plantName = plantName, pestName = pestName)

    val sevenDayCarePlan: List<CarePlanDay>
        get() = CarePlanCodec.decodeSavedPlan(sevenDayPlanJson)
}

object PlantNameResolver {
    private val UNKNOWN_TOKENS = setOf(
        "unknown",
        "unknown plant",
        "unidentified",
        "unidentified plant",
        "unidentified plant condition",
        "unclear",
        "unclear leaf",
        "none",
        "n/a",
        "na",
        "hindi matukoy",
        "dili mailhan"
    )

    private val SENTENCE_HINTS = listOf(
        "likely ", "possible ", "suspected ", "appears ", "showing ", "infected",
        "affected", "damaged", "deficiency", "overwater", "symptom", "diagnos",
        "cannot ", "unable ", "could not", "need a clearer", "take a closer",
        "walang klarong", "consult"
    )

    private val KNOWN_PLANTS: List<Pair<Regex, String>> = listOf(
        Regex("\\btalong\\b|\\beggplant\\b") to "Talong",
        Regex("\\bpechay\\b|\\bbok\\s?choy\\b") to "Pechay",
        Regex("\\bkamatis\\b|\\btomato\\b") to "Kamatis",
        Regex("\\bsaging\\b|\\bbanana\\b") to "Saging",
        Regex("\\blubi\\b|\\bniyog\\b|\\bcoconut\\b") to "Lubi",
        Regex("\\bhumay\\b|\\bpalay\\b|\\brice\\b") to "Palay",
        Regex("\\bmais\\b|\\bcorn\\b") to "Mais",
        Regex("\\bcacao\\b") to "Cacao",
        Regex("\\bkape\\b|\\bcoffee\\b") to "Kape",
        Regex("\\bsili\\b|\\bchili\\b|\\bchilli\\b") to "Sili",
        Regex("\\bampalaya\\b|\\bbitter\\s?gourd\\b") to "Ampalaya",
        Regex("\\bcalamansi\\b|\\bkalamansi\\b") to "Calamansi",
        Regex("\\bokra\\b") to "Okra",
        Regex("\\bsitaw\\b|\\bstring\\s?bean\\b") to "Sitaw",
        Regex("\\bkalabasa\\b|\\bsquash\\b") to "Kalabasa",
        Regex("\\bkangkong\\b") to "Kangkong",
        Regex("\\bmalunggay\\b|\\bmoringa\\b") to "Malunggay",
        Regex("\\bpapaya\\b") to "Papaya",
        Regex("\\bmangga\\b|\\bmanga\\b|\\bmango\\b") to "Mangga",
        Regex("\\bpinya\\b|\\bpineapple\\b") to "Pinya",
        Regex("\\btubo\\b|\\bsugarcane\\b") to "Tubo",
        Regex("\\bkamote\\b|\\bsweet\\s?potato\\b") to "Kamote",
        Regex("\\bpatatas\\b|\\bpotato\\b") to "Patatas",
        Regex("\\bsibuyas\\b|\\bonion\\b") to "Sibuyas",
        Regex("\\bbawang\\b|\\bahos\\b|\\bgarlic\\b") to "Bawang",
        Regex("\\bluya\\b|\\bginger\\b") to "Luya",
        Regex("\\brepolyo\\b|\\bcabbage\\b") to "Repolyo",
        Regex("\\blettuce\\b") to "Lettuce",
        Regex("\\bpipino\\b|\\bcucumber\\b") to "Pipino",
        Regex("\\bpakwan\\b|\\bwatermelon\\b") to "Pakwan",
        Regex("\\bbayabas\\b|\\bguava\\b") to "Bayabas",
        Regex("\\bavocado\\b") to "Avocado",
        Regex("\\blang?ka\\b|\\bjackfruit\\b") to "Langka",
        Regex("\\bdurian\\b") to "Durian",
        Regex("\\bmonstera\\b") to "Monstera",
        Regex("\\bpothos\\b") to "Pothos",
        Regex("\\baloe(\\s+vera)?\\b") to "Aloe Vera",
        Regex("\\bsnake\\s+plant\\b") to "Snake Plant",
        Regex("\\borchid\\b") to "Orchid",
        Regex("\\bgumamela\\b|\\bhibiscus\\b") to "Gumamela",
        Regex("\\brose\\b") to "Rose",
        Regex("\\bmint\\b") to "Mint",
        Regex("\\bbasil\\b") to "Basil",
        Regex("\\bfern\\b") to "Fern",
        Regex("\\bcactus\\b") to "Cactus",
        Regex("\\bkugon\\b|\\bcogon\\b") to "Kugon",
        Regex("\\bhagonoy\\b") to "Hagonoy",
        Regex("\\bmakahiya\\b") to "Makahiya",
        Regex("\\bmutha\\b|\\bnutsedge\\b") to "Mutha",
        Regex("\\btalahib\\b") to "Talahib",
        Regex("\\bamorseko\\b") to "Amorseko",
        Regex("\\blantana\\b") to "Lantana"
    )

    fun resolveShortTitle(plantName: String, pestName: String): String {
        val cleanedPlant = cleanCandidate(plantName)
        if (cleanedPlant != null) {
            return cleanedPlant
        }

        val combined = "$plantName $pestName"
        for ((regex, displayName) in KNOWN_PLANTS) {
            if (regex.containsMatchIn(combined)) {
                return displayName
            }
        }

        return "Unknown plant"
    }

    private fun cleanCandidate(raw: String): String? {
        val stripped = raw
            .substringBefore("(")
            .substringBefore("·")
            .substringBefore(" - ")
            .substringBefore(":")
            .trim()
            .trimEnd('.', ',', ';', '!')
        if (stripped.isBlank()) return null

        val lower = stripped.lowercase()
        if (lower in UNKNOWN_TOKENS) return null
        if (SENTENCE_HINTS.any { it in lower }) return null

        for ((regex, displayName) in KNOWN_PLANTS) {
            if (regex.matches(lower)) {
                return displayName
            }
        }

        val words = stripped.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty() || words.size > 3 || stripped.length > 24) {
            return null
        }

        return words.joinToString(" ") { word ->
            word.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
        }
    }
}

object RecoveryPlanParser {
    private val SEQUENTIAL_STEP_MARKER =
        Regex("(?:^|\\s)(?:(?:Step|Hakbang|Lakang)\\s+)?(\\d{1,2})[.):]\\s+(?=[A-Za-zÀ-ÖØ-öø-ÿ\"'])")
    private val LEADING_LIST_PREFIX =
        Regex("^\\s*(?:(?:Step|Hakbang|Lakang)\\s+)?(?:\\d{1,2}[.):]|[-•*])\\s+")
    private val SENTENCE_SPLIT =
        Regex("(?<=[.!?])\\s+(?=[A-ZÀ-ÖØ-Þ])")

    fun parseSteps(raw: String): List<String> {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return emptyList()

        // 1. Detect sequential numbered markers (1., 2., 3., ... or Step 1:, Hakbang 1:, Lakang 1:)
        val sequential = extractSequentialNumberedSteps(trimmed)
        if (sequential.size >= 2) {
            return sequential
        }

        // 2. Fallback to newline-separated lines (stripping any bullet/number prefix)
        val lines = trimmed.lines()
            .map { it.replace(LEADING_LIST_PREFIX, "").trim() }
            .filter { it.isNotBlank() }
        if (lines.size >= 2) {
            return lines
        }

        // 3. Fallback to splitting multi-sentence paragraph into separate lines
        val strippedSingle = trimmed.replace(LEADING_LIST_PREFIX, "").trim()
        val sentences = strippedSingle.split(SENTENCE_SPLIT)
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return if (sentences.size >= 2) sentences else listOf(strippedSingle)
    }

    private fun extractSequentialNumberedSteps(text: String): List<String> {
        val matches = SEQUENTIAL_STEP_MARKER.findAll(text).toList()
        if (matches.isEmpty()) return emptyList()

        val accepted = mutableListOf<MatchResult>()
        var expectedNumber = 1
        for (match in matches) {
            val number = match.groupValues[1].toIntOrNull() ?: continue
            if (number == expectedNumber) {
                accepted.add(match)
                expectedNumber++
            }
        }
        if (accepted.isEmpty()) return emptyList()

        val steps = mutableListOf<String>()
        for (i in accepted.indices) {
            val start = accepted[i].range.last + 1
            val end = if (i + 1 < accepted.size) {
                accepted[i + 1].range.first
            } else {
                text.length
            }
            if (start <= end) {
                val body = text.substring(start, end)
                    .replace(Regex("\\s*\\n+\\s*"), " ")
                    .trim()
                if (body.isNotBlank()) {
                    steps.add(body)
                }
            }
        }
        return steps
    }
}


