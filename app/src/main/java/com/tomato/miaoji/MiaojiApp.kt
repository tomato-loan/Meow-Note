package com.tomato.miaoji

import android.app.Application
import com.tomato.miaoji.data.Account
import com.tomato.miaoji.data.Api
import com.tomato.miaoji.data.Media
import com.tomato.miaoji.data.NoteShares
import com.tomato.miaoji.data.Prefs
import com.tomato.miaoji.data.QuickCapture
import com.tomato.miaoji.data.Reminders
import com.tomato.miaoji.data.Store
import com.tomato.miaoji.data.Sync
import com.tomato.miaoji.data.Updater
import com.tomato.miaoji.widget.NoteWidget
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MiaojiApp : Application() {
    lateinit var prefs: Prefs
    lateinit var store: Store
    lateinit var media: Media
    lateinit var wallpaper: com.tomato.miaoji.data.Wallpaper
    lateinit var api: Api
    lateinit var account: Account
    lateinit var sync: Sync
    lateinit var shares: NoteShares
    lateinit var feed: com.tomato.miaoji.data.Feed
    lateinit var updater: Updater
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val logs = ArrayDeque<String>()
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA)
    val crashFile by lazy { File(filesDir, "crash.txt") }
    val logFile by lazy { File(filesDir, "run.log") }

    override fun onCreate() {
        super.onCreate()
        instance = this
        installCrashLog()
        prefs = Prefs(this)
        store = Store(this) { prefs.settings.value.trashDays }
        media = Media(this)
        wallpaper = com.tomato.miaoji.data.Wallpaper(this, media)
        api = Api(base = { BuildConfig.API_BASE }, token = { prefs.token })
        updater = Updater(this)
        log(
            "启动 ${BuildConfig.VERSION_NAME}（${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}，Android ${android.os.Build.VERSION.RELEASE}）"
        )
        account = Account(prefs, api, cacheDir)
        sync = Sync(this, store, prefs, api, media, ::log)
        shares = NoteShares(this, store, prefs, api, sync, ::log)
        feed = com.tomato.miaoji.data.Feed(this, store, prefs, api, sync, media, ::log)
        Reminders.channel(this)
        // 每次启动（含被系统或用户划掉后被闹钟拉起）都把所有未来的提醒重新登记一遍，
        // 同步下来的待办、换机恢复的数据也会因此得到提醒；提醒没有开关，始终生效
        whenLoaded {
            Reminders.restoreAll(this, store)
            // 系统清后台时可能连同闹钟一起清掉：把这段时间错过的待办提醒补上
            Reminders.catchUp(this, store)
        }
        QuickCapture.channels(this)
        if (prefs.settings.value.quickCapture) QuickCapture.show(this)
        com.tomato.miaoji.quick.FloatBall.install(this)
        store.onChange = {
            sync.schedule()
            shares.schedulePush()
            feed.schedulePush()
            NoteWidget.refresh(this)
        }
        account.onSignedIn = {
            scope.launch {
                store.markAllDirty()
                prefs.cursor = 0
                sync.now()
            }
        }
        scope.launch {
            account.refresh()
            sync.schedule(800)
        }
        // 退出登录后清掉本机的分享缓存；登录后拉取我的分享，补推离线期间的改动
        scope.launch {
            account.user.collect { u ->
                if (u == null) {
                    shares.clear()
                    feed.clear()
                } else {
                    runCatching { shares.refresh() }.onFailure { log("分享列表刷新失败") }
                    runCatching { feed.refreshMine() }.onFailure { log("喵见发布列表刷新失败") }
                    runCatching { feed.refreshUnread() }
                }
            }
        }
    }

    fun whenLoaded(block: () -> Unit) {
        scope.launch {
            store.loaded.first { it }
            block()
        }
    }

    // 运行日志：内存保留最近 300 条，同时追加写入文件，超过 256 KB 时只保留后半部分
    @Synchronized
    fun log(msg: String) {
        val line = "${stamp.format(Date())}  $msg"
        logs.addLast(line)
        while (logs.size > 300) logs.removeFirst()
        runCatching {
            if (logFile.length() > 256 * 1024)
                logFile.writeText(logFile.readText().takeLast(128 * 1024))
            logFile.appendText(line + "\n")
        }
    }

    @Synchronized
    fun runLog(): String = runCatching { logFile.readText() }.getOrDefault(logs.joinToString("\n"))

    @Synchronized
    fun clearRunLog() {
        logs.clear()
        logFile.delete()
    }

    fun crashLog(): String = runCatching { crashFile.readText() }.getOrDefault("")

    private fun installCrashLog() {
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val entry =
                    "==== ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())}\n" +
                        "${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）  ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}  Android ${android.os.Build.VERSION.RELEASE}\n" +
                        "线程 ${t.name}\n${e.stackTraceToString()}\n"
                val old = if (crashFile.exists()) crashFile.readText() else ""
                crashFile.writeText((entry + old).take(200 * 1024))
            }
            prev?.uncaughtException(t, e)
        }
    }

    companion object {
        lateinit var instance: MiaojiApp
            private set
    }
}
