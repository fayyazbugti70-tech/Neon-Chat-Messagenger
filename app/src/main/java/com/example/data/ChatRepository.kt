package com.example.data

import android.content.Context
import android.net.Uri
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.Date

private const val SERVER_PROBE_TIMEOUT_MS = 3_500L
private const val FIRESTORE_OP_TIMEOUT_MS = 8_000L

data class ClearChatResult(
    val allMessageIds: List<String>,
    val mediaPaths: List<String>,
)

class ChatRepository(
    val db: FirebaseFirestore,
) {
    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Please sign in with Google first.")
        }
        return uid
    }

    suspend fun fetchMyProfileFromServer(uid: String): Result<UserProfile?> {
        return try {
            val activeUid = requireUserId()
            check(activeUid == uid) { "Session changed. Please sign in again." }
            val snap = withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.collection("users").document(uid).get(Source.SERVER).await()
            }
            val profile = if (snap.exists()) {
                snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?.let { if (it.uid.isBlank()) it.copy(uid = snap.id) else it }
            } else {
                null
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Result.failure(IllegalStateException("Network timed out while syncing profile."))
            } else {
                throw e
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$uid")
            Result.failure(e)
        }
    }

    private suspend fun ensureNotBanned(uid: String, isAdminAccount: Boolean = false) {
        if (isAdminAccount) return
        val snap = try {
            withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                db.collection("users").document(uid).get(Source.SERVER).await()
            }
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                runCatching { db.collection("users").document(uid).get(Source.DEFAULT).await() }.getOrNull()
            } else {
                throw e
            }
        } catch (_: Exception) {
            runCatching { db.collection("users").document(uid).get(Source.DEFAULT).await() }.getOrNull()
        }
        if (snap != null && snap.exists() && snap.getBoolean("isBanned") == true) {
            val reason = snap.getString("banReason").orEmpty().trim()
                .ifBlank { "Account is banned until unbanned by admin." }
            throw IllegalStateException("Cannot continue: $reason")
        }
    }

    private fun classifyUploadError(e: Exception, fallback: String): String {
        val code = (e as? FirebaseFirestoreException)?.code?.name.orEmpty().lowercase()
        val raw = "${code} ${e.message.orEmpty()}".lowercase()
        return when {
            raw.contains("banned") -> e.message ?: "Cannot upload: account is banned or signed out."
            raw.contains("billing") || raw.contains("quota") || raw.contains("resource_exhausted") || raw.contains("resource-exhausted") ->
                "Upload storage quota reached. Please try again with a shorter clip."
            raw.contains("project-not-found") || raw.contains("project_not_found") ->
                "Storage project configuration not found. Check your Firebase or Cloudinary setup."
            raw.contains("unauthenticated") ->
                "Session expired. Please sign in with Google again."
            raw.contains("permission_denied") || raw.contains("permission-denied") ->
                "Upload blocked by server permissions. Make sure your account is active."
            else -> e.message?.takeIf { it.isNotBlank() } ?: fallback
        }
    }

    // --- Profile & Atomic Username Reservation ---
    fun observeMyProfile(uid: String): Flow<UserProfile?> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid)
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    val resolvedSnap = if (!snap.exists() && snap.metadata.isFromCache) {
                        runCatching {
                            withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                                db.collection("users").document(uid).get(Source.SERVER).await()
                            }
                        }.getOrNull() ?: snap
                    } else {
                        snap
                    }
                    resolvedSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(uid, error, OperationType.GET, "users/$uid")
                    throw error
                }
        )
    }

    suspend fun checkUsernameAvailable(rawUsername: String, currentUid: String): Result<Boolean> {
        return try {
            val normalized = normalizeUsername(rawUsername)
            if (validateUsername(normalized) != null) return Result.success(false)
            val snap = try {
                withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                    db.collection("usernames").document(normalized).get(Source.SERVER).await()
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) null else throw e
            } catch (_: Exception) {
                runCatching {
                    db.collection("usernames").document(normalized).get(Source.DEFAULT).await()
                }.getOrNull()
            }
            if (snap != null && snap.exists()) {
                return Result.success(snap.getString("uid") == currentUid)
            }
            val usersSnap = try {
                withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                    db.collection("users").whereEqualTo("usernameLower", normalized).limit(1).get(Source.SERVER).await()
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) null else throw e
            } catch (_: Exception) {
                runCatching {
                    db.collection("users").whereEqualTo("usernameLower", normalized).limit(1).get(Source.DEFAULT).await()
                }.getOrNull()
            }
            val takenDoc = usersSnap?.documents?.firstOrNull()
            Result.success(takenDoc == null || takenDoc.id == currentUid || takenDoc.getString("uid") == currentUid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "usernames/$rawUsername")
            // Never block username entry with permission or transient errors
            Result.success(true)
        }
    }

    suspend fun claimProfileAtomic(
        displayName: String,
        rawUsername: String,
        bio: String,
        email: String,
        isAdminAccount: Boolean,
        photoUrl: String? = null,
        compressedAvatar: CompressedImageResult? = null,
        minAvatarMediaVersion: Long = 0L,
        minProfileVersion: Long = 0L,
    ): Result<UserProfile> {
        var path = "users"
        return try {
            val uid = requireUserId()
            ensureNotBanned(uid, isAdminAccount)
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name is required." }
            val usernameErr = validateUsername(rawUsername)
            require(usernameErr == null) { usernameErr ?: "Invalid username." }
            val cleanUsername = rawUsername.trim().removePrefix("@").lowercase()
            val cleanBio = bio.trim().take(200)
            val cleanEmail = email.trim().take(120)

            // Upload avatar via optional Cloudinary OR zero-cost Firestore media doc
            var finalAvatarUrl: String? = photoUrl?.trim()?.take(500)
            var finalMediaPath: String? = null
            var nextAvatarVersion: Long? = null

            if (compressedAvatar != null) {
                val existingSnap = try {
                    withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                        db.collection("users").document(uid).get(Source.SERVER).await()
                    }
                } catch (e: CancellationException) {
                    if (e is TimeoutCancellationException) {
                        runCatching { db.collection("users").document(uid).get(Source.DEFAULT).await() }.getOrNull()
                    } else throw e
                } catch (_: Exception) {
                    runCatching { db.collection("users").document(uid).get(Source.DEFAULT).await() }.getOrNull()
                }
                val serverAvatarVer = existingSnap?.getLong("avatarMediaVersion") ?: 0L
                val newVer = maxOf(serverAvatarVer, minAvatarMediaVersion) + 1L
                val cloudUrl = ImageCompressor.uploadToCloudinaryIfConfigured(compressedAvatar).getOrNull()
                if (!cloudUrl.isNullOrBlank()) {
                    finalAvatarUrl = cloudUrl
                    finalMediaPath = ""
                } else {
                    val mediaPath = "users/$uid/media/avatar"
                    path = mediaPath
                    withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                        db.document(mediaPath).set(
                            mapOf(
                                "ownerId" to uid,
                                "mimeType" to compressedAvatar.mimeType,
                                "base64Data" to compressedAvatar.base64,
                                "byteSize" to compressedAvatar.bytes.size.toLong(),
                                "mediaVersion" to newVer,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                    }
                    finalMediaPath = mediaPath
                    finalAvatarUrl = ""
                }
                nextAvatarVersion = newVer
            }

            path = "users/$uid"
            val nextRole = if (isAdminAccount) "ADMIN" else "USER"
            val savedProfile = try {
                withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                    db.runTransaction { tx ->
                        val userRef = db.collection("users").document(uid)
                        val userSnap = tx.get(userRef)
                        val oldUsernameLower = userSnap.getString("usernameLower").orEmpty()
                            .ifBlank { userSnap.getString("username").orEmpty().trim().removePrefix("@").lowercase() }
                        val newUsernameRef = db.collection("usernames").document(cleanUsername)
                        val newUsernameSnap = tx.get(newUsernameRef)

                        // Read old reservation before any writes so deleting missing/stale docs never fails rules
                        val oldRef = if (oldUsernameLower.isNotBlank() && oldUsernameLower != cleanUsername) {
                            db.collection("usernames").document(oldUsernameLower)
                        } else null
                        val oldSnap = oldRef?.let { tx.get(it) }

                        if (newUsernameSnap.exists() && newUsernameSnap.getString("uid") != uid) {
                            throw IllegalStateException("Username already taken")
                        }

                        // Release old reservation safely if owned by this user
                        if (oldRef != null && oldSnap != null && oldSnap.exists() && oldSnap.getString("uid") == uid) {
                            tx.delete(oldRef)
                        }

                        // Claim new reservation atomically (or repair orphaned doc without owner uid)
                        if (!newUsernameSnap.exists() || newUsernameSnap.getString("uid").isNullOrBlank()) {
                            tx.set(
                                newUsernameRef,
                                mapOf(
                                    "uid" to uid,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                ),
                            )
                        }

                        if (!userSnap.exists()) {
                            val initVer = maxOf(1L, minProfileVersion + 1L)
                            val initAvatarVer = nextAvatarVersion ?: if (!finalAvatarUrl.isNullOrBlank()) 1L else minAvatarMediaVersion
                            val payload = mapOf(
                                "uid" to uid,
                                "displayName" to cleanName,
                                "username" to cleanUsername,
                                "usernameLower" to cleanUsername,
                                "email" to cleanEmail,
                                "bio" to cleanBio,
                                "avatarUrl" to (finalAvatarUrl ?: ""),
                                "avatarMediaPath" to (finalMediaPath ?: ""),
                                "avatarMediaVersion" to initAvatarVer,
                                "profileVersion" to initVer,
                                "role" to nextRole,
                                "isBanned" to false,
                                "profileCompleted" to true,
                                "online" to true,
                                "showOnlineStatus" to true,
                                "profileVisibility" to "everyone",
                                "profileMaxAllowed" to 0L,
                                "profileAllowedUids" to emptyList<String>(),
                                "darkModeEnabled" to false,
                                "notificationsEnabled" to true,
                                "readReceiptsEnabled" to true,
                                "lastSeen" to FieldValue.serverTimestamp(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                            tx.set(userRef, payload)
                            UserProfile(
                                id = uid,
                                uid = uid,
                                displayName = cleanName,
                                username = cleanUsername,
                                usernameLower = cleanUsername,
                                email = cleanEmail,
                                bio = cleanBio,
                                avatarUrl = finalAvatarUrl ?: "",
                                avatarMediaPath = finalMediaPath ?: "",
                                avatarMediaVersion = initAvatarVer,
                                profileVersion = initVer,
                                role = nextRole,
                                isBanned = false,
                                profileCompleted = true,
                                online = true,
                            )
                        } else {
                            val existingProf = runCatching {
                                userSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            }.getOrNull() ?: UserProfile(id = uid, uid = uid)
                            val curProfileVer = userSnap.getLong("profileVersion") ?: 0L
                            val nextProfileVer = (maxOf(curProfileVer, minProfileVersion) + 1L).coerceAtLeast(1L)
                            val updates = buildMap<String, Any> {
                                if (userSnap.getString("uid").isNullOrBlank()) put("uid", uid)
                                if (userSnap.getString("role").isNullOrBlank()) put("role", nextRole)
                                if (userSnap.getBoolean("isBanned") == null) put("isBanned", false)
                                if (userSnap.getTimestamp("createdAt") == null) put("createdAt", FieldValue.serverTimestamp())
                                put("displayName", cleanName)
                                put("username", cleanUsername)
                                put("usernameLower", cleanUsername)
                                put("email", cleanEmail)
                                put("bio", cleanBio)
                                put("profileVersion", nextProfileVer)
                                put("profileCompleted", true)
                                if (finalAvatarUrl != null) put("avatarUrl", finalAvatarUrl)
                                if (finalMediaPath != null) put("avatarMediaPath", finalMediaPath)
                                if (nextAvatarVersion != null) put("avatarMediaVersion", nextAvatarVersion)
                                put("updatedAt", FieldValue.serverTimestamp())
                            }
                            tx.update(userRef, updates)
                            existingProf.copy(
                                id = uid,
                                uid = uid,
                                displayName = cleanName,
                                username = cleanUsername,
                                usernameLower = cleanUsername,
                                email = cleanEmail,
                                bio = cleanBio,
                                avatarUrl = finalAvatarUrl ?: existingProf.avatarUrl,
                                avatarMediaPath = finalMediaPath ?: existingProf.avatarMediaPath,
                                avatarMediaVersion = nextAvatarVersion ?: existingProf.avatarMediaVersion,
                                profileVersion = nextProfileVer,
                                profileCompleted = true,
                                updatedAt = Timestamp.now(),
                            )
                        }
                    }.await()
                }
            } catch (timeout: TimeoutCancellationException) {
                // Offline/slow network fallback: queue direct profile update in Firestore's persistent write cache
                val userRef = db.collection("users").document(uid)
                val cachedSnap = runCatching { userRef.get(Source.CACHE).await() }.getOrNull()
                val nextProfileVer = (maxOf(cachedSnap?.getLong("profileVersion") ?: 0L, minProfileVersion) + 1L).coerceAtLeast(1L)
                val updates = buildMap<String, Any> {
                    put("displayName", cleanName)
                    put("username", cleanUsername)
                    put("usernameLower", cleanUsername)
                    put("email", cleanEmail)
                    put("bio", cleanBio)
                    put("profileVersion", nextProfileVer)
                    put("profileCompleted", true)
                    if (finalAvatarUrl != null) put("avatarUrl", finalAvatarUrl)
                    if (finalMediaPath != null) put("avatarMediaPath", finalMediaPath)
                    if (nextAvatarVersion != null) put("avatarMediaVersion", nextAvatarVersion)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                if (cachedSnap != null && cachedSnap.exists()) {
                    userRef.update(updates)
                } else {
                    val fullPayload = updates + mapOf(
                        "uid" to uid,
                        "role" to nextRole,
                        "isBanned" to false,
                        "online" to true,
                        "showOnlineStatus" to true,
                        "profileVisibility" to "everyone",
                        "profileMaxAllowed" to 0L,
                        "profileAllowedUids" to emptyList<String>(),
                        "darkModeEnabled" to false,
                        "notificationsEnabled" to true,
                        "readReceiptsEnabled" to true,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                    userRef.set(fullPayload)
                }
                val base = cachedSnap?.let {
                    runCatching { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }.getOrNull()
                } ?: UserProfile(id = uid, uid = uid, role = nextRole)
                base.copy(
                    id = uid,
                    uid = uid,
                    displayName = cleanName,
                    username = cleanUsername,
                    usernameLower = cleanUsername,
                    email = cleanEmail,
                    bio = cleanBio,
                    avatarUrl = finalAvatarUrl ?: base.avatarUrl,
                    avatarMediaPath = finalMediaPath ?: base.avatarMediaPath,
                    avatarMediaVersion = nextAvatarVersion ?: base.avatarMediaVersion,
                    profileVersion = nextProfileVer,
                    profileCompleted = true,
                    updatedAt = Timestamp.now(),
                )
            }

            // Keep Firebase Auth profile in sync so reopening/re-authenticating never shows stale Google name/photo
            runCatching {
                val authUser = auth.currentUser
                if (authUser != null && authUser.uid == uid) {
                    val reqBuilder = UserProfileChangeRequest.Builder()
                        .setDisplayName(cleanName)
                    if (!finalAvatarUrl.isNullOrBlank() && finalAvatarUrl.startsWith("https://")) {
                        reqBuilder.setPhotoUri(Uri.parse(finalAvatarUrl))
                    }
                    authUser.updateProfile(reqBuilder.build()).await()
                }
            }

            Result.success(savedProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            val safeError = if (isPermissionDeniedError(e)) {
                IllegalStateException("Could not save @$rawUsername right now. Please try again.")
            } else e
            Result.failure(safeError)
        }
    }

    suspend fun updatePresence(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val userRef = db.collection("users").document(uid)
            withTimeout(3_000L) {
                userRef.update(
                    mapOf(
                        "online" to online,
                        "lastSeen" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
        } catch (_: Exception) {
        }
    }

    fun setPresenceFireAndForget(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            db.collection("users").document(uid).update(
                mapOf(
                    "online" to online,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            )
        }
    }

    suspend fun updatePreference(field: String, enabled: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val allowed = setOf("darkModeEnabled", "notificationsEnabled", "readReceiptsEnabled")
        if (field !in allowed) return Result.failure(IllegalArgumentException("Unsupported setting"))
        return try {
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.collection("users").document(uid).update(
                    mapOf(field to enabled, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.success(Unit) // Persisted in local Firestore cache; will sync automatically
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePrivacySettings(
        showOnlineStatus: Boolean,
        profileVisibility: String,
        profileMaxAllowed: Long,
        profileAllowedUids: List<String>,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val safeVisibility = when (profileVisibility) {
            "everyone", "selected", "nobody" -> profileVisibility
            else -> "everyone"
        }
        val safeMax = profileMaxAllowed.coerceIn(0L, 200L)
        val safeAllowed = profileAllowedUids.distinct().take(200)
        return try {
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "showOnlineStatus" to showOnlineStatus,
                        "profileVisibility" to safeVisibility,
                        "profileMaxAllowed" to safeMax,
                        "profileAllowedUids" to safeAllowed,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.success(Unit) // Applied optimistically via local cache; will sync when online
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateStoryContactUids(storyContactUids: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val safeList = storyContactUids.map { it.trim() }.filter { it.isNotBlank() && it != uid }.distinct().take(200)
        return try {
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.collection("users").document(uid).update(
                    mapOf(
                        "storyContactUids" to safeList,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun saveDeviceToken(deviceId: String, fcmToken: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid/devices/$deviceId"
        return try {
            db.document(path).set(
                mapOf(
                    "uid" to uid,
                    "deviceId" to deviceId,
                    "fcmToken" to fcmToken.take(500),
                    "platform" to "android",
                    "appVersion" to "1.0",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Chats & Messages ---
    private val lastGoodChatsByUid = mutableMapOf<String, List<ChatThread>>()

    fun evictCachedChats(uid: String, chatIds: Collection<String>) {
        if (uid.isBlank() || chatIds.isEmpty()) return
        val removeSet = chatIds.toSet()
        lastGoodChatsByUid[uid] = lastGoodChatsByUid[uid].orEmpty().filterNot { it.id in removeSet }
    }

    private fun parseChatThreadsSafely(snap: com.google.firebase.firestore.QuerySnapshot): List<ChatThread> {
        return snap.documents.mapNotNull { doc ->
            runCatching {
                doc.toObject(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }.getOrNull()
        }.sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
    }

    suspend fun loadChatsWithRetry(
        uid: String,
        retries: Int = 3,
    ): List<ChatThread>? {
        val activeUid = auth.currentUser?.uid
        if (activeUid.isNullOrBlank() || activeUid != uid) return lastGoodChatsByUid[uid]
        for (attempt in 1..retries) {
            try {
                val snap = withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                    db.collection("chats")
                        .whereArrayContains("participantIds", uid)
                        .get(Source.SERVER)
                        .await()
                }
                val chats = parseChatThreadsSafely(snap)
                lastGoodChatsByUid[uid] = chats
                return chats
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    kotlinx.coroutines.delay(attempt * 500L)
                } else {
                    throw e
                }
            } catch (_: Exception) {
                kotlinx.coroutines.delay(attempt * 500L)
            }
        }
        val cached = runCatching {
            val cacheSnap = db.collection("chats")
                .whereArrayContains("participantIds", uid)
                .get(Source.CACHE)
                .await()
            parseChatThreadsSafely(cacheSnap)
        }.getOrNull()
        if (cached != null) {
            lastGoodChatsByUid[uid] = cached
            return cached
        }
        return lastGoodChatsByUid[uid]
    }

    fun observeChats(uid: String): Flow<List<ChatThread>> = flow {
        var activeUid = auth.currentUser?.uid
        var authWait = 0
        while (activeUid.isNullOrBlank() && authWait < 3) {
            kotlinx.coroutines.delay(250L)
            activeUid = auth.currentUser?.uid
            authWait++
        }
        if (activeUid.isNullOrBlank()) {
            throw IllegalStateException("Please sign in with Google first.")
        }
        check(activeUid == uid)

        // Emit cached chats immediately if available so the list never flashes an error
        val initialCache = runCatching {
            db.collection("chats")
                .whereArrayContains("participantIds", uid)
                .get(Source.CACHE)
                .await()
                .let { parseChatThreadsSafely(it) }
        }.getOrNull()
        if (!initialCache.isNullOrEmpty()) {
            lastGoodChatsByUid[uid] = initialCache
            emit(initialCache)
        }

        val maxRetries = 3
        var attempt = 0
        while (true) {
            try {
                emitAll(
                    db.collection("chats")
                        .whereArrayContains("participantIds", uid)
                        .snapshots()
                        .map { snap ->
                            val parsed = parseChatThreadsSafely(snap)
                            lastGoodChatsByUid[uid] = parsed
                            parsed
                        }
                )
                break
            } catch (e: CancellationException) {
                throw e
            } catch (error: Exception) {
                logStreamError(uid, error, OperationType.LIST, "chats")
                attempt++
                if (attempt <= maxRetries) {
                    kotlinx.coroutines.delay(attempt * 500L)
                    val fallback = loadChatsWithRetry(uid, retries = 1)
                    if (fallback != null) {
                        emit(fallback)
                    }
                    continue
                }
                val fallback = lastGoodChatsByUid[uid] ?: runCatching {
                    db.collection("chats")
                        .whereArrayContains("participantIds", uid)
                        .get(Source.CACHE)
                        .await()
                        .let { parseChatThreadsSafely(it) }
                }.getOrNull()
                if (fallback != null) {
                    emit(fallback)
                    return@flow
                }
                throw error
            }
        }
    }

    // --- Mutual User Blocking (Synced Across Devices) ---
    fun observeBlocks(uid: String): Flow<List<BlockRecord>> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid)
        emitAll(
            db.collection("blocks")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.blocked }
                }
                .catch { error ->
                    logStreamError(uid, error, OperationType.LIST, "blocks")
                    throw error
                }
        )
    }

    suspend fun setBlockState(targetUid: String, blocked: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanTarget = targetUid.trim()
        if (cleanTarget.isBlank() || cleanTarget == uid) {
            return Result.failure(IllegalArgumentException("Invalid contact."))
        }
        val blockId = "${uid}__${cleanTarget}"
        val blockRef = db.collection("blocks").document(blockId)
        return try {
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                if (blocked) {
                    blockRef.set(
                        mapOf(
                            "blockerUid" to uid,
                            "blockedUid" to cleanTarget,
                            "participantIds" to listOf(uid, cleanTarget),
                            "blocked" to true,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    blockRef.delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.success(Unit) // Persisted via local Firestore offline cache; syncs automatically
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "blocks/$blockId")
            Result.failure(e)
        }
    }

    suspend fun isBlockedBy(currentUserId: String, targetUid: String): Boolean {
        if (currentUserId.isBlank() || targetUid.isBlank() || currentUserId == targetUid) return false
        val pathBA = "blocks/${targetUid}__${currentUserId}"
        val (snapBA, _) = getDocServerFirst(pathBA)
        return snapBA != null && snapBA.exists() && snapBA.getBoolean("blocked") == true
    }

    suspend fun isBlockedBetween(uidA: String, uidB: String): Boolean {
        if (uidA.isBlank() || uidB.isBlank() || uidA == uidB) return false
        val pathAB = "blocks/${uidA}__${uidB}"
        val pathBA = "blocks/${uidB}__${uidA}"
        val (snapAB, _) = getDocServerFirst(pathAB)
        if (snapAB != null && snapAB.exists() && snapAB.getBoolean("blocked") == true) return true
        val (snapBA, _) = getDocServerFirst(pathBA)
        return snapBA != null && snapBA.exists() && snapBA.getBoolean("blocked") == true
    }

    fun observeMessages(uid: String, chatId: String): Flow<List<ChatMessage>> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid)
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantIds", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareBy<ChatMessage> { it.createdAt?.seconds ?: Long.MAX_VALUE }
                                .thenBy { it.createdAt?.nanoseconds ?: Int.MAX_VALUE }
                        )
                }
                .catch { error ->
                    logStreamError(uid, error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    private suspend fun getDocServerFirst(path: String): Pair<DocumentSnapshot?, Boolean> {
        var timedOut = false
        val serverSnap = try {
            withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                db.document(path).get(Source.SERVER).await()
            }
        } catch (_: TimeoutCancellationException) {
            timedOut = true
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (serverSnap != null) return serverSnap to false
        val cacheSnap = try {
            db.document(path).get(Source.DEFAULT).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        return cacheSnap to (timedOut && cacheSnap == null)
    }

    suspend fun findUserByUsername(
        rawUsername: String,
        includeBanned: Boolean = false,
        cachedProfiles: Collection<UserProfile> = emptyList(),
    ): Result<UserProfile?> {
        val clean = rawUsername.trim().removePrefix("@").replace(Regex("\\s+"), "").lowercase()
        val validationErr = validateUsername(clean)
        if (validationErr != null) {
            return Result.failure(IllegalArgumentException(validationErr))
        }
        val usernamePath = "usernames/$clean"
        return try {
            requireUserId()
            var profile: UserProfile? = null
            var hadNetworkTimeout = false

            // 1) Silent network lookup via usernames/{clean} index doc
            val (indexSnap, indexTimedOut) = getDocServerFirst(usernamePath)
            if (indexTimedOut) hadNetworkTimeout = true
            if (indexSnap != null && indexSnap.exists()) {
                val ownerUid = indexSnap.getString("uid").orEmpty()
                if (ownerUid.isNotBlank()) {
                    val (userSnap, userTimedOut) = getDocServerFirst("users/$ownerUid")
                    if (userTimedOut) hadNetworkTimeout = true
                    if (userSnap != null && userSnap.exists()) {
                        profile = userSnap.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )?.let { it.copy(uid = it.uid.ifBlank { ownerUid }) }
                    }
                }
            }

            // 2) Silent fallback: direct query on users collection by usernameLower (network first, then cache)
            if (profile == null) {
                val querySnap = try {
                    withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                        db.collection("users").whereEqualTo("usernameLower", clean).limit(1).get(Source.SERVER).await()
                    }
                } catch (_: TimeoutCancellationException) {
                    hadNetworkTimeout = true
                    runCatching {
                        db.collection("users").whereEqualTo("usernameLower", clean).limit(1).get(Source.DEFAULT).await()
                    }.getOrNull()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.LIST, "users")
                    runCatching {
                        db.collection("users").whereEqualTo("usernameLower", clean).limit(1).get(Source.DEFAULT).await()
                    }.getOrNull()
                }
                val doc = querySnap?.documents?.firstOrNull()
                if (doc != null) {
                    profile = doc.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )?.let { it.copy(uid = it.uid.ifBlank { doc.id }) }
                }
            }

            // 3) Secondary fallback: query by exact username field in case legacy doc omitted usernameLower
            if (profile == null) {
                val querySnap = try {
                    withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                        db.collection("users").whereEqualTo("username", clean).limit(1).get(Source.SERVER).await()
                    }
                } catch (_: TimeoutCancellationException) {
                    hadNetworkTimeout = true
                    runCatching {
                        db.collection("users").whereEqualTo("username", clean).limit(1).get(Source.DEFAULT).await()
                    }.getOrNull()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                val doc = querySnap?.documents?.firstOrNull()
                if (doc != null) {
                    profile = doc.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )?.let { it.copy(uid = it.uid.ifBlank { doc.id }) }
                }
            }

            // 4) Local synced user directory fallback (catches mixed-case legacy usernames too)
            if (profile == null && cachedProfiles.isNotEmpty()) {
                profile = cachedProfiles.firstOrNull {
                    it.usernameLower.equals(clean, ignoreCase = true) ||
                        it.username.removePrefix("@").equals(clean, ignoreCase = true)
                }
            }

            if (profile == null) {
                return if (hadNetworkTimeout) {
                    Result.failure(IllegalStateException("Network unavailable. Check your internet and try again."))
                } else {
                    Result.success(null)
                }
            }
            if (profile.isBanned && !includeBanned) return Result.success(null)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, usernamePath)
            if (isPermissionDeniedError(e)) {
                Result.success(null)
            } else {
                Result.failure(IllegalStateException("Could not look up @$clean right now. Try again."))
            }
        }
    }

    suspend fun getOrCreateChat(partnerUid: String): Result<ChatThread> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val chatId = buildChatId(uid, partnerUid)
        val chatRef = db.collection("chats").document(chatId)
        val sorted = listOf(uid, partnerUid).sorted()
        return try {
            val existingSnap = try {
                withTimeout(SERVER_PROBE_TIMEOUT_MS) {
                    chatRef.get(Source.SERVER).await()
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    runCatching { chatRef.get(Source.DEFAULT).await() }.getOrNull()
                } else {
                    throw e
                }
            } catch (_: Exception) {
                runCatching { chatRef.get(Source.DEFAULT).await() }.getOrNull()
            }

            if (isBlockedBy(uid, partnerUid)) {
                return Result.failure(IllegalStateException("You have been blocked"))
            }

            if (existingSnap != null && existingSnap.exists()) {
                val existingThread = existingSnap.toObject(
                    ChatThread::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )?.let { if (it.id.isBlank()) it.copy(id = chatId) else it }
                    ?: ChatThread(id = chatId, participantIds = sorted, updatedAt = Timestamp.now())
                return Result.success(existingThread)
            }

            if (isBlockedBetween(uid, partnerUid)) {
                return Result.failure(IllegalStateException("Blocked: chat cannot be started while blocked."))
            }

            val nowTs = Timestamp.now()
            val payload = mapOf(
                "participantIds" to sorted,
                "lastMessageText" to "",
                "lastMessageSenderId" to uid,
                "lastMessageStatus" to "",
                "typingUid" to "",
                "unreadBy" to "",
                "unreadCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val fallbackThread = ChatThread(
                id = chatId,
                participantIds = sorted,
                lastMessageText = "",
                lastMessageSenderId = uid,
                lastMessageStatus = "",
                typingUid = "",
                unreadBy = "",
                unreadCount = 0L,
                createdAt = nowTs,
                updatedAt = nowTs,
            )

            val thread = try {
                withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                    db.runTransaction { tx ->
                        val snap = tx.get(chatRef)
                        if (snap.exists()) {
                            snap.toObject(
                                ChatThread::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            )?.let { if (it.id.isBlank()) it.copy(id = chatId) else it }
                                ?: fallbackThread
                        } else {
                            tx.set(chatRef, payload)
                            fallbackThread
                        }
                    }.await()
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) {
                    // Queue creation in Firebase offline persistence so the chat persists locally & syncs online
                    chatRef.set(payload).await()
                    fallbackThread
                } else {
                    throw e
                }
            } catch (e: Exception) {
                val fsCode = (e as? FirebaseFirestoreException)?.code
                if (fsCode == FirebaseFirestoreException.Code.UNAVAILABLE ||
                    fsCode == FirebaseFirestoreException.Code.DEADLINE_EXCEEDED
                ) {
                    chatRef.set(payload).await()
                    fallbackThread
                } else {
                    throw e
                }
            }
            Result.success(thread)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Timed out creating chat. Check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$chatId")
            Result.failure(IllegalStateException("Could not create chat right now. Please try again."))
        }
    }

    suspend fun createGroupChat(
        groupName: String,
        memberUids: List<String>,
        compressedAvatar: CompressedImageResult? = null,
        disappearingSeconds: Long = 0L,
        allowMembersEditInfo: Boolean = true,
        allowMembersSendMessages: Boolean = true,
        allowMembersAddMembers: Boolean = true,
    ): Result<ChatThread> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanMembers = memberUids.filter { it.isNotBlank() && it != uid }.distinct()
        if (cleanMembers.isEmpty()) {
            return Result.failure(IllegalArgumentException("Select at least 1 member for a group."))
        }
        val participants = (listOf(uid) + cleanMembers).distinct().take(50)
        val safeUidSuffix = uid.replace(Regex("[^a-zA-Z0-9_-]"), "").take(8).ifBlank { "usr" }
        val chatId = "grp_${System.currentTimeMillis()}_$safeUidSuffix"
        val chatRef = db.collection("chats").document(chatId)
        val cleanName = groupName.trim().take(80)
        val safeDisappearing = disappearingSeconds.coerceIn(0L, 7_776_000L)
        return try {
            val nowTs = Timestamp.now()
            val payload = mapOf(
                "participantIds" to participants,
                "threadType" to "GROUP",
                "groupName" to cleanName,
                "groupAvatarUrl" to "",
                "groupAvatarMediaPath" to "",
                "groupAvatarMediaVersion" to 0L,
                "adminIds" to listOf(uid),
                "createdBy" to uid,
                "disappearingSeconds" to safeDisappearing,
                "allowMembersEditInfo" to allowMembersEditInfo,
                "allowMembersSendMessages" to allowMembersSendMessages,
                "allowMembersAddMembers" to allowMembersAddMembers,
                "unreadUids" to emptyList<String>(),
                "lastMessageText" to "Group created",
                "lastMessageSenderId" to uid,
                "lastMessageStatus" to "sent",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "typingUid" to "",
                "unreadBy" to "",
                "unreadCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                chatRef.set(payload).await()
            }

            var finalAvatarUrl = ""
            var finalAvatarMediaPath = ""
            var finalAvatarVersion = 0L
            if (compressedAvatar != null) {
                val cloudUrl = ImageCompressor.uploadToCloudinaryIfConfigured(compressedAvatar).getOrNull()
                if (!cloudUrl.isNullOrBlank()) {
                    finalAvatarUrl = cloudUrl
                    finalAvatarVersion = 1L
                } else {
                    val mediaPath = "chats/$chatId/media/avatar_1"
                    runCatching {
                        withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                            db.document(mediaPath).set(
                                mapOf(
                                    "ownerId" to uid,
                                    "mimeType" to compressedAvatar.mimeType,
                                    "base64Data" to compressedAvatar.base64,
                                    "byteSize" to compressedAvatar.bytes.size.toLong(),
                                    "mediaVersion" to 1L,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            ).await()
                        }
                        finalAvatarMediaPath = mediaPath
                        finalAvatarVersion = 1L
                    }
                }
                if (finalAvatarVersion > 0L) {
                    runCatching {
                        withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                            chatRef.update(
                                mapOf(
                                    "groupAvatarUrl" to finalAvatarUrl,
                                    "groupAvatarMediaPath" to finalAvatarMediaPath,
                                    "groupAvatarMediaVersion" to finalAvatarVersion,
                                    "updatedAt" to FieldValue.serverTimestamp(),
                                )
                            ).await()
                        }
                    }
                }
            }

            Result.success(
                ChatThread(
                    id = chatId,
                    participantIds = participants,
                    threadType = "GROUP",
                    groupName = cleanName,
                    groupAvatarUrl = finalAvatarUrl,
                    groupAvatarMediaPath = finalAvatarMediaPath,
                    groupAvatarMediaVersion = finalAvatarVersion,
                    adminIds = listOf(uid),
                    createdBy = uid,
                    disappearingSeconds = safeDisappearing,
                    allowMembersEditInfo = allowMembersEditInfo,
                    allowMembersSendMessages = allowMembersSendMessages,
                    allowMembersAddMembers = allowMembersAddMembers,
                    unreadUids = emptyList(),
                    lastMessageText = "Group created",
                    lastMessageSenderId = uid,
                    lastMessageStatus = "sent",
                    lastMessageAt = nowTs,
                    createdAt = nowTs,
                    updatedAt = nowTs,
                )
            )
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Timed out creating group. Check your internet and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$chatId")
            Result.failure(IllegalStateException("Could not create group right now. Please try again."))
        }
    }

    suspend fun updateGroupInfo(
        chatId: String,
        groupName: String? = null,
        disappearingSeconds: Long? = null,
        compressedAvatar: CompressedImageResult? = null,
        currentAvatarVersion: Long = 0L,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "chats/$chatId"
        return try {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (groupName != null) {
                updates["groupName"] = groupName.trim().take(80)
            }
            if (disappearingSeconds != null) {
                updates["disappearingSeconds"] = disappearingSeconds.coerceIn(0L, 7_776_000L)
            }
            if (compressedAvatar != null) {
                val nextVer = (currentAvatarVersion + 1L).coerceAtLeast(1L)
                val cloudUrl = ImageCompressor.uploadToCloudinaryIfConfigured(compressedAvatar).getOrNull()
                if (!cloudUrl.isNullOrBlank()) {
                    updates["groupAvatarUrl"] = cloudUrl
                    updates["groupAvatarMediaPath"] = ""
                    updates["groupAvatarMediaVersion"] = nextVer
                } else {
                    val mediaPath = "chats/$chatId/media/avatar_$nextVer"
                    db.document(mediaPath).set(
                        mapOf(
                            "ownerId" to uid,
                            "mimeType" to compressedAvatar.mimeType,
                            "base64Data" to compressedAvatar.base64,
                            "byteSize" to compressedAvatar.bytes.size.toLong(),
                            "mediaVersion" to nextVer,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    updates["groupAvatarUrl"] = ""
                    updates["groupAvatarMediaPath"] = mediaPath
                    updates["groupAvatarMediaVersion"] = nextVer
                }
            }
            db.document(path).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupPermissions(
        chatId: String,
        allowMembersEditInfo: Boolean,
        allowMembersSendMessages: Boolean,
        allowMembersAddMembers: Boolean,
        disappearingSeconds: Long,
    ): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "allowMembersEditInfo" to allowMembersEditInfo,
                    "allowMembersSendMessages" to allowMembersSendMessages,
                    "allowMembersAddMembers" to allowMembersAddMembers,
                    "disappearingSeconds" to disappearingSeconds.coerceIn(0L, 7_776_000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addGroupMembers(
        chatId: String,
        existingParticipantIds: List<String>,
        newMemberUids: List<String>,
    ): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            requireUserId()
            val merged = (existingParticipantIds + newMemberUids.filter { it.isNotBlank() }).distinct().take(50)
            db.document(path).update(
                mapOf(
                    "participantIds" to merged,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun leaveGroup(
        chatId: String,
        currentParticipantIds: List<String>,
        currentAdminIds: List<String>,
    ): Result<Unit> {
        val path = "chats/$chatId"
        return try {
            val uid = requireUserId()
            val remaining = currentParticipantIds.filter { it != uid }
            if (remaining.isEmpty()) {
                return Result.failure(IllegalStateException("Cannot leave as the only member. Delete chat instead."))
            }
            val remainingAdmins = currentAdminIds.filter { it in remaining }
                .ifEmpty { listOf(remaining.first()) }
            db.document(path).update(
                mapOf(
                    "participantIds" to remaining,
                    "adminIds" to remainingAdmins,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chatId: String,
        participantIds: List<String>,
        text: String,
        clientTempId: String,
        senderName: String = "",
        compressedImage: CompressedImageResult? = null,
        viewOnce: Boolean = false,
        replyToId: String = "",
        replyToText: String = "",
        replyToSenderName: String = "",
        isGroup: Boolean = false,
        disappearingSeconds: Long = 0L,
    ): Result<Unit> {
        var path = "chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            val effectiveIsGroup = isGroup || participantIds.size > 2
            val partnerUid = if (effectiveIsGroup) "" else participantIds.firstOrNull { it != uid }.orEmpty()
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBy(uid, partnerUid)) {
                return Result.failure(IllegalStateException("You have been blocked"))
            }
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBetween(uid, partnerUid)) {
                return Result.failure(IllegalStateException("Blocked: message, photo, or voice note cannot go through"))
            }
            val cleanText = text.trim().take(1500)
            require(cleanText.isNotEmpty() || compressedImage != null) { "Message cannot be empty." }

            var imageUrl = ""
            var mediaDocPath = ""
            var mediaVersion = 0L

            if (compressedImage != null) {
                val cloudUrl = ImageCompressor.uploadToCloudinaryIfConfigured(compressedImage).getOrNull()
                if (!cloudUrl.isNullOrBlank()) {
                    imageUrl = cloudUrl
                    mediaVersion = 1L
                } else {
                    val mediaId = "img_${clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "")}".take(64)
                    mediaDocPath = "chats/$chatId/media/$mediaId"
                    path = mediaDocPath
                    db.document(mediaDocPath).set(
                        mapOf(
                            "ownerId" to uid,
                            "mimeType" to compressedImage.mimeType,
                            "base64Data" to compressedImage.base64,
                            "byteSize" to compressedImage.bytes.size.toLong(),
                            "mediaVersion" to 1L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    mediaVersion = 1L
                }
            }

            val msgDocId = "msg_${clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "")}".take(64)
            val msgRef = db.collection("chats").document(chatId).collection("messages").document(msgDocId)
            path = msgRef.path
            val msgType = if (compressedImage != null) "IMAGE" else "TEXT"
            val expiresAtTs = if (disappearingSeconds > 0L) {
                Timestamp(Date(System.currentTimeMillis() + disappearingSeconds * 1000L))
            } else {
                null
            }
            val msgPayload = buildMap<String, Any> {
                put("chatId", chatId)
                put("senderId", uid)
                if (senderName.isNotBlank()) put("senderName", senderName.trim().take(60))
                put("participantIds", participantIds)
                put("text", cleanText)
                if (imageUrl.isNotEmpty()) put("imageUrl", imageUrl)
                if (mediaDocPath.isNotEmpty()) put("mediaDocPath", mediaDocPath)
                if (mediaVersion > 0L) put("mediaVersion", mediaVersion)
                put("messageType", msgType)
                if (viewOnce) {
                    put("viewOnce", true)
                    put("openedByReceiver", false)
                }
                if (replyToId.isNotBlank()) put("replyToId", replyToId.take(128))
                if (replyToText.isNotBlank()) put("replyToText", replyToText.take(300))
                if (replyToSenderName.isNotBlank()) put("replyToSenderName", replyToSenderName.take(60))
                if (expiresAtTs != null) put("expiresAt", expiresAtTs)
                put("clientTempId", clientTempId)
                put("status", "sent")
                put("createdAt", FieldValue.serverTimestamp())
            }
            try {
                msgRef.set(msgPayload).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fsCode = (e as? FirebaseFirestoreException)?.code
                val canEnsureParent = !effectiveIsGroup && partnerUid.isNotBlank() &&
                    (fsCode == FirebaseFirestoreException.Code.PERMISSION_DENIED || fsCode == FirebaseFirestoreException.Code.NOT_FOUND)
                if (!canEnsureParent || isBlockedBetween(uid, partnerUid)) throw e
                getOrCreateChat(partnerUid).getOrElse { throw e }
                msgRef.set(msgPayload).await()
            }

            val preview = when {
                viewOnce && compressedImage != null -> "① 1-Seen Photo"
                viewOnce -> "① 1-Seen Message"
                else -> cleanText.ifBlank { "Photo" }.take(200)
            }
            path = "chats/$chatId"
            val threadUpdates = buildMap<String, Any> {
                put("lastMessageText", preview)
                put("lastMessageSenderId", uid)
                put("lastMessageStatus", "sent")
                put("lastMessageAt", FieldValue.serverTimestamp())
                put("typingUid", "")
                if (effectiveIsGroup) {
                    put("unreadBy", "")
                    put("unreadUids", participantIds.filter { it != uid }.take(50))
                } else {
                    put("unreadBy", partnerUid)
                }
                put("unreadCount", FieldValue.increment(1))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val chatRef = db.collection("chats").document(chatId)
            try {
                chatRef.update(threadUpdates).await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fsCode = (e as? FirebaseFirestoreException)?.code
                if (!effectiveIsGroup && partnerUid.isNotBlank() && fsCode == FirebaseFirestoreException.Code.NOT_FOUND) {
                    getOrCreateChat(partnerUid).getOrElse { throw e }
                    chatRef.update(threadUpdates).await()
                } else {
                    throw e
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markChatDelivered(chat: ChatThread) {
        val uid = auth.currentUser?.uid ?: return
        if (chat.lastMessageSenderId.isBlank() || chat.lastMessageSenderId == uid) return
        if (chat.lastMessageStatus == "delivered" || chat.lastMessageStatus == "read") return
        try {
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "lastMessageStatus" to "delivered",
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            val msgSnap = db.collection("chats").document(chat.id).collection("messages")
                .whereArrayContains("participantIds", uid)
                .get()
                .await()
            val sentMessages = msgSnap.documents.filter { doc ->
                doc.getString("senderId") != uid && doc.getString("status") == "sent"
            }
            if (sentMessages.isNotEmpty()) {
                val batch = db.batch()
                sentMessages.take(40).forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "status" to "delivered",
                            "deliveredAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }
        } catch (_: Exception) {
        }
    }

    suspend fun markChatReadAndMessagesRead(
        chat: ChatThread,
        incomingMessages: List<ChatMessage>,
        sendReadReceipt: Boolean = true,
    ) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val isIncomingLast = chat.lastMessageSenderId.isNotBlank() && chat.lastMessageSenderId != uid
            val targetLastStatus = if (sendReadReceipt) "read" else "delivered"
            val hasUnreadHere = chat.hasUnreadFor(uid)
            val needsThreadUpdate = hasUnreadHere ||
                (isIncomingLast && chat.lastMessageStatus != targetLastStatus &&
                    (sendReadReceipt || chat.lastMessageStatus != "read"))
            if (needsThreadUpdate) {
                val threadUpdates = buildMap<String, Any> {
                    if (hasUnreadHere) {
                        if (chat.isGroup) {
                            put("unreadUids", FieldValue.arrayRemove(uid))
                            if (chat.unreadBy == uid) put("unreadBy", "")
                            if (chat.unreadUids.none { it != uid }) {
                                put("unreadCount", 0L)
                            }
                        } else {
                            put("unreadCount", 0L)
                            put("unreadBy", "")
                        }
                    }
                    if (isIncomingLast && chat.lastMessageStatus != targetLastStatus &&
                        (sendReadReceipt || chat.lastMessageStatus != "read")
                    ) {
                        put("lastMessageStatus", targetLastStatus)
                    }
                }
                if (threadUpdates.isNotEmpty()) {
                    db.collection("chats").document(chat.id).update(threadUpdates).await()
                }
            }

            if (sendReadReceipt) {
                val unread = incomingMessages.filter {
                    it.senderId != uid && it.status != "read" && it.id.isNotBlank()
                }
                if (unread.isNotEmpty()) {
                    val batch = db.batch()
                    unread.take(40).forEach { msg ->
                        val ref = db.collection("chats").document(chat.id).collection("messages").document(msg.id)
                        val updates = buildMap<String, Any> {
                            put("status", "read")
                            put("readAt", FieldValue.serverTimestamp())
                            if (msg.deliveredAt == null) put("deliveredAt", FieldValue.serverTimestamp())
                        }
                        batch.update(ref, updates)
                    }
                    batch.commit().await()
                }
            } else {
                val undelivered = incomingMessages.filter {
                    it.senderId != uid && it.status == "sent" && it.id.isNotBlank()
                }
                if (undelivered.isNotEmpty()) {
                    val batch = db.batch()
                    undelivered.take(40).forEach { msg ->
                        val ref = db.collection("chats").document(chat.id).collection("messages").document(msg.id)
                        batch.update(
                            ref,
                            mapOf(
                                "status" to "delivered",
                                "deliveredAt" to FieldValue.serverTimestamp(),
                            )
                        )
                    }
                    batch.commit().await()
                }
            }
        } catch (_: Exception) {
        }
    }

    suspend fun setTyping(chatId: String, typing: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("chats").document(chatId).update(
                mapOf("typingUid" to if (typing) uid else "", "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun sendVoiceMessage(
        chatId: String,
        participantIds: List<String>,
        clientTempId: String,
        senderName: String,
        voice: RecordedVoiceResult,
        viewOnce: Boolean,
        isGroup: Boolean = false,
        disappearingSeconds: Long = 0L,
    ): Result<Unit> {
        var path = "chats/$chatId/media"
        return try {
            val uid = requireUserId()
            val effectiveIsGroup = isGroup || participantIds.size > 2
            val partnerUid = if (effectiveIsGroup) "" else participantIds.firstOrNull { it != uid }.orEmpty()
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBy(uid, partnerUid)) {
                return Result.failure(IllegalStateException("You have been blocked"))
            }
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBetween(uid, partnerUid)) {
                return Result.failure(IllegalStateException("Blocked: message, photo, or voice note cannot go through"))
            }
            val mediaId = "aud_${clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "")}".take(64)
            val mediaDocPath = "chats/$chatId/media/$mediaId"
            path = mediaDocPath
            db.document(mediaDocPath).set(
                mapOf(
                    "ownerId" to uid,
                    "mimeType" to voice.mimeType,
                    "base64Data" to voice.base64,
                    "byteSize" to voice.bytes.size.toLong(),
                    "mediaVersion" to 1L,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val msgDocId = "msg_${clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "")}".take(64)
            val msgRef = db.collection("chats").document(chatId).collection("messages").document(msgDocId)
            path = msgRef.path
            val expiresAtTs = if (disappearingSeconds > 0L) {
                Timestamp(Date(System.currentTimeMillis() + disappearingSeconds * 1000L))
            } else {
                null
            }
            val payload = buildMap<String, Any> {
                put("chatId", chatId)
                put("senderId", uid)
                if (senderName.isNotBlank()) put("senderName", senderName.trim().take(60))
                put("participantIds", participantIds)
                put("text", "Voice message (${formatVoiceDuration(voice.durationSec)})")
                put("mediaDocPath", mediaDocPath)
                put("mediaVersion", 1L)
                put("messageType", "VOICE")
                put("audioDurationSec", voice.durationSec.toLong())
                put("viewOnce", viewOnce)
                if (viewOnce) put("openedByReceiver", false)
                if (expiresAtTs != null) put("expiresAt", expiresAtTs)
                put("clientTempId", clientTempId)
                put("status", "sent")
                put("createdAt", FieldValue.serverTimestamp())
            }
            msgRef.set(payload).await()

            val durLabel = formatVoiceDuration(voice.durationSec)
            val voicePreview = if (viewOnce) "① 1-Seen Voice ($durLabel)" else "Voice message ($durLabel)"
            path = "chats/$chatId"
            val threadUpdates = buildMap<String, Any> {
                put("lastMessageText", voicePreview)
                put("lastMessageSenderId", uid)
                put("lastMessageStatus", "sent")
                put("lastMessageAt", FieldValue.serverTimestamp())
                put("typingUid", "")
                if (effectiveIsGroup) {
                    put("unreadBy", "")
                    put("unreadUids", participantIds.filter { it != uid }.take(50))
                } else {
                    put("unreadBy", partnerUid)
                }
                put("unreadCount", FieldValue.increment(1))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("chats").document(chatId).update(threadUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendVideoMessage(
        chatId: String,
        participantIds: List<String>,
        clientTempId: String,
        senderName: String,
        caption: String,
        video: PreparedVideoResult,
        durationSec: Int,
        viewOnce: Boolean = false,
        replyToId: String = "",
        replyToText: String = "",
        replyToSenderName: String = "",
        isGroup: Boolean = false,
        disappearingSeconds: Long = 0L,
        onProgress: (String) -> Unit = {},
        onMediaPathReady: (String) -> Unit = {},
    ): Result<Unit> {
        var path = "chats/$chatId/media"
        return try {
            val uid = requireUserId()
            val effectiveIsGroup = isGroup || participantIds.size > 2
            val partnerUid = if (effectiveIsGroup) "" else participantIds.firstOrNull { it != uid }.orEmpty()
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBy(uid, partnerUid)) {
                return Result.failure(IllegalStateException("You have been blocked"))
            }
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBetween(uid, partnerUid)) {
                return Result.failure(IllegalStateException("Blocked: message, photo, video, or audio cannot go through"))
            }

            val cloudUrl = ImageCompressor.uploadVideoToCloudinaryIfConfigured(video).getOrNull()
            var imageUrl = ""
            var mediaDocPath = ""
            if (!cloudUrl.isNullOrBlank()) {
                imageUrl = cloudUrl
            } else {
                val chunks = video.chunks
                require(chunks.isNotEmpty()) { "Selected video file is empty." }
                val safeId = clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(48)
                val basePath = "chats/$chatId/media/vid_$safeId"
                path = basePath
                if (chunks.size == 1) {
                    onProgress("Uploading video…")
                    val only = chunks.first()
                    mediaDocPath = basePath
                    db.document(mediaDocPath).set(
                        mapOf(
                            "ownerId" to uid,
                            "mimeType" to video.mimeType,
                            "base64Data" to only.base64,
                            "byteSize" to only.rawByteSize.toLong(),
                            "mediaVersion" to 1L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    val total = chunks.size
                    var completed = 0
                    onProgress("Uploading video… 0/$total")
                    for (batch in chunks.withIndex().toList().chunked(4)) {
                        coroutineScope {
                            batch.map { (idx, chunk) ->
                                async {
                                    db.document("${basePath}_$idx").set(
                                        mapOf(
                                            "ownerId" to uid,
                                            "mimeType" to video.mimeType,
                                            "base64Data" to chunk.base64,
                                            "byteSize" to chunk.rawByteSize.toLong(),
                                            "mediaVersion" to 1L,
                                            "updatedAt" to FieldValue.serverTimestamp(),
                                        )
                                    ).await()
                                }
                            }.awaitAll()
                        }
                        completed += batch.size
                        onProgress("Uploading video… $completed/$total")
                    }
                    mediaDocPath = "${basePath}${CHUNKED_MEDIA_MARKER}$total"
                }
                onMediaPathReady(mediaDocPath)
            }

            val msgDocId = "msg_${clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "")}".take(64)
            val msgRef = db.collection("chats").document(chatId).collection("messages").document(msgDocId)
            path = msgRef.path
            val expiresAtTs = if (disappearingSeconds > 0L) {
                Timestamp(Date(System.currentTimeMillis() + disappearingSeconds * 1000L))
            } else {
                null
            }
            val cleanCaption = caption.trim().take(1500)
            val payload = buildMap<String, Any> {
                put("chatId", chatId)
                put("senderId", uid)
                if (senderName.isNotBlank()) put("senderName", senderName.trim().take(60))
                put("participantIds", participantIds)
                put("text", cleanCaption)
                if (imageUrl.isNotEmpty()) put("imageUrl", imageUrl)
                if (mediaDocPath.isNotEmpty()) put("mediaDocPath", mediaDocPath)
                put("mediaVersion", 1L)
                put("messageType", "VIDEO")
                if (durationSec > 0) put("audioDurationSec", durationSec.coerceIn(0, 3600).toLong())
                if (viewOnce) {
                    put("viewOnce", true)
                    put("openedByReceiver", false)
                }
                if (replyToId.isNotBlank()) put("replyToId", replyToId.take(128))
                if (replyToText.isNotBlank()) put("replyToText", replyToText.take(300))
                if (replyToSenderName.isNotBlank()) put("replyToSenderName", replyToSenderName.take(60))
                if (expiresAtTs != null) put("expiresAt", expiresAtTs)
                put("clientTempId", clientTempId)
                put("status", "sent")
                put("createdAt", FieldValue.serverTimestamp())
            }
            msgRef.set(payload).await()

            val preview = when {
                viewOnce -> "① 1-Seen Video"
                cleanCaption.isNotBlank() -> "🎥 $cleanCaption".take(200)
                else -> "🎥 Video"
            }
            path = "chats/$chatId"
            val threadUpdates = buildMap<String, Any> {
                put("lastMessageText", preview)
                put("lastMessageSenderId", uid)
                put("lastMessageStatus", "sent")
                put("lastMessageAt", FieldValue.serverTimestamp())
                put("typingUid", "")
                if (effectiveIsGroup) {
                    put("unreadBy", "")
                    put("unreadUids", participantIds.filter { it != uid }.take(50))
                } else {
                    put("unreadBy", partnerUid)
                }
                put("unreadCount", FieldValue.increment(1))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("chats").document(chatId).update(threadUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendAudioMessage(
        chatId: String,
        participantIds: List<String>,
        clientTempId: String,
        senderName: String,
        audio: PreparedAudioFile,
        replyToId: String = "",
        replyToText: String = "",
        replyToSenderName: String = "",
        isGroup: Boolean = false,
        disappearingSeconds: Long = 0L,
        onProgress: (String) -> Unit = {},
        onMediaPathReady: (String) -> Unit = {},
    ): Result<Unit> {
        var path = "chats/$chatId/media"
        return try {
            val uid = requireUserId()
            val effectiveIsGroup = isGroup || participantIds.size > 2
            val partnerUid = if (effectiveIsGroup) "" else participantIds.firstOrNull { it != uid }.orEmpty()
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBy(uid, partnerUid)) {
                return Result.failure(IllegalStateException("You have been blocked"))
            }
            if (!effectiveIsGroup && partnerUid.isNotBlank() && isBlockedBetween(uid, partnerUid)) {
                return Result.failure(IllegalStateException("Blocked: message, photo, video, or audio cannot go through"))
            }

            val chunks = audio.chunks
            require(chunks.isNotEmpty()) { "Selected audio file is empty." }
            val safeId = clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(48)
            val basePath = "chats/$chatId/media/audf_$safeId"
            path = basePath
            val mediaDocPath: String
            if (chunks.size == 1) {
                onProgress("Uploading audio…")
                val only = chunks.first()
                mediaDocPath = basePath
                db.document(mediaDocPath).set(
                    mapOf(
                        "ownerId" to uid,
                        "mimeType" to audio.mimeType,
                        "base64Data" to only.base64,
                        "byteSize" to only.rawByteSize.toLong(),
                        "mediaVersion" to 1L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val total = chunks.size
                var completed = 0
                onProgress("Uploading audio… 0/$total")
                for (batch in chunks.withIndex().toList().chunked(4)) {
                    coroutineScope {
                        batch.map { (idx, chunk) ->
                            async {
                                db.document("${basePath}_$idx").set(
                                    mapOf(
                                        "ownerId" to uid,
                                        "mimeType" to audio.mimeType,
                                        "base64Data" to chunk.base64,
                                        "byteSize" to chunk.rawByteSize.toLong(),
                                        "mediaVersion" to 1L,
                                        "updatedAt" to FieldValue.serverTimestamp(),
                                    )
                                ).await()
                            }
                        }.awaitAll()
                    }
                    completed += batch.size
                    onProgress("Uploading audio… $completed/$total")
                }
                mediaDocPath = "${basePath}${CHUNKED_MEDIA_MARKER}$total"
            }
            onMediaPathReady(mediaDocPath)

            val msgDocId = "msg_${clientTempId.replace(Regex("[^a-zA-Z0-9_-]"), "")}".take(64)
            val msgRef = db.collection("chats").document(chatId).collection("messages").document(msgDocId)
            path = msgRef.path
            val expiresAtTs = if (disappearingSeconds > 0L) {
                Timestamp(Date(System.currentTimeMillis() + disappearingSeconds * 1000L))
            } else {
                null
            }
            val safeFileName = audio.fileName.trim().ifBlank { "Audio file" }.take(140)
            val payload = buildMap<String, Any> {
                put("chatId", chatId)
                put("senderId", uid)
                if (senderName.isNotBlank()) put("senderName", senderName.trim().take(60))
                put("participantIds", participantIds)
                put("text", safeFileName)
                put("mediaDocPath", mediaDocPath)
                put("mediaVersion", 1L)
                put("messageType", "AUDIO")
                if (audio.durationSec > 0) put("audioDurationSec", audio.durationSec.coerceIn(0, 3600).toLong())
                if (replyToId.isNotBlank()) put("replyToId", replyToId.take(128))
                if (replyToText.isNotBlank()) put("replyToText", replyToText.take(300))
                if (replyToSenderName.isNotBlank()) put("replyToSenderName", replyToSenderName.take(60))
                if (expiresAtTs != null) put("expiresAt", expiresAtTs)
                put("clientTempId", clientTempId)
                put("status", "sent")
                put("createdAt", FieldValue.serverTimestamp())
            }
            msgRef.set(payload).await()

            val preview = "🎵 $safeFileName".take(200)
            path = "chats/$chatId"
            val threadUpdates = buildMap<String, Any> {
                put("lastMessageText", preview)
                put("lastMessageSenderId", uid)
                put("lastMessageStatus", "sent")
                put("lastMessageAt", FieldValue.serverTimestamp())
                put("typingUid", "")
                if (effectiveIsGroup) {
                    put("unreadBy", "")
                    put("unreadUids", participantIds.filter { it != uid }.take(50))
                } else {
                    put("unreadBy", partnerUid)
                }
                put("unreadCount", FieldValue.increment(1))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("chats").document(chatId).update(threadUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markViewOnceOpened(chatId: String, messageId: String): Result<Unit> {
        if (chatId.isBlank() || messageId.isBlank() || messageId.startsWith("tmp_")) {
            return Result.success(Unit)
        }
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                db.document(path).update(
                    mapOf(
                        "openedByReceiver" to true,
                        "openedAt" to FieldValue.serverTimestamp(),
                        "status" to "read",
                        "readAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.success(Unit) // Persisted via local Firestore write cache
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteMessage(chatId: String, messageId: String): Result<Unit> =
        softDeleteMessages(chatId, listOf(messageId), updateThreadPreview = false)

    suspend fun softDeleteMessages(
        chatId: String,
        messageIds: List<String>,
        updateThreadPreview: Boolean = false,
    ): Result<Unit> {
        val validIds = messageIds.filter { it.isNotBlank() && !it.startsWith("tmp_") }
        if (validIds.isEmpty()) return Result.success(Unit)
        val path = "chats/$chatId/messages/${validIds.first()}"
        return try {
            requireUserId()
            val batch = db.batch()
            validIds.take(40).forEach { msgId ->
                val ref = db.collection("chats").document(chatId).collection("messages").document(msgId)
                batch.update(
                    ref,
                    mapOf(
                        "deleted" to true,
                        "text" to "",
                        "imageUrl" to "",
                        "mediaDocPath" to "",
                        "messageType" to "TEXT",
                        "translation" to "",
                        "pinned" to false,
                        "starred" to false,
                    )
                )
            }
            batch.commit().await()
            if (updateThreadPreview) {
                runCatching {
                    db.collection("chats").document(chatId).update(
                        mapOf(
                            "lastMessageText" to "⊘ This message was deleted",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun hardDeleteMessages(
        chatId: String,
        messageIds: List<String>,
        updateThreadPreview: Boolean = false,
    ): Result<Unit> {
        val validIds = messageIds.filter { it.isNotBlank() && !it.startsWith("tmp_") }
        if (validIds.isEmpty()) return Result.success(Unit)
        val path = "chats/$chatId/messages/${validIds.first()}"
        return try {
            requireUserId()
            validIds.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { msgId ->
                    val ref = db.collection("chats").document(chatId).collection("messages").document(msgId)
                    batch.delete(ref)
                }
                batch.commit().await()
            }
            if (updateThreadPreview) {
                runCatching {
                    db.collection("chats").document(chatId).update(
                        mapOf(
                            "lastMessageText" to "",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun editMessage(
        chatId: String,
        messageId: String,
        newText: String,
        updateThreadPreview: Boolean = false,
    ): Result<Unit> {
        val clean = newText.trim().take(1500)
        if (clean.isEmpty() || messageId.isBlank() || messageId.startsWith("tmp_")) {
            return Result.failure(IllegalArgumentException("Message text cannot be empty."))
        }
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "text" to clean,
                    "edited" to true,
                    "editedAt" to FieldValue.serverTimestamp(),
                    "translation" to "",
                )
            ).await()
            if (updateThreadPreview) {
                runCatching {
                    db.collection("chats").document(chatId).update(
                        mapOf(
                            "lastMessageText" to clean.take(200),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setMessagesStarred(chatId: String, messageIds: List<String>, starred: Boolean): Result<Unit> {
        val validIds = messageIds.filter { it.isNotBlank() && !it.startsWith("tmp_") }
        if (validIds.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId()
            val batch = db.batch()
            validIds.take(40).forEach { id ->
                batch.update(
                    db.collection("chats").document(chatId).collection("messages").document(id),
                    "starred",
                    starred,
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun setMessagesPinned(chatId: String, messageIds: List<String>, pinned: Boolean): Result<Unit> {
        val validIds = messageIds.filter { it.isNotBlank() && !it.startsWith("tmp_") }
        if (validIds.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId()
            val batch = db.batch()
            validIds.take(40).forEach { id ->
                batch.update(
                    db.collection("chats").document(chatId).collection("messages").document(id),
                    "pinned",
                    pinned,
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun translateAndSaveMessage(
        chatId: String,
        messageId: String,
        sourceText: String,
        targetLang: String,
    ): Result<String> {
        val clean = sourceText.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("No text available to translate."))
        return try {
            requireUserId()
            val aiResult = GeminiVoiceTranslator.translateText(clean, targetLang)
            val formatted = aiResult.getOrThrow().take(1500)
            if (messageId.isNotBlank() && !messageId.startsWith("tmp_")) {
                db.collection("chats").document(chatId).collection("messages").document(messageId)
                    .update("translation", formatted)
                    .await()
            }
            Result.success(formatted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(IllegalStateException(e.localizedMessage ?: "Translation failed. Please try again."))
        }
    }

    suspend fun translateAndSaveVoiceMessage(
        context: Context,
        chatId: String,
        messageId: String,
        mediaDocPath: String,
        targetLang: String,
    ): Result<String> {
        if (mediaDocPath.isBlank()) {
            return Result.failure(IllegalArgumentException("Voice audio unavailable."))
        }
        return try {
            requireUserId()
            val (audioBytes, mimeType) = VoicePlayerHelper.loadAudioBytes(context, db, mediaDocPath).getOrThrow()
            val formatted = GeminiVoiceTranslator
                .transcribeAndTranslateAudio(audioBytes, mimeType, targetLang)
                .getOrThrow()
                .take(1500)
            if (messageId.isNotBlank() && !messageId.startsWith("tmp_")) {
                db.collection("chats").document(chatId).collection("messages").document(messageId)
                    .update("translation", formatted)
                    .await()
            }
            Result.success(formatted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId/messages/$messageId")
            Result.failure(IllegalStateException(e.localizedMessage ?: "Voice translation failed. Please try again."))
        }
    }

    suspend fun markChatUnread(chatId: String, isGroup: Boolean = false): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        return try {
            val updates = buildMap<String, Any> {
                put("unreadBy", uid)
                put("unreadCount", 1L)
                if (isGroup) put("unreadUids", FieldValue.arrayUnion(uid))
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("chats").document(chatId).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "chats/$chatId")
            Result.failure(e)
        }
    }

    suspend fun clearMyMessagesInChat(chatId: String): Result<ClearChatResult> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val isAdminUser = isSoleAdmin(auth.currentUser?.email, auth.currentUser?.isEmailVerified == true)
        return try {
            val snap = runCatching {
                withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                    db.collection("chats").document(chatId).collection("messages")
                        .whereArrayContains("participantIds", uid)
                        .get()
                        .await()
                }
            }.getOrNull() ?: db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantIds", uid)
                .get(Source.CACHE)
                .await()

            val allMessageIds = snap.documents.map { it.id }
            val mediaPaths = linkedSetOf<String>()
            val refsToDelete = mutableListOf<com.google.firebase.firestore.DocumentReference>()

            snap.documents.forEach { doc ->
                val senderId = doc.getString("senderId").orEmpty()
                val mediaDocPath = doc.getString("mediaDocPath").orEmpty()
                if (mediaDocPath.isNotBlank()) {
                    mediaPaths.add(mediaDocPath)
                }
                if (senderId == uid || isAdminUser) {
                    refsToDelete.add(doc.reference)
                    if (mediaDocPath.startsWith("chats/$chatId/media/")) {
                        val chunkMatch = Regex("^(.*)${Regex.escape(CHUNKED_MEDIA_MARKER)}(\\d+)$").matchEntire(mediaDocPath)
                        if (chunkMatch != null) {
                            val basePath = chunkMatch.groupValues[1]
                            val count = chunkMatch.groupValues[2].toIntOrNull() ?: 0
                            for (i in 0 until count) {
                                refsToDelete.add(db.document("${basePath}_$i"))
                            }
                        } else {
                            refsToDelete.add(db.document(mediaDocPath))
                        }
                    }
                }
            }

            refsToDelete.distinctBy { it.path }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                runCatching { batch.commit().await() }
            }

            // Reset unread indicators for this user so unread badge returns to 0
            val chatDoc = runCatching { db.collection("chats").document(chatId).get().await() }.getOrNull()
            if (chatDoc != null && chatDoc.exists()) {
                val threadType = chatDoc.getString("threadType").orEmpty()
                val participantIds = (chatDoc.get("participantIds") as? List<*>)?.mapNotNull { it as? String }.orEmpty()
                val isGroup = threadType == "GROUP" || participantIds.size > 2
                val unreadBy = chatDoc.getString("unreadBy").orEmpty()
                val unreadUids = (chatDoc.get("unreadUids") as? List<*>)?.mapNotNull { it as? String }.orEmpty()

                val unreadUpdates = buildMap<String, Any> {
                    if (isGroup) {
                        if (uid in unreadUids) {
                            put("unreadUids", FieldValue.arrayRemove(uid))
                        }
                        if ((unreadUids - uid).isEmpty()) {
                            put("unreadCount", 0L)
                        }
                    } else if (unreadBy == uid || unreadBy.isBlank()) {
                        put("unreadBy", "")
                        put("unreadCount", 0L)
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                if (unreadUpdates.size > 1) {
                    runCatching { db.collection("chats").document(chatId).update(unreadUpdates).await() }
                }

                // Clear preview text when user is allowed by Firestore rules
                runCatching {
                    db.collection("chats").document(chatId).update(
                        mapOf(
                            "lastMessageText" to "",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            }

            Result.success(ClearChatResult(allMessageIds = allMessageIds, mediaPaths = mediaPaths.toList()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "chats/$chatId/messages")
            Result.failure(e)
        }
    }

    suspend fun deleteChatMessagesAndMedia(chatId: String): List<String> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        val mediaPaths = linkedSetOf<String>()
        val isAdminUser = isSoleAdmin(auth.currentUser?.email, auth.currentUser?.isEmailVerified == true)
        return try {
            val snap = runCatching {
                withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                    db.collection("chats").document(chatId).collection("messages")
                        .whereArrayContains("participantIds", uid)
                        .get()
                        .await()
                }
            }.getOrNull() ?: runCatching {
                db.collection("chats").document(chatId).collection("messages")
                    .whereArrayContains("participantIds", uid)
                    .get(Source.CACHE)
                    .await()
            }.getOrNull() ?: return emptyList()

            val refsToDelete = mutableListOf<com.google.firebase.firestore.DocumentReference>()
            snap.documents.forEach { doc ->
                val senderId = doc.getString("senderId").orEmpty()
                val mediaDocPath = doc.getString("mediaDocPath").orEmpty()
                if (mediaDocPath.isNotBlank()) {
                    mediaPaths.add(mediaDocPath)
                }
                if (senderId == uid || isAdminUser) {
                    refsToDelete.add(doc.reference)
                    if (mediaDocPath.startsWith("chats/$chatId/media/")) {
                        val chunkMatch = Regex("^(.*)${Regex.escape(CHUNKED_MEDIA_MARKER)}(\\d+)$").matchEntire(mediaDocPath)
                        if (chunkMatch != null) {
                            val basePath = chunkMatch.groupValues[1]
                            val count = chunkMatch.groupValues[2].toIntOrNull() ?: 0
                            for (i in 0 until count) {
                                refsToDelete.add(db.document("${basePath}_$i"))
                            }
                        } else {
                            refsToDelete.add(db.document(mediaDocPath))
                        }
                    }
                }
            }
            refsToDelete.distinctBy { it.path }.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                runCatching { batch.commit().await() }
            }
            mediaPaths.toList()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "chats/$chatId/messages")
            mediaPaths.toList()
        }
    }

    suspend fun deleteMessage(chatId: String, messageId: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.document(path).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun formatVoiceDuration(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return "%d:%02d".format(m, s)
    }

    data class StoriesSnapshot(
        val stories: List<StoryItem>,
        val fromCache: Boolean,
    )

    // --- 24h Stories & Seen Receipts ---
    fun observeActiveStoriesResilient(uid: String): Flow<StoriesSnapshot> = flow {
        val activeUid = requireUserId()
        check(activeUid == uid)
        emitAll(
            db.collection("stories")
                .snapshots(MetadataChanges.INCLUDE)
                .map { snap ->
                    val now = System.currentTimeMillis()
                    val items = snap.documents
                        .mapNotNull { doc ->
                            val raw = doc.toObject(
                                StoryItem::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            ) ?: return@mapNotNull null
                            if (raw.id.isBlank()) raw.copy(id = doc.id) else raw
                        }
                        .filter { isStoryActive(it.expiresAt, it.createdAt, now) }
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                    StoriesSnapshot(
                        stories = items,
                        fromCache = snap.metadata.isFromCache,
                    )
                }
        )
    }.retryWhen { cause, attempt ->
        if (cause is CancellationException) return@retryWhen false
        val stillSameUser = auth.currentUser?.uid == uid
        if (!stillSameUser) return@retryWhen false
        logStreamError(uid, cause, OperationType.LIST, "stories")
        val backoffMs = (1_000L * (1L shl attempt.toInt().coerceAtMost(4))).coerceAtMost(15_000L)
        delay(backoffMs)
        true
    }

    fun observeActiveStories(uid: String): Flow<List<StoryItem>> =
        observeActiveStoriesResilient(uid).map { it.stories }

    suspend fun fetchActiveStoriesOnce(): List<StoryItem>? {
        if (auth.currentUser == null) return null
        val sources = listOf(Source.SERVER, Source.DEFAULT, Source.CACHE)
        for (source in sources) {
            try {
                val snap = if (source == Source.SERVER) {
                    withTimeout(FIRESTORE_OP_TIMEOUT_MS) {
                        db.collection("stories").get(source).await()
                    }
                } else {
                    db.collection("stories").get(source).await()
                }
                val now = System.currentTimeMillis()
                val items = snap.documents
                    .mapNotNull { doc ->
                        val raw = doc.toObject(
                            StoryItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: return@mapNotNull null
                        if (raw.id.isBlank()) raw.copy(id = doc.id) else raw
                    }
                    .filter { isStoryActive(it.expiresAt, it.createdAt, now) }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                // Don't return an empty CACHE result prematurely if SERVER already failed; return only if non-empty or SERVER succeeded
                if (source == Source.SERVER || items.isNotEmpty()) {
                    return items
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Fall through to next source silently
            }
        }
        return null
    }

    fun observeStoryViewers(storyId: String): Flow<List<StoryViewer>> =
        db.collection("stories").document(storyId).collection("viewers")
            .snapshots()
            .map { snap ->
                snap.toObjects(StoryViewer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.viewedAt ?: Timestamp(0, 0) }
            }

    suspend fun checkStorySeen(storyId: String, viewerUid: String): Boolean {
        return try {
            db.collection("stories").document(storyId).collection("viewers").document(viewerUid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun markStorySeen(storyId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "stories/$storyId/viewers/$uid"
        return try {
            db.document(path).set(
                mapOf(
                    "viewerUid" to uid,
                    "viewedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStoryInteraction(
        storyId: String,
        liked: Boolean? = null,
        followed: Boolean? = null,
        sticker: String? = null,
        lastReply: String? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "stories/$storyId/viewers/$uid"
        return try {
            val payload = buildMap<String, Any> {
                put("viewerUid", uid)
                put("viewedAt", FieldValue.serverTimestamp())
                put("interactedAt", FieldValue.serverTimestamp())
                if (liked != null) put("liked", liked)
                if (followed != null) put("followed", followed)
                if (sticker != null) put("sticker", sticker.take(16))
                if (lastReply != null) put("lastReply", lastReply.trim().take(300))
            }
            db.document(path).set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun postTextStory(
        text: String,
        gradientIndex: Int,
        audience: String = "CONTACTS",
        onStoryCreated: (StoryItem) -> Unit = {},
    ): Result<Unit> {
        val path = "stories"
        return try {
            val uid = requireUserId()
            ensureNotBanned(uid)
            val cleanText = text.trim().take(300)
            require(cleanText.isNotEmpty()) { "Story text cannot be empty." }
            val nowMs = System.currentTimeMillis()
            val createdAt = Timestamp(Date(nowMs))
            val expiresAt = Timestamp(Date(nowMs + STORY_DURATION_MS))
            val safeAudience = if (audience == "CLOSE_FRIENDS") "CLOSE_FRIENDS" else "CONTACTS"
            val safeGradient = gradientIndex.coerceIn(0, 5).toLong()
            val storyRef = db.collection("stories").document()
            storyRef.set(
                mapOf(
                    "authorId" to uid,
                    "storyType" to "TEXT",
                    "text" to cleanText,
                    "gradientIndex" to safeGradient,
                    "audience" to safeAudience,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to expiresAt,
                )
            ).await()
            onStoryCreated(
                StoryItem(
                    id = storyRef.id,
                    authorId = uid,
                    storyType = "TEXT",
                    text = cleanText,
                    gradientIndex = safeGradient,
                    audience = safeAudience,
                    createdAt = createdAt,
                    expiresAt = expiresAt,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(IllegalStateException(classifyUploadError(e, "Failed to post story."), e))
        }
    }

    suspend fun postImageStory(
        caption: String,
        compressedImage: CompressedImageResult,
        rotationDeg: Int = 0,
        cropContain: Boolean = true,
        audience: String = "CONTACTS",
        onMediaPathReady: (String) -> Unit = {},
        onStoryCreated: (StoryItem) -> Unit = {},
    ): Result<Unit> {
        var path = "stories"
        return try {
            val uid = requireUserId()
            ensureNotBanned(uid)
            val storyRef = db.collection("stories").document()
            path = storyRef.path
            val cloudUrl = ImageCompressor.uploadToCloudinaryIfConfigured(compressedImage).getOrNull()
            var imageUrl = ""
            var mediaDocPath = ""
            if (!cloudUrl.isNullOrBlank()) {
                imageUrl = cloudUrl
            } else {
                mediaDocPath = "stories/${storyRef.id}/media/image"
                db.document(mediaDocPath).set(
                    mapOf(
                        "ownerId" to uid,
                        "mimeType" to compressedImage.mimeType,
                        "base64Data" to compressedImage.base64,
                        "byteSize" to compressedImage.bytes.size.toLong(),
                        "mediaVersion" to 1L,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                onMediaPathReady(mediaDocPath)
            }
            val safeRotation = ((rotationDeg % 360) + 360) % 360
            val safeAudience = if (audience == "CLOSE_FRIENDS") "CLOSE_FRIENDS" else "CONTACTS"
            val nowMs = System.currentTimeMillis()
            val createdAt = Timestamp(Date(nowMs))
            val expiresAt = Timestamp(Date(nowMs + STORY_DURATION_MS))
            val cleanCaption = caption.trim().take(300)
            storyRef.set(
                buildMap<String, Any> {
                    put("authorId", uid)
                    put("storyType", "IMAGE")
                    put("text", cleanCaption)
                    if (imageUrl.isNotEmpty()) put("imageUrl", imageUrl)
                    if (mediaDocPath.isNotEmpty()) put("mediaDocPath", mediaDocPath)
                    put("mediaVersion", 1L)
                    put("rotationDeg", safeRotation.coerceIn(0, 270).toLong())
                    put("cropContain", cropContain)
                    put("audience", safeAudience)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("expiresAt", expiresAt)
                }
            ).await()
            onStoryCreated(
                StoryItem(
                    id = storyRef.id,
                    authorId = uid,
                    storyType = "IMAGE",
                    text = cleanCaption,
                    imageUrl = imageUrl,
                    mediaDocPath = mediaDocPath,
                    mediaVersion = 1L,
                    rotationDeg = safeRotation.coerceIn(0, 270).toLong(),
                    cropContain = cropContain,
                    audience = safeAudience,
                    createdAt = createdAt,
                    expiresAt = expiresAt,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(IllegalStateException(classifyUploadError(e, "Failed to upload story photo."), e))
        }
    }

    suspend fun postVideoStory(
        caption: String,
        video: PreparedVideoResult,
        rotationDeg: Int = 0,
        cropContain: Boolean = true,
        audience: String = "CONTACTS",
        onProgress: (String) -> Unit = {},
        onMediaPathReady: (String) -> Unit = {},
        onStoryCreated: (StoryItem) -> Unit = {},
    ): Result<Unit> {
        var path = "stories"
        return try {
            val uid = requireUserId()
            ensureNotBanned(uid)
            val storyRef = db.collection("stories").document()
            path = storyRef.path

            val cloudUrl = ImageCompressor.uploadVideoToCloudinaryIfConfigured(video).getOrNull()
            var imageUrl = ""
            var mediaDocPath = ""
            if (!cloudUrl.isNullOrBlank()) {
                imageUrl = cloudUrl
            } else {
                val chunks = video.chunks
                if (chunks.isEmpty()) {
                    throw IllegalStateException("Selected video file is empty.")
                }
                if (chunks.size == 1) {
                    onProgress("Uploading video…")
                    val only = chunks.first()
                    mediaDocPath = "stories/${storyRef.id}/media/video"
                    db.document(mediaDocPath).set(
                        mapOf(
                            "ownerId" to uid,
                            "mimeType" to video.mimeType,
                            "base64Data" to only.base64,
                            "byteSize" to only.rawByteSize.toLong(),
                            "mediaVersion" to 1L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                } else {
                    val basePath = "stories/${storyRef.id}/media/video"
                    val total = chunks.size
                    var completed = 0
                    onProgress("Uploading video… 0/$total")
                    val indexedChunks = chunks.withIndex().toList()
                    for (batch in indexedChunks.chunked(4)) {
                        coroutineScope {
                            batch.map { (idx, chunk) ->
                                async {
                                    db.document("${basePath}_$idx").set(
                                        mapOf(
                                            "ownerId" to uid,
                                            "mimeType" to video.mimeType,
                                            "base64Data" to chunk.base64,
                                            "byteSize" to chunk.rawByteSize.toLong(),
                                            "mediaVersion" to 1L,
                                            "updatedAt" to FieldValue.serverTimestamp(),
                                        )
                                    ).await()
                                }
                            }.awaitAll()
                        }
                        completed += batch.size
                        onProgress("Uploading video… $completed/$total")
                    }
                    mediaDocPath = "${basePath}${CHUNKED_MEDIA_MARKER}$total"
                }
                onMediaPathReady(mediaDocPath)
            }

            val safeRotation = ((rotationDeg % 360) + 360) % 360
            val safeAudience = if (audience == "CLOSE_FRIENDS") "CLOSE_FRIENDS" else "CONTACTS"
            val nowMs = System.currentTimeMillis()
            val createdAt = Timestamp(Date(nowMs))
            val expiresAt = Timestamp(Date(nowMs + STORY_DURATION_MS))
            val cleanCaption = caption.trim().take(300)
            storyRef.set(
                buildMap<String, Any> {
                    put("authorId", uid)
                    put("storyType", "VIDEO")
                    put("text", cleanCaption)
                    if (imageUrl.isNotEmpty()) put("imageUrl", imageUrl)
                    if (mediaDocPath.isNotEmpty()) put("mediaDocPath", mediaDocPath)
                    put("mediaVersion", 1L)
                    put("rotationDeg", safeRotation.coerceIn(0, 270).toLong())
                    put("cropContain", cropContain)
                    put("audience", safeAudience)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("expiresAt", expiresAt)
                }
            ).await()
            onStoryCreated(
                StoryItem(
                    id = storyRef.id,
                    authorId = uid,
                    storyType = "VIDEO",
                    text = cleanCaption,
                    imageUrl = imageUrl,
                    mediaDocPath = mediaDocPath,
                    mediaVersion = 1L,
                    rotationDeg = safeRotation.coerceIn(0, 270).toLong(),
                    cropContain = cropContain,
                    audience = safeAudience,
                    createdAt = createdAt,
                    expiresAt = expiresAt,
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(IllegalStateException(classifyUploadError(e, "Failed to post video story."), e))
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("stories").document(storyId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "stories/$storyId")
            Result.failure(e)
        }
    }

    // --- Global Banner, Announcements & Admin Panel ---
    fun observeBanner(): Flow<AppBanner?> =
        db.collection("config").document("app_banner")
            .snapshots()
            .map { it.toObject(AppBanner::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val uid = auth.currentUser?.uid ?: throw error
                logStreamError(uid, error, OperationType.GET, "config/app_banner")
                throw error
            }

    fun observeAnnouncements(): Flow<List<Announcement>> =
        db.collection("announcements")
            .snapshots()
            .map { snap ->
                snap.toObjects(Announcement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val uid = auth.currentUser?.uid ?: throw error
                logStreamError(uid, error, OperationType.LIST, "announcements")
                throw error
            }

    fun observeAdminInbox(): Flow<List<AdminReport>> =
        db.collection("admin_inbox")
            .snapshots()
            .map { snap ->
                snap.toObjects(AdminReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val uid = auth.currentUser?.uid ?: throw error
                logStreamError(uid, error, OperationType.LIST, "admin_inbox")
                throw error
            }

    fun observeUserReportSummaries(): Flow<List<UserReportSummary>> =
        db.collection("user_reports")
            .snapshots()
            .map { snap ->
                snap.toObjects(UserReportSummary::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.uniqueReportCount }
            }
            .catch { error ->
                val uid = auth.currentUser?.uid ?: throw error
                logStreamError(uid, error, OperationType.LIST, "user_reports")
                throw error
            }

    suspend fun updateBanner(
        title: String,
        subtitle: String,
        active: Boolean,
        imageUrlInput: String,
        compressedImage: CompressedImageResult?,
    ): Result<Unit> {
        var path = "config/app_banner"
        return try {
            val uid = requireUserId()
            val bannerRef = db.document(path)
            val existingSnap = bannerRef.get().await()
            val nextVersion = (existingSnap.getLong("mediaVersion") ?: 0L) + 1L

            var finalImageUrl = imageUrlInput.trim().take(600)
            var finalMediaDocPath = existingSnap.getString("mediaDocPath").orEmpty()

            if (compressedImage != null) {
                val cloudUrl = ImageCompressor.uploadToCloudinaryIfConfigured(compressedImage).getOrNull()
                if (!cloudUrl.isNullOrBlank()) {
                    finalImageUrl = cloudUrl
                    finalMediaDocPath = ""
                } else {
                    val mediaPath = "config/app_banner_media"
                    path = mediaPath
                    db.document(mediaPath).set(
                        mapOf(
                            "ownerId" to uid,
                            "mimeType" to compressedImage.mimeType,
                            "base64Data" to compressedImage.base64,
                            "byteSize" to compressedImage.bytes.size.toLong(),
                            "mediaVersion" to nextVersion,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                    finalMediaDocPath = mediaPath
                    finalImageUrl = ""
                }
            } else if (finalImageUrl.isNotEmpty()) {
                finalMediaDocPath = ""
            }

            path = "config/app_banner"
            bannerRef.set(
                mapOf(
                    "title" to title.trim().take(100),
                    "subtitle" to subtitle.trim().take(180),
                    "imageUrl" to finalImageUrl,
                    "mediaDocPath" to finalMediaDocPath,
                    "mediaVersion" to nextVersion,
                    "active" to active,
                    "updatedBy" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishAnnouncement(title: String, body: String, priority: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("announcements").document().set(
                mapOf(
                    "title" to title.trim().take(120),
                    "body" to body.trim().take(1000),
                    "priority" to if (priority == "IMPORTANT") "IMPORTANT" else "NORMAL",
                    "authorUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "announcements")
            Result.failure(e)
        }
    }

    suspend fun deleteAnnouncement(id: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("announcements").document(id).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "announcements/$id")
            Result.failure(e)
        }
    }

    suspend fun setUserBanned(targetUid: String, banned: Boolean, reason: String = ""): Result<Unit> {
        return try {
            requireUserId()
            if (banned) {
                val targetSnap = db.collection("users").document(targetUid).get().await()
                if (isProtectedReportTarget(targetSnap.getString("email"), targetSnap.getString("role"))) {
                    return Result.failure(
                        IllegalStateException("This account is protected and cannot be banned.")
                    )
                }
            }
            val cleanReason = if (banned) reason.trim().take(300) else ""
            db.collection("users").document(targetUid).update(
                mapOf(
                    "isBanned" to banned,
                    "banReason" to cleanReason,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (!banned) {
                runCatching {
                    val reportRef = db.collection("user_reports").document(targetUid)
                    if (reportRef.get().await().exists()) {
                        reportRef.update(
                            mapOf(
                                "status" to "active",
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun setUserVerified(targetUid: String, verified: Boolean): Result<Unit> {
        return try {
            requireUserId()
            db.collection("users").document(targetUid).update(
                mapOf("verified" to verified, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            if (verified) {
                resetUserReports(targetUid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUid")
            Result.failure(e)
        }
    }

    suspend fun resetUserReports(targetUid: String): Result<Unit> {
        return try {
            requireUserId()
            val reportRef = db.collection("user_reports").document(targetUid)
            if (reportRef.get().await().exists()) {
                reportRef.update(
                    mapOf(
                        "uniqueReportCount" to 0L,
                        "reporterUids" to emptyList<String>(),
                        "status" to "active",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class ReportSubmissionResult(
        val duplicateReporter: Boolean = false,
        val autoBanned: Boolean = false,
        val uniqueReportCount: Int = 0,
        val autoBanThreshold: Int = 0,
    )

    suspend fun submitReport(
        category: String,
        subject: String,
        details: String,
        targetUid: String = "",
    ): Result<ReportSubmissionResult> {
        return try {
            val uid = requireUserId()
            val email = auth.currentUser?.email.orEmpty().take(120)
            val cleanCategory = category.take(20)
            val cleanSubject = subject.trim().take(120).ifBlank { "Account report" }
            val cleanDetails = details.trim().take(1000).ifBlank { "Reported by user" }
            val cleanTarget = targetUid.trim().take(128)

            // Double protection: never allow reports, counters, or auto-ban on protected moderator/admin accounts
            if (cleanCategory.equals("REPORT", ignoreCase = true) && cleanTarget.isNotBlank()) {
                val preCheckSnap = db.collection("users").document(cleanTarget).get().await()
                val preEmail = preCheckSnap.getString("email").orEmpty()
                val preRole = preCheckSnap.getString("role").orEmpty()
                if (isProtectedReportTarget(preEmail, preRole)) {
                    return Result.failure(
                        IllegalStateException("This account is protected and cannot be reported or auto-banned.")
                    )
                }
            }

            // Always record full moderation audit entry in admin_inbox
            db.collection("admin_inbox").document().set(
                buildMap<String, Any> {
                    put("reporterUid", uid)
                    put("reporterEmail", email)
                    put("category", cleanCategory)
                    put("subject", cleanSubject)
                    put("details", cleanDetails)
                    if (cleanTarget.isNotBlank()) put("targetUid", cleanTarget)
                    put("resolved", false)
                    put("createdAt", FieldValue.serverTimestamp())
                }
            ).await()

            var outcome = ReportSubmissionResult()
            if (cleanCategory.equals("REPORT", ignoreCase = true) && cleanTarget.isNotBlank() && cleanTarget != uid) {
                val reportSummaryRef = db.collection("user_reports").document(cleanTarget)
                val reporterDocRef = reportSummaryRef.collection("reporters").document(uid)
                val targetUserRef = db.collection("users").document(cleanTarget)
                val reasonSummary = "$cleanSubject: $cleanDetails".trim().take(200)

                outcome = db.runTransaction { tx ->
                    // All reads first (Firestore transaction requirement)
                    val reporterSnap = tx.get(reporterDocRef)
                    val summarySnap = tx.get(reportSummaryRef)
                    val targetUserSnap = tx.get(targetUserRef)

                    val txTargetEmail = targetUserSnap.getString("email").orEmpty()
                    val txTargetRole = targetUserSnap.getString("role").orEmpty()
                    if (isProtectedReportTarget(txTargetEmail, txTargetRole)) {
                        return@runTransaction ReportSubmissionResult()
                    }

                    if (reporterSnap.exists()) {
                        val existingCount = (summarySnap.getLong("uniqueReportCount") ?: 0L).toInt()
                        val existingThreshold = (summarySnap.getLong("autoBanThreshold")
                            ?: computeAutoBanThreshold(cleanTarget).toLong()).toInt()
                            .coerceIn(MIN_AUTO_BAN_REPORTS, MAX_AUTO_BAN_REPORTS)
                        return@runTransaction ReportSubmissionResult(
                            duplicateReporter = true,
                            autoBanned = summarySnap.getString("status") == "banned",
                            uniqueReportCount = existingCount,
                            autoBanThreshold = existingThreshold,
                        )
                    }

                    val existingUids = (summarySnap.get("reporterUids") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.isNotBlank() }
                        ?.distinct()
                        .orEmpty()
                    val existingReasons = (summarySnap.get("reasons") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    val threshold = if (summarySnap.exists()) {
                        (summarySnap.getLong("autoBanThreshold") ?: computeAutoBanThreshold(cleanTarget).toLong())
                            .toInt()
                            .coerceIn(MIN_AUTO_BAN_REPORTS, MAX_AUTO_BAN_REPORTS)
                    } else {
                        computeAutoBanThreshold(cleanTarget)
                    }

                    val updatedUids = (existingUids + uid).distinct().takeLast(50)
                    val newUniqueCount = if (summarySnap.exists()) {
                        maxOf(
                            ((summarySnap.getLong("uniqueReportCount") ?: 0L).toInt()) + 1,
                            updatedUids.size,
                        )
                    } else {
                        1
                    }
                    val updatedReasons = (existingReasons + reasonSummary).takeLast(50)
                    val shouldBan = shouldAutoBanAccount(newUniqueCount, threshold)
                    val targetIsAdmin = isProtectedReportTarget(txTargetEmail, txTargetRole)
                    val targetAlreadyBanned = targetUserSnap.getBoolean("isBanned") == true

                    tx.set(
                        reporterDocRef,
                        mapOf(
                            "reporterUid" to uid,
                            "reporterEmail" to email,
                            "targetUid" to cleanTarget,
                            "reason" to reasonSummary,
                            "subject" to cleanSubject,
                            "details" to cleanDetails,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    )

                    val summaryData = buildMap<String, Any> {
                        put("targetUid", cleanTarget)
                        put("uniqueReportCount", newUniqueCount.toLong())
                        put("reporterUids", updatedUids)
                        put("autoBanThreshold", threshold.toLong())
                        put("reasons", updatedReasons)
                        put("status", if (shouldBan) "banned" else "active")
                        if (shouldBan && summarySnap.get("autoBannedAt") == null) {
                            put("autoBannedAt", FieldValue.serverTimestamp())
                        }
                        put("lastReportedAt", FieldValue.serverTimestamp())
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    if (summarySnap.exists()) {
                        tx.update(
                            reportSummaryRef,
                            summaryData.filterKeys { it != "targetUid" && it != "autoBanThreshold" }
                        )
                    } else {
                        tx.set(reportSummaryRef, summaryData)
                    }

                    var triggeredAutoBan = false
                    if (shouldBan && !targetIsAdmin && targetUserSnap.exists() && !targetAlreadyBanned) {
                        tx.update(
                            targetUserRef,
                            mapOf(
                                "isBanned" to true,
                                "banReason" to AUTO_BAN_REASON,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                        triggeredAutoBan = true
                    }

                    ReportSubmissionResult(
                        duplicateReporter = false,
                        autoBanned = triggeredAutoBan || (shouldBan && targetAlreadyBanned),
                        uniqueReportCount = newUniqueCount,
                        autoBanThreshold = threshold,
                    )
                }.await()
            }

            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "admin_inbox")
            Result.failure(e)
        }
    }

    suspend fun markReportResolved(reportId: String, resolved: Boolean): Result<Unit> {
        return try {
            requireUserId()
            db.collection("admin_inbox").document(reportId).update(mapOf("resolved" to resolved)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "admin_inbox/$reportId")
            Result.failure(e)
        }
    }

    private fun logStreamError(uid: String, error: Throwable, op: OperationType, path: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: (error as? Exception)
        if (root != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(root, op, path)
        }
    }
}
