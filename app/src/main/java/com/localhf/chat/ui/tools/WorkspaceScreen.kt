package com.localhf.chat.ui.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.NoteAdd
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BookmarkAdded
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.localhf.chat.data.cli.CliToolKind
import com.localhf.chat.data.device.DeviceAccessMode
import com.localhf.chat.data.device.RootShell
import com.localhf.chat.data.device.ShizukuShell
import com.localhf.chat.data.github.GitHubManager
import com.localhf.chat.data.github.GitHubRepoInfo
import com.localhf.chat.data.github.GitHubUserProfile
import com.localhf.chat.data.linux.LinuxInstallState
import com.localhf.chat.data.linux.RootfsMirror
import com.localhf.chat.data.linux.WorkspaceFileEntry
import com.localhf.chat.data.model.HfModelUtils
import com.localhf.chat.data.security.PrivateVaultEntry
import com.localhf.chat.ui.settings.SettingsViewModel
import com.localhf.chat.ui.theme.LocalPocketColors
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceScreen(
    workspaceViewModel: WorkspaceViewModel,
    settingsViewModel: SettingsViewModel,
    onAttachFileToChat: (name: String, path: String) -> Unit,
    onSendNoteToChat: (String) -> Unit
) {
    val c = LocalPocketColors.current
    val settings by settingsViewModel.settings.collectAsStateWithLifecycle()
    val installState by workspaceViewModel.installState.collectAsStateWithLifecycle()
    val installLogs by workspaceViewModel.installLogs.collectAsStateWithLifecycle()
    val terminalOutput by workspaceViewModel.terminalOutput.collectAsStateWithLifecycle()
    val isCommandRunning by workspaceViewModel.isCommandRunning.collectAsStateWithLifecycle()
    val currentDir by workspaceViewModel.currentDir.collectAsStateWithLifecycle()
    val files by workspaceViewModel.files.collectAsStateWithLifecycle()
    val feedback by workspaceViewModel.feedback.collectAsStateWithLifecycle()
    val terminalMode by workspaceViewModel.terminalMode.collectAsStateWithLifecycle()
    val deviceTerminalLog by workspaceViewModel.deviceTerminalLog.collectAsStateWithLifecycle()
    val isDeviceCmdRunning by workspaceViewModel.isDeviceCmdRunning.collectAsStateWithLifecycle()
    val shizukuStatus by workspaceViewModel.shizukuStatus.collectAsStateWithLifecycle()
    val rootStatus by workspaceViewModel.rootStatus.collectAsStateWithLifecycle()
    val vaultConfigured by workspaceViewModel.vaultConfigured.collectAsStateWithLifecycle()
    val vaultUnlocked by workspaceViewModel.vaultUnlocked.collectAsStateWithLifecycle()
    val vaultEntries by workspaceViewModel.vaultEntries.collectAsStateWithLifecycle()
    val inspectedRepo by workspaceViewModel.inspectedRepo.collectAsStateWithLifecycle()
    val gitHubProfile by workspaceViewModel.gitHubProfile.collectAsStateWithLifecycle()
    val userRepos by workspaceViewModel.userRepos.collectAsStateWithLifecycle()
    val isGitHubBusy by workspaceViewModel.isGitHubBusy.collectAsStateWithLifecycle()
    val cliLog by workspaceViewModel.cliLog.collectAsStateWithLifecycle()
    val isCliBusy by workspaceViewModel.isCliBusy.collectAsStateWithLifecycle()
    val detectedCliBinaries by workspaceViewModel.detectedCliBinaries.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(feedback) {
        feedback?.let {
            snackbarHostState.showSnackbar(it)
            workspaceViewModel.clearFeedback()
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showRootfsSheet by remember { mutableStateOf(false) }

    val archivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) workspaceViewModel.installLocalUri(uri)
    }

    Scaffold(
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = c.background,
                    titleContentColor = c.textPrimary
                ),
                title = {
                    Column {
                        Text("Workspace & Linux", fontWeight = FontWeight.Bold)
                        Text(
                            when (val st = installState) {
                                is LinuxInstallState.Installed -> "Rootfs Ready (${st.sizeLabel})"
                                is LinuxInstallState.Downloading -> "Downloading rootfs ${st.percent}%"
                                is LinuxInstallState.Extracting -> st.message
                                else -> "Built-in Shell • ${currentDir.name}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { showRootfsSheet = true }) {
                        Icon(Icons.Outlined.CloudDownload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Linux")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = c.surface,
                contentColor = c.accent,
                edgePadding = 8.dp
            ) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Terminal") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Files") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Private Space") })
                Tab(selected = selectedTab == 3, onClick = { selectedTab = 3 }, text = { Text("GitHub") })
                Tab(selected = selectedTab == 4, onClick = { selectedTab = 4 }, text = { Text("CLI / Agy") })
                Tab(selected = selectedTab == 5, onClick = { selectedTab = 5 }, text = { Text("Notes & Tools") })
            }

            when (selectedTab) {
                0 -> TerminalTab(
                    terminalOutput = if (terminalMode == DeviceAccessMode.SANDBOX) terminalOutput else deviceTerminalLog,
                    isRunning = if (terminalMode == DeviceAccessMode.SANDBOX) isCommandRunning else isDeviceCmdRunning,
                    installState = installState,
                    terminalMode = terminalMode,
                    shizukuStatus = shizukuStatus,
                    rootStatus = rootStatus,
                    onSelectMode = { workspaceViewModel.setTerminalMode(it) },
                    onGrantShizuku = { workspaceViewModel.requestShizukuGrant() },
                    onTestRoot = { workspaceViewModel.checkRootAccess() },
                    onRunCommand = { workspaceViewModel.runCommand(it) },
                    onStopCommand = { workspaceViewModel.stopCommand() },
                    onClear = { workspaceViewModel.clearTerminal() },
                    onOpenLinuxInstaller = { showRootfsSheet = true }
                )
                1 -> FilesTab(
                    currentDir = currentDir,
                    canGoUp = currentDir.canonicalPath != workspaceViewModel.rootHomeDir.canonicalPath,
                    files = files,
                    readFileText = { workspaceViewModel.readFileText(it) },
                    onWriteFileText = { path, text -> workspaceViewModel.writeFileText(path, text) },
                    onOpenDir = { workspaceViewModel.navigateTo(File(it.path)) },
                    onGoUp = { workspaceViewModel.navigateUp() },
                    onCreateFile = { name, body -> workspaceViewModel.createNewFile(name, body) },
                    onCreateFolder = { workspaceViewModel.createNewFolder(it) },
                    onDelete = { workspaceViewModel.deleteEntry(it.path) },
                    onRefresh = { workspaceViewModel.refreshFiles() },
                    onAttachToChat = onAttachFileToChat
                )
                2 -> PrivateSpaceTab(
                    isConfigured = vaultConfigured,
                    isUnlocked = vaultUnlocked,
                    entries = vaultEntries,
                    onCreateVault = { workspaceViewModel.createVault(it) },
                    onUnlockVault = { workspaceViewModel.unlockVault(it) },
                    onLockVault = { workspaceViewModel.lockVault() },
                    onSaveEntry = { title, body, cat -> workspaceViewModel.saveVaultEntry(title, body, cat) },
                    onDeleteEntry = { workspaceViewModel.deleteVaultEntry(it) },
                    onWipeVault = { workspaceViewModel.wipeVault() },
                    onSendToChat = { entry -> onSendNoteToChat("${entry.title}\n\n${entry.content}") }
                )
                3 -> GitHubTab(
                    savedToken = settings.gitHubToken,
                    userProfile = gitHubProfile,
                    inspectedRepo = inspectedRepo,
                    userRepos = userRepos,
                    isBusy = isGitHubBusy,
                    onSaveToken = { workspaceViewModel.saveGitHubToken(it) },
                    onInspectRepo = { workspaceViewModel.inspectGitHubRepo(it) },
                    onCloneRepo = { repo, br -> workspaceViewModel.cloneRepoToWorkspace(repo, br) },
                    onLoadMyRepos = { workspaceViewModel.loadMyGitHubRepos() },
                    onDisconnect = { workspaceViewModel.disconnectGitHubProfile() }
                )
                4 -> CliRunnersTab(
                    terminalMode = terminalMode,
                    detectedBinaries = detectedCliBinaries,
                    cliLog = cliLog,
                    isBusy = isCliBusy,
                    onDetect = { workspaceViewModel.detectCliTools() },
                    onRunCli = { tool, args -> workspaceViewModel.runCliTool(tool, args) },
                    onInstallCli = { workspaceViewModel.installCliTool(it) },
                    onClearLog = { workspaceViewModel.clearCliLog() }
                )
                else -> NotesMemoryCommandsTab(
                    settings = settings,
                    onAddNote = { title, content -> settingsViewModel.upsertNote(null, title, content) },
                    onRemoveNote = { settingsViewModel.removeNote(it) },
                    onSendNoteToChat = onSendNoteToChat,
                    onAddMemory = { title, content -> settingsViewModel.addMemory(title, content) },
                    onRemoveMemory = { settingsViewModel.removeMemory(it) },
                    onAddCommand = { cmd, desc, tpl -> settingsViewModel.addCustomSlashCommand(cmd, desc, tpl) },
                    onRemoveCommand = { settingsViewModel.removeCustomSlashCommand(it) }
                )
            }
        }
    }

    if (showRootfsSheet) {
        LinuxInstallerDialog(
            installState = installState,
            logs = installLogs,
            onInstallMirror = { workspaceViewModel.installMirror(it) },
            onInstallCustomUrl = { workspaceViewModel.installCustomUrl(it) },
            onPickLocalArchive = { archivePicker.launch(arrayOf("*/*")) },
            onCancel = { workspaceViewModel.cancelLinuxInstall() },
            onRemoveRootfs = { workspaceViewModel.removeLinuxRootfs() },
            onDismiss = { showRootfsSheet = false }
        )
    }
}

@Composable
private fun TerminalTab(
    terminalOutput: String,
    isRunning: Boolean,
    installState: LinuxInstallState,
    terminalMode: DeviceAccessMode,
    shizukuStatus: ShizukuShell.Status,
    rootStatus: RootShell.Status,
    onSelectMode: (DeviceAccessMode) -> Unit,
    onGrantShizuku: () -> Unit,
    onTestRoot: () -> Unit,
    onRunCommand: (String) -> Unit,
    onStopCommand: () -> Unit,
    onClear: () -> Unit,
    onOpenLinuxInstaller: () -> Unit
) {
    val c = LocalPocketColors.current
    var commandText by remember { mutableStateOf("") }
    val scrollState = rememberScrollState()

    LaunchedEffect(terminalOutput.length) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Execution target selector: Sandbox / Shizuku / Root su
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DeviceAccessMode.entries.forEach { mode ->
                FilterChip(
                    selected = terminalMode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
            if (terminalMode == DeviceAccessMode.SHIZUKU && !shizukuStatus.ready) {
                AssistChip(
                    onClick = onGrantShizuku,
                    label = {
                        Text(
                            if (shizukuStatus.running) "Grant Shizuku" else "Open Shizuku",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }
            if (terminalMode == DeviceAccessMode.ROOT && rootStatus.check != RootShell.CheckState.GRANTED) {
                AssistChip(
                    onClick = onTestRoot,
                    label = { Text("Test Root (su)", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Quick status + Linux download banner if not installed
        if (terminalMode == DeviceAccessMode.SANDBOX && installState !is LinuxInstallState.Installed) {
            Surface(
                color = c.surface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, c.border, RoundedCornerShape(14.dp))
                    .clickable(onClick = onOpenLinuxInstaller)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Download Linux Environment (GitHub / Hugging Face)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary
                        )
                        Text(
                            "Install rootfs tools directly on device or run Android shell commands right now.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textMuted
                        )
                    }
                    Icon(Icons.Outlined.CloudDownload, null, tint = c.accent)
                }
            }
        }

        // Quick Command Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("ls -la", "pwd", "uname -a", "df -h", "which sh", "env").forEach { quick ->
                AssistChip(
                    onClick = { onRunCommand(quick) },
                    label = { Text(quick, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall) }
                )
            }
            AssistChip(
                onClick = onClear,
                label = { Text("clear", style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Outlined.CleaningServices, null, modifier = Modifier.size(14.dp)) }
            )
        }

        // Terminal Console Output
        Surface(
            color = c.codeBackground,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            SelectionContainer {
                Text(
                    text = terminalOutput.ifBlank { "$ " },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textPrimary,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState)
                        .padding(12.dp)
                )
            }
        }

        // Command Input Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = commandText,
                onValueChange = { commandText = it },
                placeholder = { Text("Enter shell command…", fontFamily = FontFamily.Monospace) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    val cmd = commandText
                    commandText = ""
                    onRunCommand(cmd)
                }),
                modifier = Modifier.weight(1f)
            )
            if (isRunning) {
                Button(
                    onClick = onStopCommand,
                    colors = ButtonDefaults.buttonColors(containerColor = c.danger)
                ) {
                    Icon(Icons.Outlined.Stop, "Stop")
                }
            } else {
                Button(
                    onClick = {
                        val cmd = commandText
                        commandText = ""
                        onRunCommand(cmd)
                    }
                ) {
                    Icon(Icons.Outlined.PlayArrow, "Run")
                }
            }
        }
    }
}

@Composable
private fun FilesTab(
    currentDir: File,
    canGoUp: Boolean,
    files: List<WorkspaceFileEntry>,
    readFileText: (String) -> String,
    onWriteFileText: (String, String) -> Unit,
    onOpenDir: (WorkspaceFileEntry) -> Unit,
    onGoUp: () -> Unit,
    onCreateFile: (String, String) -> Unit,
    onCreateFolder: (String) -> Unit,
    onDelete: (WorkspaceFileEntry) -> Unit,
    onRefresh: () -> Unit,
    onAttachToChat: (name: String, path: String) -> Unit
) {
    val c = LocalPocketColors.current
    var editingEntry by remember { mutableStateOf<WorkspaceFileEntry?>(null) }
    var editorText by remember { mutableStateOf("") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (canGoUp) {
                    IconButton(onClick = onGoUp) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Up", tint = c.textPrimary)
                    }
                }
                Text(
                    currentDir.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { showNewFileDialog = true }) {
                    Icon(Icons.AutoMirrored.Outlined.NoteAdd, "New File", tint = c.accent)
                }
                IconButton(onClick = { showNewFolderDialog = true }) {
                    Icon(Icons.Outlined.CreateNewFolder, "New Folder", tint = c.accent)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Outlined.Refresh, "Refresh", tint = c.textSecondary)
                }
            }
        }

        if (files.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Empty workspace directory.\nTap + to create code or text files.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textMuted
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(files, key = { it.path }) { entry ->
                    Surface(
                        color = c.surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, c.border, RoundedCornerShape(14.dp))
                            .clickable {
                                if (entry.isDirectory) {
                                    onOpenDir(entry)
                                } else {
                                    editorText = readFileText(entry.path)
                                    editingEntry = entry
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (entry.isDirectory) Icons.Outlined.Folder else Icons.Outlined.Description,
                                contentDescription = null,
                                tint = if (entry.isDirectory) c.warning else c.accent
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                Text(
                                    if (entry.isDirectory) "Directory" else HfModelUtils.formatBytes(entry.sizeBytes),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textMuted
                                )
                            }
                            if (!entry.isDirectory) {
                                IconButton(onClick = { onAttachToChat(entry.name, entry.path) }) {
                                    Icon(Icons.Outlined.AttachFile, "Attach to chat", tint = c.accent)
                                }
                            }
                            IconButton(onClick = { onDelete(entry) }) {
                                Icon(Icons.Outlined.Delete, "Delete", tint = c.danger)
                            }
                        }
                    }
                }
            }
        }
    }

    var htmlPreviewTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    editingEntry?.let { entry ->
        val isHtml = entry.name.endsWith(".html", ignoreCase = true) || entry.name.endsWith(".htm", ignoreCase = true)
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            containerColor = c.surface,
            title = { Text(entry.name, fontWeight = FontWeight.Bold, color = c.textPrimary) },
            text = {
                OutlinedTextField(
                    value = editorText,
                    onValueChange = { editorText = it },
                    minLines = 8,
                    maxLines = 14,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onWriteFileText(entry.path, editorText)
                    editingEntry = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (isHtml) {
                        TextButton(onClick = { htmlPreviewTarget = entry.name to editorText }) {
                            Text("Preview")
                        }
                    }
                    TextButton(onClick = {
                        onAttachToChat(entry.name, entry.path)
                        editingEntry = null
                    }) { Text("Attach") }
                    TextButton(onClick = { editingEntry = null }) { Text("Close") }
                }
            }
        )
    }

    htmlPreviewTarget?.let { (name, html) ->
        HtmlPreviewDialog(title = name, htmlContent = html, onDismiss = { htmlPreviewTarget = null })
    }

    if (showNewFileDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Create Workspace File") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Filename (e.g. script.py)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateFile(name, "")
                    showNewFileDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFolderDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("Create Folder") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateFolder(name)
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun NotesMemoryCommandsTab(
    settings: com.localhf.chat.data.local.AppSettings,
    onAddNote: (String, String) -> Unit,
    onRemoveNote: (String) -> Unit,
    onSendNoteToChat: (String) -> Unit,
    onAddMemory: (String, String) -> Unit,
    onRemoveMemory: (String) -> Unit,
    onAddCommand: (String, String, String) -> Unit,
    onRemoveCommand: (String) -> Unit
) {
    val c = LocalPocketColors.current
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var memTitle by remember { mutableStateOf("") }
    var memBody by remember { mutableStateOf("") }
    var cmdName by remember { mutableStateOf("") }
    var cmdDesc by remember { mutableStateOf("") }
    var cmdTemplate by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section 1: Notes
        item {
            Surface(
                color = c.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, c.border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.BookmarkAdded, null, tint = c.accent)
                        Text("Notes & Scratchpad", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    }
                    OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = noteBody, onValueChange = { noteBody = it }, label = { Text("Note content") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onAddNote(noteTitle, noteBody)
                            noteTitle = ""; noteBody = ""
                        },
                        enabled = noteTitle.isNotBlank() || noteBody.isNotBlank()
                    ) { Text("Save Note") }

                    settings.notes.forEach { n ->
                        Surface(color = c.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(n.title, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                    Text(n.content, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onSendNoteToChat("${n.title}\n\n${n.content}") }) {
                                    Icon(Icons.AutoMirrored.Filled.Send, "Send to chat", tint = c.accent)
                                }
                                IconButton(onClick = { onRemoveNote(n.id) }) {
                                    Icon(Icons.Outlined.Delete, "Delete", tint = c.danger)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 2: Agent Memory
        item {
            Surface(
                color = c.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, c.border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Psychology, null, tint = c.accent)
                        Text("Agent Memory", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    }
                    Text(
                        "Saved memories are automatically shared with Local, Gemini, Codex, Claude & DeepSeek.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted
                    )
                    OutlinedTextField(value = memTitle, onValueChange = { memTitle = it }, label = { Text("Topic") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = memBody, onValueChange = { memBody = it }, label = { Text("Fact or preference") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onAddMemory(memTitle, memBody)
                            memTitle = ""; memBody = ""
                        },
                        enabled = memBody.isNotBlank()
                    ) { Text("Save Memory") }

                    settings.memories.forEach { m ->
                        Surface(color = c.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(m.title, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                                    Text(m.content, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                }
                                IconButton(onClick = { onRemoveMemory(m.id) }) {
                                    Icon(Icons.Outlined.Delete, "Delete", tint = c.danger)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Section 3: Custom Slash Commands
        item {
            Surface(
                color = c.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().border(1.dp, c.border, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Terminal, null, tint = c.accent)
                        Text("Custom Slash Commands", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                    }
                    OutlinedTextField(value = cmdName, onValueChange = { cmdName = it }, label = { Text("Command (e.g. review)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cmdDesc, onValueChange = { cmdDesc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cmdTemplate, onValueChange = { cmdTemplate = it }, label = { Text("Template (use \$INPUT)") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onAddCommand(cmdName, cmdDesc, cmdTemplate)
                            cmdName = ""; cmdDesc = ""; cmdTemplate = ""
                        },
                        enabled = cmdName.isNotBlank() && cmdTemplate.isNotBlank()
                    ) { Text("Add /Command") }

                    settings.customSlashCommands.forEach { cmd ->
                        Surface(color = c.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("/${cmd.command}", fontWeight = FontWeight.Bold, color = c.accent, fontFamily = FontFamily.Monospace)
                                    Text(cmd.description, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                                    Text(cmd.template, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = { onRemoveCommand(cmd.id) }) {
                                    Icon(Icons.Outlined.Delete, "Delete", tint = c.danger)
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
private fun LinuxInstallerDialog(
    installState: LinuxInstallState,
    logs: List<String>,
    onInstallMirror: (RootfsMirror) -> Unit,
    onInstallCustomUrl: (String) -> Unit,
    onPickLocalArchive: () -> Unit,
    onCancel: () -> Unit,
    onRemoveRootfs: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalPocketColors.current
    var customUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        title = { Text("Linux Environment Installer", fontWeight = FontWeight.Bold, color = c.textPrimary) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Download a Linux rootfs directly from GitHub, Hugging Face, Ubuntu Base, or import a local zip/tar.gz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary
                )

                when (installState) {
                    is LinuxInstallState.Downloading -> {
                        if (installState.percent >= 0) {
                            LinearProgressIndicator(
                                progress = { installState.percent / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(
                            "Downloading: ${HfModelUtils.formatBytes(installState.downloadedBytes)}" +
                                if (installState.totalBytes > 0) " / ${HfModelUtils.formatBytes(installState.totalBytes)}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent
                        )
                        OutlinedButton(onClick = onCancel) { Text("Cancel Download") }
                    }
                    is LinuxInstallState.Extracting -> {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text("${installState.message} (${installState.filesProcessed} entries)", style = MaterialTheme.typography.labelSmall, color = c.accent)
                    }
                    is LinuxInstallState.Installed -> {
                        Surface(color = c.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Installed (${installState.sizeLabel})", fontWeight = FontWeight.SemiBold, color = c.success)
                                TextButton(onClick = onRemoveRootfs) { Text("Remove", color = c.danger) }
                            }
                        }
                    }
                    is LinuxInstallState.Error -> {
                        Text(installState.message, style = MaterialTheme.typography.bodySmall, color = c.danger)
                    }
                    LinuxInstallState.Idle -> {}
                }

                RootfsMirror.entries.forEach { mirror ->
                    Surface(
                        color = c.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                            .clickable { onInstallMirror(mirror) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(mirror.label, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                            Text(mirror.subtitle, style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                        }
                    }
                }

                OutlinedButton(onClick = onPickLocalArchive, modifier = Modifier.fillMaxWidth()) {
                    Text("Import Local .zip / .tar.gz Archive")
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = customUrl,
                        onValueChange = { customUrl = it },
                        placeholder = { Text("Custom mirror URL…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = { onInstallCustomUrl(customUrl) }, enabled = customUrl.isNotBlank()) {
                        Text("Fetch")
                    }
                }

                if (logs.isNotEmpty()) {
                    Surface(color = c.codeBackground, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            logs.takeLast(8).joinToString("\n"),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = c.textSecondary,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun PrivateSpaceTab(
    isConfigured: Boolean,
    isUnlocked: Boolean,
    entries: List<PrivateVaultEntry>,
    onCreateVault: (String) -> Unit,
    onUnlockVault: (String) -> Unit,
    onLockVault: () -> Unit,
    onSaveEntry: (String, String, String) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onWipeVault: () -> Unit,
    onSendToChat: (PrivateVaultEntry) -> Unit
) {
    val c = LocalPocketColors.current
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var newTitle by remember { mutableStateOf("") }
    var newContent by remember { mutableStateOf("") }
    var showWipeConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (!isUnlocked) {
            Surface(
                color = c.surface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, c.border, RoundedCornerShape(16.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Lock, null, tint = c.accent)
                        Text(
                            if (isConfigured) "Private Space Locked" else "Create Encrypted Private Space",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = c.textPrimary
                        )
                    }
                    Text(
                        "Secrets, prompts, and keys inside Private Space are encrypted with AES-256-GCM + PBKDF2-SHA256.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textMuted
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it },
                        label = { Text(if (isConfigured) "Enter Vault PIN" else "Choose PIN (4+ chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val pin = pinInput
                                pinInput = ""
                                if (isConfigured) onUnlockVault(pin) else onCreateVault(pin)
                            },
                            enabled = pinInput.length >= 4
                        ) {
                            Icon(Icons.Outlined.LockOpen, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isConfigured) "Unlock Vault" else "Create & Unlock")
                        }
                        if (isConfigured) {
                            OutlinedButton(onClick = { showWipeConfirm = true }) {
                                Text("Reset / Wipe", color = c.danger)
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Security, null, tint = c.success, modifier = Modifier.size(18.dp))
                    Text("Unlocked (${entries.size} secrets)", fontWeight = FontWeight.Bold, color = c.textPrimary)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onLockVault) { Text("Lock") }
                    TextButton(onClick = { showWipeConfirm = true }) { Text("Wipe", color = c.danger) }
                }
            }

            OutlinedTextField(
                value = newTitle,
                onValueChange = { newTitle = it },
                label = { Text("Secret Title (e.g. Prompt / Key / Note)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newContent,
                onValueChange = { newContent = it },
                label = { Text("Encrypted Content") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    onSaveEntry(newTitle, newContent, "Secret")
                    newTitle = ""
                    newContent = ""
                },
                enabled = newContent.isNotBlank()
            ) {
                Text("Save to Private Space")
            }

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries, key = { it.id }) { item ->
                    Surface(
                        color = c.surface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.title, fontWeight = FontWeight.Bold, color = c.textPrimary)
                            Text(item.content, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText(item.title, item.content))
                                    Toast.makeText(context, "Copied secret", Toast.LENGTH_SHORT).show()
                                }) { Text("Copy") }
                                TextButton(onClick = { onSendToChat(item) }) { Text("Send to Chat") }
                                TextButton(onClick = { onDeleteEntry(item.id) }) { Text("Delete", color = c.danger) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Wipe Private Space?") },
            text = { Text("All encrypted vault entries will be permanently deleted.") },
            confirmButton = {
                Button(
                    onClick = {
                        onWipeVault()
                        showWipeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.danger)
                ) { Text("Wipe Vault") }
            },
            dismissButton = { TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun GitHubTab(
    savedToken: String,
    userProfile: GitHubUserProfile?,
    inspectedRepo: GitHubRepoInfo?,
    userRepos: List<GitHubRepoInfo>,
    isBusy: Boolean,
    onSaveToken: (String) -> Unit,
    onInspectRepo: (String) -> Unit,
    onCloneRepo: (String, String?) -> Unit,
    onLoadMyRepos: () -> Unit,
    onDisconnect: () -> Unit
) {
    val c = LocalPocketColors.current
    var repoInput by remember { mutableStateOf("") }
    var tokenInput by remember(savedToken) { mutableStateOf(savedToken) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("GitHub Repo Browser & Cloner", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
            Text(
                "Inspect repos and extract source archives straight into your Workspace Projects folder (works without external git).",
                style = MaterialTheme.typography.bodySmall,
                color = c.textMuted
            )
        }

        item {
            OutlinedTextField(
                value = repoInput,
                onValueChange = { repoInput = it },
                label = { Text("owner/repo or https://github.com/...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onInspectRepo(repoInput) }, enabled = repoInput.isNotBlank() && !isBusy) {
                    Icon(Icons.Outlined.Code, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Inspect")
                }
                OutlinedButton(onClick = { onCloneRepo(repoInput, null) }, enabled = repoInput.isNotBlank() && !isBusy) {
                    Icon(Icons.Outlined.CloudDownload, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clone into Workspace")
                }
            }
        }

        if (isBusy) {
            item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
        }

        inspectedRepo?.let { info ->
            item {
                Surface(
                    color = c.surface,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, c.border, RoundedCornerShape(14.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(info.fullName, fontWeight = FontWeight.Bold, color = c.textPrimary)
                        info.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = c.textSecondary) }
                        Text(
                            "★ ${info.stars} • ${info.language ?: "Mixed"} • branch: ${info.defaultBranch}${if (info.isPrivate) " • Private" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(onClick = { onCloneRepo(info.fullName, info.defaultBranch) }, enabled = !isBusy) {
                            Text("Download Archive into Files/Projects")
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            userProfile?.let { prof ->
                Surface(
                    color = c.surface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, c.accent.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${prof.name ?: prof.login} (@${prof.login})",
                                fontWeight = FontWeight.Bold,
                                color = c.textPrimary
                            )
                            TextButton(onClick = onDisconnect) { Text("Disconnect", color = c.danger) }
                        }
                        prof.bio?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                        Text(
                            text = "${prof.publicRepos} repos • ${prof.followers} followers • ${prof.following} following",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.accent
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            OutlinedTextField(
                value = tokenInput,
                onValueChange = { tokenInput = it },
                label = { Text("GitHub Personal Access Token (Profile & Private Repos)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onSaveToken(tokenInput) }) { Text("Save Token") }
                Button(onClick = onLoadMyRepos, enabled = savedToken.isNotBlank() && !isBusy) {
                    Text(if (userProfile == null) "Connect Profile & Repos" else "Refresh Profile")
                }
            }
            val ctx = LocalContext.current
            TextButton(onClick = {
                runCatching {
                    ctx.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(GitHubManager.CREATE_TOKEN_URL))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }) {
                Text("1-Tap Generate Token on GitHub →")
            }
        }

        items(userRepos, key = { it.fullName }) { repo ->
            Surface(
                color = c.surface,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, c.border, RoundedCornerShape(12.dp))
                    .clickable {
                        repoInput = repo.fullName
                        onInspectRepo(repo.fullName)
                    }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(repo.fullName, fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                        Text(repo.language ?: "Repo", style = MaterialTheme.typography.labelSmall, color = c.textMuted)
                    }
                    TextButton(onClick = { onCloneRepo(repo.fullName, repo.defaultBranch) }, enabled = !isBusy) {
                        Text("Clone")
                    }
                }
            }
        }
    }
}

@Composable
private fun CliRunnersTab(
    terminalMode: DeviceAccessMode,
    detectedBinaries: Map<CliToolKind, Boolean>,
    cliLog: String,
    isBusy: Boolean,
    onDetect: () -> Unit,
    onRunCli: (CliToolKind, String) -> Unit,
    onInstallCli: (CliToolKind) -> Unit,
    onClearLog: () -> Unit
) {
    val c = LocalPocketColors.current
    var selectedTool by remember { mutableStateOf(CliToolKind.AGY) }
    var argsInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { onDetect() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("AntiGravity & CLI Agents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Text("Target: ${terminalMode.label}", style = MaterialTheme.typography.labelSmall, color = c.accent)
            }
            OutlinedButton(onClick = onDetect, enabled = !isBusy) {
                Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Scan")
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CliToolKind.entries.forEach { tool ->
                val installed = detectedBinaries[tool] == true
                FilterChip(
                    selected = selectedTool == tool,
                    onClick = { selectedTool = tool },
                    label = {
                        Text(
                            "${tool.binaryName}${if (installed) " ✓" else ""}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }
        }

        Surface(
            color = c.surface,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(selectedTool.title, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Text(
                    if (detectedBinaries[selectedTool] == true) "Installed in ${terminalMode.label} PATH"
                    else "Not detected yet. Tap Install (uses npm/rootfs) or run custom args.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textMuted
                )
                OutlinedTextField(
                    value = argsInput,
                    onValueChange = { argsInput = it },
                    label = { Text("Arguments (blank runs `${selectedTool.sampleCommand}`)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onRunCli(selectedTool, argsInput) },
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Outlined.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Run ${selectedTool.binaryName}")
                    }
                    OutlinedButton(
                        onClick = { onInstallCli(selectedTool) },
                        enabled = !isBusy
                    ) { Text("Install") }
                    TextButton(onClick = onClearLog) { Text("Clear") }
                }
            }
        }

        if (isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        Surface(
            color = c.codeBackground,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(1.dp, c.border, RoundedCornerShape(14.dp))
        ) {
            SelectionContainer {
                Text(
                    text = cliLog.ifBlank { "CLI output for agy / opencode / claude / codex will appear here…" },
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textPrimary,
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            }
        }
    }
}
