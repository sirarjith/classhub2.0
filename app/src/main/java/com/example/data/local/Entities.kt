package com.example.data.local

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SubmissionStatus {
    PENDING,
    APPROVED
}

enum class SubmissionFileType {
    IMAGE,
    PDF
}

fun parseSubmissionStatus(raw: String): SubmissionStatus =
    enumValues<SubmissionStatus>().firstOrNull { it.name == raw } ?: SubmissionStatus.PENDING

fun parseSubmissionFileType(raw: String): SubmissionFileType =
    enumValues<SubmissionFileType>().firstOrNull { it.name == raw } ?: SubmissionFileType.IMAGE

@Keep
@IgnoreExtraProperties
data class AdminMemberEntity(
    @DocumentId val id: String = "",
    val email: String = "",
    val addedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CollegeEntity(
    @DocumentId val id: String = "",
    val code: String = "",
    val name: String = "",
    val active: Boolean = true,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubjectEntity(
    @DocumentId val id: String = "",
    val collegeCode: String = "",
    val name: String = "",
    val normalizedName: String = "",
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudentEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val normalizedName: String = "",
    val phone: String = "",
    val email: String = "",
    val collegeCode: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClassSlotEntity(
    @DocumentId val id: String = "",
    val collegeCode: String = "",
    val subjectId: String = "",
    val unit: Int = 1,
    val classDate: String = "",
    val submissionCount: Int = 0,
    val submitterUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubmissionEntity(
    @DocumentId val id: String = "",
    val userId: String = "",
    val studentName: String = "",
    val collegeCode: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val unit: Int = 1,
    val topic: String = "",
    val classDate: String = "",
    val fileType: String = SubmissionFileType.IMAGE.name,
    val originalFileName: String = "",
    val fileSizeBytes: Long = 0L,
    val chunkCount: Int = 1,
    val status: String = SubmissionStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    val reviewedAt: Timestamp? = null
) {
    fun resolvedFileType(): SubmissionFileType = parseSubmissionFileType(fileType)
    fun resolvedStatus(): SubmissionStatus = parseSubmissionStatus(status)
    fun isApproved(): Boolean = resolvedStatus() == SubmissionStatus.APPROVED
}

@Keep
@IgnoreExtraProperties
data class CompiledPdfEntity(
    @DocumentId val id: String = "",
    val collegeCode: String = "",
    val subjectId: String = "",
    val subjectName: String = "",
    val unit: Int = 1,
    val fileName: String = "",
    val pageCount: Int = 0,
    val approvedClassCount: Int = 0,
    val fileSizeBytes: Long = 0L,
    val chunkCount: Int = 1,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppReleaseConfig(
    @DocumentId val id: String = "",
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.0",
    val downloadUrl: String = "",
    val releaseNotes: String = "",
    val forceUpdate: Boolean = false,
    val updatedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

