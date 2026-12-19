package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.example.data.model.GgufMetadata
import com.example.data.model.ImportProgress
import com.example.data.model.StorageSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Manages private .gguf storage inside getExternalFilesDir("models").
 * Uses SAF URIs (zero broad storage permissions required) with progress streaming
 * and atomic cleanup on cancellation or error.
 */
class ModelStorageManager(private val context: Context) {

    val modelsDir: File
        get() = File(context.getExternalFilesDir("models") ?: context.filesDir, "").apply {
            if (!exists()) mkdirs()
        }

    fun getStorageSummary(): StorageSummary {
        val dir = modelsDir
        val used = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        return runCatching {
            val stat = StatFs(dir.absolutePath)
            StorageSummary(
                modelsUsedBytes = used,
                deviceFreeBytes = stat.availableBytes,
                deviceTotalBytes = stat.totalBytes
            )
        }.getOrElse {
            StorageSummary(modelsUsedBytes = used)
        }
    }

    data class ImportedResult(
        val file: File,
        val metadata: GgufMetadata
    )

    fun importFromSafUri(
        uri: Uri,
        onResult: suspend (ImportedResult) -> Unit
    ): Flow<ImportProgress> = flow {
        val resolver = context.contentResolver
        var displayName = "model.gguf"
        var totalBytes = -1L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx) ?: displayName
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        totalBytes = cursor.getLong(sizeIdx)
                    }
                }
            }

        val sanitizedName = sanitizeFileName(displayName)
        if (!sanitizedName.endsWith(".gguf", ignoreCase = true)) {
            emit(ImportProgress.Failed("Selected file is not a .gguf model ($displayName)."))
            return@flow
        }

        val dir = modelsDir
        if (totalBytes > 0L) {
            val freeSpace = runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)
            if (totalBytes + 128L * 1024 * 1024 > freeSpace) {
                emit(ImportProgress.Failed("Insufficient disk space to import $sanitizedName."))
                return@flow
            }
        }

        val targetFile = resolveUniqueFile(dir, sanitizedName)
        val tempFile = File(dir, "${targetFile.name}.part")

        try {
            val input = resolver.openInputStream(uri)
                ?: throw IllegalStateException("Unable to open selected file stream.")

            input.use { inStream ->
                FileOutputStream(tempFile).use { outStream ->
                    val buffer = ByteArray(1024 * 1024) // 1MB streaming buffer
                    var copied = 0L
                    var lastEmitPercent = -1

                    emit(ImportProgress.Copying(targetFile.name, 0L, totalBytes, 0))

                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = inStream.read(buffer)
                        if (read < 0) break
                        outStream.write(buffer, 0, read)
                        copied += read

                        val percent = if (totalBytes > 0) {
                            ((copied * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            0
                        }
                        if (percent != lastEmitPercent || totalBytes <= 0L) {
                            lastEmitPercent = percent
                            emit(ImportProgress.Copying(targetFile.name, copied, totalBytes, percent))
                        }
                    }
                    outStream.flush()
                }
            }

            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            emit(ImportProgress.Parsing(targetFile.name))
            val metadata = GgufParser.parse(targetFile)
            onResult(ImportedResult(targetFile, metadata))
            emit(ImportProgress.Done(metadata.modelName))
        } catch (ce: CancellationException) {
            tempFile.delete()
            throw ce
        } catch (t: Throwable) {
            tempFile.delete()
            emit(ImportProgress.Failed(t.message ?: "Failed to import .gguf model."))
        }
    }.flowOn(Dispatchers.IO)

    suspend fun deleteModelFile(filePath: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(filePath)
        val canonicalModelsDir = modelsDir.canonicalPath
        // Prevent path traversal deletion outside app private models folder
        if (!file.canonicalPath.startsWith(canonicalModelsDir)) {
            return@withContext false
        }
        if (file.exists()) file.delete() else true
    }

    private fun sanitizeFileName(raw: String): String {
        val base = raw.substringAfterLast('/').substringAfterLast('\\')
        return base.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .ifBlank { "local_model.gguf" }
    }

    private fun resolveUniqueFile(dir: File, fileName: String): File {
        val candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val stem = fileName.removeSuffix(".gguf").removeSuffix(".GGUF")
        var idx = 1
        while (true) {
            val next = File(dir, "${stem}_$idx.gguf")
            if (!next.exists()) return next
            idx++
        }
    }
}
