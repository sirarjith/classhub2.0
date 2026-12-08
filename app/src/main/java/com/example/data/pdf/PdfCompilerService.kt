package com.example.data.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import com.example.data.local.CompiledPdfEntity
import com.example.data.local.SubmissionEntity
import com.example.data.local.SubmissionFileType
import com.example.data.storage.LocalFileStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.min

data class CompiledPdfBuildResult(
    val entity: CompiledPdfEntity,
    val outputFile: File
)

class PdfCompilerService(private val storage: LocalFileStorage) {

    companion object {
        private const val PAGE_WIDTH = 595
        private const val PAGE_HEIGHT = 842
        private const val MARGIN_H = 26f
        private const val HEADER_HEIGHT = 68f
        private const val FOOTER_HEIGHT = 28f
        private const val MAX_IMAGE_DIM = 1600
    }

    suspend fun compileSubjectUnitPdf(
        collegeCode: String,
        subjectId: String,
        subjectName: String,
        unit: Int,
        approvedSubmissions: List<SubmissionEntity>,
        updatedByUid: String
    ): CompiledPdfBuildResult? = withContext(Dispatchers.IO) {
        val id = compiledPdfId(subjectId, unit)
        val sanitizedSubject = subjectName.trim()
            .replace(Regex("[^A-Za-z0-9_\\- ]"), "")
            .replace(Regex("\\s+"), "_")
            .ifBlank { "Subject" }
        val displayFileName = "${sanitizedSubject}_Unit${unit}.pdf"
        val finalFile = storage.compiledPdfCacheFile(id)

        // Ensure chronological Class Date order and no duplicate class dates
        val chronologicalUnique = approvedSubmissions
            .sortedWith(compareBy<SubmissionEntity> { it.classDate }.thenBy { it.createdAt?.seconds ?: 0L })
            .distinctBy { "${it.collegeCode}|${it.subjectId}|${it.unit}|${it.classDate}" }

        if (chronologicalUnique.isEmpty()) {
            storage.deleteCompiledPdfCache(id)
            return@withContext null
        }

        val tempFile = File(storage.compiledPdfsDir, "$id.tmp.pdf")
        val document = PdfDocument()
        var currentPageNumber = 0

        try {
            chronologicalUnique.forEach { submission ->
                val sourceFile = storage.submissionCacheFile(submission.id, submission.resolvedFileType())
                if (!sourceFile.exists()) return@forEach

                when (submission.resolvedFileType()) {
                    SubmissionFileType.IMAGE -> {
                        val bitmap = decodeOrientedBitmap(sourceFile, MAX_IMAGE_DIM) ?: return@forEach
                        try {
                            currentPageNumber++
                            val pageInfo = PdfDocument.PageInfo.Builder(
                                PAGE_WIDTH,
                                PAGE_HEIGHT,
                                currentPageNumber
                            ).create()
                            val page = document.startPage(pageInfo)
                            drawHeaderAndFooter(
                                canvas = page.canvas,
                                subjectName = subjectName,
                                unit = unit,
                                submission = submission,
                                subPageLabel = null,
                                globalPageNumber = currentPageNumber
                            )
                            drawBitmapFitted(page.canvas, bitmap)
                            document.finishPage(page)
                        } finally {
                            bitmap.recycle()
                        }
                    }

                    SubmissionFileType.PDF -> {
                        val pfd = ParcelFileDescriptor.open(
                            sourceFile,
                            ParcelFileDescriptor.MODE_READ_ONLY
                        )
                        pfd.use { descriptor ->
                            PdfRenderer(descriptor).use { renderer ->
                                val totalSourcePages = renderer.pageCount
                                for (idx in 0 until totalSourcePages) {
                                    renderer.openPage(idx).use { pdfPage ->
                                        val renderScale = min(
                                            1240f / pdfPage.width.coerceAtLeast(1),
                                            1754f / pdfPage.height.coerceAtLeast(1)
                                        ).coerceAtLeast(1f)
                                        val bmpW = (pdfPage.width * renderScale).toInt().coerceAtLeast(1)
                                        val bmpH = (pdfPage.height * renderScale).toInt().coerceAtLeast(1)
                                        val rendered = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                                        try {
                                            rendered.eraseColor(Color.WHITE)
                                            pdfPage.render(
                                                rendered,
                                                null,
                                                null,
                                                PdfRenderer.Page.RENDER_MODE_FOR_PRINT
                                            )
                                            currentPageNumber++
                                            val pageInfo = PdfDocument.PageInfo.Builder(
                                                PAGE_WIDTH,
                                                PAGE_HEIGHT,
                                                currentPageNumber
                                            ).create()
                                            val outPage = document.startPage(pageInfo)
                                            drawHeaderAndFooter(
                                                canvas = outPage.canvas,
                                                subjectName = subjectName,
                                                unit = unit,
                                                submission = submission,
                                                subPageLabel = if (totalSourcePages > 1) "Slide ${idx + 1}/$totalSourcePages" else null,
                                                globalPageNumber = currentPageNumber
                                            )
                                            drawBitmapFitted(outPage.canvas, rendered)
                                            document.finishPage(outPage)
                                        } finally {
                                            rendered.recycle()
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (currentPageNumber == 0) {
                document.close()
                storage.deleteCompiledPdfCache(id)
                return@withContext null
            }

            FileOutputStream(tempFile).use { out ->
                document.writeTo(out)
            }
            document.close()

            if (finalFile.exists()) finalFile.delete()
            tempFile.renameTo(finalFile)

            val fileSize = finalFile.length()
            val chunkCount = ((fileSize + LocalFileStorage.CHUNK_RAW_BYTES - 1) / LocalFileStorage.CHUNK_RAW_BYTES)
                .toInt()
                .coerceAtLeast(1)

            CompiledPdfBuildResult(
                entity = CompiledPdfEntity(
                    id = id,
                    collegeCode = collegeCode,
                    subjectId = subjectId,
                    subjectName = subjectName,
                    unit = unit,
                    fileName = displayFileName,
                    pageCount = currentPageNumber,
                    approvedClassCount = chronologicalUnique.size,
                    fileSizeBytes = fileSize,
                    chunkCount = chunkCount,
                    updatedByUid = updatedByUid
                ),
                outputFile = finalFile
            )
        } catch (t: Throwable) {
            runCatching { document.close() }
            if (tempFile.exists()) tempFile.delete()
            throw t
        }
    }

    fun compiledPdfId(subjectId: String, unit: Int): String = "${subjectId}_unit_${unit}"

    private fun drawHeaderAndFooter(
        canvas: Canvas,
        subjectName: String,
        unit: Int,
        submission: SubmissionEntity,
        subPageLabel: String?,
        globalPageNumber: Int
    ) {
        canvas.drawColor(Color.WHITE)

        val headerBg = Paint().apply {
            color = Color.rgb(244, 246, 251)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), HEADER_HEIGHT, headerBg)

        val accentBar = Paint().apply {
            color = Color.rgb(30, 64, 175)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 4f, accentBar)

        val divider = Paint().apply {
            color = Color.rgb(203, 213, 225)
            strokeWidth = 1f
        }
        canvas.drawLine(0f, HEADER_HEIGHT, PAGE_WIDTH.toFloat(), HEADER_HEIGHT, divider)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(71, 85, 105)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val dateBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 64, 175)
            textSize = 10f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }

        val pageSuffix = subPageLabel?.let { " • $it" } ?: ""
        canvas.drawText(
            "$subjectName  •  Unit $unit$pageSuffix",
            MARGIN_H,
            24f,
            titlePaint
        )
        canvas.drawText(
            submission.classDate,
            PAGE_WIDTH - MARGIN_H,
            24f,
            dateBadgePaint
        )
        val truncatedTopic = if (submission.topic.length > 62) {
            submission.topic.take(59) + "..."
        } else {
            submission.topic
        }
        canvas.drawText(
            "Topic: $truncatedTopic",
            MARGIN_H,
            42f,
            metaPaint
        )
        canvas.drawText(
            "Submitted by ${submission.studentName} (${submission.collegeCode})",
            MARGIN_H,
            56f,
            metaPaint
        )

        canvas.drawLine(MARGIN_H, PAGE_HEIGHT - FOOTER_HEIGHT, PAGE_WIDTH - MARGIN_H, PAGE_HEIGHT - FOOTER_HEIGHT, divider)
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        canvas.drawText("ClassHub Official Compiled Notes", MARGIN_H, PAGE_HEIGHT - 10f, footerPaint)
        footerPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Page $globalPageNumber", PAGE_WIDTH - MARGIN_H, PAGE_HEIGHT - 10f, footerPaint)
    }

    private fun drawBitmapFitted(canvas: Canvas, bitmap: Bitmap) {
        val availLeft = MARGIN_H
        val availTop = HEADER_HEIGHT + 10f
        val availRight = PAGE_WIDTH - MARGIN_H
        val availBottom = PAGE_HEIGHT - FOOTER_HEIGHT - 8f

        val availW = availRight - availLeft
        val availH = availBottom - availTop

        val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale

        val left = availLeft + (availW - drawW) / 2f
        val top = availTop + (availH - drawH) / 2f

        val src = Rect(0, 0, bitmap.width, bitmap.height)
        val dst = RectF(left, top, left + drawW, top + drawH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, src, dst, paint)
    }

    private fun decodeOrientedBitmap(file: File, maxDim: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        var sampleSize = 1
        while (opts.outWidth / sampleSize > maxDim || opts.outHeight / sampleSize > maxDim) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

        val orientation = runCatching {
            ExifInterface(file.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return decoded

        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (rotated !== decoded) decoded.recycle()
        return rotated
    }
}
