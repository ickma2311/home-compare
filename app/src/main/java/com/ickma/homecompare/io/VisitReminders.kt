package com.ickma.homecompare.io

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.ickma.homecompare.R
import com.ickma.homecompare.data.Format
import com.ickma.homecompare.data.Home
import com.ickma.homecompare.data.HomeRepository
import com.ickma.homecompare.platform.LaunchActivity

/**
 * Local reminders for planned visits. Uses alarms that also fire in Doze (within about 10 minutes
 * there), so no exact-alarm permission is needed. Alarms are set again at boot and at each app start.
 */
object VisitReminders {
    private const val TAG = "HomeCompare/Remind"
    const val CHANNEL_ID = "visits"
    const val EXTRA_HOME_ID = "home_id"

    fun reminderTime(home: Home): Long? {
        val v = home.visit ?: return null
        val minutes = v.reminderMinutesBefore ?: return null
        return v.atMillis - minutes * 60_000L
    }

    fun sync(context: Context, home: Home) {
        val at = reminderTime(home)
        val now = System.currentTimeMillis()
        // A reminder that is due but not yet delivered (Doze can delay it) stays as it is.
        if (at != null && at <= now && (home.visit?.atMillis ?: 0L) > now) return
        cancel(context, home.id)
        if (at == null || at <= now) return
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context, home.id))
        Log.i(TAG, "Reminder set for ${home.id} at $at")
    }

    fun cancel(context: Context, homeId: String) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, homeId))
    }

    fun syncAll(context: Context) = HomeRepository.data.value.homes.forEach { sync(context, it) }

    /** True when the visit has a reminder whose time is already past, so no reminder will come. */
    fun reminderTooLate(home: Home, now: Long = System.currentTimeMillis()): Boolean {
        val at = reminderTime(home) ?: return false
        return at <= now
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    private fun pending(context: Context, homeId: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            homeId.hashCode(),
            Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_HOME_ID, homeId).setAction("visit:$homeId"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Visit reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }

    fun notify(context: Context, homeId: String) {
        val home = HomeRepository.data.value.home(homeId) ?: return
        val visit = home.visit ?: return
        if (visit.atMillis < System.currentTimeMillis()) return // The visit is over.
        if (!canNotify(context)) return
        ensureChannel(context)
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, LaunchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val text =
            buildString {
                append(Format.dateTime(visit.atMillis))
                if (home.address.isNotBlank()) append(" · ").append(home.address)
                if (visit.contactName.isNotBlank()) append(" · ").append(visit.contactName)
            }
        val n =
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Visit: ${home.title}")
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        context.getSystemService(NotificationManager::class.java)?.notify(homeId.hashCode(), n)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(VisitReminders.EXTRA_HOME_ID) ?: return
        VisitReminders.notify(context, id)
    }
}

/** Alarms are lost at restart. Set them again after boot. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // Alarms are lost at restart. Setting them is fast, so do it here before the receiver returns.
        VisitReminders.syncAll(context)
    }
}
