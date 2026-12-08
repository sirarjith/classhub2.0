package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LibraryBooks
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.CollegeEntity
import com.example.data.local.CompiledPdfEntity
import com.example.data.local.StudentEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SubmissionEntity
import com.example.data.local.SubmissionFileType
import com.example.data.repository.ClassLedgerRepository
import com.example.ui.PendingAttachment
import com.example.ui.UploadFormState
import com.example.ui.components.FileTypeBadge
import com.example.ui.components.MonospaceCodeTag
import com.example.ui.components.SlotCounterCard
import com.example.ui.components.StatusPill
import com.example.ui.components.UnitSelectorRow
import com.example.ui.components.formatFileSize
import com.example.ui.theme.MonoFontFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudentDashboardScreen(
    student: StudentEntity,
    college: CollegeEntity,
    subjects: List<SubjectEntity>,
    uploadForm: UploadFormState,
    liveSlotCount: Int,
    hasStudentUploadedCurrentSlot: Boolean,
    mySubmissions: List<SubmissionEntity>,
    compiledPdfs: List<CompiledPdfEntity>,
    snackbarHostState: SnackbarHostState,
    isUpdateAvailable: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onSelectSubject: (String) -> Unit,
    onSelectUnit: (Int) -> Unit,
    onUpdateTopic: (String) -> Unit,
    onUpdateDate: (String) -> Unit,
    onSetAttachment: (PendingAttachment?) -> Unit,
    onCreateCameraCaptureUri: () -> Pair<File, Uri>,
    onSubmitNote: () -> Unit,
    onPreviewSubmission: (SubmissionEntity) -> Unit,
    onDeleteSubmission: (SubmissionEntity) -> Unit,
    onPreviewCompiledPdf: (CompiledPdfEntity) -> Unit,
    onExportCompiledPdf: (CompiledPdfEntity) -> Unit,
    onShareCompiledPdf: (CompiledPdfEntity) -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignOut: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var compiledSubjectId by rememberSaveable { mutableStateOf<String?>(null) }

    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    LaunchedEffect(subjects) {
        if (subjects.isNotEmpty()) {
            if (uploadForm.selectedSubjectId == null || subjects.none { it.id == uploadForm.selectedSubjectId }) {
                onSelectSubject(subjects.first().id)
            }
            if (compiledSubjectId == null || subjects.none { it.id == compiledSubjectId }) {
                compiledSubjectId = subjects.first().id
            }
        }
    }

    // Launchers for Camera, Photo Picker (JPG/PNG), and PDF Document Picker
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            onSetAttachment(
                PendingAttachment(
                    uri = Uri.fromFile(file),
                    cameraFile = file,
                    displayName = file.name,
                    fileType = SubmissionFileType.IMAGE
                )
            )
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onSetAttachment(
                PendingAttachment(
                    uri = uri,
                    cameraFile = null,
                    displayName = "Selected Image",
                    fileType = SubmissionFileType.IMAGE
                )
            )
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onSetAttachment(
                PendingAttachment(
                    uri = uri,
                    cameraFile = null,
                    displayName = "Selected PDF Document",
                    fileType = SubmissionFileType.PDF
                )
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = student.name.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = student.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MonospaceCodeTag(code = college.code)
                                    Text(
                                        text = college.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onCheckForUpdates,
                            modifier = Modifier.testTag("student_update_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (isUpdateAvailable) {
                                        Badge(containerColor = MaterialTheme.colorScheme.error)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.SystemUpdate,
                                    contentDescription = if (isUpdateAvailable) {
                                        "App update available"
                                    } else {
                                        "Check for app updates"
                                    },
                                    tint = if (isUpdateAvailable) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenHelp,
                            modifier = Modifier.testTag("student_help_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Help guide"
                            )
                        }
                        IconButton(
                            onClick = onOpenAbout,
                            modifier = Modifier.testTag("student_about_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = "About ClassHub"
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("student_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign Out"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            bottomBar = {
                if (!isWide) {
                    NavigationBar(windowInsets = WindowInsets.navigationBars) {
                        NavigationBarItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = {
                                Icon(
                                    if (selectedTab == 0) Icons.Filled.CloudUpload else Icons.Outlined.CloudUpload,
                                    contentDescription = "Upload Notes"
                                )
                            },
                            label = { Text("Upload Notes") },
                            modifier = Modifier.testTag("student_nav_upload")
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = {
                                Icon(
                                    if (selectedTab == 1) Icons.Filled.LibraryBooks else Icons.Outlined.LibraryBooks,
                                    contentDescription = "Compiled PDFs"
                                )
                            },
                            label = { Text("Compiled PDFs") },
                            modifier = Modifier.testTag("student_nav_compiled")
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isWide) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(Modifier.height(12.dp))
                        NavigationRailItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = {
                                Icon(
                                    if (selectedTab == 0) Icons.Filled.CloudUpload else Icons.Outlined.CloudUpload,
                                    contentDescription = "Upload Notes"
                                )
                            },
                            label = { Text("Upload") },
                            modifier = Modifier.testTag("student_rail_upload")
                        )
                        NavigationRailItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = {
                                Icon(
                                    if (selectedTab == 1) Icons.Filled.LibraryBooks else Icons.Outlined.LibraryBooks,
                                    contentDescription = "Compiled PDFs"
                                )
                            },
                            label = { Text("PDFs") },
                            modifier = Modifier.testTag("student_rail_compiled")
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.TopCenter
                ) {
                    when (selectedTab) {
                        0 -> StudentUploadTab(
                            subjects = subjects,
                            uploadForm = uploadForm,
                            liveSlotCount = liveSlotCount,
                            hasStudentUploadedCurrentSlot = hasStudentUploadedCurrentSlot,
                            mySubmissions = mySubmissions,
                            onSelectSubject = onSelectSubject,
                            onSelectUnit = onSelectUnit,
                            onUpdateTopic = onUpdateTopic,
                            onUpdateDate = onUpdateDate,
                            onLaunchCamera = {
                                val (file, uri) = onCreateCameraCaptureUri()
                                pendingCameraFile = file
                                cameraLauncher.launch(uri)
                            },
                            onLaunchPhotoPicker = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onLaunchPdfPicker = {
                                pdfPickerLauncher.launch(arrayOf("application/pdf"))
                            },
                            onClearAttachment = { onSetAttachment(null) },
                            onSubmitNote = onSubmitNote,
                            onPreviewSubmission = onPreviewSubmission,
                            onDeleteSubmission = onDeleteSubmission
                        )

                        1 -> StudentCompiledNotesTab(
                            college = college,
                            subjects = subjects,
                            selectedSubjectId = compiledSubjectId,
                            onSelectSubject = { compiledSubjectId = it },
                            compiledPdfs = compiledPdfs,
                            onPreviewPdf = onPreviewCompiledPdf,
                            onExportPdf = onExportCompiledPdf,
                            onSharePdf = onShareCompiledPdf
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudentUploadTab(
    subjects: List<SubjectEntity>,
    uploadForm: UploadFormState,
    liveSlotCount: Int,
    hasStudentUploadedCurrentSlot: Boolean,
    mySubmissions: List<SubmissionEntity>,
    onSelectSubject: (String) -> Unit,
    onSelectUnit: (Int) -> Unit,
    onUpdateTopic: (String) -> Unit,
    onUpdateDate: (String) -> Unit,
    onLaunchCamera: () -> Unit,
    onLaunchPhotoPicker: () -> Unit,
    onLaunchPdfPicker: () -> Unit,
    onClearAttachment: () -> Unit,
    onSubmitNote: () -> Unit,
    onPreviewSubmission: (SubmissionEntity) -> Unit,
    onDeleteSubmission: (SubmissionEntity) -> Unit
) {
    var subjectMenuExpanded by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var submissionToDelete by remember { mutableStateOf<SubmissionEntity?>(null) }

    val selectedSubject = subjects.firstOrNull { it.id == uploadForm.selectedSubjectId }
        ?: subjects.firstOrNull()
    val slotsFull = liveSlotCount >= ClassLedgerRepository.MAX_SUBMISSIONS_PER_CLASS_SLOT
    val uploadBlocked = slotsFull || hasStudentUploadedCurrentSlot

    submissionToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { submissionToDelete = null },
            title = { Text("Delete Submitted Note?") },
            text = {
                Text(
                    "Delete your note for ${target.subjectName} · Unit ${target.unit} (${target.classDate})? You will be able to upload a new note for this unit and date afterward."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSubmission(target)
                        submissionToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_delete_my_submission_button")
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { submissionToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            onUpdateDate(fmt.format(Date(millis)))
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Select")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Upload Daily Class Notes",
                        style = MaterialTheme.typography.titleLarge
                    )

                    if (subjects.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No subjects have been added for your college yet. Ask your developer/admin to create subjects first.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        // Developer-Created Subject Dropdown
                        ExposedDropdownMenuBox(
                            expanded = subjectMenuExpanded,
                            onExpandedChange = { subjectMenuExpanded = !subjectMenuExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedSubject?.name.orEmpty(),
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Subject (Developer Managed)") },
                                trailingIcon = {
                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectMenuExpanded)
                                },
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("upload_subject_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = subjectMenuExpanded,
                                onDismissRequest = { subjectMenuExpanded = false }
                            ) {
                                subjects.forEach { subject ->
                                    DropdownMenuItem(
                                        text = { Text(subject.name) },
                                        onClick = {
                                            onSelectSubject(subject.id)
                                            subjectMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Unit Selector
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Select Unit",
                                style = MaterialTheme.typography.labelLarge
                            )
                            UnitSelectorRow(
                                selectedUnit = uploadForm.selectedUnit,
                                onSelectUnit = onSelectUnit
                            )
                        }

                        // Class Date Picker Row
                        OutlinedTextField(
                            value = uploadForm.classDate,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Class Date") },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showDatePicker = true },
                                    modifier = Modifier.testTag("pick_date_button")
                                ) {
                                    Icon(
                                        Icons.Filled.CalendarMonth,
                                        contentDescription = "Select class date"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showDatePicker = true }
                                .testTag("upload_date_field")
                        )

                        // Live 3-slot Counter Card
                        SlotCounterCard(
                            slotsFilled = liveSlotCount,
                            maxSlots = ClassLedgerRepository.MAX_SUBMISSIONS_PER_CLASS_SLOT,
                            classDate = uploadForm.classDate,
                            subjectName = selectedSubject?.name,
                            unit = uploadForm.selectedUnit
                        )

                        AnimatedVisibility(visible = hasStudentUploadedCurrentSlot) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("duplicate_upload_blocked_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = "Duplicate upload blocked",
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = "You already uploaded a note for ${selectedSubject?.name ?: "this subject"} · Unit ${uploadForm.selectedUnit} on ${uploadForm.classDate}. Delete your old note from \"My Submitted Notes\" below to upload again, or select another subject.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        // Topic Input
                        OutlinedTextField(
                            value = uploadForm.topic,
                            onValueChange = onUpdateTopic,
                            label = { Text("Lecture Topic") },
                            placeholder = { Text("e.g., AVL Trees & Balance Rotations") },
                            singleLine = true,
                            enabled = !uploadBlocked,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("upload_topic_input")
                        )

                        // Attachment Buttons (Camera / JPG-PNG / PDF)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Attach Class Notes (JPG, PNG, or PDF)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = onLaunchCamera,
                                    enabled = !uploadBlocked,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("attach_camera_button"),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.CameraAlt,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Camera", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = onLaunchPhotoPicker,
                                    enabled = !uploadBlocked,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("attach_photo_button"),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.PhotoLibrary,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Photo", maxLines = 1)
                                }
                                FilledTonalButton(
                                    onClick = onLaunchPdfPicker,
                                    enabled = !uploadBlocked,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("attach_pdf_button"),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.PictureAsPdf,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF", maxLines = 1)
                                }
                            }
                        }

                        // Selected Attachment Preview
                        uploadForm.attachment?.let { att ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (att.fileType == SubmissionFileType.IMAGE && att.uri != null) {
                                        AsyncImage(
                                            model = att.uri,
                                            contentDescription = "Selected note photo",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                        )
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            modifier = Modifier.size(54.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    Icons.Filled.PictureAsPdf,
                                                    contentDescription = "PDF file",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = att.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (att.fileType == SubmissionFileType.PDF) "PDF Document Ready" else "Image Ready for Upload",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = onClearAttachment) {
                                        Icon(Icons.Filled.Close, contentDescription = "Remove attachment")
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = uploadForm.error != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.ErrorOutline,
                                        contentDescription = "Error",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = uploadForm.error.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = onSubmitNote,
                            enabled = !uploadBlocked &&
                                !uploadForm.isSubmitting &&
                                uploadForm.topic.isNotBlank() &&
                                uploadForm.attachment != null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("submit_note_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(
                                Icons.Filled.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when {
                                    hasStudentUploadedCurrentSlot -> "Already Uploaded for This Unit & Date"
                                    slotsFull -> "Class Slots Full (3 / 3)"
                                    uploadForm.isSubmitting -> "Uploading..."
                                    else -> "Submit Class Notes"
                                }
                            )
                        }
                    }
                }
            }
        }

        // Student's Recent Uploads Section
        item {
            Text(
                text = "My Submitted Notes (${mySubmissions.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (mySubmissions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "You haven't uploaded any notes yet. Use the form above to contribute today's lecture notes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(mySubmissions, key = { it.id }) { sub ->
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPreviewSubmission(sub) }
                        .testTag("my_submission_card_${sub.id}"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${sub.subjectName} · Unit ${sub.unit}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                StatusPill(status = sub.resolvedStatus())
                                if (!sub.isApproved()) {
                                    IconButton(
                                        onClick = { submissionToDelete = sub },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("delete_my_submission_${sub.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete note for ${sub.subjectName} Unit ${sub.unit}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = sub.topic,
                            style = MaterialTheme.typography.titleMedium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Class Date: ${sub.classDate}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FileTypeBadge(sub.resolvedFileType(), sub.fileSizeBytes)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudentCompiledNotesTab(
    college: CollegeEntity,
    subjects: List<SubjectEntity>,
    selectedSubjectId: String?,
    onSelectSubject: (String) -> Unit,
    compiledPdfs: List<CompiledPdfEntity>,
    onPreviewPdf: (CompiledPdfEntity) -> Unit,
    onExportPdf: (CompiledPdfEntity) -> Unit,
    onSharePdf: (CompiledPdfEntity) -> Unit
) {
    val activeSubject = subjects.firstOrNull { it.id == selectedSubjectId } ?: subjects.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Official Compiled Unit PDFs",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Chronologically compiled from approved class notes for ${college.name}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (subjects.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.FolderOpen,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No subjects configured for ${college.code}",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        } else {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    subjects.forEach { subject ->
                        FilterChip(
                            selected = subject.id == activeSubject?.id,
                            onClick = { onSelectSubject(subject.id) },
                            label = { Text(subject.name) },
                            modifier = Modifier.testTag("compiled_subject_chip_${subject.id}")
                        )
                    }
                }
            }

            if (activeSubject != null) {
                items((1..4).toList(), key = { unit -> "${activeSubject.id}_$unit" }) { unit ->
                    val pdf = compiledPdfs.firstOrNull {
                        it.subjectId == activeSubject.id && it.unit == unit
                    }
                    CompiledUnitCard(
                        subjectName = activeSubject.name,
                        unit = unit,
                        compiledPdf = pdf,
                        onPreview = { if (pdf != null) onPreviewPdf(pdf) },
                        onExport = { if (pdf != null) onExportPdf(pdf) },
                        onShare = { if (pdf != null) onSharePdf(pdf) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CompiledUnitCard(
    subjectName: String,
    unit: Int,
    compiledPdf: CompiledPdfEntity?,
    onPreview: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit
) {
    val sanitized = subjectName.trim().replace(Regex("\\s+"), "_")
    val expectedName = "${sanitized}_Unit${unit}.pdf"

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("compiled_unit_card_$unit"),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (compiledPdf != null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PictureAsPdf,
                            contentDescription = null,
                            tint = if (compiledPdf != null) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Unit $unit · ${compiledPdf?.fileName ?: expectedName}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (compiledPdf != null) {
                        Text(
                            text = "${compiledPdf.approvedClassCount} approved class(es) · ${compiledPdf.pageCount} page(s) · ${formatFileSize(compiledPdf.fileSizeBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Text(
                            text = "No approved submissions compiled for Unit $unit yet",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (compiledPdf != null) {
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPreview,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("preview_unit_pdf_$unit")
                    ) {
                        Icon(
                            Icons.Filled.Preview,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Preview")
                    }
                    Button(
                        onClick = onExport,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("export_unit_pdf_$unit")
                    ) {
                        Icon(
                            Icons.Filled.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Save PDF")
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("share_unit_pdf_$unit")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share Unit $unit PDF")
                    }
                }
            }
        }
    }
}
