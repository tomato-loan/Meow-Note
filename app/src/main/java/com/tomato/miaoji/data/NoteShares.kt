package com.tomato.miaoji.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

// 分享方式：分享页渲染 Markdown，直链只返回纯文本
enum class NoteShareKind(val key: String, val label: String) {
    Page("page", "分享页"),
    Raw("raw", "直链");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Page
    }
}

// 分享页主题，key 与服务端 share.THEMES 一致
enum class NoteShareTheme(val key: String, val label: String) {
    Md3("md3", "默认"),
    Paper("paper", "纸张"),
    Night("night", "夜读"),
    Mint("mint", "薄荷"),
    Sakura("sakura", "樱粉");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: Md3
    }
}

// 有效期，days 为 0 表示永久
enum class NoteShareTtl(val days: Int, val label: String) {
    Day(1, "1 天"),
    Week(7, "7 天"),
    Month(30, "30 天"),
    Forever(0, "永久"),
}

data class NoteShare(
    val id: String,
    val noteId: String,
    val kind: NoteShareKind,
    val title: String,
    val theme: NoteShareTheme,
    val locked: Boolean,
    // 秒级时间戳，0 为永久
    val expires: Long,
    val created: Long,
    val updated: Long,
    val views: Int,
    val gone: Boolean,
    val url: String,
) {
    val expired: Boolean
        get() = expires in 1 until System.currentTimeMillis() / 1000

    fun toJson(): JSONObject =
        JSONObject()
            .put("id", id)
            .put("noteId", noteId)
            .put("kind", kind.key)
            .put("title", title)
            .put("theme", theme.key)
            .put("locked", locked)
            .put("expires", expires)
            .put("created", created)
            .put("updated", updated)
            .put("views", views)
            .put("gone", gone)
            .put("url", url)

    companion object {
        fun from(o: JSONObject) =
            NoteShare(
                id = o.getString("id"),
                noteId = o.getString("noteId"),
                kind = NoteShareKind.of(o.optString("kind")),
                title = o.optString("title"),
                theme = NoteShareTheme.of(o.optString("theme")),
                locked = o.optBoolean("locked"),
                expires = o.optLong("expires"),
                created = o.optLong("created"),
                updated = o.optLong("updated"),
                views = o.optInt("views"),
                gone = o.optBoolean("gone"),
                url = o.getString("url"),
            )
    }
}

// 直链只放纯文本：正文只能由普通段落组成，且没有图片、表格、行内标记、双链或 HTML。规则与服务端 share_md.plain_problem 一致。
object ShareText {
    fun isPlain(body: String): Boolean {
        val blocks = Markdown.parse(body)
        return blocks.all { block ->
            block is Md.Para &&
                !HtmlMd.hasTag(block.text) &&
                block.text.lines().all { line ->
                    !line.trimStart().startsWith("<") &&
                        Markdown.strip(line) == line &&
                        Markdown.wikiLinks(line).isEmpty() &&
                        !InlineCode.containsMatchIn(line)
                }
        }
    }

    private val InlineCode = Regex("""`[^`\n]+`""")
}

/** 我的分享：缓存分享列表，负责创建、修改、撤销，并在已分享的笔记改动后把新内容推给服务端，分享页随之更新。 推送与自动同步无关，关闭同步的用户分享页也能保持最新。 */
class NoteShares(
    ctx: Context,
    private val store: Store,
    private val prefs: Prefs,
    private val api: Api,
    private val sync: Sync,
    private val log: (String) -> Unit,
) {
    private val sp = ctx.getSharedPreferences("note_shares", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pushLock = Mutex()
    private var pushJob: Job? = null

    private val _links = MutableStateFlow(load())
    val links: StateFlow<List<NoteShare>> = _links.asStateFlow()

    private fun load(): List<NoteShare> = runCatching {
        val arr = JSONArray(sp.getString(KEY_LIST, "[]"))
        (0 until arr.length()).map { NoteShare.from(arr.getJSONObject(it)) }
    }
        .getOrDefault(emptyList())

    private fun save(list: List<NoteShare>) {
        _links.value = list
        sp.edit()
            .putString(KEY_LIST, JSONArray().apply { list.forEach { put(it.toJson()) } }.toString())
            .apply()
    }

    private fun parse(res: JSONObject, key: String = "shares"): List<NoteShare> {
        val arr = res.getJSONArray(key)
        return (0 until arr.length()).map { NoteShare.from(arr.getJSONObject(it)) }
    }

    suspend fun refresh() {
        if (prefs.token.isEmpty()) return
        save(parse(api.get("/shares")))
        schedulePush(0)
    }

    // 逐条创建；同一条笔记同一种方式已分享时服务端更新设置，链接不变。password 为 null 表示保留原密码
    suspend fun create(
        notes: List<Note>,
        kind: NoteShareKind,
        theme: NoteShareTheme,
        ttl: NoteShareTtl,
        password: String?,
    ): List<NoteShare> {
        sync.uploadImages(notes)
        val made = notes.map { n ->
            val body =
                JSONObject()
                    .put("noteId", n.id)
                    .put("kind", kind.key)
                    .put("title", n.title)
                    .put("body", n.body)
                    .put("created", n.created)
                    .put("updated", n.updated)
                    .put("theme", theme.key)
                    .put("ttl", ttl.days)
            if (password != null) body.put("password", password)
            NoteShare.from(api.post("/share", body).getJSONObject("share")).also {
                pushed(n.id, n.updated)
            }
        }
        val ids = made.map { it.id }.toSet()
        save(made + _links.value.filterNot { it.id in ids })
        log("创建分享 ${made.size} 条（${kind.label}）")
        return made
    }

    // 批量修改：只传要改的项，password 传空字符串为取消密码
    suspend fun update(
        ids: Collection<String>,
        ttl: NoteShareTtl? = null,
        theme: NoteShareTheme? = null,
        password: String? = null,
    ) {
        val body = JSONObject().put("ids", JSONArray(ids))
        ttl?.let { body.put("ttl", it.days) }
        theme?.let { body.put("theme", it.key) }
        password?.let { body.put("password", it) }
        save(parse(api.post("/share/settings", body)))
    }

    suspend fun revoke(ids: Collection<String>) {
        api.post("/share/revoke", JSONObject().put("ids", JSONArray(ids)))
        save(_links.value.filterNot { it.id in ids })
        log("撤销分享 ${ids.size} 条")
    }

    fun clear() {
        pushJob?.cancel()
        sp.edit().clear().apply()
        _links.value = emptyList()
    }

    // 笔记有改动时调用：已分享的笔记内容比上次推送新，就在稍后推送；删除、移入回收站或设为私密时通知服务端下线内容
    fun schedulePush(delayMs: Long = PUSH_DELAY) {
        if (prefs.token.isEmpty() || _links.value.isEmpty()) return
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(delayMs)
            pushLock.withLock { pushChanged() }
        }
    }

    private suspend fun pushChanged() {
        val shared = _links.value.map { it.noteId }.toSet()
        val notes = store.notes.value.associateBy { it.id }
        for (id in shared) {
            val n = notes[id]
            val gone = n == null || n.trashedAt != 0L || n.secret
            val stamp = if (gone) GONE else n!!.updated
            if (sp.getLong(KEY_PUSHED + id, 0) == stamp) continue
            val body = JSONObject().put("noteId", id)
            if (gone) body.put("deleted", true)
            else {
                sync.uploadImages(listOf(n!!))
                body
                    .put("title", n.title)
                    .put("body", n.body)
                    .put("created", n.created)
                    .put("updated", n.updated)
            }
            try {
                api.post("/share/content", body)
                pushed(id, stamp)
            } catch (e: ApiException) {
                log("分享内容推送失败：${e.code} ${e.message}")
                return
            }
        }
    }

    private fun pushed(noteId: String, stamp: Long) {
        sp.edit().putLong(KEY_PUSHED + noteId, stamp).apply()
    }

    companion object {
        private const val KEY_LIST = "list"
        private const val KEY_PUSHED = "pushed_"
        private const val GONE = -1L
        private const val PUSH_DELAY = 1500L
    }
}
