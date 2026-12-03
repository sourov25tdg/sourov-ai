package com.example.ai

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.ChatMessage
import com.example.data.MessageSender
import com.example.data.local.LocalModelEntity
import com.example.localization.AppLanguage
import com.llamatik.library.platform.GenStream
import com.llamatik.library.platform.LlamaBridge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.Executors

data class DeviceResourcesSnapshot(
    val availableStorageBytes: Long,
    val availableRamBytes: Long,
    val totalRamBytes: Long,
    val isLowMemory: Boolean,
)

class DeviceResourceChecker(private val context: Context) {
    private val appContext = context.applicationContext

    fun snapshot(): DeviceResourcesSnapshot {
        val modelsDir = File(appContext.filesDir, "models").apply { mkdirs() }
        val stat = StatFs(modelsDir.absolutePath)
        val availableStorage = stat.availableBlocksLong * stat.blockSizeLong

        val activityManager = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        return DeviceResourcesSnapshot(
            availableStorageBytes = availableStorage,
            availableRamBytes = memInfo.availMem,
            totalRamBytes = memInfo.totalMem,
            isLowMemory = memInfo.lowMemory,
        )
    }

    fun hasEnoughStorageForDownload(requiredBytes: Long, safetyMarginBytes: Long = 150L * 1024L * 1024L): Boolean {
        val avail = snapshot().availableStorageBytes
        return avail >= (requiredBytes + safetyMarginBytes)
    }

    fun canSafelyLoadModel(modelFileSizeBytes: Long): Pair<Boolean, String?> {
        val snap = snapshot()
        if (snap.isLowMemory) {
            return false to "Device is currently in a low-memory state. Close background apps before loading this model."
        }
        val minRequiredRam = modelFileSizeBytes + 256L * 1024L * 1024L
        if (snap.availableRamBytes > 0 && snap.availableRamBytes < minRequiredRam) {
            val availMb = snap.availableRamBytes / (1024L * 1024L)
            val neededMb = minRequiredRam / (1024L * 1024L)
            return false to "Insufficient free RAM (${availMb} MB available, ~${neededMb} MB recommended for this GGUF model)."
        }
        return true to null
    }
}

sealed interface ModelImportResult {
    data class Success(val entity: LocalModelEntity) : ModelImportResult
    data class Error(val message: String) : ModelImportResult
}

object GgufInspector {
    private val GGUF_MAGIC = byteArrayOf(0x47, 0x47, 0x55, 0x46) // "GGUF"
    const val MIN_VALID_MODEL_BYTES: Long = 1024L * 1024L // 1 MB

    fun hasGgufExtension(fileName: String): Boolean =
        fileName.trim().lowercase().endsWith(".gguf")

    fun hasValidGgufMagic(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < MIN_VALID_MODEL_BYTES) {
            return false
        }
        return FileInputStream(file).use { input ->
            hasValidGgufHeader(input)
        }
    }

    fun hasValidGgufHeader(input: InputStream): Boolean {
        val header = ByteArray(4)
        var readTotal = 0
        while (readTotal < 4) {
            val count = input.read(header, readTotal, 4 - readTotal)
            if (count <= 0) return false
            readTotal += count
        }
        return header.contentEquals(GGUF_MAGIC)
    }
}

class LocalModelFileImporter(
    private val context: Context,
    private val resourceChecker: DeviceResourceChecker,
) {
    private val appContext = context.applicationContext

    fun modelsDirectory(): File = File(appContext.filesDir, "models").apply { mkdirs() }

    suspend fun importModelFromUri(uri: Uri): ModelImportResult = withContext(Dispatchers.IO) {
        try {
            val resolver = appContext.contentResolver
            var displayName = "imported_model.gguf"
            var reportedSize = -1L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

            if (!GgufInspector.hasGgufExtension(displayName)) {
                return@withContext ModelImportResult.Error(
                    "Unsupported file '$displayName'. Only .gguf model files are supported by the on-device llama.cpp engine.",
                )
            }

            if (reportedSize in 0 until GgufInspector.MIN_VALID_MODEL_BYTES) {
                return@withContext ModelImportResult.Error(
                    "File '$displayName' is too small to be a valid GGUF model.",
                )
            }

            if (reportedSize > 0 && !resourceChecker.hasEnoughStorageForDownload(reportedSize, 50L * 1024L * 1024L)) {
                return@withContext ModelImportResult.Error(
                    "Insufficient internal app storage to import '$displayName'.",
                )
            }

            // Validate GGUF magic header before copying the entire file
            val validMagic = resolver.openInputStream(uri)?.use { stream ->
                GgufInspector.hasValidGgufHeader(stream)
            } ?: false

            if (!validMagic) {
                return@withContext ModelImportResult.Error(
                    "Invalid GGUF header in '$displayName'. This file is corrupted or not a supported GGUF model.",
                )
            }

            val modelsDir = modelsDirectory()
            val sanitizedName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val uniqueFileName = "${System.currentTimeMillis()}_$sanitizedName"
            val destFile = File(modelsDir, uniqueFileName)
            val tempFile = File(modelsDir, "$uniqueFileName.importing")

            // Enforce path confinement inside app-private models directory
            val canonicalDir = modelsDir.canonicalPath + File.separator
            if (!destFile.canonicalPath.startsWith(canonicalDir)) {
                return@withContext ModelImportResult.Error("Invalid destination path for model import.")
            }

            try {
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                        while (true) {
                            val bytesRead = input.read(buffer)
                            if (bytesRead < 0) break
                            output.write(buffer, 0, bytesRead)
                        }
                        output.flush()
                    }
                } ?: return@withContext ModelImportResult.Error("Unable to open selected model file.")

                if (!GgufInspector.hasValidGgufMagic(tempFile)) {
                    tempFile.delete()
                    return@withContext ModelImportResult.Error(
                        "Imported file '$displayName' failed GGUF verification.",
                    )
                }

                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }
            } catch (e: Exception) {
                tempFile.delete()
                destFile.delete()
                throw e
            }

            val cleanDisplayTitle = displayName.removeSuffix(".gguf").removeSuffix(".GGUF")
            val entity = LocalModelEntity(
                id = UUID.randomUUID().toString(),
                name = cleanDisplayTitle,
                description = "Imported local GGUF model",
                fileName = uniqueFileName,
                filePath = destFile.absolutePath,
                fileSizeBytes = destFile.length(),
                supportedLanguages = "Depends on model",
                sourceType = "IMPORTED",
                catalogId = null,
                isActive = false,
            )
            ModelImportResult.Success(entity)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing GGUF model", e)
            ModelImportResult.Error(e.localizedMessage ?: "Failed to import selected model file.")
        }
    }

    companion object {
        private const val TAG = "LocalModelImporter"
    }
}

sealed interface EngineLoadState {
    data object Unloaded : EngineLoadState
    data class Loading(val modelId: String, val modelName: String) : EngineLoadState
    data class Loaded(val modelId: String, val modelName: String, val modelPath: String) : EngineLoadState
    data class Error(val message: String) : EngineLoadState
}

interface LocalLlmEngine {
    val loadState: StateFlow<EngineLoadState>
    suspend fun ensureModelLoaded(model: LocalModelEntity): Result<Unit>
    fun generateStreamingReply(
        model: LocalModelEntity,
        prompt: String,
        history: List<ChatMessage>,
        preferredLanguage: AppLanguage,
    ): Flow<String>
    suspend fun cancelGeneration()
    suspend fun unloadModel()
}

class LlamatikLlmEngine(
    private val resourceChecker: DeviceResourceChecker,
) : LocalLlmEngine {

    private val nativeDispatcher: CoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "dk-jarvis-llama-thread")
        }.asCoroutineDispatcher()

    private val mutex = Mutex()
    private val _loadState = MutableStateFlow<EngineLoadState>(EngineLoadState.Unloaded)
    override val loadState: StateFlow<EngineLoadState> = _loadState.asStateFlow()

    private var loadedModelId: String? = null
    private var loadedModelPath: String? = null
    @Volatile
    private var isGeneratingNow: Boolean = false

    override suspend fun ensureModelLoaded(model: LocalModelEntity): Result<Unit> =
        withContext(nativeDispatcher) {
            mutex.withLock {
                if (loadedModelId == model.id && loadedModelPath == model.filePath &&
                    _loadState.value is EngineLoadState.Loaded
                ) {
                    return@withLock Result.success(Unit)
                }

                val file = File(model.filePath)
                if (!file.exists() || !file.isFile) {
                    unloadLocked()
                    val msg = "Model file for '${model.name}' is missing from app storage."
                    _loadState.value = EngineLoadState.Error(msg)
                    return@withLock Result.failure(IllegalStateException(msg))
                }

                if (!GgufInspector.hasValidGgufMagic(file)) {
                    unloadLocked()
                    val msg = "Model file '${model.fileName}' is not a valid GGUF model."
                    _loadState.value = EngineLoadState.Error(msg)
                    return@withLock Result.failure(IllegalArgumentException(msg))
                }

                val (canLoad, ramError) = resourceChecker.canSafelyLoadModel(file.length())
                if (!canLoad) {
                    unloadLocked()
                    val msg = ramError ?: "Insufficient device memory to load '${model.name}'."
                    _loadState.value = EngineLoadState.Error(msg)
                    return@withLock Result.failure(IllegalStateException(msg))
                }

                unloadLocked()
                _loadState.value = EngineLoadState.Loading(model.id, model.name)

                return@withLock try {
                    val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
                    LlamaBridge.updateGenerateParams(
                        temperature = 0.7f,
                        maxTokens = 512,
                        topP = 0.9f,
                        topK = 40,
                        repeatPenalty = 1.1f,
                    )
                    val initialized = LlamaBridge.initGenerateModel(file.absolutePath)
                    if (!initialized) {
                        val msg = "llama.cpp engine failed to initialize '${model.name}' (threads=$threads)."
                        _loadState.value = EngineLoadState.Error(msg)
                        Result.failure(IllegalStateException(msg))
                    } else {
                        loadedModelId = model.id
                        loadedModelPath = file.absolutePath
                        _loadState.value = EngineLoadState.Loaded(model.id, model.name, file.absolutePath)
                        Result.success(Unit)
                    }
                } catch (e: UnsatisfiedLinkError) {
                    val msg = "Native llama.cpp library could not be loaded on this ABI: ${e.localizedMessage}"
                    Log.e(TAG, msg, e)
                    _loadState.value = EngineLoadState.Error(msg)
                    Result.failure(IllegalStateException(msg, e))
                } catch (e: Exception) {
                    val msg = e.localizedMessage ?: "Failed to load local model '${model.name}'."
                    Log.e(TAG, msg, e)
                    _loadState.value = EngineLoadState.Error(msg)
                    Result.failure(e)
                }
            }
        }

    override fun generateStreamingReply(
        model: LocalModelEntity,
        prompt: String,
        history: List<ChatMessage>,
        preferredLanguage: AppLanguage,
    ): Flow<String> = callbackFlow {
        val loadResult = ensureModelLoaded(model)
        if (loadResult.isFailure) {
            close(loadResult.exceptionOrNull() ?: IllegalStateException("Local model is not loaded."))
            return@callbackFlow
        }

        val systemInstruction = ResponsePolicy.buildSystemInstruction(
            preferredLanguage = preferredLanguage,
            prompt = prompt,
            history = history,
        )

        val recentContext = history
            .filter { !it.isError }
            .takeLast(6)
            .joinToString("\n") { msg ->
                val speaker = if (msg.sender == MessageSender.USER) "User" else "Assistant"
                "$speaker: ${msg.text}"
            }

        withContext(nativeDispatcher) {
            mutex.withLock {
                isGeneratingNow = true
                try {
                    LlamaBridge.generateStreamWithContext(
                        systemPrompt = systemInstruction,
                        contextBlock = recentContext,
                        userPrompt = prompt,
                        callback = object : GenStream {
                            override fun onDelta(text: String) {
                                trySend(text)
                            }

                            override fun onComplete() {
                                isGeneratingNow = false
                                close()
                            }

                            override fun onError(message: String) {
                                isGeneratingNow = false
                                close(IllegalStateException(message.ifBlank { "Local inference failed." }))
                            }
                        },
                    )
                } catch (e: Exception) {
                    isGeneratingNow = false
                    close(e)
                }
            }
        }

        awaitClose {
            if (isGeneratingNow) {
                try {
                    LlamaBridge.nativeCancelGenerate()
                } catch (_: Exception) {
                }
                isGeneratingNow = false
            }
        }
    }

    override suspend fun cancelGeneration() {
        try {
            if (isGeneratingNow) {
                LlamaBridge.nativeCancelGenerate()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error cancelling local generation", e)
        } finally {
            isGeneratingNow = false
        }
    }

    override suspend fun unloadModel() {
        withContext(nativeDispatcher) {
            mutex.withLock {
                unloadLocked()
            }
        }
    }

    private fun unloadLocked() {
        try {
            if (isGeneratingNow) {
                LlamaBridge.nativeCancelGenerate()
                isGeneratingNow = false
            }
            if (loadedModelPath != null) {
                LlamaBridge.shutdown()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing llama.cpp resources", e)
        } finally {
            loadedModelId = null
            loadedModelPath = null
            _loadState.value = EngineLoadState.Unloaded
        }
    }

    companion object {
        private const val TAG = "LlamatikLlmEngine"
    }
}
