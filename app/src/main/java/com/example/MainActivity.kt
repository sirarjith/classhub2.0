package com.example

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOutGoogle
import com.example.data.repository.ApkDownloadUrlValidator
import com.example.data.repository.ApkUrlValidationResult
import com.example.data.repository.ClassLedgerRepository
import com.example.ui.AuthMode
import com.example.ui.ClassLedgerViewModel
import com.example.ui.SessionState
import com.example.ui.components.AboutClassHubModal
import com.example.ui.components.AppUpdateModal
import com.example.ui.components.FilePreviewModal
import com.example.ui.components.HelpGuideModal
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DeveloperDashboardScreen
import com.example.ui.screens.GoogleSignInScreen
import com.example.ui.screens.StudentDashboardScreen
import com.example.ui.theme.ClassLedgerTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ClassLedgerTheme {
                AppContent(
                    onSharePdfUri = { uri, fileName ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(Intent.EXTRA_SUBJECT, fileName)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(intent, "Share $fileName"))
                    }
                )
            }
        }
    }
}

@Composable
fun AppContent(
    onSharePdfUri: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val scope = rememberCoroutineScope()
    var didAttemptAutoSignIn by remember { mutableStateOf(false) }
    var showAboutModal by remember { mutableStateOf(false) }
    var showHelpModal by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!didAttemptAutoSignIn && currentUser == null) {
            didAttemptAutoSignIn = true
            withFrameNanos { }
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        GoogleSignInScreen(
            onAuthSuccess = { },
            onOpenHelp = { showHelpModal = true },
            onOpenAbout = { showAboutModal = true },
            authScope = scope
        )
        if (showAboutModal) {
            AboutClassHubModal(
                installedVersionName = BuildConfig.VERSION_NAME,
                installedVersionCode = BuildConfig.VERSION_CODE,
                onDismiss = { showAboutModal = false }
            )
        }
    } else {
        key(user.uid) {
            ClassHubAuthenticatedContent(
                user = user,
                credentialManager = credentialManager,
                onSharePdfUri = onSharePdfUri,
                onOpenHelp = { showHelpModal = true }
            )
        }
    }

    if (showHelpModal) {
        HelpGuideModal(onDismiss = { showHelpModal = false })
    }
}

@Composable
private fun ClassHubAuthenticatedContent(
    user: FirebaseUser,
    credentialManager: CredentialManager,
    onSharePdfUri: (Uri, String) -> Unit,
    onOpenHelp: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showAboutModal by remember { mutableStateOf(false) }

    val viewModel: ClassLedgerViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                ClassLedgerViewModel(
                    repository = ClassLedgerRepository(context.applicationContext),
                    currentUserId = user.uid,
                    currentUserEmail = user.email.orEmpty(),
                    currentUserEmailVerified = user.isEmailVerified,
                    currentDisplayName = user.displayName.orEmpty()
                )
            }
        }
    )

    val session by viewModel.session.collectAsStateWithLifecycle()
    val currentDeveloperId by viewModel.currentDeveloperId.collectAsStateWithLifecycle()
    val isFirestoreAdmin by viewModel.isFirestoreAdmin.collectAsStateWithLifecycle()
    val adminMembers by viewModel.adminMembers.collectAsStateWithLifecycle()
    val authForm by viewModel.authForm.collectAsStateWithLifecycle()

    val colleges by viewModel.colleges.collectAsStateWithLifecycle()
    val allSubjects by viewModel.allSubjects.collectAsStateWithLifecycle()
    val allSubmissions by viewModel.allSubmissions.collectAsStateWithLifecycle()
    val filteredSubmissions by viewModel.filteredSubmissions.collectAsStateWithLifecycle()
    val allCompiledPdfs by viewModel.allCompiledPdfs.collectAsStateWithLifecycle()
    val devFilters by viewModel.devFilters.collectAsStateWithLifecycle()

    val studentCollegeLive by viewModel.studentCollegeLive.collectAsStateWithLifecycle()
    val studentSubjects by viewModel.studentSubjects.collectAsStateWithLifecycle()
    val uploadForm by viewModel.uploadForm.collectAsStateWithLifecycle()
    val liveSlotCount by viewModel.liveSlotCount.collectAsStateWithLifecycle()
    val hasStudentUploadedCurrentSlot by viewModel.hasStudentUploadedCurrentSlot.collectAsStateWithLifecycle()
    val studentSubmissions by viewModel.studentSubmissions.collectAsStateWithLifecycle()
    val studentCompiledPdfs by viewModel.studentCompiledPdfs.collectAsStateWithLifecycle()

    val previewModal by viewModel.previewModal.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val appReleaseConfig by viewModel.appReleaseConfig.collectAsStateWithLifecycle()
    val isUpdateAvailable by viewModel.isUpdateAvailable.collectAsStateWithLifecycle()
    val showUpdateDialog by viewModel.showUpdateDialog.collectAsStateWithLifecycle()
    val updateDownloadState by viewModel.updateDownloadState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // SAF CreateDocument launcher for exporting compiled PDFs
    var pendingExport by remember { mutableStateOf<Pair<String, String>?>(null) }
    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val exportInfo = pendingExport
        pendingExport = null
        if (destUri != null && exportInfo != null) {
            viewModel.exportPdfToUri(
                sourcePath = exportInfo.first,
                destinationUri = destUri,
                fileName = exportInfo.second
            )
        }
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Crossfade(targetState = session, label = "session_transition") { activeSession ->
        when (activeSession) {
            SessionState.LoggedOut -> {
                AuthScreen(
                    googleEmail = viewModel.currentUserEmail,
                    googleUid = viewModel.currentUserId,
                    isFirestoreAdmin = isFirestoreAdmin,
                    formState = authForm,
                    onSelectMode = viewModel::setAuthMode,
                    onUpdateField = viewModel::updateAuthField,
                    onSubmit = viewModel::submitAuth,
                    onSwitchGoogleAccount = {
                        viewModel.signOutRole()
                        signOutGoogle(
                            credentialManager = credentialManager,
                            scope = coroutineScope
                        )
                    },
                    onOpenHelp = onOpenHelp,
                    onOpenAbout = { showAboutModal = true },
                    isUpdateAvailable = isUpdateAvailable,
                    onCheckForUpdates = viewModel::openUpdateDialog
                )
            }

            is SessionState.StudentSession -> {
                StudentDashboardScreen(
                    student = activeSession.student,
                    college = studentCollegeLive ?: activeSession.college,
                    subjects = studentSubjects,
                    uploadForm = uploadForm,
                    liveSlotCount = liveSlotCount,
                    hasStudentUploadedCurrentSlot = hasStudentUploadedCurrentSlot,
                    mySubmissions = studentSubmissions,
                    compiledPdfs = studentCompiledPdfs,
                    snackbarHostState = snackbarHostState,
                    isUpdateAvailable = isUpdateAvailable,
                    onCheckForUpdates = viewModel::openUpdateDialog,
                    onSelectSubject = viewModel::selectUploadSubject,
                    onSelectUnit = viewModel::selectUploadUnit,
                    onUpdateTopic = viewModel::updateUploadTopic,
                    onUpdateDate = viewModel::updateUploadDate,
                    onSetAttachment = viewModel::setUploadAttachment,
                    onCreateCameraCaptureUri = viewModel::createCameraCaptureUri,
                    onSubmitNote = viewModel::submitStudentNote,
                    onPreviewSubmission = { sub ->
                        viewModel.openSubmissionPreview(sub, allowDeveloperActions = false)
                    },
                    onDeleteSubmission = viewModel::deleteStudentSubmission,
                    onPreviewCompiledPdf = { pdf ->
                        viewModel.openCompiledPdfPreview(pdf)
                    },
                    onExportCompiledPdf = { pdf ->
                        viewModel.prepareCompiledPdfForFileAction(pdf) { cachedFile ->
                            pendingExport = cachedFile.absolutePath to pdf.fileName
                            exportPdfLauncher.launch(pdf.fileName)
                        }
                    },
                    onShareCompiledPdf = { pdf ->
                        viewModel.prepareCompiledPdfForFileAction(pdf) { cachedFile ->
                            val uri = viewModel.getShareUri(cachedFile.absolutePath)
                            if (uri != null) {
                                onSharePdfUri(uri, pdf.fileName)
                            } else {
                                viewModel.showMessage("Compiled PDF file is not available.")
                            }
                        }
                    },
                    onOpenHelp = onOpenHelp,
                    onOpenAbout = { showAboutModal = true },
                    onSignOut = viewModel::signOutRole
                )
            }

            SessionState.DeveloperSession -> {
                DeveloperDashboardScreen(
                    currentDeveloperId = currentDeveloperId,
                    currentUserUid = viewModel.currentUserId,
                    adminMembers = adminMembers,
                    colleges = colleges,
                    subjects = allSubjects,
                    allSubmissions = allSubmissions,
                    filteredSubmissions = filteredSubmissions,
                    compiledPdfs = allCompiledPdfs,
                    filters = devFilters,
                    snackbarHostState = snackbarHostState,
                    onUpdateFilters = viewModel::updateFilters,
                    onClearFilters = viewModel::clearFilters,
                    onPreviewSubmission = { sub ->
                        viewModel.openSubmissionPreview(sub, allowDeveloperActions = true)
                    },
                    onApproveSubmission = viewModel::approveSubmission,
                    onRejectSubmission = viewModel::rejectSubmission,
                    onPreviewCompiledPdf = { pdf ->
                        viewModel.openCompiledPdfPreview(pdf)
                    },
                    onAddCollege = viewModel::addCollege,
                    onUpdateCollegeName = viewModel::updateCollegeName,
                    onDeleteCollege = viewModel::deleteCollege,
                    onAddSubject = viewModel::addSubject,
                    onDeleteSubject = viewModel::deleteSubject,
                    onUpdateDeveloperCredentials = viewModel::updateDeveloperCredentials,
                    onAddAdmin = viewModel::addAdminMember,
                    onRemoveAdmin = viewModel::removeAdminMember,
                    installedVersionCode = viewModel.installedVersionCode,
                    installedVersionName = viewModel.installedVersionName,
                    appReleaseConfig = appReleaseConfig,
                    onPublishAppRelease = viewModel::publishAppRelease,
                    onClearAppRelease = viewModel::clearAppRelease,
                    onTestAppReleaseUrl = viewModel::testApkDownloadUrl,
                    onOpenHelp = onOpenHelp,
                    onOpenAbout = { showAboutModal = true },
                    onSignOut = viewModel::signOutRole
                )
            }
        }
    }

    if (showAboutModal) {
        AboutClassHubModal(
            installedVersionName = viewModel.installedVersionName,
            installedVersionCode = viewModel.installedVersionCode,
            isUpdateAvailable = isUpdateAvailable,
            onCheckForUpdates = {
                showAboutModal = false
                viewModel.openUpdateDialog()
            },
            onDismiss = { showAboutModal = false }
        )
    }

    if (showUpdateDialog) {
        AppUpdateModal(
            installedVersionCode = viewModel.installedVersionCode,
            installedVersionName = viewModel.installedVersionName,
            releaseConfig = appReleaseConfig,
            allowDismiss = isFirestoreAdmin ||
                session is SessionState.DeveloperSession ||
                updateDownloadState.error != null,
            isPreparingDownload = updateDownloadState.isPreparing,
            downloadError = updateDownloadState.error,
            onAdminBypass = if (isFirestoreAdmin && session !is SessionState.DeveloperSession) {
                {
                    viewModel.dismissUpdateDialog()
                    if (session is SessionState.StudentSession) {
                        viewModel.signOutRole()
                    }
                    viewModel.setAuthMode(AuthMode.DEVELOPER)
                }
            } else null,
            onOpenInBrowser = { rawUrl ->
                openApkUrlInBrowser(
                    context = context,
                    apkUrl = rawUrl,
                    onOpened = { msg -> viewModel.showMessage(msg) },
                    onError = { errMsg -> viewModel.setAppUpdateDownloadError(errMsg) }
                )
            },
            onDownloadUpdate = { url, versionName ->
                viewModel.startAppUpdateDownload(url, versionName) { verifiedUrl, fileName ->
                    startDirectApkDownload(
                        context = context,
                        apkUrl = verifiedUrl,
                        fileName = fileName,
                        onStartedMessage = { msg ->
                            viewModel.showMessage(msg)
                            if (appReleaseConfig?.forceUpdate != true || session is SessionState.DeveloperSession) {
                                viewModel.dismissUpdateDialog()
                            }
                        },
                        onError = { errMsg ->
                            viewModel.setAppUpdateDownloadError(errMsg)
                        }
                    )
                }
            },
            onDismiss = viewModel::dismissUpdateDialog
        )
    }

    previewModal?.let { modalState ->
        FilePreviewModal(
            state = modalState,
            onDismiss = viewModel::closePreview,
            onApprove = viewModel::approveSubmission,
            onReject = viewModel::rejectSubmission,
            onExportPdf = { path, name ->
                pendingExport = path to name
                exportPdfLauncher.launch(name)
            },
            onSharePdf = { path, name ->
                val uri = viewModel.getShareUri(path)
                if (uri != null) {
                    onSharePdfUri(uri, name)
                } else {
                    viewModel.showMessage("PDF file is not available.")
                }
            }
        )
    }
}

private fun startDirectApkDownload(
    context: Context,
    apkUrl: String,
    fileName: String,
    onStartedMessage: (String) -> Unit,
    onError: (String) -> Unit
) {
    val validUrl = when (val validation = ApkDownloadUrlValidator.validate(apkUrl)) {
        is ApkUrlValidationResult.Invalid -> {
            onError(validation.reason)
            return
        }
        is ApkUrlValidationResult.Valid -> validation.normalizedUrl
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val dmResult = runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                ?: error("DownloadManager unavailable")
            val request = DownloadManager.Request(Uri.parse(validUrl))
                .setTitle("ClassHub Update")
                .setDescription("Downloading $fileName")
                .setMimeType("application/vnd.android.package-archive")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(true)
            dm.enqueue(request)
        }
        if (dmResult.isSuccess) {
            onStartedMessage("Downloading $fileName — tap the download notification when finished to install.")
            return
        }
    }

    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        context.startActivity(intent)
        onStartedMessage("Starting APK download in your browser...")
    }.onFailure {
        onError("Unable to start the APK download or open a browser on this device.")
    }
}

private fun openApkUrlInBrowser(
    context: Context,
    apkUrl: String,
    onOpened: (String) -> Unit,
    onError: (String) -> Unit
) {
    val validUrl = when (val validation = ApkDownloadUrlValidator.validate(apkUrl)) {
        is ApkUrlValidationResult.Invalid -> {
            onError(validation.reason)
            return
        }
        is ApkUrlValidationResult.Valid -> validation.normalizedUrl
    }

    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(validUrl)).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        context.startActivity(intent)
        onOpened("Opening direct APK link in your browser...")
    }.onFailure {
        onError("Unable to open a browser for this APK link on this device.")
    }
}
