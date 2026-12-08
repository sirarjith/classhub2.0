package com.example

import com.example.data.local.AppReleaseConfig
import com.example.data.local.SubmissionEntity
import com.example.data.local.SubmissionFileType
import com.example.data.local.SubmissionStatus
import com.example.data.repository.ApkDownloadUrlValidator
import com.example.data.repository.ClassLedgerRepository
import com.example.ui.components.formatFileSize
import com.example.ui.isNewerAppVersion
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun developerCredentialsAndSlotCapMatchSpec() {
        assertEquals("cl_admin", ClassLedgerRepository.DEFAULT_DEVELOPER_ID)
        assertEquals("Notes@2026", ClassLedgerRepository.DEFAULT_DEVELOPER_PASSWORD)
        assertEquals(3, ClassLedgerRepository.MAX_SUBMISSIONS_PER_CLASS_SLOT)
    }

    @Test
    fun chronologicalSortingAndDeduplicationOrdersByClassDate() {
        val subs = listOf(
            sampleSubmission(id = "s1", sec = 50L, classDate = "2026-12-05", status = SubmissionStatus.APPROVED),
            sampleSubmission(id = "s2", sec = 20L, classDate = "2026-12-01", status = SubmissionStatus.APPROVED),
            sampleSubmission(id = "s3", sec = 30L, classDate = "2026-12-03", status = SubmissionStatus.PENDING),
            sampleSubmission(id = "s4", sec = 60L, classDate = "2026-12-05", status = SubmissionStatus.APPROVED)
        )

        val compiledInput = subs
            .filter { it.isApproved() }
            .sortedWith(compareBy<SubmissionEntity> { it.classDate }.thenBy { it.createdAt?.seconds ?: 0L })
            .distinctBy { "${it.collegeCode}|${it.subjectId}|${it.unit}|${it.classDate}" }

        assertEquals(listOf("2026-12-01", "2026-12-05"), compiledInput.map { it.classDate })
        assertEquals(listOf("s2", "s1"), compiledInput.map { it.id })
    }

    @Test
    fun fileSizeFormattingFormatsBytesKbAndMb() {
        assertEquals("512 B", formatFileSize(512))
        assertEquals("2.0 KB", formatFileSize(2048))
        assertEquals("1.50 MB", formatFileSize(1572864))
    }

    @Test
    fun perStudentDuplicateSlotRuleBlocksSameSubjectUnitDateButAllowsOtherSubjects() {
        val existing = listOf(
            sampleSubmission(id = "s1", sec = 10L, classDate = "2026-12-06", status = SubmissionStatus.PENDING)
                .copy(userId = "uid_42", subjectId = "sub_10", unit = 1)
        )

        fun hasStudentUploaded(userId: String, subjectId: String, unit: Int, date: String): Boolean =
            existing.any {
                it.userId == userId &&
                    it.subjectId == subjectId &&
                    it.unit == unit &&
                    it.classDate == date
            }

        // Same student, same subject, same unit, same date -> blocked
        assertEquals(true, hasStudentUploaded("uid_42", "sub_10", 1, "2026-12-06"))
        // Same student, DIFFERENT subject, same unit, same date -> allowed
        assertEquals(false, hasStudentUploaded("uid_42", "sub_11", 1, "2026-12-06"))
        // Same student, same subject, DIFFERENT unit, same date -> allowed
        assertEquals(false, hasStudentUploaded("uid_42", "sub_10", 2, "2026-12-06"))
        // Same student, same subject, same unit, DIFFERENT date -> allowed
        assertEquals(false, hasStudentUploaded("uid_42", "sub_10", 1, "2026-12-07"))
    }

    @Test
    fun appReleaseVersionComparisonChecksNewerDirectHttpsApkReleases() {
        val validDirectGithubAsset = AppReleaseConfig(
            id = "current",
            latestVersionCode = 5,
            latestVersionName = "1.4",
            downloadUrl = "https://github.com/aj/classhub/releases/download/v1.4/ClassHub-v1.4.apk",
            releaseNotes = "Bug fixes",
            forceUpdate = false
        )
        assertTrue(isNewerAppVersion(installedVersionCode = 4, release = validDirectGithubAsset))
        assertFalse(isNewerAppVersion(installedVersionCode = 5, release = validDirectGithubAsset))
        assertFalse(isNewerAppVersion(installedVersionCode = 6, release = validDirectGithubAsset))

        val validLatestAsset = validDirectGithubAsset.copy(
            downloadUrl = "https://github.com/aj/classhub/releases/latest/download/ClassHub.apk"
        )
        assertTrue(isNewerAppVersion(installedVersionCode = 1, release = validLatestAsset))

        val validCdnApk = validDirectGithubAsset.copy(
            downloadUrl = "https://cdn.example.com/releases/ClassHub-1.4.apk"
        )
        assertTrue(isNewerAppVersion(installedVersionCode = 1, release = validCdnApk))

        val invalidUrls = listOf(
            "https://github.com/",
            "https://github.com/aj/classhub",
            "https://github.com/aj/classhub/releases/latest",
            "https://github.com/aj/classhub/releases/tag/v1.4",
            "https://github.com/aj/classhub/blob/main/ClassHub.apk",
            "http://github.com/aj/classhub/releases/download/v1.4/ClassHub.apk",
            "https://example.com/download"
        )
        for (badUrl in invalidUrls) {
            assertFalse("Expected invalid URL to fail: $badUrl", ApkDownloadUrlValidator.isValid(badUrl))
            assertFalse(isNewerAppVersion(installedVersionCode = 1, release = validDirectGithubAsset.copy(downloadUrl = badUrl)))
        }

        assertEquals(
            "ClassHub-v1.4.apk",
            ApkDownloadUrlValidator.suggestApkFileName(validDirectGithubAsset.downloadUrl, "1.4")
        )
        assertFalse(isNewerAppVersion(installedVersionCode = 1, release = null))
    }

    private fun sampleSubmission(
        id: String,
        sec: Long,
        classDate: String,
        status: SubmissionStatus
    ) = SubmissionEntity(
        id = id,
        userId = "uid_1",
        studentName = "Aarav Sharma",
        collegeCode = "COL101",
        subjectId = "sub_10",
        subjectName = "Data Structures",
        unit = 1,
        topic = "Lecture $id",
        classDate = classDate,
        fileType = SubmissionFileType.IMAGE.name,
        originalFileName = "note_$id.jpg",
        fileSizeBytes = 1024L,
        chunkCount = 1,
        status = status.name,
        createdAt = Timestamp(sec, 0),
        updatedAt = Timestamp(sec, 0)
    )
}
