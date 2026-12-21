package com.example.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/**
 * Single-source-of-truth live cache of UserProfile documents backed by Firestore snapshot listeners.
 * Ensures displayName, @username, and avatar updates on Phone A appear instantly everywhere on Phone B.
 */
class UserProfileCache(private val db: FirebaseFirestore) {
    private val _profiles = MutableStateFlow<Map<String, UserProfile>>(emptyMap())
    val profiles: StateFlow<Map<String, UserProfile>> = _profiles.asStateFlow()

    private val _isSynced = MutableStateFlow(false)
    val isSynced: StateFlow<Boolean> = _isSynced.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    private val listeners = mutableMapOf<String, ListenerRegistration>()
    private val optimisticVersions = mutableMapOf<String, Long>()
    private var directoryListener: ListenerRegistration? = null

    private fun resolveProfileVersionLock(key: String, resolved: UserProfile): UserProfile {
        val local = _profiles.value[key]
        val optimisticVer = optimisticVersions[key]
        return if (local != null && optimisticVer != null && resolved.profileVersion < optimisticVer) {
            local
        } else {
            if (optimisticVer != null && resolved.profileVersion >= optimisticVer) {
                optimisticVersions.remove(key)
            }
            resolved
        }
    }

    fun observeAllUsers(forceRestart: Boolean = false) {
        if (directoryListener != null && !forceRestart) return
        directoryListener?.remove()
        directoryListener = db.collection("users")
            .limit(500)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _isSynced.value = false
                    _syncError.value = extractFirestoreMessage(error, "Unable to sync user directory.")
                    handleFirestoreError(error, OperationType.LIST, "users")
                    directoryListener?.remove()
                    directoryListener = null
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val existingMap = _profiles.value
                    val map = mutableMapOf<String, UserProfile>()
                    snapshot.documents.forEach { doc ->
                        val prof = runCatching {
                            doc.toObject(
                                UserProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                            )
                        }.getOrNull()
                        if (prof != null) {
                            val resolved = if (prof.uid.isBlank()) prof.copy(uid = doc.id) else prof
                            val key = resolved.resolvedUid
                            map[key] = resolveProfileVersionLock(key, resolved)
                        }
                    }
                    // Keep any individually watched profiles that might be beyond the cap
                    existingMap.forEach { (uid, existing) ->
                        if (uid !in map && listeners.containsKey(uid)) {
                            map[uid] = existing
                        }
                    }
                    _profiles.value = map
                    _isSynced.value = true
                    _syncError.value = null
                }
            }
    }

    fun ensureListening(uid: String) {
        if (uid.isBlank() || listeners.containsKey(uid)) return
        val reg = db.collection("users").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, "users/$uid")
                    listeners.remove(uid)?.remove()
                    return@addSnapshotListener
                }
                val prof = snapshot?.let {
                    runCatching {
                        it.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    }.getOrNull()
                } ?: return@addSnapshotListener
                val resolved = if (prof.uid.isBlank()) prof.copy(uid = snapshot.id) else prof
                val key = resolved.resolvedUid
                val next = resolveProfileVersionLock(key, resolved)
                _profiles.value = _profiles.value + (key to next)
            }
        listeners[uid] = reg
    }

    suspend fun refreshUser(uid: String): UserProfile? {
        if (uid.isBlank()) return null
        ensureListening(uid)
        return try {
            val snap = withTimeout(4_000L) {
                try {
                    db.collection("users").document(uid).get(Source.SERVER).await()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    db.collection("users").document(uid).get(Source.DEFAULT).await()
                }
            }
            val prof = snap.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )?.let { if (it.uid.isBlank()) it.copy(uid = snap.id) else it }
            if (prof != null) {
                put(prof)
            }
            prof
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _profiles.value[uid]
        }
    }

    fun putOptimistic(profile: UserProfile) {
        val uid = profile.resolvedUid
        if (uid.isBlank()) return
        optimisticVersions[uid] = profile.profileVersion
        _profiles.value = _profiles.value + (uid to profile)
        ensureListening(uid)
    }

    fun put(profile: UserProfile) {
        val uid = profile.resolvedUid
        if (uid.isBlank()) return
        val next = resolveProfileVersionLock(uid, profile)
        _profiles.value = _profiles.value + (uid to next)
        ensureListening(uid)
    }

    fun get(uid: String): UserProfile? = _profiles.value[uid]

    fun clear() {
        directoryListener?.remove()
        directoryListener = null
        listeners.values.forEach { it.remove() }
        listeners.clear()
        optimisticVersions.clear()
        _profiles.value = emptyMap()
        _isSynced.value = false
        _syncError.value = null
    }
}

