package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object NeonNotifications {
    const val CHANNEL_MESSAGES = "neon_messages"
    const val CHANNEL_UPDATES = "neon_updates"
    const val CHANNEL_ADMIN = "neon_admin"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_MESSAGES, "Messages", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Real-time Neon Chat message notifications"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "Stories & Announcements", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "New stories and global announcements"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ADMIN, "Admin Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Reports and alerts for Neon Chat admin"
            }
        )
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNotification(
        context: Context,
        channelId: String,
        title: String,
        body: String,
        notificationId: Int,
        deepLinkRoute: String = "chats",
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("deep_link_route", deepLinkRoute)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notif)
        } catch (_: SecurityException) {
        }
    }

    fun getStableDeviceId(context: Context): String {
        val raw = try {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        } catch (_: Exception) {
            null
        }
        val cleaned = (raw ?: "android_device").replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return cleaned.take(64).ifBlank { "android_device" }
    }
}

class NeonFirebaseMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d("NeonFCM", "FCM token refreshed")
        val uid = Firebase.auth.currentUser?.uid ?: return
        val deviceId = NeonNotifications.getStableDeviceId(this)
        val db = try {
            FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        } catch (_: Exception) {
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                db.collection("users").document(uid)
                    .collection("devices").document(deviceId)
                    .set(
                        mapOf(
                            "uid" to uid,
                            "deviceId" to deviceId,
                            "fcmToken" to token,
                            "platform" to "android",
                            "appVersion" to "1.0",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, "users/$uid/devices/$deviceId")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: "Neon Chat"
        val body = message.notification?.body ?: message.data["body"] ?: "New update"
        val route = message.data["route"] ?: "chats"
        val channel = when (message.data["type"]) {
            "admin" -> NeonNotifications.CHANNEL_ADMIN
            "announcement", "story" -> NeonNotifications.CHANNEL_UPDATES
            else -> NeonNotifications.CHANNEL_MESSAGES
        }
        NeonNotifications.showNotification(
            context = this,
            channelId = channel,
            title = title,
            body = body,
            notificationId = (System.currentTimeMillis() % Int.MAX_VALUE).toInt(),
            deepLinkRoute = route,
        )
    }
}
