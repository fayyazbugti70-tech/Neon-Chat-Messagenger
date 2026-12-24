package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class ChatPrefsSnapshot(
    val pinnedChatIds: Set<String> = emptySet(),
    val mutedChatIds: Set<String> = emptySet(),
    val lockedChatIds: Set<String> = emptySet(),
    val favouriteChatIds: Set<String> = emptySet(),
    val inListChatIds: Set<String> = emptySet(),
    val blockedUserIds: Set<String> = emptySet(),
    val hiddenStoryAuthorIds: Set<String> = emptySet(),
    val hiddenMessageIds: Set<String> = emptySet(),
    val deletedChatIds: Set<String> = emptySet(),
    val deletedChatCutoffsMs: Map<String, Long> = emptyMap(),
    val storyContactUids: Set<String> = emptySet(),
    val drafts: Map<String, String> = emptyMap(),
    val hasCompletedProfile: Boolean = false,
    val cachedProfile: UserProfile? = null,
)

/**
 * Device-local preferences for chat list and story actions (pin, mute, lock, favourites, block,
 * hidden updates, drafts) plus authoritative local profile snapshot so updates persist reliably
 * across app restarts without reverting or re-prompting setup.
 */
class ChatPrefs(context: Context, userId: String) {
    private val prefs = context.getSharedPreferences("neon_chat_prefs_$userId", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<ChatPrefsSnapshot> = _state.asStateFlow()

    private fun load(): ChatPrefsSnapshot {
        val draftMap = mutableMapOf<String, String>()
        val deletedCutoffs = mutableMapOf<String, Long>()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("draft_") && v is String && v.isNotBlank()) {
                draftMap[k.removePrefix("draft_")] = v
            } else if (k.startsWith("deleted_cutoff_") && v is Long && v > 0L) {
                deletedCutoffs[k.removePrefix("deleted_cutoff_")] = v
            }
        }
        val cachedProf = prefs.getString("cached_profile_json", null)?.let(::decodeProfileJson)
        val completed = prefs.getBoolean("profile_completed", false) || (
            cachedProf != null && (
                cachedProf.profileCompleted ||
                    cachedProf.displayName.trim().length >= 2 ||
                    cachedProf.username.isNotBlank()
                )
            )
        return ChatPrefsSnapshot(
            pinnedChatIds = prefs.getStringSet("pinned", emptySet())?.toSet().orEmpty(),
            mutedChatIds = prefs.getStringSet("muted", emptySet())?.toSet().orEmpty(),
            lockedChatIds = prefs.getStringSet("locked", emptySet())?.toSet().orEmpty(),
            favouriteChatIds = prefs.getStringSet("favs", emptySet())?.toSet().orEmpty(),
            inListChatIds = prefs.getStringSet("in_list", emptySet())?.toSet().orEmpty(),
            blockedUserIds = prefs.getStringSet("blocked", emptySet())?.toSet().orEmpty(),
            hiddenStoryAuthorIds = prefs.getStringSet("hidden_story_authors", emptySet())?.toSet().orEmpty(),
            hiddenMessageIds = prefs.getStringSet("hidden_msgs", emptySet())?.toSet().orEmpty(),
            deletedChatIds = prefs.getStringSet("deleted_chats", emptySet())?.toSet().orEmpty(),
            deletedChatCutoffsMs = deletedCutoffs,
            storyContactUids = prefs.getStringSet("story_contact_uids", emptySet())?.toSet().orEmpty(),
            drafts = draftMap,
            hasCompletedProfile = completed,
            cachedProfile = cachedProf,
        )
    }

    fun getCachedProfile(): UserProfile? = _state.value.cachedProfile

    fun saveCachedProfile(profile: UserProfile, syncCommit: Boolean = false) {
        val json = encodeProfileJson(profile)
        val markCompleted = profile.profileCompleted ||
            profile.displayName.trim().length >= 2 ||
            profile.username.isNotBlank()
        val editor = prefs.edit().putString("cached_profile_json", json)
        if (markCompleted) editor.putBoolean("profile_completed", true)
        if (syncCommit) editor.commit() else editor.apply()
        _state.value = _state.value.copy(
            cachedProfile = profile,
            hasCompletedProfile = _state.value.hasCompletedProfile || markCompleted,
        )
    }

    fun markProfileCompleted(completed: Boolean = true) {
        if (_state.value.hasCompletedProfile == completed) return
        prefs.edit().putBoolean("profile_completed", completed).apply()
        _state.value = load()
    }

    private fun encodeProfileJson(p: UserProfile): String {
        val allowedArr = JSONArray()
        p.profileAllowedUids.forEach { allowedArr.put(it) }
        val storyContactsArr = JSONArray()
        p.storyContactUids.forEach { storyContactsArr.put(it) }
        return JSONObject().apply {
            put("id", p.id)
            put("uid", p.resolvedUid)
            put("displayName", p.displayName)
            put("username", p.username)
            put("usernameLower", p.usernameLower.ifBlank { p.username.lowercase() })
            put("email", p.email)
            put("bio", p.bio)
            put("avatarUrl", p.avatarUrl)
            put("avatarMediaPath", p.avatarMediaPath)
            put("avatarMediaVersion", p.avatarMediaVersion)
            put("profileVersion", p.profileVersion)
            put("role", p.role)
            put("isBanned", p.isBanned)
            put("banReason", p.banReason)
            put("profileCompleted", p.profileCompleted)
            put("verified", p.verified)
            put("showOnlineStatus", p.showOnlineStatus)
            put("profileVisibility", p.profileVisibility)
            put("profileMaxAllowed", p.profileMaxAllowed)
            put("profileAllowedUids", allowedArr)
            put("storyContactUids", storyContactsArr)
            put("darkModeEnabled", p.darkModeEnabled)
            put("notificationsEnabled", p.notificationsEnabled)
            put("readReceiptsEnabled", p.readReceiptsEnabled)
        }.toString()
    }

    private fun decodeProfileJson(raw: String): UserProfile? = runCatching {
        val o = JSONObject(raw)
        val uid = o.optString("uid").ifBlank { o.optString("id") }
        if (uid.isBlank()) return@runCatching null
        val allowedArr = o.optJSONArray("profileAllowedUids")
        val allowed = buildList {
            if (allowedArr != null) {
                for (i in 0 until allowedArr.length()) {
                    val v = allowedArr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }
        val storyContactsArr = o.optJSONArray("storyContactUids")
        val storyContacts = buildList {
            if (storyContactsArr != null) {
                for (i in 0 until storyContactsArr.length()) {
                    val v = storyContactsArr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }
        val username = o.optString("username")
        UserProfile(
            id = o.optString("id").ifBlank { uid },
            uid = uid,
            displayName = o.optString("displayName"),
            username = username,
            usernameLower = o.optString("usernameLower").ifBlank { username.lowercase() },
            email = o.optString("email"),
            bio = o.optString("bio"),
            avatarUrl = o.optString("avatarUrl"),
            avatarMediaPath = o.optString("avatarMediaPath"),
            avatarMediaVersion = o.optLong("avatarMediaVersion", 0L),
            profileVersion = o.optLong("profileVersion", 1L).coerceAtLeast(1L),
            role = o.optString("role", "USER").ifBlank { "USER" },
            isBanned = o.optBoolean("isBanned", false),
            banReason = o.optString("banReason"),
            profileCompleted = o.optBoolean("profileCompleted", false),
            verified = o.optBoolean("verified", false),
            online = false,
            showOnlineStatus = o.optBoolean("showOnlineStatus", true),
            profileVisibility = o.optString("profileVisibility", "everyone").ifBlank { "everyone" },
            profileMaxAllowed = o.optLong("profileMaxAllowed", 0L),
            profileAllowedUids = allowed,
            storyContactUids = storyContacts,
            darkModeEnabled = o.optBoolean("darkModeEnabled", false),
            notificationsEnabled = o.optBoolean("notificationsEnabled", true),
            readReceiptsEnabled = o.optBoolean("readReceiptsEnabled", true),
        )
    }.getOrNull()

    fun toggleSet(key: String, ids: Collection<String>) {
        val current = prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf()
        val allPresent = ids.isNotEmpty() && ids.all { it in current }
        if (allPresent) current.removeAll(ids.toSet()) else current.addAll(ids)
        prefs.edit().putStringSet(key, current).apply()
        _state.value = load()
    }

    fun togglePinned(chatIds: Collection<String>) = toggleSet("pinned", chatIds)
    fun toggleMuted(chatIds: Collection<String>) = toggleSet("muted", chatIds)
    fun toggleLocked(chatIds: Collection<String>) = toggleSet("locked", chatIds)
    fun toggleFavourite(chatIds: Collection<String>) = toggleSet("favs", chatIds)
    fun toggleInList(chatIds: Collection<String>) = toggleSet("in_list", chatIds)
    fun toggleBlocked(userIds: Collection<String>) = toggleSet("blocked", userIds)
    fun setBlocked(userId: String, blocked: Boolean) {
        val current = prefs.getStringSet("blocked", emptySet())?.toMutableSet() ?: mutableSetOf()
        val changed = if (blocked) current.add(userId) else current.remove(userId)
        if (changed) {
            prefs.edit().putStringSet("blocked", current).apply()
            _state.value = load()
        }
    }
    fun toggleHiddenStoryAuthor(authorUid: String) = toggleSet("hidden_story_authors", listOf(authorUid))

    fun hideMessages(messageIds: Collection<String>) {
        if (messageIds.isEmpty()) return
        val current = prefs.getStringSet("hidden_msgs", emptySet())?.toMutableSet() ?: mutableSetOf()
        current.addAll(messageIds)
        prefs.edit().putStringSet("hidden_msgs", current).apply()
        _state.value = load()
    }

    fun saveDraft(chatId: String, text: String) {
        val clean = text.trim()
        val editor = prefs.edit()
        if (clean.isEmpty()) editor.remove("draft_$chatId") else editor.putString("draft_$chatId", clean.take(200))
        editor.apply()
        _state.value = load()
    }

    fun markChatsDeleted(chatIds: Collection<String>, cutoffMs: Long = System.currentTimeMillis()) {
        if (chatIds.isEmpty()) return
        val targetSet = chatIds.toSet()
        val editor = prefs.edit()
        val nextDeleted = (prefs.getStringSet("deleted_chats", emptySet())?.toMutableSet() ?: mutableSetOf())
        nextDeleted.addAll(targetSet)
        editor.putStringSet("deleted_chats", nextDeleted)
        listOf("pinned", "muted", "locked", "favs", "in_list").forEach { key ->
            val updated = (prefs.getStringSet(key, emptySet())?.toMutableSet() ?: mutableSetOf())
            if (updated.removeAll(targetSet)) {
                editor.putStringSet(key, updated)
            }
        }
        targetSet.forEach { chatId ->
            editor.remove("draft_$chatId")
            editor.putLong("deleted_cutoff_$chatId", cutoffMs)
        }
        editor.commit()
        _state.value = load()
    }

    fun markChatsCleared(chatIds: Collection<String>, cutoffMs: Long = System.currentTimeMillis()) {
        if (chatIds.isEmpty()) return
        val editor = prefs.edit()
        chatIds.forEach { chatId ->
            if (chatId.isNotBlank()) {
                editor.remove("draft_$chatId")
                editor.putLong("deleted_cutoff_$chatId", cutoffMs)
            }
        }
        editor.commit()
        _state.value = load()
    }

    fun restoreDeletedChat(chatId: String) {
        if (chatId.isBlank()) return
        val current = prefs.getStringSet("deleted_chats", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (current.remove(chatId)) {
            prefs.edit().putStringSet("deleted_chats", current).commit()
            _state.value = load()
        }
    }

    fun addStoryContactUid(uid: String) {
        if (uid.isBlank()) return
        val current = prefs.getStringSet("story_contact_uids", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (current.add(uid)) {
            prefs.edit().putStringSet("story_contact_uids", current).apply()
            _state.value = load()
        }
    }

    fun removeStoryContactUid(uid: String) {
        if (uid.isBlank()) return
        val current = prefs.getStringSet("story_contact_uids", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (current.remove(uid)) {
            prefs.edit().putStringSet("story_contact_uids", current).apply()
            _state.value = load()
        }
    }

    fun syncStoryContactUids(uids: Collection<String>) {
        val clean = uids.filter { it.isNotBlank() }.toSet()
        val current = prefs.getStringSet("story_contact_uids", emptySet())?.toSet().orEmpty()
        if (clean != current) {
            prefs.edit().putStringSet("story_contact_uids", clean).apply()
            _state.value = load()
        }
    }
}
