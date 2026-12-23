package com.pixel.aicompanion

import android.Manifest
import android.app.ActivityManager
import android.content.pm.PackageManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Debug
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button as Material3Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.pixel.aicompanion.ai.EngineOperationResult
import com.pixel.aicompanion.ai.FakePixelAiEngine
import com.pixel.aicompanion.ai.GenerationEvent
import com.pixel.aicompanion.ai.GgufModelStore
import com.pixel.aicompanion.ai.ModelFormat
import com.pixel.aicompanion.ai.PixelGenerationRequestFactory
import com.pixel.aicompanion.ai.MessageRole
import com.pixel.aicompanion.ai.PixelMessage
import com.pixel.aicompanion.ai.PixelModelDescriptor
import com.pixel.aicompanion.llama.LlamaNativeRuntime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val IDLE_TIMEOUT_MS = 60_000L
private const val RETURN_TO_IDLE_MS = 3_000L

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
        setContent { MaterialTheme { PixelHome() } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@androidx.compose.runtime.Composable
private fun PixelHome() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var interactionState by remember { mutableStateOf(PixelInteractionState.IDLE) }
    var lastActivityAt by remember { androidx.compose.runtime.mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var sleepMode by remember { mutableStateOf(false) }
    val screenAlpha by animateFloatAsState(targetValue = if (sleepMode) 0.22f else 1f, animationSpec = tween(1800), label = "sleepScreenDim")
    val faceAlpha by animateFloatAsState(targetValue = if (sleepMode) 0f else 1f, animationSpec = tween(2200), label = "sleepFaceFade")
    val debugLog = remember(context) { PixelDebugLog(context) }
    val developmentLog = remember(context) { PixelDevelopmentLog(context) }
    var showOptions by remember { mutableStateOf(false) }
    fun registerActivity() {
        val now = SystemClock.elapsedRealtime()
        val idleDuration = (now - lastActivityAt).coerceAtLeast(0L)
        val wasSleeping = sleepMode
        lastActivityAt = now
        sleepMode = false
        if (interactionState == PixelInteractionState.BORED || interactionState == PixelInteractionState.SLEEPY) {
            interactionState = PixelInteractionState.IDLE
        }
        if (wasSleeping) {
            debugLog.record("UI", "sleep_wake_touch", "screen=" + if (showOptions) "options_settings" else "home")
            developmentLog.uiEvent("wake_by_touch", if (showOptions) "options_settings" else "home", idleDuration)
        } else if (showOptions) {
            developmentLog.uiEvent("activity", "options_settings", idleDuration)
        }
    }
    var transcript by remember { mutableStateOf("") }
    var voiceOutputEnabled by remember { mutableStateOf(context.getSharedPreferences("pixel_voice_output", android.content.Context.MODE_PRIVATE).getBoolean("enabled", true)) }
    var voiceOutputStatus by remember { mutableStateOf("Starting offline voice output...") }
    var isSpeaking by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    var voiceMessage by remember { mutableStateOf("Voice recognition stays on-device when an offline speech service is available.") }
    var engineReady by remember { mutableStateOf(false) }
    var conversation by remember { mutableStateOf(listOf<String>()) }
    var modelMessage by remember { mutableStateOf("No local model has been imported.") }
    var isImportingModel by remember { mutableStateOf(false) }
    var importedModelFile by remember { mutableStateOf<File?>(null) }
    var isLoadingLocalModel by remember { mutableStateOf(false) }
    var nativeModelReady by remember { mutableStateOf(false) }
    var debugEnabled by remember { mutableStateOf(debugLog.enabled) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var developmentEnabled by remember { mutableStateOf(developmentLog.enabled) }
    var showDevelopmentLog by remember { mutableStateOf(false) }
    var lastInteractionTime by remember { mutableStateOf("") }
    var canRateLatestInteraction by remember { mutableStateOf(false) }
    val folderAccess = remember(context) { PixelFolderAccess(context) }
    val libraryAccess = folderAccess
    var folderFiles by remember { mutableStateOf(emptyList<PixelFolderFile>()) }
    var folderStatus by remember { mutableStateOf("No folder selected.") }
    var folderPreview by remember { mutableStateOf("") }
    val documentStore = remember(context) { PixelDocumentStore(context) }
    var pdfSearchQuery by remember { mutableStateOf("") }
    var pdfQuestion by remember { mutableStateOf("") }
    var pdfResults by remember { mutableStateOf(emptyList<PixelDocumentSearchResult>()) }
    var libraryDocuments by remember { mutableStateOf(emptyList<PixelStoredDocument>()) }
    var pdfStatus by remember { mutableStateOf("No PDFs indexed yet.") }
    var libraryBackupStatus by remember { mutableStateOf("SQLite backup has not been saved yet.") }
    var libraryLocationStatus by remember { mutableStateOf("No database backup folder selected.") }
    var isSavingLibraryBackup by remember { mutableStateOf(false) }
    var isRestoringLibraryBackup by remember { mutableStateOf(false) }
    var showRestoreConfirmation by remember { mutableStateOf(false) }
    var selectedRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var isIndexingPdf by remember { mutableStateOf(false) }

    // Temporary development engine. It proves the app-to-engine connection;
    // it is not a real language model and must be replaced before user testing.
    val aiEngine = remember { FakePixelAiEngine() }

    val voiceOutput = remember(context) {
        PixelVoiceOutput(context, onReady = { ready, message ->
            voiceOutputStatus = message
            debugLog.record("VOICE_OUTPUT", "initialised", "ready=$ready; $message")
            developmentLog.systemEvent(event = "voice_output_initialised", outcome = if (ready) "success" else "unavailable", detail = message)
        }, onStarted = {
            isSpeaking = true
            interactionState = PixelInteractionState.RESPONDING
            lastActivityAt = SystemClock.elapsedRealtime()
            debugLog.record("VOICE_OUTPUT", "speech_started")
            developmentLog.systemEvent(event = "voice_output_started", outcome = "success")
        }, onCompleted = { durationMs ->
            isSpeaking = false
            voiceOutputStatus = "Pixel finished speaking."
            debugLog.record("VOICE_OUTPUT", "speech_completed", "duration_ms=$durationMs")
            developmentLog.systemEvent(event = "voice_output_completed", durationMs = durationMs, outcome = "success")
        }, onStopped = {
            isSpeaking = false
            voiceOutputStatus = "Pixel stopped speaking."
            debugLog.record("VOICE_OUTPUT", "speech_stopped")
            developmentLog.systemEvent(event = "voice_output_stopped", outcome = "stopped")
        }, onFailure = { message ->
            isSpeaking = false
            voiceOutputStatus = message
            debugLog.record("ERROR", "voice_output_failed", message)
            developmentLog.systemEvent(event = "voice_output_failed", outcome = "failed", detail = message)
        })
    }
    DisposableEffect(voiceOutput) { onDispose { voiceOutput.shutdown() } }

    LaunchedEffect(Unit) {
        runCatching {
            folderFiles = folderAccess.listFiles()
            libraryDocuments = withContext(Dispatchers.IO) { documentStore.listDocuments() }
            if (folderAccess.savedUri() != null) {
                runCatching { folderAccess.ensurePixelStructure() }
                libraryLocationStatus = "Using the selected Pixel Folder for all managed storage."
            }
            if (folderAccess.savedUri() != null) {
                folderStatus = "Saved folder access active. Found ${folderFiles.size} files."
            }
        }.onFailure {
            folderStatus = "Saved folder access is no longer available. Choose the folder again."
            debugLog.record("ERROR", "folder_restore_failed", it.message ?: "unknown")
        }
    }

    LaunchedEffect(aiEngine) {
        val result = aiEngine.load(
            PixelModelDescriptor(
                id = "pixel-fake-engine",
                displayName = "Pixel development engine",
                family = "test",
                format = ModelFormat.OTHER
            )
        )
        engineReady = result is EngineOperationResult.Success
        voiceMessage = if (engineReady) {
            "Pixel engine connected (test mode). Real AI is not installed yet."
        } else {
            "Pixel's AI engine could not start."
        }
    }

    fun submitPrompt(rawPrompt: String, includeHistory: Boolean = true, documentSource: String? = null) {
        val prompt = rawPrompt.trim()
        if (prompt.isEmpty()) return
        if (!nativeModelReady) {
            voiceMessage = "Load your local GGUF model before asking Pixel questions. Document search works without the model, but question answering needs local AI."
            debugLog.record("CHAT", "generation_blocked_model_not_loaded", "chars=${prompt.length}")
            interactionState = PixelInteractionState.ERROR
            return
        }
        if (!engineReady) {
            voiceMessage = "Pixel is still starting. Please try again in a moment."
            return
        }

        draft = ""
        transcript = prompt
        debugLog.record("CHAT", "generation_start", "chars=${prompt.length}; local_model=${nativeModelReady}")
        conversation = conversation + "You: $prompt"
        interactionState = PixelInteractionState.THINKING
        lastInteractionTime = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", java.util.Locale.UK).format(java.util.Date())
        val interactionId = lastInteractionTime
        canRateLatestInteraction = false

        scope.launch {
            if (nativeModelReady) {
                voiceMessage = "Pixel is thinking with its local model..."
                val recentMessages = if (includeHistory) {
                    conversation.takeLast(8).mapNotNull { line ->
                        when {
                            line.startsWith("You: ") -> PixelMessage(MessageRole.USER, line.removePrefix("You: "))
                            line.startsWith("Pixel: ") -> PixelMessage(MessageRole.ASSISTANT, line.removePrefix("Pixel: "))
                            else -> null
                        }
                    }
                } else {
                    listOf(PixelMessage(MessageRole.USER, prompt))
                }
                val request = PixelGenerationRequestFactory.create(
                    messages = recentMessages,
                    maxNewTokens = 128
                )
                val generationStartedAt = SystemClock.elapsedRealtime()
                debugLog.record("MODEL", "generation_started", "messages=${request.messages.size}; context=512; max_output=${request.maxNewTokens}")
                val result = withContext(Dispatchers.IO) {
                    LlamaNativeRuntime.generate(
                        request.messages.map { it.role.name.lowercase() to it.content },
                        request.maxNewTokens,
                        request.temperature
                    )
                }
                result.fold(
                    onSuccess = { answer ->
                        val elapsedMs = SystemClock.elapsedRealtime() - generationStartedAt
                        debugLog.record("MODEL", "generation_completed", "duration_ms=${elapsedMs}; output_chars=${answer.length}")
                        val usedMemoryMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024)
                        developmentLog.interaction(
                            question = prompt,
                            answer = answer,
                            model = importedModelFile?.name ?: "loaded GGUF (filename unavailable)",
                            durationMs = elapsedMs,
                            outcome = "success",
                            interactionId = interactionId,
                            documentSources = listOfNotNull(documentSource),
                            appHeapUsedMb = usedMemoryMb,
                            contextCapacity = 512,
                            requestMessages = request.messages.size,
                            maxNewTokens = request.maxNewTokens
                        )
                        canRateLatestInteraction = true
                        conversation = conversation + "Pixel: $answer"
                        voiceMessage = "Answered by the local model. No network connection was used."
                        interactionState = PixelInteractionState.RESPONDING
                        if (voiceOutputEnabled) voiceOutput.speak(answer)
                    },
                    onFailure = { error ->
                        val elapsedMs = SystemClock.elapsedRealtime() - generationStartedAt
                        debugLog.record("ERROR", "generation_failed", "duration_ms=${elapsedMs}; ${error.message ?: error.javaClass.simpleName}")
                        developmentLog.interaction(
                            question = prompt,
                            answer = null,
                            model = importedModelFile?.name ?: "loaded GGUF (filename unavailable)",
                            durationMs = elapsedMs,
                            outcome = "failed",
                            interactionId = lastInteractionTime,
                            documentSources = listOfNotNull(documentSource),
                            contextCapacity = 512,
                            requestMessages = request.messages.size,
                            maxNewTokens = request.maxNewTokens,
                            error = error.message ?: error.javaClass.simpleName
                        )
                        canRateLatestInteraction = true
                        voiceMessage = error.message ?: "The local model could not generate an answer."
                        interactionState = PixelInteractionState.ERROR
                    }
                )
            } else {
                val answer = StringBuilder()
                aiEngine.generate(
                    PixelGenerationRequestFactory.create(
                        messages = listOf(PixelMessage(MessageRole.USER, prompt))
                    )
                ).collect { event ->
                    when (event) {
                        is GenerationEvent.Token -> answer.append(event.text)
                        is GenerationEvent.Failed -> {
                            voiceMessage = event.message
                            interactionState = PixelInteractionState.ERROR
                        }
                        GenerationEvent.Completed -> {
                            conversation = conversation + "Pixel: $answer"
                            voiceMessage = "Test engine replied. This is a placeholder, not an AI-generated answer."
                            interactionState = PixelInteractionState.RESPONDING
                            if (voiceOutputEnabled) voiceOutput.speak(answer.toString())
                        }
                    }
                }
            }
        }
    }

    fun memorySnapshot(): String {
        val runtime = Runtime.getRuntime()
        val javaHeapUsedMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
        val nativeHeapMb = Debug.getNativeHeapAllocatedSize() / (1024 * 1024)
        val processPssMb = Debug.getPss() / 1024
        val memoryInfo = ActivityManager.MemoryInfo()
        val activityManager = context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as? ActivityManager
        activityManager?.getMemoryInfo(memoryInfo)
        val availableRamMb = if (activityManager != null) memoryInfo.availMem / (1024 * 1024) else -1L
        return "java_heap_used_mb=${javaHeapUsedMb}; native_heap_allocated_mb=${nativeHeapMb}; process_pss_mb=${processPssMb}; system_available_ram_mb=${availableRamMb}; low_memory=${memoryInfo.lowMemory}"
    }

    fun sourceFileSize(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) cursor.getLong(sizeColumn) else null
            } else null
        }
    }.getOrNull()

    fun indexPdf(file: PixelFolderFile) {
        scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            val sourceSize = sourceFileSize(file.uri)
            var stage = "start"
            var copiedBytes = 0L
            debugLog.record("PDF", "index_button_pressed", "file=${file.name}; model_loaded=${nativeModelReady}; size_bytes=${sourceSize ?: "unknown"}; ${memorySnapshot()}")
            developmentLog.documentPipelineEvent("index_started", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, memoryDetail = memorySnapshot())
            if (nativeModelReady) {
                pdfStatus = "Unload the local model before indexing a PDF. This reduces memory use."
                debugLog.record("PDF", "index_blocked_model_loaded", "file=${file.name}")
                developmentLog.documentPipelineEvent("index_blocked", "pdf", file.name, "model_check", sourceFileSizeBytes = sourceSize, outcome = "blocked", error = "Local model is loaded")
                return@launch
            }
            isIndexingPdf = true
            pdfStatus = "Preparing ${file.name}..."
            try {
                stage = "copy_source"
                developmentLog.documentPipelineEvent("stage_started", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, memoryDetail = memorySnapshot())
                val extraction = withContext(Dispatchers.IO) {
                    val temporaryPdf = File(context.cacheDir, "pixel-import-${System.currentTimeMillis()}.pdf")
                    try {
                        val input = context.contentResolver.openInputStream(file.uri)
                            ?: error("Android could not open this PDF.")
                        input.use { source ->
                            temporaryPdf.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val count = source.read(buffer)
                                    if (count < 0) break
                                    copiedBytes += count
                                    require(copiedBytes <= PixelPdfReader.MAX_FILE_BYTES) {
                                        "This first PDF reader supports files up to 40 MB."
                                    }
                                    output.write(buffer, 0, count)
                                }
                            }
                        }
                        debugLog.record("PDF", "source_copy_completed", "file=${file.name}; bytes=${copiedBytes}")
                        developmentLog.documentPipelineEvent("stage_completed", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, outcome = "success", memoryDetail = memorySnapshot())
                        stage = "extract_pdf"
                        developmentLog.documentPipelineEvent("stage_started", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, memoryDetail = memorySnapshot())
                        PixelPdfReader.extract(context, temporaryPdf)
                    } finally {
                        temporaryPdf.delete()
                    }
                }
                val extractionDuration = SystemClock.elapsedRealtime() - startedAt
                debugLog.record("PDF", "extraction_completed", "file=${file.name}; pages=${extraction.pageCount}; chunks=${extraction.chunks.size}; chars=${extraction.extractedCharacters}; bytes=${copiedBytes}; duration_ms=${extractionDuration}")
                developmentLog.documentPipelineEvent("stage_completed", "pdf", file.name, "extract_pdf", sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = extractionDuration, pageCount = extraction.pageCount, chunkCount = extraction.chunks.size, extractedCharacters = extraction.extractedCharacters, outcome = "success", detail = "pages_without_selectable_text=${extraction.pagesWithoutSelectableText}", memoryDetail = memorySnapshot())

                stage = "save_database"
                developmentLog.documentPipelineEvent("stage_started", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, pageCount = extraction.pageCount, chunkCount = extraction.chunks.size, memoryDetail = memorySnapshot())
                val chunkCount = withContext(Dispatchers.IO) {
                    documentStore.indexPdf(file.name, extraction, sourceUri = file.uri.toString())
                }
                libraryDocuments = withContext(Dispatchers.IO) { documentStore.listDocuments() }
                val stored = libraryDocuments.firstOrNull { it.name == file.name }
                debugLog.record("PDF", "database_save_completed", "file=${file.name}; chunks=${chunkCount}; document_found=${stored != null}; library_count=${libraryDocuments.size}")
                developmentLog.documentPipelineEvent("stage_completed", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = SystemClock.elapsedRealtime() - startedAt, pageCount = extraction.pageCount, chunkCount = chunkCount, extractedCharacters = extraction.extractedCharacters, outcome = if (stored != null) "success" else "catalogue_entry_missing", memoryDetail = memorySnapshot())

                stage = "export_markdown"
                val exportStatus = if (stored == null) {
                    " Internal index saved, but Pixel could not locate its catalogue entry for export."
                } else {
                    val exportResult = withContext(Dispatchers.IO) {
                        runCatching {
                            val (_, markdown) = documentStore.exportDocumentMarkdown(stored.id)
                            folderAccess.writeLibraryMarkdown(file.name, markdown, stored.priority.value)
                        }
                    }
                    exportResult.fold(
                        onSuccess = { " Saved extracted text to $it." },
                        onFailure = {
                            debugLog.record("PDF", "markdown_export_failed", "file=${file.name}; ${it.message ?: "unknown"}")
                            " Internal index saved, but folder export failed: ${it.message ?: "write permission unavailable"}. Re-select the folder and allow editing."
                        }
                    )
                }
                pdfStatus = "Indexed ${file.name}: ${extraction.pageCount} pages, $chunkCount searchable sections, ${extraction.extractedCharacters} text characters. Pages without selectable text: ${extraction.pagesWithoutSelectableText}.$exportStatus"
                debugLog.record("PDF", "indexed", "pages=${extraction.pageCount}; chunks=$chunkCount; chars=${extraction.extractedCharacters}")
                developmentLog.documentPipelineEvent("index_completed", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = SystemClock.elapsedRealtime() - startedAt, pageCount = extraction.pageCount, chunkCount = chunkCount, extractedCharacters = extraction.extractedCharacters, outcome = "success", detail = "library_document_count=${libraryDocuments.size}; export_status=$exportStatus", memoryDetail = memorySnapshot())
                developmentLog.documentEvent(
                    event = "indexed",
                    document = file.name,
                    matches = chunkCount,
                    detail = "pages=${extraction.pageCount}; extracted_characters=${extraction.extractedCharacters}; pages_without_text=${extraction.pagesWithoutSelectableText}"
                )
            } catch (error: OutOfMemoryError) {
                val message = "Not enough memory to index this PDF. Close other apps and try again with a smaller file."
                pdfStatus = message
                debugLog.record("ERROR", "pdf_index_out_of_memory", "file=${file.name}; stage=${stage}; bytes_copied=${copiedBytes}; ${memorySnapshot()}")
                developmentLog.documentPipelineEvent("index_failed", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = SystemClock.elapsedRealtime() - startedAt, outcome = "out_of_memory", error = message, memoryDetail = memorySnapshot())
            } catch (error: OutOfMemoryError) {
                val message = "Not enough memory to index this EPUB. Close other apps and try again with a smaller file."
                pdfStatus = message
                debugLog.record("ERROR", "epub_index_out_of_memory", "file=${file.name}; stage=${stage}; bytes_copied=${copiedBytes}; ${memorySnapshot()}")
                developmentLog.documentPipelineEvent("index_failed", "epub", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = SystemClock.elapsedRealtime() - startedAt, outcome = "out_of_memory", error = message, memoryDetail = memorySnapshot())
            } catch (error: Exception) {
                val message = error.message ?: error.javaClass.simpleName
                pdfStatus = message
                debugLog.record("ERROR", "pdf_index_failed", "file=${file.name}; stage=${stage}; bytes_copied=${copiedBytes}; ${message}")
                developmentLog.documentPipelineEvent("index_failed", "pdf", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = SystemClock.elapsedRealtime() - startedAt, outcome = "failed", error = message, memoryDetail = memorySnapshot())
            } finally {
                isIndexingPdf = false
            }
        }
    }

    fun indexEpub(file: PixelFolderFile) {
        scope.launch {
            val startedAt = SystemClock.elapsedRealtime()
            val sourceSize = sourceFileSize(file.uri)
            var stage = "start"
            var copiedBytes = 0L
            debugLog.record("EPUB", "index_button_pressed", "file=${file.name}; model_loaded=${nativeModelReady}; size_bytes=${sourceSize ?: "unknown"}")
            developmentLog.documentPipelineEvent("index_started", "epub", file.name, stage, sourceFileSizeBytes = sourceSize)
            if (nativeModelReady) {
                pdfStatus = "Unload the local model before indexing an EPUB. This reduces memory use."
                debugLog.record("EPUB", "index_blocked_model_loaded", "file=${file.name}")
                developmentLog.documentPipelineEvent("index_blocked", "epub", file.name, "model_check", sourceFileSizeBytes = sourceSize, outcome = "blocked", error = "Local model is loaded")
                return@launch
            }
            isIndexingPdf = true
            pdfStatus = "Preparing ${file.name}..."
            try {
                stage = "copy_source"
                developmentLog.documentPipelineEvent("stage_started", "epub", file.name, stage, sourceFileSizeBytes = sourceSize)
                val extraction = withContext(Dispatchers.IO) {
                    val temporaryEpub = File(context.cacheDir, "pixel-import-${System.currentTimeMillis()}.epub")
                    try {
                        val input = context.contentResolver.openInputStream(file.uri)
                            ?: error("Android could not open this EPUB.")
                        input.use { source ->
                            temporaryEpub.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                while (true) {
                                    val count = source.read(buffer)
                                    if (count < 0) break
                                    copiedBytes += count
                                    require(copiedBytes <= PixelEpubReader.MAX_FILE_BYTES) {
                                        "This first EPUB reader supports files up to 30 MB."
                                    }
                                    output.write(buffer, 0, count)
                                }
                            }
                        }
                        debugLog.record("EPUB", "source_copy_completed", "file=${file.name}; bytes=${copiedBytes}")
                        developmentLog.documentPipelineEvent("stage_completed", "epub", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, outcome = "success")
                        stage = "extract_epub"
                        developmentLog.documentPipelineEvent("stage_started", "epub", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, memoryDetail = memorySnapshot())
                        PixelEpubReader.extract(temporaryEpub)
                    } finally {
                        temporaryEpub.delete()
                    }
                }
                stage = "save_database"
                val adapted = PixelPdfExtraction(
                    pageCount = extraction.chapterCount,
                    chunks = extraction.chunks,
                    extractedCharacters = extraction.extractedCharacters,
                    pagesWithoutSelectableText = 0
                )
                val chunkCount = withContext(Dispatchers.IO) {
                    documentStore.indexPdf(file.name, adapted, sourceUri = file.uri.toString(), title = extraction.title, author = extraction.author)
                }
                libraryDocuments = withContext(Dispatchers.IO) { documentStore.listDocuments() }
                val stored = libraryDocuments.firstOrNull { it.name == file.name }
                val exportStatus = if (stored == null) {
                    " Internal index saved, but Pixel could not locate its catalogue entry for export."
                } else {
                    val exportResult = withContext(Dispatchers.IO) {
                        runCatching {
                            val (_, markdown) = documentStore.exportDocumentMarkdown(stored.id)
                            folderAccess.writeLibraryMarkdown(file.name, markdown, stored.priority.value)
                        }
                    }
                    exportResult.fold(
                        onSuccess = { " Saved extracted text to $it." },
                        onFailure = { " Internal index saved, but folder export failed: ${it.message ?: "write permission unavailable"}. Re-select the folder and allow editing." }
                    )
                }
                pdfStatus = "Indexed EPUB ${file.name}: ${extraction.chapterCount} chapters, $chunkCount searchable sections, ${extraction.extractedCharacters} text characters. Title: ${extraction.title}. Author: ${extraction.author.ifBlank { "not supplied" }}.$exportStatus"
                debugLog.record("EPUB", "indexed", "chapters=${extraction.chapterCount}; chunks=$chunkCount; chars=${extraction.extractedCharacters}")
                developmentLog.documentPipelineEvent("index_completed", "epub", file.name, "export_markdown", sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = SystemClock.elapsedRealtime() - startedAt, pageCount = extraction.chapterCount, chunkCount = chunkCount, extractedCharacters = extraction.extractedCharacters, outcome = "success", detail = "library_document_count=${libraryDocuments.size}; title=${extraction.title}", memoryDetail = memorySnapshot())
                developmentLog.documentEvent(
                    event = "epub_indexed",
                    document = file.name,
                    matches = chunkCount,
                    detail = "chapters=${extraction.chapterCount}; title=${extraction.title}; extracted_characters=${extraction.extractedCharacters}"
                )
            } catch (error: Exception) {
                val message = error.message ?: error.javaClass.simpleName
                pdfStatus = message
                debugLog.record("ERROR", "epub_index_failed", "file=${file.name}; stage=${stage}; bytes_copied=${copiedBytes}; ${message}")
                developmentLog.documentPipelineEvent("index_failed", "epub", file.name, stage, sourceFileSizeBytes = sourceSize, bytesCopied = copiedBytes, durationMs = SystemClock.elapsedRealtime() - startedAt, outcome = "failed", error = message)
            } finally {
                isIndexingPdf = false
            }
        }
    }

    fun saveLibraryDatabaseBackup() {
        scope.launch {
            if (libraryAccess.savedUri() == null) {
                libraryBackupStatus = "Choose a writable database backup folder first."
                return@launch
            }
            isSavingLibraryBackup = true
            libraryBackupStatus = "Creating a consistent SQLite backup..."
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    libraryAccess.writeLibraryDatabase { output ->
                        documentStore.exportDatabaseSnapshot(output)
                    }
                }
            }
            libraryBackupStatus = result.fold(
                onSuccess = { "Database backup saved to $it." },
                onFailure = { "Backup failed: ${it.message ?: "unknown error"}. Check folder write permission and free space." }
            )
            isSavingLibraryBackup = false
        }
    }

    fun restoreLibraryDatabase(uri: Uri) {
        scope.launch {
            isRestoringLibraryBackup = true
            libraryBackupStatus = "Validating and restoring the selected backup..."
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Android could not open the selected backup.")
                    input.use { documentStore.restoreDatabase(it) }
                    documentStore.listDocuments()
                }
            }
            result.fold(
                onSuccess = { restored ->
                    libraryDocuments = restored
                    pdfResults = emptyList()
                    libraryBackupStatus = "Restore complete. " + restored.size + " documents are now in Pixel's library."
                    pdfStatus = "Library restored from the selected backup."
                },
                onFailure = {
                    libraryBackupStatus = "Restore failed: " + (it.message ?: "unknown error") + ". The existing library was kept."
                }
            )
            isRestoringLibraryBackup = false
        }
    }

    fun searchPdfs() {
        if (pdfSearchQuery.isBlank()) return
        scope.launch {
            pdfStatus = "Searching the local document library..."
            val results = withContext(Dispatchers.IO) {
                documentStore.search(pdfSearchQuery)
            }
            pdfResults = results
            libraryDocuments = withContext(Dispatchers.IO) { documentStore.listDocuments() }
            pdfStatus = if (results.isEmpty()) {
                "No matching passages. Search uses all words in the query."
            } else {
                "Found ${results.size} matching passages in the local index."
            }
            debugLog.record("PDF", "search_completed", "query_chars=${pdfSearchQuery.length}; results=${results.size}")
            developmentLog.documentEvent(
                event = "search",
                query = pdfSearchQuery,
                pages = results.map { it.pageNumber }.distinct(),
                matches = results.size,
                detail = "documents=${results.map { it.documentName }.distinct().joinToString()}"
            )
        }
    }

    fun displayNameFor(uri: Uri): String {
        val cursor = context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex >= 0) return it.getString(nameIndex)
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "selected-model.gguf"
    }

    fun importSelectedModel(uri: Uri) {
        scope.launch {
            isImportingModel = true
            modelMessage = "Importing model into Pixel's private storage..."
            try {
                val imported = withContext(Dispatchers.IO) {
                    val name = displayNameFor(uri)
                    require(name.endsWith(".gguf", ignoreCase = true)) {
                        "Select a file with the .gguf extension."
                    }
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Android could not open the selected file.")
                    GgufModelStore(File(context.filesDir, "models")).importModel(input, name)
                }
                importedModelFile = imported.file
                modelMessage = "Imported: ${imported.descriptor.displayName}. Select Load model to test native loading."
            } catch (error: Exception) {
                modelMessage = error.message ?: "Pixel could not import this model."
            } finally {
                isImportingModel = false
            }
        }
    }

    val modelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importSelectedModel(uri)
    }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            runCatching {
                folderAccess.remember(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                val createdFolders = folderAccess.ensurePixelStructure()
                folderFiles = folderAccess.listFiles()
                libraryLocationStatus = "Pixel Folder ready. Created/checked " + createdFolders.size + " managed folders."
                folderStatus = "Folder access granted. Found ${folderFiles.size} files."
                folderPreview = ""
                debugLog.record("FOLDER", "permission_granted", "files=${folderFiles.size}")
            }.onFailure {
                folderStatus = "Could not access this folder: ${it.message}"
                debugLog.record("ERROR", "folder_access_failed", it.message ?: "unknown")
            }
        }
    }

    val exportDiagnostics = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                debugLog.exportFile().inputStream().use { it.copyTo(output) }
            }
        }
    }

    val exportDevelopmentLog = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-ndjson")
    ) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                developmentLog.exportFile().takeIf { it.exists() }?.inputStream()?.use { it.copyTo(output) }
            }
        }
    }

    val libraryRestorePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedRestoreUri = uri
            showRestoreConfirmation = true
        }
    }

    val voiceInput = remember(context) {
        PixelVoiceInput(
            context = context,
            onStateChanged = {
                interactionState = it
                debugLog.record("VOICE", "state_changed", it.name)
            },
            onPartialResult = {
                if (it.isNotBlank()) {
                    transcript = it
                    debugLog.record("VOICE", "partial_result", "chars=${it.length}")
                }
            },
            onFinalResult = {
                transcript = it
                voiceMessage = "Speech recognised. Sending the text to Pixel..."
                debugLog.record("VOICE", "final_result", "chars=${it.length}")
                submitPrompt(it)
            },
            onFailure = {
                voiceMessage = it
                debugLog.record("ERROR", "voice_recognition_failed", it)
            }
        )
    }
    DisposableEffect(voiceInput) {
        onDispose { voiceInput.destroy() }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceMessage = "Microphone permission granted. Starting on-device recognition."
            voiceInput.start()
        } else {
            voiceMessage = "Microphone permission was denied. You can still type to Pixel."
            interactionState = PixelInteractionState.IDLE
        }
    }

    LaunchedEffect(lastActivityAt, interactionState) {
        when (interactionState) {
            PixelInteractionState.IDLE -> {
                delay(IDLE_TIMEOUT_MS)
                if (SystemClock.elapsedRealtime() - lastActivityAt >= IDLE_TIMEOUT_MS) interactionState = PixelInteractionState.BORED
            }
            PixelInteractionState.BORED -> {
                delay(IDLE_TIMEOUT_MS)
                if (SystemClock.elapsedRealtime() - lastActivityAt >= IDLE_TIMEOUT_MS * 2) interactionState = PixelInteractionState.SLEEPY
            }
            PixelInteractionState.SLEEPY -> {
                delay(IDLE_TIMEOUT_MS)
                if (SystemClock.elapsedRealtime() - lastActivityAt >= IDLE_TIMEOUT_MS * 3) {
                    sleepMode = true
                    debugLog.record("UI", "sleep_entered", "screen=" + if (showOptions) "options_settings" else "home")
                    developmentLog.uiEvent("sleep_entered", if (showOptions) "options_settings" else "home", SystemClock.elapsedRealtime() - lastActivityAt)
                }
            }
            PixelInteractionState.RESPONDING, PixelInteractionState.ERROR -> {
                if (interactionState == PixelInteractionState.RESPONDING) while (isSpeaking) delay(100)
                delay(RETURN_TO_IDLE_MS)
                interactionState = PixelInteractionState.IDLE
                lastActivityAt = SystemClock.elapsedRealtime()
            }
            else -> Unit
        }
    }

    val status = interactionState.name.lowercase()
        .replace('_', ' ')
        .replaceFirstChar { it.uppercase() }

    if (showRestoreConfirmation) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = {
                showRestoreConfirmation = false
                selectedRestoreUri = null
            },
            title = { Text("Restore Pixel Library?") },
            text = { Text("This replaces the current document library with the selected backup. Pixel checks the SQLite integrity and database version first. Continue only if this is the backup you want.") },
            confirmButton = {
                PixelButton(onClick = {
                    val uri = selectedRestoreUri
                    showRestoreConfirmation = false
                    selectedRestoreUri = null
                    if (uri != null) restoreLibraryDatabase(uri)
                }) { Text("Restore") }
            },
            dismissButton = {
                PixelButton(onClick = {
                    showRestoreConfirmation = false
                    selectedRestoreUri = null
                }) { Text("Cancel") }
            }
        )
    }

    Surface(
        Modifier.fillMaxSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    registerActivity()
                }
            }
            .graphicsLayer { alpha = screenAlpha },
        color = Color.Black
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .then(if (showOptions) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            if (showOptions) {
                Text("OPTIONS & SETTINGS", color = Color.White, fontSize = 20.sp)
                Text("Pixel version: " + (context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "Unknown"), color = Color.LightGray, fontSize = 12.sp)
                Text("Manage Pixel's existing features and configuration.", color = Color.LightGray, fontSize = 11.sp)
                PixelButton(onClick = { showOptions = false }) { Text("Back to Pixel") }
                Spacer(Modifier.height(8.dp))
            SettingsPanel(title = "VOICE OUTPUT", description = "Pixel reads answers aloud using an installed offline Android speech voice.") {
                Text(voiceOutputStatus, color = Color.LightGray, fontSize = 10.sp)
                PixelButton(onClick = {
                    voiceOutputEnabled = !voiceOutputEnabled
                    context.getSharedPreferences("pixel_voice_output", android.content.Context.MODE_PRIVATE).edit().putBoolean("enabled", voiceOutputEnabled).apply()
                    if (!voiceOutputEnabled) { voiceOutput.stop(); voiceOutputStatus = "Spoken responses are off." }
                    else voiceOutputStatus = "Spoken responses are on. " + voiceOutput.availabilityMessage()
                    debugLog.record("VOICE_OUTPUT", "setting_changed", "enabled=$voiceOutputEnabled")
                    developmentLog.systemEvent(event = "voice_output_setting_changed", outcome = if (voiceOutputEnabled) "enabled" else "disabled")
                }) { Text(if (voiceOutputEnabled) "Turn spoken responses off" else "Turn spoken responses on") }
                PixelButton(onClick = {
                    val latest = conversation.lastOrNull { it.startsWith("Pixel: ") }?.removePrefix("Pixel: ").orEmpty()
                    if (latest.isNotBlank()) voiceOutput.speak(latest)
                }, enabled = voiceOutputEnabled && conversation.any { it.startsWith("Pixel: ") }) { Text("Replay last answer") }
                PixelButton(onClick = { voiceOutput.stop() }, enabled = isSpeaking) { Text("Stop speaking") }
            }
            SettingsPanel(title = "VOICE & INTERACTION", description = "Microphone input and on-device speech recognition.") {
                PixelButton(
                    onClick = {
                        if (voiceInput.isListening) {
                            voiceInput.stop()
                            voiceMessage = "Finishing speech recognition..."
                        } else {
                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (granted) voiceInput.start() else microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF303134))
                ) { Text(if (voiceInput.isListening) "Finish speaking" else "Talk to Pixel", color = Color.White) }
                Text(voiceMessage, color = Color.LightGray, fontSize = 10.sp)
                if (transcript.isNotBlank()) Text("Heard: $transcript", color = Color.White, fontSize = 11.sp)
            }
            SettingsPanel(title = "PIXEL FOLDER ACCESS", description = "Choose and manage the single folder used by Pixel.") {
            Text("FOLDER ACCESS", color = Color.White, fontSize = 14.sp)
            Text(folderStatus, color = Color.LightGray, fontSize = 11.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton(
                    onClick = { folderPicker.launch(folderAccess.savedUri()) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF555555))
                ) { Text("Choose Pixel Folder", color = Color.White) }
                PixelButton(
                    onClick = {
                        folderAccess.revoke()
                        folderFiles = emptyList()
                        folderPreview = ""
                        folderStatus = "Folder access revoked."
                        debugLog.record("FOLDER", "permission_revoked")
                    },
                    enabled = folderAccess.savedUri() != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF555555))
                ) { Text("Revoke", color = Color.White) }
            }
            folderFiles.forEach { file ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(file.name, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    PixelButton(
                        onClick = {
                            when {
                                file.name.endsWith(".pdf", ignoreCase = true) -> indexPdf(file)
                                file.name.endsWith(".epub", ignoreCase = true) -> indexEpub(file)
                                else -> runCatching {
                                    folderPreview = folderAccess.readText(file)
                                    folderStatus = "Read ${file.name} (${folderPreview.length} characters)."
                                    debugLog.record("FOLDER", "file_read", "name=${file.name}; chars=${folderPreview.length}")
                                }.onFailure {
                                    folderStatus = it.message ?: "Could not read this file."
                                    debugLog.record("ERROR", "file_read_failed", it.message ?: "unknown")
                                }
                            }
                        },
                        enabled = !isIndexingPdf
                    ) {
                        Text(
                            when {
                                file.name.endsWith(".pdf", ignoreCase = true) -> "Index PDF"
                                file.name.endsWith(".epub", ignoreCase = true) -> "Index EPUB"
                                else -> "Read"
                            }
                        )
                    }
                }
            }
            if (folderPreview.isNotBlank()) {
                Text(folderPreview.take(1200), color = Color.LightGray, fontSize = 10.sp)
                PixelButton(onClick = {
                    submitPrompt("Use this short excerpt from the selected file to answer. File content:\\n${folderPreview.take(500)}\\n\\nPlease summarise the information.")
                }) { Text("Ask Pixel to summarise") }
            }

            }
            Spacer(Modifier.height(14.dp))
            SettingsPanel(title = "LOCAL AI MODEL", description = "Import, load and manage the local language model.") {
            Text("LOCAL AI MODEL", color = Color.White, fontSize = 14.sp)
            Text(modelMessage, color = Color.LightGray, fontSize = 11.sp)
            PixelButton(
                onClick = { modelPicker.launch(arrayOf("*/*")) },
                enabled = !isImportingModel,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF555555))
            ) {
                Text(if (isImportingModel) "Importing..." else "Import GGUF model", color = Color.White)
            }
            PixelButton(
                onClick = {
                    val file = importedModelFile
                    if (file != null) {
                        scope.launch {
                            isLoadingLocalModel = true
                            modelMessage = "Loading model with llama.cpp. This can take time and use substantial memory."
                            val loadStartedAt = SystemClock.elapsedRealtime()
                            val result = withContext(Dispatchers.IO) {
                                runCatching { LlamaNativeRuntime.loadModel(file, contextSize = 512).getOrThrow() }
                            }
                            modelMessage = result.getOrElse { "Native model load failed: ${it.message ?: "unknown error"}" }
                            nativeModelReady = result.isSuccess
                            val loadDurationMs = SystemClock.elapsedRealtime() - loadStartedAt
                            debugLog.record("MODEL", if (nativeModelReady) "model_loaded" else "model_load_failed", "duration_ms=$loadDurationMs; $modelMessage")
                            val heapUsedMb = (Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) / (1024 * 1024)
                            developmentLog.systemEvent(
                                event = "model_load",
                                model = file.name,
                                durationMs = loadDurationMs,
                                outcome = if (nativeModelReady) "success" else "failed",
                                appHeapUsedMb = heapUsedMb,
                                detail = modelMessage
                            )
                            if (nativeModelReady) {
                                voiceMessage = "Local model loaded. Pixel can now generate answers on this device."
                            }
                            isLoadingLocalModel = false
                        }
                    }
                },
                enabled = importedModelFile != null && !isLoadingLocalModel,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF555555))
            ) {
                Text(if (isLoadingLocalModel) "Loading model..." else "Load model (experimental)", color = Color.White)
            }
            PixelButton(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { runCatching { LlamaNativeRuntime.unloadModel() } }
                        nativeModelReady = false
                        modelMessage = "Native model unloaded. The test engine is active."
                    }
                },
                enabled = importedModelFile != null && !isLoadingLocalModel,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF555555))
            ) { Text("Unload model", color = Color.White) }
            Text(
                if (nativeModelReady) "Local generation is ready. Responses run on this device; this first version returns each answer after generation." else "Loading only until a model is ready. Use a small model on this 4 GB RAM phone.",
                color = Color.LightGray,
                fontSize = 10.sp
            )
            }
            Spacer(Modifier.height(14.dp))
            SettingsPanel(title = "PIXEL DOCUMENT LIBRARY", description = "Search, organise, export and back up your documents.") {
            Text("PIXEL DOCUMENT LIBRARY AND SEARCH", color = Color.White, fontSize = 14.sp)
            Text(
                "One selected Pixel Folder contains Import, Debug, SQLite Backup, Extracted Data, Export and Pixel settings. The live SQLite database remains private to the app; portable backups are saved in your folder.",
                color = Color.LightGray,
                fontSize = 10.sp
            )
            Text(libraryLocationStatus, color = Color.LightGray, fontSize = 10.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                PixelButton(
                    onClick = { saveLibraryDatabaseBackup() },
                    enabled = libraryAccess.savedUri() != null && !isSavingLibraryBackup && !isRestoringLibraryBackup && !isIndexingPdf
                ) { Text(if (isSavingLibraryBackup) "Saving database..." else "Save SQLite backup") }
            }
            PixelButton(
                onClick = { libraryRestorePicker.launch(arrayOf("*/*")) },
                enabled = !isSavingLibraryBackup && !isRestoringLibraryBackup && !isIndexingPdf
            ) { Text("Restore database backup") }
            Text("Restore replaces the current Pixel Library. Pixel validates the backup first and keeps a rollback copy until the replacement is installed.", color = Color.LightGray, fontSize = 10.sp)
            Text(libraryBackupStatus, color = Color.LightGray, fontSize = 10.sp)
            Text(pdfStatus, color = Color.LightGray, fontSize = 11.sp)
            Text("SUCCESSFULLY INDEXED DOCUMENTS: ${libraryDocuments.size}", color = Color.White, fontSize = 12.sp)
            Text("Indexed documents", color = Color.LightGray, fontSize = 10.sp)
            if (libraryDocuments.isEmpty()) {
                Text("No documents indexed yet.", color = Color.LightGray, fontSize = 10.sp)
            }
            libraryDocuments.forEach { document ->
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(document.name, color = Color.White, fontSize = 12.sp)
                    val extractedDate = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.UK)
                        .format(java.util.Date(document.extractedAt))
                    Text(
                        "Extracted: $extractedDate • Format: ${document.sourceFormat.uppercase()}" +
                            (document.title?.takeIf { it.isNotBlank() }?.let { " • Title: $it" } ?: "") +
                            (document.author?.takeIf { it.isNotBlank() }?.let { " • Author: $it" } ?: ""),
                        color = Color.LightGray,
                        fontSize = 10.sp
                    )
                    Text(
                        "${if (document.name.endsWith(".epub", ignoreCase = true)) "${document.pageCount} chapters" else "${document.pageCount} pages"} • Priority ${document.priority.value} – ${document.priority.label} • Searched ${document.accessCount} times",
                        color = Color.LightGray,
                        fontSize = 10.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PixelButton(
                            onClick = {
                                scope.launch {
                                    pdfStatus = "Saving extracted text to the selected folder..."
                                    val result = withContext(Dispatchers.IO) {
                                        runCatching {
                                            val (_, markdown) = documentStore.exportDocumentMarkdown(document.id)
                                            folderAccess.writeLibraryMarkdown(document.name, markdown, document.priority.value)
                                        }
                                    }
                                    pdfStatus = result.fold(
                                        onSuccess = { "Saved extracted text to $it." },
                                        onFailure = { "Export failed: ${it.message ?: "unknown error"}. Re-select the folder and grant write access." }
                                    )
                                }
                            },
                            enabled = !isIndexingPdf && folderAccess.savedUri() != null
                        ) { Text("Export") }
                        PixelDataPriority.entries.forEach { priority ->
                            PixelButton(
                                onClick = {
                                    scope.launch {
                                        withContext(Dispatchers.IO) {
                                            documentStore.setPriority(document.id, priority)
                                        }
                                        libraryDocuments = withContext(Dispatchers.IO) {
                                            documentStore.listDocuments()
                                        }
                                    }
                                },
                                enabled = !isIndexingPdf && !isRestoringLibraryBackup,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (document.priority == priority) Color(0xFF777777) else Color(0xFF444444)
                                )
                            ) { Text("${priority.value}", color = Color.White) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            }
            SettingsPanel(title = "DEBUG & DEVELOPMENT", description = "Optional diagnostics, private development capture and answer feedback.") {
            Text("DEBUG MODE", color = Color.White, fontSize = 14.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (debugEnabled) "Enabled" else "Disabled", color = Color.LightGray, modifier = Modifier.weight(1f))
                PixelButton(onClick = {
                    debugEnabled = !debugEnabled
                    debugLog.enabled = debugEnabled
                    debugLog.record("DEBUG", if (debugEnabled) "enabled" else "disabled")
                }) { Text(if (debugEnabled) "Turn off" else "Turn on") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton(onClick = { showDiagnostics = !showDiagnostics }) { Text(if (showDiagnostics) "Hide log" else "View log") }
                PixelButton(onClick = { exportDiagnostics.launch("pixel-diagnostics.txt") }, enabled = debugEnabled) { Text("Export") }
                PixelButton(onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { folderAccess.writeDebugReport("pixel-diagnostics.txt", debugLog.exportFile().takeIf { it.exists() }?.readText().orEmpty(), false) }
                        }
                        libraryLocationStatus = result.fold({ "Saved diagnostic report to $it." }, { "Could not save diagnostic report: " + (it.message ?: "unknown error") })
                    }
                }, enabled = folderAccess.savedUri() != null && debugLog.exportFile().exists()) { Text("Save to Pixel Folder") }
                PixelButton(onClick = { debugLog.clear() }) { Text("Clear") }
            }
            if (showDiagnostics) {
                Text(debugLog.recent(), color = Color(0xFFBDBDBD), fontSize = 9.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("DEVELOPMENT LOG — PRIVATE QUESTION/ANSWER CAPTURE", color = Color.White, fontSize = 12.sp)
            Text(
                "Records full questions, answers, model name, response time, document sources and errors. This can include private text. It stays on this device and is not cloud-synced.",
                color = Color.LightGray,
                fontSize = 10.sp
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (developmentEnabled) "Development capture ON" else "Development capture OFF", color = Color.LightGray, modifier = Modifier.weight(1f))
                PixelButton(onClick = {
                    developmentEnabled = !developmentEnabled
                    developmentLog.enabled = developmentEnabled
                    debugLog.record("DEBUG", if (developmentEnabled) "development_capture_enabled" else "development_capture_disabled")
                }) { Text(if (developmentEnabled) "Stop capture" else "Start capture") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PixelButton(onClick = { showDevelopmentLog = !showDevelopmentLog }) {
                    Text(if (showDevelopmentLog) "Hide records" else "View records")
                }
                PixelButton(onClick = { exportDevelopmentLog.launch("pixel-development.jsonl") }, enabled = developmentLog.exportFile().exists()) { Text("Export") }
                PixelButton(onClick = {
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching { folderAccess.writeDebugReport("pixel-development.jsonl", developmentLog.exportFile().takeIf { it.exists() }?.readText().orEmpty(), true) }
                        }
                        libraryLocationStatus = result.fold({ "Saved development log to $it." }, { "Could not save development log: " + (it.message ?: "unknown error") })
                    }
                }, enabled = folderAccess.savedUri() != null && developmentLog.exportFile().exists()) { Text("Save to Pixel Folder") }
                PixelButton(onClick = { developmentLog.clear() }) { Text("Clear records") }
            }
            if (showDevelopmentLog) {
                Text(developmentLog.recent(), color = Color(0xFFBDBDBD), fontSize = 9.sp)
                Text("Performance note: response time and output characters are measured. Tokens/second and exact context-token counts are not yet exposed by the native engine, so Pixel does not estimate them.", color = Color.LightGray, fontSize = 10.sp)
            }
            if (developmentEnabled && canRateLatestInteraction && lastInteractionTime.isNotBlank()) {
                Text("Rate the latest answer", color = Color.White, fontSize = 11.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("Useful", "Partly right", "Incorrect", "Hallucination", "Misunderstood").forEach { rating ->
                        PixelButton(onClick = {
                            developmentLog.feedback(lastInteractionTime, rating)
                            debugLog.record("FEEDBACK", "answer_rated", rating)
                        }) { Text(rating, fontSize = 9.sp) }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            }
            SettingsPanel(title = "FACE STATE PREVIEW", description = "Developer preview for testing Pixel expression states.") {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PixelInteractionState.entries.forEach { option ->
                    PixelButton(
                        onClick = { interactionState = option },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (interactionState == option) Color(0xFF777777) else Color(0xFF353535),
                            contentColor = Color.White
                        )
                    ) {
                        Text(option.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() })
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            }
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .height(430.dp)
                        .background(Color.Black)
                        .graphicsLayer { alpha = faceAlpha }
                        .clickable {
                            registerActivity()
                            if (voiceInput.isListening) {
                                voiceInput.stop()
                                voiceMessage = "Finishing speech recognition..."
                            } else {
                                transcript = ""
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    voiceMessage = "Listening. Tap Pixel again to finish."
                                    voiceInput.start()
                                } else {
                                    microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    PixelFace(
                        expression = interactionState.expression,
                        modifier = Modifier.fillMaxSize().padding(28.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it; registerActivity() },
                        modifier = Modifier.weight(1f),
                        label = { Text("Message Pixel") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            focusedBorderColor = Color.LightGray,
                            unfocusedBorderColor = Color.Gray,
                            focusedLabelColor = Color.LightGray,
                            unfocusedLabelColor = Color.LightGray,
                            focusedContainerColor = Color(0xFF45474B),
                            unfocusedContainerColor = Color(0xFF45474B)
                        )
                    )
                    PixelButton(
                        onClick = { registerActivity(); submitPrompt(draft) },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        buttonHeight = 56.dp,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF303134),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF303134),
                            disabledContentColor = Color(0xFF888888)
                        )
                    ) { Text("Send") }
                }
                Spacer(Modifier.height(10.dp))
                Text("PIXEL LIBRARY", color = Color.White, fontSize = 13.sp)
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pdfSearchQuery,
                        onValueChange = { pdfSearchQuery = it; registerActivity() },
                        modifier = Modifier.weight(1f),
                        label = { Text("Search indexed documents") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            focusedBorderColor = Color.LightGray,
                            unfocusedBorderColor = Color.Gray,
                            focusedLabelColor = Color.LightGray,
                            unfocusedLabelColor = Color.LightGray,
                            focusedContainerColor = Color(0xFF45474B),
                            unfocusedContainerColor = Color(0xFF45474B)
                        )
                    )
                    PixelButton(
                        onClick = { searchPdfs() },
                        enabled = pdfSearchQuery.isNotBlank() && !isIndexingPdf && !isRestoringLibraryBackup,
                        modifier = Modifier.weight(1f),
                        buttonHeight = 56.dp,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF303134),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF303134),
                            disabledContentColor = Color(0xFF888888)
                        )
                    ) { Text("Search") }
                }
                Text(pdfStatus, color = Color.LightGray, fontSize = 10.sp)
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                if (pdfResults.isNotEmpty()) {
                    OutlinedTextField(
                        value = pdfQuestion,
                        onValueChange = { pdfQuestion = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Question about a result") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            cursorColor = Color.White,
                            focusedBorderColor = Color.LightGray,
                            unfocusedBorderColor = Color.Gray,
                            focusedLabelColor = Color.LightGray,
                            unfocusedLabelColor = Color.LightGray,
                            focusedContainerColor = Color(0xFF45474B),
                            unfocusedContainerColor = Color(0xFF45474B)
                        )
                    )
                    if (!nativeModelReady) {
                        Text("Load the local model in Options before asking questions about passages.", color = Color.LightGray, fontSize = 10.sp)
                    }
                    pdfResults.take(5).forEach { result ->
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
                                .background(Color(0xFF303134), RoundedCornerShape(10.dp)).padding(10.dp)
                        ) {
                            Text(
                                "${result.documentName} — ${if (result.documentName.endsWith(".epub", ignoreCase = true)) "chapter" else "page"} ${result.pageNumber}",
                                color = Color.White,
                                fontSize = 11.sp
                            )
                            Text(result.text.take(280), color = Color.LightGray, fontSize = 10.sp)
                            PixelButton(
                                onClick = {
                                    val question = pdfQuestion.trim().ifBlank { "Summarise this passage." }
                                    val locationType = if (result.documentName.endsWith(".epub", ignoreCase = true)) "chapter" else "page"
                                    submitPrompt(
                                        "Answer the question using only this source passage. If the passage does not contain the answer, say that. Source: ${result.documentName}, $locationType ${result.pageNumber}. Passage: ${result.text.take(420)} Question: $question",
                                        includeHistory = false,
                                        documentSource = "${result.documentName}, $locationType ${result.pageNumber}"
                                    )
                                },
                                enabled = nativeModelReady
                            ) { Text("Ask Pixel about this result") }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color(0xFF303134), RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (conversation.isEmpty()) {
                        Text("Your conversation with Pixel will appear here.", color = Color.LightGray, fontSize = 14.sp)
                    } else {
                        conversation.takeLast(8).forEach { line ->
                            Text(line, color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
                val latestAssistantAnswer = conversation.lastOrNull { it.startsWith("Pixel: ") }
                    ?.removePrefix("Pixel: ").orEmpty()
                if (latestAssistantAnswer.isNotBlank() && voiceOutputEnabled) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PixelButton(onClick = { voiceOutput.speak(latestAssistantAnswer) }, modifier = Modifier.weight(1f)) {
                            Text("Replay answer")
                        }
                        PixelButton(onClick = { voiceOutput.stop() }, modifier = Modifier.weight(1f), enabled = isSpeaking) {
                            Text("Stop speaking")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                PixelButton(
                    onClick = { showOptions = true },
                    modifier = Modifier.fillMaxWidth().border(1.dp, Color.White, RoundedCornerShape(8.dp)),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF303134),
                        contentColor = Color.White
                    )
                ) { Text("Options & Settings") }
                Spacer(Modifier.height(8.dp))
                Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.Start) {
                    Text("Pixel Status: $status", color = Color.White, fontSize = 12.sp)
                }
                }
            }
        }
    }
}
@Composable
private fun SettingsPanel(
    title: String,
    description: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp)
            .background(Color.Black, RoundedCornerShape(14.dp))
            .border(1.dp, Color.White, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
        content = {
            Text(title, color = Color.White, fontSize = 14.sp)
            Text(description, color = Color(0xFFD0D0D0), fontSize = 11.sp)
            content()
        }
    )
}


@Composable
private fun PixelButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(8.dp),
    buttonHeight: androidx.compose.ui.unit.Dp = 48.dp,
    colors: ButtonColors = ButtonDefaults.buttonColors(containerColor = Color(0xFF303134), contentColor = Color.White, disabledContainerColor = Color(0xFF303134), disabledContentColor = Color(0xFF888888)),
    content: @Composable RowScope.() -> Unit
) {
    Material3Button(
        onClick = onClick,
        modifier = modifier.height(buttonHeight).border(1.dp, Color.White, shape),
        enabled = enabled,
        shape = shape,
        colors = colors,
        content = content
    )
}
