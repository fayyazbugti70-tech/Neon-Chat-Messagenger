package com.example.ui.screens

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.MainActivity
import com.example.R
import com.example.data.ChatThread
import com.example.data.StoryItem
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.isStoryActive
import com.example.data.isUserBlockedBy
import com.example.ui.NeonChatViewModel
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.NeonBubbleLogo
import com.example.ui.components.NeonChatHeaderWordmark
import com.example.ui.components.NeonIcons
import com.example.ui.components.OfflineStatusStrip
import com.example.ui.components.StoryRainbowRing
import com.example.ui.components.VersionedBannerCard
import com.example.ui.components.VersionedRemoteImage
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.DangerRed
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.PlusJakartaSans
import com.google.firebase.Timestamp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class ChatFilter(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    ONLINE("Online"),
    FAVS("Starred"),
    LIST("List"),
}

@Composable
fun ChatsScreen(
    viewModel: NeonChatViewModel,
    onOpenChat: (String) -> Unit,
    onOpenStories: () -> Unit = {},
    onOpenUpdates: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenAdmin: () -> Unit = {},
    showNewChatTrigger: Boolean = false,
    onNewChatTriggerHandled: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val myProfileState by viewModel.myProfileState.collectAsStateWithLifecycle()
    val liveProfiles by viewModel.liveProfiles.collectAsStateWithLifecycle()
    val banner by viewModel.bannerState.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val prefs by viewModel.chatPrefsState.collectAsStateWithLifecycle()
    val iBlockedUids by viewModel.iBlockedUids.collectAsStateWithLifecycle()
    val blockedByMap by viewModel.blockedByMap.collectAsStateWithLifecycle()
    val mutualBlockedUids by viewModel.mutualBlockedUids.collectAsStateWithLifecycle()
    val storiesState by viewModel.storiesState.collectAsStateWithLifecycle()
    val seenStoryIds by viewModel.seenStoryIds.collectAsStateWithLifecycle()
    val activeStoryViewers by viewModel.activeStoryViewers.collectAsStateWithLifecycle()
    val myReadReceipts = (myProfileState as? UiState.Success)?.data?.readReceiptsEnabled != false

    // Periodic ticker so expired 24h story rings disappear live across devices
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    val activeStoriesByAuthor = remember(storiesState, nowMillis, mutualBlockedUids) {
        val list = (storiesState as? UiState.Success)?.data.orEmpty()
        list
            .filter { isStoryActive(it.expiresAt, it.createdAt, nowMillis) && it.authorId !in mutualBlockedUids }
            .groupBy { it.authorId }
            .mapValues { (_, items) -> items.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE } }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val searchPillBg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF1F5FB)

    var searchQuery by remember { mutableStateOf("") }
    var showSearch by remember { mutableStateOf(false) }
    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var showMenu by remember { mutableStateOf(false) }
    var showSelectionPopup by remember { mutableStateOf(false) }
    var showAddUsernamePopup by remember { mutableStateOf(false) }
    var usernameInput by remember { mutableStateOf("") }
    var usernameMessageInput by remember { mutableStateOf("") }
    var isCheckingUsername by remember { mutableStateOf(false) }
    var popupStatusMsg by remember { mutableStateOf<String?>(null) }
    var popupStatusIsError by remember { mutableStateOf(false) }
    var selectedChatIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var contactPreviewProfile by remember { mutableStateOf<UserProfile?>(null) }
    var viewingStoryQueue by remember { mutableStateOf<List<StoryItem>>(emptyList()) }
    var viewingStoryStartIndex by remember { mutableIntStateOf(0) }
    var viewingStorySession by remember { mutableIntStateOf(0) }
    var quickPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showHeaderReportPicker by remember { mutableStateOf(false) }
    var showNewGroupDialog by remember { mutableStateOf(false) }

    val openAvatarStoryOrProfile: (UserProfile) -> Unit = { target ->
        val userStories = activeStoriesByAuthor[target.resolvedUid].orEmpty()
        if (userStories.isNotEmpty()) {
            val firstUnseen = userStories.indexOfFirst { it.id !in seenStoryIds }.coerceAtLeast(0)
            viewingStoryQueue = userStories
            viewingStoryStartIndex = firstUnseen
            viewingStorySession += 1
        } else {
            contactPreviewProfile = target
        }
    }

    val quickPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) quickPhotoUri = uri
    }

    val inSelectionMode = selectedChatIds.isNotEmpty()
    BackHandler(enabled = inSelectionMode) { selectedChatIds = emptySet() }
    BackHandler(enabled = showAddUsernamePopup && !inSelectionMode) {
        showAddUsernamePopup = false
        popupStatusMsg = null
    }
    BackHandler(enabled = showSearch && !inSelectionMode && !showAddUsernamePopup) {
        showSearch = false
        searchQuery = ""
    }

    if (showNewChatTrigger) {
        showAddUsernamePopup = true
        popupStatusMsg = null
        onNewChatTriggerHandled()
    }

    val allThreads = (chatsState as? UiState.Success)?.data.orEmpty()
    val selectedPartnerIds = remember(selectedChatIds, allThreads) {
        allThreads
            .filter { it.id in selectedChatIds && !it.isGroup }
            .map { it.partnerUid(viewModel.currentUserId) }
            .filter { it.isNotBlank() }
    }

    val matchingUsers = remember(liveProfiles, searchQuery, viewModel.currentUserId, iBlockedUids) {
        val q = searchQuery.trim().removePrefix("@").lowercase()
        liveProfiles.values
            .filter {
                it.resolvedUid != viewModel.currentUserId &&
                    !it.isBanned &&
                    it.resolvedUid !in iBlockedUids
            }
            .filter {
                q.isEmpty() ||
                    it.displayName.lowercase().contains(q) ||
                    it.usernameLower.contains(q) ||
                    it.email.lowercase().contains(q)
            }
            .sortedBy { it.displayName.lowercase() }
    }

    val directoryUsers = remember(liveProfiles, viewModel.currentUserId, iBlockedUids) {
        liveProfiles.values
            .filter {
                !it.isBanned &&
                    it.resolvedUid != viewModel.currentUserId &&
                    it.resolvedUid !in iBlockedUids &&
                    (it.username.isNotBlank() || it.displayName.isNotBlank())
            }
            .sortedWith(compareByDescending<UserProfile> { it.online }.thenBy { it.displayName.lowercase() })
    }

    val headerGradient = Brush.linearGradient(
        colors = listOf(Color(0xFF005EFF), Color(0xFF0095FF), Color(0xFF00D9FF)),
        start = Offset(0f, 0f),
        end = Offset(1000f, 420f),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(headerGradient),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top vibrant blue-cyan header
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 12.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
            ) {
                if (inSelectionMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { selectedChatIds = emptySet() }) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Clear selection",
                                tint = Color.White,
                            )
                        }
                        Text(
                            text = "${selectedChatIds.size}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { viewModel.chatPrefs.togglePinned(selectedChatIds); selectedChatIds = emptySet() }) {
                            Icon(Icons.Filled.PushPin, contentDescription = "Pin or unpin", tint = Color.White)
                        }
                        IconButton(
                            onClick = { viewModel.deleteChats(selectedChatIds); selectedChatIds = emptySet() },
                            modifier = Modifier.testTag("selection_delete_button"),
                        ) {
                            Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete chat", tint = Color.White)
                        }
                        IconButton(onClick = { viewModel.chatPrefs.toggleMuted(selectedChatIds); selectedChatIds = emptySet() }) {
                            Icon(Icons.Filled.NotificationsOff, contentDescription = "Mute or unmute", tint = Color.White)
                        }
                        IconButton(onClick = {
                            viewModel.chatPrefs.toggleInList(selectedChatIds)
                            viewModel.showToast("Updated chat list")
                            selectedChatIds = emptySet()
                        }) {
                            Icon(Icons.Outlined.Inventory2, contentDescription = "Add to list", tint = Color.White)
                        }
                        Box {
                            IconButton(
                                onClick = { showSelectionPopup = true },
                                modifier = Modifier.testTag("selection_overflow_menu"),
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More actions", tint = Color.White)
                            }
                            DropdownMenu(
                                expanded = showSelectionPopup,
                                onDismissRequest = { showSelectionPopup = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surface,
                                shadowElevation = 10.dp,
                            ) {
                                val menuTextColor = MaterialTheme.colorScheme.onSurface
                                val itemColors = MenuDefaults.itemColors(textColor = menuTextColor)
                                val dangerColors = MenuDefaults.itemColors(textColor = Color(0xFFDC2626))
                                if (selectedChatIds.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text("Add chat shortcut") },
                                        colors = itemColors,
                                        onClick = {
                                            showSelectionPopup = false
                                            val chatId = selectedChatIds.first()
                                            val thread = allThreads.firstOrNull { it.id == chatId }
                                            val label = thread?.resolvedTitle(liveProfiles, viewModel.currentUserId) ?: "NeonChat"
                                            requestPinnedChatShortcut(context, chatId, label) { msg ->
                                                viewModel.showToast(msg)
                                            }
                                            selectedChatIds = emptySet()
                                        },
                                    )
                                }
                                if (selectedPartnerIds.size == 1) {
                                    DropdownMenuItem(
                                        text = { Text("View contact") },
                                        colors = itemColors,
                                        onClick = {
                                            showSelectionPopup = false
                                            contactPreviewProfile = liveProfiles[selectedPartnerIds.first()]
                                            selectedChatIds = emptySet()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Mark as unread") },
                                    colors = itemColors,
                                    onClick = {
                                        showSelectionPopup = false
                                        viewModel.markChatsUnread(selectedChatIds)
                                        selectedChatIds = emptySet()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Select all") },
                                    colors = itemColors,
                                    onClick = {
                                        showSelectionPopup = false
                                        selectedChatIds = allThreads.map { it.id }.toSet()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (selectedChatIds.all { it in prefs.lockedChatIds }) "Unlock chat" else "Lock chat") },
                                    colors = itemColors,
                                    onClick = {
                                        showSelectionPopup = false
                                        viewModel.chatPrefs.toggleLocked(selectedChatIds)
                                        selectedChatIds = emptySet()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (selectedChatIds.all { it in prefs.favouriteChatIds }) "Remove from Favourites" else "Add to Favourites") },
                                    colors = itemColors,
                                    onClick = {
                                        showSelectionPopup = false
                                        viewModel.chatPrefs.toggleFavourite(selectedChatIds)
                                        selectedChatIds = emptySet()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(if (selectedChatIds.all { it in prefs.inListChatIds }) "Remove from list" else "Add to list") },
                                    colors = itemColors,
                                    onClick = {
                                        showSelectionPopup = false
                                        viewModel.chatPrefs.toggleInList(selectedChatIds)
                                        viewModel.showToast("Updated chat list")
                                        selectedChatIds = emptySet()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Clear chat") },
                                    colors = dangerColors,
                                    onClick = {
                                        showSelectionPopup = false
                                        viewModel.clearChats(selectedChatIds)
                                        selectedChatIds = emptySet()
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Delete",
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    },
                                    colors = dangerColors,
                                    modifier = Modifier.testTag("chats_selection_delete_item"),
                                    onClick = {
                                        showSelectionPopup = false
                                        viewModel.deleteChats(selectedChatIds)
                                        selectedChatIds = emptySet()
                                    },
                                )
                                if (selectedPartnerIds.isNotEmpty()) {
                                    val allSelectedBlockedByMe = selectedPartnerIds.all { it in iBlockedUids }
                                    DropdownMenuItem(
                                        text = { Text(if (allSelectedBlockedByMe) "Unblock" else "Block") },
                                        colors = dangerColors,
                                        onClick = {
                                            showSelectionPopup = false
                                            viewModel.setBlockStateForMany(selectedPartnerIds, !allSelectedBlockedByMe)
                                            selectedChatIds = emptySet()
                                        },
                                    )
                                }
                                val reportableSelectedPartners = selectedPartnerIds.filter {
                                    liveProfiles[it]?.isProtectedAccount != true
                                }
                                if (reportableSelectedPartners.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Report",
                                                color = Color(0xFFD92D20),
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        },
                                        modifier = Modifier.testTag("chats_selection_report_item"),
                                        onClick = {
                                            showSelectionPopup = false
                                            val target = reportableSelectedPartners.first()
                                            selectedChatIds = emptySet()
                                            viewModel.submitReport(
                                                category = "REPORT",
                                                subject = "Reported user",
                                                details = "Reported from chat options menu",
                                                targetUid = target,
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NeonBubbleLogo(size = 38.dp)
                            NeonChatHeaderWordmark(fontSize = 20.sp)
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (viewModel.isAdmin) {
                                IconButton(
                                    onClick = onOpenAdmin,
                                    modifier = Modifier.testTag("chats_admin_shortcut"),
                                ) {
                                    Icon(
                                        NeonIcons.AdminShieldFilled,
                                        contentDescription = "Admin Panel",
                                        tint = Color.White,
                                        modifier = Modifier.size(23.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    showSearch = !showSearch
                                    if (!showSearch) searchQuery = ""
                                },
                                modifier = Modifier.testTag("chats_search_toggle"),
                            ) {
                                Icon(
                                    if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                                    contentDescription = "Search chats",
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    quickPhotoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("chats_camera_button"),
                            ) {
                                Icon(
                                    Icons.Outlined.PhotoCamera,
                                    contentDescription = "Share photo",
                                    tint = Color.White,
                                    modifier = Modifier.size(25.dp),
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showMenu = true },
                                    modifier = Modifier.testTag("chats_menu_button"),
                                ) {
                                    Icon(
                                        Icons.Filled.MoreVert,
                                        contentDescription = "More options",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = Color(0xEC0062F5),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                ) {
                                    val whiteItemColors = MenuDefaults.itemColors(
                                        textColor = Color.White,
                                        leadingIconColor = Color.White,
                                    )
                                    DropdownMenuItem(
                                        text = { Text("New Chat") },
                                        colors = whiteItemColors,
                                        onClick = { showMenu = false; showAddUsernamePopup = true; popupStatusMsg = null },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("New group") },
                                        colors = whiteItemColors,
                                        modifier = Modifier.testTag("chats_menu_new_group"),
                                        onClick = { showMenu = false; showNewGroupDialog = true },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Starred Messages") },
                                        colors = whiteItemColors,
                                        onClick = { showMenu = false; selectedFilter = ChatFilter.FAVS },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("24h Stories") },
                                        colors = whiteItemColors,
                                        onClick = { showMenu = false; onOpenStories() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Announcements") },
                                        colors = whiteItemColors,
                                        onClick = { showMenu = false; onOpenUpdates() },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Settings") },
                                        colors = whiteItemColors,
                                        onClick = { showMenu = false; onOpenSettings() },
                                    )
                                    if (viewModel.isAdmin) {
                                        DropdownMenuItem(
                                            text = { Text("Admin Panel") },
                                            leadingIcon = { Icon(NeonIcons.AdminShieldFilled, contentDescription = null) },
                                            colors = whiteItemColors,
                                            onClick = { showMenu = false; onOpenAdmin() },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Report",
                                                color = Color(0xFFFFD1CE),
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.Flag,
                                                contentDescription = null,
                                                tint = Color(0xFFFFD1CE),
                                            )
                                        },
                                        modifier = Modifier.testTag("chats_header_report_item"),
                                        onClick = {
                                            showMenu = false
                                            showHeaderReportPicker = true
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Curved white (or themed) sheet holding the chat list
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OfflineStatusStrip(connectionState = connectionState)

                    AnimatedVisibility(visible = showSearch && !inSelectionMode) {
                        Column(modifier = Modifier.padding(top = 12.dp)) {
                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = searchPillBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .height(46.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Filled.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                        if (searchQuery.isEmpty()) {
                                            Text(
                                                text = "Search chats or @username",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                                                maxLines = 1,
                                            )
                                        }
                                        BasicTextField(
                                            value = searchQuery,
                                            onValueChange = { searchQuery = it },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                fontSize = 14.5.sp,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("chats_search_input"),
                                        )
                                    }
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(
                                                Icons.Filled.Close,
                                                contentDescription = "Clear search",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(ChatFilter.entries) { filter ->
                                    val active = selectedFilter == filter
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (active) MaterialTheme.colorScheme.primaryContainer else searchPillBg,
                                        modifier = Modifier
                                            .clickable { selectedFilter = filter }
                                            .testTag("filter_${filter.name.lowercase()}"),
                                    ) {
                                        Text(
                                            text = filter.label,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Active filter badge when filtering from popup menu without search open
                    if (!showSearch && selectedFilter != ChatFilter.ALL && !inSelectionMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.clickable { selectedFilter = ChatFilter.ALL },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = selectedFilter.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Reset filter",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 10.dp, bottom = 128.dp),
                    ) {
                        if (banner?.active == true && searchQuery.isBlank() && !inSelectionMode) {
                            item(key = "global_banner") {
                                VersionedBannerCard(
                                    db = viewModel.repository.db,
                                    banner = banner,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                        }

                        if (searchQuery.isNotBlank()) {
                            item(key = "search_people_header") {
                                Text(
                                    text = "People (${matchingUsers.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                                )
                            }
                            items(matchingUsers, key = { "u_${it.resolvedUid}" }) { user ->
                                val userStories = activeStoriesByAuthor[user.resolvedUid].orEmpty()
                                val hasActiveStory = userStories.isNotEmpty()
                                val allStoriesSeen = hasActiveStory && userStories.all { it.id in seenStoryIds }
                                UserDirectoryRow(
                                    db = viewModel.repository.db,
                                    user = user,
                                    viewerUid = viewModel.currentUserId,
                                    isAdminViewer = false,
                                    showOnlineDot = !isUserBlockedBy(viewModel.currentUserId, user.resolvedUid, blockedByMap),
                                    hasActiveStory = hasActiveStory,
                                    allStoriesSeen = allStoriesSeen,
                                    onAvatarClick = { openAvatarStoryOrProfile(user) },
                                ) {
                                    viewModel.startChatWith(user.resolvedUid) { chatId ->
                                        selectedFilter = ChatFilter.ALL
                                        searchQuery = ""
                                        showSearch = false
                                        onOpenChat(chatId)
                                    }
                                }
                            }
                            item(key = "search_divider") {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            }
                        }

                        when (val state = chatsState) {
                            is UiState.Loading -> item(key = "loading") {
                                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            is UiState.Error -> item(key = "error") {
                                Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(18.dp))
                            }
                            is UiState.Success -> {
                                val q = searchQuery.trim().removePrefix("@").lowercase()
                                val filteredChats = state.data
                                    .filter { thread ->
                                        val isGroup = thread.isGroup
                                        val partnerUid = thread.partnerUid(viewModel.currentUserId)
                                        val partner = if (isGroup) null else liveProfiles[partnerUid]
                                        val isBlocked = !isGroup && partnerUid in mutualBlockedUids
                                        val matchesSearch = if (q.isEmpty()) {
                                            true
                                        } else if (isGroup) {
                                            thread.resolvedTitle(liveProfiles, viewModel.currentUserId).lowercase().contains(q) ||
                                                thread.lastMessageText.lowercase().contains(q) ||
                                                thread.participantIds.any { mUid ->
                                                    val mp = liveProfiles[mUid]
                                                    mp?.displayName?.lowercase()?.contains(q) == true ||
                                                        mp?.usernameLower?.contains(q) == true
                                                }
                                        } else {
                                            partner?.displayName?.lowercase()?.contains(q) == true ||
                                                partner?.usernameLower?.contains(q) == true ||
                                                thread.lastMessageText.lowercase().contains(q)
                                        }
                                        val matchesTab = when (selectedFilter) {
                                            ChatFilter.ALL -> true
                                            ChatFilter.UNREAD -> thread.hasUnreadFor(viewModel.currentUserId)
                                            ChatFilter.ONLINE -> if (isGroup) {
                                                thread.participantIds.any { mUid ->
                                                    mUid != viewModel.currentUserId &&
                                                        liveProfiles[mUid]?.isOnlineVisibleTo(viewModel.currentUserId, isAdminViewer = false) == true
                                                }
                                            } else {
                                                !isBlocked && partner?.isOnlineVisibleTo(viewModel.currentUserId, isAdminViewer = false) == true
                                            }
                                            ChatFilter.FAVS -> thread.id in prefs.favouriteChatIds
                                            ChatFilter.LIST -> thread.id in prefs.inListChatIds
                                        }
                                        matchesSearch && matchesTab
                                    }
                                    .sortedByDescending { it.id in prefs.pinnedChatIds }

                                if (filteredChats.isEmpty() && searchQuery.isBlank()) {
                                    item(key = "empty_chats") {
                                        Column(
                                            Modifier.fillMaxWidth().padding(36.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Image(
                                                painter = painterResource(id = R.drawable.img_empty_chats),
                                                contentDescription = "Start chatting",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.size(160.dp).clip(RoundedCornerShape(24.dp)),
                                            )
                                            Spacer(Modifier.height(14.dp))
                                            Text("No conversations yet", style = MaterialTheme.typography.titleMedium)
                                            Spacer(Modifier.height(6.dp))
                                            Text(
                                                "Tap + below to find friends by @username or email and start chatting live.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                } else {
                                    items(filteredChats, key = { it.id }) { thread ->
                                        val isGroup = thread.isGroup
                                        val partnerUid = thread.partnerUid(viewModel.currentUserId)
                                        val partner = if (isGroup) null else liveProfiles[partnerUid]
                                        val isBlockedByPartner = !isGroup && isUserBlockedBy(viewModel.currentUserId, partnerUid, blockedByMap)
                                        val iBlockedPartner = !isGroup && partnerUid in iBlockedUids
                                        val isBlocked = isBlockedByPartner || iBlockedPartner
                                        val partnerStories = if (isGroup) emptyList() else activeStoriesByAuthor[partnerUid].orEmpty()
                                        val hasActiveStory = !isBlocked && partnerStories.isNotEmpty()
                                        val allStoriesSeen = hasActiveStory && partnerStories.all { it.id in seenStoryIds }
                                        ChatThreadRow(
                                            db = viewModel.repository.db,
                                            thread = thread,
                                            partner = partner,
                                            allProfiles = liveProfiles,
                                            myUid = viewModel.currentUserId,
                                            myReadReceiptsEnabled = myReadReceipts,
                                            isDark = isDark,
                                            isBlocked = isBlocked,
                                            isBlockedByPartner = isBlockedByPartner,
                                            iBlockedPartner = iBlockedPartner,
                                            hasActiveStory = hasActiveStory,
                                            allStoriesSeen = allStoriesSeen,
                                            isSelected = thread.id in selectedChatIds,
                                            isPinned = thread.id in prefs.pinnedChatIds,
                                            isMuted = thread.id in prefs.mutedChatIds,
                                            isLocked = thread.id in prefs.lockedChatIds,
                                            isFav = thread.id in prefs.favouriteChatIds,
                                            isInList = thread.id in prefs.inListChatIds,
                                            draftText = prefs.drafts[thread.id],
                                            onClick = {
                                                if (inSelectionMode) {
                                                    selectedChatIds = if (thread.id in selectedChatIds) selectedChatIds - thread.id else selectedChatIds + thread.id
                                                } else if (isBlockedByPartner) {
                                                    viewModel.showToast("You have been blocked")
                                                } else {
                                                    onOpenChat(thread.id)
                                                }
                                            },
                                            onLongClick = {
                                                selectedChatIds = if (thread.id in selectedChatIds) selectedChatIds - thread.id else selectedChatIds + thread.id
                                            },
                                            onAvatarClick = {
                                                if (inSelectionMode) {
                                                    selectedChatIds = if (thread.id in selectedChatIds) selectedChatIds - thread.id else selectedChatIds + thread.id
                                                } else if (isGroup) {
                                                    onOpenChat(thread.id)
                                                } else if (partner != null) {
                                                    openAvatarStoryOrProfile(partner)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Centered Add Username Modal Dialog (Registered Firebase Account + Auto Close + Open Chat)
        if (showAddUsernamePopup && !inSelectionMode) {
            val modalFocus = remember { FocusRequester() }
            LaunchedEffect(showAddUsernamePopup) {
                if (showAddUsernamePopup) {
                    runCatching { modalFocus.requestFocus() }
                }
            }

            val submitAddUsername: () -> Unit = {
                if (!isCheckingUsername) {
                    val cleanTarget = usernameInput.trim().removePrefix("@").replace(Regex("\\s+"), "")
                    val messageToSend = usernameMessageInput.trim()
                    if (cleanTarget.isEmpty()) {
                        popupStatusIsError = true
                        popupStatusMsg = "Enter a valid username first."
                    } else {
                        isCheckingUsername = true
                        popupStatusIsError = false
                        popupStatusMsg = if (messageToSend.isNotEmpty()) {
                            "Sending directly to @$cleanTarget…"
                        } else {
                            "Opening chat with @$cleanTarget…"
                        }
                        viewModel.addChatByUsername(
                            rawUsername = cleanTarget,
                            initialMessage = messageToSend,
                            onOpenChat = { chatId ->
                                isCheckingUsername = false
                                usernameInput = ""
                                usernameMessageInput = ""
                                popupStatusIsError = false
                                popupStatusMsg = null
                                showAddUsernamePopup = false
                                selectedFilter = ChatFilter.ALL
                                searchQuery = ""
                                showSearch = false
                                onOpenChat(chatId)
                            },
                            onResult = { isError, msg ->
                                isCheckingUsername = false
                                if (isError) {
                                    popupStatusIsError = true
                                    popupStatusMsg = msg
                                } else {
                                    popupStatusIsError = false
                                    popupStatusMsg = null
                                }
                            },
                        )
                    }
                }
            }

            Dialog(
                onDismissRequest = {
                    if (!isCheckingUsername) {
                        showAddUsernamePopup = false
                        popupStatusMsg = null
                    }
                },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x8C0F172A))
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                        ) {
                            if (!isCheckingUsername) {
                                showAddUsernamePopup = false
                                popupStatusMsg = null
                            }
                        }
                        .padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isDark) Color(0xFF0F172A) else Color.White,
                        border = if (isDark) BorderStroke(1.dp, Color(0xFF1E3A8A)) else null,
                        shadowElevation = 18.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 340.dp)
                            .clickable(
                                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                indication = null,
                            ) { }
                            .testTag("add_username_popup"),
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Message Username",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDark) Color.White else Color(0xFF0F172A),
                                )
                                IconButton(
                                    enabled = !isCheckingUsername,
                                    onClick = {
                                        showAddUsernamePopup = false
                                        popupStatusMsg = null
                                    },
                                    modifier = Modifier.testTag("add_username_close"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Close",
                                            tint = if (isDark) Color.White else Color(0xFF0F172A),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.5.dp, Color(0xFF38BDF8), RoundedCornerShape(12.dp))
                                        .background(if (isDark) Color(0xFF1E293B) else Color.White)
                                        .padding(horizontal = 12.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (usernameInput.isEmpty()) {
                                        Text(
                                            text = "username or @username",
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    BasicTextField(
                                        value = usernameInput,
                                        onValueChange = {
                                            usernameInput = it.replace(Regex("\\s+"), "").take(24)
                                            popupStatusMsg = null
                                        },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(onGo = { submitAddUsername() }),
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        ),
                                        cursorBrush = SolidColor(Color(0xFF0284C7)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .focusRequester(modalFocus)
                                            .testTag("add_username_input"),
                                    )
                                }

                                Button(
                                    enabled = !isCheckingUsername,
                                    onClick = submitAddUsername,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF0284C7),
                                        contentColor = Color.White,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("add_username_submit"),
                                ) {
                                    if (isCheckingUsername) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Text(
                                            text = if (usernameMessageInput.isNotBlank()) "Send" else "Open",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp))
                                    .background(if (isDark) Color(0xFF1E293B) else Color(0xFFF8FAFC))
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                if (usernameMessageInput.isEmpty()) {
                                    Text(
                                        text = "Message (optional — delivers instantly)",
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = usernameMessageInput,
                                    onValueChange = {
                                        usernameMessageInput = it.take(1500)
                                        popupStatusMsg = null
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(onSend = { submitAddUsername() }),
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(Color(0xFF0284C7)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("add_username_message_input"),
                                )
                            }

                            if (!popupStatusMsg.isNullOrBlank()) {
                                Text(
                                    text = popupStatusMsg.orEmpty(),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = when {
                                        popupStatusIsError -> Color(0xFFDC2626)
                                        isCheckingUsername -> Color(0xFF0284C7)
                                        else -> Color(0xFF059669)
                                    },
                                    modifier = Modifier
                                        .padding(top = 8.dp)
                                        .testTag("add_username_status"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Circular gradient blue "+" FAB floating cleanly above the glass bottom pill
        if (!inSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 18.dp, bottom = 104.dp)
                    .size(58.dp)
                    .shadow(10.dp, CircleShape, ambientColor = Color(0xFF005EFF), spotColor = Color(0xFF005EFF))
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF005EFF), Color(0xFF00B3FF))
                        )
                    )
                    .border(3.dp, Color(0xFFDBEEFF), CircleShape)
                    .clickable {
                        usernameInput = ""
                        popupStatusMsg = null
                        popupStatusIsError = false
                        showAddUsernamePopup = true
                    }
                    .testTag("new_chat_fab"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Add by username",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
            }
        }
    }

    // Quick photo picker action dialog
    quickPhotoUri?.let { uri ->
        var caption by remember(uri) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { quickPhotoUri = null },
            title = { Text("Share Photo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Selected photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(14.dp)),
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it.take(200) },
                        label = { Text("Caption (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val quickThreads = allThreads.filter {
                        it.isGroup || it.partnerUid(viewModel.currentUserId) !in mutualBlockedUids
                    }
                    if (quickThreads.isNotEmpty()) {
                        Text(
                            "Send to a chat",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().height(130.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(quickThreads.take(8), key = { "qp_${it.id}" }) { thread ->
                                val partner = if (thread.isGroup) null else liveProfiles[thread.partnerUid(viewModel.currentUserId)]
                                val rowLabel = thread.resolvedTitle(liveProfiles, viewModel.currentUserId)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            viewModel.sendMessage(thread, caption, uri)
                                            quickPhotoUri = null
                                            onOpenChat(thread.id)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (thread.isGroup) {
                                        GroupAvatarBadge(
                                            db = viewModel.repository.db,
                                            thread = thread,
                                            title = rowLabel,
                                            size = 34.dp,
                                        )
                                    } else {
                                        LiveUserAvatar(
                                            db = viewModel.repository.db,
                                            profile = partner,
                                            fallbackName = rowLabel,
                                            size = 34.dp,
                                            viewerUid = viewModel.currentUserId,
                                            isAdminViewer = false,
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        rowLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.postImageStory(uri, caption) {
                        quickPhotoUri = null
                        onOpenStories()
                    }
                }) {
                    Text("Post to Story")
                }
            },
            dismissButton = {
                TextButton(onClick = { quickPhotoUri = null }) { Text("Cancel") }
            },
        )
    }

    contactPreviewProfile?.let { initialProfile ->
        val p = liveProfiles[initialProfile.resolvedUid] ?: initialProfile
        val isBlockedByTarget = isUserBlockedBy(viewModel.currentUserId, p.resolvedUid, blockedByMap)
        val iBlockedTarget = p.resolvedUid in iBlockedUids
        val isContactBlocked = isBlockedByTarget || iBlockedTarget
        // Strictly enforce "Show Profile to Others" (Everyone / Selected People / Nobody) for all users
        val canSeeDetails = !iBlockedTarget && p.isProfileVisibleTo(viewModel.currentUserId, isAdminViewer = false)
        val isOnlineNow = !isContactBlocked && p.isOnlineVisibleTo(viewModel.currentUserId, isAdminViewer = false)
        var showInfoExpanded by remember(p.resolvedUid) { mutableStateOf(false) }

        val displayTitle = p.displayName.ifBlank { p.username.ifBlank { "NeonChat User" } }
        val fallbackInitials = displayTitle.removePrefix("@").trim()
            .split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.first().uppercaseChar().toString() }.ifEmpty { "?" }
        val avatarColorIdx = p.resolvedUid.ifBlank { displayTitle }.hashCode().and(0x7fffffff) % AvatarPalette.size
        val avatarPair = AvatarPalette[avatarColorIdx]
        val skyBlueHeader = Color(0xFF0EA5E9)

        Dialog(
            onDismissRequest = { contactPreviewProfile = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.52f))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = { contactPreviewProfile = null },
                    )
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    shadowElevation = 16.dp,
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .widthIn(max = 260.dp)
                        .clickable(
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .testTag("profile_list_popup"),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Slim Sky Blue Header (#0EA5E9)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(skyBlueHeader)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = displayTitle,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (!iBlockedTarget && p.verified) {
                                        Spacer(Modifier.width(4.dp))
                                        BlueTickBadge(size = 14.dp)
                                    }
                                }
                                if (p.username.isNotBlank()) {
                                    Text(
                                        text = "@${p.username}",
                                        color = Color.White.copy(alpha = 0.9f),
                                        fontSize = 11.sp,
                                        lineHeight = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.2f),
                            ) {
                                Text(
                                    text = if (isOnlineNow) "Online" else "Offline",
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        // Full edge-to-edge square profile photo (no circle crop, no padding)
                        val squareFallback: @Composable () -> Unit = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(avatarPair.first),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = fallbackInitials,
                                    color = avatarPair.second,
                                    fontFamily = PlusJakartaSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 64.sp,
                                )
                            }
                        }

                        val squareHiddenPlaceholder: @Composable () -> Unit = {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFFE2E8F0)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = "Hidden profile photo",
                                    tint = Color(0xFF64748B),
                                    modifier = Modifier.size(96.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .background(Color(0xFFE2E8F0)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (canSeeDetails) {
                                VersionedRemoteImage(
                                    db = viewModel.repository.db,
                                    imageUrl = p.avatarUrl,
                                    mediaDocPath = p.avatarMediaPath,
                                    mediaVersion = p.avatarMediaVersion,
                                    updatedAtMillis = if (p.avatarMediaVersion > 0L) 0L else p.avatarUpdatedMillis,
                                    contentDescription = "$displayTitle profile photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    fallback = squareFallback,
                                )
                            } else {
                                squareHiddenPlaceholder()
                            }
                        }

                        // Optional inline Info details when user taps Info icon
                        AnimatedVisibility(visible = showInfoExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFFF8FAFC))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                val detailText = when {
                                    isBlockedByTarget -> "You have been blocked"
                                    iBlockedTarget -> "You blocked this contact."
                                    !canSeeDetails -> "Profile photo, banner, and bio are hidden by this user's privacy settings."
                                    p.bio.isNotBlank() -> p.bio
                                    else -> "No bio added yet."
                                }
                                Text(
                                    text = detailText,
                                    color = Color(0xFF334155),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }

                        // Compact bottom 3-button action bar (#FFFFFF)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = {
                                    val uid = p.resolvedUid
                                    contactPreviewProfile = null
                                    if (isBlockedByTarget) {
                                        viewModel.showToast("You have been blocked")
                                    } else if (uid.isNotBlank()) {
                                        viewModel.startChatWith(uid, onOpenChat)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_popup_chat_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Chat,
                                    contentDescription = "Open Chat",
                                    tint = skyBlueHeader,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = { showInfoExpanded = !showInfoExpanded },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_popup_info_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = "Profile Info",
                                    tint = skyBlueHeader,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    val uid = p.resolvedUid
                                    contactPreviewProfile = null
                                    if (uid.isNotBlank()) {
                                        viewModel.setBlockState(uid, !iBlockedTarget)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("profile_popup_block_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Block,
                                    contentDescription = if (iBlockedTarget) "Unblock User" else "Block User",
                                    tint = Color(0xFFC62828),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            if (p.resolvedUid.isNotBlank() && p.resolvedUid != viewModel.currentUserId && !p.isProtectedAccount) {
                                IconButton(
                                    onClick = {
                                        val uid = p.resolvedUid
                                        contactPreviewProfile = null
                                        viewModel.submitReport(
                                            category = "REPORT",
                                            subject = "Reported user",
                                            details = "Reported from profile popup",
                                            targetUid = uid,
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("profile_popup_report_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Flag,
                                        contentDescription = "Report User",
                                        tint = Color(0xFFD92D20),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showHeaderReportPicker) {
        val reportableUsers = remember(allThreads, directoryUsers, liveProfiles, viewModel.currentUserId) {
            val fromThreads = allThreads
                .filterNot { it.isGroup }
                .mapNotNull { liveProfiles[it.partnerUid(viewModel.currentUserId)] }
            (fromThreads + directoryUsers)
                .filter { it.resolvedUid.isNotBlank() && it.resolvedUid != viewModel.currentUserId && !it.isProtectedAccount }
                .distinctBy { it.resolvedUid }
        }
        AlertDialog(
            onDismissRequest = { showHeaderReportPicker = false },
            title = { Text("Report") },
            text = {
                if (reportableUsers.isEmpty()) {
                    Text("No users available to report right now.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(reportableUsers, key = { "rep_${it.resolvedUid}" }) { target ->
                            val label = target.displayName.ifBlank { "@${target.username}" }.ifBlank { "NeonChat User" }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        showHeaderReportPicker = false
                                        viewModel.submitReport(
                                            category = "REPORT",
                                            subject = "Reported user",
                                            details = "Reported from header menu",
                                            targetUid = target.resolvedUid,
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 10.dp)
                                    .testTag("report_picker_${target.resolvedUid}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LiveUserAvatar(
                                    db = viewModel.repository.db,
                                    profile = target,
                                    fallbackName = label,
                                    size = 38.dp,
                                    viewerUid = viewModel.currentUserId,
                                    isAdminViewer = false,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (target.username.isNotBlank()) {
                                        Text(
                                            text = "@${target.username}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                Text(
                                    text = "Report",
                                    color = Color(0xFFD92D20),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHeaderReportPicker = false }) { Text("Cancel") }
            },
        )
    }

    if (viewingStoryQueue.isNotEmpty()) {
        key(viewingStorySession) {
            StoryViewerDialog(
                queue = viewingStoryQueue,
                initialIndex = viewingStoryStartIndex,
                viewModel = viewModel,
                liveProfiles = liveProfiles,
                viewers = activeStoryViewers,
                onDismiss = {
                    viewingStoryQueue = emptyList()
                    viewingStoryStartIndex = 0
                },
            )
        }
    }

    if (showNewGroupDialog) {
        val groupCandidates = remember(liveProfiles, allThreads, viewModel.currentUserId, iBlockedUids) {
            liveProfiles.values
                .filter {
                    !it.isBanned &&
                        it.resolvedUid.isNotBlank() &&
                        it.resolvedUid != viewModel.currentUserId &&
                        it.resolvedUid !in iBlockedUids &&
                        (it.displayName.isNotBlank() || it.username.isNotBlank())
                }
                .sortedWith(
                    compareByDescending<UserProfile> { prof ->
                        allThreads.any { !it.isGroup && prof.resolvedUid in it.participantIds }
                    }.thenBy { it.displayName.ifBlank { it.username }.lowercase() }
                )
        }
        NewGroupFlowDialog(
            db = viewModel.repository.db,
            currentUserId = viewModel.currentUserId,
            allUsers = groupCandidates,
            existingGroups = allThreads.filter { it.isGroup },
            liveProfiles = liveProfiles,
            onOpenExistingGroup = { chatId ->
                showNewGroupDialog = false
                onOpenChat(chatId)
            },
            onCreateGroup = { groupName, memberUids, avatarUri, disappearingSeconds, allowEditInfo, allowSendMsgs, allowAddMembers, onErr, onDone ->
                viewModel.createGroupChat(
                    groupName = groupName,
                    memberUids = memberUids,
                    avatarUri = avatarUri,
                    disappearingSeconds = disappearingSeconds,
                    allowMembersEditInfo = allowEditInfo,
                    allowMembersSendMessages = allowSendMsgs,
                    allowMembersAddMembers = allowAddMembers,
                    onError = onErr,
                    onCreated = { createdId ->
                        onDone(createdId)
                        selectedFilter = ChatFilter.ALL
                        searchQuery = ""
                        showSearch = false
                        onOpenChat(createdId)
                    },
                )
            },
            onDismiss = { showNewGroupDialog = false },
        )
    }

}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatThreadRow(
    db: com.google.firebase.firestore.FirebaseFirestore,
    thread: ChatThread,
    partner: UserProfile?,
    allProfiles: Map<String, UserProfile> = emptyMap(),
    myUid: String,
    myReadReceiptsEnabled: Boolean,
    isDark: Boolean,
    isBlocked: Boolean,
    isBlockedByPartner: Boolean = false,
    iBlockedPartner: Boolean = false,
    hasActiveStory: Boolean = false,
    allStoriesSeen: Boolean = false,
    isSelected: Boolean,
    isPinned: Boolean,
    isMuted: Boolean,
    isLocked: Boolean,
    isFav: Boolean,
    isInList: Boolean,
    draftText: String?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onAvatarClick: () -> Unit = {},
) {
    val isGroup = thread.isGroup
    val isTyping = !isBlocked && thread.typingUid.isNotBlank() && thread.typingUid != myUid
    val hasUnread = thread.hasUnreadFor(myUid)
    val isOutgoing = thread.lastMessageSenderId == myUid && thread.lastMessageText.isNotBlank()
    val isDeletedPreview = thread.lastMessageText.contains("deleted this message", ignoreCase = true) ||
        thread.lastMessageText.startsWith("⊘")
    val partnerName = thread.resolvedTitle(allProfiles, myUid)
    val rowBg = when {
        isSelected && !isDark -> Color(0xFFD9FDD3)
        isSelected && isDark -> Color(0xFF0E3D31)
        else -> Color.Transparent
    }
    val canShowOnlineDot = !isGroup && !isSelected && !isBlocked && partner?.isOnlineVisibleTo(myUid) == true

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("chat_row_${thread.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
                .testTag("chat_avatar_${thread.id}"),
            contentAlignment = Alignment.Center,
        ) {
            if (isGroup) {
                GroupAvatarBadge(
                    db = db,
                    thread = thread,
                    title = partnerName,
                    size = 54.dp,
                )
            } else if (hasActiveStory) {
                StoryRainbowRing(
                    size = 58.dp,
                    strokeWidth = 2.6.dp,
                    active = true,
                    seen = allStoriesSeen,
                ) {
                    LiveUserAvatar(
                        db = db,
                        profile = partner,
                        fallbackName = partnerName,
                        size = 46.dp,
                        showOnlineDot = false,
                        viewerUid = myUid,
                        isAdminViewer = false,
                        isMutualBlocked = iBlockedPartner,
                    )
                }
                if (canShowOnlineDot) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen),
                    )
                }
            } else {
                LiveUserAvatar(
                    db = db,
                    profile = partner,
                    fallbackName = partnerName,
                    size = 54.dp,
                    showOnlineDot = canShowOnlineDot,
                    viewerUid = myUid,
                    isAdminViewer = false,
                    isMutualBlocked = iBlockedPartner,
                )
            }
            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF00A884)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (isLocked) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "Locked",
                            tint = Color(0xFF0066FF),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        partnerName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isGroup && !iBlockedPartner && partner?.verified == true) {
                        Spacer(Modifier.width(5.dp))
                        BlueTickBadge(size = 15.dp)
                    }
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    formatRelativeTimestamp(thread.lastMessageAt ?: thread.updatedAt),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    color = if (hasUnread) Color(0xFF0066FF) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                when {
                    isBlockedByPartner -> {
                        Text(
                            text = "You have been blocked",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                            color = DangerRed,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    !draftText.isNullOrBlank() -> {
                        Text(
                            "Draft: ",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp),
                            color = Color(0xFF0066FF),
                        )
                        if (draftText.startsWith("Voice", ignoreCase = true)) {
                            Icon(
                                Icons.Filled.Mic,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp).padding(end = 2.dp),
                            )
                        }
                        Text(
                            draftText,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    isTyping -> {
                        val typerName = if (isGroup) {
                            allProfiles[thread.typingUid]?.displayName?.ifBlank { "Someone" } ?: "Someone"
                        } else ""
                        Text(
                            text = if (isGroup) "$typerName is typing…" else "typing…",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontWeight = FontWeight.Medium),
                            color = Color(0xFF0066FF),
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    isDeletedPreview -> {
                        Icon(
                            Icons.Filled.Block,
                            contentDescription = null,
                            tint = Color(0xFF64748B),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = thread.lastMessageText.removePrefix("⊘").trim(),
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, fontStyle = FontStyle.Italic),
                            color = Color(0xFF64748B),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    isOutgoing -> {
                        val rawStatus = thread.lastMessageStatus.ifBlank {
                            if (thread.unreadBy.isBlank() && thread.unreadCount == 0L && thread.unreadUids.isEmpty()) "read" else "sent"
                        }
                        val effectiveStatus = if (!isGroup && rawStatus == "read" && (!myReadReceiptsEnabled || partner?.readReceiptsEnabled == false)) {
                            "delivered"
                        } else {
                            rawStatus
                        }
                        val (statusIcon, statusTint, statusDesc) = when (effectiveStatus) {
                            "sending" -> Triple(Icons.Filled.Schedule, Color(0xFF64748B), "Sending")
                            "failed" -> Triple(Icons.Filled.ErrorOutline, Color(0xFFDC2626), "Failed")
                            "read" -> Triple(Icons.Filled.DoneAll, Color(0xFF0EA5E9), "Read")
                            "delivered" -> Triple(Icons.Filled.DoneAll, Color(0xFF64748B), "Delivered")
                            else -> Triple(Icons.Filled.Check, Color(0xFF64748B), "Sent")
                        }
                        Icon(
                            statusIcon,
                            contentDescription = statusDesc,
                            tint = statusTint,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        val outPreview = if (isGroup && thread.lastMessageText != "Group created") {
                            "You: ${thread.lastMessageText}"
                        } else {
                            thread.lastMessageText
                        }
                        Text(
                            text = outPreview,
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    thread.lastMessageText.isNotBlank() -> {
                        val inPreview = if (isGroup && thread.lastMessageSenderId.isNotBlank() && thread.lastMessageText != "Group created") {
                            val senderTitle = allProfiles[thread.lastMessageSenderId]?.displayName?.ifBlank {
                                allProfiles[thread.lastMessageSenderId]?.username?.let { "@$it" }
                            } ?: "Member"
                            "$senderTitle: ${thread.lastMessageText}"
                        } else {
                            thread.lastMessageText
                        }
                        Text(
                            text = inPreview,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                fontWeight = if (hasUnread) FontWeight.SemiBold else FontWeight.Normal,
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    isGroup -> {
                        Text(
                            text = "${thread.participantIds.size} members",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    !isBlocked && partner?.isOnlineVisibleTo(myUid) == true -> {
                        Text(
                            text = "Online",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = OnlineGreen,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    isBlocked -> {
                        Text(
                            text = "Blocked",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    else -> {
                        val partnerUsername = partner?.username.orEmpty()
                        if (partnerUsername.isNotBlank()) {
                            Text(
                                text = "@$partnerUsername",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (isInList) Icon(Icons.Outlined.Inventory2, contentDescription = "In list", tint = Color(0xFF0284C7), modifier = Modifier.size(15.dp).padding(end = 2.dp))
                if (isFav) Icon(Icons.Filled.Star, contentDescription = "Starred", tint = Color(0xFFF59E0B), modifier = Modifier.size(15.dp).padding(end = 2.dp))
                if (isMuted) Icon(Icons.Filled.NotificationsOff, contentDescription = "Muted", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp).padding(end = 2.dp))
                if (isPinned) Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp).padding(end = 2.dp))
                if (hasUnread) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF0066FF)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            thread.unreadCount.coerceAtLeast(1L).coerceAtMost(99).toString(),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 11.sp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserDirectoryRow(
    db: com.google.firebase.firestore.FirebaseFirestore,
    user: UserProfile,
    viewerUid: String,
    isAdminViewer: Boolean,
    showOnlineDot: Boolean = true,
    hasActiveStory: Boolean = false,
    allStoriesSeen: Boolean = false,
    onAvatarClick: () -> Unit = {},
    onClick: () -> Unit,
) {
    val canShowOnline = showOnlineDot && user.isOnlineVisibleTo(viewerUid, isAdminViewer)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("user_dir_${user.resolvedUid}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
                .testTag("user_dir_avatar_${user.resolvedUid}"),
            contentAlignment = Alignment.Center,
        ) {
            if (hasActiveStory) {
                StoryRainbowRing(
                    size = 52.dp,
                    strokeWidth = 2.4.dp,
                    active = true,
                    seen = allStoriesSeen,
                ) {
                    LiveUserAvatar(
                        db = db,
                        profile = user,
                        fallbackName = user.displayName,
                        size = 41.dp,
                        showOnlineDot = false,
                        viewerUid = viewerUid,
                        isAdminViewer = isAdminViewer,
                    )
                }
                if (canShowOnline) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(2.dp)
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(OnlineGreen),
                    )
                }
            } else {
                LiveUserAvatar(
                    db = db,
                    profile = user,
                    fallbackName = user.displayName,
                    size = 44.dp,
                    showOnlineDot = canShowOnline,
                    viewerUid = viewerUid,
                    isAdminViewer = isAdminViewer,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(user.displayName.ifBlank { user.username }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (user.verified) {
                    Spacer(Modifier.width(5.dp))
                    BlueTickBadge(size = 14.dp)
                }
            }
            Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
    }
}

internal fun formatRelativeTimestamp(ts: Timestamp?): String {
    val date = ts?.toDate() ?: return ""
    val now = Calendar.getInstance()
    val cal = Calendar.getInstance().apply { time = date }
    return when {
        now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR) ->
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(date)
        now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) - cal.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"
        else -> SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date)
    }
}

internal fun formatDateHeader(date: Date): String {
    val now = Calendar.getInstance()
    val cal = Calendar.getInstance().apply { time = date }
    return when {
        now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR) -> "Today"
        now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) && now.get(Calendar.DAY_OF_YEAR) - cal.get(Calendar.DAY_OF_YEAR) == 1 -> "Yesterday"
        else -> SimpleDateFormat("EEEE", Locale.getDefault()).format(date)
    }
}

private fun requestPinnedChatShortcut(
    context: Context,
    chatId: String,
    partnerName: String,
    onResult: (String) -> Unit,
) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        onResult("Shortcut saved for $partnerName")
        return
    }
    val intent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_VIEW
        putExtra("deep_link_route", "chat/$chatId")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val shortcut = ShortcutInfoCompat.Builder(context, "neonchat_$chatId")
        .setShortLabel(partnerName.take(20))
        .setLongLabel("Chat with $partnerName")
        .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
        .setIntent(intent)
        .build()
    val callbackIntent = PendingIntent.getBroadcast(
        context,
        chatId.hashCode(),
        Intent("com.example.SHORTCUT_PINNED"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    val ok = ShortcutManagerCompat.requestPinShortcut(context, shortcut, callbackIntent.intentSender)
    onResult(if (ok) "Chat shortcut requested for $partnerName" else "Shortcut saved for $partnerName")
}
