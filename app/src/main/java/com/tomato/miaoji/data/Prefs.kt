package com.tomato.miaoji.data

import android.content.Context
import java.security.MessageDigest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val theme: ThemeMode = ThemeMode.System,
    val accent: Int = 0,
    val dynamicColor: Boolean = false,
    val grid: Boolean = true,
    // 喵见列表：默认宫格
    val feedGrid: Boolean = true,
    val sort: SortMode = SortMode.Updated,
    val fontScale: Float = 1f,
    val appLock: Boolean = false,
    val biometric: Boolean = true,
    val autoSync: Boolean = true,
    val wifiOnly: Boolean = false,
    val showPreviewImages: Boolean = true,
    val openInReader: Boolean = false,
    val dailyGoal: Int = 300,
    val trashDays: Int = 30,
    val quickCapture: Boolean = false,
    val dailyReview: Boolean = false,
    val reviewMinutes: Int = 21 * 60,
    val haptics: Boolean = true,
    val wallpaper: Long = 0,
    val wallBlur: Int = 24,
    val wallDim: Int = 20,
    val wallFocus: Int = 1,
    val wallTone: Int = 0,
    val wallGuard: Int = 1,
    val wallAccent: Boolean = false,
    val wallHomeOnly: Boolean = false,
    val wallHue: Float = -1f,
    val wallSat: Float = 0f,
    val tour: Int = 0,
    val cardOrder: String = "",
    val hiddenCards: Set<String> = emptySet(),
    val diaryStyle: DiaryStyle = DiaryStyle.Classic,
    val pinnedTags: Set<String> = emptySet(),
    // 悬浮快记：离开喵记时显示的悬浮球，默认开启（仍需系统授予悬浮窗权限）
    val floatBall: Boolean = true,
    val floatAlpha: Float = FloatDefaults.ALPHA,
    val floatSize: Int = 1,
    val floatDock: Boolean = true,
    val floatActions: List<String> = FloatDefaults.ACTIONS,
    // 自定义悬浮球：图片文件名（空为默认样式），floatImageCut 为真时裁成圆形，否则按原图轮廓显示（适合透明背景的图）
    val floatImage: String = "",
    val floatImageCut: Boolean = true,
    // 拍照识字先用云端识别（更准），没网或繁忙时自动改用本机
    val cloudOcr: Boolean = true,
    // 开发者选项：是否已替换为测试内容
    val testContent: Boolean = false,
)

// 悬浮快记默认值：闲置不透明度、弧形菜单上的快捷功能
object FloatDefaults {
    const val ALPHA = 0.86f
    const val MIN_ALPHA = 0.3f
    const val MIN_ACTIONS = 2
    const val MAX_ACTIONS = 5
    val ACTIONS = listOf("note", "todo", "scan", "quick", "daily")
}

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("miaoji", Context.MODE_PRIVATE)
    private val _s = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _s.asStateFlow()

    private fun read() =
        Settings(
            theme = ThemeMode.entries.getOrElse(sp.getInt("theme", 0)) { ThemeMode.System },
            accent = sp.getInt("accent", 0),
            dynamicColor = sp.getBoolean("dynamic", false),
            grid = sp.getBoolean("grid", true),
            feedGrid = sp.getBoolean("feed_grid", true),
            sort = SortMode.entries.getOrElse(sp.getInt("sort", 0)) { SortMode.Updated },
            fontScale = sp.getFloat("font", 1f),
            appLock = sp.getBoolean("lock", false),
            biometric = sp.getBoolean("bio", true),
            autoSync = sp.getBoolean("autosync", true),
            wifiOnly = sp.getBoolean("wifi", false),
            showPreviewImages = sp.getBoolean("previews", true),
            openInReader = sp.getBoolean("reader", false),
            dailyGoal = sp.getInt("goal", 300),
            trashDays = sp.getInt("trashDays", 30),
            quickCapture = sp.getBoolean("quick", false),
            dailyReview = sp.getBoolean("review", false),
            reviewMinutes = sp.getInt("reviewAt", 21 * 60),
            haptics = sp.getBoolean("haptics", true),
            wallpaper = sp.getLong("wall", 0),
            wallBlur = sp.getInt("wallBlur", 24),
            wallDim = sp.getInt("wallDim", 20),
            wallFocus = sp.getInt("wallFocus", 1),
            wallTone = sp.getInt("wallTone", 0),
            wallGuard = sp.getInt("wallGuard", 1),
            wallAccent = sp.getBoolean("wallAccent", false),
            wallHomeOnly = sp.getBoolean("wallHome", false),
            wallHue = sp.getFloat("wallHue", -1f),
            wallSat = sp.getFloat("wallSat", 0f),
            // 已在用的老用户（偏好里已有记录）视为看过引导，只给新装用户展示
            tour =
                if (sp.contains("tour")) sp.getInt("tour", 0)
                else if (sp.all.isEmpty()) 0 else Tour.ALL,
            cardOrder = sp.getString("cardOrder", "").orEmpty(),
            hiddenCards = sp.getStringSet("hiddenCards", emptySet()).orEmpty(),
            diaryStyle =
                DiaryStyle.entries.firstOrNull { it.name == sp.getString("diaryStyle", null) }
                    ?: DiaryStyle.Classic,
            pinnedTags = sp.getStringSet("pinnedTags", emptySet()).orEmpty(),
            floatBall = sp.getBoolean("floatBall", true),
            floatAlpha = sp.getFloat("floatAlpha", FloatDefaults.ALPHA),
            floatSize = sp.getInt("floatSize", 1),
            floatDock = sp.getBoolean("floatDock", true),
            floatActions =
                sp.getString("floatActions", null)
                    ?.split(',')
                    ?.filter { it.isNotBlank() }
                    ?.takeIf { it.size >= FloatDefaults.MIN_ACTIONS } ?: FloatDefaults.ACTIONS,
            floatImage = sp.getString("floatImage", "").orEmpty(),
            floatImageCut = sp.getBoolean("floatImageCut", true),
            cloudOcr = sp.getBoolean("cloudOcr", true),
            testContent = sp.getBoolean("testContent", false),
        )

    fun update(f: (Settings) -> Settings) {
        val n = f(_s.value)
        sp.edit()
            .putInt("theme", n.theme.ordinal)
            .putInt("accent", n.accent)
            .putBoolean("dynamic", n.dynamicColor)
            .putBoolean("grid", n.grid)
            .putBoolean("feed_grid", n.feedGrid)
            .putInt("sort", n.sort.ordinal)
            .putFloat("font", n.fontScale)
            .putBoolean("lock", n.appLock)
            .putBoolean("bio", n.biometric)
            .putBoolean("autosync", n.autoSync)
            .putBoolean("wifi", n.wifiOnly)
            .putBoolean("previews", n.showPreviewImages)
            .putBoolean("reader", n.openInReader)
            .putInt("goal", n.dailyGoal)
            .putInt("trashDays", n.trashDays)
            .putBoolean("quick", n.quickCapture)
            .putBoolean("review", n.dailyReview)
            .putInt("reviewAt", n.reviewMinutes)
            .putBoolean("haptics", n.haptics)
            .putLong("wall", n.wallpaper)
            .putInt("wallBlur", n.wallBlur)
            .putInt("wallDim", n.wallDim)
            .putInt("wallFocus", n.wallFocus)
            .putInt("wallTone", n.wallTone)
            .putInt("wallGuard", n.wallGuard)
            .putBoolean("wallAccent", n.wallAccent)
            .putBoolean("wallHome", n.wallHomeOnly)
            .putFloat("wallHue", n.wallHue)
            .putFloat("wallSat", n.wallSat)
            .putInt("tour", n.tour)
            .putString("cardOrder", n.cardOrder)
            .putStringSet("hiddenCards", n.hiddenCards)
            .putString("diaryStyle", n.diaryStyle.name)
            .putStringSet("pinnedTags", n.pinnedTags)
            .putBoolean("floatBall", n.floatBall)
            .putFloat("floatAlpha", n.floatAlpha)
            .putInt("floatSize", n.floatSize)
            .putBoolean("floatDock", n.floatDock)
            .putString("floatActions", n.floatActions.joinToString(","))
            .putString("floatImage", n.floatImage)
            .putBoolean("floatImageCut", n.floatImageCut)
            .putBoolean("cloudOcr", n.cloudOcr)
            .putBoolean("testContent", n.testContent)
            .apply()
        _s.value = n
    }

    var pinHash: String
        get() = sp.getString("pin", "") ?: ""
        set(v) = sp.edit().putString("pin", v).apply()

    fun checkPin(pin: String) = pinHash.isNotEmpty() && pinHash == hashPin(pin)

    fun setPin(pin: String) {
        pinHash = if (pin.isEmpty()) "" else hashPin(pin)
    }

    private fun hashPin(pin: String): String {
        val salt =
            sp.getString("salt", null) ?: newId().also { sp.edit().putString("salt", it).apply() }
        return MessageDigest.getInstance("SHA-256").digest((salt + pin).toByteArray()).joinToString(
            ""
        ) {
            "%02x".format(it)
        }
    }

    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit().putString("token", v).apply()

    var userJson: String
        get() = sp.getString("user", "") ?: ""
        set(v) = sp.edit().putString("user", v).apply()

    var cursor: Long
        get() = sp.getLong("cursor", 0)
        set(v) = sp.edit().putLong("cursor", v).apply()

    var lastSync: Long
        get() = sp.getLong("lastSync", 0)
        set(v) = sp.edit().putLong("lastSync", v).apply()

    var syncedUser: Long
        get() = sp.getLong("syncedUser", 0)
        set(v) = sp.edit().putLong("syncedUser", v).apply()

    var dailyId: String?
        get() = sp.getString("dailyId", null)
        set(value) = sp.edit().putString("dailyId", value).apply()

    var recentSearches: List<String>
        get() = (sp.getString("recent", "") ?: "").split('\u0001').filter { it.isNotBlank() }
        set(v) = sp.edit().putString("recent", v.take(8).joinToString("\u0001")).apply()

    var dismissedUpdate: Int
        get() = sp.getInt("skipUpdate", 0)
        set(v) = sp.edit().putInt("skipUpdate", v).apply()

    // 按天记录编辑次数，供热力图与连续天数使用，只保留最近 400 天
    fun touchDay(now: Long = System.currentTimeMillis()) {
        val key =
            java.text
                .SimpleDateFormat("yyyyMMdd", java.util.Locale.CHINA)
                .format(java.util.Date(now))
        val map = activity().toMutableMap()
        map[key] = (map[key] ?: 0) + 1
        val keep = map.entries.sortedByDescending { it.key }.take(400)
        sp.edit().putString("activity", keep.joinToString(",") { "${it.key}:${it.value}" }).apply()
    }

    fun activity(): Map<String, Int> = dayMap("activity")

    private fun dayMap(key: String): Map<String, Int> =
        (sp.getString(key, "") ?: "")
            .split(',')
            .mapNotNull {
                val p = it.split(':')
                if (p.size == 2) p[0] to (p[1].toIntOrNull() ?: 0) else null
            }
            .toMap()

    private fun addDay(key: String, delta: Int, now: Long) {
        val day =
            java.text
                .SimpleDateFormat("yyyyMMdd", java.util.Locale.CHINA)
                .format(java.util.Date(now))
        val map = dayMap(key).toMutableMap()
        map[day] = (map[day] ?: 0) + delta
        val keep = map.entries.sortedByDescending { it.key }.take(400)
        sp.edit().putString(key, keep.joinToString(",") { "${it.key}:${it.value}" }).apply()
        if (key == "words") _words.value = map[day] ?: 0
    }

    // 每日新增字数：只累计增量，删改不扣减
    private val _words = MutableStateFlow(todayOf("words"))
    val wordsToday: StateFlow<Int> = _words.asStateFlow()

    fun addWords(delta: Int, now: Long = System.currentTimeMillis()) {
        if (delta > 0) addDay("words", delta, now)
    }

    fun words(): Map<String, Int> = dayMap("words")

    private fun todayOf(key: String): Int =
        dayMap(key)[
            java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.CHINA).format(java.util.Date())]
            ?: 0

    private val _today = MutableStateFlow(Stats.dayKey(System.currentTimeMillis()))
    val today: StateFlow<String> = _today.asStateFlow()

    fun refreshToday() {
        _today.value = Stats.dayKey(System.currentTimeMillis())
        _words.value = todayOf("words")
    }

    var smartFolders: List<SmartFolder>
        get() = SmartFolder.decode(sp.getString("smart", "[]") ?: "[]")
        set(v) {
            sp.edit().putString("smart", SmartFolder.encode(v)).apply()
            _smart.value = v
        }

    private val _smart = MutableStateFlow(smartFolders)
    val smart: StateFlow<List<SmartFolder>> = _smart.asStateFlow()

    var customTemplates: List<Pair<String, String>>
        get() = runCatching {
            val a = org.json.JSONArray(sp.getString("tpl", "[]"))
            (0 until a.length()).map {
                a.getJSONObject(it).let { o -> o.getString("t") to o.getString("b") }
            }
        }
            .getOrDefault(emptyList())
        set(v) =
            sp.edit()
                .putString(
                    "tpl",
                    org.json
                        .JSONArray()
                        .apply {
                            v.forEach {
                                put(org.json.JSONObject().put("t", it.first).put("b", it.second))
                            }
                        }
                        .toString(),
                )
                .apply()

    var webdav: Triple<String, String, String>
        get() =
            Triple(
                sp.getString("dav_url", "") ?: "",
                sp.getString("dav_user", "") ?: "",
                Vault.open(sp.getString("dav_pass", "") ?: ""),
            )
        set(v) =
            sp.edit()
                .putString("dav_url", v.first)
                .putString("dav_user", v.second)
                .putString("dav_pass", Vault.seal(v.third))
                .apply()

    var lastDavBackup: Long
        get() = sp.getLong("dav_last", 0)
        set(v) = sp.edit().putLong("dav_last", v).apply()

    // 悬浮球位置：贴靠左右哪一边，以及纵向位置占屏幕高度的比例，旋转和换屏后仍落在同一相对位置
    var floatRight: Boolean
        get() = sp.getBoolean("floatRight", true)
        set(v) = sp.edit().putBoolean("floatRight", v).apply()

    var floatY: Float
        get() = sp.getFloat("floatY", 0.62f)
        set(v) = sp.edit().putFloat("floatY", v).apply()

    // 是否已提示过开启悬浮窗权限（只提示一次）
    var floatHinted: Boolean
        get() = sp.getBoolean("floatHinted", false)
        set(v) = sp.edit().putBoolean("floatHinted", v).apply()

    // 已打开过厂商的后台/自启动管理页（vivo、OPPO、小米等划掉后台会连同闹钟一起清掉，要在那里放行）
    var vendorBgVisited: Boolean
        get() = sp.getBoolean("vendorBgVisited", false)
        set(v) = sp.edit().putBoolean("vendorBgVisited", v).apply()

    // 设提醒时已经弹过一次系统通知授权：再缺权限就直接带去设置里的提醒一栏
    var notifyAsked: Boolean
        get() = sp.getBoolean("notifyAsked", false)
        set(v) = sp.edit().putBoolean("notifyAsked", v).apply()

    // 已发出通知的提醒（kind:id@时间），进程被清掉后错过的提醒下次启动时补发，不重复发
    var remindedKeys: Set<String>
        get() = sp.getStringSet("remindedKeys", emptySet()) ?: emptySet()
        set(v) = sp.edit().putStringSet("remindedKeys", v).apply()

    val remindedSeeded: Boolean
        get() = sp.contains("remindedKeys")

    var onboarded: Boolean
        get() = sp.getBoolean("onboarded", false)
        set(v) = sp.edit().putBoolean("onboarded", v).apply()
}

// 新手引导的已看标记，按页面分位
object Tour {
    const val HOME = 1
    const val EDITOR = 2
    const val ALL = HOME or EDITOR
}
