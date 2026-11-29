package com.example.ghichu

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
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object Reminders {
    const val CHANNEL = "reminders"

    private fun pending(ctx: Context, note: Note): PendingIntent = PendingIntent.getBroadcast(
        ctx, note.id.toInt(),
        Intent(ctx, ReminderReceiver::class.java)
            .putExtra("id", note.id).putExtra("title", note.title).putExtra("text", note.plainText()),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(ctx: Context, note: Note) {
        if (note.reminderAt <= System.currentTimeMillis()) return
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        // Báo thức không chính xác tuyệt đối (có thể lệch vài phút) nhưng không cần quyền đặc biệt.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, note.reminderAt, pending(ctx, note))
    }

    fun cancel(ctx: Context, id: Long) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(ctx, Note(id = id)))
    }

    fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, ctx.getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val id = intent.getLongExtra("id", 0)
                // Trang thuộc sổ đã khóa: không hiện tiêu đề / nội dung trong thông báo.
                val locked = try { AppDatabase.get(ctx).noteDao().isLocked(id) } catch (e: Exception) { true }
                Reminders.ensureChannel(ctx)
                val title = if (locked) ctx.getString(R.string.app_name)
                else intent.getStringExtra("title").orEmpty().ifBlank { ctx.getString(R.string.app_name) }
                val text = if (locked) ctx.getString(R.string.locked_reminder) else intent.getStringExtra("text").orEmpty()
                val open = PendingIntent.getActivity(
                    ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
                val n = NotificationCompat.Builder(ctx, Reminders.CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                NotificationManagerCompat.from(ctx).notify(id.toInt(), n)
            } finally { result.finish() }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                AppDatabase.get(ctx).noteDao().upcoming(System.currentTimeMillis())
                    .forEach { Reminders.schedule(ctx, it) }
            } finally { result.finish() }
        }
    }
}
