package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.ChatThread
import com.example.data.UserProfile
import com.example.ui.components.LiveUserAvatar
import com.google.firebase.firestore.FirebaseFirestore

private val GROUP_NAME_EMOJIS = listOf("😊", "🎉", "🔥", "❤️", "😂", "👥", "💬", "🚀", "⭐", "🏠")

internal fun disappearingDurationLabel(seconds: Long): String = when (seconds) {
    86_400L -> "24 hours"
    604_800L -> "7 days"
    7_776_000L -> "90 days"
    else -> "Off"
}

@Composable
fun NewGroupFlowDialog(
    db: FirebaseFirestore,
    currentUserId: String,
    allUsers: List<UserProfile>,
    existingGroups: List<ChatThread>,
    liveProfiles: Map<String, UserProfile>,
    onOpenExistingGroup: (String) -> Unit,
    onCreateGroup: (
        groupName: String,
        memberUids: List<String>,
        avatarUri: Uri?,
        disappearingSeconds: Long,
        allowMembersEditInfo: Boolean,
        allowMembersSendMessages: Boolean,
        allowMembersAddMembers: Boolean,
        onError: (String) -> Unit,
        onCreated: (String) -> Unit,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }
    var numericKeyboard by remember { mutableStateOf(false) }
    var selectedMemberUids by remember { mutableStateOf<List<String>>(emptyList()) }
    var selectionHint by remember { mutableStateOf<String?>(null) }

    var groupName by remember { mutableStateOf("") }
    var groupAvatarUri by remember { mutableStateOf<Uri?>(null) }
    var disappearingSeconds by remember { mutableLongStateOf(0L) }
    var allowMembersEditInfo by remember { mutableStateOf(true) }
    var allowMembersSendMessages by remember { mutableStateOf(true) }
    var allowMembersAddMembers by remember { mutableStateOf(true) }
    var showEmojiStrip by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }
    var isCreating by remember { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) groupAvatarUri = uri
    }

    val selectedProfiles = remember(selectedMemberUids, allUsers, liveProfiles) {
        val userMap = allUsers.associateBy { it.resolvedUid }
        selectedMemberUids.mapNotNull { uid -> liveProfiles[uid] ?: userMap[uid] }
    }

    Dialog(
        onDismissRequest = {
            if (!isCreating) onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BackHandler {
            if (isCreating) return@BackHandler
            if (step == 2) step = 1 else onDismiss()
        }

        val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
        val surfaceBg = if (isDark) MaterialTheme.colorScheme.background else Color.White
        val fabContainer = if (isDark) MaterialTheme.colorScheme.primary else Color(0xFF1A1C1E)
        val fabContent = if (isDark) MaterialTheme.colorScheme.onPrimary else Color.White

        Surface(
            color = surfaceBg,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            if (step == 1) {
                MemberPickerStep(
                    db = db,
                    currentUserId = currentUserId,
                    searchQuery = searchQuery,
                    onSearchQueryChange = {
                        searchQuery = it
                        selectionHint = null
                    },
                    numericKeyboard = numericKeyboard,
                    onToggleNumericKeyboard = { numericKeyboard = !numericKeyboard },
                    allUsers = allUsers,
                    existingGroups = existingGroups,
                    liveProfiles = liveProfiles,
                    selectedMemberUids = selectedMemberUids,
                    selectedProfiles = selectedProfiles,
                    selectionHint = selectionHint,
                    fabContainer = fabContainer,
                    fabContent = fabContent,
                    isDark = isDark,
                    onToggleMember = { uid ->
                        selectionHint = null
                        selectedMemberUids = if (uid in selectedMemberUids) {
                            selectedMemberUids - uid
                        } else {
                            (selectedMemberUids + uid).take(49)
                        }
                    },
                    onOpenExistingGroup = { chatId ->
                        onDismiss()
                        onOpenExistingGroup(chatId)
                    },
                    onNext = {
                        if (selectedMemberUids.isEmpty()) {
                            selectionHint = "Select at least 1 member to create a group."
                        } else {
                            createError = null
                            step = 2
                        }
                    },
                    onBack = onDismiss,
                )
            } else {
                NewGroupSetupStep(
                    db = db,
                    groupName = groupName,
                    onGroupNameChange = {
                        groupName = it.take(80)
                        createError = null
                    },
                    groupAvatarUri = groupAvatarUri,
                    onPickAvatar = {
                        avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    showEmojiStrip = showEmojiStrip,
                    onToggleEmojiStrip = { showEmojiStrip = !showEmojiStrip },
                    disappearingSeconds = disappearingSeconds,
                    onOpenDisappearing = { showDisappearingDialog = true },
                    allowMembersEditInfo = allowMembersEditInfo,
                    allowMembersSendMessages = allowMembersSendMessages,
                    allowMembersAddMembers = allowMembersAddMembers,
                    onOpenPermissions = { showPermissionsDialog = true },
                    selectedProfiles = selectedProfiles,
                    isCreating = isCreating,
                    createError = createError,
                    fabContainer = fabContainer,
                    fabContent = fabContent,
                    isDark = isDark,
                    onBack = { if (!isCreating) step = 1 },
                    onConfirmCreate = {
                        if (isCreating) return@NewGroupSetupStep
                        isCreating = true
                        createError = null
                        onCreateGroup(
                            groupName,
                            selectedMemberUids,
                            groupAvatarUri,
                            disappearingSeconds,
                            allowMembersEditInfo,
                            allowMembersSendMessages,
                            allowMembersAddMembers,
                            { err ->
                                isCreating = false
                                createError = err
                            },
                            { _ ->
                                isCreating = false
                                onDismiss()
                            },
                        )
                    },
                )
            }
        }
    }

    if (showDisappearingDialog) {
        DisappearingMessagesDialog(
            selectedSeconds = disappearingSeconds,
            onSelect = { secs ->
                disappearingSeconds = secs
                showDisappearingDialog = false
            },
            onDismiss = { showDisappearingDialog = false },
        )
    }

    if (showPermissionsDialog) {
        GroupPermissionsDialog(
            allowMembersEditInfo = allowMembersEditInfo,
            allowMembersSendMessages = allowMembersSendMessages,
            allowMembersAddMembers = allowMembersAddMembers,
            onSave = { editInfo, sendMsgs, addMembers ->
                allowMembersEditInfo = editInfo
                allowMembersSendMessages = sendMsgs
                allowMembersAddMembers = addMembers
                showPermissionsDialog = false
            },
            onDismiss = { showPermissionsDialog = false },
        )
    }
}

@Composable
private fun MemberPickerStep(
    db: FirebaseFirestore,
    currentUserId: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    numericKeyboard: Boolean,
    onToggleNumericKeyboard: () -> Unit,
    allUsers: List<UserProfile>,
    existingGroups: List<ChatThread>,
    liveProfiles: Map<String, UserProfile>,
    selectedMemberUids: List<String>,
    selectedProfiles: List<UserProfile>,
    selectionHint: String?,
    fabContainer: Color,
    fabContent: Color,
    isDark: Boolean,
    onToggleMember: (String) -> Unit,
    onOpenExistingGroup: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
) {
    val searchFocusRequester = remember { FocusRequester() }
    val pillBg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF3F4F6)
    val q = searchQuery.trim().removePrefix("@").lowercase()

    val filteredUsers = remember(allUsers, q) {
        allUsers.filter { user ->
            q.isEmpty() ||
                user.displayName.lowercase().contains(q) ||
                user.usernameLower.contains(q) ||
                user.username.lowercase().contains(q) ||
                user.email.lowercase().contains(q)
        }
    }

    val matchingGroups = remember(existingGroups, liveProfiles, q, currentUserId) {
        if (q.isEmpty()) emptyList()
        else existingGroups.filter { grp ->
            grp.resolvedTitle(liveProfiles, currentUserId).lowercase().contains(q)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top rounded search pill matching Screenshot 1
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = pillBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("new_group_step1_back"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Name, @username, or group",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 15.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = onSearchQueryChange,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = if (numericKeyboard) KeyboardType.Number else KeyboardType.Text,
                                ),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocusRequester)
                                    .testTag("new_group_search_input"),
                            )
                        }

                        IconButton(
                            onClick = {
                                onToggleNumericKeyboard()
                                runCatching { searchFocusRequester.requestFocus() }
                            },
                            modifier = Modifier.testTag("new_group_dialpad_toggle"),
                        ) {
                            Icon(
                                imageVector = if (searchQuery.isNotEmpty()) Icons.Filled.Close else Icons.Filled.Dialpad,
                                contentDescription = if (searchQuery.isNotEmpty()) "Clear search" else "Toggle numeric keypad",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }

            // Selected members horizontal chip strip with circular X badges
            AnimatedVisibility(visible = selectedProfiles.isNotEmpty()) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(selectedProfiles, key = { "sel_${it.resolvedUid}" }) { member ->
                            val label = member.displayName.ifBlank { "@${member.username}" }.ifBlank { "User" }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .width(66.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onToggleMember(member.resolvedUid) }
                                    .padding(vertical = 2.dp)
                                    .testTag("selected_member_chip_${member.resolvedUid}"),
                            ) {
                                Box(modifier = Modifier.size(56.dp)) {
                                    LiveUserAvatar(
                                        db = db,
                                        profile = member,
                                        fallbackName = label,
                                        size = 54.dp,
                                        viewerUid = currentUserId,
                                        isAdminViewer = false,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color.White)
                                            .padding(1.5.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF747775)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove $label",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.7.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    )
                }
            }

            if (!selectionHint.isNullOrBlank()) {
                Text(
                    text = selectionHint,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 92.dp),
            ) {
                if (matchingGroups.isNotEmpty()) {
                    item(key = "matching_groups_header") {
                        Text(
                            text = "Groups",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                        )
                    }
                    items(matchingGroups, key = { "grp_hit_${it.id}" }) { grp ->
                        val title = grp.resolvedTitle(liveProfiles, currentUserId)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 60.dp)
                                .clickable { onOpenExistingGroup(grp.id) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GroupAvatarBadge(
                                db = db,
                                thread = grp,
                                title = title,
                                size = 46.dp,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.5.sp, fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${grp.participantIds.size} members",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    item(key = "matching_groups_divider") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    }
                }

                if (filteredUsers.isEmpty()) {
                    item(key = "no_contacts_found") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No users found matching \"$searchQuery\".",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    items(filteredUsers, key = { "pick_${it.resolvedUid}" }) { user ->
                        val uid = user.resolvedUid
                        val isSelected = uid in selectedMemberUids
                        val displayTitle = user.displayName.ifBlank { "@${user.username}" }.ifBlank { "NeonChat User" }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .clickable { onToggleMember(uid) }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("group_member_row_$uid"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiveUserAvatar(
                                db = db,
                                profile = user,
                                fallbackName = displayTitle,
                                size = 46.dp,
                                showOnlineDot = false,
                                viewerUid = currentUserId,
                                isAdminViewer = false,
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Normal,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (user.username.isNotBlank()) {
                                    Text(
                                        text = "@${user.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .then(
                                        if (isSelected) {
                                            Modifier.background(fabContainer)
                                        } else {
                                            Modifier.border(1.8.dp, Color(0xFF747775), CircleShape)
                                        }
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = fabContent,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom-right rounded square dark FAB (->)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (selectedMemberUids.isNotEmpty()) fabContainer else fabContainer.copy(alpha = 0.45f),
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 20.dp)
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onNext)
                .testTag("new_group_next_fab"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Next step",
                    tint = fabContent,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewGroupSetupStep(
    db: FirebaseFirestore,
    groupName: String,
    onGroupNameChange: (String) -> Unit,
    groupAvatarUri: Uri?,
    onPickAvatar: () -> Unit,
    showEmojiStrip: Boolean,
    onToggleEmojiStrip: () -> Unit,
    disappearingSeconds: Long,
    onOpenDisappearing: () -> Unit,
    allowMembersEditInfo: Boolean,
    allowMembersSendMessages: Boolean,
    allowMembersAddMembers: Boolean,
    onOpenPermissions: () -> Unit,
    selectedProfiles: List<UserProfile>,
    isCreating: Boolean,
    createError: String?,
    fabContainer: Color,
    fabContent: Color,
    isDark: Boolean,
    onBack: () -> Unit,
    onConfirmCreate: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 96.dp),
        ) {
            // Top bar: <- New group
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    enabled = !isCreating,
                    onClick = onBack,
                    modifier = Modifier.testTag("new_group_step2_back"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to member picker",
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "New group",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }

            // Group photo + Name input + Emoji toggle row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(if (isDark) Color(0xFF334155) else Color(0xFFBFC4C9))
                        .clickable(enabled = !isCreating, onClick = onPickAvatar)
                        .testTag("new_group_avatar_picker"),
                    contentAlignment = Alignment.Center,
                ) {
                    if (groupAvatarUri != null) {
                        AsyncImage(
                            model = groupAvatarUri,
                            contentDescription = "Selected group photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AddAPhoto,
                            contentDescription = "Pick group photo",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                OutlinedTextField(
                    value = groupName,
                    onValueChange = onGroupNameChange,
                    enabled = !isCreating,
                    placeholder = { Text("Group name (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_group_name_input"),
                )

                IconButton(
                    enabled = !isCreating,
                    onClick = onToggleEmojiStrip,
                    modifier = Modifier.testTag("new_group_emoji_toggle"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.EmojiEmotions,
                        contentDescription = "Insert emoji",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(25.dp),
                    )
                }
            }

            AnimatedVisibility(visible = showEmojiStrip) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    GROUP_NAME_EMOJIS.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable { onGroupNameChange(groupName + emoji) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(emoji, fontSize = 22.sp)
                        }
                    }
                }
            }

            if (!createError.isNullOrBlank()) {
                Text(
                    text = createError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }

            HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
            )

            // Disappearing messages row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(enabled = !isCreating, onClick = onOpenDisappearing)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                    .testTag("new_group_disappearing_row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Disappearing messages",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    )
                    Text(
                        text = disappearingDurationLabel(disappearingSeconds),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = "Disappearing messages",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }

            // Group permissions row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(enabled = !isCreating, onClick = onOpenPermissions)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                    .testTag("new_group_permissions_row"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val permSummary = if (allowMembersEditInfo && allowMembersSendMessages && allowMembersAddMembers) {
                    "Everyone can send, edit & add"
                } else {
                    "Custom admin restrictions enabled"
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Group permissions",
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                    )
                    if (!allowMembersEditInfo || !allowMembersSendMessages || !allowMembersAddMembers) {
                        Text(
                            text = permSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = "Group permissions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }

            HorizontalDivider(
                thickness = 0.7.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
            )

            // Members: N section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "Members: ${selectedProfiles.size}",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    selectedProfiles.forEach { member ->
                        val label = member.displayName.ifBlank { "@${member.username}" }.ifBlank { "User" }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(66.dp),
                        ) {
                            LiveUserAvatar(
                                db = db,
                                profile = member,
                                fallbackName = label,
                                size = 54.dp,
                                showOnlineDot = false,
                                viewerUid = "",
                                isAdminViewer = false,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = label,
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // Bottom-right rounded square dark FAB (checkmark)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = fabContainer,
            shadowElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 20.dp)
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = !isCreating, onClick = onConfirmCreate)
                .testTag("new_group_create_fab"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isCreating) {
                    CircularProgressIndicator(
                        color = fabContent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Create group",
                        tint = fabContent,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun DisappearingMessagesDialog(
    selectedSeconds: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(
        86_400L to "24 hours",
        604_800L to "7 days",
        7_776_000L to "90 days",
        0L to "Off",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Disappearing messages") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "New messages in this group will disappear after the selected duration.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                options.forEach { (secs, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(secs) }
                            .padding(horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = selectedSeconds == secs,
                            onClick = { onSelect(secs) },
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(text = label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
internal fun GroupPermissionsDialog(
    allowMembersEditInfo: Boolean,
    allowMembersSendMessages: Boolean,
    allowMembersAddMembers: Boolean,
    onSave: (editInfo: Boolean, sendMessages: Boolean, addMembers: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var editInfo by remember { mutableStateOf(allowMembersEditInfo) }
    var sendMessages by remember { mutableStateOf(allowMembersSendMessages) }
    var addMembers by remember { mutableStateOf(allowMembersAddMembers) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Group permissions") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Members can:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                PermissionToggleRow(
                    title = "Edit group settings",
                    subtitle = "Change group name, photo, and disappearing messages",
                    checked = editInfo,
                    onCheckedChange = { editInfo = it },
                )
                PermissionToggleRow(
                    title = "Send messages",
                    subtitle = "Send text, photos, and voice messages in the group",
                    checked = sendMessages,
                    onCheckedChange = { sendMessages = it },
                )
                PermissionToggleRow(
                    title = "Add other members",
                    subtitle = "Invite new participants to this group",
                    checked = addMembers,
                    onCheckedChange = { addMembers = it },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(editInfo, sendMessages, addMembers) }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun PermissionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
