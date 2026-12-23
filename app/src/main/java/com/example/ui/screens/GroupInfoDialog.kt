package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ChatThread
import com.example.data.UserProfile
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.VersionedRemoteImage
import com.example.ui.theme.DangerRed
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun GroupAvatarBadge(
    db: FirebaseFirestore,
    thread: ChatThread,
    title: String,
    size: Dp = 54.dp,
    modifier: Modifier = Modifier,
) {
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(Color(0xFF005EFF), Color(0xFF00B3FF)),
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.Groups,
                contentDescription = "$title group",
                tint = Color.White,
                modifier = Modifier.size(size * 0.56f),
            )
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (thread.groupAvatarUrl.isNotBlank() || thread.groupAvatarMediaPath.isNotBlank()) {
            VersionedRemoteImage(
                db = db,
                imageUrl = thread.groupAvatarUrl,
                mediaDocPath = thread.groupAvatarMediaPath,
                mediaVersion = thread.groupAvatarMediaVersion,
                updatedAtMillis = if (thread.groupAvatarMediaVersion > 0L) 0L else (thread.updatedAt?.toDate()?.time ?: 0L),
                contentDescription = "$title photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
                fallback = fallback,
            )
        } else {
            fallback()
        }
    }
}

@Composable
fun GroupInfoSheetDialog(
    db: FirebaseFirestore,
    chat: ChatThread,
    currentUserId: String,
    liveProfiles: Map<String, UserProfile>,
    allUsers: List<UserProfile>,
    onUpdateInfo: (groupName: String?, disappearingSeconds: Long?, avatarUri: Uri?) -> Unit,
    onUpdatePermissions: (editInfo: Boolean, sendMessages: Boolean, addMembers: Boolean, disappearingSeconds: Long) -> Unit,
    onAddMembers: (List<String>) -> Unit,
    onLeaveGroup: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isGroupAdmin = chat.isAdmin(currentUserId)
    val canEditInfo = isGroupAdmin || chat.allowMembersEditInfo
    val canAddMembers = isGroupAdmin || chat.allowMembersAddMembers
    val title = chat.resolvedTitle(liveProfiles, currentUserId)

    var showEditNameDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var showAddMembersDialog by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUpdateInfo(null, null, uri)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("group_info_back"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Group info",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    item(key = "group_header") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (canEditInfo) {
                                            Modifier.clickable {
                                                avatarPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag("group_info_avatar"),
                            ) {
                                GroupAvatarBadge(
                                    db = db,
                                    thread = chat,
                                    title = title,
                                    size = 92.dp,
                                )
                                if (canEditInfo) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.AddAPhoto,
                                            contentDescription = "Change group photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (canEditInfo) {
                                    IconButton(
                                        onClick = { showEditNameDialog = true },
                                        modifier = Modifier.testTag("group_info_edit_name"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit group name",
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "Group · ${chat.participantIds.size} members",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item(key = "group_settings_divider_1") {
                        HorizontalDivider(thickness = 0.7.dp)
                    }

                    item(key = "group_disappearing_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clickable(enabled = canEditInfo) { showDisappearingDialog = true }
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Schedule,
                                contentDescription = "Disappearing messages",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Disappearing messages", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = disappearingDurationLabel(chat.disappearingSeconds),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item(key = "group_permissions_row") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clickable(enabled = isGroupAdmin) { showPermissionsDialog = true }
                                .padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Settings,
                                contentDescription = "Group permissions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Group permissions", style = MaterialTheme.typography.bodyLarge)
                                val summary = buildList {
                                    if (!chat.allowMembersSendMessages) add("Admins-only messages")
                                    if (!chat.allowMembersEditInfo) add("Admins-only edits")
                                    if (!chat.allowMembersAddMembers) add("Admins-only invites")
                                }.joinToString(" · ").ifBlank { "All members allowed" }
                                Text(
                                    text = if (isGroupAdmin) summary else "$summary (Admin only)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    item(key = "group_settings_divider_2") {
                        HorizontalDivider(thickness = 0.7.dp)
                    }

                    item(key = "group_members_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "${chat.participantIds.size} members",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            if (canAddMembers) {
                                TextButton(
                                    onClick = { showAddMembersDialog = true },
                                    modifier = Modifier.testTag("group_info_add_members"),
                                ) {
                                    Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add")
                                }
                            }
                        }
                    }

                    items(chat.participantIds, key = { "gm_$it" }) { memberUid ->
                        val profile = liveProfiles[memberUid] ?: allUsers.firstOrNull { it.resolvedUid == memberUid }
                        val isMe = memberUid == currentUserId
                        val isMemberAdmin = chat.isAdmin(memberUid)
                        val name = if (isMe) {
                            "You"
                        } else {
                            profile?.displayName?.ifBlank { "@${profile.username}" } ?: "NeonChat Member"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiveUserAvatar(
                                db = db,
                                profile = profile,
                                fallbackName = name,
                                size = 44.dp,
                                showOnlineDot = false,
                                viewerUid = currentUserId,
                                isAdminViewer = false,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val sub = profile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }.orEmpty()
                                if (sub.isNotBlank()) {
                                    Text(
                                        text = sub,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (isMemberAdmin) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "Group Admin",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }

                    if (chat.participantIds.size > 1) {
                        item(key = "leave_group_divider") {
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 0.7.dp)
                        }
                        item(key = "leave_group_button") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 54.dp)
                                    .clickable { showLeaveConfirm = true }
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                                    .testTag("group_info_leave_button"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                    contentDescription = "Leave group",
                                    tint = DangerRed,
                                )
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    text = "Leave group",
                                    color = DangerRed,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditNameDialog) {
        var nameInput by remember(chat.groupName) { mutableStateOf(chat.groupName) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text("Enter group name") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it.take(80) },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateInfo(nameInput.trim(), null, null)
                    showEditNameDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showDisappearingDialog) {
        DisappearingMessagesDialog(
            selectedSeconds = chat.disappearingSeconds,
            onSelect = { secs ->
                onUpdateInfo(null, secs, null)
                showDisappearingDialog = false
            },
            onDismiss = { showDisappearingDialog = false },
        )
    }

    if (showPermissionsDialog) {
        GroupPermissionsDialog(
            allowMembersEditInfo = chat.allowMembersEditInfo,
            allowMembersSendMessages = chat.allowMembersSendMessages,
            allowMembersAddMembers = chat.allowMembersAddMembers,
            onSave = { editInfo, sendMsgs, addMembers ->
                onUpdatePermissions(editInfo, sendMsgs, addMembers, chat.disappearingSeconds)
                showPermissionsDialog = false
            },
            onDismiss = { showPermissionsDialog = false },
        )
    }

    if (showAddMembersDialog) {
        val candidates = remember(allUsers, chat.participantIds) {
            allUsers.filter { it.resolvedUid !in chat.participantIds }
        }
        var picked by remember { mutableStateOf<Set<String>>(emptySet()) }
        AlertDialog(
            onDismissRequest = { showAddMembersDialog = false },
            title = { Text("Add members") },
            text = {
                if (candidates.isEmpty()) {
                    Text("All available users are already in this group.")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(candidates, key = { "add_cand_${it.resolvedUid}" }) { user ->
                            val uid = user.resolvedUid
                            val checked = uid in picked
                            val label = user.displayName.ifBlank { "@${user.username}" }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        picked = if (checked) picked - uid else picked + uid
                                    }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                LiveUserAvatar(
                                    db = db,
                                    profile = user,
                                    fallbackName = label,
                                    size = 38.dp,
                                    viewerUid = currentUserId,
                                    isAdminViewer = false,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        picked = if (checked) picked - uid else picked + uid
                                    },
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = picked.isNotEmpty(),
                    onClick = {
                        onAddMembers(picked.toList())
                        showAddMembersDialog = false
                    },
                ) {
                    Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add (${picked.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMembersDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave \"$title\"?") },
            text = { Text("You will stop receiving messages from this group unless someone adds you back.") },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveConfirm = false
                    onLeaveGroup()
                    onDismiss()
                }) {
                    Text("Leave", color = DangerRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
