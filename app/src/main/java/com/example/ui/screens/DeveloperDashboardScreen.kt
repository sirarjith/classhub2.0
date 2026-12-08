package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.FilterAltOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AdminMemberEntity
import com.example.data.local.AppReleaseConfig
import com.example.data.local.CollegeEntity
import com.example.data.local.CompiledPdfEntity
import com.example.data.local.SubjectEntity
import com.example.data.local.SubmissionEntity
import com.example.data.local.SubmissionStatus
import com.example.data.repository.ApkDownloadUrlValidator
import com.example.data.repository.ApkUrlValidationResult
import com.example.ui.DeveloperFilterState
import com.example.ui.components.FileTypeBadge
import com.example.ui.components.MonospaceCodeTag
import com.example.ui.components.StatusPill
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperDashboardScreen(
    currentDeveloperId: String,
    currentUserUid: String,
    adminMembers: List<AdminMemberEntity>,
    colleges: List<CollegeEntity>,
    subjects: List<SubjectEntity>,
    allSubmissions: List<SubmissionEntity>,
    filteredSubmissions: List<SubmissionEntity>,
    compiledPdfs: List<CompiledPdfEntity>,
    filters: DeveloperFilterState,
    snackbarHostState: SnackbarHostState,
    onUpdateFilters: (
        collegeCode: String?,
        subjectId: String?,
        unit: Int?,
        status: SubmissionStatus?
    ) -> Unit,
    onClearFilters: () -> Unit,
    onPreviewSubmission: (SubmissionEntity) -> Unit,
    onApproveSubmission: (SubmissionEntity) -> Unit,
    onRejectSubmission: (SubmissionEntity) -> Unit,
    onPreviewCompiledPdf: (CompiledPdfEntity) -> Unit,
    onAddCollege: (code: String, name: String, onDone: (Boolean) -> Unit) -> Unit,
    onUpdateCollegeName: (code: String, newName: String, onDone: (Boolean) -> Unit) -> Unit,
    onDeleteCollege: (String) -> Unit,
    onAddSubject: (collegeCode: String, name: String, onDone: (Boolean) -> Unit) -> Unit,
    onDeleteSubject: (SubjectEntity) -> Unit,
    onUpdateDeveloperCredentials: (currentPassword: String, newDevId: String, newPassword: String, onDone: (Boolean) -> Unit) -> Unit,
    onAddAdmin: (uid: String, email: String, onDone: (Boolean) -> Unit) -> Unit,
    onRemoveAdmin: (uid: String) -> Unit,
    installedVersionCode: Int = 1,
    installedVersionName: String = "1.0",
    appReleaseConfig: AppReleaseConfig? = null,
    onPublishAppRelease: (
        latestVersionCode: Int,
        latestVersionName: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean,
        onDone: (Boolean) -> Unit
    ) -> Unit = { _, _, _, _, _, _ -> },
    onClearAppRelease: () -> Unit = {},
    onTestAppReleaseUrl: (rawUrl: String, onResult: (Result<String>) -> Unit) -> Unit = { url, onResult ->
        onResult(Result.success(url))
    },
    onOpenHelp: () -> Unit,
    onOpenAbout: () -> Unit,
    onSignOut: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    if (selectedTab != 0) {
        BackHandler { selectedTab = 0 }
    }

    val pendingCount = remember(allSubmissions) {
        allSubmissions.count { it.resolvedStatus() == SubmissionStatus.PENDING }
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
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Developer Console",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "$pendingCount pending · ${compiledPdfs.size} compiled unit PDF(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = onOpenHelp,
                            modifier = Modifier.testTag("dev_help_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = "Help guide"
                            )
                        }
                        IconButton(
                            onClick = onOpenAbout,
                            modifier = Modifier.testTag("dev_about_button")
                        ) {
                            Icon(
                                Icons.Filled.Info,
                                contentDescription = "About ClassHub"
                            )
                        }
                        IconButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("dev_sign_out_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Logout,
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
                                    if (selectedTab == 0) Icons.Filled.FactCheck else Icons.Outlined.FactCheck,
                                    contentDescription = "Approvals"
                                )
                            },
                            label = { Text("Approvals ($pendingCount)") },
                            modifier = Modifier.testTag("dev_nav_approvals")
                        )
                        NavigationBarItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = {
                                Icon(
                                    if (selectedTab == 1) Icons.Filled.Apartment else Icons.Outlined.Apartment,
                                    contentDescription = "Colleges and Subjects"
                                )
                            },
                            label = { Text("Colleges & Subjects") },
                            modifier = Modifier.testTag("dev_nav_manage")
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
                                    if (selectedTab == 0) Icons.Filled.FactCheck else Icons.Outlined.FactCheck,
                                    contentDescription = "Approvals"
                                )
                            },
                            label = { Text("Approvals") },
                            modifier = Modifier.testTag("dev_rail_approvals")
                        )
                        NavigationRailItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = {
                                Icon(
                                    if (selectedTab == 1) Icons.Filled.Apartment else Icons.Outlined.Apartment,
                                    contentDescription = "Manage"
                                )
                            },
                            label = { Text("Manage") },
                            modifier = Modifier.testTag("dev_rail_manage")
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
                        0 -> DeveloperApprovalsTab(
                            colleges = colleges,
                            subjects = subjects,
                            allSubmissions = allSubmissions,
                            filteredSubmissions = filteredSubmissions,
                            filters = filters,
                            onUpdateFilters = onUpdateFilters,
                            onClearFilters = onClearFilters,
                            onPreviewSubmission = onPreviewSubmission,
                            onApproveSubmission = onApproveSubmission,
                            onRejectSubmission = onRejectSubmission
                        )

                        1 -> DeveloperManagementTab(
                            currentDeveloperId = currentDeveloperId,
                            currentUserUid = currentUserUid,
                            adminMembers = adminMembers,
                            colleges = colleges,
                            subjects = subjects,
                            compiledPdfs = compiledPdfs,
                            onPreviewCompiledPdf = onPreviewCompiledPdf,
                            onAddCollege = onAddCollege,
                            onUpdateCollegeName = onUpdateCollegeName,
                            onDeleteCollege = onDeleteCollege,
                            onAddSubject = onAddSubject,
                            onDeleteSubject = onDeleteSubject,
                            onUpdateDeveloperCredentials = onUpdateDeveloperCredentials,
                            onAddAdmin = onAddAdmin,
                            onRemoveAdmin = onRemoveAdmin,
                            installedVersionCode = installedVersionCode,
                            installedVersionName = installedVersionName,
                            appReleaseConfig = appReleaseConfig,
                            onPublishAppRelease = onPublishAppRelease,
                            onClearAppRelease = onClearAppRelease,
                            onTestAppReleaseUrl = onTestAppReleaseUrl
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DeveloperApprovalsTab(
    colleges: List<CollegeEntity>,
    subjects: List<SubjectEntity>,
    allSubmissions: List<SubmissionEntity>,
    filteredSubmissions: List<SubmissionEntity>,
    filters: DeveloperFilterState,
    onUpdateFilters: (
        collegeCode: String?,
        subjectId: String?,
        unit: Int?,
        status: SubmissionStatus?
    ) -> Unit,
    onClearFilters: () -> Unit,
    onPreviewSubmission: (SubmissionEntity) -> Unit,
    onApproveSubmission: (SubmissionEntity) -> Unit,
    onRejectSubmission: (SubmissionEntity) -> Unit
) {
    val approvedCount = remember(allSubmissions) {
        allSubmissions.count { it.isApproved() }
    }
    val pendingCount = remember(allSubmissions) {
        allSubmissions.count { !it.isApproved() }
    }

    val availableSubjects = remember(subjects, filters.collegeCode) {
        if (filters.collegeCode == null) subjects
        else subjects.filter { it.collegeCode == filters.collegeCode }
    }
    var subjectMenuExpanded by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SummaryStatChip(
                    label = "Pending",
                    count = pendingCount,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
                SummaryStatChip(
                    label = "Approved",
                    count = approvedCount,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Filter Panel
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Filter Submissions",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (filters != DeveloperFilterState()) {
                            TextButton(
                                onClick = onClearFilters,
                                modifier = Modifier.testTag("clear_filters_button")
                            ) {
                                Icon(
                                    Icons.Filled.FilterAltOff,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Reset")
                            }
                        }
                    }

                    // College filter chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = filters.collegeCode == null,
                            onClick = {
                                onUpdateFilters(null, null, filters.unit, filters.status)
                            },
                            label = { Text("All Colleges") }
                        )
                        colleges.forEach { college ->
                            FilterChip(
                                selected = filters.collegeCode == college.code,
                                onClick = {
                                    onUpdateFilters(college.code, null, filters.unit, filters.status)
                                },
                                label = { Text(college.code) },
                                modifier = Modifier.testTag("filter_college_${college.code}")
                            )
                        }
                    }

                    // Subject dropdown
                    ExposedDropdownMenuBox(
                        expanded = subjectMenuExpanded,
                        onExpandedChange = { subjectMenuExpanded = !subjectMenuExpanded }
                    ) {
                        val selectedSubjectName = availableSubjects
                            .firstOrNull { it.id == filters.subjectId }
                            ?.let { "${it.name} (${it.collegeCode})" }
                            ?: "All Subjects"
                        OutlinedTextField(
                            value = selectedSubjectName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Subject") },
                            trailingIcon = {
                                ExposedDropdownMenuDefaults.TrailingIcon(expanded = subjectMenuExpanded)
                            },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("filter_subject_dropdown")
                        )
                        ExposedDropdownMenu(
                            expanded = subjectMenuExpanded,
                            onDismissRequest = { subjectMenuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("All Subjects") },
                                onClick = {
                                    onUpdateFilters(filters.collegeCode, null, filters.unit, filters.status)
                                    subjectMenuExpanded = false
                                }
                            )
                            availableSubjects.forEach { sub ->
                                DropdownMenuItem(
                                    text = { Text("${sub.name} (${sub.collegeCode})") },
                                    onClick = {
                                        onUpdateFilters(
                                            filters.collegeCode,
                                            sub.id,
                                            filters.unit,
                                            filters.status
                                        )
                                        subjectMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Unit & Status chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        FilterChip(
                            selected = filters.unit == null,
                            onClick = {
                                onUpdateFilters(filters.collegeCode, filters.subjectId, null, filters.status)
                            },
                            label = { Text("All Units") }
                        )
                        (1..4).forEach { unit ->
                            FilterChip(
                                selected = filters.unit == unit,
                                onClick = {
                                    onUpdateFilters(filters.collegeCode, filters.subjectId, unit, filters.status)
                                },
                                label = { Text("U$unit") },
                                modifier = Modifier.testTag("filter_unit_$unit")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = filters.status == null,
                            onClick = {
                                onUpdateFilters(filters.collegeCode, filters.subjectId, filters.unit, null)
                            },
                            label = { Text("All Status") }
                        )
                        SubmissionStatus.entries.forEach { st ->
                            FilterChip(
                                selected = filters.status == st,
                                onClick = {
                                    onUpdateFilters(filters.collegeCode, filters.subjectId, filters.unit, st)
                                },
                                label = {
                                    Text(st.name.lowercase().replaceFirstChar { it.uppercase() })
                                },
                                modifier = Modifier.testTag("filter_status_${st.name.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        if (filteredSubmissions.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No student submissions match the current filters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        } else {
            items(filteredSubmissions, key = { it.id }) { sub ->
                val existingApprovedInSlot = allSubmissions.firstOrNull {
                    it.id != sub.id &&
                        it.isApproved() &&
                        it.collegeCode == sub.collegeCode &&
                        it.subjectId == sub.subjectId &&
                        it.unit == sub.unit &&
                        it.classDate == sub.classDate
                }

                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dev_submission_card_${sub.id}"),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MonospaceCodeTag(code = sub.collegeCode)
                                Text(
                                    text = "${sub.subjectName} · Unit ${sub.unit}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            StatusPill(status = sub.resolvedStatus())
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
                            Column {
                                Text(
                                    text = "By ${sub.studentName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Class Date: ${sub.classDate}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FileTypeBadge(sub.resolvedFileType(), sub.fileSizeBytes)
                        }

                        if (existingApprovedInSlot != null && !sub.isApproved()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.SwapHoriz,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Approving will replace ${existingApprovedInSlot.studentName}'s approved note and remove it.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onPreviewSubmission(sub) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dev_preview_btn_${sub.id}"),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Preview", maxLines = 1)
                            }
                            if (!sub.isApproved()) {
                                OutlinedButton(
                                    onClick = { onRejectSubmission(sub) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("dev_reject_btn_${sub.id}"),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reject", maxLines = 1)
                                }
                            }
                            Button(
                                onClick = { onApproveSubmission(sub) },
                                enabled = !sub.isApproved(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("dev_approve_btn_${sub.id}"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.tertiary
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (sub.isApproved()) "Best" else "Approve",
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeveloperManagementTab(
    currentDeveloperId: String,
    currentUserUid: String,
    adminMembers: List<AdminMemberEntity>,
    colleges: List<CollegeEntity>,
    subjects: List<SubjectEntity>,
    compiledPdfs: List<CompiledPdfEntity>,
    onPreviewCompiledPdf: (CompiledPdfEntity) -> Unit,
    onAddCollege: (code: String, name: String, onDone: (Boolean) -> Unit) -> Unit,
    onUpdateCollegeName: (code: String, newName: String, onDone: (Boolean) -> Unit) -> Unit,
    onDeleteCollege: (String) -> Unit,
    onAddSubject: (collegeCode: String, name: String, onDone: (Boolean) -> Unit) -> Unit,
    onDeleteSubject: (SubjectEntity) -> Unit,
    onUpdateDeveloperCredentials: (currentPassword: String, newDevId: String, newPassword: String, onDone: (Boolean) -> Unit) -> Unit,
    onAddAdmin: (uid: String, email: String, onDone: (Boolean) -> Unit) -> Unit,
    onRemoveAdmin: (uid: String) -> Unit,
    installedVersionCode: Int,
    installedVersionName: String,
    appReleaseConfig: AppReleaseConfig?,
    onPublishAppRelease: (
        latestVersionCode: Int,
        latestVersionName: String,
        downloadUrl: String,
        releaseNotes: String,
        forceUpdate: Boolean,
        onDone: (Boolean) -> Unit
    ) -> Unit,
    onClearAppRelease: () -> Unit,
    onTestAppReleaseUrl: (rawUrl: String, onResult: (Result<String>) -> Unit) -> Unit
) {
    var selectedCollegeCode by rememberSaveable { mutableStateOf<String?>(null) }
    var showAddCollegeDialog by remember { mutableStateOf(false) }
    var collegeToEdit by remember { mutableStateOf<CollegeEntity?>(null) }
    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var subjectToDelete by remember { mutableStateOf<SubjectEntity?>(null) }
    var showChangeCredentialsDialog by remember { mutableStateOf(false) }
    var showAddAdminDialog by remember { mutableStateOf(false) }
    var showPublishReleaseDialog by remember { mutableStateOf(false) }

    LaunchedEffect(colleges) {
        if (colleges.isEmpty()) {
            selectedCollegeCode = null
        } else if (selectedCollegeCode == null || colleges.none { it.code == selectedCollegeCode }) {
            selectedCollegeCode = colleges.first().code
        }
    }

    if (showAddCollegeDialog) {
        var code by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCollegeDialog = false },
            title = { Text("Add Authorized College") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it.uppercase() },
                        label = { Text("College Code") },
                        singleLine = true,
                        modifier = Modifier.testTag("dialog_college_code_input")
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("College Name") },
                        singleLine = true,
                        modifier = Modifier.testTag("dialog_college_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCollege(code, name) { ok ->
                            if (ok) showAddCollegeDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_college_button")
                ) {
                    Text("Add College")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddCollegeDialog = false }) { Text("Cancel") }
            }
        )
    }

    collegeToEdit?.let { editing ->
        var newName by remember(editing.code) { mutableStateOf(editing.name) }
        AlertDialog(
            onDismissRequest = { collegeToEdit = null },
            title = { Text("Rename College (${editing.code})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editing.code,
                        onValueChange = {},
                        enabled = false,
                        label = { Text("College Code") },
                        supportingText = { Text("College code is fixed once created.") },
                        singleLine = true,
                        modifier = Modifier.testTag("edit_college_code_input")
                    )
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("College Name") },
                        singleLine = true,
                        modifier = Modifier.testTag("edit_college_name_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateCollegeName(editing.code, newName) { ok ->
                            if (ok) collegeToEdit = null
                        }
                    },
                    modifier = Modifier.testTag("confirm_edit_college_button")
                ) {
                    Text("Save Changes")
                }
            },
            dismissButton = {
                TextButton(onClick = { collegeToEdit = null }) { Text("Cancel") }
            }
        )
    }

    if (showAddAdminDialog) {
        var targetUid by remember { mutableStateOf("") }
        var targetEmail by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddAdminDialog = false },
            title = { Text("Authorize Cloud Admin") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ask your co-admin to copy their Google Account UID from the ClassHub Sign-In screen.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = targetUid,
                        onValueChange = { targetUid = it },
                        label = { Text("Google Account UID") },
                        singleLine = true,
                        modifier = Modifier.testTag("dialog_admin_uid_input")
                    )
                    OutlinedTextField(
                        value = targetEmail,
                        onValueChange = { targetEmail = it },
                        label = { Text("Google Email") },
                        singleLine = true,
                        modifier = Modifier.testTag("dialog_admin_email_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddAdmin(targetUid, targetEmail) { ok ->
                            if (ok) showAddAdminDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_admin_button")
                ) {
                    Text("Authorize")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddAdminDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showChangeCredentialsDialog) {
        var currentPassword by remember { mutableStateOf("") }
        var newDevId by remember { mutableStateOf(currentDeveloperId) }
        var newPassword by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showChangeCredentialsDialog = false },
            title = { Text("Change Developer Credentials") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = currentPassword,
                        onValueChange = { currentPassword = it },
                        label = { Text("Current Password") },
                        singleLine = true,
                        modifier = Modifier.testTag("current_dev_password_input")
                    )
                    OutlinedTextField(
                        value = newDevId,
                        onValueChange = { newDevId = it },
                        label = { Text("New Developer ID") },
                        singleLine = true,
                        modifier = Modifier.testTag("new_dev_id_input")
                    )
                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = { newPassword = it },
                        label = { Text("New Password (min 6 chars)") },
                        singleLine = true,
                        modifier = Modifier.testTag("new_dev_password_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateDeveloperCredentials(currentPassword, newDevId, newPassword) { ok ->
                            if (ok) showChangeCredentialsDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_change_credentials_button")
                ) {
                    Text("Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangeCredentialsDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddSubjectDialog && selectedCollegeCode != null) {
        var subjectName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddSubjectDialog = false },
            title = { Text("Add Subject to $selectedCollegeCode") },
            text = {
                OutlinedTextField(
                    value = subjectName,
                    onValueChange = { subjectName = it },
                    label = { Text("Subject Name") },
                    placeholder = { Text("e.g., Computer Networks") },
                    singleLine = true,
                    modifier = Modifier.testTag("dialog_subject_name_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddSubject(selectedCollegeCode!!, subjectName) { ok ->
                            if (ok) showAddSubjectDialog = false
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_subject_button")
                ) {
                    Text("Add Subject")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddSubjectDialog = false }) { Text("Cancel") }
            }
        )
    }

    subjectToDelete?.let { sub ->
        AlertDialog(
            onDismissRequest = { subjectToDelete = null },
            title = { Text("Remove Subject?") },
            text = {
                Text("Remove \"${sub.name}\" from ${sub.collegeCode}? This also deletes its submissions and compiled unit PDFs.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteSubject(sub)
                        subjectToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { subjectToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showPublishReleaseDialog) {
        @Suppress("DEPRECATION")
        val clipboard = LocalClipboardManager.current
        var versionCodeInput by remember(showPublishReleaseDialog) {
            mutableStateOf((appReleaseConfig?.latestVersionCode ?: (installedVersionCode + 1)).toString())
        }
        var versionNameInput by remember(showPublishReleaseDialog) {
            mutableStateOf(appReleaseConfig?.latestVersionName ?: "")
        }
        var downloadUrlInput by remember(showPublishReleaseDialog) {
            mutableStateOf(appReleaseConfig?.downloadUrl ?: "")
        }
        var releaseNotesInput by remember(showPublishReleaseDialog) {
            mutableStateOf(appReleaseConfig?.releaseNotes ?: "")
        }
        var forceUpdateInput by remember(showPublishReleaseDialog) {
            mutableStateOf(appReleaseConfig?.forceUpdate ?: false)
        }
        var attemptedSubmit by remember { mutableStateOf(false) }
        var isTestingLink by remember(showPublishReleaseDialog) { mutableStateOf(false) }
        var testLinkSuccess by remember(showPublishReleaseDialog) { mutableStateOf<String?>(null) }
        var testLinkError by remember(showPublishReleaseDialog) { mutableStateOf<String?>(null) }
        val urlValidation = ApkDownloadUrlValidator.validate(downloadUrlInput)
        val showUrlError = (attemptedSubmit || downloadUrlInput.isNotBlank()) &&
            urlValidation is ApkUrlValidationResult.Invalid

        AlertDialog(
            onDismissRequest = { if (!isTestingLink) showPublishReleaseDialog = false },
            title = { Text("Publish App Update") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Installed build on this device: v$installedVersionName (Build $installedVersionCode)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = versionCodeInput,
                            onValueChange = { txt ->
                                versionCodeInput = txt.filter { it.isDigit() }.take(6)
                            },
                            label = { Text("Version Code") },
                            placeholder = { Text((installedVersionCode + 1).toString()) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("release_version_code_input")
                        )
                        OutlinedTextField(
                            value = versionNameInput,
                            onValueChange = { versionNameInput = it },
                            label = { Text("Version Name") },
                            placeholder = { Text("e.g. 1.1") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("release_version_name_input")
                        )
                    }
                    OutlinedTextField(
                        value = downloadUrlInput,
                        onValueChange = {
                            downloadUrlInput = it
                            testLinkSuccess = null
                            testLinkError = null
                        },
                        label = { Text("Direct HTTPS .apk Download URL") },
                        placeholder = {
                            Text("https://github.com/owner/repo/releases/download/v1.1/ClassHub.apk")
                        },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (downloadUrlInput.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            downloadUrlInput = ""
                                            testLinkSuccess = null
                                            testLinkError = null
                                        },
                                        modifier = Modifier.testTag("clear_release_url_input_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear link"
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        val clipText = clipboard.getText()?.text?.trim().orEmpty()
                                        if (clipText.isNotEmpty()) {
                                            downloadUrlInput = clipText
                                            testLinkSuccess = null
                                            testLinkError = null
                                        }
                                    },
                                    modifier = Modifier.testTag("paste_release_url_input_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentPaste,
                                        contentDescription = "Paste link from clipboard"
                                    )
                                }
                            }
                        },
                        isError = showUrlError,
                        supportingText = {
                            if (showUrlError && urlValidation is ApkUrlValidationResult.Invalid) {
                                Text(urlValidation.reason)
                            } else {
                                Text("Paste a direct GitHub Release asset .apk link (not the github.com homepage or repo page).")
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("release_download_url_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (urlValidation is ApkUrlValidationResult.Valid && !isTestingLink) {
                                    isTestingLink = true
                                    testLinkSuccess = null
                                    testLinkError = null
                                    onTestAppReleaseUrl(urlValidation.normalizedUrl) { res ->
                                        isTestingLink = false
                                        res.fold(
                                            onSuccess = {
                                                testLinkSuccess = "APK link is reachable and ready to download."
                                            },
                                            onFailure = { err ->
                                                testLinkError = err.localizedMessage
                                                    ?: "Unable to reach the APK file at this URL."
                                            }
                                        )
                                    }
                                }
                            },
                            enabled = urlValidation is ApkUrlValidationResult.Valid && !isTestingLink,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("test_release_url_button")
                        ) {
                            if (isTestingLink) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Testing...")
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Link,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Test Link")
                            }
                        }
                    }
                    if (testLinkSuccess != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Link reachable",
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = testLinkSuccess.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                    if (testLinkError != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ErrorOutline,
                                    contentDescription = "Link check error",
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = testLinkError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = releaseNotesInput,
                        onValueChange = { releaseNotesInput = it },
                        label = { Text("What's New / Release Notes") },
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("release_notes_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Force Update",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "Require older student apps to update before dismissing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = forceUpdateInput,
                            onCheckedChange = { forceUpdateInput = it },
                            modifier = Modifier.testTag("release_force_update_switch")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        attemptedSubmit = true
                        if (urlValidation is ApkUrlValidationResult.Valid) {
                            val code = versionCodeInput.toIntOrNull() ?: 0
                            onPublishAppRelease(
                                code,
                                versionNameInput,
                                urlValidation.normalizedUrl,
                                releaseNotesInput,
                                forceUpdateInput
                            ) { ok ->
                                if (ok) showPublishReleaseDialog = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_publish_release_button")
                ) {
                    Text("Publish Update")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPublishReleaseDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // App Updates & Releases Card
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = "App Updates & Releases",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Current build: v$installedVersionName (Build $installedVersionCode)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (appReleaseConfig != null) {
                        val storedUrlValidation = ApkDownloadUrlValidator.validate(appReleaseConfig.downloadUrl)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Published: v${appReleaseConfig.latestVersionName} (Build ${appReleaseConfig.latestVersionCode})" +
                                        if (appReleaseConfig.forceUpdate) " · Required" else "",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = appReleaseConfig.downloadUrl,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = if (storedUrlValidation is ApkUrlValidationResult.Valid) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (appReleaseConfig.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = appReleaseConfig.releaseNotes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (storedUrlValidation is ApkUrlValidationResult.Invalid) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ErrorOutline,
                                        contentDescription = "Invalid download URL",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Published link is invalid: ${storedUrlValidation.reason} Tap Edit Release to replace it.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "No cloud APK release notice published yet. Publish your direct GitHub Release .apk asset URL so student devices automatically prompt for updates.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showPublishReleaseDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("open_publish_release_button")
                        ) {
                            Icon(Icons.Filled.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (appReleaseConfig == null) "Publish Update" else "Edit Release")
                        }
                        if (appReleaseConfig != null) {
                            OutlinedButton(
                                onClick = onClearAppRelease,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("clear_app_release_button")
                            ) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Clear")
                            }
                        }
                    }
                }
            }
        }

        // Developer Credentials Card
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Developer Credentials",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Active ID: $currentDeveloperId",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalButton(
                        onClick = { showChangeCredentialsDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("change_credentials_button")
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Change ID / Pass")
                    }
                }
            }
        }

        // Authorized Cloud Admins Section
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Authorized Cloud Admins",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Your UID: ${currentUserUid.take(12)}…",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAddAdminDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_admin_button")
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Admin")
                        }
                    }

                    if (adminMembers.isEmpty()) {
                        Text(
                            text = "Owner account active. Add co-admins by their Google Account UID so they can also manage notes from their phones.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        adminMembers.forEach { member ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.VerifiedUser,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = member.email,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "UID: ${member.id}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (member.id != currentUserUid) {
                                        IconButton(
                                            onClick = { onRemoveAdmin(member.id) },
                                            modifier = Modifier.testTag("remove_admin_${member.id}")
                                        ) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = "Remove admin ${member.email}",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Colleges Section
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Authorized Colleges (${colleges.size})",
                            style = MaterialTheme.typography.titleLarge
                        )
                        FilledTonalButton(
                            onClick = { showAddCollegeDialog = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_college_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Code")
                        }
                    }

                    if (colleges.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No college codes configured yet. Tap \"Add Code\" to authorize your college.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        colleges.forEach { college ->
                            val count = subjects.count { it.collegeCode == college.code }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MonospaceCodeTag(code = college.code)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = college.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$count subject(s)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { collegeToEdit = college },
                                        modifier = Modifier.testTag("edit_college_${college.code}")
                                    ) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = "Edit ${college.code}",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteCollege(college.code) },
                                        modifier = Modifier.testTag("delete_college_${college.code}")
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "Remove ${college.code}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Subjects Management Section
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Subjects by College",
                            style = MaterialTheme.typography.titleLarge
                        )
                        FilledTonalButton(
                            onClick = { showAddSubjectDialog = true },
                            enabled = selectedCollegeCode != null,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_subject_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add Subject")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        colleges.forEach { college ->
                            FilterChip(
                                selected = selectedCollegeCode == college.code,
                                onClick = { selectedCollegeCode = college.code },
                                label = { Text("${college.code} · ${college.name}") },
                                modifier = Modifier.testTag("manage_college_chip_${college.code}")
                            )
                        }
                    }

                    val collegeSubjects = subjects.filter { it.collegeCode == selectedCollegeCode }
                    if (collegeSubjects.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No subjects yet for $selectedCollegeCode. Tap \"Add Subject\" to create one.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    } else {
                        collegeSubjects.forEach { subject ->
                            val subjectPdfs = compiledPdfs.filter { it.subjectId == subject.id }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Filled.MenuBook,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = subject.name,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                        }
                                        IconButton(
                                            onClick = { subjectToDelete = subject },
                                            modifier = Modifier.testTag("delete_subject_${subject.id}")
                                        ) {
                                            Icon(
                                                Icons.Filled.DeleteOutline,
                                                contentDescription = "Delete ${subject.name}",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        (1..4).forEach { unit ->
                                            val pdf = subjectPdfs.firstOrNull { it.unit == unit }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (pdf != null) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                                },
                                                modifier = Modifier
                                                    .let { mod ->
                                                        if (pdf != null) mod.clickable { onPreviewCompiledPdf(pdf) }
                                                        else mod
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Filled.PictureAsPdf,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(13.dp),
                                                        tint = if (pdf != null) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                    Text(
                                                        text = if (pdf != null) "Unit $unit (${pdf.pageCount}p)" else "Unit $unit —",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (pdf != null) {
                                                            MaterialTheme.colorScheme.onPrimaryContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryStatChip(
    label: String,
    count: Int,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = containerColor
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor
            )
        }
    }
}
