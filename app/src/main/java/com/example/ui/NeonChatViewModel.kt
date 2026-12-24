package com.example.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminReport
import com.example.data.Announcement
import com.example.data.AppBanner
import com.example.data.BlockRecord
import com.example.data.ChatMessage
import com.example.data.ChatPrefs
import com.example.data.ChatPrefsSnapshot
import com.example.data.ChatRepository
import com.example.data.ChatThread
import com.example.data.CompressedImageResult
import com.example.data.ConnectionState
import com.example.data.DiagnosticsSnapshot
import com.example.data.ImageCompressor
import com.example.data.MAX_DIM_AVATAR
import com.example.data.MAX_DIM_BANNER
import com.example.data.MAX_DIM_CHAT_IMAGE
import com.example.data.MAX_DIM_STORY
import com.example.data.MediaCache
import com.example.data.NeonNotifications
import com.example.data.NetworkMonitor
import com.example.data.RecordedVoiceResult
import com.example.data.StoryItem
import com.example.data.StoryLocalCache
import com.example.data.StoryViewer
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserProfileCache
import com.example.data.UserReportSummary
import com.example.data.ChatAccessStatus
import com.example.data.OutgoingActionResult
import com.example.data.buildMediaCacheKey
import com.example.data.canOpenChat
import com.example.data.computeNextRetryState
import com.example.data.extractFirestoreMessage
import com.example.data.formatModeratorBanReason
import com.example.data.guardOutgoingAction
import com.example.data.isModeratorEmail
import com.example.data.isSoleAdmin
import com.example.data.isStoryActive
import com.example.data.isUserBlockedBy
import com.example.data.mergeMessagesWithDedup
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class NeonChatViewModel(
    val repository: ChatRepository,
    val profileCache: UserProfileCache,
    private val networkMonitor: NetworkMonitor,
    val currentUserId: String,
    val currentUserEmail: String,
    val currentEmailVerified: Boolean,
    val initialDisplayName: String,
    private val appContext: Context,
    private val databaseId: String,
    private val projectId: String,
) : ViewModel() {

    val isAdmin: Boolean = isSoleAdmin(currentUserEmail, currentEmailVerified)

    val connectionState: StateFlow<ConnectionState> = networkMonitor.connectionState
    val liveProfiles: StateFlow<Map<String, UserProfile>> = profileCache.profiles
    val isProfilesSynced: StateFlow<Boolean> = profileCache.isSynced
    val profileSyncError: StateFlow<String?> = profileCache.syncError
    val chatPrefs: ChatPrefs = ChatPrefs(appContext, currentUserId)
    val chatPrefsState: StateFlow<ChatPrefsSnapshot> = chatPrefs.state

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _activeStoryId = MutableStateFlow<String?>(null)
    private val _pendingCreatedChats = MutableStateFlow<Map<String, ChatThread>>(emptyMap())
    private val _pendingMessagesByChat = MutableStateFlow<Map<String, List<ChatMessage>>>(emptyMap())
    private val _cachedStories = MutableStateFlow(StoryLocalCache.loadActiveStories(appContext))
    private val _storiesRefreshTrigger = MutableStateFlow(0)
    private val _seenStoryIds = MutableStateFlow(StoryLocalCache.loadSeenIds(appContext, currentUserId))
    val seenStoryIds: StateFlow<Set<String>> = _seenStoryIds.asStateFlow()
    private val prewarmedStoryMediaKeys = mutableSetOf<String>()
    private val checkedStorySeenIds = mutableSetOf<String>()
    private val _locallyOpenedViewOnceIds = MutableStateFlow<Set<String>>(emptySet())
    val locallyOpenedViewOnceIds: StateFlow<Set<String>> = _locallyOpenedViewOnceIds.asStateFlow()

    private val _lastSyncMs = MutableStateFlow(System.currentTimeMillis())
    private val _fcmStatus = MutableStateFlow("Registering…")
    private val _fcmTokenPreview = MutableStateFlow("")
    private val _uploadProgress = MutableStateFlow<String?>(null)
    val uploadProgress: StateFlow<String?> = _uploadProgress.asStateFlow()

    private val _translatingMessages = MutableStateFlow<Map<String, String>>(emptyMap())
    val translatingMessages: StateFlow<Map<String, String>> = _translatingMessages.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents = _toastEvents.asSharedFlow()

    private var lastKnownChatIds = setOf<String>()
    private var initialChatsLoaded = false
    private var lastKnownAnnouncementIds = setOf<String>()
    private var initialAnnouncementsLoaded = false
    private var lastKnownReportIds = setOf<String>()
    private var initialInboxLoaded = false
    private val _isAppForeground = MutableStateFlow(true)
    private val deliveredAckKeys = mutableSetOf<String>()
    private val _bannedState = MutableStateFlow<String?>(null)
    val bannedState: StateFlow<String?> = _bannedState.asStateFlow()

    private val _localSavedProfile = MutableStateFlow<UserProfile?>(chatPrefs.getCachedProfile())

    init {
        chatPrefs.getCachedProfile()?.let { cached ->
            profileCache.putOptimistic(cached)
        }
    }

    private fun mergeAuthoritativeProfile(local: UserProfile?, remote: UserProfile?): UserProfile? {
        if (remote == null) return local
        if (local == null) return remote
        val keepLocalFields = local.profileVersion > remote.profileVersion
        val keepLocalAvatar = local.avatarMediaVersion > remote.avatarMediaVersion
        return if (keepLocalFields) {
            local.copy(
                // Always honor server-authoritative moderation & role fields
                isBanned = remote.isBanned,
                banReason = remote.banReason,
                verified = remote.verified,
                role = remote.role.ifBlank { local.role },
                online = remote.online,
                lastSeen = remote.lastSeen ?: local.lastSeen,
                profileCompleted = true,
            )
        } else {
            remote.copy(
                avatarUrl = if (keepLocalAvatar) local.avatarUrl else remote.avatarUrl,
                avatarMediaPath = if (keepLocalAvatar) local.avatarMediaPath else remote.avatarMediaPath,
                avatarMediaVersion = if (keepLocalAvatar) local.avatarMediaVersion else remote.avatarMediaVersion,
                profileCompleted = remote.profileCompleted || local.profileCompleted ||
                    remote.displayName.trim().length >= 2 || remote.username.isNotBlank(),
            )
        }
    }

    val myProfileState: StateFlow<UiState<UserProfile?>> = combine(
        repository.observeMyProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .onStart { emit(UiState.Loading) }
            .catch { err -> emit(UiState.Error(extractFirestoreMessage(unwrapOrRethrow(err), "Failed to load profile"))) },
        _localSavedProfile,
    ) { remoteState, localProfile ->
        when (remoteState) {
            is UiState.Success -> {
                _lastSyncMs.value = System.currentTimeMillis()
                val merged = mergeAuthoritativeProfile(localProfile, remoteState.data)
                if (merged != null) {
                    profileCache.put(merged)
                    if (merged.isBanned && !isAdmin) {
                        _bannedState.value = merged.banReason.trim()
                            .ifBlank { "Account is banned until unbanned by admin." }
                    } else {
                        _bannedState.value = null
                    }
                    if (merged.profileCompleted ||
                        merged.displayName.trim().length >= 2 ||
                        merged.username.isNotBlank()
                    ) {
                        chatPrefs.saveCachedProfile(merged)
                        merged.storyContactUids.forEach { uid ->
                            if (uid.isNotBlank()) profileCache.ensureListening(uid)
                        }
                    }
                }
                UiState.Success(merged)
            }
            is UiState.Loading -> {
                if (localProfile != null) UiState.Success(localProfile) else UiState.Loading
            }
            is UiState.Error -> {
                if (localProfile != null) UiState.Success(localProfile) else remoteState
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        chatPrefs.getCachedProfile()?.let { UiState.Success(it) } ?: UiState.Loading,
    )

    val blocksState: StateFlow<List<BlockRecord>> = repository.observeBlocks(currentUserId)
        .catch { emit(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val iBlockedUids: StateFlow<Set<String>> = blocksState
        .map { list ->
            list.filter { it.blockerUid == currentUserId }
                .mapNotNull { it.blockedUid.takeIf(String::isNotBlank) }
                .toSet()
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /**
     * Real-time block map keyed as `blockerUid -> Set<blockedUid>`, matching
     * `isUserBlockedBy(currentUserId, targetUserId, blockedByMap)`.
     */
    val blockedByMap: StateFlow<Map<String, Set<String>>> = blocksState
        .map { list ->
            list.filter { it.blockerUid.isNotBlank() && it.blockedUid.isNotBlank() }
                .groupBy { it.blockerUid }
                .mapValues { (_, records) -> records.map { it.blockedUid }.toSet() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    fun isBlockedBy(targetUid: String): Boolean {
        return isUserBlockedBy(currentUserId, targetUid, blockedByMap.value)
    }

    fun canOpenChatWith(targetUid: String): ChatAccessStatus {
        return canOpenChat(currentUserId, targetUid, blockedByMap.value)
    }

    fun resolvePartnerUidForChat(chatId: String): String {
        val thread = (chatsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
            ?: _pendingCreatedChats.value[chatId]
            ?: _cachedChats.value.firstOrNull { it.id == chatId }
        if (thread != null) {
            return if (thread.isGroup) "" else thread.partnerUid(currentUserId)
        }
        val parts = chatId.split("__")
        if (parts.size == 2) {
            return if (parts[0] == currentUserId) parts[1] else if (parts[1] == currentUserId) parts[0] else ""
        }
        return ""
    }

    fun canOpenChatById(chatId: String): ChatAccessStatus {
        val partnerUid = resolvePartnerUidForChat(chatId)
        if (partnerUid.isBlank()) {
            return ChatAccessStatus(
                allowed = true,
                message = "",
                disableCalls = false,
                disableVoice = false,
                disableMedia = false,
                disableMessages = false,
            )
        }
        return canOpenChat(currentUserId, partnerUid, blockedByMap.value)
    }

    val blockedByUids: StateFlow<Set<String>> = blockedByMap
        .map { map -> map.filterValues { currentUserId in it }.keys }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val mutualBlockedUids: StateFlow<Set<String>> = combine(iBlockedUids, blockedByUids) { mine, theirs ->
        mine + theirs
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    private val _cachedChats = MutableStateFlow<List<ChatThread>>(emptyList())

    private fun sanitizeRestoredThread(thread: ChatThread, cutoffMs: Long): ChatThread {
        if (cutoffMs <= 0L) return thread
        val activityMs = (thread.lastMessageAt ?: thread.updatedAt ?: thread.createdAt)?.toDate()?.time ?: 0L
        return if (activityMs <= cutoffMs) {
            thread.copy(
                lastMessageText = "",
                lastMessageSenderId = "",
                lastMessageStatus = "",
                unreadBy = "",
                unreadUids = emptyList(),
                unreadCount = 0L,
            )
        } else {
            thread
        }
    }

    private val serverChatsFlow: StateFlow<UiState<List<ChatThread>>> = repository.observeChats(currentUserId)
        .map<List<ChatThread>, UiState<List<ChatThread>>> { rawThreads ->
            _lastSyncMs.value = System.currentTimeMillis()
            val deletedIds = chatPrefsState.value.deletedChatIds
            val threads = rawThreads.filterNot { it.id in deletedIds }
            _cachedChats.value = threads
            val blockedByNow = blockedByMap.value
            val iBlockedNow = iBlockedUids.value
            threads.forEach { thread ->
                if (thread.isGroup) {
                    thread.participantIds.filter { it != currentUserId }.forEach { memberUid ->
                        profileCache.ensureListening(memberUid)
                    }
                    if (_isAppForeground.value &&
                        thread.lastMessageSenderId.isNotBlank() &&
                        thread.lastMessageSenderId != currentUserId &&
                        (thread.lastMessageStatus == "sent" || thread.lastMessageStatus.isBlank()) &&
                        thread.id != _activeChatId.value
                    ) {
                        val ackKey = "${thread.id}:${thread.lastMessageAt?.seconds ?: 0L}:${thread.lastMessageText}"
                        if (deliveredAckKeys.add(ackKey)) {
                            viewModelScope.launch { repository.markChatDelivered(thread) }
                        }
                    }
                    if (initialChatsLoaded &&
                        thread.hasUnreadFor(currentUserId) &&
                        thread.lastMessageSenderId.isNotBlank() &&
                        thread.lastMessageSenderId != currentUserId &&
                        thread.id !in chatPrefsState.value.mutedChatIds
                    ) {
                        val groupTitle = thread.resolvedTitle(profileCache.profiles.value, currentUserId)
                        val senderName = profileCache.get(thread.lastMessageSenderId)?.displayName?.ifBlank { "Member" } ?: "Member"
                        val bodyText = "$senderName: ${thread.lastMessageText.ifBlank { "New message" }}"
                        if (thread.id != _activeChatId.value && (myProfileState.value as? UiState.Success)?.data?.notificationsEnabled != false) {
                            NeonNotifications.showNotification(
                                context = appContext,
                                channelId = NeonNotifications.CHANNEL_MESSAGES,
                                title = groupTitle,
                                body = bodyText,
                                notificationId = thread.id.hashCode(),
                                deepLinkRoute = "chat/${thread.id}",
                            )
                        }
                    }
                } else {
                    val partner = thread.partnerUid(currentUserId)
                    profileCache.ensureListening(partner)
                    val isBlockedEither = isUserBlockedBy(currentUserId, partner, blockedByNow) || partner in iBlockedNow
                    if (!isBlockedEither &&
                        _isAppForeground.value &&
                        thread.lastMessageSenderId.isNotBlank() &&
                        thread.lastMessageSenderId != currentUserId &&
                        (thread.lastMessageStatus == "sent" || thread.lastMessageStatus.isBlank()) &&
                        thread.id != _activeChatId.value
                    ) {
                        val ackKey = "${thread.id}:${thread.lastMessageAt?.seconds ?: 0L}:${thread.lastMessageText}"
                        if (deliveredAckKeys.add(ackKey)) {
                            viewModelScope.launch { repository.markChatDelivered(thread) }
                        }
                    }
                    if (!isBlockedEither &&
                        initialChatsLoaded &&
                        thread.unreadBy == currentUserId &&
                        thread.unreadCount > 0L
                    ) {
                        val senderName = profileCache.get(thread.lastMessageSenderId)?.displayName ?: "Neon Chat"
                        if (thread.id != _activeChatId.value && (myProfileState.value as? UiState.Success)?.data?.notificationsEnabled != false) {
                            NeonNotifications.showNotification(
                                context = appContext,
                                channelId = NeonNotifications.CHANNEL_MESSAGES,
                                title = senderName,
                                body = thread.lastMessageText.ifBlank { "New message" },
                                notificationId = thread.id.hashCode(),
                                deepLinkRoute = "chat/${thread.id}",
                            )
                        }
                    }
                }
            }
            initialChatsLoaded = true
            lastKnownChatIds = threads.map { it.id }.toSet()
            // Prune pending-created chats once confirmed in Firestore snapshot
            val serverIds = lastKnownChatIds
            val pendingMap = _pendingCreatedChats.value
            if (pendingMap.keys.any { it in serverIds || it in deletedIds }) {
                _pendingCreatedChats.value = pendingMap.filterKeys { it !in serverIds && it !in deletedIds }
            }
            UiState.Success(threads)
        }
        .catch { err ->
            val realErr = unwrapOrRethrow(err)
            val deletedIds = chatPrefsState.value.deletedChatIds
            val fallback = _cachedChats.value.filterNot { it.id in deletedIds }
            if (fallback.isNotEmpty() || _pendingCreatedChats.value.keys.any { it !in deletedIds }) {
                emit(UiState.Success(fallback))
            } else {
                emit(UiState.Error(extractFirestoreMessage(realErr, "Failed to load chats")))
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, UiState.Loading)

    val chatsState: StateFlow<UiState<List<ChatThread>>> = combine(
        serverChatsFlow,
        _pendingCreatedChats,
        _cachedChats,
        chatPrefsState,
    ) { serverState, pendingChats, cachedChats, prefs ->
        val deletedIds = prefs.deletedChatIds
        val cutoffs = prefs.deletedChatCutoffsMs
        when (serverState) {
            is UiState.Success -> {
                val filteredServer = serverState.data
                    .filterNot { it.id in deletedIds }
                    .map { sanitizeRestoredThread(it, cutoffs[it.id] ?: 0L) }
                val existingIds = filteredServer.map { it.id }.toSet()
                val extra = pendingChats.values
                    .filter { it.id !in deletedIds && it.id !in existingIds }
                    .map { sanitizeRestoredThread(it, cutoffs[it.id] ?: 0L) }
                if (extra.isEmpty()) UiState.Success(filteredServer)
                else {
                    val merged = (extra + filteredServer).sortedByDescending {
                        it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: com.google.firebase.Timestamp(0, 0)
                    }
                    UiState.Success(merged)
                }
            }
            is UiState.Loading -> {
                val seed = (pendingChats.values + cachedChats)
                    .filterNot { it.id in deletedIds }
                    .distinctBy { it.id }
                    .map { sanitizeRestoredThread(it, cutoffs[it.id] ?: 0L) }
                if (seed.isNotEmpty()) UiState.Success(seed)
                else serverState
            }
            is UiState.Error -> {
                val seed = (pendingChats.values + cachedChats)
                    .filterNot { it.id in deletedIds }
                    .distinctBy { it.id }
                    .map { sanitizeRestoredThread(it, cutoffs[it.id] ?: 0L) }
                if (seed.isNotEmpty()) {
                    UiState.Success(
                        seed.sortedByDescending {
                            it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: com.google.firebase.Timestamp(0, 0)
                        }
                    )
                } else {
                    serverState
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, UiState.Loading)

    private fun prewarmStoryMediaAndSeen(list: List<StoryItem>) {
        list.forEach { st ->
            profileCache.ensureListening(st.authorId)
            if (st.storyType == "IMAGE" && st.mediaDocPath.isNotBlank()) {
                val key = buildMediaCacheKey(st.mediaDocPath, st.mediaVersion, 0L)
                if (prewarmedStoryMediaKeys.add(key)) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val bmp = MediaCache.loadMediaBlob(
                            context = appContext,
                            db = repository.db,
                            docPath = st.mediaDocPath,
                            mediaVersion = st.mediaVersion,
                            updatedAtMillis = 0L,
                        )
                        if (bmp == null) {
                            viewModelScope.launch { prewarmedStoryMediaKeys.remove(key) }
                        }
                    }
                }
            }
        }
        val toCheckSeen = list.map { it.id }.filter { it !in _seenStoryIds.value && checkedStorySeenIds.add(it) }
        if (toCheckSeen.isNotEmpty()) {
            viewModelScope.launch {
                val alreadySeen = mutableSetOf<String>()
                toCheckSeen.forEach { storyId ->
                    if (repository.checkStorySeen(storyId, currentUserId)) alreadySeen.add(storyId)
                }
                if (alreadySeen.isNotEmpty()) {
                    val updated = _seenStoryIds.value + alreadySeen
                    _seenStoryIds.value = updated
                    StoryLocalCache.saveSeenIds(appContext, currentUserId, updated)
                }
            }
        }
    }

    val storiesState: StateFlow<UiState<List<StoryItem>>> = combine(
        _storiesRefreshTrigger.flatMapLatest {
            repository.observeActiveStoriesResilient(currentUserId)
                .map<ChatRepository.StoriesSnapshot, ChatRepository.StoriesSnapshot?> { snap ->
                    val now = System.currentTimeMillis()
                    if (!snap.fromCache) {
                        _lastSyncMs.value = now
                        val active = snap.stories.filter { isStoryActive(it.expiresAt, it.createdAt, now) }
                        StoryLocalCache.saveStories(appContext, active, now)
                        _cachedStories.value = active
                        prewarmStoryMediaAndSeen(active)
                    } else if (snap.stories.isNotEmpty()) {
                        val merged = (snap.stories + _cachedStories.value)
                            .filter { isStoryActive(it.expiresAt, it.createdAt, now) }
                            .distinctBy { it.id }
                            .sortedByDescending { it.createdAt ?: com.google.firebase.Timestamp(0, 0) }
                        if (merged != _cachedStories.value) {
                            StoryLocalCache.saveStories(appContext, merged, now)
                            _cachedStories.value = merged
                        }
                        prewarmStoryMediaAndSeen(merged)
                    }
                    snap
                }
                .onStart { emit(null) }
                .catch { emit(null) }
        },
        _cachedStories,
    ) { snapshot, cached ->
        val now = System.currentTimeMillis()
        val liveCached = cached.filter { isStoryActive(it.expiresAt, it.createdAt, now) }
        val activeList = when {
            snapshot == null -> liveCached
            !snapshot.fromCache -> snapshot.stories.filter { isStoryActive(it.expiresAt, it.createdAt, now) }
            else -> (snapshot.stories + liveCached)
                .filter { isStoryActive(it.expiresAt, it.createdAt, now) }
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt ?: com.google.firebase.Timestamp(0, 0) }
        }
        activeList.forEach { profileCache.ensureListening(it.authorId) }
        UiState.Success(activeList) as UiState<List<StoryItem>>
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        initialValue = if (_cachedStories.value.isNotEmpty()) UiState.Success(_cachedStories.value) else UiState.Loading,
    )

    fun refreshStories(restartStream: Boolean = false) {
        val now = System.currentTimeMillis()
        val pruned = _cachedStories.value.filter { isStoryActive(it.expiresAt, it.createdAt, now) }
        if (pruned.size != _cachedStories.value.size) {
            StoryLocalCache.saveStories(appContext, pruned, now)
            _cachedStories.value = pruned
        }
        if (restartStream) {
            _storiesRefreshTrigger.value += 1
        }
        viewModelScope.launch {
            val fetched = repository.fetchActiveStoriesOnce() ?: return@launch
            val freshNow = System.currentTimeMillis()
            val active = fetched.filter { isStoryActive(it.expiresAt, it.createdAt, freshNow) }
            StoryLocalCache.saveStories(appContext, active, freshNow)
            _cachedStories.value = active
            _lastSyncMs.value = freshNow
            prewarmStoryMediaAndSeen(active)
        }
    }

    val activeStoryViewers: StateFlow<List<StoryViewer>> = _activeStoryId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else repository.observeStoryViewers(id).catch { emit(emptyList()) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bannerState: StateFlow<AppBanner?> = repository.observeBanner()
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val announcementsState: StateFlow<UiState<List<Announcement>>> = repository.observeAnnouncements()
        .map<List<Announcement>, UiState<List<Announcement>>> { list ->
            if (initialAnnouncementsLoaded &&
                (myProfileState.value as? UiState.Success)?.data?.notificationsEnabled != false
            ) {
                list.filter { it.id !in lastKnownAnnouncementIds }.forEach { ann ->
                    NeonNotifications.showNotification(
                        context = appContext,
                        channelId = NeonNotifications.CHANNEL_UPDATES,
                        title = ann.title.ifBlank { "Neon Chat Announcement" },
                        body = ann.body,
                        notificationId = ann.id.hashCode(),
                        deepLinkRoute = "updates",
                    )
                }
            }
            initialAnnouncementsLoaded = true
            lastKnownAnnouncementIds = list.map { it.id }.toSet()
            UiState.Success(list)
        }
        .catch { err -> emit(UiState.Error(extractFirestoreMessage(unwrapOrRethrow(err), "Failed to load announcements"))) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminInboxState: StateFlow<UiState<List<AdminReport>>> = if (isAdmin) {
        repository.observeAdminInbox()
            .map<List<AdminReport>, UiState<List<AdminReport>>> { list ->
                if (initialInboxLoaded) {
                    list.filter { it.id !in lastKnownReportIds && !it.resolved }.forEach { rep ->
                        NeonNotifications.showNotification(
                            context = appContext,
                            channelId = NeonNotifications.CHANNEL_ADMIN,
                            title = "Admin Alert: ${rep.category}",
                            body = rep.subject,
                            notificationId = rep.id.hashCode(),
                            deepLinkRoute = "admin",
                        )
                    }
                }
                initialInboxLoaded = true
                lastKnownReportIds = list.map { it.id }.toSet()
                UiState.Success(list)
            }
            .catch { err -> emit(UiState.Error(extractFirestoreMessage(unwrapOrRethrow(err), "Failed to load admin inbox"))) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)
    } else {
        MutableStateFlow(UiState.Success(emptyList()))
    }

    val userReportSummariesState: StateFlow<Map<String, UserReportSummary>> = if (isAdmin) {
        repository.observeUserReportSummaries()
            .map { list -> list.associateBy { it.targetUid.ifBlank { it.id } } }
            .catch { emit(emptyMap()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyMap())
    } else {
        MutableStateFlow(emptyMap())
    }

    private val serverMessagesFlow: StateFlow<UiState<List<ChatMessage>>> = _activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) flowOf(UiState.Success(emptyList()))
            else repository.observeMessages(currentUserId, chatId)
                .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                .catch { err -> emit(UiState.Error(extractFirestoreMessage(unwrapOrRethrow(err), "Failed to load messages"))) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = combine(
        _activeChatId,
        serverMessagesFlow,
        _pendingMessagesByChat,
        blockedByMap,
        chatPrefsState,
    ) { chatId, serverState, pendingMap, currentBlockedByMap, prefs ->
        if (chatId.isNullOrBlank()) return@combine UiState.Success(emptyList())
        val partnerUid = resolvePartnerUidForChat(chatId)
        if (partnerUid.isNotBlank() && isUserBlockedBy(currentUserId, partnerUid, currentBlockedByMap)) {
            return@combine UiState.Success(emptyList())
        }
        val cutoffMs = prefs.deletedChatCutoffsMs[chatId] ?: 0L
        val nowMs = System.currentTimeMillis()
        when (serverState) {
            is UiState.Success -> {
                val visibleServer = serverState.data.filter { msg ->
                    val createdOk = if (cutoffMs > 0L) {
                        val createdMs = msg.createdAt?.toDate()?.time ?: msg.localOrderMs
                        createdMs > cutoffMs
                    } else true
                    val notExpired = msg.expiresAt?.toDate()?.time?.let { it > nowMs } != false
                    createdOk && notExpired
                }
                val pending = pendingMap[chatId].orEmpty().filter { msg ->
                    msg.expiresAt?.toDate()?.time?.let { it > nowMs } != false
                }
                val merged = mergeMessagesWithDedup(visibleServer, pending)
                // Clean up pending items that arrived from server
                val serverIds = serverState.data.map { it.clientTempId }.toSet()
                if (pending.any { it.clientTempId in serverIds }) {
                    val remaining = pending.filterNot { it.clientTempId in serverIds }
                    _pendingMessagesByChat.value = _pendingMessagesByChat.value + (chatId to remaining)
                }
                UiState.Success(merged)
            }
            else -> serverState
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val diagnosticsState: StateFlow<DiagnosticsSnapshot> = combine(
        connectionState,
        _fcmStatus,
        _fcmTokenPreview,
        _lastSyncMs,
    ) { conn, fcm, tokenPrev, syncMs ->
        DiagnosticsSnapshot(
            googleEmail = currentUserEmail,
            emailVerified = currentEmailVerified,
            databaseId = databaseId,
            projectId = projectId,
            connectionState = conn,
            fcmStatus = fcm,
            fcmTokenPreview = tokenPrev,
            lastSyncTimeMs = syncMs,
            appVersion = "1.0",
            packageName = appContext.packageName,
            cloudinaryConfigured = ImageCompressor.isCloudinaryConfigured(),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DiagnosticsSnapshot())

    init {
        networkMonitor.start()
        profileCache.observeAllUsers()
        NeonNotifications.ensureChannels(appContext)
        registerFcmToken()
        // Auto-retry queued failed messages when connectivity returns
        viewModelScope.launch {
            connectionState.collect { state ->
                if (state == ConnectionState.CONNECTED) {
                    retryAllPendingMessages()
                    refreshStories(restartStream = true)
                    if (_isAppForeground.value) {
                        repository.updatePresence(true)
                    }
                }
            }
        }
        // Keep online presence fresh while active in foreground
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                if (_isAppForeground.value && connectionState.value == ConnectionState.CONNECTED) {
                    repository.updatePresence(true)
                }
            }
        }
    }

    fun onLifecycleResume() {
        _isAppForeground.value = true
        _lastSyncMs.value = System.currentTimeMillis()
        profileCache.observeAllUsers(forceRestart = !profileCache.isSynced.value)
        verifyServerBanAndSetupStatus(silent = true)
        refreshStories()
        viewModelScope.launch { repository.updatePresence(true) }
    }

    fun verifyServerBanAndSetupStatus(
        silent: Boolean = false,
        onUnbanned: () -> Unit = {},
    ) {
        viewModelScope.launch {
            repository.fetchMyProfileFromServer(currentUserId)
                .onSuccess { profile ->
                    _lastSyncMs.value = System.currentTimeMillis()
                    if (profile == null) {
                        _bannedState.value = null
                        if (!silent) _toastEvents.tryEmit("Profile checked — complete setup to continue.")
                        return@onSuccess
                    }
                    val merged = mergeAuthoritativeProfile(_localSavedProfile.value, profile)
                    if (merged != null) {
                        _localSavedProfile.value = merged
                        profileCache.put(merged)
                        if (merged.profileCompleted ||
                            merged.displayName.trim().length >= 2 ||
                            merged.username.isNotBlank()
                        ) {
                            chatPrefs.saveCachedProfile(merged)
                        }
                    }
                    if (profile.isBanned && !isAdmin) {
                        val reason = profile.banReason.trim()
                            .ifBlank { "Account is banned until unbanned by admin." }
                        _bannedState.value = reason
                        if (!silent) _toastEvents.tryEmit("Account is still banned: $reason")
                    } else {
                        val wasBanned = _bannedState.value != null
                        _bannedState.value = null
                        if (wasBanned) onUnbanned()
                        if (!silent) _toastEvents.tryEmit("Account status active!")
                    }
                }
                .onFailure { err ->
                    if (!silent) {
                        _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not verify status right now."))
                    }
                }
        }
    }

    fun refreshMyProfile(
        onDone: (Result<UserProfile?>) -> Unit = {},
    ) {
        viewModelScope.launch {
            profileCache.observeAllUsers(forceRestart = true)
            val result = repository.fetchMyProfileFromServer(currentUserId)
            result.onSuccess { profile ->
                _lastSyncMs.value = System.currentTimeMillis()
                if (profile != null) {
                    val merged = mergeAuthoritativeProfile(_localSavedProfile.value, profile)
                    if (merged != null) {
                        _localSavedProfile.value = merged
                        profileCache.put(merged)
                        if (merged.profileCompleted ||
                            merged.displayName.trim().length >= 2 ||
                            merged.username.isNotBlank()
                        ) {
                            chatPrefs.saveCachedProfile(merged)
                        }
                    }
                    if (profile.isBanned && !isAdmin) {
                        val reason = profile.banReason.trim()
                            .ifBlank { "Account is banned until unbanned by admin." }
                        _bannedState.value = reason
                        _toastEvents.tryEmit("Account banned: $reason")
                    } else {
                        _bannedState.value = null
                        _toastEvents.tryEmit("Profile synced!")
                    }
                } else {
                    _toastEvents.tryEmit("Profile synced!")
                }
            }.onFailure { err ->
                _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not refresh profile."))
            }
            onDone(result)
        }
    }

    fun onLifecyclePause() {
        _isAppForeground.value = false
        repository.setPresenceFireAndForget(false)
    }

    fun registerFcmToken() {
        _fcmStatus.value = "Refreshing…"
        FirebaseMessaging.getInstance().token
            .addOnSuccessListener { token ->
                _fcmTokenPreview.value = token.take(16) + "…"
                _fcmStatus.value = "Registered"
                val deviceId = NeonNotifications.getStableDeviceId(appContext)
                viewModelScope.launch { repository.saveDeviceToken(deviceId, token) }
            }
            .addOnFailureListener { err ->
                Log.w("NeonFCM", "Token fetch failed: ${err.message}")
                _fcmStatus.value = "Unavailable (${err.localizedMessage?.take(30) ?: "offline"})"
            }
    }

    fun setActiveChat(chatId: String?) {
        _activeChatId.value = chatId
    }

    fun setActiveStory(storyId: String?, markSeen: Boolean = true) {
        _activeStoryId.value = storyId
        if (!storyId.isNullOrBlank() && markSeen) {
            val updated = _seenStoryIds.value + storyId
            _seenStoryIds.value = updated
            StoryLocalCache.saveSeenIds(appContext, currentUserId, updated)
            viewModelScope.launch { repository.markStorySeen(storyId) }
        }
    }

    fun ensureProfileSynced(uid: String) {
        if (uid.isBlank()) return
        profileCache.ensureListening(uid)
        viewModelScope.launch {
            profileCache.refreshUser(uid)
        }
    }

    fun setBlockState(targetUid: String, blocked: Boolean) {
        if (targetUid.isBlank() || targetUid == currentUserId) return
        viewModelScope.launch {
            chatPrefs.setBlocked(targetUid, blocked)
            repository.setBlockState(targetUid, blocked)
                .onSuccess {
                    _toastEvents.tryEmit(if (blocked) "Blocked contact" else "Unblocked contact")
                }
                .onFailure { err ->
                    chatPrefs.setBlocked(targetUid, !blocked)
                    _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update block status."))
                }
        }
    }

    fun setBlockStateForMany(targetUids: Collection<String>, blocked: Boolean) {
        val targets = targetUids.filter { it.isNotBlank() && it != currentUserId }.distinct()
        if (targets.isEmpty()) return
        viewModelScope.launch {
            var anyFailed = false
            targets.forEach { targetUid ->
                chatPrefs.setBlocked(targetUid, blocked)
                val res = repository.setBlockState(targetUid, blocked)
                if (res.isFailure) {
                    anyFailed = true
                    chatPrefs.setBlocked(targetUid, !blocked)
                }
            }
            if (anyFailed) {
                _toastEvents.tryEmit("Could not update block status for some contacts.")
            } else {
                _toastEvents.tryEmit(
                    if (blocked) {
                        if (targets.size > 1) "Blocked ${targets.size} contacts" else "Blocked contact"
                    } else {
                        if (targets.size > 1) "Unblocked ${targets.size} contacts" else "Unblocked contact"
                    }
                )
            }
        }
    }

    fun startChatWith(partnerUid: String, onOpen: (String) -> Unit) {
        val status = canOpenChatWith(partnerUid)
        if (!status.allowed) {
            _toastEvents.tryEmit(status.message)
            return
        }
        val existingThread = (chatsState.value as? UiState.Success)?.data?.firstOrNull {
            !it.isGroup && partnerUid in it.participantIds
        }
        if (existingThread == null && partnerUid in iBlockedUids.value) {
            _toastEvents.tryEmit("Blocked: chat cannot be started while blocked.")
            return
        }
        viewModelScope.launch {
            profileCache.ensureListening(partnerUid)
            repository.getOrCreateChat(partnerUid)
                .onSuccess { thread ->
                    chatPrefs.restoreDeletedChat(thread.id)
                    val cleanThread = sanitizeRestoredThread(
                        thread,
                        chatPrefsState.value.deletedChatCutoffsMs[thread.id] ?: 0L,
                    )
                    _pendingCreatedChats.value = _pendingCreatedChats.value + (thread.id to cleanThread)
                    _activeChatId.value = thread.id
                    launch { profileCache.refreshUser(partnerUid) }
                    onOpen(thread.id)
                }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not start chat.")) }
        }
    }

    fun createGroupChat(
        groupName: String,
        memberUids: List<String>,
        avatarUri: Uri? = null,
        disappearingSeconds: Long = 0L,
        allowMembersEditInfo: Boolean = true,
        allowMembersSendMessages: Boolean = true,
        allowMembersAddMembers: Boolean = true,
        onError: (String) -> Unit = {},
        onCreated: (String) -> Unit = {},
    ) {
        if (_bannedState.value != null && !isAdmin) {
            val msg = "Cannot create group: account is banned."
            _toastEvents.tryEmit(msg)
            onError(msg)
            return
        }
        val cleanMembers = memberUids.filter { it.isNotBlank() && it != currentUserId }.distinct()
        if (cleanMembers.isEmpty()) {
            val msg = "Select at least 1 member."
            _toastEvents.tryEmit(msg)
            onError(msg)
            return
        }
        viewModelScope.launch {
            try {
                var compressedAvatar: CompressedImageResult? = null
                if (avatarUri != null) {
                    _uploadProgress.value = "Preparing group photo…"
                    val compRes = ImageCompressor.compressUri(appContext, avatarUri, MAX_DIM_AVATAR)
                    if (compRes.isFailure) {
                        val msg = compRes.exceptionOrNull()?.message ?: "Could not process group photo."
                        _uploadProgress.value = null
                        _toastEvents.tryEmit(msg)
                        onError(msg)
                        return@launch
                    }
                    compressedAvatar = compRes.getOrNull()
                }
                _uploadProgress.value = "Creating group…"
                repository.createGroupChat(
                    groupName = groupName,
                    memberUids = cleanMembers,
                    compressedAvatar = compressedAvatar,
                    disappearingSeconds = disappearingSeconds,
                    allowMembersEditInfo = allowMembersEditInfo,
                    allowMembersSendMessages = allowMembersSendMessages,
                    allowMembersAddMembers = allowMembersAddMembers,
                ).onSuccess { createdThread ->
                    if (compressedAvatar != null && createdThread.groupAvatarMediaPath.isNotBlank()) {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val bmp = BitmapFactory.decodeByteArray(compressedAvatar.bytes, 0, compressedAvatar.bytes.size)
                                if (bmp != null) {
                                    val cacheKey = buildMediaCacheKey(
                                        createdThread.groupAvatarMediaPath,
                                        createdThread.groupAvatarMediaVersion,
                                        0L,
                                    )
                                    MediaCache.put(appContext, createdThread.groupAvatarMediaPath, cacheKey, bmp, compressedAvatar.bytes)
                                }
                            }
                        }
                    }
                    cleanMembers.forEach { profileCache.ensureListening(it) }
                    chatPrefs.restoreDeletedChat(createdThread.id)
                    _pendingCreatedChats.value = _pendingCreatedChats.value + (createdThread.id to createdThread)
                    _activeChatId.value = createdThread.id
                    _toastEvents.tryEmit("Group created!")
                    onCreated(createdThread.id)
                }.onFailure { err ->
                    val msg = extractFirestoreMessage(err, "Could not create group right now.")
                    _toastEvents.tryEmit(msg)
                    onError(msg)
                }
            } finally {
                _uploadProgress.value = null
            }
        }
    }

    fun updateGroupInfo(
        chat: ChatThread,
        groupName: String? = null,
        disappearingSeconds: Long? = null,
        avatarUri: Uri? = null,
        onDone: () -> Unit = {},
    ) {
        if (!chat.isGroup) return
        if (!chat.allowMembersEditInfo && !chat.isAdmin(currentUserId)) {
            _toastEvents.tryEmit("Only group admins can edit group info.")
            return
        }
        viewModelScope.launch {
            try {
                var compressed: CompressedImageResult? = null
                if (avatarUri != null) {
                    _uploadProgress.value = "Updating group photo…"
                    val compRes = ImageCompressor.compressUri(appContext, avatarUri, MAX_DIM_AVATAR)
                    if (compRes.isFailure) {
                        _toastEvents.tryEmit(compRes.exceptionOrNull()?.message ?: "Could not process photo.")
                        return@launch
                    }
                    compressed = compRes.getOrNull()
                }
                repository.updateGroupInfo(
                    chatId = chat.id,
                    groupName = groupName,
                    disappearingSeconds = disappearingSeconds,
                    compressedAvatar = compressed,
                    currentAvatarVersion = chat.groupAvatarMediaVersion,
                ).onSuccess {
                    _toastEvents.tryEmit("Group updated")
                    onDone()
                }.onFailure { err ->
                    _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update group."))
                }
            } finally {
                _uploadProgress.value = null
            }
        }
    }

    fun updateGroupPermissions(
        chat: ChatThread,
        allowMembersEditInfo: Boolean,
        allowMembersSendMessages: Boolean,
        allowMembersAddMembers: Boolean,
        disappearingSeconds: Long,
        onDone: () -> Unit = {},
    ) {
        if (!chat.isGroup || !chat.isAdmin(currentUserId)) {
            _toastEvents.tryEmit("Only group admins can update permissions.")
            return
        }
        viewModelScope.launch {
            repository.updateGroupPermissions(
                chatId = chat.id,
                allowMembersEditInfo = allowMembersEditInfo,
                allowMembersSendMessages = allowMembersSendMessages,
                allowMembersAddMembers = allowMembersAddMembers,
                disappearingSeconds = disappearingSeconds,
            ).onSuccess {
                _toastEvents.tryEmit("Group permissions saved")
                onDone()
            }.onFailure { err ->
                _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update permissions."))
            }
        }
    }

    fun addGroupMembers(
        chat: ChatThread,
        newMemberUids: List<String>,
        onDone: () -> Unit = {},
    ) {
        if (!chat.isGroup) return
        if (!chat.allowMembersAddMembers && !chat.isAdmin(currentUserId)) {
            _toastEvents.tryEmit("Only group admins can add members.")
            return
        }
        val toAdd = newMemberUids.filter { it.isNotBlank() && it !in chat.participantIds }.distinct()
        if (toAdd.isEmpty()) return
        viewModelScope.launch {
            repository.addGroupMembers(chat.id, chat.participantIds, toAdd)
                .onSuccess {
                    toAdd.forEach { profileCache.ensureListening(it) }
                    _toastEvents.tryEmit("Added ${toAdd.size} member(s)")
                    onDone()
                }
                .onFailure { err ->
                    _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not add members."))
                }
        }
    }

    fun leaveGroup(chat: ChatThread, onLeft: () -> Unit = {}) {
        if (!chat.isGroup) return
        viewModelScope.launch {
            repository.leaveGroup(chat.id, chat.participantIds, chat.adminIds)
                .onSuccess {
                    _pendingCreatedChats.value = _pendingCreatedChats.value - chat.id
                    if (_activeChatId.value == chat.id) _activeChatId.value = null
                    _toastEvents.tryEmit("Left group")
                    onLeft()
                }
                .onFailure { err ->
                    _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not leave group."))
                }
        }
    }

    fun addChatByUsername(
        rawUsername: String,
        initialMessage: String = "",
        onOpenChat: (String) -> Unit,
        onResult: (isError: Boolean, message: String) -> Unit,
    ) {
        val clean = rawUsername.trim().removePrefix("@").replace(Regex("\\s+"), "").lowercase()
        val messageText = initialMessage.trim().take(1500)
        if (clean.isEmpty()) {
            onResult(true, "Enter a valid username first.")
            return
        }
        val myProfile = (myProfileState.value as? UiState.Success)?.data
        val selfUsername = myProfile?.usernameLower?.ifBlank {
            myProfile.username.trim().removePrefix("@").lowercase()
        }.orEmpty()
        if (selfUsername.isNotBlank() && clean == selfUsername) {
            onResult(true, "Cannot message your own account")
            return
        }
        viewModelScope.launch {
            try {
                repository.findUserByUsername(
                    rawUsername = clean,
                    cachedProfiles = profileCache.profiles.value.values,
                )
                    .onSuccess { found ->
                        when {
                            found == null -> onResult(true, "Account not found")
                            found.resolvedUid == currentUserId -> onResult(true, "Cannot message your own account")
                            isBlockedBy(found.resolvedUid) -> onResult(true, "You have been blocked")
                            found.resolvedUid in iBlockedUids.value -> onResult(true, "Blocked: cannot message a blocked account")
                            else -> {
                                val partnerUid = found.resolvedUid
                                profileCache.put(found)
                                profileCache.ensureListening(partnerUid)
                                repository.getOrCreateChat(partnerUid)
                                    .onSuccess { thread ->
                                        chatPrefs.restoreDeletedChat(thread.id)
                                        val cleanThread = sanitizeRestoredThread(
                                            thread,
                                            chatPrefsState.value.deletedChatCutoffsMs[thread.id] ?: 0L,
                                        )
                                        var deliveredThread = cleanThread
                                        if (messageText.isNotBlank()) {
                                            val tempId = "tmp_${UUID.randomUUID().toString().take(12)}"
                                            val liveSenderName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { initialDisplayName }
                                                ?: initialDisplayName
                                            val sendRes = repository.sendMessage(
                                                chatId = thread.id,
                                                participantIds = thread.participantIds,
                                                text = messageText,
                                                clientTempId = tempId,
                                                senderName = liveSenderName,
                                                isGroup = false,
                                                disappearingSeconds = thread.disappearingSeconds,
                                            )
                                            if (sendRes.isFailure) {
                                                val sendErr = sendRes.exceptionOrNull()
                                                    ?: IllegalStateException("Could not deliver message right now. Please try again.")
                                                onResult(true, extractFirestoreMessage(sendErr, "Could not deliver message right now. Please try again."))
                                                return@onSuccess
                                            }
                                            deliveredThread = cleanThread.copy(
                                                lastMessageText = messageText.take(200),
                                                lastMessageSenderId = currentUserId,
                                                lastMessageStatus = "sent",
                                                lastMessageAt = com.google.firebase.Timestamp.now(),
                                                updatedAt = com.google.firebase.Timestamp.now(),
                                                unreadBy = partnerUid,
                                            )
                                        }
                                        _pendingCreatedChats.value = _pendingCreatedChats.value + (thread.id to deliveredThread)
                                        _activeChatId.value = thread.id
                                        if (messageText.isBlank()) {
                                            recordStoryContactUid(partnerUid)
                                        }
                                        launch { profileCache.refreshUser(partnerUid) }
                                        onResult(
                                            false,
                                            if (messageText.isNotBlank()) "Message delivered to @$clean!" else "Chat ready with @$clean!",
                                        )
                                        onOpenChat(thread.id)
                                    }
                                    .onFailure { err ->
                                        onResult(true, extractFirestoreMessage(err, "Could not open chat right now. Please try again."))
                                    }
                            }
                        }
                    }
                    .onFailure { err ->
                        onResult(true, extractFirestoreMessage(err, "Could not look up @$clean right now. Try again."))
                    }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onResult(true, extractFirestoreMessage(e, "Could not send message right now."))
            }
        }
    }

    fun saveUsernameQuick(
        rawUsername: String,
        onStatus: (isError: Boolean, message: String) -> Unit,
    ) {
        val clean = com.example.data.normalizeUsername(rawUsername)
        val validationErr = com.example.data.validateUsername(clean)
        if (validationErr != null) {
            onStatus(true, validationErr)
            return
        }
        val currentProfile = (myProfileState.value as? UiState.Success)?.data
        val safeName = currentProfile?.displayName?.ifBlank { null }
            ?: initialDisplayName.ifBlank { null }
            ?: currentUserEmail.substringBefore("@").ifBlank { null }
            ?: clean
        val safeBio = currentProfile?.bio.orEmpty()

        viewModelScope.launch {
            try {
                val res = repository.claimProfileAtomic(
                    displayName = safeName,
                    rawUsername = clean,
                    bio = safeBio,
                    email = currentUserEmail,
                    isAdminAccount = isAdmin,
                )
                res.onSuccess { savedProfile ->
                    chatPrefs.markProfileCompleted(true)
                    profileCache.putOptimistic(savedProfile)
                    onStatus(false, "Username @$clean saved & synced live!")
                }.onFailure { err ->
                    onStatus(true, extractFirestoreMessage(err, err.message ?: "Could not save @$clean."))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onStatus(true, extractFirestoreMessage(e, errMsgFallback(clean)))
            }
        }
    }

    private fun errMsgFallback(clean: String): String = "Could not save @$clean right now."

    fun sendMessage(
        chat: ChatThread,
        text: String,
        imageUri: Uri? = null,
        viewOnce: Boolean = false,
        replyTo: ChatMessage? = null,
        replyToSenderName: String = "",
    ) {
        if (_bannedState.value != null && !isAdmin) {
            _toastEvents.tryEmit("Cannot send: account is banned or signed out.")
            return
        }
        if (chat.isGroup) {
            if (!chat.allowMembersSendMessages && !chat.isAdmin(currentUserId)) {
                _toastEvents.tryEmit("Only admins can send messages in this group.")
                return
            }
        } else {
            val partnerUid = chat.partnerUid(currentUserId)
            val actionType = if (imageUri != null) "media" else "message"
            val guard = guardOutgoingAction(actionType, currentUserId, partnerUid, blockedByMap.value) { Unit }
            if (guard is OutgoingActionResult.Blocked) {
                _toastEvents.tryEmit(guard.reason)
                return
            }
            if (partnerUid in iBlockedUids.value) {
                _toastEvents.tryEmit("Blocked: message, photo, or voice note cannot go through")
                return
            }
        }
        val partnerUidForErr = if (chat.isGroup) "" else chat.partnerUid(currentUserId)
        val tempId = "tmp_${UUID.randomUUID().toString().take(12)}"
        val replyId = replyTo?.id.orEmpty()
        val replySnippet = replyTo?.let {
            when {
                it.deleted -> "Deleted message"
                it.viewOnce -> "① 1-Seen message"
                it.messageType == "IMAGE" && it.text.isBlank() -> "Photo"
                else -> it.text.take(120)
            }
        }.orEmpty()
        viewModelScope.launch {
            var compressed: CompressedImageResult? = null
            if (imageUri != null) {
                _uploadProgress.value = "Compressing photo…"
                val compResult = ImageCompressor.compressUri(appContext, imageUri, MAX_DIM_CHAT_IMAGE)
                if (compResult.isFailure) {
                    _uploadProgress.value = null
                    _toastEvents.tryEmit(compResult.exceptionOrNull()?.message ?: "Photo compression failed.")
                    return@launch
                }
                compressed = compResult.getOrNull()
                _uploadProgress.value = "Sending photo…"
            }

            val liveSenderName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { initialDisplayName }
                ?: initialDisplayName
            val pendingExpiresAt = if (chat.disappearingSeconds > 0L) {
                com.google.firebase.Timestamp(java.util.Date(System.currentTimeMillis() + chat.disappearingSeconds * 1000L))
            } else {
                null
            }
            val pendingMsg = ChatMessage(
                id = tempId,
                chatId = chat.id,
                senderId = currentUserId,
                senderName = liveSenderName,
                participantIds = chat.participantIds,
                text = text.trim(),
                messageType = if (imageUri != null) "IMAGE" else "TEXT",
                viewOnce = viewOnce,
                openedByReceiver = false,
                replyToId = replyId,
                replyToText = replySnippet,
                replyToSenderName = replyToSenderName,
                clientTempId = tempId,
                status = "sending",
                expiresAt = pendingExpiresAt,
                localOrderMs = System.currentTimeMillis(),
                localPendingMediaBytes = compressed?.bytes,
            )
            addOrUpdatePending(chat.id, pendingMsg)

            val result = repository.sendMessage(
                chatId = chat.id,
                participantIds = chat.participantIds,
                text = text,
                clientTempId = tempId,
                senderName = liveSenderName,
                compressedImage = compressed,
                viewOnce = viewOnce,
                replyToId = replyId,
                replyToText = replySnippet,
                replyToSenderName = replyToSenderName,
                isGroup = chat.isGroup,
                disappearingSeconds = chat.disappearingSeconds,
            )
            _uploadProgress.value = null
            if (result.isFailure) {
                val err = result.exceptionOrNull()
                val errMsg = err?.message.orEmpty()
                val isBlockedErr = !chat.isGroup && (errMsg.contains("Blocked", ignoreCase = true) ||
                    (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                if (isBlockedErr) {
                    val current = _pendingMessagesByChat.value[chat.id].orEmpty()
                    _pendingMessagesByChat.value = _pendingMessagesByChat.value +
                        (chat.id to current.filterNot { it.clientTempId == tempId })
                    _toastEvents.tryEmit(
                        if (errMsg.contains("You have been blocked", ignoreCase = true) || isBlockedBy(partnerUidForErr)) {
                            "You have been blocked"
                        } else {
                            "Blocked: message, photo, or voice note cannot go through"
                        }
                    )
                } else {
                    addOrUpdatePending(chat.id, pendingMsg.copy(status = computeNextRetryState("sending", false)))
                    _toastEvents.tryEmit("Waiting for internet — tap message to retry.")
                }
            }
        }
    }

    fun retryMessage(chat: ChatThread, pendingMsg: ChatMessage) {
        val partnerUid = if (chat.isGroup) "" else chat.partnerUid(currentUserId)
        if (!chat.isGroup && isBlockedBy(partnerUid)) {
            val current = _pendingMessagesByChat.value[chat.id].orEmpty()
            _pendingMessagesByChat.value = _pendingMessagesByChat.value +
                (chat.id to current.filterNot { it.clientTempId == pendingMsg.clientTempId })
            _toastEvents.tryEmit("You have been blocked")
            return
        }
        if (!chat.isGroup && partnerUid in iBlockedUids.value) {
            val current = _pendingMessagesByChat.value[chat.id].orEmpty()
            _pendingMessagesByChat.value = _pendingMessagesByChat.value +
                (chat.id to current.filterNot { it.clientTempId == pendingMsg.clientTempId })
            _toastEvents.tryEmit("Blocked: message, photo, or voice note cannot go through")
            return
        }
        viewModelScope.launch {
            addOrUpdatePending(chat.id, pendingMsg.copy(status = computeNextRetryState(pendingMsg.status, false)))
            val result = repository.sendMessage(
                chatId = chat.id,
                participantIds = chat.participantIds,
                text = pendingMsg.text,
                clientTempId = pendingMsg.clientTempId,
                senderName = pendingMsg.senderName,
                compressedImage = null,
                viewOnce = pendingMsg.viewOnce,
                replyToId = pendingMsg.replyToId,
                replyToText = pendingMsg.replyToText,
                replyToSenderName = pendingMsg.replyToSenderName,
                isGroup = chat.isGroup,
                disappearingSeconds = chat.disappearingSeconds,
            )
            if (result.isFailure) {
                val err = result.exceptionOrNull()
                if (!chat.isGroup && (err?.message.orEmpty().contains("Blocked", ignoreCase = true) ||
                        (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                ) {
                    val current = _pendingMessagesByChat.value[chat.id].orEmpty()
                    _pendingMessagesByChat.value = _pendingMessagesByChat.value +
                        (chat.id to current.filterNot { it.clientTempId == pendingMsg.clientTempId })
                    _toastEvents.tryEmit(
                        if (err?.message.orEmpty().contains("You have been blocked", ignoreCase = true) || isBlockedBy(partnerUid)) {
                            "You have been blocked"
                        } else {
                            "Blocked: message, photo, or voice note cannot go through"
                        }
                    )
                } else {
                    addOrUpdatePending(chat.id, pendingMsg.copy(status = "failed"))
                    _toastEvents.tryEmit("Still offline — will retry automatically.")
                }
            }
        }
    }

    private fun retryAllPendingMessages() {
        val chats = (chatsState.value as? UiState.Success)?.data ?: return
        val byId = chats.associateBy { it.id }
        _pendingMessagesByChat.value.forEach { (chatId, list) ->
            val chat = byId[chatId] ?: return@forEach
            list.filter { it.status == "failed" }.forEach { retryMessage(chat, it) }
        }
    }

    private fun addOrUpdatePending(chatId: String, msg: ChatMessage) {
        val current = _pendingMessagesByChat.value[chatId].orEmpty().toMutableList()
        val idx = current.indexOfFirst { it.clientTempId == msg.clientTempId }
        if (idx >= 0) current[idx] = msg else current.add(msg)
        _pendingMessagesByChat.value = _pendingMessagesByChat.value + (chatId to current)
    }

    fun markChatRead(chat: ChatThread, messages: List<ChatMessage>) {
        if (!_isAppForeground.value) return
        val sendReadReceipt = (myProfileState.value as? UiState.Success)?.data?.readReceiptsEnabled != false
        viewModelScope.launch { repository.markChatReadAndMessagesRead(chat, messages, sendReadReceipt) }
    }

    fun setTyping(chatId: String, typing: Boolean) {
        viewModelScope.launch { repository.setTyping(chatId, typing) }
    }

    fun sendVoiceMessage(chat: ChatThread, voice: RecordedVoiceResult, viewOnce: Boolean) {
        if (_bannedState.value != null && !isAdmin) {
            _toastEvents.tryEmit("Cannot send: account is banned or signed out.")
            return
        }
        val partnerUid = if (chat.isGroup) "" else chat.partnerUid(currentUserId)
        if (chat.isGroup) {
            if (!chat.allowMembersSendMessages && !chat.isAdmin(currentUserId)) {
                _toastEvents.tryEmit("Only admins can send messages in this group.")
                return
            }
        } else {
            val guard = guardOutgoingAction("voice", currentUserId, partnerUid, blockedByMap.value) { Unit }
            if (guard is OutgoingActionResult.Blocked) {
                _toastEvents.tryEmit(guard.reason)
                return
            }
            if (partnerUid in iBlockedUids.value) {
                _toastEvents.tryEmit("Blocked: message, photo, or voice note cannot go through")
                return
            }
        }
        val tempId = "tmp_v_${UUID.randomUUID().toString().take(10)}"
        val liveSenderName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { initialDisplayName }
            ?: initialDisplayName
        viewModelScope.launch {
            _uploadProgress.value = "Sending voice note…"
            val res = repository.sendVoiceMessage(
                chatId = chat.id,
                participantIds = chat.participantIds,
                clientTempId = tempId,
                senderName = liveSenderName,
                voice = voice,
                viewOnce = viewOnce,
                isGroup = chat.isGroup,
                disappearingSeconds = chat.disappearingSeconds,
            )
            _uploadProgress.value = null
            res.onFailure { err ->
                val errMsg = err.message.orEmpty()
                val msg = if (!chat.isGroup && (errMsg.contains("You have been blocked", ignoreCase = true) || isBlockedBy(partnerUid))) {
                    "You have been blocked"
                } else if (!chat.isGroup && (errMsg.contains("Blocked", ignoreCase = true) ||
                        (err as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
                ) {
                    "Blocked: message, photo, or voice note cannot go through"
                } else {
                    extractFirestoreMessage(err, "Failed to send voice note.")
                }
                _toastEvents.tryEmit(msg)
            }
        }
    }

    fun sendMediaFromUri(
        chat: ChatThread,
        uri: Uri,
        caption: String = "",
        viewOnce: Boolean = false,
        replyTo: ChatMessage? = null,
        replyToSenderName: String = "",
    ) {
        val mime = runCatching { appContext.contentResolver.getType(uri).orEmpty() }.getOrDefault("")
        when {
            mime.startsWith("video/") -> sendVideoMessage(
                chat = chat,
                videoUri = uri,
                caption = caption,
                viewOnce = viewOnce,
                replyTo = replyTo,
                replyToSenderName = replyToSenderName,
            )
            mime.startsWith("audio/") -> sendAudioFileMessage(
                chat = chat,
                audioUri = uri,
                replyTo = replyTo,
                replyToSenderName = replyToSenderName,
            )
            else -> sendMessage(
                chat = chat,
                text = caption,
                imageUri = uri,
                viewOnce = viewOnce,
                replyTo = replyTo,
                replyToSenderName = replyToSenderName,
            )
        }
    }

    fun sendVideoMessage(
        chat: ChatThread,
        videoUri: Uri,
        caption: String = "",
        viewOnce: Boolean = false,
        replyTo: ChatMessage? = null,
        replyToSenderName: String = "",
    ) {
        if (_bannedState.value != null && !isAdmin) {
            _toastEvents.tryEmit("Cannot send: account is banned or signed out.")
            return
        }
        val partnerUid = if (chat.isGroup) "" else chat.partnerUid(currentUserId)
        if (chat.isGroup) {
            if (!chat.allowMembersSendMessages && !chat.isAdmin(currentUserId)) {
                _toastEvents.tryEmit("Only admins can send messages in this group.")
                return
            }
        } else {
            val guard = guardOutgoingAction("media", currentUserId, partnerUid, blockedByMap.value) { Unit }
            if (guard is OutgoingActionResult.Blocked) {
                _toastEvents.tryEmit(guard.reason)
                return
            }
            if (partnerUid in iBlockedUids.value) {
                _toastEvents.tryEmit("Blocked: message, photo, video, or audio cannot go through")
                return
            }
        }
        val tempId = "tmp_vid_${UUID.randomUUID().toString().take(10)}"
        val liveSenderName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { initialDisplayName }
            ?: initialDisplayName
        val replyId = replyTo?.id.orEmpty()
        val replySnippet = replyTo?.let {
            when {
                it.deleted -> "Deleted message"
                it.viewOnce -> "① 1-Seen message"
                it.messageType == "IMAGE" && it.text.isBlank() -> "Photo"
                it.messageType == "VIDEO" && it.text.isBlank() -> "🎥 Video"
                it.messageType == "AUDIO" -> "🎵 ${it.text}"
                else -> it.text.take(120)
            }
        }.orEmpty()
        viewModelScope.launch {
            _uploadProgress.value = "Preparing video…"
            val durationSec = com.example.data.ChatMediaHelper.extractDurationSec(appContext, videoUri)
            val prepRes = ImageCompressor.prepareStoryVideo(appContext, videoUri)
            if (prepRes.isFailure) {
                _uploadProgress.value = null
                _toastEvents.tryEmit(prepRes.exceptionOrNull()?.message ?: "Could not prepare video.")
                return@launch
            }
            val prepared = prepRes.getOrThrow()
            val res = repository.sendVideoMessage(
                chatId = chat.id,
                participantIds = chat.participantIds,
                clientTempId = tempId,
                senderName = liveSenderName,
                caption = caption,
                video = prepared,
                durationSec = durationSec,
                viewOnce = viewOnce,
                replyToId = replyId,
                replyToText = replySnippet,
                replyToSenderName = replyToSenderName,
                isGroup = chat.isGroup,
                disappearingSeconds = chat.disappearingSeconds,
                onProgress = { label -> _uploadProgress.value = label },
                onMediaPathReady = { path ->
                    com.example.data.MediaCache.cacheVideoBytes(appContext, path, 1L, 0L, prepared.bytes)
                },
            )
            _uploadProgress.value = null
            res.onFailure { err ->
                _toastEvents.tryEmit(extractFirestoreMessage(err, "Failed to send video."))
            }
        }
    }

    fun sendAudioFileMessage(
        chat: ChatThread,
        audioUri: Uri,
        replyTo: ChatMessage? = null,
        replyToSenderName: String = "",
    ) {
        if (_bannedState.value != null && !isAdmin) {
            _toastEvents.tryEmit("Cannot send: account is banned or signed out.")
            return
        }
        val partnerUid = if (chat.isGroup) "" else chat.partnerUid(currentUserId)
        if (chat.isGroup) {
            if (!chat.allowMembersSendMessages && !chat.isAdmin(currentUserId)) {
                _toastEvents.tryEmit("Only admins can send messages in this group.")
                return
            }
        } else {
            val guard = guardOutgoingAction("voice", currentUserId, partnerUid, blockedByMap.value) { Unit }
            if (guard is OutgoingActionResult.Blocked) {
                _toastEvents.tryEmit(guard.reason)
                return
            }
            if (partnerUid in iBlockedUids.value) {
                _toastEvents.tryEmit("Blocked: message, photo, video, or audio cannot go through")
                return
            }
        }
        val tempId = "tmp_aud_${UUID.randomUUID().toString().take(10)}"
        val liveSenderName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { initialDisplayName }
            ?: initialDisplayName
        val replyId = replyTo?.id.orEmpty()
        val replySnippet = replyTo?.let {
            when {
                it.deleted -> "Deleted message"
                it.viewOnce -> "① 1-Seen message"
                it.messageType == "IMAGE" && it.text.isBlank() -> "Photo"
                it.messageType == "VIDEO" && it.text.isBlank() -> "🎥 Video"
                it.messageType == "AUDIO" -> "🎵 ${it.text}"
                else -> it.text.take(120)
            }
        }.orEmpty()
        viewModelScope.launch {
            _uploadProgress.value = "Preparing audio…"
            val prepRes = com.example.data.ChatMediaHelper.prepareAudioUri(appContext, audioUri)
            if (prepRes.isFailure) {
                _uploadProgress.value = null
                _toastEvents.tryEmit(prepRes.exceptionOrNull()?.message ?: "Could not prepare audio file.")
                return@launch
            }
            val prepared = prepRes.getOrThrow()
            val res = repository.sendAudioMessage(
                chatId = chat.id,
                participantIds = chat.participantIds,
                clientTempId = tempId,
                senderName = liveSenderName,
                audio = prepared,
                replyToId = replyId,
                replyToText = replySnippet,
                replyToSenderName = replyToSenderName,
                isGroup = chat.isGroup,
                disappearingSeconds = chat.disappearingSeconds,
                onProgress = { label -> _uploadProgress.value = label },
                onMediaPathReady = { path ->
                    com.example.data.MediaCache.cacheAudioBytes(appContext, path, 1L, 0L, prepared.bytes)
                },
            )
            _uploadProgress.value = null
            res.onFailure { err ->
                _toastEvents.tryEmit(extractFirestoreMessage(err, "Failed to send audio file."))
            }
        }
    }

    fun markViewOnceOpened(chatId: String, message: ChatMessage) {
        // Sender can replay unlimited times; never mark as opened or delete sender's cache
        if (message.senderId == currentUserId) return
        val msgId = message.id
        if (msgId.isNotBlank()) {
            _locallyOpenedViewOnceIds.value = _locallyOpenedViewOnceIds.value + msgId
        }
        if (message.mediaDocPath.isNotBlank()) {
            com.example.data.VoicePlayerHelper.deleteCached(appContext, message.mediaDocPath)
        }
        viewModelScope.launch {
            repository.markViewOnceOpened(chatId, msgId)
                .onFailure { err ->
                    _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not sync lock state."))
                }
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            repository.softDeleteMessage(chatId, messageId)
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not delete message.")) }
        }
    }

    fun deleteSelectedMessages(
        chatId: String,
        selected: List<ChatMessage>,
        latestMessageId: String?,
    ) {
        val pendingTempIds = selected.mapNotNull { it.clientTempId.takeIf(String::isNotBlank) }.toSet()
        if (pendingTempIds.isNotEmpty()) {
            val remainingPending = _pendingMessagesByChat.value[chatId].orEmpty()
                .filterNot { it.clientTempId in pendingTempIds || it.id in pendingTempIds }
            _pendingMessagesByChat.value = _pendingMessagesByChat.value + (chatId to remainingPending)
        }

        val alreadyDeletedIds = selected.filter { it.deleted && it.id.isNotBlank() }.map { it.id }
        val alreadyDeletedMine = selected.filter {
            it.deleted && (it.senderId == currentUserId || isAdmin) && it.id.isNotBlank() && !it.id.startsWith("tmp_")
        }.map { it.id }

        val activeMineIds = selected.filter {
            !it.deleted && it.senderId == currentUserId && it.id.isNotBlank() && !it.id.startsWith("tmp_")
        }.map { it.id }
        val activeOtherIds = selected.filter { !it.deleted && it.senderId != currentUserId && it.id.isNotBlank() }.map { it.id }

        val toHideLocally = (alreadyDeletedIds + activeOtherIds).distinct()
        if (toHideLocally.isNotEmpty()) {
            chatPrefs.hideMessages(toHideLocally)
        }

        viewModelScope.launch {
            if (alreadyDeletedMine.isNotEmpty()) {
                val includesLatest = latestMessageId != null && latestMessageId in alreadyDeletedMine
                repository.hardDeleteMessages(chatId, alreadyDeletedMine, updateThreadPreview = includesLatest)
                    .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not delete placeholder.")) }
            }
            if (activeMineIds.isNotEmpty()) {
                val includesLatest = latestMessageId != null && latestMessageId in activeMineIds
                repository.softDeleteMessages(chatId, activeMineIds, updateThreadPreview = includesLatest)
                    .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not delete message.")) }
            }
        }
    }

    fun editMessage(
        chatId: String,
        messageId: String,
        newText: String,
        isLatestMessage: Boolean,
    ) {
        viewModelScope.launch {
            repository.editMessage(chatId, messageId, newText, updateThreadPreview = isLatestMessage)
                .onSuccess { _toastEvents.tryEmit("Message updated") }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not edit message.")) }
        }
    }

    fun toggleStarMessages(chatId: String, selected: List<ChatMessage>) {
        val ids = selected.filter { !it.deleted && it.id.isNotBlank() && !it.id.startsWith("tmp_") }.map { it.id }
        if (ids.isEmpty()) return
        val nextStarred = !selected.all { it.starred }
        viewModelScope.launch {
            repository.setMessagesStarred(chatId, ids, nextStarred)
                .onSuccess { _toastEvents.tryEmit(if (nextStarred) "Starred" else "Unstarred") }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update star.")) }
        }
    }

    fun togglePinMessages(chatId: String, selected: List<ChatMessage>) {
        val ids = selected.filter { !it.deleted && it.id.isNotBlank() && !it.id.startsWith("tmp_") }.map { it.id }
        if (ids.isEmpty()) return
        val nextPinned = !selected.all { it.pinned }
        viewModelScope.launch {
            repository.setMessagesPinned(chatId, ids, nextPinned)
                .onSuccess { _toastEvents.tryEmit(if (nextPinned) "Pinned message" else "Unpinned message") }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update pin.")) }
        }
    }

    fun forwardMessagesToChat(targetChat: ChatThread, messages: List<ChatMessage>) {
        if (targetChat.isGroup) {
            if (!targetChat.allowMembersSendMessages && !targetChat.isAdmin(currentUserId)) {
                _toastEvents.tryEmit("Only admins can send messages in that group.")
                return
            }
        } else {
            val partnerUid = targetChat.partnerUid(currentUserId)
            val guard = guardOutgoingAction("message", currentUserId, partnerUid, blockedByMap.value) { Unit }
            if (guard is OutgoingActionResult.Blocked) {
                _toastEvents.tryEmit(guard.reason)
                return
            }
            if (partnerUid in iBlockedUids.value) {
                _toastEvents.tryEmit("Blocked: message, photo, or voice note cannot go through")
                return
            }
        }
        val forwardable = messages.filter { !it.deleted && !it.viewOnce && it.text.isNotBlank() }
        if (forwardable.isEmpty()) {
            _toastEvents.tryEmit("Only non-1-Seen text messages can be forwarded.")
            return
        }
        viewModelScope.launch {
            val senderName = (myProfileState.value as? UiState.Success)?.data?.displayName?.ifBlank { initialDisplayName }
                ?: initialDisplayName
            forwardable.forEach { msg ->
                val tempId = "fwd_${UUID.randomUUID().toString().take(10)}"
                repository.sendMessage(
                    chatId = targetChat.id,
                    participantIds = targetChat.participantIds,
                    text = msg.text,
                    clientTempId = tempId,
                    senderName = senderName,
                    isGroup = targetChat.isGroup,
                    disappearingSeconds = targetChat.disappearingSeconds,
                )
            }
            _toastEvents.tryEmit("Forwarded ${forwardable.size} message(s)")
        }
    }

    fun translateMessages(chatId: String, messages: List<ChatMessage>, targetLang: String) {
        val targets = messages.filter {
            !it.deleted && !it.viewOnce && it.id.isNotBlank() && !it.id.startsWith("tmp_") &&
                ((it.messageType == "VOICE" && it.mediaDocPath.isNotBlank()) || it.text.isNotBlank())
        }
        if (targets.isEmpty()) {
            _toastEvents.tryEmit("Nothing translatable in selection.")
            return
        }
        viewModelScope.launch {
            var lastError: String? = null
            targets.forEach { msg ->
                val loadingLabel = if (msg.messageType == "VOICE") {
                    if (targetLang == "ur") "Transcribing & translating to Urdu…" else "Transcribing & translating to English…"
                } else {
                    if (targetLang == "ur") "Translating to Urdu…" else "Translating to English…"
                }
                _translatingMessages.value = _translatingMessages.value + (msg.id to loadingLabel)
                try {
                    val res = if (msg.messageType == "VOICE" && msg.mediaDocPath.isNotBlank()) {
                        repository.translateAndSaveVoiceMessage(
                            context = appContext,
                            chatId = chatId,
                            messageId = msg.id,
                            mediaDocPath = msg.mediaDocPath,
                            targetLang = targetLang,
                        )
                    } else {
                        repository.translateAndSaveMessage(chatId, msg.id, msg.text, targetLang)
                    }
                    if (res.isFailure) {
                        lastError = res.exceptionOrNull()?.message ?: "Translation failed. Please try again."
                    }
                } finally {
                    _translatingMessages.value = _translatingMessages.value - msg.id
                }
            }
            if (lastError != null) {
                _toastEvents.tryEmit(lastError!!)
            } else {
                _toastEvents.tryEmit(if (targetLang == "ur") "Translated to Urdu" else "Translated to English")
            }
        }
    }

    fun showToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun markChatsUnread(chatIds: Collection<String>) {
        val threadsById = (chatsState.value as? UiState.Success)?.data?.associateBy { it.id }.orEmpty()
        viewModelScope.launch {
            chatIds.forEach { id ->
                repository.markChatUnread(id, isGroup = threadsById[id]?.isGroup == true)
            }
            _toastEvents.tryEmit("Marked as unread")
        }
    }

    fun clearChats(chatIds: Collection<String>) {
        val targetIds = chatIds.filter { it.isNotBlank() }.toSet()
        if (targetIds.isEmpty()) return

        com.example.data.VoicePlayerHelper.stop()

        // Immediately hide any visible messages in the active room so the UI empties with animation
        val activeId = _activeChatId.value
        val activeMessages = if (activeId != null && activeId in targetIds) {
            (messagesState.value as? UiState.Success)?.data.orEmpty()
        } else {
            emptyList()
        }
        val activeMsgIds = activeMessages.mapNotNull { it.id.takeIf(String::isNotBlank) }
        if (activeMsgIds.isNotEmpty()) {
            chatPrefs.hideMessages(activeMsgIds)
        }
        val maxVisibleServerMs = activeMessages.mapNotNull { it.createdAt?.toDate()?.time }.maxOrNull() ?: 0L
        if (maxVisibleServerMs > 0L) {
            chatPrefs.markChatsCleared(targetIds, cutoffMs = maxVisibleServerMs)
        } else {
            chatPrefs.markChatsCleared(targetIds, cutoffMs = 0L)
        }

        val pendingMediaPaths = targetIds.flatMap { cid ->
            _pendingMessagesByChat.value[cid].orEmpty().mapNotNull { it.mediaDocPath.takeIf(String::isNotBlank) }
        }
        _pendingMessagesByChat.value = _pendingMessagesByChat.value.filterKeys { it !in targetIds }
        _translatingMessages.value = emptyMap()

        // Update cached/pending chat previews immediately (unread count -> 0)
        _cachedChats.value = _cachedChats.value.map { chat ->
            if (chat.id in targetIds) {
                chat.copy(
                    lastMessageText = "",
                    unreadBy = if (chat.unreadBy == currentUserId) "" else chat.unreadBy,
                    unreadUids = chat.unreadUids - currentUserId,
                    unreadCount = 0L,
                )
            } else chat
        }
        _pendingCreatedChats.value = _pendingCreatedChats.value.mapValues { (cid, chat) ->
            if (cid in targetIds) {
                chat.copy(
                    lastMessageText = "",
                    unreadBy = if (chat.unreadBy == currentUserId) "" else chat.unreadBy,
                    unreadUids = chat.unreadUids - currentUserId,
                    unreadCount = 0L,
                )
            } else chat
        }

        viewModelScope.launch(Dispatchers.IO) {
            pendingMediaPaths.forEach { path ->
                com.example.data.VoicePlayerHelper.deleteCached(appContext, path)
            }
            targetIds.forEach { cid ->
                MediaCache.evictChatCache(appContext, cid)
                repository.clearMyMessagesInChat(cid).onSuccess { result ->
                    if (result.allMessageIds.isNotEmpty()) {
                        chatPrefs.hideMessages(result.allMessageIds)
                    }
                    result.mediaPaths.forEach { path ->
                        com.example.data.VoicePlayerHelper.deleteCached(appContext, path)
                        MediaCache.evictDocPath(appContext, path)
                    }
                }
            }
        }
        _toastEvents.tryEmit("Chat cleared")
    }

    fun deleteChats(chatIds: Collection<String>) {
        val targetIds = chatIds.filter { it.isNotBlank() }.toSet()
        if (targetIds.isEmpty()) return
        val nowMs = System.currentTimeMillis()

        com.example.data.VoicePlayerHelper.stop()
        chatPrefs.markChatsDeleted(targetIds, cutoffMs = nowMs)
        repository.evictCachedChats(currentUserId, targetIds)
        _pendingCreatedChats.value = _pendingCreatedChats.value.filterKeys { it !in targetIds }
        _cachedChats.value = _cachedChats.value.filterNot { it.id in targetIds }
        val pendingVoicePaths = targetIds.flatMap { cid ->
            _pendingMessagesByChat.value[cid].orEmpty().mapNotNull { it.mediaDocPath.takeIf { p -> p.isNotBlank() } }
        }
        _pendingMessagesByChat.value = _pendingMessagesByChat.value.filterKeys { it !in targetIds }
        if (_activeChatId.value in targetIds) {
            _activeChatId.value = null
        }
        deliveredAckKeys.removeAll { key -> targetIds.any { cid -> key.startsWith("$cid:") } }

        viewModelScope.launch(Dispatchers.IO) {
            pendingVoicePaths.forEach { path ->
                com.example.data.VoicePlayerHelper.deleteCached(appContext, path)
            }
            targetIds.forEach { chatId ->
                MediaCache.evictChatCache(appContext, chatId)
                val remoteMediaPaths = repository.deleteChatMessagesAndMedia(chatId)
                remoteMediaPaths.forEach { path ->
                    com.example.data.VoicePlayerHelper.deleteCached(appContext, path)
                    MediaCache.evictDocPath(appContext, path)
                }
            }
        }
        _toastEvents.tryEmit(if (targetIds.size == 1) "Chat deleted" else "Chats deleted")
    }

    fun saveProfile(
        displayName: String,
        rawUsername: String,
        bio: String,
        avatarUri: Uri? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        if (_bannedState.value != null && !isAdmin) {
            val msg = "Cannot update profile: ${_bannedState.value}"
            _toastEvents.tryEmit(msg)
            onError(msg)
            return
        }
        viewModelScope.launch {
            try {
                var compressed: CompressedImageResult? = null
                if (avatarUri != null) {
                    _uploadProgress.value = "Compressing profile photo…"
                    val res = ImageCompressor.compressUri(appContext, avatarUri, MAX_DIM_AVATAR)
                    if (res.isFailure) {
                        val msg = res.exceptionOrNull()?.message ?: "Could not process photo."
                        _toastEvents.tryEmit(msg)
                        onError(msg)
                        return@launch
                    }
                    compressed = res.getOrNull()
                }
                _uploadProgress.value = "Saving profile…"
                val currentProf = _localSavedProfile.value ?: (myProfileState.value as? UiState.Success)?.data
                val result = repository.claimProfileAtomic(
                    displayName = displayName,
                    rawUsername = rawUsername,
                    bio = bio,
                    email = currentUserEmail,
                    isAdminAccount = isAdmin,
                    compressedAvatar = compressed,
                    minAvatarMediaVersion = currentProf?.avatarMediaVersion ?: 0L,
                    minProfileVersion = currentProf?.profileVersion ?: 0L,
                )
                result.onSuccess { savedProfile ->
                    withContext(Dispatchers.IO) {
                        if (compressed != null && savedProfile.avatarMediaPath.isNotBlank()) {
                            runCatching {
                                val bmp = BitmapFactory.decodeByteArray(compressed.bytes, 0, compressed.bytes.size)
                                if (bmp != null) {
                                    val cacheKey = buildMediaCacheKey(
                                        savedProfile.avatarMediaPath,
                                        savedProfile.avatarMediaVersion,
                                        0L,
                                    )
                                    MediaCache.put(appContext, savedProfile.avatarMediaPath, cacheKey, bmp, compressed.bytes)
                                }
                            }
                        }
                        chatPrefs.saveCachedProfile(savedProfile, syncCommit = true)
                    }
                    _localSavedProfile.value = savedProfile
                    profileCache.putOptimistic(savedProfile)
                    _toastEvents.tryEmit("Profile saved & synced live!")
                    onSuccess()
                }.onFailure { err ->
                    val msg = extractFirestoreMessage(err, err.message ?: "Failed to save profile.")
                    _toastEvents.tryEmit(msg)
                    onError(msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = extractFirestoreMessage(e, e.message ?: "Failed to save profile.")
                _toastEvents.tryEmit(msg)
                onError(msg)
            } finally {
                _uploadProgress.value = null
            }
        }
    }

    fun postTextStory(
        text: String,
        gradientIndex: Int,
        audience: String = "CONTACTS",
        onDone: () -> Unit = {},
    ) {
        if (_bannedState.value != null && !isAdmin) {
            _toastEvents.tryEmit("Cannot upload: account is banned or signed out.")
            return
        }
        viewModelScope.launch {
            repository.postTextStory(
                text = text,
                gradientIndex = gradientIndex,
                audience = audience,
                onStoryCreated = { created ->
                    _cachedStories.value = StoryLocalCache.upsertStory(appContext, created)
                },
            )
                .onSuccess { _toastEvents.tryEmit("Story posted!"); onDone() }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Failed to post story.")) }
        }
    }

    fun postImageStory(
        uri: Uri,
        caption: String,
        rotationDeg: Int = 0,
        cropContain: Boolean = true,
        audience: String = "CONTACTS",
        editedBitmap: android.graphics.Bitmap? = null,
        onError: (String) -> Unit = {},
        onDone: () -> Unit = {},
    ) {
        if (_bannedState.value != null && !isAdmin) {
            val msg = "Cannot upload: account is banned or signed out."
            onError(msg)
            _toastEvents.tryEmit(msg)
            return
        }
        viewModelScope.launch {
            _uploadProgress.value = "Compressing story photo…"
            val comp = if (editedBitmap != null) {
                ImageCompressor.compressBitmap(editedBitmap, MAX_DIM_STORY)
            } else {
                ImageCompressor.compressUri(appContext, uri, MAX_DIM_STORY)
            }
            if (comp.isFailure) {
                val msg = comp.exceptionOrNull()?.message ?: "Photo compression failed."
                _uploadProgress.value = null
                onError(msg)
                _toastEvents.tryEmit(msg)
                return@launch
            }
            val compressed = comp.getOrThrow()
            val finalRotation = if (editedBitmap != null) 0 else rotationDeg
            _uploadProgress.value = "Uploading story…"
            val res = repository.postImageStory(
                caption = caption,
                compressedImage = compressed,
                rotationDeg = finalRotation,
                cropContain = cropContain,
                audience = audience,
                onMediaPathReady = { mediaDocPath ->
                    viewModelScope.launch(Dispatchers.IO) {
                        BitmapFactory.decodeByteArray(compressed.bytes, 0, compressed.bytes.size)?.let { bmp ->
                            MediaCache.put(
                                context = appContext,
                                docPath = mediaDocPath,
                                cacheKey = buildMediaCacheKey(mediaDocPath, 1L, 0L),
                                bitmap = bmp,
                                rawBytes = compressed.bytes,
                            )
                        }
                    }
                },
                onStoryCreated = { created ->
                    _cachedStories.value = StoryLocalCache.upsertStory(appContext, created)
                },
            )
            _uploadProgress.value = null
            res.onSuccess { _toastEvents.tryEmit("Photo story posted!"); onDone() }
                .onFailure { err ->
                    val msg = extractFirestoreMessage(err, err.message ?: "Failed to post story.")
                    onError(msg)
                    _toastEvents.tryEmit(msg)
                }
        }
    }

    fun postVideoStory(
        uri: Uri,
        caption: String,
        rotationDeg: Int = 0,
        cropContain: Boolean = true,
        audience: String = "CONTACTS",
        trimStartMs: Long = 0L,
        trimEndMs: Long = Long.MAX_VALUE,
        durationMs: Long = 0L,
        muteVideo: Boolean = false,
        customAudioUri: Uri? = null,
        onError: (String) -> Unit = {},
        onDone: () -> Unit = {},
    ) {
        if (_bannedState.value != null && !isAdmin) {
            val msg = "Cannot upload: account is banned or signed out."
            onError(msg)
            _toastEvents.tryEmit(msg)
            return
        }
        viewModelScope.launch {
            _uploadProgress.value = "Preparing story video…"
            val processedUri = com.example.data.VideoTrimMuxer.processStoryVideo(
                context = appContext,
                sourceUri = uri,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs,
                durationMs = durationMs,
                muteVideo = muteVideo,
                customAudioUri = customAudioUri,
            )
            val prep = ImageCompressor.prepareStoryVideo(appContext, processedUri)
            if (processedUri != uri && processedUri.scheme == "file") {
                processedUri.path?.let { runCatching { java.io.File(it).delete() } }
            }
            if (prep.isFailure) {
                val msg = prep.exceptionOrNull()?.message ?: "Video cannot be uploaded."
                _uploadProgress.value = null
                onError(msg)
                _toastEvents.tryEmit(msg)
                return@launch
            }
            val prepared = prep.getOrThrow()
            _uploadProgress.value = "Uploading video…"
            val res = repository.postVideoStory(
                caption = caption,
                video = prepared,
                rotationDeg = rotationDeg,
                cropContain = cropContain,
                audience = audience,
                onProgress = { label -> _uploadProgress.value = label },
                onMediaPathReady = { mediaDocPath ->
                    MediaCache.cacheVideoBytes(
                        context = appContext,
                        docPath = mediaDocPath,
                        mediaVersion = 1L,
                        updatedAtMillis = 0L,
                        bytes = prepared.bytes,
                    )
                },
                onStoryCreated = { created ->
                    _cachedStories.value = StoryLocalCache.upsertStory(appContext, created)
                },
            )
            _uploadProgress.value = null
            res.onSuccess { _toastEvents.tryEmit("Video story posted!"); onDone() }
                .onFailure { err ->
                    val msg = extractFirestoreMessage(err, err.message ?: "Failed to post video story.")
                    onError(msg)
                    _toastEvents.tryEmit(msg)
                }
        }
    }

    fun toggleStoryLike(storyId: String, liked: Boolean) {
        viewModelScope.launch {
            repository.updateStoryInteraction(storyId = storyId, liked = liked)
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update like.")) }
        }
    }

    fun toggleStoryFollow(storyId: String, followed: Boolean) {
        viewModelScope.launch {
            repository.updateStoryInteraction(storyId = storyId, followed = followed)
                .onSuccess { _toastEvents.tryEmit(if (followed) "Following!" else "Unfollowed") }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update follow.")) }
        }
    }

    fun sendStorySticker(storyId: String, emoji: String) {
        viewModelScope.launch {
            repository.updateStoryInteraction(storyId = storyId, sticker = emoji)
                .onSuccess { _toastEvents.tryEmit("Sent $emoji reaction") }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not send reaction.")) }
        }
    }

    fun replyToStory(story: StoryItem, replyText: String, onDone: () -> Unit = {}) {
        if (story.authorId in mutualBlockedUids.value) {
            _toastEvents.tryEmit("Blocked: message, photo, or voice note cannot go through")
            return
        }
        val clean = replyText.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateStoryInteraction(storyId = story.id, lastReply = clean)
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not save reply.")) }

            if (story.authorId != currentUserId) {
                repository.getOrCreateChat(story.authorId).onSuccess { thread ->
                    _pendingCreatedChats.value = _pendingCreatedChats.value + (thread.id to thread)
                    val participants = listOf(currentUserId, story.authorId).sorted()
                    val senderName = (myProfileState.value as? UiState.Success)?.data?.displayName
                        ?.ifBlank { initialDisplayName } ?: initialDisplayName
                    val snippet = if (story.storyType == "TEXT" && story.text.isNotBlank()) {
                        "Replied to story \"${story.text.take(40)}\": $clean"
                    } else {
                        "Replied to your story: $clean"
                    }
                    repository.sendMessage(
                        chatId = thread.id,
                        participantIds = participants,
                        text = snippet,
                        clientTempId = "srep_${UUID.randomUUID().toString().take(10)}",
                        senderName = senderName,
                    )
                }
            }
            _toastEvents.tryEmit("Reply sent!")
            onDone()
        }
    }

    fun deleteStory(storyId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteStory(storyId)
                .onSuccess {
                    _cachedStories.value = StoryLocalCache.removeStory(appContext, storyId)
                    _toastEvents.tryEmit("Story deleted")
                    onDone()
                }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not delete story.")) }
        }
    }

    fun updateGlobalBanner(
        title: String,
        subtitle: String,
        active: Boolean,
        imageUrl: String,
        imageUri: Uri?,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            var compressed: CompressedImageResult? = null
            if (imageUri != null) {
                _uploadProgress.value = "Compressing banner…"
                val comp = ImageCompressor.compressUri(appContext, imageUri, MAX_DIM_BANNER)
                if (comp.isFailure) {
                    _uploadProgress.value = null
                    _toastEvents.tryEmit(comp.exceptionOrNull()?.message ?: "Banner compression failed.")
                    return@launch
                }
                compressed = comp.getOrNull()
            }
            _uploadProgress.value = "Syncing banner…"
            val res = repository.updateBanner(title, subtitle, active, imageUrl, compressed)
            _uploadProgress.value = null
            res.onSuccess { _toastEvents.tryEmit("Global banner updated live!"); onDone() }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update banner.")) }
        }
    }

    fun publishAnnouncement(title: String, body: String, priority: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.publishAnnouncement(title, body, priority)
                .onSuccess { _toastEvents.tryEmit("Announcement published!"); onDone() }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Failed to publish.")) }
        }
    }

    fun deleteAnnouncement(id: String) {
        viewModelScope.launch { repository.deleteAnnouncement(id) }
    }

    fun refreshUsersDirectory() {
        profileCache.observeAllUsers(forceRestart = true)
    }

    fun lookupAdminUserByUsername(
        rawUsername: String,
        onFound: (UserProfile) -> Unit,
        onStatus: (isError: Boolean, message: String) -> Unit,
    ) {
        val clean = rawUsername.trim().removePrefix("@").lowercase()
        if (clean.isEmpty()) {
            onStatus(true, "Enter a @username.")
            return
        }
        viewModelScope.launch {
            repository.findUserByUsername(
                rawUsername = clean,
                includeBanned = true,
                cachedProfiles = profileCache.profiles.value.values,
            )
                .onSuccess { found ->
                    when {
                        found == null -> onStatus(true, "No NeonChat user found with @$clean.")
                        found.resolvedUid == currentUserId ||
                            isModeratorEmail(found.email) -> {
                            onStatus(true, "Moderator account is hidden from moderation.")
                        }
                        else -> {
                            profileCache.put(found)
                            onStatus(false, "Loaded @${found.username}")
                            onFound(found)
                        }
                    }
                }
                .onFailure { err ->
                    onStatus(true, extractFirestoreMessage(err, err.message ?: "Lookup failed."))
                }
        }
    }

    fun toggleUserBan(targetUid: String, banned: Boolean, reason: String = "") {
        if (banned && profileCache.get(targetUid)?.isProtectedAccount == true) {
            _toastEvents.tryEmit("This account is protected and cannot be banned.")
            return
        }
        val finalReason = if (banned) {
            reason.trim().ifBlank { formatModeratorBanReason(currentUserEmail) }
        } else {
            ""
        }
        viewModelScope.launch {
            repository.setUserBanned(targetUid, banned, finalReason)
                .onSuccess { _toastEvents.tryEmit(if (banned) "Permanently Banned" else "User unbanned & restored") }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Action failed.")) }
        }
    }

    fun toggleUserVerified(targetUid: String, verified: Boolean) {
        viewModelScope.launch {
            repository.setUserVerified(targetUid, verified)
                .onSuccess {
                    _toastEvents.tryEmit(
                        if (verified) "Blue Tick granted & reports reset" else "Blue tick badge removed"
                    )
                }
                .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update badge.")) }
        }
    }

    fun handleReportAction(report: AdminReport, action: String, onDone: () -> Unit = {}) {
        if (!isAdmin) {
            _toastEvents.tryEmit("Moderation option not allowed for this Gmail.")
            return
        }
        viewModelScope.launch {
            when (action) {
                "Ignore" -> {
                    repository.markReportResolved(report.id, true)
                    _toastEvents.tryEmit("Report ignored")
                    onDone()
                }
                "Ban" -> {
                    val targetUid = report.targetUid.trim()
                    if (targetUid.isBlank()) {
                        _toastEvents.tryEmit("No target user linked to this report.")
                        return@launch
                    }
                    repository.setUserBanned(targetUid, true, formatModeratorBanReason(currentUserEmail))
                        .onSuccess {
                            repository.markReportResolved(report.id, true)
                            _toastEvents.tryEmit("Permanently Banned")
                            onDone()
                        }
                        .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Ban failed.")) }
                }
                "Blue Tick" -> {
                    val targetUid = report.targetUid.trim()
                    if (targetUid.isBlank()) {
                        _toastEvents.tryEmit("No target user linked to this report.")
                        return@launch
                    }
                    repository.setUserVerified(targetUid, true)
                        .onSuccess {
                            repository.markReportResolved(report.id, true)
                            _toastEvents.tryEmit("Blue Tick Granted")
                            onDone()
                        }
                        .onFailure { err -> _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not grant Blue Tick.")) }
                }
            }
        }
    }

    fun submitReport(
        category: String,
        subject: String,
        details: String,
        targetUid: String = "",
        onError: () -> Unit = {},
        onDone: () -> Unit = {},
    ) {
        if (category.equals("REPORT", ignoreCase = true) && targetUid.isNotBlank() && profileCache.get(targetUid)?.isProtectedAccount == true) {
            _toastEvents.tryEmit("This account is protected and cannot be reported or auto-banned.")
            onError()
            return
        }
        viewModelScope.launch {
            repository.submitReport(category, subject, details, targetUid)
                .onSuccess {
                    // Keep report count and auto-ban threshold strictly internal; never expose them in UI
                    val toast = when {
                        category.equals("REPORT", ignoreCase = true) -> "Your ID is reported."
                        category.equals("FEEDBACK", ignoreCase = true) -> "Sent to Admin & Moderators!"
                        else -> "Sent to Admin Inbox"
                    }
                    _toastEvents.tryEmit(toast)
                    onDone()
                }
                .onFailure { err ->
                    onError()
                    _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not send report."))
                }
        }
    }

    fun markReportResolved(reportId: String, resolved: Boolean) {
        viewModelScope.launch { repository.markReportResolved(reportId, resolved) }
    }

    fun togglePreference(field: String, enabled: Boolean) {
        _localSavedProfile.value?.let { cur ->
            val updated = when (field) {
                "darkModeEnabled" -> cur.copy(darkModeEnabled = enabled)
                "notificationsEnabled" -> cur.copy(notificationsEnabled = enabled)
                "readReceiptsEnabled" -> cur.copy(readReceiptsEnabled = enabled)
                else -> cur
            }
            _localSavedProfile.value = updated
            chatPrefs.saveCachedProfile(updated)
        }
        viewModelScope.launch { repository.updatePreference(field, enabled) }
    }

    fun savePrivacySettings(
        showOnlineStatus: Boolean,
        profileVisibility: String,
        profileMaxAllowed: Long,
        profileAllowedUids: List<String>,
    ) {
        _localSavedProfile.value?.let { cur ->
            val updated = cur.copy(
                showOnlineStatus = showOnlineStatus,
                profileVisibility = profileVisibility,
                profileMaxAllowed = profileMaxAllowed,
                profileAllowedUids = profileAllowedUids,
            )
            _localSavedProfile.value = updated
            chatPrefs.saveCachedProfile(updated)
            profileCache.putOptimistic(updated)
        }
        viewModelScope.launch {
            repository.updatePrivacySettings(
                showOnlineStatus = showOnlineStatus,
                profileVisibility = profileVisibility,
                profileMaxAllowed = profileMaxAllowed,
                profileAllowedUids = profileAllowedUids,
            ).onFailure { err ->
                _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not sync privacy settings."))
            }
        }
    }

    private fun recordStoryContactUid(targetUid: String) {
        if (targetUid.isBlank() || targetUid == currentUserId) return
        val curProfile = _localSavedProfile.value ?: (myProfileState.value as? UiState.Success)?.data
        val mergedList = (chatPrefsState.value.storyContactUids + curProfile?.storyContactUids.orEmpty() + targetUid)
            .filter { it.isNotBlank() && it != currentUserId }
            .distinct()
            .take(200)
        chatPrefs.addStoryContactUid(targetUid)
        if (curProfile != null) {
            val updated = curProfile.copy(storyContactUids = mergedList)
            _localSavedProfile.value = updated
            chatPrefs.saveCachedProfile(updated)
            profileCache.putOptimistic(updated)
        }
        profileCache.ensureListening(targetUid)
        viewModelScope.launch {
            repository.updateStoryContactUids(mergedList).onFailure { err ->
                _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not sync added friend."))
            }
        }
    }

    fun addStoryFriendByUsername(
        rawUsername: String,
        onResult: (isError: Boolean, message: String) -> Unit,
    ) {
        val clean = rawUsername.trim().removePrefix("@").replace(Regex("\\s+"), "").lowercase()
        if (clean.isEmpty()) {
            onResult(true, "Enter a @username first.")
            return
        }
        val myProfile = (myProfileState.value as? UiState.Success)?.data
        val selfUsername = myProfile?.usernameLower?.ifBlank {
            myProfile.username.trim().removePrefix("@").lowercase()
        }.orEmpty()
        if (selfUsername.isNotBlank() && clean == selfUsername) {
            onResult(true, "Cannot add your own @username")
            return
        }
        viewModelScope.launch {
            try {
                repository.findUserByUsername(
                    rawUsername = clean,
                    cachedProfiles = profileCache.profiles.value.values,
                )
                    .onSuccess { found ->
                        when {
                            found == null -> onResult(true, "@$clean not found")
                            found.resolvedUid == currentUserId -> onResult(true, "Cannot add your own @username")
                            isBlockedBy(found.resolvedUid) -> onResult(true, "You have been blocked")
                            found.resolvedUid in iBlockedUids.value -> onResult(true, "Unblock @$clean first")
                            else -> {
                                val partnerUid = found.resolvedUid
                                profileCache.put(found)
                                profileCache.ensureListening(partnerUid)
                                recordStoryContactUid(partnerUid)
                                val theyAddedMe = currentUserId in found.storyContactUids
                                val msg = if (theyAddedMe) {
                                    "Added @${found.username} — mutual stories unlocked!"
                                } else {
                                    "Added @${found.username} — waiting for them to add you back."
                                }
                                onResult(false, msg)
                            }
                        }
                    }
                    .onFailure { err ->
                        onResult(true, extractFirestoreMessage(err, "Could not look up @$clean right now."))
                    }
            } catch (e: CancellationException) {
                throw e
            }
        }
    }

    fun removeStoryFriend(targetUid: String) {
        if (targetUid.isBlank()) return
        val curProfile = _localSavedProfile.value ?: (myProfileState.value as? UiState.Success)?.data
        val nextList = (chatPrefsState.value.storyContactUids + curProfile?.storyContactUids.orEmpty())
            .filter { it.isNotBlank() && it != targetUid && it != currentUserId }
            .distinct()
        chatPrefs.removeStoryContactUid(targetUid)
        if (curProfile != null) {
            val updated = curProfile.copy(storyContactUids = nextList)
            _localSavedProfile.value = updated
            chatPrefs.saveCachedProfile(updated)
            profileCache.putOptimistic(updated)
        }
        viewModelScope.launch {
            repository.updateStoryContactUids(nextList).onFailure { err ->
                _toastEvents.tryEmit(extractFirestoreMessage(err, "Could not update story friends list."))
            }
        }
    }

    private fun unwrapOrRethrow(error: Throwable): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        return firestoreError ?: error
    }

    override fun onCleared() {
        super.onCleared()
        repository.setPresenceFireAndForget(false)
        networkMonitor.stop()
        profileCache.clear()
    }
}
