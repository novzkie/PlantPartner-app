package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.PlantCareAssistantService
import com.example.ai.PlantDiagnosisService
import com.example.data.local.PlantDocDatabase
import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.ChatRole
import com.example.data.model.PlantScan
import com.example.data.repository.PlantDocRepository
import com.example.util.ImageProcessor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "PlantDocViewModel"
private const val PREFS_NAME = "plantdoc_prefs"
private const val KEY_RESULT_LANGUAGE = "result_language"

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Analyzing(val imagePath: String?) : ScanUiState
    data class Success(val scan: PlantScan) : ScanUiState
    data class Error(val message: String, val retryImagePath: String?) : ScanUiState
}

sealed interface SevenDayPlanUiState {
    data object Idle : SevenDayPlanUiState
    data object Loading : SevenDayPlanUiState
    data class Error(val message: String) : SevenDayPlanUiState
}

data class PlantChatUiState(
    val scanId: Long? = null,
    val messages: List<ChatMessage> = emptyList(),
    val isLoading: Boolean = false,
    val streamingReply: String = "",
    val errorMessage: String? = null,
    val failedUserMessage: String? = null
)

class PlantDocViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val repository: PlantDocRepository by lazy {
        val dao = PlantDocDatabase.getInstance(application).plantScanDao()
        PlantDocRepository(
            dao = dao,
            diagnosisService = PlantDiagnosisService(),
            careAssistantService = PlantCareAssistantService()
        )
    }

    private val _selectedLanguage = MutableStateFlow(
        AppLanguage.fromName(prefs.getString(KEY_RESULT_LANGUAGE, AppLanguage.ENGLISH.name))
    )
    val selectedLanguage: StateFlow<AppLanguage> = _selectedLanguage.asStateFlow()

    val recentScans: StateFlow<List<PlantScan>> = repository.getRecentScans(limit = 5)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val allScans: StateFlow<List<PlantScan>> = repository.allScans
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _scanUiState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanUiState: StateFlow<ScanUiState> = _scanUiState.asStateFlow()

    private val _isTranslatingResult = MutableStateFlow(false)
    val isTranslatingResult: StateFlow<Boolean> = _isTranslatingResult.asStateFlow()

    private val _translationError = MutableStateFlow<String?>(null)
    val translationError: StateFlow<String?> = _translationError.asStateFlow()

    private val _planUiState = MutableStateFlow<SevenDayPlanUiState>(SevenDayPlanUiState.Idle)
    val planUiState: StateFlow<SevenDayPlanUiState> = _planUiState.asStateFlow()

    private val _chatUiState = MutableStateFlow(PlantChatUiState())
    val chatUiState: StateFlow<PlantChatUiState> = _chatUiState.asStateFlow()

    fun setLanguage(language: AppLanguage) {
        _selectedLanguage.value = language
        prefs.edit().putString(KEY_RESULT_LANGUAGE, language.name).apply()
    }

    fun observeScan(scanId: Long): Flow<PlantScan?> = repository.getScanById(scanId)

    fun switchResultLanguage(scan: PlantScan, targetLanguage: AppLanguage) {
        setLanguage(targetLanguage)
        if (scan.appLanguage == targetLanguage || _isTranslatingResult.value) {
            return
        }
        viewModelScope.launch {
            _isTranslatingResult.value = true
            _translationError.value = null
            try {
                repository.translateAndUpdateScan(scan, targetLanguage)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Result translation timed out", e)
                _translationError.value = "Language update timed out. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Result translation failed", e)
                _translationError.value = e.localizedMessage ?: "Failed to update result language."
            } finally {
                _isTranslatingResult.value = false
            }
        }
    }

    fun clearTranslationError() {
        _translationError.value = null
    }

    fun analyzeGalleryUri(uri: Uri) {
        viewModelScope.launch {
            _scanUiState.value = ScanUiState.Analyzing(imagePath = null)
            var savedPath: String? = null
            try {
                val prepared = ImageProcessor.prepareFromUri(getApplication(), uri)
                savedPath = prepared.savedFilePath
                _scanUiState.value = ScanUiState.Analyzing(imagePath = savedPath)

                val savedScan = repository.diagnoseAndSave(
                    bitmap = prepared.bitmap,
                    savedImagePath = prepared.savedFilePath,
                    language = _selectedLanguage.value
                )
                _scanUiState.value = ScanUiState.Success(savedScan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Plant analysis timed out", e)
                _scanUiState.value = ScanUiState.Error(
                    message = "Diagnosis timed out. Please check your internet connection and try again.",
                    retryImagePath = savedPath
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Plant analysis failed", e)
                _scanUiState.value = ScanUiState.Error(
                    message = e.localizedMessage ?: "Failed to analyze plant image.",
                    retryImagePath = savedPath
                )
            }
        }
    }

    fun analyzeCapturedFile(tempFile: File) {
        viewModelScope.launch {
            _scanUiState.value = ScanUiState.Analyzing(imagePath = null)
            var savedPath: String? = null
            try {
                val prepared = ImageProcessor.prepareFromFile(getApplication(), tempFile)
                savedPath = prepared.savedFilePath
                _scanUiState.value = ScanUiState.Analyzing(imagePath = savedPath)

                val savedScan = repository.diagnoseAndSave(
                    bitmap = prepared.bitmap,
                    savedImagePath = prepared.savedFilePath,
                    language = _selectedLanguage.value
                )
                _scanUiState.value = ScanUiState.Success(savedScan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Captured plant analysis timed out", e)
                _scanUiState.value = ScanUiState.Error(
                    message = "Diagnosis timed out. Please check your internet connection and try again.",
                    retryImagePath = savedPath
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Captured plant analysis failed", e)
                _scanUiState.value = ScanUiState.Error(
                    message = e.localizedMessage ?: "Failed to analyze captured photo.",
                    retryImagePath = savedPath
                )
            }
        }
    }

    fun retryLastImage(savedImagePath: String) {
        viewModelScope.launch {
            _scanUiState.value = ScanUiState.Analyzing(imagePath = savedImagePath)
            try {
                val bitmap = ImageProcessor.loadBitmapFromSavedPath(savedImagePath)
                val savedScan = repository.diagnoseAndSave(
                    bitmap = bitmap,
                    savedImagePath = savedImagePath,
                    language = _selectedLanguage.value
                )
                _scanUiState.value = ScanUiState.Success(savedScan)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Retry plant analysis timed out", e)
                _scanUiState.value = ScanUiState.Error(
                    message = "Diagnosis timed out again. Please check your signal and retry.",
                    retryImagePath = savedImagePath
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Retry plant analysis failed", e)
                _scanUiState.value = ScanUiState.Error(
                    message = e.localizedMessage ?: "Failed to analyze plant image.",
                    retryImagePath = savedImagePath
                )
            }
        }
    }

    fun resetScanState() {
        _scanUiState.value = ScanUiState.Idle
    }

    fun generateSevenDayPlan(scan: PlantScan, language: AppLanguage) {
        if (_planUiState.value is SevenDayPlanUiState.Loading) return
        viewModelScope.launch {
            _planUiState.value = SevenDayPlanUiState.Loading
            try {
                repository.generateAndSaveSevenDayPlan(scan, language)
                _planUiState.value = SevenDayPlanUiState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "7-day plan generation timed out", e)
                _planUiState.value = SevenDayPlanUiState.Error(
                    "Creating your 7-day care plan timed out. Please try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "7-day plan generation failed", e)
                _planUiState.value = SevenDayPlanUiState.Error(
                    e.localizedMessage ?: "Failed to create 7-day care plan."
                )
            }
        }
    }

    fun dismissPlanError() {
        if (_planUiState.value is SevenDayPlanUiState.Error) {
            _planUiState.value = SevenDayPlanUiState.Idle
        }
    }

    fun resetPlanUiState() {
        _planUiState.value = SevenDayPlanUiState.Idle
    }

    fun toggleCarePlanTask(scan: PlantScan, dayIndex: Int, taskIndex: Int) {
        viewModelScope.launch {
            repository.toggleCarePlanTask(scan, dayIndex, taskIndex)
        }
    }

    fun ensureChatSession(scanId: Long) {
        if (_chatUiState.value.scanId != scanId) {
            _chatUiState.value = PlantChatUiState(scanId = scanId)
        }
    }

    fun sendChatMessage(scan: PlantScan, language: AppLanguage, messageText: String) {
        val trimmed = messageText.trim()
        if (trimmed.isEmpty() || _chatUiState.value.isLoading) return

        val currentMessages = if (_chatUiState.value.scanId == scan.id) {
            _chatUiState.value.messages
        } else {
            emptyList()
        }
        val userMessage = ChatMessage(
            id = UUID.randomUUID().toString(),
            role = ChatRole.USER,
            text = trimmed
        )
        val updatedMessages = currentMessages + userMessage

        _chatUiState.value = PlantChatUiState(
            scanId = scan.id,
            messages = updatedMessages,
            isLoading = true,
            streamingReply = "",
            errorMessage = null,
            failedUserMessage = null
        )

        requestChatReply(
            scan = scan,
            language = language,
            historyPriorToTurn = currentMessages,
            messagesWithUserTurn = updatedMessages,
            userText = trimmed
        )
    }

    fun retryLastChatMessage(scan: PlantScan, language: AppLanguage) {
        val state = _chatUiState.value
        val failedText = state.failedUserMessage ?: return
        if (state.isLoading) return

        val historyPriorToTurn = if (state.messages.lastOrNull()?.role == ChatRole.USER &&
            state.messages.lastOrNull()?.text == failedText
        ) {
            state.messages.dropLast(1)
        } else {
            state.messages
        }
        val messagesWithUserTurn = if (state.messages.lastOrNull()?.role == ChatRole.USER &&
            state.messages.lastOrNull()?.text == failedText
        ) {
            state.messages
        } else {
            state.messages + ChatMessage(
                id = UUID.randomUUID().toString(),
                role = ChatRole.USER,
                text = failedText
            )
        }

        _chatUiState.value = state.copy(
            scanId = scan.id,
            messages = messagesWithUserTurn,
            isLoading = true,
            streamingReply = "",
            errorMessage = null,
            failedUserMessage = null
        )

        requestChatReply(
            scan = scan,
            language = language,
            historyPriorToTurn = historyPriorToTurn,
            messagesWithUserTurn = messagesWithUserTurn,
            userText = failedText
        )
    }

    private fun requestChatReply(
        scan: PlantScan,
        language: AppLanguage,
        historyPriorToTurn: List<ChatMessage>,
        messagesWithUserTurn: List<ChatMessage>,
        userText: String
    ) {
        viewModelScope.launch {
            try {
                val reply = repository.sendPlantChatMessage(
                    scan = scan,
                    language = language,
                    history = historyPriorToTurn,
                    userMessage = userText,
                    onStreamText = { partial ->
                        _chatUiState.value = _chatUiState.value.copy(streamingReply = partial)
                    }
                )
                val assistantMsg = ChatMessage(
                    id = UUID.randomUUID().toString(),
                    role = ChatRole.MODEL,
                    text = reply
                )
                _chatUiState.value = _chatUiState.value.copy(
                    scanId = scan.id,
                    messages = messagesWithUserTurn + assistantMsg,
                    isLoading = false,
                    streamingReply = "",
                    errorMessage = null,
                    failedUserMessage = null
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "PlantPartner chat timed out", e)
                _chatUiState.value = _chatUiState.value.copy(
                    isLoading = false,
                    streamingReply = "",
                    errorMessage = "Response timed out. Please check your connection and retry.",
                    failedUserMessage = userText
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PlantPartner chat failed", e)
                _chatUiState.value = _chatUiState.value.copy(
                    isLoading = false,
                    streamingReply = "",
                    errorMessage = e.localizedMessage ?: "Failed to get a reply from PlantPartner.",
                    failedUserMessage = userText
                )
            }
        }
    }

    fun deleteScan(scan: PlantScan) {
        viewModelScope.launch {
            repository.deleteScan(scan)
        }
    }
}
