package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.data.local.AdminMemberEntity
import com.example.data.local.AppReleaseConfig
import com.example.data.local.ClassSlotEntity
import com.example.data.local.CollegeEntity
import com.example.data.local.CompiledPdfEntity
import com.example.data.local.StudentEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SubmissionEntity
import com.example.data.local.SubmissionFileType
import com.example.data.pdf.PdfCompilerService
import com.example.data.remote.OperationType
import com.example.data.remote.friendlyFirestoreMessage
import com.example.data.remote.handleFirestoreError
import com.example.data.storage.LocalFileStorage
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

sealed class AuthResult {
    data class StudentSuccess(val student: StudentEntity, val college: CollegeEntity) : AuthResult()
    data object DeveloperSuccess : AuthResult()
    data class Error(val message: String) : AuthResult()
}

sealed class OperationResult {
    data class Success(val message: String) : OperationResult()
    data class Error(val message: String) : OperationResult()
}

data class DeveloperCredentials(
    val developerId: String = ClassLedgerRepository.DEFAULT_DEVELOPER_ID,
    val password: String = ClassLedgerRepository.DEFAULT_DEVELOPER_PASSWORD
)

class ClassLedgerRepository(
    private val db: FirebaseFirestore,
    private val storage: LocalFileStorage,
    private val pdfCompiler: PdfCompilerService,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        storage = LocalFileStorage(context.applicationContext),
        pdfCompiler = PdfCompilerService(LocalFileStorage(context.applicationContext))
    )

    companion object {
        const val DEFAULT_DEVELOPER_ID = "cl_admin"
        const val DEFAULT_DEVELOPER_PASSWORD = "Notes@2026"
        const val MAX_SUBMISSIONS_PER_CLASS_SLOT = 3
        private val BOOTSTRAPPED_ADMIN_EMAILS = setOf(
            "sir.arjith1@gmail.com",
            "ajgamer3521@gmail.com"
        )
    }

    private val fileSync = ClassLedgerFileSync(db, storage, pdfCompiler)

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google first.")

    fun createCameraCaptureUri(): Pair<File, Uri> = storage.createCameraCaptureUri()

    fun getShareUri(filePath: String): Uri? {
        val f = File(filePath)
        return if (f.exists()) storage.getShareUriForFile(f) else null
    }

    fun slotDocumentId(subjectId: String, unit: Int, classDate: String): String =
        "${subjectId}_u${unit}_${classDate}"

    // --- Admin & Credential Streams ---

    fun observeIsFirestoreAdmin(uid: String, email: String?, emailVerified: Boolean): Flow<Boolean> {
        val isBootstrapped = emailVerified &&
            email?.trim()?.lowercase() in BOOTSTRAPPED_ADMIN_EMAILS
        if (isBootstrapped) {
            return flow { emit(true) }
        }
        if (uid.isBlank()) return flow { emit(false) }
        val path = "admins/$uid"
        return db.collection("admins").document(uid)
            .snapshots()
            .map { it.exists() }
            .catch { error ->
                if (error is CancellationException &&
                    generateSequence<Throwable>(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .none()
                ) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(error, OperationType.GET, path)
                }
                emit(false)
            }
    }

    fun observeDeveloperCredentials(): Flow<DeveloperCredentials> = flow {
        val uid = requireUserId()
        val path = "app_settings/developer_credentials"
        emitAll(
            db.collection("app_settings").document("developer_credentials")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        DeveloperCredentials(
                            developerId = snap.getString("developerId") ?: DEFAULT_DEVELOPER_ID,
                            password = snap.getString("password") ?: DEFAULT_DEVELOPER_PASSWORD
                        )
                    } else {
                        DeveloperCredentials()
                    }
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeAdmins(): Flow<List<AdminMemberEntity>> = flow {
        val uid = requireUserId()
        val path = "admins"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminMemberEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.email }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAppReleaseConfig(): Flow<AppReleaseConfig?> = flow {
        val uid = requireUserId()
        val path = "app_releases/current"
        emitAll(
            db.collection("app_releases").document("current")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AppReleaseConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    // --- Student & College Streams ---

    fun observeMyStudentProfile(uid: String): Flow<StudentEntity?> {
        if (uid.isBlank()) return flow { emit(null) }
        val path = "students/$uid"
        return db.collection("students").document(uid)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(StudentEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { error ->
                logStreamError(error, OperationType.GET, path, uid)
                throw error
            }
    }

    fun observeColleges(): Flow<List<CollegeEntity>> = flow {
        val uid = requireUserId()
        val path = "colleges"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CollegeEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.code }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeCollege(collegeCode: String): Flow<CollegeEntity?> {
        val code = collegeCode.trim().uppercase()
        if (code.isBlank()) return flow { emit(null) }
        val path = "colleges/$code"
        return db.collection("colleges").document(code)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(CollegeEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                } else null
            }
            .catch { error ->
                if (auth.currentUser != null) {
                    logStreamError(error, OperationType.GET, path, auth.currentUser?.uid ?: "")
                }
                throw error
            }
    }

    fun observeAllSubjects(): Flow<List<SubjectEntity>> = flow {
        val uid = requireUserId()
        val path = "collectionGroup/subjects"
        emitAll(
            db.collectionGroup("subjects")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubjectEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<SubjectEntity> { it.collegeCode }.thenBy { it.name })
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeSubjectsForCollege(collegeCode: String): Flow<List<SubjectEntity>> = flow {
        val uid = requireUserId()
        val code = collegeCode.trim().uppercase()
        val path = "colleges/$code/subjects"
        emitAll(
            db.collection("colleges").document(code).collection("subjects")
                .whereEqualTo("collegeCode", code)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubjectEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllSubmissions(): Flow<List<SubmissionEntity>> = flow {
        val uid = requireUserId()
        val path = "collectionGroup/submissions"
        emitAll(
            db.collectionGroup("submissions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubmissionEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeStudentSubmissions(collegeCode: String, studentUid: String): Flow<List<SubmissionEntity>> = flow {
        val uid = requireUserId()
        val code = collegeCode.trim().uppercase()
        val path = "colleges/$code/submissions"
        emitAll(
            db.collection("colleges").document(code).collection("submissions")
                .whereEqualTo("userId", studentUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SubmissionEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeSlotStatus(
        collegeCode: String,
        subjectId: String,
        unit: Int,
        classDate: String,
        studentUid: String
    ): Flow<Pair<Int, Boolean>> = flow {
        val uid = requireUserId()
        val code = collegeCode.trim().uppercase()
        val slotId = slotDocumentId(subjectId, unit, classDate)
        val path = "colleges/$code/class_slots/$slotId"
        emitAll(
            db.collection("colleges").document(code).collection("class_slots").document(slotId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        val slot = snap.toObject(ClassSlotEntity::class.java)
                        val count = slot?.submissionCount ?: 0
                        val hasUploaded = slot?.submitterUids?.contains(studentUid) == true
                        count to hasUploaded
                    } else {
                        0 to false
                    }
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeCompiledPdfsForCollege(collegeCode: String): Flow<List<CompiledPdfEntity>> = flow {
        val uid = requireUserId()
        val code = collegeCode.trim().uppercase()
        val path = "colleges/$code/compiled_pdfs"
        emitAll(
            db.collection("colleges").document(code).collection("compiled_pdfs")
                .whereEqualTo("collegeCode", code)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CompiledPdfEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareBy<CompiledPdfEntity> { it.subjectName }.thenBy { it.unit })
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAllCompiledPdfs(): Flow<List<CompiledPdfEntity>> = flow {
        val uid = requireUserId()
        val path = "collectionGroup/compiled_pdfs"
        emitAll(
            db.collectionGroup("compiled_pdfs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CompiledPdfEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<CompiledPdfEntity> { it.collegeCode }
                                .thenBy { it.subjectName }
                                .thenBy { it.unit }
                        )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    // --- Student Auth & Registration ---

    suspend fun createStudentAccount(
        name: String,
        phone: String,
        email: String,
        collegeCodeInput: String
    ): AuthResult {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        val cleanEmail = email.trim()
        val cleanCode = collegeCodeInput.trim().uppercase()

        if (cleanName.isBlank()) return AuthResult.Error("Please enter your full name.")
        if (cleanPhone.filter { it.isDigit() }.length < 7) {
            return AuthResult.Error("Please enter a valid phone number.")
        }
        if (!cleanEmail.contains("@") || !cleanEmail.contains(".") || cleanEmail.length < 5) {
            return AuthResult.Error("Please enter a valid email address.")
        }
        if (cleanCode.length < 3 || !cleanCode.matches(Regex("^[A-Z0-9_\\-]+$"))) {
            return AuthResult.Error("Please enter a valid college code (letters/numbers, min 3 chars).")
        }

        return try {
            val uid = requireUserId()
            val collegeSnap = db.collection("colleges").document(cleanCode).get().await()
            val college = collegeSnap.toObject(CollegeEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return AuthResult.Error("College code \"$cleanCode\" is not authorized. Ask your admin to add it first.")

            val studentRef = db.collection("students").document(uid)
            val existingSnap = studentRef.get().await()
            val normalizedName = cleanName.lowercase()
            val payload = if (existingSnap.exists()) {
                mapOf(
                    "name" to cleanName,
                    "normalizedName" to normalizedName,
                    "phone" to cleanPhone,
                    "email" to cleanEmail,
                    "collegeCode" to cleanCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            } else {
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "normalizedName" to normalizedName,
                    "phone" to cleanPhone,
                    "email" to cleanEmail,
                    "collegeCode" to cleanCode,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            }
            if (existingSnap.exists()) studentRef.update(payload).await() else studentRef.set(payload).await()

            val saved = studentRef.get().await()
                .toObject(StudentEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: StudentEntity(
                    id = uid,
                    userId = uid,
                    name = cleanName,
                    normalizedName = normalizedName,
                    phone = cleanPhone,
                    email = cleanEmail,
                    collegeCode = cleanCode
                )
            AuthResult.StudentSuccess(saved, college)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "students/${auth.currentUser?.uid}")
            AuthResult.Error(friendlyFirestoreMessage(e, "Failed to create student account."))
        }
    }

    suspend fun signInStudent(name: String, collegeCodeInput: String): AuthResult {
        val cleanName = name.trim()
        val cleanCode = collegeCodeInput.trim().uppercase()
        if (cleanName.isBlank()) return AuthResult.Error("Please enter your registered name.")
        if (cleanCode.isBlank()) return AuthResult.Error("Please enter your college code.")

        return try {
            val uid = requireUserId()
            val collegeSnap = db.collection("colleges").document(cleanCode).get().await()
            val college = collegeSnap.toObject(CollegeEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return AuthResult.Error("College code \"$cleanCode\" is not in the authorized colleges list.")

            val studentSnap = db.collection("students").document(uid).get().await()
            val student = studentSnap.toObject(StudentEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return AuthResult.Error("No student profile found for this Google account yet. Tap Register first.")

            if (student.collegeCode != cleanCode || student.normalizedName != cleanName.lowercase()) {
                return AuthResult.Error("Name or College Code doesn't match your registered profile (${student.name} · ${student.collegeCode}).")
            }
            AuthResult.StudentSuccess(student, college)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "students/${auth.currentUser?.uid}")
            AuthResult.Error(friendlyFirestoreMessage(e, "Unable to sign in right now."))
        }
    }

    suspend fun quickSignInExistingStudent(student: StudentEntity): AuthResult {
        return try {
            requireUserId()
            val collegeSnap = db.collection("colleges").document(student.collegeCode).get().await()
            val college = collegeSnap.toObject(CollegeEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return AuthResult.Error("Your college (${student.collegeCode}) is no longer active.")
            AuthResult.StudentSuccess(student, college)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "colleges/${student.collegeCode}")
            AuthResult.Error(friendlyFirestoreMessage(e, "Unable to open student dashboard."))
        }
    }

    suspend fun signInDeveloper(
        developerId: String,
        password: String,
        isFirestoreAdmin: Boolean
    ): AuthResult {
        if (!isFirestoreAdmin) {
            val email = auth.currentUser?.email ?: "your Google account"
            return AuthResult.Error(
                "Cloud admin permission is required. Signed in as $email — switch to an authorized Admin Google account or ask the owner to add your UID."
            )
        }
        return try {
            val credsSnap = db.collection("app_settings").document("developer_credentials").get().await()
            val activeId = credsSnap.getString("developerId") ?: DEFAULT_DEVELOPER_ID
            val activePass = credsSnap.getString("password") ?: DEFAULT_DEVELOPER_PASSWORD
            if (developerId.trim() == activeId && password == activePass) {
                AuthResult.DeveloperSuccess
            } else {
                AuthResult.Error("Invalid Developer ID or Password.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "app_settings/developer_credentials")
            AuthResult.Error(friendlyFirestoreMessage(e, "Unable to verify developer credentials."))
        }
    }

    suspend fun updateDeveloperCredentials(
        currentPassword: String,
        newDeveloperId: String,
        newPassword: String
    ): OperationResult {
        val cleanId = newDeveloperId.trim()
        if (cleanId.length < 3) return OperationResult.Error("Developer ID must be at least 3 characters.")
        if (newPassword.length < 6) return OperationResult.Error("New password must be at least 6 characters.")

        return try {
            val uid = requireUserId()
            val ref = db.collection("app_settings").document("developer_credentials")
            val snap = ref.get().await()
            val storedPassword = snap.getString("password") ?: DEFAULT_DEVELOPER_PASSWORD
            if (currentPassword != storedPassword) {
                return OperationResult.Error("Current password is incorrect.")
            }
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "developerId" to cleanId,
                        "password" to newPassword,
                        "updatedByUid" to uid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "developerId" to cleanId,
                        "password" to newPassword,
                        "updatedByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            OperationResult.Success("Developer credentials synced across all admin devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_settings/developer_credentials")
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to update developer credentials."))
        }
    }

    // --- Student Upload & Delete ---

    suspend fun submitNote(
        student: StudentEntity,
        subject: SubjectEntity,
        unit: Int,
        topic: String,
        classDate: String,
        sourceUri: Uri?,
        capturedCameraFile: File?,
        forcedType: SubmissionFileType?
    ): OperationResult {
        val cleanTopic = topic.trim()
        if (cleanTopic.isBlank()) return OperationResult.Error("Please enter the lecture topic.")
        if (unit !in 1..4) return OperationResult.Error("Unit must be between 1 and 4.")
        if (subject.collegeCode != student.collegeCode) {
            return OperationResult.Error("Selected subject does not belong to your college.")
        }

        val prepared = try {
            when {
                capturedCameraFile != null && capturedCameraFile.exists() ->
                    storage.prepareUploadFromCameraFile(capturedCameraFile, "camera_${classDate}_unit${unit}.jpg")
                sourceUri != null ->
                    storage.prepareUploadFromUri(sourceUri, forcedType)
                else -> return OperationResult.Error("Please capture a photo or pick a JPG, PNG, or PDF file.")
            }
        } catch (t: Throwable) {
            return OperationResult.Error(t.message ?: "Failed to prepare attachment.")
        }

        val collegeRef = db.collection("colleges").document(student.collegeCode)
        val submissionRef = collegeRef.collection("submissions").document()
        val slotId = slotDocumentId(subject.id, unit, classDate)
        val slotRef = collegeRef.collection("class_slots").document(slotId)
        val chunkCount = prepared.chunksBase64.size

        return try {
            val uid = requireUserId()
            // 1. Pre-check slot before uploading chunks
            val preSlot = slotRef.get().await().toObject(ClassSlotEntity::class.java)
            if (preSlot != null) {
                if (uid in preSlot.submitterUids) {
                    prepared.tempFile.delete()
                    return OperationResult.Error(
                        "You already uploaded a note for ${subject.name} Unit $unit on $classDate. Delete your old note first."
                    )
                }
                if (preSlot.submissionCount >= MAX_SUBMISSIONS_PER_CLASS_SLOT) {
                    prepared.tempFile.delete()
                    return OperationResult.Error("All 3 submission slots for this class date are already filled.")
                }
            }

            // 2. Upload binary chunks
            fileSync.uploadSubmissionChunks(submissionRef, uid, prepared.chunksBase64)

            // 3. Atomic transaction for slot check + submission creation
            val newCount = try {
                db.runTransaction { tx ->
                    val slotSnap = tx.get(slotRef)
                    val existingUids = (slotSnap.get("submitterUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        ?: emptyList()
                    val existingCount = (slotSnap.getLong("submissionCount") ?: 0L).toInt()

                    if (uid in existingUids) {
                        throw IllegalStateException("ALREADY_UPLOADED")
                    }
                    if (existingCount >= MAX_SUBMISSIONS_PER_CLASS_SLOT) {
                        throw IllegalStateException("SLOTS_FULL")
                    }

                    val updatedUids = existingUids + uid
                    val updatedCount = existingCount + 1

                    if (slotSnap.exists()) {
                        tx.update(
                            slotRef,
                            mapOf(
                                "submissionCount" to updatedCount,
                                "submitterUids" to updatedUids,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.set(
                            slotRef,
                            mapOf(
                                "collegeCode" to student.collegeCode,
                                "subjectId" to subject.id,
                                "unit" to unit,
                                "classDate" to classDate,
                                "submissionCount" to updatedCount,
                                "submitterUids" to updatedUids,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    tx.set(
                        submissionRef,
                        mapOf(
                            "userId" to uid,
                            "studentName" to student.name,
                            "collegeCode" to student.collegeCode,
                            "subjectId" to subject.id,
                            "subjectName" to subject.name,
                            "unit" to unit,
                            "topic" to cleanTopic,
                            "classDate" to classDate,
                            "fileType" to prepared.fileType.name,
                            "originalFileName" to prepared.originalFileName,
                            "fileSizeBytes" to prepared.fileSizeBytes,
                            "chunkCount" to chunkCount,
                            "status" to "PENDING",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    updatedCount
                }.await()
            } catch (e: Exception) {
                fileSync.deleteChunksQuietly(submissionRef, chunkCount)
                throw e
            }

            // Cache uploaded file locally for instant preview
            val cacheDest = storage.submissionCacheFile(submissionRef.id, prepared.fileType)
            runCatching { prepared.tempFile.copyTo(cacheDest, overwrite = true) }
            prepared.tempFile.delete()

            OperationResult.Success("Uploaded to cloud ($newCount / $MAX_SUBMISSIONS_PER_CLASS_SLOT slots filled).")
        } catch (e: CancellationException) {
            prepared.tempFile.delete()
            throw e
        } catch (e: Exception) {
            prepared.tempFile.delete()
            when {
                e.message == "ALREADY_UPLOADED" -> OperationResult.Error(
                    "You already uploaded a note for ${subject.name} Unit $unit on $classDate. Delete your old note first."
                )
                e.message == "SLOTS_FULL" -> OperationResult.Error(
                    "Maximum 3 student uploads reached for this class."
                )
                else -> {
                    handleFirestoreError(e, OperationType.CREATE, submissionRef.path)
                    OperationResult.Error(friendlyFirestoreMessage(e, "Failed to upload note to cloud."))
                }
            }
        }
    }

    suspend fun deleteStudentSubmission(submission: SubmissionEntity): OperationResult {
        if (submission.isApproved()) {
            return OperationResult.Error("Approved notes cannot be deleted.")
        }
        val collegeRef = db.collection("colleges").document(submission.collegeCode)
        val submissionRef = collegeRef.collection("submissions").document(submission.id)
        val slotRef = collegeRef.collection("class_slots")
            .document(slotDocumentId(submission.subjectId, submission.unit, submission.classDate))

        return try {
            val uid = requireUserId()
            if (submission.userId != uid) {
                return OperationResult.Error("You can only delete your own submitted notes.")
            }
            db.runTransaction { tx ->
                val subSnap = tx.get(submissionRef)
                if (!subSnap.exists()) return@runTransaction
                if (subSnap.getString("status") == "APPROVED") {
                    throw IllegalStateException("APPROVED_LOCKED")
                }
                val slotSnap = tx.get(slotRef)
                if (slotSnap.exists()) {
                    val existingUids = (slotSnap.get("submitterUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        ?: emptyList()
                    val filteredUids = existingUids.filter { it != uid }
                    tx.update(
                        slotRef,
                        mapOf(
                            "submissionCount" to filteredUids.size,
                            "submitterUids" to filteredUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                tx.delete(submissionRef)
            }.await()

            fileSync.deleteChunksQuietly(submissionRef, submission.chunkCount)
            storage.deleteSubmissionCache(submission.id)
            OperationResult.Success("Deleted note and synced across devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e.message == "APPROVED_LOCKED") {
                return OperationResult.Error("Approved notes cannot be deleted.")
            }
            handleFirestoreError(e, OperationType.DELETE, submissionRef.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Unable to delete note."))
        }
    }

    // --- Developer Approval & Cloud PDF Compilation ---

    suspend fun approveSubmission(submission: SubmissionEntity): OperationResult {
        val collegeRef = db.collection("colleges").document(submission.collegeCode)
        val targetRef = collegeRef.collection("submissions").document(submission.id)
        val slotRef = collegeRef.collection("class_slots")
            .document(slotDocumentId(submission.subjectId, submission.unit, submission.classDate))

        return try {
            val adminUid = requireUserId()
            val sameSlotSubs = collegeRef.collection("submissions")
                .whereEqualTo("subjectId", submission.subjectId)
                .get()
                .await()
                .toObjects(SubmissionEntity::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter {
                    it.unit == submission.unit &&
                        it.classDate == submission.classDate &&
                        it.id != submission.id &&
                        it.isApproved()
                }

            val removedUserIds = sameSlotSubs.map { it.userId }.toSet()

            db.runTransaction { tx ->
                val slotSnap = tx.get(slotRef)
                tx.update(
                    targetRef,
                    mapOf(
                        "status" to "APPROVED",
                        "reviewedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                sameSlotSubs.forEach { old ->
                    tx.delete(collegeRef.collection("submissions").document(old.id))
                }
                if (slotSnap.exists() && removedUserIds.isNotEmpty()) {
                    val existingUids = (slotSnap.get("submitterUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        ?: emptyList()
                    val keptUids = existingUids.filterNot { it in removedUserIds }
                    tx.update(
                        slotRef,
                        mapOf(
                            "submissionCount" to keptUids.size,
                            "submitterUids" to keptUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            sameSlotSubs.forEach { old ->
                fileSync.deleteChunksQuietly(collegeRef.collection("submissions").document(old.id), old.chunkCount)
                storage.deleteSubmissionCache(old.id)
            }

            fileSync.rebuildAndUploadCompiledPdf(
                collegeCode = submission.collegeCode,
                subjectId = submission.subjectId,
                subjectName = submission.subjectName,
                unit = submission.unit,
                adminUid = adminUid
            )

            val replacedNames = sameSlotSubs.joinToString(", ") { it.studentName }
            OperationResult.Success(
                if (replacedNames.isNotEmpty()) {
                    "Approved! Replaced $replacedNames's previous note & synced ${submission.subjectName} Unit ${submission.unit} PDF."
                } else {
                    "Approved & synced ${submission.subjectName} Unit ${submission.unit} PDF across all devices."
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, targetRef.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to approve submission."))
        }
    }

    suspend fun rejectSubmission(submission: SubmissionEntity): OperationResult {
        val collegeRef = db.collection("colleges").document(submission.collegeCode)
        val targetRef = collegeRef.collection("submissions").document(submission.id)
        val slotRef = collegeRef.collection("class_slots")
            .document(slotDocumentId(submission.subjectId, submission.unit, submission.classDate))

        return try {
            val adminUid = requireUserId()
            val wasApproved = submission.isApproved()
            db.runTransaction { tx ->
                val slotSnap = tx.get(slotRef)
                tx.delete(targetRef)
                if (slotSnap.exists()) {
                    val existingUids = (slotSnap.get("submitterUids") as? List<*>)
                        ?.filterIsInstance<String>()
                        ?: emptyList()
                    val keptUids = existingUids.filter { it != submission.userId }
                    tx.update(
                        slotRef,
                        mapOf(
                            "submissionCount" to keptUids.size,
                            "submitterUids" to keptUids,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            fileSync.deleteChunksQuietly(targetRef, submission.chunkCount)
            storage.deleteSubmissionCache(submission.id)

            if (wasApproved) {
                fileSync.rebuildAndUploadCompiledPdf(
                    collegeCode = submission.collegeCode,
                    subjectId = submission.subjectId,
                    subjectName = submission.subjectName,
                    unit = submission.unit,
                    adminUid = adminUid
                )
            }
            OperationResult.Success("Submission rejected and removed across all devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, targetRef.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to reject submission."))
        }
    }

    suspend fun ensureSubmissionFileCached(submission: SubmissionEntity): Result<File> =
        fileSync.ensureSubmissionFileCached(submission)

    suspend fun ensureCompiledPdfCached(pdf: CompiledPdfEntity): Result<File> =
        fileSync.ensureCompiledPdfCached(pdf)

    // --- College, Subject & Admin Management ---

    suspend fun addCollege(codeInput: String, nameInput: String): OperationResult {
        val code = codeInput.trim().uppercase()
        val name = nameInput.trim()
        if (code.length < 3 || !code.matches(Regex("^[A-Z0-9_\\-]+$"))) {
            return OperationResult.Error("College code must be 3+ uppercase letters/digits (- or _).")
        }
        if (name.isBlank()) return OperationResult.Error("Please enter the college name.")

        val ref = db.collection("colleges").document(code)
        return try {
            val uid = requireUserId()
            if (ref.get().await().exists()) {
                return OperationResult.Error("College code $code already exists.")
            }
            ref.set(
                mapOf(
                    "code" to code,
                    "name" to name,
                    "active" to true,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            OperationResult.Success("Added college $code ($name) to cloud.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to add college."))
        }
    }

    suspend fun updateCollegeName(codeInput: String, newNameInput: String): OperationResult {
        val code = codeInput.trim().uppercase()
        val newName = newNameInput.trim()
        if (newName.isBlank()) return OperationResult.Error("Please enter the college name.")
        val ref = db.collection("colleges").document(code)
        return try {
            requireUserId()
            ref.update(
                mapOf(
                    "name" to newName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            OperationResult.Success("Updated $code name across all devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, ref.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to update college."))
        }
    }

    suspend fun deleteCollege(codeInput: String): OperationResult {
        val code = codeInput.trim().uppercase()
        val collegeRef = db.collection("colleges").document(code)
        return try {
            requireUserId()
            // Clean up subcollections
            val subs = collegeRef.collection("submissions").get().await()
                .toObjects(SubmissionEntity::class.java)
            subs.forEach { sub ->
                val subRef = collegeRef.collection("submissions").document(sub.id)
                fileSync.deleteChunksQuietly(subRef, sub.chunkCount)
                storage.deleteSubmissionCache(sub.id)
                subRef.delete().await()
            }
            val pdfs = collegeRef.collection("compiled_pdfs").get().await()
                .toObjects(CompiledPdfEntity::class.java)
            pdfs.forEach { pdf ->
                val pdfRef = collegeRef.collection("compiled_pdfs").document(pdf.id)
                fileSync.deleteChunksQuietly(pdfRef, pdf.chunkCount)
                storage.deleteCompiledPdfCache(pdf.id)
                pdfRef.delete().await()
            }
            val slots = collegeRef.collection("class_slots").get().await()
            slots.documents.forEach { it.reference.delete().await() }

            val subjects = collegeRef.collection("subjects").get().await()
            subjects.documents.forEach { it.reference.delete().await() }

            collegeRef.delete().await()
            OperationResult.Success("Removed college $code across all devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collegeRef.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to delete college."))
        }
    }

    suspend fun addSubject(collegeCodeInput: String, subjectNameInput: String): OperationResult {
        val code = collegeCodeInput.trim().uppercase()
        val name = subjectNameInput.trim()
        if (name.isBlank()) return OperationResult.Error("Please enter a subject name.")
        val collegeRef = db.collection("colleges").document(code)
        return try {
            val uid = requireUserId()
            if (!collegeRef.get().await().exists()) {
                return OperationResult.Error("College $code does not exist.")
            }
            val normalized = name.lowercase()
            val existing = collegeRef.collection("subjects")
                .whereEqualTo("collegeCode", code)
                .get()
                .await()
                .toObjects(SubjectEntity::class.java)
            if (existing.any { it.normalizedName == normalized }) {
                return OperationResult.Error("Subject \"$name\" already exists under $code.")
            }
            collegeRef.collection("subjects").document().set(
                mapOf(
                    "collegeCode" to code,
                    "name" to name,
                    "normalizedName" to normalized,
                    "createdByUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            OperationResult.Success("Added \"$name\" under $code on all devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "colleges/$code/subjects")
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to add subject."))
        }
    }

    suspend fun deleteSubject(subject: SubjectEntity): OperationResult {
        val collegeRef = db.collection("colleges").document(subject.collegeCode)
        val subjectRef = collegeRef.collection("subjects").document(subject.id)
        return try {
            requireUserId()
            val subs = collegeRef.collection("submissions")
                .whereEqualTo("subjectId", subject.id)
                .get()
                .await()
                .toObjects(SubmissionEntity::class.java)
            subs.forEach { sub ->
                val subRef = collegeRef.collection("submissions").document(sub.id)
                fileSync.deleteChunksQuietly(subRef, sub.chunkCount)
                storage.deleteSubmissionCache(sub.id)
                subRef.delete().await()
            }
            val slots = collegeRef.collection("class_slots")
                .whereEqualTo("subjectId", subject.id)
                .get()
                .await()
            slots.documents.forEach { it.reference.delete().await() }

            val pdfs = collegeRef.collection("compiled_pdfs")
                .whereEqualTo("subjectId", subject.id)
                .get()
                .await()
                .toObjects(CompiledPdfEntity::class.java)
            pdfs.forEach { pdf ->
                val pdfRef = collegeRef.collection("compiled_pdfs").document(pdf.id)
                fileSync.deleteChunksQuietly(pdfRef, pdf.chunkCount)
                storage.deleteCompiledPdfCache(pdf.id)
                pdfRef.delete().await()
            }

            subjectRef.delete().await()
            OperationResult.Success("Removed subject \"${subject.name}\" across all devices.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, subjectRef.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to remove subject."))
        }
    }

    suspend fun addAdminMember(targetUidInput: String, targetEmailInput: String): OperationResult {
        val cleanUid = targetUidInput.trim()
        val cleanEmail = targetEmailInput.trim().lowercase()
        if (cleanUid.isBlank() || !cleanUid.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
            return OperationResult.Error("Enter a valid Google Account UID.")
        }
        if (cleanEmail.length < 5 || !cleanEmail.contains("@")) {
            return OperationResult.Error("Enter a valid email address.")
        }
        val ref = db.collection("admins").document(cleanUid)
        return try {
            val adminUid = requireUserId()
            ref.set(
                mapOf(
                    "email" to cleanEmail,
                    "addedByUid" to adminUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            OperationResult.Success("Authorized $cleanEmail as cloud admin.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, ref.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to authorize admin."))
        }
    }

    suspend fun removeAdminMember(targetUid: String): OperationResult {
        val ref = db.collection("admins").document(targetUid)
        return try {
            requireUserId()
            ref.delete().await()
            OperationResult.Success("Removed admin access.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to remove admin."))
        }
    }

    suspend fun publishAppRelease(
        latestVersionCode: Int,
        latestVersionName: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean
    ): OperationResult {
        val cleanName = latestVersionName.trim()
        val cleanNotes = releaseNotes.trim()

        if (latestVersionCode !in 1..100000) {
            return OperationResult.Error("Version code must be between 1 and 100000.")
        }
        if (cleanName.isBlank() || cleanName.length > 40) {
            return OperationResult.Error("Enter a valid version name (e.g. 1.1).")
        }
        val cleanUrl = when (val validation = ApkDownloadUrlValidator.validate(downloadUrl)) {
            is ApkUrlValidationResult.Invalid -> return OperationResult.Error(validation.reason)
            is ApkUrlValidationResult.Valid -> validation.normalizedUrl
        }
        if (cleanNotes.length > 1000) {
            return OperationResult.Error("Release notes must be 1000 characters or fewer.")
        }

        val ref = db.collection("app_releases").document("current")
        return try {
            val adminUid = requireUserId()
            val existing = ref.get().await()
            if (existing.exists()) {
                ref.update(
                    mapOf(
                        "latestVersionCode" to latestVersionCode,
                        "latestVersionName" to cleanName,
                        "downloadUrl" to cleanUrl,
                        "releaseNotes" to cleanNotes,
                        "forceUpdate" to forceUpdate,
                        "updatedByUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "latestVersionCode" to latestVersionCode,
                        "latestVersionName" to cleanName,
                        "downloadUrl" to cleanUrl,
                        "releaseNotes" to cleanNotes,
                        "forceUpdate" to forceUpdate,
                        "updatedByUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            OperationResult.Success("Published ClassHub v$cleanName (Build $latestVersionCode) update notice.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, ref.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to publish app update."))
        }
    }

    suspend fun clearAppRelease(): OperationResult {
        val ref = db.collection("app_releases").document("current")
        return try {
            requireUserId()
            ref.delete().await()
            OperationResult.Success("Cleared published app update notice.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, ref.path)
            OperationResult.Error(friendlyFirestoreMessage(e, "Failed to clear app update notice."))
        }
    }

    suspend fun verifyApkDownloadReachable(rawUrl: String): Result<String> {
        val validUrl = when (val validation = ApkDownloadUrlValidator.validate(rawUrl)) {
            is ApkUrlValidationResult.Invalid -> {
                return Result.failure(IllegalArgumentException(validation.reason))
            }
            is ApkUrlValidationResult.Valid -> validation.normalizedUrl
        }

        return withContext(Dispatchers.IO) {
            try {
                var currentUrl = validUrl
                var redirects = 0
                var useRange = true

                while (redirects < 8) {
                    val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        requestMethod = "GET"
                        instanceFollowRedirects = false
                        connectTimeout = 10_000
                        readTimeout = 10_000
                        setRequestProperty("Accept", "*/*")
                        if (useRange) {
                            setRequestProperty("Range", "bytes=0-0")
                        }
                    }
                    try {
                        val code = conn.responseCode
                        when {
                            code in 300..399 -> {
                                val location = conn.getHeaderField("Location")?.trim().orEmpty()
                                val nextUrl = if (location.isBlank()) {
                                    null
                                } else {
                                    runCatching { URL(URL(currentUrl), location).toString() }.getOrNull()
                                }
                                if (nextUrl == null || !nextUrl.startsWith("https://", ignoreCase = true)) {
                                    return@withContext Result.failure(
                                        IllegalStateException("Update link redirected to an insecure or invalid address.")
                                    )
                                }
                                currentUrl = nextUrl
                                redirects++
                            }
                            useRange && (
                                code == 416 ||
                                    code == HttpURLConnection.HTTP_BAD_METHOD ||
                                    code == HttpURLConnection.HTTP_FORBIDDEN ||
                                    code == HttpURLConnection.HTTP_BAD_REQUEST
                                ) -> {
                                // Retry from the original URL without Range in case a CDN or pre-signed URL rejects Range headers
                                useRange = false
                                currentUrl = validUrl
                                redirects = 0
                            }
                            code in 200..299 -> {
                                val contentType = conn.contentType?.lowercase().orEmpty()
                                if (contentType.startsWith("text/html")) {
                                    return@withContext Result.failure(
                                        IllegalStateException(
                                            "Update link points to a web page instead of an APK file. Ask your admin for the direct .apk release asset link."
                                        )
                                    )
                                }
                                return@withContext Result.success(validUrl)
                            }
                            code == HttpURLConnection.HTTP_NOT_FOUND -> {
                                return@withContext Result.failure(
                                    IllegalStateException(
                                        "APK file not found (HTTP 404). Make sure the GitHub repository is Public, the Release is Published (not a Draft), and the exact .apk asset link was copied from Releases."
                                    )
                                )
                            }
                            code == HttpURLConnection.HTTP_UNAUTHORIZED || code == HttpURLConnection.HTTP_FORBIDDEN -> {
                                return@withContext Result.failure(
                                    IllegalStateException(
                                        "APK download link is private or blocked (HTTP $code). Make sure the GitHub Release is public."
                                    )
                                )
                            }
                            else -> {
                                return@withContext Result.failure(
                                    IllegalStateException("Update server returned HTTP $code. Unable to download the APK.")
                                )
                            }
                        }
                    } finally {
                        conn.disconnect()
                    }
                }
                Result.failure(IllegalStateException("Too many redirects while resolving the APK download link."))
            } catch (e: CancellationException) {
                throw e
            } catch (_: UnknownHostException) {
                Result.failure(
                    IllegalStateException("Unable to reach update server. Check your internet connection and try again.")
                )
            } catch (_: SocketTimeoutException) {
                Result.failure(
                    IllegalStateException("Update server timed out. Check your connection and try again.")
                )
            } catch (_: SSLException) {
                Result.failure(
                    IllegalStateException("Secure HTTPS connection to the update server failed.")
                )
            } catch (e: Exception) {
                Result.failure(
                    IllegalStateException(e.localizedMessage ?: "Unable to verify the APK download link.")
                )
            }
        }
    }

    suspend fun exportFileToUri(sourcePath: String, destinationUri: Uri): Boolean =
        storage.exportFileToUri(sourcePath, destinationUri)

    private fun logStreamError(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
