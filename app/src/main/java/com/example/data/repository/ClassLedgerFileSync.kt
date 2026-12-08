package com.example.data.repository

import com.example.data.local.CompiledPdfEntity
import com.example.data.local.SubmissionEntity
import com.example.data.pdf.PdfCompilerService
import com.example.data.remote.OperationType
import com.example.data.remote.handleFirestoreError
import com.example.data.storage.LocalFileStorage
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.File

class ClassLedgerFileSync(
    private val db: FirebaseFirestore,
    private val storage: LocalFileStorage,
    private val pdfCompiler: PdfCompilerService
) {
    private val compileMutex = Mutex()

    suspend fun uploadSubmissionChunks(
        submissionRef: DocumentReference,
        uid: String,
        chunksBase64: List<String>
    ) {
        chunksBase64.chunked(200).forEachIndexed { batchIndex, group ->
            val batch = db.batch()
            group.forEachIndexed { localIdx, data ->
                val chunkIndex = batchIndex * 200 + localIdx
                val chunkRef = submissionRef.collection("chunks").document(chunkIndex.toString())
                batch.set(
                    chunkRef,
                    mapOf(
                        "userId" to uid,
                        "chunkIndex" to chunkIndex,
                        "dataBase64" to data,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun deleteChunksQuietly(parentRef: DocumentReference, chunkCount: Int) {
        if (chunkCount <= 0) return
        val batch = db.batch()
        for (idx in 0 until chunkCount) {
            batch.delete(parentRef.collection("chunks").document(idx.toString()))
        }
        runCatching { batch.commit().await() }
    }

    suspend fun ensureSubmissionFileCached(submission: SubmissionEntity): Result<File> {
        val targetFile = storage.submissionCacheFile(submission.id, submission.resolvedFileType())
        if (targetFile.exists() && targetFile.length() == submission.fileSizeBytes && targetFile.length() > 0L) {
            return Result.success(targetFile)
        }
        val chunksPath = "colleges/${submission.collegeCode}/submissions/${submission.id}/chunks"
        return try {
            val submissionRef = db.collection("colleges")
                .document(submission.collegeCode)
                .collection("submissions")
                .document(submission.id)

            val chunks = mutableListOf<String>()
            for (idx in 0 until submission.chunkCount.coerceAtLeast(1)) {
                val snap = submissionRef.collection("chunks").document(idx.toString()).get().await()
                val encoded = snap.getString("dataBase64")
                    ?: error("Missing note chunk $idx on cloud server.")
                chunks.add(encoded)
            }
            val file = storage.writeBase64ChunksToFile(chunks, targetFile)
            Result.success(file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, chunksPath)
            Result.failure(e)
        }
    }

    suspend fun ensureCompiledPdfCached(pdf: CompiledPdfEntity): Result<File> {
        val targetFile = storage.compiledPdfCacheFile(pdf.id)
        val stampFile = storage.compiledPdfStampFile(pdf.id)
        val expectedStamp = "${pdf.updatedAt?.seconds ?: 0L}_${pdf.fileSizeBytes}_${pdf.pageCount}"
        if (targetFile.exists() &&
            targetFile.length() == pdf.fileSizeBytes &&
            stampFile.exists() &&
            runCatching { stampFile.readText() }.getOrNull() == expectedStamp
        ) {
            return Result.success(targetFile)
        }

        val chunksPath = "colleges/${pdf.collegeCode}/compiled_pdfs/${pdf.id}/chunks"
        return try {
            val pdfRef = db.collection("colleges")
                .document(pdf.collegeCode)
                .collection("compiled_pdfs")
                .document(pdf.id)

            val chunks = mutableListOf<String>()
            for (idx in 0 until pdf.chunkCount.coerceAtLeast(1)) {
                val snap = pdfRef.collection("chunks").document(idx.toString()).get().await()
                val encoded = snap.getString("dataBase64")
                    ?: error("Missing compiled PDF chunk $idx on cloud server.")
                chunks.add(encoded)
            }
            val written = storage.writeBase64ChunksToFile(chunks, targetFile)
            runCatching { stampFile.writeText(expectedStamp) }
            Result.success(written)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, chunksPath)
            Result.failure(e)
        }
    }

    suspend fun rebuildAndUploadCompiledPdf(
        collegeCode: String,
        subjectId: String,
        subjectName: String,
        unit: Int,
        adminUid: String
    ) {
        compileMutex.withLock {
            val collegeRef = db.collection("colleges").document(collegeCode)
            val approvedSnapshots = collegeRef.collection("submissions")
                .whereEqualTo("subjectId", subjectId)
                .get()
                .await()

            val approved = approvedSnapshots
                .toObjects(SubmissionEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.unit == unit && it.isApproved() }

            // Ensure every approved submission file is cached locally before compiling PDF
            for (sub in approved) {
                ensureSubmissionFileCached(sub).getOrThrow()
            }

            val pdfId = pdfCompiler.compiledPdfId(subjectId, unit)
            val pdfRef = collegeRef.collection("compiled_pdfs").document(pdfId)
            val existingPdfSnap = pdfRef.get().await()
            val oldChunkCount = (existingPdfSnap.getLong("chunkCount") ?: 0L).toInt()

            val built = pdfCompiler.compileSubjectUnitPdf(
                collegeCode = collegeCode,
                subjectId = subjectId,
                subjectName = subjectName,
                unit = unit,
                approvedSubmissions = approved,
                updatedByUid = adminUid
            )

            if (built == null) {
                if (existingPdfSnap.exists()) {
                    deleteChunksQuietly(pdfRef, oldChunkCount)
                    pdfRef.delete().await()
                }
                return
            }

            val chunksBase64 = storage.encodeFileToBase64ChunksAsync(built.outputFile)
            if (chunksBase64.size > LocalFileStorage.MAX_CHUNKS) {
                error("Compiled Unit PDF exceeds 5.5 MB cloud sync limit.")
            }

            // Upload new chunks
            chunksBase64.forEachIndexed { idx, data ->
                pdfRef.collection("chunks").document(idx.toString()).set(
                    mapOf(
                        "userId" to adminUid,
                        "chunkIndex" to idx,
                        "dataBase64" to data,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Delete leftover old chunks if the new PDF is smaller
            if (oldChunkCount > chunksBase64.size) {
                val trimBatch = db.batch()
                for (idx in chunksBase64.size until oldChunkCount) {
                    trimBatch.delete(pdfRef.collection("chunks").document(idx.toString()))
                }
                runCatching { trimBatch.commit().await() }
            }

            val entity = built.entity.copy(chunkCount = chunksBase64.size)
            if (existingPdfSnap.exists()) {
                pdfRef.update(
                    mapOf(
                        "subjectName" to entity.subjectName,
                        "fileName" to entity.fileName,
                        "pageCount" to entity.pageCount,
                        "approvedClassCount" to entity.approvedClassCount,
                        "fileSizeBytes" to entity.fileSizeBytes,
                        "chunkCount" to entity.chunkCount,
                        "updatedByUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                pdfRef.set(
                    mapOf(
                        "collegeCode" to entity.collegeCode,
                        "subjectId" to entity.subjectId,
                        "subjectName" to entity.subjectName,
                        "unit" to entity.unit,
                        "fileName" to entity.fileName,
                        "pageCount" to entity.pageCount,
                        "approvedClassCount" to entity.approvedClassCount,
                        "fileSizeBytes" to entity.fileSizeBytes,
                        "chunkCount" to entity.chunkCount,
                        "updatedByUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }
}
