package com.tomato.miaoji.data

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.R
import com.tomato.miaoji.ui.MainActivity
import java.util.Calendar

const val ACTION_QUICK = "com.tomato.miaoji.QUICK"
private const val QUICK_CHANNEL = "quick"
private const val DAILY_CHANNEL = "daily"
private const val QUICK_ID = 0x51
private const val REVIEW_ID = 0x52
private const val KEY_TEXT = "text"

private fun flags(mutable: Boolean = false) =
    PendingIntent.FLAG_UPDATE_CURRENT or
        if (mutable && Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE
        else if (mutable) 0 else PendingIntent.FLAG_IMMUTABLE

fun openApp(ctx: Context, action: String, code: Int, extra: Intent.() -> Unit = {}): PendingIntent {
    val i =
        Intent(ctx, MainActivity::class.java)
            .setAction(action)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply(extra)
    return PendingIntent.getActivity(ctx, code, i, flags())
}

// 通知栏闪念：常驻通知，可直接在通知里输入并保存为笔记或待办
object QuickCapture {
    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(QUICK_CHANNEL, "闪念速记", NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(DAILY_CHANNEL, "每日回顾", NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.deleteNotificationChannel("focus")
    }

    private fun reply(
        ctx: Context,
        kind: String,
        label: String,
        code: Int,
    ): NotificationCompat.Action {
        val input = RemoteInput.Builder(KEY_TEXT).setLabel(label).build()
        val i = Intent(ctx, CaptureReceiver::class.java).setAction("miaoji.capture.$kind")
        val pi = PendingIntent.getBroadcast(ctx, code, i, flags(mutable = true))
        return NotificationCompat.Action.Builder(R.drawable.ic_stat_paw, label, pi)
            .addRemoteInput(input)
            .setAllowGeneratedReplies(false)
            .build()
    }

    fun show(ctx: Context, status: String? = null) {
        if (!Reminders.canNotify(ctx)) return
        val n =
            NotificationCompat.Builder(ctx, QUICK_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_paw)
                .setContentTitle(status ?: "记下此刻的想法")
                .setContentText("点“记一笔”直接输入，保存后无需打开应用")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(openApp(ctx, ACTION_QUICK, 41))
                .addAction(reply(ctx, "note", "记一笔", 42))
                .addAction(reply(ctx, "todo", "加待办", 43))
                .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(QUICK_ID, n) }
    }

    fun hide(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(QUICK_ID)

    fun sync(ctx: Context, on: Boolean) = if (on) show(ctx) else hide(ctx)
}

class CaptureReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as MiaojiApp
        val text =
            RemoteInput.getResultsFromIntent(intent)
                ?.getCharSequence(KEY_TEXT)
                ?.toString()
                ?.trim()
                .orEmpty()
        val r = goAsync()
        app.whenLoaded {
            val status =
                when {
                    text.isEmpty() -> "内容为空，没有保存"
                    intent.action == "miaoji.capture.todo" -> {
                        app.store.saveTodo(Todo(text = text.take(200)))
                        "已加入待办：${text.take(16)}"
                    }
                    else -> {
                        val title = text.lineSequence().first().take(24)
                        app.store.saveNote(
                            Note(
                                title = if (text.length > 24 || '\n' in text) "" else title,
                                body =
                                    if (text.length > 24 || '\n' in text) "$text\n\n#闪念" else "#闪念",
                            )
                        )
                        app.prefs.addWords(Blocks.wordCount(Note(body = text)))
                        app.prefs.touchDay()
                        "已保存：${title}"
                    }
                }
            app.log("通知栏速记：$status")
            QuickCapture.show(ctx, status)
            r.finish()
        }
    }
}

// 快速设置磁贴：下拉通知栏即可新建闪念
class QuickTile : TileService() {
    override fun onClick() {
        super.onClick()
        val i =
            Intent(this, MainActivity::class.java)
                .setAction(ACTION_QUICK)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34)
            startActivityAndCollapse(PendingIntent.getActivity(this, 44, i, flags()))
        else @Suppress("DEPRECATION") startActivityAndCollapse(i)
    }
}

// 每日回顾：每天固定时间推送一条“那年今日”或较早的笔记
object DailyReview {
    private fun pending(ctx: Context) =
        PendingIntent.getBroadcast(
            ctx,
            45,
            Intent(ctx, ReviewReceiver::class.java).setAction("miaoji.review"),
            flags(),
        )

    fun next(minutes: Int, now: Long = System.currentTimeMillis()): Long {
        val c =
            Calendar.getInstance().apply {
                timeInMillis = now
                set(Calendar.HOUR_OF_DAY, minutes / 60)
                set(Calendar.MINUTE, minutes % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        if (c.timeInMillis <= now) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    fun schedule(ctx: Context, on: Boolean, minutes: Int) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pending(ctx))
        if (on) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next(minutes), pending(ctx))
    }

    // 优先取往年或往月同一天的笔记，其次取一周以前的笔记，按日期稳定选取
    fun pick(notes: List<Note>, now: Long = System.currentTimeMillis()): Pair<String, Note>? {
        val live = notes.filter { it.trashedAt == 0L && !it.secret && !it.isEmpty }
        val day = OnThisDay.find(live, now)
        if (day.isNotEmpty()) return day.first().let { "那年今日：${it.first}" to it.second }
        val old = live.filter { now - it.updated > 7 * 86_400_000L }
        if (old.isEmpty()) return null
        return "回顾一条旧笔记" to old[((now / 86_400_000L) % old.size).toInt()]
    }
}

object OnThisDay {
    // 返回（“1 年前”/“3 个月前”, 笔记），同月同日或同日的往月
    fun find(notes: List<Note>, now: Long = System.currentTimeMillis()): List<Pair<String, Note>> {
        val today = Calendar.getInstance().apply { timeInMillis = now }
        return notes
            .filter { it.trashedAt == 0L && !it.secret && !it.isEmpty }
            .mapNotNull { n ->
                val c = Calendar.getInstance().apply { timeInMillis = n.created }
                if (c.get(Calendar.DAY_OF_MONTH) != today.get(Calendar.DAY_OF_MONTH))
                    return@mapNotNull null
                val months =
                    (today.get(Calendar.YEAR) - c.get(Calendar.YEAR)) * 12 +
                        today.get(Calendar.MONTH) - c.get(Calendar.MONTH)
                when {
                    months <= 0 -> null
                    months % 12 == 0 -> "${months / 12} 年前" to n
                    else -> "$months 个月前" to n
                }
            }
            .sortedByDescending { it.second.created }
    }
}

class ReviewReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val app = ctx.applicationContext as MiaojiApp
        val r = goAsync()
        app.whenLoaded {
            val s = app.prefs.settings.value
            DailyReview.schedule(ctx, s.dailyReview, s.reviewMinutes)
            if (s.dailyReview && Reminders.canNotify(ctx)) {
                DailyReview.pick(app.store.notes.value)?.let { (head, n) ->
                    val text = n.title.ifBlank { Markdown.strip(n.plain).take(30) }
                    val pi =
                        PendingIntent.getActivity(
                            ctx,
                            46,
                            Intent(ctx, MainActivity::class.java)
                                .setAction(Intent.ACTION_VIEW)
                                .putExtra("open_kind", "note")
                                .putExtra("open_id", n.id)
                                .addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                ),
                            flags(),
                        )
                    val notif =
                        NotificationCompat.Builder(ctx, DAILY_CHANNEL)
                            .setSmallIcon(R.drawable.ic_stat_paw)
                            .setContentTitle(head)
                            .setContentText(text)
                            .setStyle(
                                NotificationCompat.BigTextStyle()
                                    .bigText(text + "\n" + Markdown.strip(n.plain).take(120))
                            )
                            .setAutoCancel(true)
                            .setContentIntent(pi)
                            .build()
                    runCatching { NotificationManagerCompat.from(ctx).notify(REVIEW_ID, notif) }
                }
            }
            r.finish()
        }
    }
}
