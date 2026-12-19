package com.tomato.miaoji.data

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
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.R
import com.tomato.miaoji.ui.MainActivity

object Reminders {
    private const val CHANNEL = "reminders"

    fun channel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "笔记与待办提醒", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    private fun pending(ctx: Context, kind: String, id: String): PendingIntent {
        val i =
            Intent(ctx, ReminderReceiver::class.java)
                .putExtra("kind", kind)
                .putExtra("id", id)
                .setAction("miaoji.remind.$kind.$id")
        return PendingIntent.getBroadcast(
            ctx,
            (kind + id).hashCode(),
            i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun set(ctx: Context, kind: String, id: String, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx, kind, id)
        am.cancel(pi)
        if (at <= System.currentTimeMillis()) return
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    fun cancel(ctx: Context, kind: String, id: String) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx, kind, id))
    }

    fun restoreAll(ctx: Context, store: Store) {
        val now = System.currentTimeMillis()
        store.notes.value
            .filter { it.remindAt > now && it.trashedAt == 0L }
            .forEach { set(ctx, "note", it.id, it.remindAt) }
        store.todos.value
            .filter { it.dueAt > now && !it.done }
            .forEach { set(ctx, "todo", it.id, it.dueAt) }
    }

    fun canNotify(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, kind: String, id: String, title: String, text: String) {
        if (!canNotify(ctx)) return
        val open =
            Intent(ctx, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra("open_kind", kind)
                .putExtra("open_id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi =
            PendingIntent.getActivity(
                ctx,
                id.hashCode(),
                open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val n =
            NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_paw)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id.hashCode(), n) }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as MiaojiApp
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                val r = goAsync()
                app.whenLoaded {
                    Reminders.restoreAll(ctx, app.store)
                    val s = app.prefs.settings.value
                    QuickCapture.sync(ctx, s.quickCapture)
                    DailyReview.schedule(ctx, s.dailyReview, s.reviewMinutes)
                    r.finish()
                }
                return
            }
        }
        val kind = intent.getStringExtra("kind") ?: return
        val id = intent.getStringExtra("id") ?: return
        val r = goAsync()
        app.whenLoaded {
            if (kind == "note") {
                app.store
                    .note(id)
                    ?.takeIf { it.trashedAt == 0L }
                    ?.let {
                        Reminders.show(
                            ctx,
                            kind,
                            id,
                            it.title.ifBlank { "笔记提醒" },
                            it.plain.take(200).ifBlank { "打开查看笔记" },
                        )
                    }
            } else {
                app.store.todos.value
                    .firstOrNull { it.id == id && !it.done }
                    ?.let {
                        Reminders.show(ctx, kind, id, "待办提醒", it.text)
                    }
            }
            r.finish()
        }
    }
}
