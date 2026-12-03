package com.example.data.repository

import android.graphics.Bitmap
import com.example.ai.PlantCareAssistantService
import com.example.ai.PlantDiagnosisService
import com.example.data.local.PlantScanDao
import com.example.data.model.AppLanguage
import com.example.data.model.CarePlanCodec
import com.example.data.model.CarePlanDay
import com.example.data.model.ChatMessage
import com.example.data.model.PlantScan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class PlantDocRepository(
    private val dao: PlantScanDao,
    private val diagnosisService: PlantDiagnosisService,
    private val careAssistantService: PlantCareAssistantService = PlantCareAssistantService()
) {
    val allScans: Flow<List<PlantScan>> = dao.getAllScans()

    fun getRecentScans(limit: Int = 5): Flow<List<PlantScan>> = dao.getRecentScans(limit)

    fun getScanById(scanId: Long): Flow<PlantScan?> = dao.getScanById(scanId)

    suspend fun diagnoseAndSave(
        bitmap: Bitmap,
        savedImagePath: String,
        language: AppLanguage
    ): PlantScan {
        val diagnosis = diagnosisService.diagnosePlant(bitmap, language)
        val scan = PlantScan(
            imagePath = savedImagePath,
            status = diagnosis.status,
            plantName = diagnosis.plantName,
            pestName = diagnosis.pestName,
            confidence = diagnosis.confidence,
            recoveryCarePlan = diagnosis.recoveryCarePlan,
            organicTreatment = diagnosis.organicTreatment,
            chemicalTreatment = diagnosis.chemicalTreatment,
            safetyNotes = diagnosis.safetyNotes,
            followUpQuestion = diagnosis.followUpQuestion,
            language = language.name
        )
        val generatedId = dao.insertScan(scan)
        return scan.copy(id = generatedId)
    }

    suspend fun translateAndUpdateScan(
        scan: PlantScan,
        targetLanguage: AppLanguage
    ): PlantScan {
        val translated = diagnosisService.translateDiagnosis(scan, targetLanguage)
        val updated = scan.copy(
            plantName = translated.plantName,
            pestName = translated.pestName,
            recoveryCarePlan = translated.recoveryCarePlan,
            organicTreatment = translated.organicTreatment,
            chemicalTreatment = translated.chemicalTreatment,
            safetyNotes = translated.safetyNotes,
            followUpQuestion = translated.followUpQuestion,
            language = targetLanguage.name
        )
        dao.updateScan(updated)
        return updated
    }

    suspend fun generateAndSaveSevenDayPlan(
        scan: PlantScan,
        language: AppLanguage
    ): List<CarePlanDay> {
        val days = careAssistantService.generateSevenDayPlan(scan, language)
        val json = CarePlanCodec.encode(days)
        dao.updateSevenDayPlan(scan.id, json)
        return days
    }

    suspend fun toggleCarePlanTask(
        scan: PlantScan,
        dayIndex: Int,
        taskIndex: Int
    ) {
        val currentPlan = scan.sevenDayCarePlan
        if (currentPlan.isEmpty()) return
        val updatedPlan = CarePlanCodec.toggleTask(currentPlan, dayIndex, taskIndex)
        dao.updateSevenDayPlan(scan.id, CarePlanCodec.encode(updatedPlan))
    }

    suspend fun sendPlantChatMessage(
        scan: PlantScan,
        language: AppLanguage,
        history: List<ChatMessage>,
        userMessage: String,
        onStreamText: (String) -> Unit
    ): String {
        return careAssistantService.sendChatMessageStream(
            scan = scan,
            language = language,
            history = history,
            userMessage = userMessage,
            onStreamText = onStreamText
        )
    }

    suspend fun deleteScan(scan: PlantScan) {
        dao.deleteScanById(scan.id)
        withContext(Dispatchers.IO) {
            runCatching { File(scan.imagePath).delete() }
        }
    }
}
