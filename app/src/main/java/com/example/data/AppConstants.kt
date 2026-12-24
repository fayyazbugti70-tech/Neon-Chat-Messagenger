package com.example.data

import com.google.firebase.Timestamp

const val ADMIN_EMAIL = "ayazbugti100@gmail.com"

val MODERATOR_EMAILS: Set<String> = setOf(
    "ayazbugti100@gmail.com",
    "ayazbugti30@gmail.com",
    "ayazbugti397@gmail.com",
    "ayazbugti27@gmail.com",
    "fayyazbugti70@gmail.com",
)

fun isModeratorEmail(email: String?): Boolean {
    val clean = email?.trim()?.lowercase().orEmpty()
    return clean.isNotEmpty() && clean in MODERATOR_EMAILS
}

fun canAccessModeration(email: String?): Boolean = isModeratorEmail(email)

fun isProtectedReportTarget(email: String?, role: String? = null): Boolean {
    return isModeratorEmail(email) || role?.trim()?.uppercase() == "ADMIN"
}

private val EMAIL_IN_PARENS_REGEX = Regex("\\s*\\([^)]*@[^)]*\\)")
private val BARE_EMAIL_REGEX = Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b")

fun formatModeratorBanReason(moderatorEmail: String = ""): String {
    return "Banned by Moderator"
}

fun stripModeratorEmail(reason: String): String {
    val cleaned = reason
        .replace(EMAIL_IN_PARENS_REGEX, "")
        .replace(BARE_EMAIL_REGEX, "")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
        .trimEnd('-', ':', '(', ')', ' ')
    return cleaned.ifBlank { "Banned by Moderator" }
}

const val MAX_MEDIA_RAW_BYTES = 220 * 1024 // Per-doc chunk size (<= ~294 KB Base64, safely under 1 MiB)
const val MAX_MEDIA_BASE64_LEN = 350_000
const val MAX_STORY_VIDEO_BYTES = 20 * 1024 * 1024 // 20 MB max video size via chunked upload
const val MAX_CHAT_AUDIO_BYTES = 10 * 1024 * 1024 // 10 MB max audio file size via chunked upload
const val CHUNKED_MEDIA_MARKER = "_chunked_"
const val STORY_DURATION_MS = 24L * 60L * 60L * 1000L

const val MAX_DIM_BANNER = 1280
const val MAX_DIM_STORY = 1280
const val MAX_DIM_CHAT_IMAGE = 1080
const val MAX_DIM_AVATAR = 512

private val USERNAME_REGEX = Regex("^[a-z0-9_][a-z0-9_.]{1,18}[a-z0-9_]$")

fun isSoleAdmin(email: String?, emailVerified: Boolean): Boolean {
    return emailVerified && isModeratorEmail(email)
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

fun isStoryActive(expiresAt: Timestamp?, createdAt: Timestamp?, nowMillis: Long): Boolean {
    if (expiresAt != null) return expiresAt.toDate().time > nowMillis
    if (createdAt != null) return (createdAt.toDate().time + STORY_DURATION_MS) > nowMillis
    return true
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

const val MIN_AUTO_BAN_REPORTS = 10
const val MAX_AUTO_BAN_REPORTS = 15
const val AUTO_BAN_REASON = "Auto-Banned by Robot (Algorithm)"

/**
 * Result returned by [canOpenChat] describing whether a one-way block prevents opening the chat
 * or using messaging, voice notes, media, or calls.
 */
data class ChatAccessStatus(
    val allowed: Boolean,
    val message: String,
    val disableCalls: Boolean,
    val disableVoice: Boolean,
    val disableMedia: Boolean,
    val disableMessages: Boolean,
)

sealed class OutgoingActionResult<out T> {
    data class Allowed<T>(val value: T) : OutgoingActionResult<T>()
    data class Blocked(val reason: String, val actionType: String) : OutgoingActionResult<Nothing>()
}

/**
 * Pure helper checking one-way block state: returns true if [targetUserId] has blocked
 * [currentUserId] according to [blockedByMap] (`blockerId -> Set<blockedUserId>`).
 */
fun isUserBlockedBy(
    currentUserId: String,
    targetUserId: String,
    blockedByMap: Map<String, Set<String>>,
): Boolean {
    if (currentUserId.isBlank() || targetUserId.isBlank() || currentUserId == targetUserId) return false
    return blockedByMap[targetUserId]?.contains(currentUserId) == true
}

/**
 * Evaluates chat access for [currentUserId] attempting to open or interact with [targetUserId].
 */
fun canOpenChat(
    currentUserId: String,
    targetUserId: String,
    blockedByMap: Map<String, Set<String>>,
): ChatAccessStatus {
    if (isUserBlockedBy(currentUserId, targetUserId, blockedByMap)) {
        return ChatAccessStatus(
            allowed = false,
            message = "You have been blocked",
            disableCalls = true,
            disableVoice = true,
            disableMedia = true,
            disableMessages = true,
        )
    }
    return ChatAccessStatus(
        allowed = true,
        message = "",
        disableCalls = false,
        disableVoice = false,
        disableMedia = false,
        disableMessages = false,
    )
}

/**
 * Guards outgoing actions (`"message"`, `"voice"`, `"media"`, `"call"`) against one-way blocks.
 */
inline fun <T> guardOutgoingAction(
    actionType: String,
    currentUserId: String,
    targetUserId: String,
    blockedByMap: Map<String, Set<String>>,
    onAllowed: () -> T,
): OutgoingActionResult<T> {
    val status = canOpenChat(currentUserId, targetUserId, blockedByMap)
    if (!status.allowed) {
        return OutgoingActionResult.Blocked(reason = status.message, actionType = actionType)
    }
    return OutgoingActionResult.Allowed(onAllowed())
}

/**
 * Computes a stable per-account auto-ban threshold strictly within [10, 15] (never > 15).
 */
fun computeAutoBanThreshold(targetUid: String): Int {
    val safeHash = targetUid.trim().hashCode().and(0x7fffffff)
    return MIN_AUTO_BAN_REPORTS + (safeHash % (MAX_AUTO_BAN_REPORTS - MIN_AUTO_BAN_REPORTS + 1))
}

/**
 * Returns true once [uniqueReporterCount] reaches [threshold] (clamped strictly to 10..15).
 */
fun shouldAutoBanAccount(uniqueReporterCount: Int, threshold: Int): Boolean {
    val clamped = threshold.coerceIn(MIN_AUTO_BAN_REPORTS, MAX_AUTO_BAN_REPORTS)
    return uniqueReporterCount >= clamped
}
