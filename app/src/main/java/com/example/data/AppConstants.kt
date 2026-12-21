package com.example.data

import com.google.firebase.Timestamp

const val ADMIN_EMAIL = "ayazbugti100@gmail.com"
const val MAX_MEDIA_RAW_BYTES = 220 * 1024 // 220 KB raw (<= ~294 KB Base64, safely under 1 MiB)
const val MAX_MEDIA_BASE64_LEN = 350_000
const val STORY_DURATION_MS = 24L * 60L * 60L * 1000L

const val MAX_DIM_BANNER = 1280
const val MAX_DIM_STORY = 1280
const val MAX_DIM_CHAT_IMAGE = 1080
const val MAX_DIM_AVATAR = 512

private val USERNAME_REGEX = Regex("^[a-z0-9_][a-z0-9_.]{1,18}[a-z0-9_]$")

fun isSoleAdmin(email: String?, emailVerified: Boolean): Boolean {
    return emailVerified && email.equals(ADMIN_EMAIL, ignoreCase = true)
}

fun normalizeUsername(raw: String): String {
    return raw.trim()
        .removePrefix("@")
        .lowercase()
        .replace(Regex("[^a-z0-9_.]"), "")
        .take(20)
}

fun validateUsername(raw: String): String? {
    val cleaned = raw.trim().removePrefix("@").lowercase()
    return when {
        cleaned.length < 3 -> "Username must be at least 3 characters."
        cleaned.length > 20 -> "Username must be 20 characters or fewer."
        cleaned.startsWith(".") || cleaned.endsWith(".") -> "Username cannot start or end with a dot."
        cleaned.contains("..") -> "Username cannot contain consecutive dots."
        !USERNAME_REGEX.matches(cleaned) -> "Use lowercase letters, numbers, underscores, or dots."
        else -> null
    }
}

fun buildChatId(uidA: String, uidB: String): String {
    return if (uidA < uidB) "${uidA}__${uidB}" else "${uidB}__${uidA}"
}

fun buildVersionedUrl(rawUrl: String, mediaVersion: Long, updatedAtMillis: Long): String {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ""
    val sep = if (trimmed.contains("?")) "&" else "?"
    return "${trimmed}${sep}v=${mediaVersion}&t=${updatedAtMillis}"
}

fun buildMediaCacheKey(source: String, mediaVersion: Long, updatedAtMillis: Long): String {
    return "${source.trim()}_v${mediaVersion}_${updatedAtMillis}"
}

/**
 * Pure JVM helper for deduplicating optimistic/pending local messages against synced server docs
 * by `clientTempId` and sorting chronologically.
 */
fun mergeMessagesWithDedup(
    serverMessages: List<ChatMessage>,
    pendingMessages: List<ChatMessage>,
): List<ChatMessage> {
    val byClientTemp = linkedMapOf<String, ChatMessage>()
    serverMessages.forEach { msg ->
        val key = msg.clientTempId.ifBlank { msg.id }
        byClientTemp[key] = msg
    }
    pendingMessages.forEach { pending ->
        val key = pending.clientTempId.ifBlank { pending.id }
        if (!byClientTemp.containsKey(key)) {
            byClientTemp[key] = pending
        }
    }
    return byClientTemp.values.sortedWith(
        compareBy<ChatMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
            .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
            .thenBy { it.localOrderMs }
    )
}

fun computeNextRetryState(currentStatus: String, succeeded: Boolean): String {
    return when {
        succeeded -> "sent"
        currentStatus == "sending" -> "failed"
        currentStatus == "failed" -> "sending"
        else -> currentStatus
    }
}

fun isStorySeenByUser(storyId: String, seenStoryIds: Set<String>, localPendingSeen: Set<String>): Boolean {
    return storyId in seenStoryIds || storyId in localPendingSeen
}

fun isStoryActive(expiresAt: Timestamp?, nowMillis: Long): Boolean {
    if (expiresAt == null) return true
    return expiresAt.toDate().time > nowMillis
}

fun readOptionalBuildConfig(fieldName: String): String {
    return try {
        val field = com.example.BuildConfig::class.java.getField(fieldName)
        (field.get(null) as? String)?.trim().orEmpty()
    } catch (_: Exception) {
        ""
    }
}

fun computeScaledDimensions(width: Int, height: Int, maxDim: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0 || maxDim <= 0) return width.coerceAtLeast(1) to height.coerceAtLeast(1)
    val largest = maxOf(width, height)
    if (largest <= maxDim) return width to height
    val ratio = maxDim.toFloat() / largest.toFloat()
    return (width * ratio).toInt().coerceAtLeast(1) to (height * ratio).toInt().coerceAtLeast(1)
}

fun getDirectApkDownloadUrl(owner: String, repo: String): String {
    val cleanOwner = owner.trim().trim('/')
    val cleanRepo = repo.trim().trim('/')
    require(cleanOwner.isNotEmpty() && cleanRepo.isNotEmpty()) {
        "GitHub owner and repository name are required."
    }
    return "https://github.com/$cleanOwner/$cleanRepo/releases/latest/download/neon-chat-latest.apk"
}

