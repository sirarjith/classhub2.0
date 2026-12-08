package com.example.data.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.local.SubmissionFileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.min

data class PreparedUploadFile(
    val tempFile: File,
    val originalFileName: String,
    val fileType: SubmissionFileType,
    val fileSizeBytes: Long,
    val chunksBase64: List<String>
)

class LocalFileStorage(private val context: Context) {

    companion object {
        const val CHUNK_RAW_BYTES = 450_000
        const val MAX_UPLOAD_BYTES = 5_500_000L
        const val MAX_CHUNKS = 20
        private const val TARGET_IMAGE_BYTES = 850_000
        private const val MAX_IMAGE_DIM = 1800
    }

    private val submissionsCacheDir: File
        get() = File(context.filesDir, "submissions").apply { mkdirs() }

    val compiledPdfsDir: File
        get() = File(context.filesDir, "compiled_pdfs").apply { mkdirs() }

    private val capturesDir: File
        get() = File(context.cacheDir, "captures").apply { mkdirs() }

    fun createCameraCaptureUri(): Pair<File, Uri> {
        val file = File(capturesDir, "capture_${System.currentTimeMillis()}.jpg")
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        return file to uri
    }

    fun getShareUriForFile(file: File): Uri {
        val authority = "${context.packageName}.fileprovider"
        return FileProvider.getUriForFile(context, authority, file)
    }

    fun submissionCacheFile(submissionId: String, fileType: SubmissionFileType): File {
        val ext = if (fileType == SubmissionFileType.PDF) "pdf" else "jpg"
        return File(submissionsCacheDir, "${submissionId}.$ext")
    }

    fun compiledPdfCacheFile(pdfId: String): File = File(compiledPdfsDir, "$pdfId.pdf")

    fun compiledPdfStampFile(pdfId: String): File = File(compiledPdfsDir, "$pdfId.stamp")

    suspend fun prepareUploadFromUri(
        uri: Uri,
        forcedType: SubmissionFileType? = null
    ): PreparedUploadFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri).orEmpty().lowercase()
        val displayName = queryDisplayName(uri) ?: if (mimeType.contains("pdf")) {
            "notes_${System.currentTimeMillis()}.pdf"
        } else {
            "notes_${System.currentTimeMillis()}.jpg"
        }

        val detectedType = forcedType ?: when {
            mimeType.contains("pdf") || displayName.endsWith(".pdf", ignoreCase = true) ->
                SubmissionFileType.PDF
            else -> SubmissionFileType.IMAGE
        }

        val rawTemp = File(capturesDir, "raw_${UUID.randomUUID().toString().take(8)}")
        resolver.openInputStream(uri)?.use { input ->
            FileOutputStream(rawTemp).use { output ->
                input.copyTo(output)
            }
        } ?: error("Unable to read selected file.")

        try {
            prepareFromTempFile(rawTemp, displayName, detectedType)
        } finally {
            if (rawTemp.exists()) rawTemp.delete()
        }
    }

    suspend fun prepareUploadFromCameraFile(
        cameraFile: File,
        displayName: String
    ): PreparedUploadFile = withContext(Dispatchers.IO) {
        try {
            prepareFromTempFile(cameraFile, displayName, SubmissionFileType.IMAGE)
        } finally {
            if (cameraFile.exists()) cameraFile.delete()
        }
    }

    private fun prepareFromTempFile(
        sourceFile: File,
        displayName: String,
        fileType: SubmissionFileType
    ): PreparedUploadFile {
        val finalTemp = File(
            capturesDir,
            "upload_${UUID.randomUUID().toString().take(8)}.${if (fileType == SubmissionFileType.PDF) "pdf" else "jpg"}"
        )

        if (fileType == SubmissionFileType.IMAGE) {
            compressImageForCloud(sourceFile, finalTemp)
        } else {
            if (sourceFile.length() <= 0L) error("Selected PDF file is empty.")
            if (sourceFile.length() > MAX_UPLOAD_BYTES) {
                error("PDF file exceeds the 5.5 MB cloud sync limit.")
            }
            sourceFile.copyTo(finalTemp, overwrite = true)
        }

        val chunks = encodeFileToBase64Chunks(finalTemp)
        if (chunks.size > MAX_CHUNKS) {
            finalTemp.delete()
            error("File exceeds maximum cloud upload size (5.5 MB).")
        }

        return PreparedUploadFile(
            tempFile = finalTemp,
            originalFileName = displayName,
            fileType = fileType,
            fileSizeBytes = finalTemp.length(),
            chunksBase64 = chunks
        )
    }

    suspend fun encodeFileToBase64ChunksAsync(file: File): List<String> = withContext(Dispatchers.IO) {
        encodeFileToBase64Chunks(file)
    }

    fun encodeFileToBase64Chunks(file: File): List<String> {
        val bytes = file.readBytes()
        if (bytes.isEmpty()) error("Cannot upload an empty file.")
        val result = mutableListOf<String>()
        var offset = 0
        while (offset < bytes.size) {
            val len = min(CHUNK_RAW_BYTES, bytes.size - offset)
            val slice = bytes.copyOfRange(offset, offset + len)
            result.add(Base64.encodeToString(slice, Base64.NO_WRAP))
            offset += len
        }
        return result
    }

    suspend fun writeBase64ChunksToFile(chunks: List<String>, targetFile: File): File =
        withContext(Dispatchers.IO) {
            targetFile.parentFile?.mkdirs()
            val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
            FileOutputStream(tmp).use { out ->
                chunks.forEach { encoded ->
                    val decoded = Base64.decode(encoded, Base64.DEFAULT)
                    out.write(decoded)
                }
            }
            if (targetFile.exists()) targetFile.delete()
            tmp.renameTo(targetFile)
            targetFile
        }

    suspend fun exportFileToUri(sourcePath: String, destinationUri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            val source = File(sourcePath)
            if (!source.exists()) return@withContext false
            context.contentResolver.openOutputStream(destinationUri)?.use { output ->
                source.inputStream().use { input ->
                    input.copyTo(output)
                }
            } ?: return@withContext false
            true
        }

    fun deleteFileQuietly(path: String) {
        runCatching {
            val f = File(path)
            if (f.exists()) f.delete()
        }
    }

    fun deleteSubmissionCache(submissionId: String) {
        deleteFileQuietly(submissionCacheFile(submissionId, SubmissionFileType.IMAGE).absolutePath)
        deleteFileQuietly(submissionCacheFile(submissionId, SubmissionFileType.PDF).absolutePath)
    }

    fun deleteCompiledPdfCache(pdfId: String) {
        deleteFileQuietly(compiledPdfCacheFile(pdfId).absolutePath)
        deleteFileQuietly(compiledPdfStampFile(pdfId).absolutePath)
    }

    private fun compressImageForCloud(sourceFile: File, destFile: File) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) {
            error("Unable to read image file.")
        }

        var sampleSize = 1
        while (opts.outWidth / sampleSize > MAX_IMAGE_DIM || opts.outHeight / sampleSize > MAX_IMAGE_DIM) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            sourceFile.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: error("Unable to decode selected image.")

        val orientation = runCatching {
            ExifInterface(sourceFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val deg = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

        val oriented = if (deg != 0f) {
            val matrix = Matrix().apply { postRotate(deg) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        try {
            var quality = 85
            var bytes: ByteArray
            do {
                val baos = ByteArrayOutputStream()
                oriented.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                bytes = baos.toByteArray()
                quality -= 10
            } while (bytes.size > TARGET_IMAGE_BYTES && quality >= 45)

            if (bytes.size.toLong() > MAX_UPLOAD_BYTES) {
                error("Image is too large for cloud sync.")
            }
            FileOutputStream(destFile).use { out ->
                out.write(bytes)
            }
        } finally {
            oriented.recycle()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx != -1 && cursor.moveToFirst()) {
                cursor.getString(nameIdx)
            } else {
                null
            }
        }
    }
}
