package com.example.data.repository

import java.net.URI

sealed interface ApkUrlValidationResult {
    data class Valid(val normalizedUrl: String) : ApkUrlValidationResult
    data class Invalid(val reason: String) : ApkUrlValidationResult
}

object ApkDownloadUrlValidator {

    private val GITHUB_RELEASE_ASSET_PATH_REGEX = Regex(
        pattern = "^/[^/]+/[^/]+/releases/(download/.+|latest/download)/[^/]+\\.apk$",
        options = setOf(RegexOption.IGNORE_CASE)
    )

    fun validate(rawUrl: String): ApkUrlValidationResult {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            return ApkUrlValidationResult.Invalid("Enter a direct HTTPS .apk download URL.")
        }
        if (trimmed.length > 500) {
            return ApkUrlValidationResult.Invalid("Download URL must be 500 characters or fewer.")
        }
        if (trimmed.any { it.isWhitespace() }) {
            return ApkUrlValidationResult.Invalid("Download URL cannot contain spaces.")
        }

        val parsed = runCatching { URI(trimmed) }.getOrNull()
            ?: return ApkUrlValidationResult.Invalid("Enter a valid HTTPS URL (no invalid characters).")

        val scheme = parsed.scheme.orEmpty()
        if (!scheme.equals("https", ignoreCase = true)) {
            return ApkUrlValidationResult.Invalid("Download URL must start with https://.")
        }

        val host = parsed.host?.lowercase()?.trim().orEmpty()
        if (host.isBlank() || !host.contains('.')) {
            return ApkUrlValidationResult.Invalid("Download URL must include a valid domain name.")
        }

        val path = parsed.path.orEmpty()
        if (host == "github.com" || host == "www.github.com") {
            if (!GITHUB_RELEASE_ASSET_PATH_REGEX.matches(path)) {
                return ApkUrlValidationResult.Invalid(
                    "GitHub links must point directly to a Release .apk asset (e.g., https://github.com/owner/repo/releases/download/v1.1/ClassHub.apk), not the GitHub homepage, repository page, or tag page."
                )
            }
        } else {
            val fileSegment = path.substringAfterLast('/', missingDelimiterValue = "")
            if (!fileSegment.endsWith(".apk", ignoreCase = true) || fileSegment.length <= 4) {
                return ApkUrlValidationResult.Invalid(
                    "URL must point directly to an .apk file (ending with .apk)."
                )
            }
        }

        val normalized = if (trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://" + trimmed.substringAfter("://")
        }
        return ApkUrlValidationResult.Valid(normalized)
    }

    fun isValid(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return validate(rawUrl) is ApkUrlValidationResult.Valid
    }

    fun suggestApkFileName(url: String, versionName: String): String {
        val rawSegment = runCatching { URI(url.trim()).path.orEmpty() }
            .getOrNull()
            ?.substringAfterLast('/')
            ?.trim()
            .orEmpty()
        val sanitized = rawSegment.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        return if (sanitized.endsWith(".apk", ignoreCase = true) && sanitized.length > 4) {
            sanitized
        } else {
            val safeVer = versionName.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "update" }
            "ClassHub-$safeVer.apk"
        }
    }
}
