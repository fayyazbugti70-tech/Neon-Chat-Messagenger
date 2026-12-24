package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatMediaHelper
import com.example.data.ChatMessage
import com.example.data.ConnectionState
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.VoicePlayerHelper
import com.example.data.VoiceRecorderHelper
import com.example.data.isUserBlockedBy
import com.example.ui.NeonChatViewModel
import com.example.ui.components.BlueTickBadge
import com.example.ui.components.ChatVideoThumbnail
import com.example.ui.components.DoodleWallpaperBackground
import com.example.ui.components.FullScreenMediaViewerDialog
import com.example.ui.components.LiveUserAvatar
import com.example.ui.components.NeonIcons
import com.example.ui.components.OfflineStatusStrip
import com.example.ui.components.SendPhotoConfirmChip
import com.example.ui.components.VersionedRemoteImage
import com.example.ui.components.ViewOnceMessageChip
import com.example.ui.components.ViewOnceToggleButton
import com.example.ui.components.VoiceBubbleContent
import com.example.ui.components.VoiceRecorderDock
import com.example.ui.components.WhatsAppGreen
import com.example.ui.theme.DangerRed
import com.example.ui.theme.SkyBlue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_EMOJIS = listOf("😊", "😂", "❤️", "🔥", "👍", "🙏", "😍", "🎉", "🤫", "👀")
private val SELECTION_STRIP_COLOR = Color(0x4710B981)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    chatId: String,
    viewModel: NeonChatViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.4f

    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val myProfileState by viewModel.myProfileState.collectAsStateWithLifecycle()
    val liveProfiles by viewModel.liveProfiles.collectAsStateWithLifecycle()
    val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val prefs by viewModel.chatPrefsState.collectAsStateWithLifecycle()
    val iBlockedUids by viewModel.iBlockedUids.collectAsStateWithLifecycle()
    val blockedByUids by viewModel.blockedByUids.collectAsStateWithLifecycle()
    val mutualBlockedUids by viewModel.mutualBlockedUids.collectAsStateWithLifecycle()
    val locallyOpenedViewOnceIds by viewModel.locallyOpenedViewOnceIds.collectAsStateWithLifecycle()
    val translatingMessages by viewModel.translatingMessages.collectAsStateWithLifecycle()

    val recorder = remember { VoiceRecorderHelper(context) }
    var isRecording by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var oneSeenEnabled by remember { mutableStateOf(false) }
    var voiceViewOnce by remember { mutableStateOf(false) }
    val waveform = remember { mutableStateListOf<Float>() }
    var playingMsgId by remember { mutableStateOf<String?>(null) }

    var draft by remember(chatId) { mutableStateOf(prefs.drafts[chatId].orEmpty()) }
    var showEmojiStrip by remember { mutableStateOf(false) }
    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingMediaKind by remember { mutableStateOf("IMAGE") }
    var pendingMediaName by remember { mutableStateOf("") }
    var showMediaPickerMenu by remember { mutableStateOf(false) }
    var fullscreenMediaMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageKeys by remember(chatId) { mutableStateOf<Set<String>>(emptySet()) }
    var showSelectionMenu by remember { mutableStateOf(false) }
    var replyingToMessage by remember(chatId) { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var infoMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showForwardDialog by remember { mutableStateOf(false) }
    var showVerifyCodeDialog by remember { mutableStateOf(false) }
    var activeViewOnceMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var reportMessageTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showPrivacyNoticeDialog by remember { mutableStateOf(false) }
    var showGroupInfoDialog by remember { mutableStateOf(false) }
    var showLeaveGroupDialog by remember { mutableStateOf(false) }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                draft = if (draft.isBlank()) spoken.take(1500) else "${draft.trimEnd()} $spoken".take(1500)
                showEmojiStrip = false
            }
        }
    }

    BackHandler {
        if (fullscreenMediaMsg != null) {
            fullscreenMediaMsg = null
        } else if (activeViewOnceMsg != null) {
            val target = activeViewOnceMsg
            VoicePlayerHelper.stop()
            activeViewOnceMsg = null
            if (target != null) viewModel.markViewOnceOpened(chatId, target)
        } else if (selectedMessageKeys.isNotEmpty()) {
            selectedMessageKeys = emptySet()
            showSelectionMenu = false
        } else if (replyingToMessage != null) {
            replyingToMessage = null
        } else if (isRecording) {
            recorder.cancel()
            isRecording = false
        } else {
            viewModel.chatPrefs.saveDraft(chatId, draft)
            onBack()
        }
    }

    LaunchedEffect(chatId) { viewModel.setActiveChat(chatId) }
    DisposableEffect(chatId) {
        onDispose {
            viewModel.chatPrefs.saveDraft(chatId, draft)
            viewModel.setTyping(chatId, false)
            viewModel.setActiveChat(null)
            recorder.cancel()
            VoicePlayerHelper.stop()
        }
    }

    LaunchedEffect(isRecording, isPaused) {
        if (isRecording && !isPaused) {
            var tick = 0
            while (isRecording && !isPaused) {
                waveform.add(recorder.readAmplitudeNormalized())
                delay(180)
                tick += 180
                if (tick >= 1000) {
                    recordSeconds++
                    tick = 0
                    if (recordSeconds >= 60) {
                        isPaused = true
                        recorder.pause()
                    }
                }
            }
        }
    }

    val startVoiceRecording: () -> Unit = {
        waveform.clear()
        recordSeconds = 0
        isPaused = false
        voiceViewOnce = oneSeenEnabled
        showEmojiStrip = false
        recorder.start().onSuccess { isRecording = true }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceRecording()
    }

    val handlePickedMedia: (Uri?) -> Unit = { uri ->
        if (uri != null) {
            val mime = runCatching { context.contentResolver.getType(uri).orEmpty() }.getOrDefault("")
            pendingMediaKind = when {
                mime.startsWith("video/") -> "VIDEO"
                mime.startsWith("audio/") -> "AUDIO"
                else -> "IMAGE"
            }
            pendingMediaName = if (pendingMediaKind == "AUDIO") {
                ChatMediaHelper.queryDisplayName(context, uri, "Audio file")
            } else {
                ""
            }
            pendingPhotoUri = uri
        }
    }

    val mediaGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> handlePickedMedia(uri) }

    val openDocumentMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> handlePickedMedia(uri) }

    val currentChat = (chatsState as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
    val isGroup = currentChat?.isGroup == true
    val partnerId = if (isGroup) null else currentChat?.partnerUid(viewModel.currentUserId)?.takeIf { it.isNotBlank() }
    var presenceNowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(partnerId, isGroup, currentChat?.participantIds) {
        if (isGroup) {
            currentChat?.participantIds
                ?.filter { it.isNotBlank() && it != viewModel.currentUserId }
                ?.forEach { viewModel.ensureProfileSynced(it) }
        } else if (!partnerId.isNullOrBlank()) {
            viewModel.ensureProfileSynced(partnerId)
            while (true) {
                delay(15_000L)
                presenceNowMs = System.currentTimeMillis()
            }
        }
    }
    val blockedByMap by viewModel.blockedByMap.collectAsStateWithLifecycle()
    val partner = partnerId?.let { liveProfiles[it] }
    val partnerName = partner?.displayName?.ifBlank { "@${partner.username}" } ?: "NeonChat"
    val chatTitle = currentChat?.resolvedTitle(liveProfiles, viewModel.currentUserId) ?: partnerName
    val iBlocked = !isGroup && partnerId != null && partnerId in iBlockedUids
    val theyBlocked = !isGroup && partnerId != null && isUserBlockedBy(viewModel.currentUserId, partnerId, blockedByMap)
    val isBlockedEitherWay = iBlocked || theyBlocked
    val isReadOnlyGroup = isGroup && currentChat?.allowMembersSendMessages == false && currentChat.isAdmin(viewModel.currentUserId) == false
    val typingUid = currentChat?.typingUid?.takeIf { it.isNotBlank() && it != viewModel.currentUserId }
    val isPartnerTyping = !isBlockedEitherWay && typingUid != null
    val typerName = typingUid?.let { uid ->
        liveProfiles[uid]?.displayName?.ifBlank { "@${liveProfiles[uid]?.username}" }
    }.orEmpty()
    val myReadReceipts = (myProfileState as? UiState.Success)?.data?.readReceiptsEnabled != false
    val receiptsActive = if (isGroup) myReadReceipts else (myReadReceipts && (partner?.readReceiptsEnabled != false))

    LaunchedEffect(theyBlocked) {
        if (theyBlocked) {
            viewModel.showToast("You have been blocked")
            onBack()
        }
    }

    LaunchedEffect(isBlockedEitherWay, isReadOnlyGroup) {
        if (isBlockedEitherWay || isReadOnlyGroup) {
            pendingPhotoUri = null
            replyingToMessage = null
            showEmojiStrip = false
            if (isRecording) {
                recorder.cancel()
                isRecording = false
                recordSeconds = 0
                waveform.clear()
            }
        }
    }

    LaunchedEffect(currentChat?.id, messagesState, isBlockedEitherWay) {
        if (isBlockedEitherWay) return@LaunchedEffect
        val chat = currentChat ?: return@LaunchedEffect
        val list = (messagesState as? UiState.Success)?.data ?: return@LaunchedEffect
        viewModel.markChatRead(chat, list)
    }

    LaunchedEffect(draft, chatId, isBlockedEitherWay, isReadOnlyGroup) {
        if (!isBlockedEitherWay && !isReadOnlyGroup && draft.isNotBlank()) {
            viewModel.setTyping(chatId, true)
            delay(2500)
            viewModel.setTyping(chatId, false)
        } else {
            viewModel.setTyping(chatId, false)
        }
    }

    val listState = rememberLazyListState()
    val allThreads = (chatsState as? UiState.Success)?.data.orEmpty()
    val visibleMessages = remember(messagesState, prefs.hiddenMessageIds) {
        (messagesState as? UiState.Success)?.data
            ?.filterNot { it.id.isNotBlank() && it.id in prefs.hiddenMessageIds }
            .orEmpty()
    }
    val selectedMessages = remember(visibleMessages, selectedMessageKeys) {
        visibleMessages.filter { messageSelectionKey(it) in selectedMessageKeys }
    }
    LaunchedEffect(visibleMessages) {
        if (selectedMessageKeys.isNotEmpty()) {
            val validKeys = visibleMessages.map(::messageSelectionKey).toSet()
            val cleaned = selectedMessageKeys.intersect(validKeys)
            if (cleaned != selectedMessageKeys) selectedMessageKeys = cleaned
        }
    }
    val messageCount = visibleMessages.size
    LaunchedEffect(messageCount) {
        if (messageCount > 0) listState.animateScrollToItem(messageCount - 1)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            if (selectedMessages.isNotEmpty()) {
                val singleSelected = selectedMessages.singleOrNull()
                val canReply = singleSelected != null && !singleSelected.deleted
                val canEdit = singleSelected != null &&
                    singleSelected.senderId == viewModel.currentUserId &&
                    !singleSelected.deleted &&
                    !singleSelected.viewOnce &&
                    singleSelected.messageType == "TEXT" &&
                    singleSelected.id.isNotBlank() &&
                    !singleSelected.id.startsWith("tmp_")
                val canForward = selectedMessages.any { !it.deleted && !it.viewOnce && it.text.isNotBlank() }
                val nonDeletedServer = selectedMessages.filter { !it.deleted && it.id.isNotBlank() && !it.id.startsWith("tmp_") }
                val allStarred = nonDeletedServer.isNotEmpty() && nonDeletedServer.all { it.starred }
                val allPinned = nonDeletedServer.isNotEmpty() && nonDeletedServer.all { it.pinned }
                val canCopy = selectedMessages.any { !it.deleted && !it.viewOnce && it.text.isNotBlank() }
                val canTranslate = selectedMessages.any {
                    !it.deleted && !it.viewOnce && it.id.isNotBlank() && !it.id.startsWith("tmp_") &&
                        ((it.messageType == "VOICE" && it.mediaDocPath.isNotBlank()) || it.text.isNotBlank())
                }

                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    navigationIcon = {
                        IconButton(
                            onClick = { selectedMessageKeys = emptySet(); showSelectionMenu = false },
                            modifier = Modifier.testTag("msg_selection_close"),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Clear selection")
                        }
                    },
                    title = {
                        Text(
                            text = "${selectedMessages.size}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    },
                    actions = {
                        if (canReply) {
                            IconButton(
                                onClick = {
                                    replyingToMessage = singleSelected
                                    selectedMessageKeys = emptySet()
                                },
                                modifier = Modifier.testTag("msg_selection_reply"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = "Reply")
                            }
                        }
                        if (canEdit) {
                            IconButton(
                                onClick = {
                                    editingMessage = singleSelected
                                    selectedMessageKeys = emptySet()
                                },
                                modifier = Modifier.testTag("msg_selection_edit"),
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit message")
                            }
                        }
                        IconButton(
                            onClick = {
                                viewModel.deleteSelectedMessages(chatId, selectedMessages, visibleMessages.lastOrNull()?.id)
                                selectedMessageKeys = emptySet()
                            },
                            modifier = Modifier.testTag("msg_selection_delete"),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete selected")
                        }
                        if (canForward) {
                            IconButton(
                                onClick = { showForwardDialog = true },
                                modifier = Modifier.testTag("msg_selection_forward"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Forward, contentDescription = "Forward")
                            }
                        }
                        Box {
                            IconButton(
                                onClick = { showSelectionMenu = true },
                                modifier = Modifier.testTag("msg_selection_more"),
                            ) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "More actions")
                            }
                            DropdownMenu(
                                expanded = showSelectionMenu,
                                onDismissRequest = { showSelectionMenu = false },
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surface,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Verify security code") },
                                    modifier = Modifier.testTag("msg_menu_verify"),
                                    onClick = {
                                        showSelectionMenu = false
                                        selectedMessageKeys = emptySet()
                                        showVerifyCodeDialog = true
                                    },
                                )
                                if (nonDeletedServer.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(if (allStarred) "Unstar" else "Star") },
                                        modifier = Modifier.testTag("msg_menu_star"),
                                        onClick = {
                                            showSelectionMenu = false
                                            viewModel.toggleStarMessages(chatId, nonDeletedServer)
                                            selectedMessageKeys = emptySet()
                                        },
                                    )
                                }
                                if (singleSelected != null) {
                                    DropdownMenuItem(
                                        text = { Text("Info") },
                                        modifier = Modifier.testTag("msg_menu_info"),
                                        onClick = {
                                            showSelectionMenu = false
                                            infoMessage = singleSelected
                                            selectedMessageKeys = emptySet()
                                        },
                                    )
                                }
                                if (canCopy) {
                                    DropdownMenuItem(
                                        text = { Text("Copy") },
                                        modifier = Modifier.testTag("msg_menu_copy"),
                                        onClick = {
                                            showSelectionMenu = false
                                            val joined = selectedMessages
                                                .filter { !it.deleted && !it.viewOnce && it.text.isNotBlank() }
                                                .joinToString("\n") { it.text }
                                            if (joined.isNotBlank()) {
                                                clipboard.setText(AnnotatedString(joined))
                                                viewModel.showToast("Copied")
                                            }
                                            selectedMessageKeys = emptySet()
                                        },
                                    )
                                }
                                if (nonDeletedServer.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(if (allPinned) "Unpin" else "Pin") },
                                        modifier = Modifier.testTag("msg_menu_pin"),
                                        onClick = {
                                            showSelectionMenu = false
                                            viewModel.togglePinMessages(chatId, nonDeletedServer)
                                            selectedMessageKeys = emptySet()
                                        },
                                    )
                                }
                                if (canTranslate) {
                                    DropdownMenuItem(
                                        text = { Text("Translate to English") },
                                        modifier = Modifier.testTag("msg_menu_translate_en"),
                                        onClick = {
                                            showSelectionMenu = false
                                            viewModel.translateMessages(chatId, selectedMessages, "en")
                                            selectedMessageKeys = emptySet()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Translate to Urdu") },
                                        modifier = Modifier.testTag("msg_menu_translate_ur"),
                                        onClick = {
                                            showSelectionMenu = false
                                            viewModel.translateMessages(chatId, selectedMessages, "ur")
                                            selectedMessageKeys = emptySet()
                                        },
                                    )
                                }
                                if (singleSelected != null &&
                                    singleSelected.senderId != viewModel.currentUserId &&
                                    !singleSelected.deleted &&
                                    liveProfiles[singleSelected.senderId]?.isProtectedAccount != true
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Report to Admin", color = DangerRed) },
                                        modifier = Modifier.testTag("msg_menu_report"),
                                        onClick = {
                                            showSelectionMenu = false
                                            reportMessageTarget = singleSelected
                                            selectedMessageKeys = emptySet()
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    navigationIcon = {
                        IconButton(onClick = { viewModel.chatPrefs.saveDraft(chatId, draft); onBack() }, modifier = Modifier.testTag("chat_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to chats")
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .then(
                                    if (isGroup && currentChat != null) {
                                        Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { showGroupInfoDialog = true }
                                            .padding(vertical = 2.dp, horizontal = 2.dp)
                                    } else {
                                        Modifier
                                    }
                                )
                                .testTag("chat_clean_header"),
                        ) {
                            if (isGroup && currentChat != null) {
                                GroupAvatarBadge(
                                    db = viewModel.repository.db,
                                    thread = currentChat,
                                    title = chatTitle,
                                    size = 40.dp,
                                )
                            } else {
                                LiveUserAvatar(
                                    db = viewModel.repository.db,
                                    profile = partner,
                                    fallbackName = partnerName,
                                    size = 40.dp,
                                    showOnlineDot = !isBlockedEitherWay,
                                    viewerUid = viewModel.currentUserId,
                                    isAdminViewer = false,
                                    isMutualBlocked = iBlocked,
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(chatTitle, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!isGroup && !iBlocked && partner?.verified == true) {
                                        Spacer(modifier = Modifier.width(5.dp))
                                        BlueTickBadge(size = 15.dp)
                                    }
                                }
                                val partnerOnlineVisible = !isGroup && !isBlockedEitherWay && (
                                    partner?.isOnlineVisibleTo(
                                        viewerUid = viewModel.currentUserId,
                                        isAdminViewer = false,
                                        nowMs = presenceNowMs,
                                    ) == true
                                )
                                val disappearingSec = currentChat?.disappearingSeconds ?: 0L
                                val sub = when {
                                    isGroup && isPartnerTyping -> if (typerName.isNotBlank()) "$typerName is typing…" else "typing…"
                                    isGroup -> buildString {
                                        append("${currentChat?.participantIds?.size ?: 0} members")
                                        if (disappearingSec > 0L) {
                                            append(" · ${disappearingDurationLabel(disappearingSec)}")
                                        }
                                    }
                                    theyBlocked -> "You have been blocked"
                                    iBlocked -> "Blocked"
                                    isPartnerTyping -> "typing…"
                                    partnerOnlineVisible -> "Online"
                                    else -> "Offline"
                                }
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isPartnerTyping || partnerOnlineVisible) WhatsAppGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.testTag("chat_room_menu_button")) {
                                Icon(Icons.Filled.MoreVert, contentDescription = "Chat options")
                            }
                            DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                if (isGroup && currentChat != null) {
                                    DropdownMenuItem(
                                        text = { Text("Group info") },
                                        modifier = Modifier.testTag("chat_room_group_info"),
                                        onClick = {
                                            showOverflowMenu = false
                                            showGroupInfoDialog = true
                                        },
                                    )
                                }
                                DropdownMenuItem(text = { Text("Verify security code") }, onClick = { showOverflowMenu = false; showVerifyCodeDialog = true })
                                DropdownMenuItem(
                                    text = { Text("Clear chat") },
                                    modifier = Modifier.testTag("chat_room_clear_chat"),
                                    onClick = {
                                        showOverflowMenu = false
                                        selectedMessageKeys = emptySet()
                                        replyingToMessage = null
                                        editingMessage = null
                                        infoMessage = null
                                        pendingPhotoUri = null
                                        playingMsgId = null
                                        viewModel.clearChats(listOf(chatId))
                                    },
                                )
                                if (isGroup && currentChat != null && currentChat.participantIds.size > 1) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "Leave group",
                                                color = DangerRed,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        },
                                        modifier = Modifier.testTag("chat_room_leave_group"),
                                        onClick = {
                                            showOverflowMenu = false
                                            showLeaveGroupDialog = true
                                        },
                                    )
                                }
                                if (partnerId != null) {
                                    DropdownMenuItem(
                                        text = { Text(if (iBlocked) "Unblock" else "Block") },
                                        modifier = Modifier.testTag("chat_room_block_toggle"),
                                        onClick = {
                                            showOverflowMenu = false
                                            viewModel.setBlockState(partnerId, !iBlocked)
                                        },
                                    )
                                    if (partner?.isProtectedAccount != true) {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Report",
                                                    color = Color(0xFFD92D20),
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                            },
                                            modifier = Modifier.testTag("chat_room_report_menu_item"),
                                            onClick = {
                                                showOverflowMenu = false
                                                viewModel.submitReport(
                                                    category = "REPORT",
                                                    subject = "Reported user",
                                                    details = "Reported from chat header menu",
                                                    targetUid = partnerId,
                                                )
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (isBlockedEitherWay) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .let { base ->
                                if (iBlocked && partnerId != null) {
                                    base
                                        .clickable { viewModel.setBlockState(partnerId, false) }
                                        .testTag("chat_blocked_unblock_bar")
                                } else {
                                    base.testTag("chat_blocked_notice_bar")
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Filled.Block,
                            contentDescription = "Blocked",
                            tint = DangerRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (iBlocked) {
                                "You blocked this contact. Tap to unblock"
                            } else {
                                "You have been blocked"
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else if (isReadOnlyGroup) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .testTag("chat_readonly_group_bar"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = "Admins only",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Only admins can send messages",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else if (isRecording) {
                VoiceRecorderDock(
                    durationSec = recordSeconds,
                    isPaused = isPaused,
                    viewOnce = voiceViewOnce,
                    waveform = waveform,
                    onTogglePreview = {
                        if (isPaused) {
                            recorder.resume()
                            isPaused = false
                        } else {
                            recorder.pause()
                            isPaused = true
                        }
                    },
                    onToggleViewOnce = { voiceViewOnce = !voiceViewOnce },
                    onDelete = {
                        recorder.cancel()
                        isRecording = false
                        recordSeconds = 0
                        waveform.clear()
                    },
                    onTogglePause = {
                        if (isPaused) {
                            recorder.resume()
                            isPaused = false
                        } else {
                            recorder.pause()
                            isPaused = true
                        }
                    },
                    onSend = {
                        val chat = currentChat
                        val res = recorder.stopAndRead(recordSeconds.coerceAtLeast(1))
                        isRecording = false
                        waveform.clear()
                        oneSeenEnabled = false
                        if (chat != null) {
                            res.onSuccess { voice -> viewModel.sendVoiceMessage(chat, voice, voiceViewOnce) }
                        }
                    },
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Transparent)
                        .navigationBarsPadding(),
                ) {
                    AnimatedVisibility(visible = uploadProgress != null) {
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                LinearProgressIndicator(color = WhatsAppGreen, modifier = Modifier.fillMaxWidth())
                                Text(
                                    text = uploadProgress.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WhatsAppGreen,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = replyingToMessage != null) {
                        val replyTarget = replyingToMessage
                        if (replyTarget != null) {
                            val replySender = if (replyTarget.senderId == viewModel.currentUserId) {
                                "You"
                            } else {
                                liveProfiles[replyTarget.senderId]?.displayName?.ifBlank { "@${liveProfiles[replyTarget.senderId]?.username}" }
                                    ?: replyTarget.senderName.ifBlank { if (isGroup) "Member" else partnerName }
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shadowElevation = 3.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(WhatsAppGreen),
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Replying to $replySender",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = WhatsAppGreen,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = when {
                                                replyTarget.viewOnce -> "① 1-Seen message"
                                                replyTarget.messageType == "IMAGE" && replyTarget.text.isBlank() -> "Photo"
                                                replyTarget.messageType == "VIDEO" && replyTarget.text.isBlank() -> "🎥 Video"
                                                replyTarget.messageType == "AUDIO" -> "🎵 ${replyTarget.text}"
                                                replyTarget.messageType == "VOICE" && replyTarget.text.isBlank() -> "Voice message"
                                                else -> replyTarget.text
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    IconButton(
                                        onClick = { replyingToMessage = null },
                                        modifier = Modifier.testTag("chat_reply_cancel_button"),
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Cancel reply")
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = showEmojiStrip) {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 4.dp,
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = WhatsAppGreen.copy(alpha = 0.14f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .clickable {
                                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ur-PK")
                                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to dictate (English / Urdu)")
                                            }
                                            runCatching { speechLauncher.launch(intent) }
                                                .onFailure { viewModel.showToast("Voice dictation unavailable on this device.") }
                                        }
                                        .testTag("chat_dictate_button"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(Icons.Filled.RecordVoiceOver, contentDescription = "Dictate speech", tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                                        Text("Dictate", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = WhatsAppGreen)
                                    }
                                }
                                QUICK_EMOJIS.forEach { emoji ->
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable { draft = (draft + emoji).take(1500) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(emoji, fontSize = 22.sp)
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            shadowElevation = 2.dp,
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .padding(start = 2.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = { showEmojiStrip = !showEmojiStrip },
                                    modifier = Modifier.testTag("chat_emoji_button"),
                                ) {
                                    Icon(
                                        Icons.Outlined.EmojiEmotions,
                                        contentDescription = "Quick emojis and dictation",
                                        tint = if (showEmojiStrip) WhatsAppGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.CenterStart,
                                ) {
                                    if (draft.isEmpty()) {
                                        Text(
                                            text = if (oneSeenEnabled) "1-Seen message…" else "Message",
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = if (oneSeenEnabled) WhatsAppGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    BasicTextField(
                                        value = draft,
                                        onValueChange = { draft = it.take(1500) },
                                        maxLines = 4,
                                        textStyle = TextStyle(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            fontSize = 16.sp,
                                        ),
                                        cursorBrush = SolidColor(WhatsAppGreen),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("chat_message_input"),
                                    )
                                }

                                ViewOnceToggleButton(
                                    active = oneSeenEnabled,
                                    onToggle = { oneSeenEnabled = !oneSeenEnabled },
                                    testTag = "chat_view_once_toggle",
                                    inactiveTint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Box {
                                    IconButton(
                                        onClick = { showMediaPickerMenu = true },
                                        enabled = currentChat != null && uploadProgress == null,
                                        modifier = Modifier.testTag("chat_attach_photo_button"),
                                    ) {
                                        Icon(
                                            Icons.Outlined.PhotoCamera,
                                            contentDescription = "Attach photo, video, or audio",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = showMediaPickerMenu,
                                        onDismissRequest = { showMediaPickerMenu = false },
                                        shape = RoundedCornerShape(16.dp),
                                        containerColor = MaterialTheme.colorScheme.surface,
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Photo / Video") },
                                            leadingIcon = { Icon(Icons.Filled.Videocam, contentDescription = null, tint = WhatsAppGreen) },
                                            modifier = Modifier.testTag("chat_pick_photo_video"),
                                            onClick = {
                                                showMediaPickerMenu = false
                                                mediaGalleryPicker.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                )
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Audio / Song") },
                                            leadingIcon = { Icon(Icons.Filled.MusicNote, contentDescription = null, tint = SkyBlue) },
                                            modifier = Modifier.testTag("chat_pick_audio"),
                                            onClick = {
                                                showMediaPickerMenu = false
                                                runCatching { openDocumentMediaPicker.launch(arrayOf("audio/*")) }
                                                    .onFailure { viewModel.showToast("Could not open audio picker.") }
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text("All Media Files") },
                                            leadingIcon = { Icon(Icons.Outlined.FolderOpen, contentDescription = null) },
                                            modifier = Modifier.testTag("chat_pick_all_media"),
                                            onClick = {
                                                showMediaPickerMenu = false
                                                runCatching {
                                                    openDocumentMediaPicker.launch(arrayOf("image/*", "video/*", "audio/*"))
                                                }.onFailure {
                                                    viewModel.showToast("Could not open file manager.")
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        if (draft.isNotBlank() || pendingPhotoUri != null) {
                            Surface(
                                shape = CircleShape,
                                color = WhatsAppGreen,
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = currentChat != null) {
                                        val chat = currentChat ?: return@clickable
                                        val t = draft
                                        val selectedUri = pendingPhotoUri
                                        val mediaKind = pendingMediaKind
                                        val isOnce = oneSeenEnabled
                                        val replyTarget = replyingToMessage
                                        val replySender = replyTarget?.let {
                                            if (it.senderId == viewModel.currentUserId) {
                                                "You"
                                            } else {
                                                liveProfiles[it.senderId]?.displayName?.ifBlank { "@${liveProfiles[it.senderId]?.username}" }
                                                    ?: it.senderName.ifBlank { if (isGroup) "Member" else partnerName }
                                            }
                                        }.orEmpty()
                                        draft = ""
                                        pendingPhotoUri = null
                                        pendingMediaKind = "IMAGE"
                                        pendingMediaName = ""
                                        oneSeenEnabled = false
                                        showEmojiStrip = false
                                        replyingToMessage = null
                                        viewModel.chatPrefs.saveDraft(chatId, "")
                                        if (selectedUri != null) {
                                            viewModel.sendMediaFromUri(
                                                chat = chat,
                                                uri = selectedUri,
                                                caption = t,
                                                viewOnce = isOnce && mediaKind != "AUDIO",
                                                replyTo = replyTarget,
                                                replyToSenderName = replySender,
                                            )
                                        } else if (t.isNotBlank()) {
                                            viewModel.sendMessage(
                                                chat = chat,
                                                text = t,
                                                viewOnce = isOnce,
                                                replyTo = replyTarget,
                                                replyToSenderName = replySender,
                                            )
                                        }
                                    }
                                    .testTag("chat_send_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message", tint = Color.White, modifier = Modifier.size(21.dp))
                                }
                            }
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = WhatsAppGreen,
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(enabled = currentChat != null) {
                                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                            startVoiceRecording()
                                        } else {
                                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    .testTag("chat_mic_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.Mic, contentDescription = "Record voice note", tint = Color.White, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            DoodleWallpaperBackground(darkMode = isDark)

            Column(modifier = Modifier.fillMaxSize()) {
                OfflineStatusStrip(connectionState = connectionState)

                val pinnedMsg = remember(visibleMessages, theyBlocked) {
                    if (theyBlocked) null else visibleMessages.lastOrNull { it.pinned && !it.deleted }
                }
                if (pinnedMsg != null) {
                    val pinnedIdx = visibleMessages.indexOfFirst { it.id == pinnedMsg.id }
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = pinnedIdx >= 0) {
                                if (pinnedIdx >= 0) {
                                    scope.launch { listState.animateScrollToItem(pinnedIdx + 1) }
                                }
                            }
                            .testTag("pinned_message_banner"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = when {
                                    pinnedMsg.viewOnce -> "① 1-Seen message"
                                    pinnedMsg.text.isNotBlank() -> pinnedMsg.text
                                    pinnedMsg.messageType == "VOICE" -> "Voice message"
                                    pinnedMsg.messageType == "VIDEO" -> "🎥 Video"
                                    pinnedMsg.messageType == "AUDIO" -> "🎵 Audio"
                                    else -> "Photo"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = { viewModel.togglePinMessages(chatId, listOf(pinnedMsg)) },
                                modifier = Modifier.testTag("unpin_banner_button"),
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Unpin message", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (theyBlocked) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            shadowElevation = 4.dp,
                            modifier = Modifier.testTag("blocked_by_partner_card"),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Block,
                                    contentDescription = "Blocked",
                                    tint = DangerRed,
                                    modifier = Modifier.size(40.dp),
                                )
                                Text(
                                    text = "You have been blocked",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = DangerRed,
                                )
                                Text(
                                    text = "You cannot open messages, send texts, voice notes, or photos while blocked.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                } else when (val state = messagesState) {
                    is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = WhatsAppGreen) }
                    is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text(state.message, color = DangerRed) }
                    is UiState.Success -> {
                        val messages = visibleMessages
                        val inSelectionMode = selectedMessageKeys.isNotEmpty()
                        val isOffline = connectionState != ConnectionState.CONNECTED
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            item(key = "privacy_banner") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isDark) Color(0xFF2D2514) else Color(0xFFFFF3D6),
                                    shadowElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 22.dp, vertical = 4.dp)
                                        .clickable { showPrivacyNoticeDialog = true },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Filled.Lock, contentDescription = null, tint = if (isDark) Color(0xFFFDE68A) else Color(0xFF5D4D28), modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isGroup) {
                                                "Group messages sync privately to group members. Tap 1 for View-Once. Learn more"
                                            } else {
                                                "Messages sync privately between participants. Tap 1 for View-Once. Learn more"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDark) Color(0xFFFDE68A) else Color(0xFF4A3F28),
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }

                            if (messages.isEmpty()) {
                                item(key = "empty_messages_state") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 48.dp)
                                            .testTag("chat_empty_messages"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                                        ) {
                                            Text(
                                                text = "No messages",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            itemsIndexed(messages, key = { _, msg -> messageSelectionKey(msg) }) { index, msg ->
                                val msgDate = msg.createdAt?.toDate() ?: Date(msg.localOrderMs.takeIf { it > 0L } ?: System.currentTimeMillis())
                                val prevDate = messages.getOrNull(index - 1)?.let { it.createdAt?.toDate() ?: Date(it.localOrderMs.takeIf { m -> m > 0L } ?: System.currentTimeMillis()) }
                                val header = formatDateHeader(msgDate)
                                if (prevDate == null || formatDateHeader(prevDate) != header) {
                                    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
                                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                                            Text(header, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                                        }
                                    }
                                }
                                val isMine = msg.senderId == viewModel.currentUserId
                                val msgKey = messageSelectionKey(msg)
                                val isSelected = msgKey in selectedMessageKeys
                                val isViewOnceOpened = msg.openedByReceiver || (msg.id.isNotBlank() && msg.id in locallyOpenedViewOnceIds)
                                val toggleSelect: () -> Unit = {
                                    selectedMessageKeys = if (msgKey in selectedMessageKeys) {
                                        selectedMessageKeys - msgKey
                                    } else {
                                        selectedMessageKeys + msgKey
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isSelected) SELECTION_STRIP_COLOR else Color.Transparent)
                                        .combinedClickable(
                                            onClick = {
                                                if (inSelectionMode) toggleSelect()
                                            },
                                            onLongClick = toggleSelect,
                                        )
                                        .padding(horizontal = 12.dp, vertical = 3.dp),
                                ) {
                                    val voiceSenderProfile = if (isMine) {
                                        liveProfiles[viewModel.currentUserId] ?: (myProfileState as? UiState.Success)?.data
                                    } else {
                                        liveProfiles[msg.senderId] ?: partner
                                    }
                                    val voiceFallbackName = if (isMine) {
                                        viewModel.initialDisplayName
                                    } else {
                                        voiceSenderProfile?.displayName?.ifBlank { "@${voiceSenderProfile.username}" }
                                            ?: msg.senderName.ifBlank { if (isGroup) "Member" else "User" }
                                    }
                                    ChatRoomBubble(
                                        db = viewModel.repository.db,
                                        message = msg,
                                        senderProfile = voiceSenderProfile,
                                        senderFallbackName = voiceFallbackName,
                                        showSenderName = isGroup && !isMine && !msg.deleted,
                                        viewerUid = viewModel.currentUserId,
                                        isMine = isMine,
                                        isDark = isDark,
                                        isOffline = isOffline,
                                        receiptsActive = receiptsActive,
                                        isSelected = isSelected,
                                        isViewOnceOpened = isViewOnceOpened,
                                        isPlayingVoice = playingMsgId == msg.id,
                                        translatingStatus = translatingMessages[msg.id],
                                        onTogglePlayVoice = {
                                            if (inSelectionMode) {
                                                toggleSelect()
                                            } else if (msg.mediaDocPath.isNotBlank()) {
                                                scope.launch {
                                                    val res = if (msg.messageType == "AUDIO") {
                                                        VoicePlayerHelper.togglePlayAudioFile(
                                                            context = context,
                                                            db = viewModel.repository.db,
                                                            mediaDocPath = msg.mediaDocPath,
                                                            mediaVersion = msg.mediaVersion,
                                                            updatedAtMillis = msg.createdAt?.toDate()?.time ?: 0L,
                                                        ) {
                                                            playingMsgId = null
                                                        }
                                                    } else {
                                                        VoicePlayerHelper.togglePlay(context, viewModel.repository.db, msg.mediaDocPath) {
                                                            playingMsgId = null
                                                        }
                                                    }
                                                    res.onSuccess { playing -> playingMsgId = if (playing) msg.id else null }
                                                        .onFailure { err -> viewModel.showToast(err.message ?: "Could not play audio.") }
                                                }
                                            }
                                        },
                                        onOpenMedia = {
                                            if (inSelectionMode) {
                                                toggleSelect()
                                            } else if (!msg.deleted && !msg.viewOnce) {
                                                VoicePlayerHelper.stop()
                                                playingMsgId = null
                                                fullscreenMediaMsg = msg
                                            }
                                        },
                                        onOpenViewOnce = {
                                            if (inSelectionMode) {
                                                toggleSelect()
                                            } else if (isMine && resolveViewOnceType(msg) == "VOICE" && !msg.deleted) {
                                                // Sender can replay 1-Seen voice unlimited times; never mark as opened
                                                if (msg.mediaDocPath.isNotBlank()) {
                                                    scope.launch {
                                                        VoicePlayerHelper.togglePlay(context, viewModel.repository.db, msg.mediaDocPath) {
                                                            playingMsgId = null
                                                        }.onSuccess { playing -> playingMsgId = if (playing) msg.id else null }
                                                    }
                                                }
                                            } else if (!isMine && !isViewOnceOpened && !msg.deleted) {
                                                VoicePlayerHelper.stop()
                                                playingMsgId = null
                                                activeViewOnceMsg = msg
                                            }
                                        },
                                        onTranslateInline = { targetLang ->
                                            if (inSelectionMode) {
                                                toggleSelect()
                                            } else {
                                                viewModel.translateMessages(chatId, listOf(msg), targetLang)
                                            }
                                        },
                                        onTap = {
                                            if (inSelectionMode) {
                                                toggleSelect()
                                            } else if (msg.status == "failed" && currentChat != null) {
                                                viewModel.retryMessage(currentChat, msg)
                                            }
                                        },
                                        onLongClick = toggleSelect,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            pendingPhotoUri?.let { uri ->
                SendPhotoConfirmChip(
                    photoUri = uri,
                    mediaKind = pendingMediaKind,
                    fileName = pendingMediaName,
                    viewOnce = oneSeenEnabled,
                    onToggleViewOnce = { oneSeenEnabled = !oneSeenEnabled },
                    onConfirmSend = {
                        val chat = currentChat
                        val mediaKind = pendingMediaKind
                        val isOnce = oneSeenEnabled
                        val captionText = draft
                        val replyTarget = replyingToMessage
                        val replySender = replyTarget?.let {
                            if (it.senderId == viewModel.currentUserId) {
                                "You"
                            } else {
                                liveProfiles[it.senderId]?.displayName?.ifBlank { "@${liveProfiles[it.senderId]?.username}" }
                                    ?: it.senderName.ifBlank { if (isGroup) "Member" else partnerName }
                            }
                        }.orEmpty()
                        pendingPhotoUri = null
                        pendingMediaKind = "IMAGE"
                        pendingMediaName = ""
                        replyingToMessage = null
                        draft = ""
                        oneSeenEnabled = false
                        showEmojiStrip = false
                        viewModel.chatPrefs.saveDraft(chatId, "")
                        if (chat != null) {
                            viewModel.sendMediaFromUri(
                                chat = chat,
                                uri = uri,
                                caption = captionText,
                                viewOnce = isOnce && mediaKind != "AUDIO",
                                replyTo = replyTarget,
                                replyToSenderName = replySender,
                            )
                        }
                    },
                    onDismiss = {
                        pendingPhotoUri = null
                        pendingMediaKind = "IMAGE"
                        pendingMediaName = ""
                    },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                )
            }
        }
    }

    // Full-screen Photo & Video Media Viewer (pinch zoom, double-tap zoom, swipe-down dismiss, Download)
    fullscreenMediaMsg?.let { mediaMsg ->
        val senderLabel = if (mediaMsg.senderId == viewModel.currentUserId) {
            "You"
        } else {
            liveProfiles[mediaMsg.senderId]?.displayName?.ifBlank { "@${liveProfiles[mediaMsg.senderId]?.username}" }
                ?: mediaMsg.senderName.ifBlank { partnerName }
        }
        FullScreenMediaViewerDialog(
            db = viewModel.repository.db,
            message = mediaMsg,
            senderName = senderLabel,
            onDismiss = { fullscreenMediaMsg = null },
            onToast = { viewModel.showToast(it) },
        )
    }

    // Full-screen View-Once (1-Seen) Modal — locks forever on close
    activeViewOnceMsg?.let { onceMsg ->
        ViewOnceViewerModal(
            db = viewModel.repository.db,
            message = onceMsg,
            onCloseAndLock = {
                VoicePlayerHelper.stop()
                activeViewOnceMsg = null
                viewModel.markViewOnceOpened(chatId, onceMsg)
            },
        )
    }

    editingMessage?.let { msg ->
        var editText by remember(msg.id) { mutableStateOf(msg.text) }
        AlertDialog(
            onDismissRequest = { editingMessage = null },
            title = { Text("Edit message") },
            text = {
                OutlinedTextField(
                    value = editText,
                    onValueChange = { editText = it.take(1500) },
                    label = { Text("Message") },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("edit_message_input"),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = editText.isNotBlank() && editText.trim() != msg.text,
                    onClick = {
                        val isLatest = visibleMessages.lastOrNull()?.id == msg.id
                        viewModel.editMessage(chatId, msg.id, editText.trim(), isLatest)
                        editingMessage = null
                    },
                    modifier = Modifier.testTag("edit_message_save"),
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingMessage = null }) { Text("Cancel") }
            },
        )
    }

    infoMessage?.let { msg ->
        val isMine = msg.senderId == viewModel.currentUserId
        val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
        val effectiveStatus = if (msg.status == "read" && !receiptsActive) "delivered" else msg.status
        AlertDialog(
            onDismissRequest = { infoMessage = null },
            title = { Text("Message Info") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val infoSenderLabel = if (isMine) {
                                "You"
                            } else {
                                liveProfiles[msg.senderId]?.displayName?.ifBlank { "@${liveProfiles[msg.senderId]?.username}" }
                                    ?: msg.senderName.ifBlank { if (isGroup) "Member" else partnerName }
                            }
                            Text(
                                text = "Sender: $infoSenderLabel",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val sentDate = msg.createdAt?.toDate()
                            if (sentDate != null) {
                                Text(
                                    text = "Sent ${fmt.format(sentDate)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (isMine && !msg.deleted) {
                                val statusLabel = when (effectiveStatus) {
                                    "sending" -> "Sending…"
                                    "failed" -> "Failed to send"
                                    "read" -> "Read"
                                    "delivered" -> "Delivered"
                                    else -> "Sent"
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    val (stIcon, stTint) = when (effectiveStatus) {
                                        "sending" -> Icons.Filled.Schedule to Color(0xFF64748B)
                                        "failed" -> Icons.Filled.ErrorOutline to DangerRed
                                        "read" -> Icons.Filled.DoneAll to SkyBlue
                                        "delivered" -> Icons.Filled.DoneAll to Color(0xFF64748B)
                                        else -> Icons.Filled.Check to Color(0xFF64748B)
                                    }
                                    Icon(stIcon, contentDescription = statusLabel, tint = stTint, modifier = Modifier.size(16.dp))
                                    Text("Status: $statusLabel", style = MaterialTheme.typography.labelLarge)
                                }
                                val deliveredDate = msg.deliveredAt?.toDate()
                                if (deliveredDate != null && effectiveStatus != "sending" && effectiveStatus != "failed") {
                                    Text(
                                        text = "Delivered ${fmt.format(deliveredDate)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                val readDate = msg.readAt?.toDate()
                                if (readDate != null && effectiveStatus == "read") {
                                    Text(
                                        text = "Read ${fmt.format(readDate)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SkyBlue,
                                    )
                                }
                            }
                            if (msg.edited) {
                                Text("Edited", style = MaterialTheme.typography.labelSmall, color = WhatsAppGreen)
                            }
                            if (msg.starred) {
                                Text("Starred ⭐", style = MaterialTheme.typography.labelSmall, color = Color(0xFFF59E0B))
                            }
                            if (msg.pinned) {
                                Text("Pinned 📌", style = MaterialTheme.typography.labelSmall, color = WhatsAppGreen)
                            }
                        }
                    }
                    if (!isMine && !msg.deleted && liveProfiles[msg.senderId]?.isProtectedAccount != true) {
                        TextButton(
                            onClick = { reportMessageTarget = msg; infoMessage = null },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Filled.Flag, contentDescription = null, tint = Color(0xFFF59E0B))
                            Spacer(Modifier.width(10.dp))
                            Text("Report to Admin", modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { infoMessage = null }) { Text("Close") } },
        )
    }

    if (showForwardDialog) {
        val forwardCandidates = allThreads.filter { thread ->
            thread.isGroup || thread.partnerUid(viewModel.currentUserId) !in mutualBlockedUids
        }
        AlertDialog(
            onDismissRequest = { showForwardDialog = false },
            title = { Text("Forward to…") },
            text = {
                if (forwardCandidates.isEmpty()) {
                    Text("No active chats available.")
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(forwardCandidates, key = { it.id }) { targetChat ->
                            val targetIsGroup = targetChat.isGroup
                            val targetUid = if (targetIsGroup) "" else targetChat.partnerUid(viewModel.currentUserId)
                            val targetProfile = if (targetIsGroup) null else liveProfiles[targetUid]
                            val targetName = targetChat.resolvedTitle(liveProfiles, viewModel.currentUserId)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        viewModel.forwardMessagesToChat(targetChat, selectedMessages)
                                        showForwardDialog = false
                                        selectedMessageKeys = emptySet()
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (targetIsGroup) {
                                    GroupAvatarBadge(
                                        db = viewModel.repository.db,
                                        thread = targetChat,
                                        title = targetName,
                                        size = 38.dp,
                                    )
                                } else {
                                    LiveUserAvatar(
                                        db = viewModel.repository.db,
                                        profile = targetProfile,
                                        fallbackName = targetName,
                                        size = 38.dp,
                                        viewerUid = viewModel.currentUserId,
                                        isAdminViewer = false,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(targetName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (targetIsGroup) {
                                        Text(
                                            text = "Group · ${targetChat.participantIds.size} members",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else if (!targetProfile?.username.isNullOrBlank()) {
                                        Text("@${targetProfile?.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showForwardDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showVerifyCodeDialog) {
        val safetyCode = remember(viewModel.currentUserId, partnerId, chatId, isGroup) {
            if (isGroup) computeSecuritySafetyCode(chatId, chatId)
            else computeSecuritySafetyCode(viewModel.currentUserId, partnerId ?: chatId)
        }
        AlertDialog(
            onDismissRequest = { showVerifyCodeDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(NeonIcons.AdminShieldFilled, contentDescription = null, tint = WhatsAppGreen)
                    Text("Verify security code")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Your chat with $chatTitle is protected by private participant security rules.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = safetyCode,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                    Text(
                        text = "All participants derive the exact same 60-digit verification fingerprint.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showVerifyCodeDialog = false
                    viewModel.showToast("Security code verified")
                }) { Text("Verified") }
            },
            dismissButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(safetyCode))
                    viewModel.showToast("Security code copied")
                }) { Text("Copy") }
            },
        )
    }

    reportMessageTarget?.let { target ->
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { reportMessageTarget = null },
            title = { Text("Report Message") },
            text = {
                OutlinedTextField(value = reason, onValueChange = { reason = it.take(400) }, label = { Text("Reason") }, maxLines = 3, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(onClick = {
                    val snippet = if (target.viewOnce) "[1-Seen ${target.messageType}]" else target.text.take(300)
                    viewModel.submitReport("REPORT", "Reported message in chat", "Reason: ${reason.ifBlank { "No reason" }}\nMessage: $snippet", target.senderId)
                    reportMessageTarget = null
                }) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { reportMessageTarget = null }) { Text("Cancel") } },
        )
    }

    if (showPrivacyNoticeDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyNoticeDialog = false },
            title = { Text("Chat Privacy & 1-Seen") },
            text = {
                Text(
                    if (isGroup) {
                        "NeonChat syncs group messages strictly with selected group participants through Firebase Cloud Firestore rules. 1-Seen text, photo, and voice messages lock automatically after opening."
                    } else {
                        "NeonChat syncs messages directly through Firebase Cloud Firestore rules restricted strictly to the two participants of this chat. 1-Seen text, photo, and voice messages automatically lock as Opened after the receiver closes them."
                    }
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyNoticeDialog = false }) { Text("Close") } },
        )
    }

    if (showGroupInfoDialog && currentChat != null && currentChat.isGroup) {
        val allUsers = remember(liveProfiles, viewModel.currentUserId, iBlockedUids) {
            liveProfiles.values
                .filter {
                    !it.isBanned &&
                        it.resolvedUid.isNotBlank() &&
                        it.resolvedUid != viewModel.currentUserId &&
                        it.resolvedUid !in iBlockedUids &&
                        (it.displayName.isNotBlank() || it.username.isNotBlank())
                }
                .sortedBy { it.displayName.ifBlank { it.username }.lowercase() }
        }
        GroupInfoSheetDialog(
            db = viewModel.repository.db,
            chat = currentChat,
            currentUserId = viewModel.currentUserId,
            liveProfiles = liveProfiles,
            allUsers = allUsers,
            onUpdateInfo = { newName, newDisappearing, avatarUri ->
                viewModel.updateGroupInfo(
                    chat = currentChat,
                    groupName = newName,
                    disappearingSeconds = newDisappearing,
                    avatarUri = avatarUri,
                )
            },
            onUpdatePermissions = { editInfo, sendMsgs, addMembers, disappearingSec ->
                viewModel.updateGroupPermissions(
                    chat = currentChat,
                    allowMembersEditInfo = editInfo,
                    allowMembersSendMessages = sendMsgs,
                    allowMembersAddMembers = addMembers,
                    disappearingSeconds = disappearingSec,
                )
            },
            onAddMembers = { uids ->
                viewModel.addGroupMembers(currentChat, uids)
            },
            onLeaveGroup = {
                viewModel.leaveGroup(currentChat, onLeft = onBack)
            },
            onDismiss = { showGroupInfoDialog = false },
        )
    }

    if (showLeaveGroupDialog && currentChat != null && currentChat.isGroup) {
        AlertDialog(
            onDismissRequest = { showLeaveGroupDialog = false },
            title = { Text("Leave \"$chatTitle\"?") },
            text = { Text("You will stop receiving messages from this group unless someone adds you back.") },
            confirmButton = {
                TextButton(onClick = {
                    showLeaveGroupDialog = false
                    viewModel.leaveGroup(currentChat, onLeft = onBack)
                }) {
                    Text("Leave", color = DangerRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveGroupDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ViewOnceViewerModal(
    db: com.google.firebase.firestore.FirebaseFirestore,
    message: ChatMessage,
    onCloseAndLock: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isPlayingVoice by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf<String?>(null) }

    val modalType = remember(message) { resolveViewOnceType(message) }

    LaunchedEffect(message.id) {
        if (modalType == "VOICE" && message.mediaDocPath.isNotBlank()) {
            VoicePlayerHelper.togglePlay(context, db, message.mediaDocPath) {
                isPlayingVoice = false
                // Auto-mark as Opened as soon as receiver's first playback finishes
                onCloseAndLock()
            }.onSuccess { playing ->
                isPlayingVoice = playing
            }.onFailure { err ->
                voiceError = err.message ?: "Could not load voice note."
            }
        }
    }

    DisposableEffect(message.id) {
        onDispose { VoicePlayerHelper.stop() }
    }

    Dialog(
        onDismissRequest = onCloseAndLock,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        BackHandler { onCloseAndLock() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xEB0B0F17))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = WhatsAppGreen.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, Color(0xFF86EFAC).copy(alpha = 0.45f)),
                ) {
                    Text(
                        text = "1-SEEN MODE — CLOSING LOCKS FOREVER",
                        color = Color(0xFF86EFAC),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                when (modalType) {
                    "VOICE" -> {
                        val dur = "%d:%02d".format(message.audioDurationSec / 60, message.audioDurationSec % 60)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF151C28),
                            border = BorderStroke(1.dp, Color(0xFF283548)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = "1-Seen Voice Message ($dur)",
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = WhatsAppGreen,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            if (message.mediaDocPath.isNotBlank()) {
                                                scope.launch {
                                                    VoicePlayerHelper.togglePlay(context, db, message.mediaDocPath) {
                                                        isPlayingVoice = false
                                                        onCloseAndLock()
                                                    }.onSuccess { playing -> isPlayingVoice = playing }
                                                        .onFailure { err -> voiceError = err.message }
                                                }
                                            }
                                        },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isPlayingVoice) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (isPlayingVoice) "Pause voice" else "Play voice",
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp),
                                        )
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = Color(0xFF86EFAC))
                                    Text(
                                        text = voiceError ?: if (isPlayingVoice) "Playing once…" else "Tap play to listen",
                                        color = if (voiceError != null) Color(0xFFFCA5A5) else Color(0xFFCBD5E1),
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                    "VIDEO" -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF151C28),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 240.dp, max = 420.dp)
                                    .clip(RoundedCornerShape(18.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                com.example.ui.components.ChatFullscreenVideoPlayer(
                                    db = db,
                                    message = message,
                                    showControls = true,
                                )
                            }
                        }
                    }
                    "IMAGE" -> {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color(0xFF151C28),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                VersionedRemoteImage(
                                    db = db,
                                    imageUrl = message.imageUrl,
                                    mediaDocPath = message.mediaDocPath,
                                    mediaVersion = message.mediaVersion,
                                    updatedAtMillis = message.createdAt?.toDate()?.time ?: 0L,
                                    contentDescription = "1-Seen photo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 220.dp, max = 440.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                if (message.text.isNotBlank()) {
                                    Text(
                                        text = message.text,
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyLarge,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color(0xFF151C28),
                            border = BorderStroke(1.dp, Color(0xFF283548)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = message.text.ifBlank { "(Empty)" },
                                color = Color.White,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 26.sp),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                }

                Button(
                    onClick = onCloseAndLock,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color.White),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("view_once_close_button"),
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Close (Lock Once)", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRoomBubble(
    db: com.google.firebase.firestore.FirebaseFirestore,
    message: ChatMessage,
    senderProfile: UserProfile?,
    senderFallbackName: String,
    showSenderName: Boolean = false,
    viewerUid: String,
    isMine: Boolean,
    isDark: Boolean,
    isOffline: Boolean,
    receiptsActive: Boolean,
    isSelected: Boolean,
    isViewOnceOpened: Boolean,
    isPlayingVoice: Boolean,
    translatingStatus: String? = null,
    onTogglePlayVoice: () -> Unit,
    onOpenMedia: () -> Unit = {},
    onOpenViewOnce: () -> Unit,
    onTranslateInline: (String) -> Unit,
    onTap: () -> Unit,
    onLongClick: () -> Unit,
) {
    val timeStr = remember(message.createdAt, message.localOrderMs) {
        val d = message.createdAt?.toDate() ?: Date(message.localOrderMs.takeIf { it > 0L } ?: System.currentTimeMillis())
        SimpleDateFormat("h:mm a", Locale.getDefault()).format(d).lowercase(Locale.getDefault())
    }
    val isCompactVoice = !message.deleted && !message.viewOnce && message.messageType == "VOICE"
    val effectiveStatus = if (message.status == "read" && !receiptsActive) "delivered" else message.status
    val bubbleShape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (isMine) 16.dp else 4.dp,
        bottomEnd = if (isMine) 4.dp else 16.dp,
    )
    val bgColor = when {
        isMine && !isDark -> Color(0xFFDCF8C6)
        isMine && isDark -> Color(0xFF0E3D31)
        !isMine && !isDark -> Color.White
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = if (isDark) Color(0xFFF1F5F9) else Color(0xFF1F2937)

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start) {
        Surface(
            shape = bubbleShape,
            color = bgColor,
            border = if (isSelected) BorderStroke(1.5.dp, WhatsAppGreen.copy(alpha = 0.65f)) else null,
            shadowElevation = if (isMine) 0.5.dp else 1.5.dp,
            modifier = Modifier
                .widthIn(min = if (isCompactVoice) 230.dp else 0.dp, max = if (isCompactVoice) 296.dp else 290.dp)
                .clip(bubbleShape)
                .combinedClickable(onClick = onTap, onLongClick = onLongClick),
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (isCompactVoice) 10.dp else 11.dp,
                    vertical = if (isCompactVoice) 5.dp else 7.dp,
                ),
            ) {
                if (message.deleted) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Block, contentDescription = "Deleted", tint = Color(0xFF667781), modifier = Modifier.size(15.dp))
                        Text(
                            text = if (isMine) "You deleted this message" else "This message was deleted",
                            fontStyle = FontStyle.Italic,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF667781),
                        )
                    }
                } else {
                    if (showSenderName && senderFallbackName.isNotBlank()) {
                        val senderTint = remember(message.senderId, isDark) {
                            val palette = if (isDark) {
                                listOf(Color(0xFF60A5FA), Color(0xFF34D399), Color(0xFFFBBF24), Color(0xFFF472B6), Color(0xFFA78BFA))
                            } else {
                                listOf(Color(0xFF0284C7), Color(0xFF059669), Color(0xFFD97706), Color(0xFFDB2777), Color(0xFF7C3AED))
                            }
                            val idx = (message.senderId.hashCode() and 0x7fffffff) % palette.size
                            palette[idx]
                        }
                        Text(
                            text = senderFallbackName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = senderTint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    if (message.replyToText.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isDark) Color.Black.copy(alpha = 0.24f) else Color(0xFF0F172A).copy(alpha = 0.06f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 5.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(28.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(WhatsAppGreen),
                                )
                                Spacer(Modifier.width(7.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    if (message.replyToSenderName.isNotBlank()) {
                                        Text(
                                            text = message.replyToSenderName,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = WhatsAppGreen,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Text(
                                        text = message.replyToText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = contentColor.copy(alpha = 0.8f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    if (message.viewOnce) {
                        ViewOnceMessageChip(
                            messageType = resolveViewOnceType(message),
                            durationSec = message.audioDurationSec.toInt(),
                            isMine = isMine,
                            isOpened = isViewOnceOpened,
                            isPlaying = isPlayingVoice,
                            onOpen = onOpenViewOnce,
                        )
                    } else {
                        if (message.messageType == "VOICE") {
                            VoiceBubbleContent(
                                db = db,
                                senderProfile = senderProfile,
                                fallbackName = senderFallbackName,
                                viewerUid = viewerUid,
                                seedKey = message.clientTempId.ifBlank { message.id },
                                durationSec = message.audioDurationSec.toInt(),
                                isPlaying = isPlayingVoice,
                                isMine = isMine,
                                isDark = isDark,
                                viewOnce = false,
                                timeLabel = timeStr,
                                metaStatusContent = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        if (message.pinned) {
                                            Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = Color(0xFF6B7280), modifier = Modifier.size(10.dp))
                                        }
                                        if (message.starred) {
                                            Icon(Icons.Filled.Star, contentDescription = "Starred", tint = Color(0xFFF59E0B), modifier = Modifier.size(10.dp))
                                        }
                                        Text(
                                            text = when (effectiveStatus) {
                                                "failed" -> "Tap to retry"
                                                "sending" -> if (isOffline) "Waiting…" else "Sending…"
                                                else -> timeStr
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = if (effectiveStatus == "failed") DangerRed else if (isDark) Color(0xFF94A3B8) else Color(0xFF6B7280),
                                            maxLines = 1,
                                        )
                                        if (isMine) {
                                            val (icon, tint, statusDesc) = when (effectiveStatus) {
                                                "sending" -> Triple(Icons.Filled.Schedule, Color(0xFF6B7280), "Sending")
                                                "failed" -> Triple(Icons.Filled.ErrorOutline, DangerRed, "Failed")
                                                "read" -> Triple(Icons.Filled.DoneAll, SkyBlue, "Read")
                                                "delivered" -> Triple(Icons.Filled.DoneAll, Color(0xFF6B7280), "Delivered")
                                                else -> Triple(Icons.Filled.Check, Color(0xFF6B7280), "Sent")
                                            }
                                            Icon(icon, contentDescription = statusDesc, tint = tint, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                },
                                onTogglePlay = onTogglePlayVoice,
                            )
                        } else if (message.messageType == "VIDEO") {
                            ChatVideoThumbnail(
                                db = db,
                                message = message,
                                onTap = onOpenMedia,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 160.dp, max = 250.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            if (message.text.isNotBlank()) {
                                Spacer(Modifier.height(5.dp))
                                Text(message.text, style = MaterialTheme.typography.bodyLarge, color = contentColor)
                            }
                        } else if (message.messageType == "AUDIO") {
                            val durLabel = if (message.audioDurationSec > 0L) {
                                "%d:%02d".format(message.audioDurationSec / 60, message.audioDurationSec % 60)
                            } else "Audio"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isDark) Color.Black.copy(alpha = 0.22f) else Color(0xFF0F172A).copy(alpha = 0.05f)
                                    )
                                    .clickable(onClick = onTogglePlayVoice)
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                                    .testTag("chat_audio_bubble_${message.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(WhatsAppGreen),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isPlayingVoice) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlayingVoice) "Pause audio" else "Play audio",
                                        tint = Color.White,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "🎵 ${message.text.ifBlank { "Audio file" }}",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = contentColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = if (isPlayingVoice) "Playing • $durLabel" else durLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = contentColor.copy(alpha = 0.68f),
                                    )
                                }
                            }
                        } else {
                            val localBytes = message.localPendingMediaBytes
                            if (localBytes != null && message.mediaDocPath.isBlank() && message.imageUrl.isBlank()) {
                                val bmp = remember(localBytes) { BitmapFactory.decodeByteArray(localBytes, 0, localBytes.size) }
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Pending photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 120.dp, max = 230.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable(onClick = onOpenMedia),
                                    )
                                    Spacer(Modifier.height(5.dp))
                                }
                            } else if (message.imageUrl.isNotBlank() || message.mediaDocPath.isNotBlank()) {
                                VersionedRemoteImage(
                                    db = db,
                                    imageUrl = message.imageUrl,
                                    mediaDocPath = message.mediaDocPath,
                                    mediaVersion = message.mediaVersion,
                                    updatedAtMillis = message.createdAt?.toDate()?.time ?: 0L,
                                    contentDescription = "Chat image",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 120.dp, max = 240.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(onClick = onOpenMedia)
                                        .testTag("chat_image_bubble_${message.id}"),
                                )
                                Spacer(Modifier.height(5.dp))
                            }
                            if (message.text.isNotBlank()) {
                                Text(message.text, style = MaterialTheme.typography.bodyLarge, color = contentColor)
                            }
                        }

                        val translationDisplay = translatingStatus?.takeIf { it.isNotBlank() } ?: message.translation
                        if (translationDisplay.isNotBlank()) {
                            Spacer(Modifier.height(5.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isDark) Color.Black.copy(alpha = 0.28f) else Color(0xFF0F172A).copy(alpha = 0.07f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (!translatingStatus.isNullOrBlank()) {
                                        CircularProgressIndicator(
                                            strokeWidth = 1.6.dp,
                                            color = if (isDark) Color(0xFFFDE047) else Color(0xFF0369A1),
                                            modifier = Modifier.size(12.dp),
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.Translate,
                                            contentDescription = "Translation",
                                            tint = if (isDark) Color(0xFFFDE047) else Color(0xFF0369A1),
                                            modifier = Modifier.size(13.dp),
                                        )
                                    }
                                    Text(
                                        text = translationDisplay,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isDark) Color(0xFFFDE047) else Color(0xFF0F172A),
                                    )
                                }
                            }
                        }
                    }
                }

                if (!isCompactVoice) {
                    Spacer(Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (message.pinned && !message.deleted) {
                            Icon(Icons.Filled.PushPin, contentDescription = "Pinned", tint = Color(0xFF64748B), modifier = Modifier.size(11.dp))
                        }
                        if (message.starred && !message.deleted) {
                            Icon(Icons.Filled.Star, contentDescription = "Starred", tint = Color(0xFFF59E0B), modifier = Modifier.size(11.dp))
                        }
                        if (message.edited && !message.deleted) {
                            Text(
                                text = "edited",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = Color(0xFF64748B),
                            )
                        }
                        Text(
                            text = when (effectiveStatus) {
                                "failed" -> "Tap to retry"
                                "sending" -> if (isOffline) "Waiting for internet…" else "Sending…"
                                else -> timeStr
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = if (effectiveStatus == "failed") DangerRed else Color(0xFF64748B),
                        )
                        if (isMine && !message.deleted) {
                            val (icon, tint, statusDesc) = when (effectiveStatus) {
                                "sending" -> Triple(Icons.Filled.Schedule, Color(0xFF64748B), "Sending")
                                "failed" -> Triple(Icons.Filled.ErrorOutline, DangerRed, "Failed")
                                "read" -> Triple(Icons.Filled.DoneAll, SkyBlue, "Read")
                                "delivered" -> Triple(Icons.Filled.DoneAll, Color(0xFF64748B), "Delivered")
                                else -> Triple(Icons.Filled.Check, Color(0xFF64748B), "Sent")
                            }
                            Icon(icon, contentDescription = statusDesc, tint = tint, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun messageSelectionKey(message: ChatMessage): String =
    message.clientTempId.ifBlank { message.id }

private fun computeSecuritySafetyCode(uid1: String, uid2: String): String {
    val pair = listOf(uid1, uid2).sorted().joinToString(":")
    val digest = MessageDigest.getInstance("SHA-256").digest(pair.toByteArray(Charsets.UTF_8))
    val digits = buildString {
        var i = 0
        while (length < 60) {
            val b0 = digest[i % digest.size].toInt() and 0xFF
            val b1 = digest[(i + 1) % digest.size].toInt() and 0xFF
            val b2 = digest[(i + 2) % digest.size].toInt() and 0xFF
            val chunk = ((b0 shl 16) or (b1 shl 8) or b2) % 100_000
            append("%05d".format(chunk))
            i += 3
        }
    }.take(60)
    return digits.chunked(5).chunked(4).joinToString("\n") { row -> row.joinToString(" ") }
}

private fun resolveViewOnceType(message: ChatMessage): String = when {
    message.messageType == "VIDEO" -> "VIDEO"
    message.messageType == "VOICE" || (message.messageType != "AUDIO" && message.audioDurationSec > 0L) -> "VOICE"
    message.messageType == "IMAGE" || message.imageUrl.isNotBlank() || message.mediaDocPath.isNotBlank() || message.localPendingMediaBytes != null -> "IMAGE"
    else -> "TEXT"
}
