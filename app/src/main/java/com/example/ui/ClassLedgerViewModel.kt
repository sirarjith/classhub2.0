package com.example.ui

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.local.AdminMemberEntity
import com.example.data.local.AppReleaseConfig
import com.example.data.local.CollegeEntity
import com.example.data.local.CompiledPdfEntity
import com.example.data.local.StudentEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SubmissionEntity
import com.example.data.local.SubmissionFileType
import com.example.data.local.SubmissionStatus
import com.example.data.repository.ApkDownloadUrlValidator
import com.example.data.repository.ApkUrlValidationResult
import com.example.data.repository.AuthResult
import com.example.data.repository.ClassLedgerRepository
import com.example.data.repository.DeveloperCredentials
import com.example.data.repository.OperationResult
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AuthMode {
    SIGN_IN,
    CREATE_ACCOUNT,
    DEVELOPER
}

sealed interface SessionState {
    data object LoggedOut : SessionState
    data class StudentSession(
        val student: StudentEntity,
        val college: CollegeEntity
    ) : SessionState

    data object DeveloperSession : SessionState
}

data class PendingAttachment(
    val uri: Uri?,
    val cameraFile: File?,
    val displayName: String,
    val fileType: SubmissionFileType
)

data class AuthFormState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val collegeCode: String = "",
    val devId: String = "",
    val devPassword: String = "",
    val error: String? = null,
    val isSubmitting: Boolean = false
)

data class UploadFormState(
    val selectedSubjectId: String? = null,
    val selectedUnit: Int = 1,
    val topic: String = "",
    val classDate: String = todayIsoDate(),
    val attachment: PendingAttachment? = null,
    val isSubmitting: Boolean = false,
    val error: String? = null
)

data class DeveloperFilterState(
    val collegeCode: String? = null,
    val subjectId: String? = null,
    val unit: Int? = null,
    val status: SubmissionStatus? = null
)

sealed interface PreviewModalState {
    data class SubmissionPreview(
        val submission: SubmissionEntity,
        val allowDeveloperActions: Boolean,
        val cachedFile: File? = null,
        val isDownloading: Boolean = false,
        val downloadError: String? = null
    ) : PreviewModalState

    data class CompiledPdfPreview(
        val compiledPdf: CompiledPdfEntity,
        val cachedFile: File? = null,
        val isDownloading: Boolean = false,
        val downloadError: String? = null
    ) : PreviewModalState
}

data class UpdateDownloadState(
    val isPreparing: Boolean = false,
    val error: String? = null
)

fun todayIsoDate(): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return fmt.format(Date())
}

fun isNewerAppVersion(installedVersionCode: Int, release: AppReleaseConfig?): Boolean {
    return release != null &&
        release.latestVersionCode > installedVersionCode &&
        ApkDownloadUrlValidator.isValid(release.downloadUrl)
}

@OptIn(ExperimentalCoroutinesApi::class)
class ClassLedgerViewModel(
    private val repository: ClassLedgerRepository,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentUserEmailVerified: Boolean,
    val currentDisplayName: String
) : ViewModel() {

    private companion object {
        const val TAG = "ClassLedgerVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private sealed interface StreamState<out T> {
        data class Ready<T>(val data: T) : StreamState<T>
        data class Failed(val message: String) : StreamState<Nothing>
    }

    private fun <T> Flow<T>.toSafeStateFlow(initialValue: T): StateFlow<T> =
        map<T, StreamState<T>> { StreamState.Ready(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Cloud stream error", rootError)
                emit(StreamState.Failed(rootError.localizedMessage ?: "Cloud sync interrupted."))
            }
            .map { state ->
                when (state) {
                    is StreamState.Ready -> state.data
                    is StreamState.Failed -> initialValue
                }
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = initialValue
            )

    private val _session = MutableStateFlow<SessionState>(SessionState.LoggedOut)
    val session: StateFlow<SessionState> = _session.asStateFlow()

    private val _authForm = MutableStateFlow(
        AuthFormState(
            name = currentDisplayName,
            email = currentUserEmail
        )
    )
    val authForm: StateFlow<AuthFormState> = _authForm.asStateFlow()

    private val _uploadForm = MutableStateFlow(UploadFormState())
    val uploadForm: StateFlow<UploadFormState> = _uploadForm.asStateFlow()

    private val _devFilters = MutableStateFlow(DeveloperFilterState())
    val devFilters: StateFlow<DeveloperFilterState> = _devFilters.asStateFlow()

    private val _previewModal = MutableStateFlow<PreviewModalState?>(null)
    val previewModal: StateFlow<PreviewModalState?> = _previewModal.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _updateDownloadState = MutableStateFlow(UpdateDownloadState())
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    private var lastAutoPromptedVersionCode: Int? = null

    val installedVersionCode: Int = BuildConfig.VERSION_CODE
    val installedVersionName: String = BuildConfig.VERSION_NAME

    val appReleaseConfig: StateFlow<AppReleaseConfig?> = repository
        .observeAppReleaseConfig()
        .toSafeStateFlow(null)

    val isUpdateAvailable: StateFlow<Boolean> = appReleaseConfig
        .map { cfg -> isNewerAppVersion(installedVersionCode, cfg) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val isFirestoreAdmin: StateFlow<Boolean> = repository
        .observeIsFirestoreAdmin(currentUserId, currentUserEmail, currentUserEmailVerified)
        .toSafeStateFlow(false)

    init {
        viewModelScope.launch {
            appReleaseConfig.collect { cfg ->
                if (isNewerAppVersion(installedVersionCode, cfg) &&
                    cfg != null &&
                    lastAutoPromptedVersionCode != cfg.latestVersionCode &&
                    _session.value !is SessionState.DeveloperSession
                ) {
                    lastAutoPromptedVersionCode = cfg.latestVersionCode
                    _showUpdateDialog.value = true
                }
            }
        }
    }

    private val developerCredentials: StateFlow<DeveloperCredentials> = isFirestoreAdmin
        .flatMapLatest { isAdmin ->
            if (isAdmin) repository.observeDeveloperCredentials() else flowOf(DeveloperCredentials())
        }
        .toSafeStateFlow(DeveloperCredentials())

    val currentDeveloperId: StateFlow<String> = developerCredentials
        .map { it.developerId }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ClassLedgerRepository.DEFAULT_DEVELOPER_ID)

    val adminMembers: StateFlow<List<AdminMemberEntity>> = combine(isFirestoreAdmin, _session) { isAdmin, sess ->
        isAdmin && sess is SessionState.DeveloperSession
    }.flatMapLatest { active ->
        if (active) repository.observeAdmins() else flowOf(emptyList())
    }.toSafeStateFlow(emptyList())

    val colleges: StateFlow<List<CollegeEntity>> = combine(isFirestoreAdmin, _session) { isAdmin, sess ->
        isAdmin && sess is SessionState.DeveloperSession
    }.flatMapLatest { active ->
        if (active) repository.observeColleges() else flowOf(emptyList())
    }.toSafeStateFlow(emptyList())

    val allSubjects: StateFlow<List<SubjectEntity>> = combine(isFirestoreAdmin, _session) { isAdmin, sess ->
        isAdmin && sess is SessionState.DeveloperSession
    }.flatMapLatest { active ->
        if (active) repository.observeAllSubjects() else flowOf(emptyList())
    }.toSafeStateFlow(emptyList())

    val allSubmissions: StateFlow<List<SubmissionEntity>> = combine(isFirestoreAdmin, _session) { isAdmin, sess ->
        isAdmin && sess is SessionState.DeveloperSession
    }.flatMapLatest { active ->
        if (active) repository.observeAllSubmissions() else flowOf(emptyList())
    }.toSafeStateFlow(emptyList())

    val allCompiledPdfs: StateFlow<List<CompiledPdfEntity>> = combine(isFirestoreAdmin, _session) { isAdmin, sess ->
        isAdmin && sess is SessionState.DeveloperSession
    }.flatMapLatest { active ->
        if (active) repository.observeAllCompiledPdfs() else flowOf(emptyList())
    }.toSafeStateFlow(emptyList())

    val studentCollegeLive: StateFlow<CollegeEntity?> = _session.flatMapLatest { sess ->
        if (sess is SessionState.StudentSession) {
            repository.observeCollege(sess.student.collegeCode)
        } else {
            flowOf(null)
        }
    }.toSafeStateFlow(null)

    val studentSubjects: StateFlow<List<SubjectEntity>> = _session.flatMapLatest { sess ->
        if (sess is SessionState.StudentSession) {
            repository.observeSubjectsForCollege(sess.student.collegeCode)
        } else {
            flowOf(emptyList())
        }
    }.toSafeStateFlow(emptyList())

    val studentSubmissions: StateFlow<List<SubmissionEntity>> = _session.flatMapLatest { sess ->
        if (sess is SessionState.StudentSession) {
            repository.observeStudentSubmissions(sess.student.collegeCode, currentUserId)
        } else {
            flowOf(emptyList())
        }
    }.toSafeStateFlow(emptyList())

    val studentCompiledPdfs: StateFlow<List<CompiledPdfEntity>> = _session.flatMapLatest { sess ->
        if (sess is SessionState.StudentSession) {
            repository.observeCompiledPdfsForCollege(sess.student.collegeCode)
        } else {
            flowOf(emptyList())
        }
    }.toSafeStateFlow(emptyList())

    private val slotStatus: StateFlow<Pair<Int, Boolean>> = combine(_session, _uploadForm) { sess, form ->
        Triple(sess, form.selectedSubjectId, form.selectedUnit to form.classDate)
    }.flatMapLatest { (sess, subjectId, unitAndDate) ->
        if (sess is SessionState.StudentSession && !subjectId.isNullOrBlank()) {
            repository.observeSlotStatus(
                collegeCode = sess.student.collegeCode,
                subjectId = subjectId,
                unit = unitAndDate.first,
                classDate = unitAndDate.second,
                studentUid = currentUserId
            )
        } else {
            flowOf(0 to false)
        }
    }.toSafeStateFlow(0 to false)

    val liveSlotCount: StateFlow<Int> = slotStatus
        .map { it.first }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), 0)

    val hasStudentUploadedCurrentSlot: StateFlow<Boolean> = slotStatus
        .map { it.second }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), false)

    val filteredSubmissions: StateFlow<List<SubmissionEntity>> =
        combine(allSubmissions, _devFilters) { list, filter ->
            list.filter { item ->
                (filter.collegeCode == null || item.collegeCode == filter.collegeCode) &&
                    (filter.subjectId == null || item.subjectId == filter.subjectId) &&
                    (filter.unit == null || item.unit == filter.unit) &&
                    (filter.status == null || item.resolvedStatus() == filter.status)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    // --- Auth Actions ---

    fun setAuthMode(mode: AuthMode) {
        _authForm.update { it.copy(mode = mode, error = null) }
    }

    fun updateAuthField(
        name: String? = null,
        phone: String? = null,
        email: String? = null,
        collegeCode: String? = null,
        devId: String? = null,
        devPassword: String? = null
    ) {
        _authForm.update {
            it.copy(
                name = name ?: it.name,
                phone = phone ?: it.phone,
                email = email ?: it.email,
                collegeCode = collegeCode ?: it.collegeCode,
                devId = devId ?: it.devId,
                devPassword = devPassword ?: it.devPassword,
                error = null
            )
        }
    }

    fun submitAuth() {
        val form = _authForm.value
        viewModelScope.launch {
            _authForm.update { it.copy(isSubmitting = true, error = null) }
            val result = when (form.mode) {
                AuthMode.SIGN_IN -> repository.signInStudent(form.name, form.collegeCode)
                AuthMode.CREATE_ACCOUNT -> repository.createStudentAccount(
                    name = form.name,
                    phone = form.phone,
                    email = form.email,
                    collegeCodeInput = form.collegeCode
                )
                AuthMode.DEVELOPER -> repository.signInDeveloper(
                    developerId = form.devId,
                    password = form.devPassword,
                    isFirestoreAdmin = isFirestoreAdmin.value
                )
            }
            handleAuthResult(result)
        }
    }

    private fun handleAuthResult(result: AuthResult) {
        when (result) {
            is AuthResult.StudentSuccess -> {
                _session.value = SessionState.StudentSession(result.student, result.college)
                _authForm.value = AuthFormState(name = currentDisplayName, email = currentUserEmail)
                _uploadForm.value = UploadFormState()
            }
            AuthResult.DeveloperSuccess -> {
                _session.value = SessionState.DeveloperSession
                _authForm.value = AuthFormState(name = currentDisplayName, email = currentUserEmail)
            }
            is AuthResult.Error -> {
                _authForm.update { it.copy(error = result.message, isSubmitting = false) }
            }
        }
    }

    fun signOutRole() {
        _previewModal.value = null
        _session.value = SessionState.LoggedOut
        _authForm.value = AuthFormState(name = currentDisplayName, email = currentUserEmail)
        _uploadForm.value = UploadFormState()
    }

    // --- Student Upload Actions ---

    fun selectUploadSubject(subjectId: String) {
        _uploadForm.update { it.copy(selectedSubjectId = subjectId, error = null) }
    }

    fun selectUploadUnit(unit: Int) {
        _uploadForm.update { it.copy(selectedUnit = unit, error = null) }
    }

    fun updateUploadTopic(topic: String) {
        _uploadForm.update { it.copy(topic = topic, error = null) }
    }

    fun updateUploadDate(isoDate: String) {
        _uploadForm.update { it.copy(classDate = isoDate, error = null) }
    }

    fun setUploadAttachment(attachment: PendingAttachment?) {
        _uploadForm.update { it.copy(attachment = attachment, error = null) }
    }

    fun createCameraCaptureUri(): Pair<File, Uri> = repository.createCameraCaptureUri()

    fun submitStudentNote() {
        val sess = _session.value as? SessionState.StudentSession ?: return
        val form = _uploadForm.value
        val subject = studentSubjects.value.firstOrNull { it.id == form.selectedSubjectId }
            ?: studentSubjects.value.firstOrNull()

        if (subject == null) {
            _uploadForm.update { it.copy(error = "No developer-created subjects available for your college.") }
            return
        }
        val attachment = form.attachment
        if (attachment == null) {
            _uploadForm.update { it.copy(error = "Please attach a photo (JPG/PNG) or PDF file.") }
            return
        }

        viewModelScope.launch {
            _uploadForm.update { it.copy(isSubmitting = true, error = null) }
            when (
                val res = repository.submitNote(
                    student = sess.student,
                    subject = subject,
                    unit = form.selectedUnit,
                    topic = form.topic,
                    classDate = form.classDate,
                    sourceUri = attachment.uri,
                    capturedCameraFile = attachment.cameraFile,
                    forcedType = attachment.fileType
                )
            ) {
                is OperationResult.Success -> {
                    _uploadForm.update {
                        it.copy(
                            topic = "",
                            attachment = null,
                            isSubmitting = false,
                            error = null
                        )
                    }
                    _snackbarMessage.value = res.message
                }
                is OperationResult.Error -> {
                    _uploadForm.update { it.copy(isSubmitting = false, error = res.message) }
                }
            }
        }
    }

    fun deleteStudentSubmission(submission: SubmissionEntity) {
        viewModelScope.launch {
            when (val res = repository.deleteStudentSubmission(submission)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    val openModal = _previewModal.value
                    if (openModal is PreviewModalState.SubmissionPreview && openModal.submission.id == submission.id) {
                        _previewModal.value = null
                    }
                }
                is OperationResult.Error -> _snackbarMessage.value = res.message
            }
        }
    }

    // --- Developer Actions ---

    fun updateFilters(
        collegeCode: String? = _devFilters.value.collegeCode,
        subjectId: String? = _devFilters.value.subjectId,
        unit: Int? = _devFilters.value.unit,
        status: SubmissionStatus? = _devFilters.value.status
    ) {
        _devFilters.value = DeveloperFilterState(
            collegeCode = collegeCode,
            subjectId = subjectId,
            unit = unit,
            status = status
        )
    }

    fun clearFilters() {
        _devFilters.value = DeveloperFilterState()
    }

    fun approveSubmission(submission: SubmissionEntity) {
        viewModelScope.launch {
            _snackbarMessage.value = "Approving & compiling Unit PDF to cloud..."
            when (val res = repository.approveSubmission(submission)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    if (_previewModal.value is PreviewModalState.SubmissionPreview) {
                        _previewModal.value = null
                    }
                }
                is OperationResult.Error -> _snackbarMessage.value = res.message
            }
        }
    }

    fun rejectSubmission(submission: SubmissionEntity) {
        viewModelScope.launch {
            when (val res = repository.rejectSubmission(submission)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    if (_previewModal.value is PreviewModalState.SubmissionPreview) {
                        _previewModal.value = null
                    }
                }
                is OperationResult.Error -> _snackbarMessage.value = res.message
            }
        }
    }

    fun addCollege(code: String, name: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.addCollege(code, name)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    onResult(true)
                }
                is OperationResult.Error -> {
                    _snackbarMessage.value = res.message
                    onResult(false)
                }
            }
        }
    }

    fun updateCollegeName(code: String, newName: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.updateCollegeName(code, newName)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    onResult(true)
                }
                is OperationResult.Error -> {
                    _snackbarMessage.value = res.message
                    onResult(false)
                }
            }
        }
    }

    fun updateDeveloperCredentials(
        currentPassword: String,
        newDeveloperId: String,
        newPassword: String,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            when (val res = repository.updateDeveloperCredentials(currentPassword, newDeveloperId, newPassword)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    onResult(true)
                }
                is OperationResult.Error -> {
                    _snackbarMessage.value = res.message
                    onResult(false)
                }
            }
        }
    }

    fun deleteCollege(code: String) {
        viewModelScope.launch {
            when (val res = repository.deleteCollege(code)) {
                is OperationResult.Success -> _snackbarMessage.value = res.message
                is OperationResult.Error -> _snackbarMessage.value = res.message
            }
        }
    }

    fun addSubject(collegeCode: String, name: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.addSubject(collegeCode, name)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    onResult(true)
                }
                is OperationResult.Error -> {
                    _snackbarMessage.value = res.message
                    onResult(false)
                }
            }
        }
    }

    fun deleteSubject(subject: SubjectEntity) {
        viewModelScope.launch {
            when (val res = repository.deleteSubject(subject)) {
                is OperationResult.Success -> _snackbarMessage.value = res.message
                is OperationResult.Error -> _snackbarMessage.value = res.message
            }
        }
    }

    fun addAdminMember(targetUid: String, targetEmail: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            when (val res = repository.addAdminMember(targetUid, targetEmail)) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    onResult(true)
                }
                is OperationResult.Error -> {
                    _snackbarMessage.value = res.message
                    onResult(false)
                }
            }
        }
    }

    fun removeAdminMember(targetUid: String) {
        viewModelScope.launch {
            when (val res = repository.removeAdminMember(targetUid)) {
                is OperationResult.Success -> _snackbarMessage.value = res.message
                is OperationResult.Error -> _snackbarMessage.value = res.message
            }
        }
    }

    // --- App Updates ---

    fun openUpdateDialog() {
        _updateDownloadState.value = UpdateDownloadState()
        _showUpdateDialog.value = true
    }

    fun dismissUpdateDialog() {
        _updateDownloadState.value = UpdateDownloadState()
        _showUpdateDialog.value = false
    }

    fun startAppUpdateDownload(
        rawUrl: String,
        versionName: String,
        onVerified: (verifiedUrl: String, suggestedFileName: String) -> Unit
    ) {
        if (_updateDownloadState.value.isPreparing) return
        val validation = ApkDownloadUrlValidator.validate(rawUrl)
        if (validation is ApkUrlValidationResult.Invalid) {
            _updateDownloadState.value = UpdateDownloadState(isPreparing = false, error = validation.reason)
            return
        }

        _updateDownloadState.value = UpdateDownloadState(isPreparing = true, error = null)
        viewModelScope.launch {
            val result = repository.verifyApkDownloadReachable(rawUrl)
            result.fold(
                onSuccess = { verifiedUrl ->
                    _updateDownloadState.value = UpdateDownloadState(isPreparing = false, error = null)
                    val fileName = ApkDownloadUrlValidator.suggestApkFileName(verifiedUrl, versionName)
                    onVerified(verifiedUrl, fileName)
                },
                onFailure = { err ->
                    _updateDownloadState.value = UpdateDownloadState(
                        isPreparing = false,
                        error = err.localizedMessage ?: "Unable to verify or download the APK."
                    )
                }
            )
        }
    }

    fun setAppUpdateDownloadError(message: String) {
        _updateDownloadState.value = UpdateDownloadState(isPreparing = false, error = message)
    }

    fun testApkDownloadUrl(
        rawUrl: String,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repository.verifyApkDownloadReachable(rawUrl))
        }
    }

    fun publishAppRelease(
        latestVersionCode: Int,
        latestVersionName: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            when (
                val res = repository.publishAppRelease(
                    latestVersionCode = latestVersionCode,
                    latestVersionName = latestVersionName,
                    downloadUrl = downloadUrl,
                    releaseNotes = releaseNotes,
                    forceUpdate = forceUpdate
                )
            ) {
                is OperationResult.Success -> {
                    _snackbarMessage.value = res.message
                    onResult(true)
                }
                is OperationResult.Error -> {
                    _snackbarMessage.value = res.message
                    onResult(false)
                }
            }
        }
    }

    fun clearAppRelease() {
        viewModelScope.launch {
            when (val res = repository.clearAppRelease()) {
                is OperationResult.Success -> _snackbarMessage.value = res.message
                is OperationResult.Error -> _snackbarMessage.value = res.message
            }
        }
    }

    // --- Preview, Download & Export ---

    fun openSubmissionPreview(submission: SubmissionEntity, allowDeveloperActions: Boolean) {
        _previewModal.value = PreviewModalState.SubmissionPreview(
            submission = submission,
            allowDeveloperActions = allowDeveloperActions,
            isDownloading = true
        )
        viewModelScope.launch {
            val result = repository.ensureSubmissionFileCached(submission)
            val current = _previewModal.value
            if (current is PreviewModalState.SubmissionPreview && current.submission.id == submission.id) {
                _previewModal.value = result.fold(
                    onSuccess = { file -> current.copy(cachedFile = file, isDownloading = false) },
                    onFailure = { err ->
                        current.copy(
                            isDownloading = false,
                            downloadError = err.localizedMessage ?: "Failed to load note from cloud."
                        )
                    }
                )
            }
        }
    }

    fun openCompiledPdfPreview(compiledPdf: CompiledPdfEntity) {
        _previewModal.value = PreviewModalState.CompiledPdfPreview(
            compiledPdf = compiledPdf,
            isDownloading = true
        )
        viewModelScope.launch {
            val result = repository.ensureCompiledPdfCached(compiledPdf)
            val current = _previewModal.value
            if (current is PreviewModalState.CompiledPdfPreview && current.compiledPdf.id == compiledPdf.id) {
                _previewModal.value = result.fold(
                    onSuccess = { file -> current.copy(cachedFile = file, isDownloading = false) },
                    onFailure = { err ->
                        current.copy(
                            isDownloading = false,
                            downloadError = err.localizedMessage ?: "Failed to download compiled PDF."
                        )
                    }
                )
            }
        }
    }

    fun closePreview() {
        _previewModal.value = null
    }

    fun prepareCompiledPdfForFileAction(
        pdf: CompiledPdfEntity,
        onReady: (File) -> Unit
    ) {
        viewModelScope.launch {
            _snackbarMessage.value = "Preparing ${pdf.fileName}..."
            repository.ensureCompiledPdfCached(pdf).fold(
                onSuccess = { file -> onReady(file) },
                onFailure = { err ->
                    _snackbarMessage.value = err.localizedMessage ?: "Unable to fetch ${pdf.fileName}."
                }
            )
        }
    }

    fun exportPdfToUri(sourcePath: String, destinationUri: Uri, fileName: String) {
        viewModelScope.launch {
            val ok = repository.exportFileToUri(sourcePath, destinationUri)
            _snackbarMessage.value = if (ok) {
                "Exported $fileName successfully."
            } else {
                "Unable to export $fileName."
            }
        }
    }

    fun getShareUri(filePath: String): Uri? = repository.getShareUri(filePath)
}
