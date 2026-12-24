package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.Exclude
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val email: String = "",
    val bio: String = "",
    val avatarUrl: String = "",
    val avatarMediaPath: String = "",
    val avatarMediaVersion: Long = 0L,
    val profileVersion: Long = 1L,
    val role: String = "USER",
    @get:PropertyName("isBanned") @PropertyName("isBanned")
    val isBanned: Boolean = false,
    val banReason: String = "",
    val profileCompleted: Boolean = false,
    val verified: Boolean = false,
    val online: Boolean = false,
    val showOnlineStatus: Boolean = true,
    val profileVisibility: String = "everyone",
    val profileMaxAllowed: Long = 0L,
    val profileAllowedUids: List<String> = emptyList(),
    val storyContactUids: List<String> = emptyList(),
    val darkModeEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    @ServerTimestamp val lastSeen: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val resolvedUid: String get() = uid.ifBlank { id }
    val isProtectedAccount: Boolean get() = isProtectedReportTarget(email, role)
    val avatarUpdatedMillis: Long get() = updatedAt?.toDate()?.time ?: 0L
    val avatarCacheKey: String
        get() = buildMediaCacheKey(
            avatarMediaPath.ifBlank { avatarUrl },
            avatarMediaVersion,
            avatarUpdatedMillis,
        )

    fun isProfileVisibleTo(viewerUid: String?, isAdminViewer: Boolean = false): Boolean {
        if (!viewerUid.isNullOrBlank() && viewerUid == resolvedUid) return true
        if (isAdminViewer) return true
        return when (profileVisibility.trim().lowercase()) {
            "everyone", "" -> true
            "nobody" -> false
            "selected" -> {
                if (viewerUid.isNullOrBlank()) return false
                val allowed = if (profileMaxAllowed > 0L) {
                    profileAllowedUids.take(profileMaxAllowed.toInt())
                } else {
                    profileAllowedUids
                }
                viewerUid in allowed
            }
            else -> false
        }
    }

    fun isOnlineVisibleTo(
        viewerUid: String?,
        isAdminViewer: Boolean = false,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!online) return false
        val lastSeenMs = lastSeen?.toDate()?.time
        if (lastSeenMs != null && (nowMs - lastSeenMs) > 120_000L) return false
        if (viewerUid.isNullOrBlank() || isAdminViewer || viewerUid == resolvedUid) return true
        return showOnlineStatus
    }
}

@Keep
@IgnoreExtraProperties
data class MediaBlob(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val mimeType: String = "image/webp",
    val base64Data: String = "",
    val byteSize: Long = 0L,
    val mediaVersion: Long = 1L,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val threadType: String = "DIRECT",
    val groupName: String = "",
    val groupAvatarUrl: String = "",
    val groupAvatarMediaPath: String = "",
    val groupAvatarMediaVersion: Long = 0L,
    val adminIds: List<String> = emptyList(),
    val createdBy: String = "",
    val disappearingSeconds: Long = 0L,
    val allowMembersEditInfo: Boolean = true,
    val allowMembersSendMessages: Boolean = true,
    val allowMembersAddMembers: Boolean = true,
    val unreadUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageStatus: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val typingUid: String = "",
    val unreadBy: String = "",
    val unreadCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val isGroup: Boolean
        get() = threadType.equals("GROUP", ignoreCase = true) || participantIds.size > 2

    fun partnerUid(myUid: String): String =
        if (isGroup) "" else participantIds.firstOrNull { it != myUid } ?: myUid

    fun isAdmin(uid: String): Boolean =
        uid.isNotBlank() && (uid in adminIds || (adminIds.isEmpty() && createdBy == uid))

    fun hasUnreadFor(uid: String): Boolean =
        if (isGroup) (uid in unreadUids || (unreadBy == uid && unreadCount > 0L))
        else (unreadBy == uid && unreadCount > 0L)

    fun resolvedTitle(profiles: Map<String, UserProfile>, myUid: String): String {
        if (!isGroup) {
            val partner = profiles[partnerUid(myUid)]
            return partner?.displayName?.ifBlank { "@${partner.username}" } ?: "NeonChat User"
        }
        val explicit = groupName.trim()
        if (explicit.isNotBlank()) return explicit
        val others = participantIds
            .filter { it != myUid }
            .mapNotNull { uid ->
                profiles[uid]?.displayName?.ifBlank {
                    profiles[uid]?.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
                }
            }
        return when {
            others.isEmpty() -> "New group"
            others.size <= 3 -> others.joinToString(", ")
            else -> "${others.take(2).joinToString(", ")} +${others.size - 2}"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantIds: List<String> = emptyList(),
    val text: String = "",
    val imageUrl: String = "",
    val mediaDocPath: String = "",
    val mediaVersion: Long = 0L,
    val messageType: String = "TEXT",
    val audioDurationSec: Long = 0L,
    val viewOnce: Boolean = false,
    val openedByReceiver: Boolean = false,
    val openedAt: Timestamp? = null,
    val deleted: Boolean = false,
    val edited: Boolean = false,
    val editedAt: Timestamp? = null,
    val starred: Boolean = false,
    val pinned: Boolean = false,
    val translation: String = "",
    val replyToId: String = "",
    val replyToText: String = "",
    val replyToSenderName: String = "",
    val clientTempId: String = "",
    val status: String = "sent",
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    val deliveredAt: Timestamp? = null,
    val readAt: Timestamp? = null,
    @get:Exclude val localOrderMs: Long = 0L,
    @get:Exclude val localPreviewPath: String = "",
    @get:Exclude val localPendingMediaBytes: ByteArray? = null,
)

@Keep
@IgnoreExtraProperties
data class StoryItem(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val storyType: String = "TEXT",
    val text: String = "",
    val gradientIndex: Long = 0L,
    val imageUrl: String = "",
    val mediaDocPath: String = "",
    val mediaVersion: Long = 0L,
    val rotationDeg: Long = 0L,
    val cropContain: Boolean = true,
    val audience: String = "CONTACTS",
    @ServerTimestamp val createdAt: Timestamp? = null,
    val expiresAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StoryViewer(
    @DocumentId val id: String = "",
    val viewerUid: String = "",
    @ServerTimestamp val viewedAt: Timestamp? = null,
    val liked: Boolean = false,
    val followed: Boolean = false,
    val sticker: String = "",
    val lastReply: String = "",
    val interactedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppBanner(
    @DocumentId val id: String = "",
    val title: String = "",
    val subtitle: String = "",
    val imageUrl: String = "",
    val mediaDocPath: String = "",
    val mediaVersion: Long = 0L,
    val active: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val updatedMillis: Long get() = updatedAt?.toDate()?.time ?: 0L
}

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val priority: String = "NORMAL",
    val authorUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val reporterEmail: String = "",
    val category: String = "FEEDBACK",
    val subject: String = "",
    val details: String = "",
    val targetUid: String = "",
    val resolved: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class UserReportSummary(
    @DocumentId val id: String = "",
    val targetUid: String = "",
    val uniqueReportCount: Long = 0L,
    val reporterUids: List<String> = emptyList(),
    val autoBanThreshold: Long = 12L,
    val reasons: List<String> = emptyList(),
    val status: String = "active",
    @ServerTimestamp val autoBannedAt: Timestamp? = null,
    @ServerTimestamp val lastReportedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class BlockRecord(
    @DocumentId val id: String = "",
    val blockerUid: String = "",
    val blockedUid: String = "",
    val participantIds: List<String> = emptyList(),
    val blocked: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

enum class ConnectionState { CONNECTED, RECONNECTING, OFFLINE }

data class DiagnosticsSnapshot(
    val googleEmail: String = "",
    val emailVerified: Boolean = false,
    val databaseId: String = "",
    val projectId: String = "",
    val connectionState: ConnectionState = ConnectionState.CONNECTED,
    val fcmStatus: String = "Registering…",
    val fcmTokenPreview: String = "",
    val lastSyncTimeMs: Long = 0L,
    val appVersion: String = "1.0",
    val packageName: String = "",
    val cloudinaryConfigured: Boolean = false,
)
