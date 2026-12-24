package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.NeonNotifications
import com.example.data.UiState
import com.example.data.normalizeUsername
import com.example.data.validateUsername
import com.example.ui.NeonChatViewModel
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.NeonIcons
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LightIceTint
import com.example.ui.theme.LogoutSoftBg
import com.example.ui.theme.OnlineGreen
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: NeonChatViewModel,
    darkThemeEnabled: Boolean,
    onSignOut: () -> Unit,
    onBack: () -> Unit = {},
    onOpenAdmin: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val myProfileState by viewModel.myProfileState.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnosticsState.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()

    val profile = (myProfileState as? UiState.Success)?.data
    var showEditDialog by remember { mutableStateOf(false) }
    var showSecurityDialog by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showChatSettingsDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var isRefreshingProfile by remember { mutableStateOf(false) }
    var notifGranted by remember { mutableStateOf(NeonNotifications.hasNotificationPermission(context)) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted -> notifGranted = granted }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val safeName = profile?.displayName.orEmpty().ifBlank {
                viewModel.initialDisplayName.ifBlank {
                    viewModel.currentUserEmail.substringBefore("@").ifBlank { "Neon User" }
                }
            }
            val safeUsername = profile?.username.orEmpty().ifBlank {
                "user_${viewModel.currentUserId.take(6).lowercase()}"
            }
            viewModel.saveProfile(
                displayName = safeName,
                rawUsername = safeUsername,
                bio = profile?.bio.orEmpty(),
                avatarUri = uri,
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (darkThemeEnabled) MaterialTheme.colorScheme.background else Color(0xFFF4F6F9),
        topBar = {
            CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                    containerColor = if (darkThemeEnabled) MaterialTheme.colorScheme.surface else Color(0xFFF4F6F9),
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                    }
                },
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) },
            )
        },
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = isRefreshingProfile,
            onRefresh = {
                if (isRefreshingProfile) return@PullToRefreshBox
                isRefreshingProfile = true
                viewModel.refreshMyProfile {
                    isRefreshingProfile = false
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("settings_pull_to_refresh"),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 112.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
            if (uploadProgress != null) {
                item(key = "upload_bar") {
                    Column {
                        LinearProgressIndicator(color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth())
                        Text(uploadProgress.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Horizontal Profile Card matching user screenshot (zero hardcoded sample names)
            item(key = "profile_header") {
                val isDark = darkThemeEnabled
                val cardBg = if (isDark) MaterialTheme.colorScheme.surfaceContainer else Color.White
                val pillBg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF3F4F6)
                val resolvedName = profile?.displayName?.trim().orEmpty().ifBlank { "Add Name" }
                val resolvedHandle = profile?.username?.trim().orEmpty().let {
                    if (it.isBlank()) "Set Username" else "@$it"
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    shadowElevation = if (isDark) 0.dp else 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = resolvedName,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                                if (profile?.verified == true) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    BlueTickBadge(size = 18.dp)
                                }
                            }
                            Text(
                                text = resolvedHandle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (profile?.username.isNullOrBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (profile?.username.isNullOrBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                modifier = Modifier
                                    .clickable { showEditDialog = true }
                                    .testTag("settings_set_username_text"),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = pillBg,
                                modifier = Modifier
                                    .clickable { showEditDialog = true }
                                    .testTag("settings_view_profile_button"),
                            ) {
                                Text(
                                    text = "View profile",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isDark) MaterialTheme.colorScheme.onSurface else Color(0xFF1F2937),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clickable {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("settings_avatar_picker"),
                            contentAlignment = Alignment.Center,
                        ) {
                            LiveUserAvatar(
                                db = viewModel.repository.db,
                                profile = profile,
                                fallbackName = viewModel.initialDisplayName.ifBlank { resolvedName.takeIf { it != "Add Name" }.orEmpty() },
                                size = 74.dp,
                                viewerUid = viewModel.currentUserId,
                                isAdminViewer = false,
                                modifier = Modifier.clip(CircleShape),
                            )
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(25.dp)
                                    .border(1.dp, Color(0xFFE5E7EB), CircleShape),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Filled.CameraAlt,
                                        contentDescription = "Change profile photo",
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Group 1: Profile / Privacy / Security
            item(key = "group_account") {
                SettingGroupCard {
                    SettingRow(
                        icon = Icons.Filled.Person,
                        title = "Profile Settings",
                        onClick = { showEditDialog = true },
                        tag = "edit_profile_button",
                    )
                    GroupDivider()
                    SettingRow(
                        icon = Icons.Filled.Lock,
                        title = "Privacy",
                        onClick = onOpenPrivacy,
                        tag = "settings_privacy_button",
                    )
                    GroupDivider()
                    SettingRow(
                        icon = NeonIcons.AdminShield,
                        title = "Security",
                        onClick = { showSecurityDialog = true },
                    )
                }
            }

            // Group 2: Notifications / Chat Settings / Appearance
            item(key = "group_prefs") {
                SettingGroupCard {
                    SettingRow(
                        icon = Icons.Filled.Notifications,
                        title = "Notifications",
                        onClick = { showNotificationsDialog = true },
                    )
                    GroupDivider()
                    SettingRow(
                        icon = Icons.Filled.ChatBubbleOutline,
                        title = "Chat Settings",
                        onClick = { showChatSettingsDialog = true },
                    )
                    GroupDivider()
                    SettingRow(
                        icon = Icons.Filled.Palette,
                        title = "Appearance",
                        onClick = { showAppearanceDialog = true },
                    )
                }
            }

            // Group 3: Admin (if sole admin) / About / Help & Support
            item(key = "group_info") {
                SettingGroupCard {
                    if (viewModel.isAdmin) {
                        SettingRow(
                            icon = NeonIcons.AdminShieldFilled,
                            title = "Admin Panel",
                            onClick = onOpenAdmin,
                            tag = "settings_admin_button",
                        )
                        GroupDivider()
                    }
                    SettingRow(
                        icon = Icons.Filled.Info,
                        title = "About NeonChat",
                        onClick = { showAboutDialog = true },
                    )
                    GroupDivider()
                    SettingRow(
                        icon = Icons.AutoMirrored.Filled.HelpOutline,
                        title = "Help & Support",
                        onClick = { showHelpDialog = true },
                    )
                }
            }

            // Clean white Log Out card matching user screenshot
            item(key = "logout_button") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (darkThemeEnabled) MaterialTheme.colorScheme.surfaceContainer else Color.White,
                    shadowElevation = if (darkThemeEnabled) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSignOut)
                        .testTag("settings_logout_button"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 15.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = DangerRed,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Log Out",
                            color = DangerRed,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
            }
        }
        }
    }

    // 1. Edit Profile Dialog
    if (showEditDialog && profile != null) {
        var name by remember(showEditDialog, profile.id, profile.profileVersion, profile.displayName) { mutableStateOf(profile.displayName) }
        var username by remember(showEditDialog, profile.id, profile.profileVersion, profile.username) { mutableStateOf(profile.username) }
        var bio by remember(showEditDialog, profile.id, profile.profileVersion, profile.bio) { mutableStateOf(profile.bio) }
        var usernameErr by remember { mutableStateOf<String?>(null) }
        var usernameWarn by remember { mutableStateOf<String?>(null) }
        var checking by remember { mutableStateOf(false) }
        var available by remember { mutableStateOf<Boolean?>(true) }
        var savingEdit by remember { mutableStateOf(false) }
        var editSaveError by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(username) {
            val clean = normalizeUsername(username)
            if (clean != username) { username = clean; return@LaunchedEffect }
            if (clean == profile.usernameLower) {
                usernameErr = null; usernameWarn = null; available = true; checking = false; return@LaunchedEffect
            }
            val err = validateUsername(clean)
            if (err != null) { usernameErr = err; usernameWarn = null; available = false; checking = false; return@LaunchedEffect }
            usernameErr = null; usernameWarn = null; checking = true
            delay(300)
            val free = viewModel.repository.checkUsernameAvailable(clean, viewModel.currentUserId).getOrNull()
            checking = false; available = free
            if (free == false) usernameErr = "@$clean is already taken."
            else if (free == null) usernameWarn = "Tap Save to verify availability live."
        }

        AlertDialog(
            onDismissRequest = { if (!savingEdit) showEditDialog = false },
            title = { Text("Profile Settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(60); editSaveError = null },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("edit_name_input"),
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = normalizeUsername(it); editSaveError = null },
                        label = { Text("@username") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.AlternateEmail, contentDescription = null) },
                        trailingIcon = {
                            if (checking) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            else if (available == true && usernameErr == null) Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = OnlineGreen)
                        },
                        isError = usernameErr != null,
                        supportingText = {
                            when {
                                usernameErr != null -> Text(usernameErr.orEmpty(), color = DangerRed)
                                usernameWarn != null -> Text(usernameWarn.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("edit_username_input"),
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { bio = it.take(160); editSaveError = null },
                        label = { Text("Bio") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (!editSaveError.isNullOrBlank()) {
                        Text(
                            text = editSaveError.orEmpty(),
                            color = DangerRed,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && validateUsername(username) == null && usernameErr == null && !savingEdit,
                    onClick = {
                        savingEdit = true
                        editSaveError = null
                        viewModel.saveProfile(
                            displayName = name,
                            rawUsername = username,
                            bio = bio,
                            onSuccess = {
                                savingEdit = false
                                editSaveError = null
                                showEditDialog = false
                            },
                            onError = { errMsg ->
                                savingEdit = false
                                editSaveError = errMsg
                            },
                        )
                    },
                    modifier = Modifier.testTag("edit_profile_save_button"),
                ) {
                    if (savingEdit) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text("Save")
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !savingEdit, onClick = { showEditDialog = false }) { Text("Cancel") }
            },
        )
    }

    // 3. Security & Diagnostics Dialog
    if (showSecurityDialog) {
        val syncTime = remember(diagnostics.lastSyncTimeMs) {
            if (diagnostics.lastSyncTimeMs > 0L) SimpleDateFormat("h:mm:ss a", Locale.getDefault()).format(Date(diagnostics.lastSyncTimeMs))
            else "Never"
        }
        AlertDialog(
            onDismissRequest = { showSecurityDialog = false },
            title = { Text("Security & Connection Status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DiagRow("Google", "${diagnostics.googleEmail} ${if (diagnostics.emailVerified) "(Verified)" else "(Unverified)"}")
                    DiagRow("Role", if (viewModel.isAdmin) "Admin" else "User")
                    DiagRow("Network", diagnostics.connectionState.name)
                    DiagRow("Project", diagnostics.projectId)
                    DiagRow("Database", diagnostics.databaseId.take(22) + "…")
                    DiagRow("FCM", diagnostics.fcmStatus)
                    DiagRow("Media", if (diagnostics.cloudinaryConfigured) "Cloudinary + Firestore" else "Compressed WebP")
                    DiagRow("Last Sync", syncTime)
                    TextButton(onClick = { viewModel.registerFcmToken() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Refresh FCM Token")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSecurityDialog = false }) { Text("Close") } },
        )
    }

    // 4. Notifications Dialog
    if (showNotificationsDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationsDialog = false },
            title = { Text("Notifications") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Message Alerts", style = MaterialTheme.typography.titleSmall)
                            Text(if (notifGranted) "Permission granted" else "Permission needed", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = profile?.notificationsEnabled != false,
                            onCheckedChange = { viewModel.togglePreference("notificationsEnabled", it) },
                        )
                    }
                    if (!notifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Button(onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Allow Notifications")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showNotificationsDialog = false }) { Text("Done") } },
        )
    }

    // 5. Chat Settings (Battery guide)
    if (showChatSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showChatSettingsDialog = false },
            title = { Text("Chat Settings & Reliability") },
            text = {
                Text(
                    "Messages sync in real time with offline caching enabled. On Oppo, Vivo, Realme, Redmi, and Samsung phones, set Battery to \"Unrestricted\" so instant alerts stay active."
                )
            },
            confirmButton = {
                Button(onClick = {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    runCatching { context.startActivity(intent) }
                    showChatSettingsDialog = false
                }) { Text("App Settings") }
            },
            dismissButton = { TextButton(onClick = { showChatSettingsDialog = false }) { Text("Close") } },
        )
    }

    // 6. Appearance Dialog (Sky Light vs Dark Neon)
    if (showAppearanceDialog) {
        AlertDialog(
            onDismissRequest = { showAppearanceDialog = false },
            title = { Text("Appearance") },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Neon Mode", style = MaterialTheme.typography.titleSmall)
                        Text("Switch between Sky Light & Dark Neon.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = darkThemeEnabled,
                        onCheckedChange = { viewModel.togglePreference("darkModeEnabled", it) },
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAppearanceDialog = false }) { Text("Done") } },
        )
    }

    // 7. About Dialog
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Created by Bugti",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = if (darkThemeEnabled) Color.White else Color.Black,
                        modifier = Modifier.testTag("about_created_by_top"),
                    )
                    Text("About NeonChat")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("NeonChat v${diagnostics.appVersion} (${diagnostics.packageName})\nReal-time messaging, live profiles & 24h stories — Fly Higher Together.")
                    Text(
                        text = "This app is created by Bugti.",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = if (darkThemeEnabled) Color.White else Color.Black,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showAboutDialog = false }) { Text("Close") } },
        )
    }

    // 8. Help & Support Dialog (Submit feedback directly to Admin/Moderator Inbox)
    if (showHelpDialog) {
        var subject by remember { mutableStateOf("") }
        var details by remember { mutableStateOf("") }
        var isSending by remember { mutableStateOf(false) }
        val canSend = !isSending && subject.trim().isNotEmpty() && details.trim().isNotEmpty()
        AlertDialog(
            onDismissRequest = { if (!isSending) showHelpDialog = false },
            title = { Text("Help & Support") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Send feedback or a report directly to the NeonChat administrator.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it.take(120) },
                        label = { Text("Subject") },
                        singleLine = true,
                        enabled = !isSending,
                        modifier = Modifier.fillMaxWidth().testTag("help_support_subject"),
                    )
                    OutlinedTextField(
                        value = details,
                        onValueChange = { details = it.take(800) },
                        label = { Text("Details") },
                        maxLines = 4,
                        enabled = !isSending,
                        modifier = Modifier.fillMaxWidth().testTag("help_support_details"),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = canSend,
                    modifier = Modifier.testTag("help_support_send"),
                    onClick = {
                        val cleanSubject = subject.trim()
                        val cleanDetails = details.trim()
                        if (cleanSubject.isEmpty() || cleanDetails.isEmpty()) return@Button
                        isSending = true
                        viewModel.submitReport(
                            category = "FEEDBACK",
                            subject = cleanSubject,
                            details = cleanDetails,
                            onDone = {
                                isSending = false
                                showHelpDialog = false
                            },
                            onError = {
                                isSending = false
                            },
                        )
                    },
                ) { Text(if (isSending) "Sending…" else "Send") }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSending,
                    onClick = { showHelpDialog = false },
                ) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SettingGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(vertical = 2.dp)) {
            content()
        }
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    tag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
    }
}
