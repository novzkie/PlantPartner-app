package com.example

import com.example.data.model.AppLanguage
import com.example.data.model.PlantScan
import com.example.data.model.PlantStatus
import com.example.ui.components.DosageInputMode
import com.example.ui.components.DosageMath
import com.example.ui.components.DoseUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `low confidence threshold triggers below 70 and never shows healthy`() {
        val below70Healthy = PlantScan(
            imagePath = "/tmp/a.jpg",
            status = "healthy",
            pestName = "Unclear Leaf",
            confidence = 69,
            organicTreatment = "Neem oil",
            chemicalTreatment = "Check FPA label",
            safetyNotes = "Wear gloves",
            followUpQuestion = "Can you take a closer photo?"
        )
        val at70Healthy = below70Healthy.copy(confidence = 70)
        val at75Pest = below70Healthy.copy(status = "pest", confidence = 75)

        assertTrue(below70Healthy.isLowConfidence)
        assertEquals(PlantStatus.INCONCLUSIVE, below70Healthy.plantStatus)
        assertFalse(at70Healthy.isLowConfidence)
        assertEquals(PlantStatus.HEALTHY, at70Healthy.plantStatus)
        assertEquals(PlantStatus.PEST, at75Pest.plantStatus)
    }

    @Test
    fun `plant status maps all api values case-insensitively`() {
        assertEquals(PlantStatus.HEALTHY, PlantStatus.fromApiValue("healthy"))
        assertEquals(PlantStatus.NUTRIENT_DEFICIENCY, PlantStatus.fromApiValue("nutrient_deficiency"))
        assertEquals(PlantStatus.OVERWATERED, PlantStatus.fromApiValue("OVERWATERED"))
        assertEquals(PlantStatus.PEST, PlantStatus.fromApiValue("pest"))
        assertEquals(PlantStatus.DISEASE, PlantStatus.fromApiValue("disease"))
        assertEquals(PlantStatus.WEED, PlantStatus.fromApiValue("weed"))
        assertEquals(PlantStatus.INCONCLUSIVE, PlantStatus.fromApiValue("inconclusive"))
    }

    @Test
    fun `app language maps bisaya tagalog and english`() {
        assertEquals(AppLanguage.BISAYA, AppLanguage.fromName("Bisaya"))
        assertEquals(AppLanguage.TAGALOG, AppLanguage.fromName("TAGALOG"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromName("unknown"))
    }

    @Test
    fun `dosage calculator computes area sqm and plant count correctly`() {
        // 320 sqm at 0.05 L/sqm = 16 L water -> 1 sprayer load -> 2 tbsp
        val areaResult = DosageMath.compute(
            mode = DosageInputMode.AREA_SQM,
            areaSqm = 320.0,
            plantCount = 0.0,
            litersPerPlant = 0.25,
            labelDosePerTank = 2.0,
            doseUnit = DoseUnit.TBSP,
            tankLiters = 16.0
        )
        assertNotNull(areaResult)
        assertEquals(16.0, areaResult!!.totalWaterLiters, 0.001)
        assertEquals(2.0, areaResult.totalDose, 0.001)
        assertEquals(1.0, areaResult.sprayerLoads, 0.001)

        // 32 plants at 0.25 L/plant = 8 L water -> 0.5 load -> 1 tbsp
        val plantResult = DosageMath.compute(
            mode = DosageInputMode.PLANT_COUNT,
            areaSqm = 0.0,
            plantCount = 32.0,
            litersPerPlant = 0.25,
            labelDosePerTank = 2.0,
            doseUnit = DoseUnit.TBSP,
            tankLiters = 16.0
        )
        assertNotNull(plantResult)
        assertEquals(8.0, plantResult!!.totalWaterLiters, 0.001)
        assertEquals(1.0, plantResult.totalDose, 0.001)
        assertEquals(0.5, plantResult.sprayerLoads, 0.001)

        // Invalid zero tank returns null safely
        assertNull(
            DosageMath.compute(
                mode = DosageInputMode.AREA_SQM,
                areaSqm = 100.0,
                plantCount = 10.0,
                litersPerPlant = 0.25,
                labelDosePerTank = 2.0,
                doseUnit = DoseUnit.ML,
                tankLiters = 0.0
            )
        )
    }

    @Test
    fun `chemical and calculator only show for confirmed pest disease or nutrient deficiency`() {
        val base = PlantScan(
            imagePath = "/tmp/leaf.jpg",
            status = "pest",
            pestName = "Aphids",
            confidence = 85,
            organicTreatment = "Neem oil",
            chemicalTreatment = "FPA registered",
            safetyNotes = "Wear gloves",
            followUpQuestion = "Any curled leaves?"
        )

        assertTrue(base.showChemicalAndCalculator)
        assertTrue(base.copy(status = "disease", confidence = 70).showChemicalAndCalculator)
        assertTrue(base.copy(status = "nutrient_deficiency", confidence = 75).showChemicalAndCalculator)

        assertFalse(base.copy(status = "pest", confidence = 69).showChemicalAndCalculator)
        assertFalse(base.copy(status = "disease", confidence = 50).showChemicalAndCalculator)
        assertFalse(base.copy(status = "inconclusive", confidence = 90).showChemicalAndCalculator)
        assertFalse(base.copy(status = "healthy", confidence = 95).showChemicalAndCalculator)
        assertFalse(base.copy(status = "overwatered", confidence = 88).showChemicalAndCalculator)
        assertFalse(base.copy(status = "weed", confidence = 90).showChemicalAndCalculator)
    }

    @Test
    fun `displayPlantTitle returns short plant name or Unknown plant instead of diagnosis sentence`() {
        assertEquals(
            "Talong",
            PlantScan(
                imagePath = "/tmp/a.jpg",
                status = "pest",
                plantName = "Talong (eggplant)",
                pestName = "Whiteflies on Talong leaves",
                confidence = 88,
                organicTreatment = "",
                chemicalTreatment = "",
                safetyNotes = "",
                followUpQuestion = ""
            ).displayPlantTitle
        )
        assertEquals(
            "Kamatis",
            PlantScan(
                imagePath = "/tmp/b.jpg",
                status = "disease",
                plantName = "",
                pestName = "Early blight spots affecting tomato leaves",
                confidence = 81,
                organicTreatment = "",
                chemicalTreatment = "",
                safetyNotes = "",
                followUpQuestion = ""
            ).displayPlantTitle
        )
        assertEquals(
            "Unknown plant",
            PlantScan(
                imagePath = "/tmp/c.jpg",
                status = "inconclusive",
                plantName = "Possible fungal leaf spot cannot be confirmed from blurry photo.",
                pestName = "Unidentified Plant Condition",
                confidence = 54,
                organicTreatment = "",
                chemicalTreatment = "",
                safetyNotes = "",
                followUpQuestion = ""
            ).displayPlantTitle
        )
    }

    @Test
    fun `result strings localize headings and notes for english tagalog and bisaya`() {
        val en = com.example.ui.i18n.resultStringsFor(AppLanguage.ENGLISH)
        val tl = com.example.ui.i18n.resultStringsFor(AppLanguage.TAGALOG)
        val bis = com.example.ui.i18n.resultStringsFor(AppLanguage.BISAYA)

        assertEquals("How to Heal & Care", en.recoveryHeader)
        assertEquals("Paano Pagalingin at Alagaan", tl.recoveryHeader)
        assertEquals("Unsaon Pag-ayo ug Pag-atiman", bis.recoveryHeader)

        assertEquals("Mix & Dosage Calculator", en.calcTitle)
        assertEquals("Kalkulador ng Timpla at Dosis", tl.calcTitle)
        assertEquals("Kalkulador sa Timpla ug Dosis", bis.calcTitle)

        assertEquals("Safety & Handling Notes", en.safetyHeader)
        assertEquals("Mga Paalala sa Kaligtasan at Paggamit", tl.safetyHeader)
        assertEquals("Mga Pahimangno sa Kaluwasan ug Paggamit", bis.safetyHeader)

        assertEquals("Helpful Check", en.followUpHeader)
        assertEquals("Gabay na Pagsusuri", tl.followUpHeader)
        assertEquals("Tabang sa Pagsusi", bis.followUpHeader)

        assertEquals("Organic", en.organicTab)
        assertEquals("Organiko", tl.organicTab)
        assertEquals("Organiko", bis.organicTab)

        assertEquals("Chemical (DA/FPA)", en.chemicalTab)
        assertEquals("Kemikal (DA/FPA)", tl.chemicalTab)
        assertEquals("Kemikal (DA/FPA)", bis.chemicalTab)
    }

    @Test
    fun `recovery plan parser splits inline and multiline steps in all languages`() {
        val inlineEnglish =
            "1. Remove badly damaged leaves. 2. Water only at the base after 5-7 days. 3. Add compost and monitor 0.5 L mix."
        assertEquals(
            listOf(
                "Remove badly damaged leaves.",
                "Water only at the base after 5-7 days.",
                "Add compost and monitor 0.5 L mix."
            ),
            com.example.data.model.RecoveryPlanParser.parseSteps(inlineEnglish)
        )

        val tagalogSteps =
            "Hakbang 1: Alisin ang mga sira na dahon. Hakbang 2: Magdilig sa puno. Hakbang 3: Lagyan ng compost."
        assertEquals(
            listOf(
                "Alisin ang mga sira na dahon.",
                "Magdilig sa puno.",
                "Lagyan ng compost."
            ),
            com.example.data.model.RecoveryPlanParser.parseSteps(tagalogSteps)
        )

        val bisayaLines =
            "1) Kuhaa ang nadaot nga dahon.\n2) Bisbisi lang sa punoan.\n3) Butangi og compost."
        assertEquals(
            listOf(
                "Kuhaa ang nadaot nga dahon.",
                "Bisbisi lang sa punoan.",
                "Butangi og compost."
            ),
            com.example.data.model.RecoveryPlanParser.parseSteps(bisayaLines)
        )
    }

    @Test
    fun `care plan codec parses gemini json and roundtrips checked state`() {
        val geminiJson = """
            {
              "days": [
                {"day": 1, "title": "Isolate & Inspect", "tasks": ["Move infected pot away from healthy crops", "Check underside of leaves"]},
                {"day": 2, "title": "Gentle Rinse", "tasks": ["Spray leaf undersides with clean water"]},
                {"day": 3, "title": "Organic Soap", "tasks": ["Apply mild soapy water in the late afternoon", "Avoid midday heat"]},
                {"day": 4, "title": "Soil Check", "tasks": ["Check soil moisture before watering"]},
                {"day": 5, "title": "Prune Damage", "tasks": ["Trim heavily yellowed leaves", "Dispose clippings away from bed"]},
                {"day": 6, "title": "Re-inspect", "tasks": ["Look for new whiteflies or eggs"]},
                {"day": 7, "title": "LGU Check", "tasks": ["If pests persist, consult your LGU/DA agriculturist"]}
              ]
            }
        """.trimIndent()

        val parsed = com.example.data.model.CarePlanCodec.decodeGeminiPlanResponse(geminiJson)
        assertEquals(7, parsed.size)
        assertEquals("Isolate & Inspect", parsed[0].title)
        assertEquals(2, parsed[0].tasks.size)
        assertFalse(parsed[0].tasks[0].isChecked)
        assertEquals(1, parsed[1].tasks.size)

        val toggled = com.example.data.model.CarePlanCodec.toggleTask(parsed, dayIndex = 0, taskIndex = 1)
        assertTrue(toggled[0].tasks[1].isChecked)
        assertFalse(toggled[0].tasks[0].isChecked)

        // Out-of-bounds toggle is a safe no-op
        assertEquals(toggled, com.example.data.model.CarePlanCodec.toggleTask(toggled, dayIndex = 9, taskIndex = 0))

        val encoded = com.example.data.model.CarePlanCodec.encode(toggled)
        val scan = PlantScan(
            imagePath = "/tmp/talong.jpg",
            status = "pest",
            plantName = "Talong",
            pestName = "Whiteflies",
            confidence = 88,
            organicTreatment = "Soap spray",
            chemicalTreatment = "Follow label",
            safetyNotes = "Wash hands",
            followUpQuestion = "Are undersides sticky?",
            sevenDayPlanJson = encoded
        )

        val restored = scan.sevenDayCarePlan
        assertEquals(7, restored.size)
        assertTrue(restored[0].tasks[1].isChecked)
        assertFalse(restored[0].tasks[0].isChecked)
        assertEquals("LGU Check", restored[6].title)
    }

    @Test
    fun `chat starter chips and plan labels are localized in all languages`() {
        val en = com.example.ui.i18n.resultStringsFor(AppLanguage.ENGLISH)
        val tl = com.example.ui.i18n.resultStringsFor(AppLanguage.TAGALOG)
        val bis = com.example.ui.i18n.resultStringsFor(AppLanguage.BISAYA)

        assertEquals("Ask PlantPartner", en.askPlantPartner)
        assertEquals("Make 7-Day Care Plan", en.makeSevenDayPlan)
        assertEquals(
            listOf("What should I do now?", "When can I harvest?", "Home remedies?"),
            en.chatStarterChips
        )
        assertEquals(3, tl.chatStarterChips.size)
        assertEquals(3, bis.chatStarterChips.size)
        assertTrue(tl.askPlantPartner.contains("PlantPartner"))
        assertTrue(bis.askPlantPartner.contains("PlantPartner"))
    }
}
