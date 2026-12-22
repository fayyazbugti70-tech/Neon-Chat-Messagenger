package com.example.data

import android.content.Context
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

/**
 * Device-persistent local cache for active 24-hour stories and seen receipts.
 * Ensures active stories remain available across logouts, app kills, restarts,
 * and tab switches, disappearing strictly after their 24-hour expiration time.
 */
object StoryLocalCache {
    private const val PREFS_NAME = "neon_stories_cache"
    private const val KEY_STORIES = "active_stories_json"
    private const val KEY_SEEN_PREFIX = "seen_story_ids_"

    @Synchronized
    fun loadActiveStories(context: Context, nowMillis: Long = System.currentTimeMillis()): List<StoryItem> {
        return try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_STORIES, null) ?: return emptyList()
            val arr = JSONArray(raw)
            val active = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val item = decodeStory(obj) ?: continue
                    if (isStoryActive(item.expiresAt, item.createdAt, nowMillis)) {
                        add(item)
                    }
                }
            }.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            if (active.size != arr.length()) {
                saveStories(context, active, nowMillis)
            }
            active
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun saveStories(
        context: Context,
        stories: List<StoryItem>,
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        try {
            val active = stories
                .filter { it.id.isNotBlank() && isStoryActive(it.expiresAt, it.createdAt, nowMillis) }
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            val arr = JSONArray()
            active.forEach { arr.put(encodeStory(it)) }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_STORIES, arr.toString())
                .apply()
        } catch (_: Exception) {
        }
    }

    @Synchronized
    fun upsertStory(
        context: Context,
        story: StoryItem,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<StoryItem> {
        val current = loadActiveStories(context, nowMillis)
        val merged = (listOf(story) + current.filterNot { it.id == story.id })
            .filter { isStoryActive(it.expiresAt, it.createdAt, nowMillis) }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        saveStories(context, merged, nowMillis)
        return merged
    }

    @Synchronized
    fun removeStory(
        context: Context,
        storyId: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<StoryItem> {
        val current = loadActiveStories(context, nowMillis)
        val next = current.filterNot { it.id == storyId }
        saveStories(context, next, nowMillis)
        return next
    }

    @Synchronized
    fun loadSeenIds(context: Context, userId: String): Set<String> {
        if (userId.isBlank()) return emptySet()
        return try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getStringSet("$KEY_SEEN_PREFIX$userId", emptySet())
                ?.toSet()
                .orEmpty()
        } catch (_: Exception) {
            emptySet()
        }
    }

    @Synchronized
    fun saveSeenIds(context: Context, userId: String, ids: Set<String>) {
        if (userId.isBlank()) return
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putStringSet("$KEY_SEEN_PREFIX$userId", ids.toSet())
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun encodeStory(s: StoryItem): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("authorId", s.authorId)
        put("storyType", s.storyType)
        put("text", s.text)
        put("gradientIndex", s.gradientIndex)
        put("imageUrl", s.imageUrl)
        put("mediaDocPath", s.mediaDocPath)
        put("mediaVersion", s.mediaVersion)
        put("rotationDeg", s.rotationDeg)
        put("cropContain", s.cropContain)
        put("audience", s.audience)
        put("createdAtMs", s.createdAt?.toDate()?.time ?: 0L)
        put("expiresAtMs", s.expiresAt?.toDate()?.time ?: 0L)
    }

    private fun decodeStory(o: JSONObject): StoryItem? {
        val id = o.optString("id")
        val authorId = o.optString("authorId")
        if (id.isBlank() || authorId.isBlank()) return null
        val createdMs = o.optLong("createdAtMs", 0L)
        val expiresMs = o.optLong("expiresAtMs", 0L)
        val createdAt = if (createdMs > 0L) Timestamp(Date(createdMs)) else null
        val expiresAt = if (expiresMs > 0L) {
            Timestamp(Date(expiresMs))
        } else if (createdMs > 0L) {
            Timestamp(Date(createdMs + STORY_DURATION_MS))
        } else {
            null
        }
        return StoryItem(
            id = id,
            authorId = authorId,
            storyType = o.optString("storyType", "TEXT").ifBlank { "TEXT" },
            text = o.optString("text"),
            gradientIndex = o.optLong("gradientIndex", 0L),
            imageUrl = o.optString("imageUrl"),
            mediaDocPath = o.optString("mediaDocPath"),
            mediaVersion = o.optLong("mediaVersion", 0L),
            rotationDeg = o.optLong("rotationDeg", 0L),
            cropContain = o.optBoolean("cropContain", true),
            audience = o.optString("audience", "CONTACTS").ifBlank { "CONTACTS" },
            createdAt = createdAt,
            expiresAt = expiresAt,
        )
    }
}
