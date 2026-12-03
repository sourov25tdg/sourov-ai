package com.example.ai

import android.content.Context
import android.util.Log
import com.example.data.DownloadableModelSpec
import com.example.data.local.LocalModelEntity
import com.example.data.local.LocalModelRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class DownloadStatus {
    IDLE,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    INSTALLED,
    FAILED,
}

data class ModelDownloadState(
    val modelId: String,
    val status: DownloadStatus = DownloadStatus.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val errorMessage: String? = null,
) {
    val progress: Float
        get() = if (totalBytes > 0L) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

class ModelDownloadManager(
    context: Context,
    private val localModelRepository: LocalModelRepository,
    private val resourceChecker: DeviceResourceChecker,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _downloads = MutableStateFlow<Map<String, ModelDownloadState>>(emptyMap())
    val downloads: StateFlow<Map<String, ModelDownloadState>> = _downloads.asStateFlow()

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    private fun modelsDir(): File = File(appContext.filesDir, "models").apply { mkdirs() }
    private fun safeFileName(spec: DownloadableModelSpec): String = File(spec.fileName).name
    private fun partFileFor(spec: DownloadableModelSpec): File = File(modelsDir(), "${safeFileName(spec)}.part")
    private fun finalFileFor(spec: DownloadableModelSpec): File = File(modelsDir(), safeFileName(spec))

    fun refreshPartialState(specs: List<DownloadableModelSpec>) {
        val current = _downloads.value.toMutableMap()
        specs.forEach { spec ->
            val part = partFileFor(spec)
            val existing = current[spec.id]
            if (existing == null || existing.status == DownloadStatus.IDLE) {
                if (part.exists() && part.length() > 0L) {
                    current[spec.id] = ModelDownloadState(
                        modelId = spec.id,
                        status = DownloadStatus.PAUSED,
                        downloadedBytes = part.length(),
                        totalBytes = spec.approximateSizeBytes,
                    )
                }
            }
        }
        _downloads.value = current
    }

    fun startOrResumeDownload(spec: DownloadableModelSpec) {
        if (activeJobs[spec.id]?.isActive == true) return

        val finalFile = finalFileFor(spec)
        if (finalFile.exists() && GgufInspector.hasValidGgufMagic(finalFile)) {
            scope.launch {
                registerInstalledModel(spec, finalFile)
                updateState(
                    ModelDownloadState(
                        modelId = spec.id,
                        status = DownloadStatus.INSTALLED,
                        downloadedBytes = finalFile.length(),
                        totalBytes = finalFile.length(),
                    ),
                )
            }
            return
        }

        val partFile = partFileFor(spec)
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        val remainingEstimate = (spec.approximateSizeBytes - existingBytes).coerceAtLeast(10L * 1024L * 1024L)

        if (!resourceChecker.hasEnoughStorageForDownload(remainingEstimate)) {
            val availMb = resourceChecker.snapshot().availableStorageBytes / (1024L * 1024L)
            updateState(
                ModelDownloadState(
                    modelId = spec.id,
                    status = DownloadStatus.FAILED,
                    downloadedBytes = existingBytes,
                    totalBytes = spec.approximateSizeBytes,
                    errorMessage = "Insufficient device storage (${availMb} MB free). Need space for ${spec.sizeDisplay}.",
                ),
            )
            return
        }

        val job = scope.launch {
            var currentBytes = existingBytes
            var totalBytes = spec.approximateSizeBytes

            updateState(
                ModelDownloadState(
                    modelId = spec.id,
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = currentBytes,
                    totalBytes = totalBytes,
                ),
            )

            try {
                val requestBuilder = Request.Builder().url(spec.downloadUrl)
                if (currentBytes > 0L) {
                    requestBuilder.addHeader("Range", "bytes=$currentBytes-")
                }
                val call = client.newCall(requestBuilder.build())
                activeCalls[spec.id] = call

                call.execute().use { response ->
                    if (!response.isSuccessful && response.code != 206) {
                        if (response.code == 416 && partFile.exists()) {
                            partFile.delete()
                            currentBytes = 0L
                        }
                        throw IllegalStateException("Download failed with HTTP ${response.code}.")
                    }

                    val body = response.body ?: throw IllegalStateException("Empty download response.")
                    val isPartial = response.code == 206
                    val appendMode = isPartial && currentBytes > 0L
                    if (!appendMode) {
                        currentBytes = 0L
                    }

                    val contentLen = body.contentLength()
                    totalBytes = when {
                        isPartial && contentLen > 0L -> currentBytes + contentLen
                        contentLen > 0L -> contentLen
                        else -> spec.approximateSizeBytes
                    }

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, appendMode).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            var lastUiEmit = 0L
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                currentBytes += read

                                val now = System.currentTimeMillis()
                                if (now - lastUiEmit >= 200L) {
                                    lastUiEmit = now
                                    updateState(
                                        ModelDownloadState(
                                            modelId = spec.id,
                                            status = DownloadStatus.DOWNLOADING,
                                            downloadedBytes = currentBytes,
                                            totalBytes = totalBytes,
                                        ),
                                    )
                                }
                            }
                            output.flush()
                        }
                    }
                }

                if (!isActive) return@launch

                updateState(
                    ModelDownloadState(
                        modelId = spec.id,
                        status = DownloadStatus.VERIFYING,
                        downloadedBytes = currentBytes,
                        totalBytes = totalBytes,
                    ),
                )

                if (!GgufInspector.hasValidGgufMagic(partFile)) {
                    partFile.delete()
                    updateState(
                        ModelDownloadState(
                            modelId = spec.id,
                            status = DownloadStatus.FAILED,
                            errorMessage = "Downloaded file failed GGUF header verification.",
                        ),
                    )
                    return@launch
                }

                if (finalFile.exists()) {
                    finalFile.delete()
                }
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                registerInstalledModel(spec, finalFile)
                updateState(
                    ModelDownloadState(
                        modelId = spec.id,
                        status = DownloadStatus.INSTALLED,
                        downloadedBytes = finalFile.length(),
                        totalBytes = finalFile.length(),
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val currentStatus = _downloads.value[spec.id]?.status
                if (currentStatus == DownloadStatus.PAUSED || currentStatus == DownloadStatus.IDLE) {
                    return@launch
                }
                Log.e(TAG, "Download error for ${spec.id}", e)
                updateState(
                    ModelDownloadState(
                        modelId = spec.id,
                        status = DownloadStatus.FAILED,
                        downloadedBytes = if (partFile.exists()) partFile.length() else 0L,
                        totalBytes = totalBytes,
                        errorMessage = e.localizedMessage ?: "Download failed.",
                    ),
                )
            } finally {
                activeCalls.remove(spec.id)
                activeJobs.remove(spec.id)
            }
        }

        activeJobs[spec.id] = job
    }

    fun pauseDownload(modelId: String) {
        val current = _downloads.value[modelId]
        updateState(
            ModelDownloadState(
                modelId = modelId,
                status = DownloadStatus.PAUSED,
                downloadedBytes = current?.downloadedBytes ?: 0L,
                totalBytes = current?.totalBytes ?: 0L,
            ),
        )
        activeCalls.remove(modelId)?.cancel()
        activeJobs.remove(modelId)?.cancel()
    }

    fun cancelDownload(spec: DownloadableModelSpec) {
        updateState(
            ModelDownloadState(
                modelId = spec.id,
                status = DownloadStatus.IDLE,
                downloadedBytes = 0L,
                totalBytes = spec.approximateSizeBytes,
            ),
        )
        activeCalls.remove(spec.id)?.cancel()
        activeJobs.remove(spec.id)?.cancel()
        partFileFor(spec).delete()
    }

    private suspend fun registerInstalledModel(spec: DownloadableModelSpec, file: File) {
        val existing = localModelRepository.getModelById(spec.id)
        localModelRepository.saveModel(
            LocalModelEntity(
                id = spec.id,
                name = spec.name,
                description = spec.descriptionEn,
                fileName = spec.fileName,
                filePath = file.absolutePath,
                fileSizeBytes = file.length(),
                supportedLanguages = spec.supportedLanguagesEn,
                sourceType = "DOWNLOADED",
                catalogId = spec.id,
                isActive = existing?.isActive ?: false,
            ),
        )
    }

    private fun updateState(state: ModelDownloadState) {
        val map = _downloads.value.toMutableMap()
        map[state.modelId] = state
        _downloads.value = map
    }

    companion object {
        private const val TAG = "ModelDownloadManager"
    }
}
