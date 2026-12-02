package com.example.csvc_umt.feature.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.csvc_umt.BookingActivity
import com.example.csvc_umt.R
import com.example.csvc_umt.core.session.Session
import com.example.csvc_umt.core.session.SessionStore

internal class InboxAlerts(context: Context, private val sessions: SessionStore) {
    private val context = context.applicationContext
    private val manager = this.context.getSystemService(NotificationManager::class.java)

    fun prepareChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.inbox_title), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    fun enabled(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)

    fun post(session: Session) {
        if (!sessions.isCurrent(session) || !session.isSignedIn) return
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        prepareChannel()
        if (!enabled()) return
        val intent = Intent(context, BookingActivity::class.java)
            .setAction(OPEN_INBOX)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_inbox)
            .setContentTitle(context.getString(R.string.inbox_title))
            .setContentText(context.getString(R.string.inbox_system_message))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Permission can change between checking it and posting.
        try {
            manager.notify(TAG, ID, notice)
        } catch (_: SecurityException) {
            cancel()
        }
    }

    fun cancel() = manager.cancel(TAG, ID)

    companion object {
        const val OPEN_INBOX = "com.example.csvc_umt.OPEN_INBOX"
        const val CHANNEL = "booking_inbox"
        private const val TAG = "notification_inbox"
        private const val ID = 1
    }
}
