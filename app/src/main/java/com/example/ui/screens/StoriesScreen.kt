package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Announcement
import com.example.data.StoryItem
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.isStoryActive
import com.example.ui.NeonChatViewModel
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.OfflineStatusStrip
import com.example.ui.components.StoryRainbowRing
import com.example.ui.components.VersionedRemoteImage
import com.example.ui.theme.DangerRed
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StoryGradients
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesScreen(
    viewModel: NeonChatViewModel,
    onOpenAnnouncements: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val storiesState by viewModel.storiesState.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcementsState.collectAsStateWithLifecycle()
    val liveProfiles by viewModel.liveProfiles.collectAsStateWithLifecycle()
    val seenStoryIds by viewModel.seenStoryIds.collectAsStateWithLifecycle()
    val activeViewers by viewModel.activeStoryViewers.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val prefs by viewModel.chatPrefsState.collectAsStateWithLifecycle()
    val mutualBlockedUids by viewModel.mutualBlockedUids.collectAsStateWithLifecycle()

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f
    val chipBg = if (isDark) MaterialTheme.colorScheme.surfaceVariant else Color(0xFFF1F3F5)

    // Periodic 60s ticker so stories auto-remove the moment they pass 24 hours
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        viewModel.refreshStories()
        while (true) {
            delay(60_000L)
            nowMillis = System.currentTimeMillis()
        }
    }

    var viewingQueue by remember { mutableStateOf<List<StoryItem>>(emptyList()) }
    var viewingStartIndex by remember { mutableIntStateOf(0) }
    var viewingSession by remember { mutableIntStateOf(0) }
    var showAddStoryModal by remember { mutableStateOf(false) }
    var pickedStoryUri by remember { mutableStateOf<Uri?>(null) }
    var pickedIsVideo by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showTopMenu by remember { mutableStateOf(false) }
    var viewedExpanded by remember { mutableStateOf(true) }
    var hiddenExpanded by remember { mutableStateOf(false) }
    var hideMenuStory by remember { mutableStateOf<StoryItem?>(null) }
    var addUsernameInput by remember { mutableStateOf("") }
    var addUsernameBusy by remember { mutableStateOf(false) }
    var addUsernameFeedback by remember { mutableStateOf<String?>(null) }
    var addUsernameIsError by remember { mutableStateOf(false) }

    val myProfile = liveProfiles[viewModel.currentUserId]

    val mediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            pickedIsVideo = mime.startsWith("video/")
            pickedStoryUri = uri
        }
    }

    fun launchMediaPicker() {
        mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = {
                    Text(
                        text = "Updates",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            showSearch = !showSearch
                            if (!showSearch) searchQuery = ""
                        },
                        modifier = Modifier.testTag("updates_search_toggle"),
                    ) {
                        Icon(
                            if (showSearch) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = "Search updates",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showTopMenu = true },
                            modifier = Modifier.testTag("updates_more_menu"),
                        ) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = "Updates options",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Add photo or video story") },
                                onClick = { showTopMenu = false; launchMediaPicker() },
                            )
                            DropdownMenuItem(
                                text = { Text("Add text / @username story") },
                                onClick = { showTopMenu = false; showAddStoryModal = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Status privacy") },
                                onClick = { showTopMenu = false; showPrivacyDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("All announcements") },
                                onClick = { showTopMenu = false; onOpenAnnouncements() },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(bottom = 92.dp),
            ) {
                SmallFloatingActionButton(
                    onClick = { showAddStoryModal = true },
                    shape = RoundedCornerShape(14.dp),
                    containerColor = chipBg,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .size(46.dp)
                        .testTag("story_new_text_button"),
                ) {
                    Icon(
                        Icons.Filled.Edit,
                        contentDescription = "Create text or @username status",
                        modifier = Modifier.size(20.dp),
                    )
                }
                FloatingActionButton(
                    onClick = { launchMediaPicker() },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("story_new_photo_button"),
                ) {
                    Icon(
                        Icons.Outlined.PhotoCamera,
                        contentDescription = "Add photo or video status",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            OfflineStatusStrip(connectionState = connectionState)

            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search @username, status, or announcements…") },
                    singleLine = true,
                    shape = RoundedCornerShape(999.dp),
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("updates_search_input"),
                )
            }

            // Add friend by @username bar for mutual story visibility
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = addUsernameInput,
                    onValueChange = {
                        addUsernameInput = it.take(24)
                        if (addUsernameFeedback != null) addUsernameFeedback = null
                    },
                    placeholder = { Text("Add friend by @username…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("story_add_username_input"),
                )
                Button(
                    onClick = {
                        if (addUsernameBusy || addUsernameInput.isBlank()) return@Button
                        addUsernameBusy = true
                        addUsernameFeedback = null
                        viewModel.addStoryFriendByUsername(addUsernameInput) { isErr, msg ->
                            addUsernameBusy = false
                            addUsernameIsError = isErr
                            addUsernameFeedback = msg
                            if (!isErr) addUsernameInput = ""
                        }
                    },
                    enabled = !addUsernameBusy && addUsernameInput.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("story_add_username_button"),
                ) {
                    if (addUsernameBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text("Add", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            addUsernameFeedback?.let { feedback ->
                Text(
                    text = feedback,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (addUsernameIsError) DangerRed else Color(0xFF16A34A),
                    modifier = Modifier
                        .padding(horizontal = 18.dp, vertical = 2.dp)
                        .testTag("story_add_username_feedback"),
                )
            }

            if (uploadProgress != null && pickedStoryUri == null) {
                LinearProgressIndicator(color = NeonCyan, modifier = Modifier.fillMaxWidth())
                Text(
                    text = uploadProgress.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            when (val state = storiesState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NeonCyan)
                    }
                }
                is UiState.Error -> {
                    // Never show a fatal story load error; silently re-hydrate in the background
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = NeonCyan)
                    }
                }
                is UiState.Success -> {
                    // Enforce 24h auto-expiry, mutual block filtering, and strict mutual @username visibility
                    val myAddedUids = remember(myProfile?.storyContactUids, prefs.storyContactUids) {
                        (myProfile?.storyContactUids.orEmpty() + prefs.storyContactUids)
                            .filter { it.isNotBlank() && it != viewModel.currentUserId }
                            .toSet()
                    }
                    val mutualAddedUids = remember(myAddedUids, liveProfiles, viewModel.currentUserId) {
                        myAddedUids.filter { friendUid ->
                            viewModel.currentUserId in (liveProfiles[friendUid]?.storyContactUids.orEmpty())
                        }.toSet()
                    }
                    val activeStories = remember(
                        state.data,
                        nowMillis,
                        mutualBlockedUids,
                        mutualAddedUids,
                        viewModel.currentUserId,
                    ) {
                        state.data.filter { story ->
                            val isMine = story.authorId == viewModel.currentUserId
                            val isMutualFriend = story.authorId in mutualAddedUids
                            isStoryActive(story.expiresAt, story.createdAt, nowMillis) &&
                                story.authorId !in mutualBlockedUids &&
                                (isMine || isMutualFriend)
                        }
                    }
                    val q = searchQuery.trim().removePrefix("@").lowercase()
                    val filteredStories = activeStories.filter { story ->
                        if (q.isEmpty()) return@filter true
                        val author = liveProfiles[story.authorId]
                        author?.displayName?.lowercase()?.contains(q) == true ||
                            author?.usernameLower?.contains(q) == true ||
                            story.text.lowercase().contains(q)
                    }

                    val hiddenStories = filteredStories.filter {
                        it.authorId != viewModel.currentUserId && it.authorId in prefs.hiddenStoryAuthorIds
                    }
                    val visibleStories = filteredStories.filter { it !in hiddenStories }
                    val myStories = visibleStories.filter { it.authorId == viewModel.currentUserId }
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                    val otherStories = visibleStories.filter { it.authorId != viewModel.currentUserId }
                    val otherGroupedByAuthor = remember(otherStories) {
                        otherStories.groupBy { it.authorId }.mapValues { (_, list) ->
                            list.sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                        }
                    }
                    val recentStories = otherStories.filter { it.id !in seenStoryIds }
                    val viewedStories = otherStories.filter { it.id in seenStoryIds }

                    val announcements = (announcementsState as? UiState.Success)?.data.orEmpty().filter {
                        q.isEmpty() || it.title.lowercase().contains(q) || it.body.lowercase().contains(q)
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 200.dp),
                    ) {
                        // Top horizontal Stories Strip with 7-color rotating rainbow ring (HTML mockup)
                        item(key = "stories_rainbow_strip") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                // Add Story slot with green + badge
                                item(key = "strip_add") {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .width(72.dp)
                                            .clickable { launchMediaPicker() }
                                            .testTag("story_strip_add"),
                                    ) {
                                        Box(modifier = Modifier.size(66.dp)) {
                                            StoryRainbowRing(
                                                size = 66.dp,
                                                strokeWidth = 2.6.dp,
                                                active = myStories.isNotEmpty(),
                                                seen = false,
                                            ) {
                                                LiveUserAvatar(
                                                    db = viewModel.repository.db,
                                                    profile = myProfile,
                                                    fallbackName = viewModel.initialDisplayName,
                                                    size = 54.dp,
                                                    viewerUid = viewModel.currentUserId,
                                                    isAdminViewer = false,
                                                )
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.background)
                                                    .padding(2.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF22C55E)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    Icons.Filled.Add,
                                                    contentDescription = "Add story",
                                                    tint = Color.Black,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                        Spacer(Modifier.height(5.dp))
                                        Text(
                                            text = "Add story",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                // Owner "My status" bubble when active stories exist
                                if (myStories.isNotEmpty()) {
                                    item(key = "strip_my_status") {
                                        StripAuthorBubble(
                                            db = viewModel.repository.db,
                                            profile = myProfile,
                                            label = "My status",
                                            seen = false,
                                            viewerUid = viewModel.currentUserId,
                                            onClick = {
                                                viewingQueue = myStories
                                                viewingStartIndex = 0
                                                viewingSession += 1
                                            },
                                        )
                                    }
                                }

                                // Other users grouped by author with 7-color rotating ring for unseen stories
                                items(otherGroupedByAuthor.entries.toList(), key = { "strip_${it.key}" }) { (authorId, authorList) ->
                                    val authorProfile = liveProfiles[authorId]
                                    val allSeen = authorList.all { it.id in seenStoryIds }
                                    val firstUnseen = authorList.indexOfFirst { it.id !in seenStoryIds }.coerceAtLeast(0)
                                    val label = authorProfile?.displayName?.ifBlank { "@${authorProfile.username}" }
                                        ?: authorProfile?.username?.let { "@$it" }
                                        ?: "User"
                                    StripAuthorBubble(
                                        db = viewModel.repository.db,
                                        profile = authorProfile,
                                        label = label,
                                        seen = allSeen,
                                        viewerUid = viewModel.currentUserId,
                                        onClick = {
                                            viewingQueue = authorList
                                            viewingStartIndex = firstUnseen
                                            viewingSession += 1
                                        },
                                    )
                                }
                            }
                        }

                        item(key = "strip_divider") {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }

                        // Status header + circular Lock privacy chip
                        item(key = "status_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = "Status",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                    Text(
                                        text = "Uncropped photo/video • 24h auto-remove",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { showPrivacyDialog = true },
                                    modifier = Modifier.testTag("status_privacy_lock"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(chipBg),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Filled.Lock,
                                            contentDescription = "Status privacy",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Current user's own active stories (if any)
                        if (myStories.isNotEmpty()) {
                            item(key = "my_stories_label") {
                                SectionSubLabel(
                                    title = "My status (${myStories.size})",
                                    expanded = null,
                                    onClick = null,
                                )
                            }
                            items(myStories.indices.toList(), key = { "my_${myStories[it].id}" }) { idx ->
                                val story = myStories[idx]
                                StatusListRow(
                                    db = viewModel.repository.db,
                                    story = story,
                                    author = myProfile,
                                    isSeen = false,
                                    isOwn = true,
                                    onClick = {
                                        viewingQueue = myStories
                                        viewingStartIndex = idx
                                        viewingSession += 1
                                    },
                                    onLongClick = {},
                                )
                            }
                        }

                        // Recent / Unseen updates
                        if (recentStories.isNotEmpty()) {
                            item(key = "recent_label") {
                                SectionSubLabel(title = "Recent updates", expanded = null, onClick = null)
                            }
                            items(recentStories, key = { "rec_${it.id}" }) { story ->
                                val author = liveProfiles[story.authorId]
                                val authorQueue = otherGroupedByAuthor[story.authorId] ?: listOf(story)
                                val startIdx = authorQueue.indexOfFirst { it.id == story.id }.coerceAtLeast(0)
                                StatusListRow(
                                    db = viewModel.repository.db,
                                    story = story,
                                    author = author,
                                    isSeen = false,
                                    isOwn = false,
                                    onClick = {
                                        viewingQueue = authorQueue
                                        viewingStartIndex = startIdx
                                        viewingSession += 1
                                    },
                                    onLongClick = { hideMenuStory = story },
                                )
                            }
                        }

                        // Empty guidance when no mutual added friends have active stories
                        if (otherStories.isEmpty()) {
                            item(key = "mutual_empty_state") {
                                val emptyMsg = when {
                                    myAddedUids.isEmpty() ->
                                        "No usernames added yet. Add a friend by @username above to see stories once they add you back."
                                    mutualAddedUids.isEmpty() ->
                                        "Waiting for mutual add. Stories appear only after a friend you added also adds your @username."
                                    else ->
                                        "No active 24-hour status updates from your mutual friends right now."
                                }
                                Text(
                                    text = emptyMsg,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 18.dp)
                                        .testTag("stories_mutual_empty_msg"),
                                )
                            }
                        }

                        // Viewed updates collapsible section
                        if (viewedStories.isNotEmpty() || mutualAddedUids.isNotEmpty()) {
                            item(key = "viewed_header") {
                                SectionSubLabel(
                                    title = if (viewedStories.isEmpty()) "Viewed updates" else "Viewed updates (${viewedStories.size})",
                                    expanded = viewedExpanded,
                                    onClick = { viewedExpanded = !viewedExpanded },
                                )
                            }
                            if (viewedExpanded) {
                                if (viewedStories.isEmpty()) {
                                    item(key = "viewed_empty") {
                                        Text(
                                            text = "Viewed 24-hour updates will appear here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                        )
                                    }
                                } else {
                                    items(viewedStories, key = { "seen_${it.id}" }) { story ->
                                        val author = liveProfiles[story.authorId]
                                        val authorQueue = otherGroupedByAuthor[story.authorId] ?: listOf(story)
                                        val startIdx = authorQueue.indexOfFirst { it.id == story.id }.coerceAtLeast(0)
                                        StatusListRow(
                                            db = viewModel.repository.db,
                                            story = story,
                                            author = author,
                                            isSeen = true,
                                            isOwn = false,
                                            onClick = {
                                                viewingQueue = authorQueue
                                                viewingStartIndex = startIdx
                                                viewingSession += 1
                                            },
                                            onLongClick = { hideMenuStory = story },
                                        )
                                    }
                                }
                            }
                        }

                        // Hidden updates collapsible section
                        item(key = "hidden_header") {
                            SectionSubLabel(
                                title = if (hiddenStories.isEmpty()) "Hidden updates" else "Hidden updates (${hiddenStories.size})",
                                expanded = hiddenExpanded,
                                onClick = { hiddenExpanded = !hiddenExpanded },
                            )
                        }
                        if (hiddenExpanded) {
                            if (hiddenStories.isEmpty()) {
                                item(key = "hidden_empty") {
                                    Text(
                                        text = "Long-press any status row to hide updates from that user.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                    )
                                }
                            } else {
                                items(hiddenStories, key = { "hid_${it.id}" }) { story ->
                                    val author = liveProfiles[story.authorId]
                                    StatusListRow(
                                        db = viewModel.repository.db,
                                        story = story,
                                        author = author,
                                        isSeen = true,
                                        isOwn = false,
                                        isHidden = true,
                                        onClick = {
                                            viewingQueue = listOf(story)
                                            viewingStartIndex = 0
                                            viewingSession += 1
                                        },
                                        onLongClick = { hideMenuStory = story },
                                    )
                                }
                            }
                        }

                        item(key = "channels_divider") {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(vertical = 10.dp),
                            )
                        }

                        // Channels / Official Announcements section
                        item(key = "channels_header") {
                            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Channels",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                    TextButton(onClick = onOpenAnnouncements) {
                                        Text("See all")
                                    }
                                }
                                Text(
                                    text = "Stay updated on topics that matter to you. Announcements from NeonChat appear here.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp, lineHeight = 19.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (announcements.isNotEmpty()) {
                            items(announcements.take(3), key = { "ann_${it.id}" }) { ann ->
                                ChannelAnnouncementRow(ann = ann, onClick = onOpenAnnouncements)
                            }
                        }
                    }
                }
            }
        }
    }

    // Long-press Hide/Unhide author dialog
    hideMenuStory?.let { target ->
        val author = liveProfiles[target.authorId]
        val isHidden = target.authorId in prefs.hiddenStoryAuthorIds
        val label = author?.let { "@${it.username}" } ?: "this user"
        AlertDialog(
            onDismissRequest = { hideMenuStory = null },
            title = { Text(if (isHidden) "Unhide status updates?" else "Hide status updates?") },
            text = {
                Text(
                    if (isHidden) "Updates from $label will appear in your Recent and Viewed lists again."
                    else "New status updates from $label will be tucked under Hidden updates."
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.chatPrefs.toggleHiddenStoryAuthor(target.authorId)
                    hideMenuStory = null
                }) {
                    Text(if (isHidden) "Unhide" else "Hide")
                }
            },
            dismissButton = {
                TextButton(onClick = { hideMenuStory = null }) { Text("Cancel") }
            },
        )
    }

    // Status Privacy dialog (lock chip)
    if (showPrivacyDialog) {
        val addedFriendUids = remember(myProfile?.storyContactUids, prefs.storyContactUids) {
            (myProfile?.storyContactUids.orEmpty() + prefs.storyContactUids)
                .filter { it.isNotBlank() && it != viewModel.currentUserId }
                .distinct()
        }
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Status Privacy") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Stories are only visible between mutual @username connections (both users must add each other). All updates auto-expire after 24 hours.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Text(
                        "Added usernames (${addedFriendUids.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (addedFriendUids.isEmpty()) {
                        Text(
                            "No friends added yet. Use the @username box on the Updates screen to add friends.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        addedFriendUids.forEach { uid ->
                            val p = liveProfiles[uid]
                            val isMutual = viewModel.currentUserId in (p?.storyContactUids.orEmpty())
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = p?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: uid.take(10),
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (isMutual) "Mutual — stories visible" else "Pending — waiting for add back",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isMutual) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { viewModel.removeStoryFriend(uid) }) {
                                    Text("Remove")
                                }
                            }
                        }
                    }
                    if (prefs.hiddenStoryAuthorIds.isNotEmpty()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        Text(
                            "Hidden authors on this device: ${prefs.hiddenStoryAuthorIds.size}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        prefs.hiddenStoryAuthorIds.forEach { uid ->
                            val p = liveProfiles[uid]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(p?.let { "@${it.username}" } ?: uid.take(8), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { viewModel.chatPrefs.toggleHiddenStoryAuthor(uid) }) {
                                    Text("Unhide")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Done") }
            },
        )
    }

    // Add Text / @username Story modal
    if (showAddStoryModal) {
        val defaultHandle = myProfile?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: ""
        var handleInput by remember { mutableStateOf(defaultHandle) }
        var caption by remember { mutableStateOf("") }
        var selectedGrad by remember { mutableIntStateOf(0) }

        AlertDialog(
            onDismissRequest = { showAddStoryModal = false },
            title = { Text("Add Text Story") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val grad = StoryGradients.getOrElse(selectedGrad) { StoryGradients.first() }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(grad.first, grad.second)))
                            .padding(14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (handleInput.isNotBlank()) {
                                val normalized = if (handleInput.trim().startsWith("@")) handleInput.trim() else "@${handleInput.trim()}"
                                Text(
                                    text = normalized,
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Spacer(Modifier.height(4.dp))
                            }
                            Text(
                                text = caption.ifBlank { "Preview your 24h status…" },
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StoryGradients.forEachIndexed { idx, pair ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(pair.first, pair.second)))
                                    .border(
                                        width = if (idx == selectedGrad) 2.5.dp else 1.dp,
                                        color = if (idx == selectedGrad) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedGrad = idx },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = handleInput,
                        onValueChange = { handleInput = it.take(24) },
                        label = { Text("@username tag (optional)") },
                        placeholder = { Text("@ayazbugti") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("story_username_input"),
                    )
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it.take(280) },
                        label = { Text("Story text or caption…") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("text_story_input"),
                    )
                    OutlinedButton(
                        onClick = {
                            showAddStoryModal = false
                            launchMediaPicker()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pick Photo or Video Instead")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = caption.isNotBlank(),
                    onClick = {
                        val trimmedHandle = handleInput.trim()
                        val myOwnHandle = myProfile?.username?.let { "@$it" }.orEmpty()
                        val finalText = if (trimmedHandle.isNotBlank() && !trimmedHandle.equals(myOwnHandle, ignoreCase = true)) {
                            val tag = if (trimmedHandle.startsWith("@")) trimmedHandle else "@$trimmedHandle"
                            "$tag — ${caption.trim()}"
                        } else {
                            caption.trim()
                        }
                        viewModel.postTextStory(finalText, selectedGrad) { showAddStoryModal = false }
                    },
                    modifier = Modifier.testTag("save_story_button"),
                ) { Text("Add Story") }
            },
            dismissButton = {
                TextButton(onClick = { showAddStoryModal = false }) { Text("Cancel") }
            },
        )
    }

    // Fullscreen Dark Story Editor (two layouts: Photo vs Video)
    pickedStoryUri?.let { uri ->
        StoryEditorDialog(
            mediaUri = uri,
            isVideo = pickedIsVideo,
            isUploading = uploadProgress != null,
            uploadLabel = uploadProgress,
            mentionCandidates = liveProfiles.values.filter { it.uid != viewModel.currentUserId },
            onDismiss = {
                pickedStoryUri = null
                pickedIsVideo = false
            },
            onPickAnother = { launchMediaPicker() },
            onPublish = { caption, rotationDeg, cropContain, audience, editedBitmap, videoOptions, onError ->
                if (pickedIsVideo) {
                    viewModel.postVideoStory(
                        uri = uri,
                        caption = caption,
                        rotationDeg = rotationDeg,
                        cropContain = cropContain,
                        audience = audience,
                        trimStartMs = videoOptions.trimStartMs,
                        trimEndMs = videoOptions.trimEndMs,
                        durationMs = videoOptions.durationMs,
                        muteVideo = videoOptions.muteVideo,
                        customAudioUri = videoOptions.customAudioUri,
                        onError = onError,
                        onDone = {
                            pickedStoryUri = null
                            pickedIsVideo = false
                        },
                    )
                } else {
                    viewModel.postImageStory(
                        uri = uri,
                        caption = caption,
                        rotationDeg = rotationDeg,
                        cropContain = cropContain,
                        audience = audience,
                        editedBitmap = editedBitmap,
                        onError = onError,
                        onDone = {
                            pickedStoryUri = null
                            pickedIsVideo = false
                        },
                    )
                }
            },
        )
    }

    // Fullscreen Story Viewer matching Screenshots 2 & 3
    if (viewingQueue.isNotEmpty()) {
        androidx.compose.runtime.key(viewingSession) {
            StoryViewerDialog(
                queue = viewingQueue,
                initialIndex = viewingStartIndex,
                viewModel = viewModel,
                liveProfiles = liveProfiles,
                viewers = activeViewers,
                onDismiss = {
                    viewingQueue = emptyList()
                    viewingStartIndex = 0
                },
            )
        }
    }
}

@Composable
private fun StripAuthorBubble(
    db: com.google.firebase.firestore.FirebaseFirestore,
    profile: UserProfile?,
    label: String,
    seen: Boolean,
    viewerUid: String,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(72.dp)
            .clickable(onClick = onClick),
    ) {
        StoryRainbowRing(
            size = 66.dp,
            strokeWidth = 3.dp,
            active = true,
            seen = seen,
        ) {
            LiveUserAvatar(
                db = db,
                profile = profile,
                fallbackName = label,
                size = 54.dp,
                viewerUid = viewerUid,
                isAdminViewer = false,
            )
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
            color = if (seen) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SectionSubLabel(
    title: String,
    expanded: Boolean?,
    onClick: (() -> Unit)?,
) {
    val modifier = if (onClick != null) {
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
    } else {
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (expanded != null) {
            Icon(
                imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatusListRow(
    db: com.google.firebase.firestore.FirebaseFirestore,
    story: StoryItem,
    author: UserProfile?,
    isSeen: Boolean,
    isOwn: Boolean,
    isHidden: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val title = when {
        isOwn -> "My status"
        author != null && author.username.isNotBlank() -> "@${author.username}"
        else -> author?.displayName?.ifBlank { "NeonChat User" } ?: "NeonChat User"
    }
    val subtitle = buildString {
        append(formatRelativeTimestamp(story.createdAt).ifBlank { "Just now" })
        if (story.storyType == "VIDEO") append(" • Video")
        if (story.audience == "CLOSE_FRIENDS") append(" • Close friends")
        if (story.text.isNotBlank()) {
            append(" • ")
            append(story.text.take(36))
        }
    }
    val grad = StoryGradients.getOrElse(story.gradientIndex.toInt()) { StoryGradients.first() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 9.dp)
            .testTag("story_card_${story.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StoryRainbowRing(
            size = 56.dp,
            strokeWidth = 2.6.dp,
            active = !isHidden,
            seen = isSeen || isHidden,
        ) {
            when (story.storyType) {
                "IMAGE" -> {
                    VersionedRemoteImage(
                        db = db,
                        imageUrl = story.imageUrl,
                        mediaDocPath = story.mediaDocPath,
                        mediaVersion = story.mediaVersion,
                        updatedAtMillis = story.createdAt?.toDate()?.time ?: 0L,
                        contentDescription = "Story thumbnail",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                    )
                }
                "VIDEO" -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Color(0xFF111827)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "Video story",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(grad.first, grad.second))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = story.text.take(2).uppercase(),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isHidden) {
            Icon(
                Icons.Filled.VisibilityOff,
                contentDescription = "Hidden",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ChannelAnnouncementRow(
    ann: Announcement,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Campaign,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = ann.title.ifBlank { "NeonChat Update" },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = ann.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
