package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

fun isPermissionDeniedError(error: Throwable): Boolean {
    val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
        return true
    }
    val raw = firestoreError?.message ?: error.message ?: error.localizedMessage ?: return false
    return raw.contains("PERMISSION_DENIED", ignoreCase = true) ||
        raw.contains("insufficient permissions", ignoreCase = true) ||
        raw.contains("do not have permission", ignoreCase = true)
}

fun extractFirestoreMessage(error: Throwable, fallback: String): String {
    if (isPermissionDeniedError(error)) {
        return fallback.ifBlank { "Unable to sync right now. Please try again." }
    }
    val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError?.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
        return "Network unavailable. Changes will sync when back online."
    }
    val raw = firestoreError?.message ?: error.localizedMessage ?: return fallback
    return when {
        raw.contains("Quota exceeded", ignoreCase = true) ->
            "Daily Firestore quota reached. Please try again tomorrow."
        raw.contains("UNAVAILABLE", ignoreCase = true) ->
            "Network unavailable. Changes will sync when back online."
        else -> raw
    }
}

