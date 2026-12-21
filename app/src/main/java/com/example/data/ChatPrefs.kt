package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ChatPrefsSnapshot(
    val pinnedChatIds: Set<String> = emptySet(),
    val mutedChatIds: Set<String> = emptySet(),
    val lockedChatIds: Set<String> = emptySet(),
    val favouriteChatIds: Set<String> = emptySet(),
    val inListChatIds: Set<String> = emptySet(),
    val blockedUserIds: Set<String> = emptySet(),
    val hiddenStoryAuthorIds: Set<String> = emptySet(),
    val hiddenMessageIds: Set<String> = emptySet(),
    val drafts: Map<String, String> = emptyMap(),
    val hasCompletedProfile: Boolean = false,
)

/**
 * Device-local preferences for chat list and story actions (pin, mute, lock, favourites, block,
 * hidden updates, drafts) so every menu action persists reliably across app restarts.
 */
class ChatPrefs(context: Context, userId: String) {
    private val prefs = context.getSharedPreferences("neon_chat_prefs_$userId", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<ChatPrefsSnapshot> = _state.asStateFlow()

    private fun load(): ChatPrefsSnapshot {
        val draftMap = mutableMapOf<String, String>()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("draft_") && v is String && v.isNotBlank()) {
                draftMap[k.removePrefix("draft_")] = v
            }
        }
        return ChatPrefsSnapshot(
            pinnedChatIds = prefs.getStringSet("pinned", emptySet())?.toSet().orEmpty(),
            mutedChatIds = prefs.getStringSet("muted", emptySet())?.toSet().orEmpty(),
            lockedChatIds = prefs.getStringSet("locked", emptySet())?.toSet().orEmpty(),
            favouriteChatIds = prefs.getStringSet("favs", emptySet())?.toSet().orEmpty(),
            inListChatIds = prefs.getStringSet("in_list", emptySet())?.toSet().orEmpty(),
            blockedUserIds = prefs.getStringSet("blocked", emptySet())?.toSet().orEmpty(),
            hiddenStoryAuthorIds = prefs.getStringSet("hidden_story_authors", emptySet())?.toSet().orEmpty(),
            hiddenMessageIds = prefs.getStringSet("hidden_msgs", emptySet())?.toSet().orEmpty(),
            drafts = draftMap,
            hasCompletedProfile = prefs.getBoolean("profile_completed", false),
        )
    }

    fun markProfileCompleted(completed: Boolean = true) {
        if (_state.value.hasCompletedProfile == completed) return
        prefs.edit().putBoolean("profile_completed", completed).apply()
        _state.value = load()
    }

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
}
