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

    /** 待办到点后再过这么久才算逾期，到点那几分钟仍按“今天”显示 */
    const val OVERDUE_GRACE_MS = 5 * 60_000L

    /** 未完成且过了提醒时间 5 分钟以上 */
    fun overdue(dueAt: Long, now: Long = System.currentTimeMillis()) =
        dueAt > 0 && dueAt + OVERDUE_GRACE_MS < now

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
        runCatching {
            when {
                // 笔记和待办都用闹钟级别（setAlarmClock）：系统把它当成用户闹钟，进程被划掉、打盹模式下都照常唤醒，
                // 也是各家 ROM 清后台时最不会被一并清掉的一类
                exact -> am.setAlarmClock(AlarmManager.AlarmClockInfo(at, openApp(ctx, kind, id)), pi)
                else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }.onFailure { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
    }

    private fun openApp(ctx: Context, kind: String, id: String): PendingIntent =
        PendingIntent.getActivity(
            ctx,
            ("open" + kind + id).hashCode(),
            Intent(ctx, MainActivity::class.java)
                .setAction(Intent.ACTION_VIEW)
                .putExtra("open_kind", kind)
                .putExtra("open_id", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * 后台是否已放行：免除电池优化；在 vivo、OPPO、小米、华为这类划掉后台会连同闹钟一起清掉的系统上，
     * 还要去厂商的后台耗电 / 自启动管理里放行过一次。
     */
    fun unrestricted(ctx: Context): Boolean =
        batteryExempt(ctx) && (vendorPages(ctx).isEmpty() || MiaojiApp.instance.prefs.vendorBgVisited)

    private fun batteryExempt(ctx: Context): Boolean =
        ctx.getSystemService(android.os.PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

    /** 解除后台限制：先申请免除电池优化；已免除后打开厂商的后台管理页 */
    fun askUnrestricted(ctx: Context) {
        if (!batteryExempt(ctx)) {
            val ok =
                runCatching {
                        ctx.startActivity(
                            Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                .setData(android.net.Uri.parse("package:" + ctx.packageName))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                    .isSuccess
            if (ok) return
        }
        for (i in vendorPages(ctx)) {
            if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) {
                MiaojiApp.instance.prefs.vendorBgVisited = true
                return
            }
        }
        runCatching {
            ctx.startActivity(
                Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    // 各家后台耗电 / 自启动管理页，按机型挑出本机确实存在的
    private fun vendorPages(ctx: Context): List<Intent> {
        val m = Build.MANUFACTURER.lowercase()
        fun c(pkg: String, cls: String) = Intent().setComponent(android.content.ComponentName(pkg, cls))
        val all =
            when {
                m.contains("vivo") || m.contains("iqoo") ->
                    listOf(
                        c("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                        c("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
                        c("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
                        c("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity"),
                    )
                m.contains("oppo") || m.contains("realme") || m.contains("oneplus") ->
                    listOf(
                        c("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                        c("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                        c("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
                    )
                m.contains("xiaomi") || m.contains("redmi") ->
                    listOf(c("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
                m.contains("huawei") || m.contains("honor") ->
                    listOf(
                        c("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                        c("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    )
                m.contains("meizu") -> listOf(c("com.meizu.safe", "com.meizu.safe.permission.SmartBGActivity"))
                else -> emptyList()
            }
        return all.filter { i ->
            runCatching { ctx.packageManager.resolveActivity(i, 0) != null }.getOrDefault(false)
        }
    }

    /** 进程被清掉期间错过的提醒（一天以内）：下次启动时补发一次 */
    fun catchUp(ctx: Context, store: Store) {
        val now = System.currentTimeMillis()
        val prefs = MiaojiApp.instance.prefs
        // 第一次启用补发：之前的提醒都已按老办法发过，只记下来不补
        val seeding = !prefs.remindedSeeded
        val sent = prefs.remindedKeys
        val keep = sent.filter { k -> k.substringAfterLast('@').toLongOrNull()?.let { now - it < CatchUpWindow * 2 } == true }.toMutableSet()
        store.todos.value
            .filter { !it.done && it.dueAt in (now - CatchUpWindow)..now }
            .forEach { t ->
                val key = "todo:${t.id}@${t.dueAt}"
                if (key !in sent) {
                    if (!seeding) show(ctx, "todo", t.id, "待办提醒", t.text)
                    keep += key
                }
            }
        store.notes.value
            .filter { it.trashedAt == 0L && it.remindAt in (now - CatchUpWindow)..now }
            .forEach { n ->
                val key = "note:${n.id}@${n.remindAt}"
                if (key !in sent) {
                    if (!seeding) show(ctx, "note", n.id, noteTitle(n), noteText(n))
                    keep += key
                }
            }
        prefs.remindedKeys = keep
    }

    fun noteTitle(n: Note) = n.title.ifBlank { "笔记提醒" }

    fun noteText(n: Note) = n.plain.take(200).ifBlank { "打开查看笔记" }

    /** 提醒送达还缺哪一项：通知被关、不能设准点闹钟、后台受限；都满足时为空 */
    enum class Gate { Notify, Exact, Background }

    fun gate(ctx: Context): Gate? {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return when {
            !canNotify(ctx) || !NotificationManagerCompat.from(ctx).areNotificationsEnabled() -> Gate.Notify
            Build.VERSION.SDK_INT >= 31 && am?.canScheduleExactAlarms() == false -> Gate.Exact
            !unrestricted(ctx) -> Gate.Background
            else -> null
        }
    }

    /** 打开补上这一项的系统页面 */
    fun fix(ctx: Context, g: Gate) {
        when (g) {
            Gate.Notify ->
                runCatching {
                    ctx.startActivity(
                        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            Gate.Exact ->
                runCatching {
                    ctx.startActivity(
                        Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                            .setData(android.net.Uri.parse("package:" + ctx.packageName))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            Gate.Background -> askUnrestricted(ctx)
        }
    }

    /** 记下已经按时送达的提醒，补发时跳过 */
    fun markSent(kind: String, id: String, at: Long) {
        val prefs = MiaojiApp.instance.prefs
        prefs.remindedKeys = prefs.remindedKeys + "$kind:$id@$at"
    }

    private const val CatchUpWindow = 24 * 3600_000L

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
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            "android.intent.action.TIME_SET",
            "android.intent.action.TIMEZONE_CHANGED" -> {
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
                        Reminders.show(ctx, kind, id, Reminders.noteTitle(it), Reminders.noteText(it))
                        Reminders.markSent(kind, id, it.remindAt)
                    }
            } else {
                app.store.todos.value
                    .firstOrNull { it.id == id && !it.done }
                    ?.let {
                        Reminders.show(ctx, kind, id, "待办提醒", it.text)
                        Reminders.markSent(kind, id, it.dueAt)
                    }
            }
            r.finish()
        }
    }
}
