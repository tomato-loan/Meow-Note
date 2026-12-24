package com.tomato.miaoji.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import java.io.ByteArrayOutputStream
import java.io.File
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
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// 喵见：社区里的日记、评论、作者与消息

data class FeedAuthor(val id: Long, val nickname: String, val avatarVer: Int) {
    companion object {
        fun from(o: JSONObject?) =
            FeedAuthor(
                o?.optLong("id") ?: 0,
                o?.optString("nickname").orEmpty().ifEmpty { "喵友" },
                o?.optInt("avatarVer") ?: 0,
            )
    }
}

data class FeedPost(
    val id: String,
    val noteId: String,
    val author: FeedAuthor,
    val title: String,
    val excerpt: String,
    val cover: String,
    val coverRatio: Float,
    val imageCount: Int,
    val topics: List<String>,
    val created: Long,
    val updated: Long,
    val noteCreated: Long,
    val likes: Int,
    val favs: Int,
    val comments: Int,
    val liked: Boolean,
    val faved: Boolean,
    val mine: Boolean,
    val body: String = "",
    val images: List<String> = emptyList(),
    val following: Boolean = false,
    val commentsOn: Boolean = true,
) {
    val heading: String
        get() = title.ifBlank { excerpt.lineSequence().firstOrNull().orEmpty().take(40) }

    companion object {
        fun from(o: JSONObject) =
            FeedPost(
                id = o.getString("id"),
                noteId = o.optString("noteId"),
                author = FeedAuthor.from(o.optJSONObject("author")),
                title = o.optString("title"),
                excerpt = o.optString("excerpt"),
                cover = o.optString("cover"),
                coverRatio = o.optDouble("coverRatio", 0.0).toFloat(),
                imageCount = o.optInt("imageCount"),
                topics = o.optJSONArray("topics").strings(),
                created = o.optLong("created"),
                updated = o.optLong("updated"),
                noteCreated = o.optLong("noteCreated"),
                likes = o.optInt("likes"),
                favs = o.optInt("favs"),
                comments = o.optInt("comments"),
                liked = o.optBoolean("liked"),
                faved = o.optBoolean("faved"),
                mine = o.optBoolean("mine"),
                body = o.optString("body"),
                images = o.optJSONArray("images").strings(),
                following = o.optBoolean("following"),
                commentsOn = o.optBoolean("commentsOn", true),
            )
    }
}

data class FeedComment(
    val id: Long,
    val postId: String,
    val author: FeedAuthor,
    val rootId: Long,
    val replyTo: Long,
    val replyUser: FeedAuthor?,
    val text: String,
    val images: List<String>,
    val likes: Int,
    val liked: Boolean,
    val created: Long,
    val mine: Boolean,
    val replyCount: Int = 0,
    val replies: List<FeedComment> = emptyList(),
) {
    companion object {
        fun from(o: JSONObject): FeedComment =
            FeedComment(
                id = o.getLong("id"),
                postId = o.optString("postId"),
                author = FeedAuthor.from(o.optJSONObject("author")),
                rootId = o.optLong("rootId"),
                replyTo = o.optLong("replyTo"),
                replyUser = o.optJSONObject("replyUser")?.let { FeedAuthor.from(it) },
                text = o.optString("text"),
                images = o.optJSONArray("images").strings(),
                likes = o.optInt("likes"),
                liked = o.optBoolean("liked"),
                created = o.optLong("created"),
                mine = o.optBoolean("mine"),
                replyCount = o.optInt("replyCount"),
                replies =
                    o.optJSONArray("replies")?.let { a ->
                        (0 until a.length()).map { from(a.getJSONObject(it)) }
                    } ?: emptyList(),
            )
    }
}

data class FeedProfile(
    val id: Long,
    val nickname: String,
    val bio: String,
    val avatarVer: Int,
    val coverVer: Int,
    val created: Long,
    val banned: Boolean,
    val posts: Int,
    val followers: Int,
    val followingCount: Int,
    val likes: Int,
    val following: Boolean,
    val followsMe: Boolean,
    val me: Boolean,
) {
    val brief: FeedAuthor
        get() = FeedAuthor(id, nickname, avatarVer)

    companion object {
        fun from(o: JSONObject) =
            FeedProfile(
                o.getLong("id"),
                o.optString("nickname"),
                o.optString("bio"),
                o.optInt("avatarVer"),
                o.optInt("coverVer"),
                o.optLong("created"),
                o.optBoolean("banned"),
                o.optInt("posts"),
                o.optInt("followers"),
                o.optInt("followingCount"),
                o.optInt("likes"),
                o.optBoolean("following"),
                o.optBoolean("followsMe"),
                o.optBoolean("me"),
            )
    }
}

data class FeedPerson(
    val author: FeedAuthor,
    val bio: String,
    val followers: Int,
    val following: Boolean,
) {
    companion object {
        fun from(o: JSONObject) =
            FeedPerson(
                FeedAuthor.from(o),
                o.optString("bio"),
                o.optInt("followers"),
                o.optBoolean("following"),
            )
    }
}

data class FeedTopic(
    val name: String,
    val posts: Int,
    val last: Long,
    val cover: String,
    val coverUid: Long,
) {
    companion object {
        fun from(o: JSONObject) =
            FeedTopic(
                o.getString("name"),
                o.optInt("posts"),
                o.optLong("last"),
                o.optString("cover"),
                o.optLong("coverUid"),
            )
    }
}

enum class NoticeKind(val key: String) {
    Like("like"),
    Fav("fav"),
    Comment("comment"),
    Reply("reply"),
    Follow("follow");

    companion object {
        fun of(k: String) = entries.firstOrNull { it.key == k } ?: Comment
    }
}

data class FeedNotice(
    val id: Long,
    val kind: NoticeKind,
    val actor: FeedAuthor,
    val postId: String,
    val commentId: Long,
    val text: String,
    val created: Long,
    val read: Boolean,
    val postTitle: String,
    val postCover: String,
    val postUid: Long,
) {
    companion object {
        fun from(o: JSONObject): FeedNotice {
            val p = o.optJSONObject("post")
            return FeedNotice(
                o.getLong("id"),
                NoticeKind.of(o.optString("kind")),
                FeedAuthor.from(o.optJSONObject("actor")),
                o.optString("postId"),
                o.optLong("commentId"),
                o.optString("text"),
                o.optLong("created"),
                o.optBoolean("read"),
                p?.optString("title").orEmpty(),
                p?.optString("cover").orEmpty(),
                p?.optLong("uid") ?: 0,
            )
        }
    }
}

data class FeedPage<T>(val items: List<T>, val cursor: String)

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }

/**
 * 喵见的数据入口：浏览、互动、发布与消息。
 *
 * 已发布的日记记在本机（日记 id → 帖子 id），日记改动后稍后自动重新发布同一条，删除、移入回收站或设为私密时从喵见撤下。
 */
class Feed(
    ctx: Context,
    private val store: Store,
    private val prefs: Prefs,
    private val api: Api,
    private val sync: Sync,
    private val media: Media,
    private val log: (String) -> Unit,
) {
    private val sp = ctx.getSharedPreferences("feed", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pushLock = Mutex()
    private var pushJob: Job? = null
    private val imageDir = File(ctx.cacheDir, "feed_img").apply { mkdirs() }
    private val memory =
        object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
        }

    // 日记 id → 帖子 id
    private val _published = MutableStateFlow(loadPublished())
    val published: StateFlow<Map<String, String>> = _published.asStateFlow()

    private val _unread = MutableStateFlow(0)
    val unread: StateFlow<Int> = _unread.asStateFlow()

    // 帖子在详情页里点赞、收藏、评论后的最新状态，列表据此就地更新，不必整页刷新
    private val _patches = MutableStateFlow<Map<String, FeedPost>>(emptyMap())
    val patches: StateFlow<Map<String, FeedPost>> = _patches.asStateFlow()

    // 关注状态的改动（作者 id → 是否关注），各页面共享
    private val _follows = MutableStateFlow<Map<Long, Boolean>>(emptyMap())
    val follows: StateFlow<Map<Long, Boolean>> = _follows.asStateFlow()

    // 别处撤下的帖子，列表里直接移除
    private val _removed = MutableStateFlow<Set<String>>(emptySet())
    val removed: StateFlow<Set<String>> = _removed.asStateFlow()

    val signedIn: Boolean
        get() = prefs.token.isNotEmpty()

    private fun loadPublished(): Map<String, String> = runCatching {
        val o = JSONObject(sp.getString(KEY_PUBLISHED, "{}")!!)
        o.keys().asSequence().associateWith { o.getString(it) }
    }
        .getOrDefault(emptyMap())

    private fun savePublished(m: Map<String, String>) {
        _published.value = m
        sp.edit().putString(KEY_PUBLISHED, JSONObject(m).toString()).apply()
    }

    fun patch(p: FeedPost) {
        _patches.value = _patches.value + (p.id to p)
    }

    fun patched(p: FeedPost): FeedPost {
        val q = _patches.value[p.id] ?: return p
        return p.copy(
            likes = q.likes,
            liked = q.liked,
            favs = q.favs,
            faved = q.faved,
            comments = q.comments,
        )
    }

    // ---------- 浏览 ----------

    private fun posts(o: JSONObject): FeedPage<FeedPost> {
        val a = o.getJSONArray("posts")
        return FeedPage((0 until a.length()).map { FeedPost.from(a.getJSONObject(it)) }, o.optString("cursor"))
    }

    suspend fun latest(cursor: String = "") = posts(api.get(query("/feed/latest", "cursor" to cursor)))

    suspend fun following(cursor: String = "") =
        posts(api.get(query("/feed/following", "cursor" to cursor)))

    suspend fun topic(name: String, cursor: String = ""): Pair<FeedPage<FeedPost>, Int> {
        val o = api.get(query("/feed/topic", "name" to name, "cursor" to cursor))
        return posts(o) to o.optInt("total")
    }

    suspend fun topics(): List<FeedTopic> {
        val a = api.get("/feed/topics").getJSONArray("topics")
        return (0 until a.length()).map { FeedTopic.from(a.getJSONObject(it)) }
    }

    suspend fun search(q: String, cursor: String = ""): Pair<FeedPage<FeedPost>, List<FeedPerson>> {
        val o = api.get(query("/feed/search", "q" to q, "cursor" to cursor))
        val u = o.optJSONArray("users") ?: JSONArray()
        return posts(o) to (0 until u.length()).map { FeedPerson.from(u.getJSONObject(it)) }
    }

    suspend fun post(id: String): FeedPost =
        FeedPost.from(api.get(query("/feed/post", "id" to id)).getJSONObject("post")).also {
            patch(it)
        }

    suspend fun user(id: Long): FeedProfile =
        FeedProfile.from(api.get(query("/feed/user", "id" to id)).getJSONObject("user"))

    suspend fun userPosts(id: Long, cursor: String = "") =
        posts(api.get(query("/feed/user/posts", "id" to id, "cursor" to cursor)))

    suspend fun favorites(cursor: String = "") = posts(api.get(query("/feed/favs", "cursor" to cursor)))

    suspend fun people(id: Long, followers: Boolean, cursor: String = ""): FeedPage<FeedPerson> {
        val o =
            api.get(
                query(
                    "/feed/follows",
                    "id" to id,
                    "kind" to if (followers) "followers" else "following",
                    "cursor" to cursor,
                )
            )
        val a = o.getJSONArray("users")
        return FeedPage((0 until a.length()).map { FeedPerson.from(a.getJSONObject(it)) }, o.optString("cursor"))
    }

    // ---------- 互动 ----------

    suspend fun like(p: FeedPost, on: Boolean): FeedPost {
        val n = api.post("/feed/like", JSONObject().put("id", p.id).put("on", on)).getInt("count")
        return p.copy(liked = on, likes = n).also { patch(it) }
    }

    suspend fun fav(p: FeedPost, on: Boolean): FeedPost {
        val n = api.post("/feed/fav", JSONObject().put("id", p.id).put("on", on)).getInt("count")
        return p.copy(faved = on, favs = n).also { patch(it) }
    }

    suspend fun follow(uid: Long, on: Boolean): Int {
        val n = api.post("/feed/follow", JSONObject().put("uid", uid).put("on", on)).getInt("followers")
        _follows.value = _follows.value + (uid to on)
        return n
    }

    suspend fun comments(postId: String, cursor: String = ""): Triple<List<FeedComment>, String, Int> {
        val o = api.get(query("/feed/comments", "post" to postId, "cursor" to cursor))
        val a = o.getJSONArray("comments")
        return Triple(
            (0 until a.length()).map { FeedComment.from(a.getJSONObject(it)) },
            o.optString("cursor"),
            o.optInt("total"),
        )
    }

    suspend fun replies(root: Long, cursor: String = ""): FeedPage<FeedComment> {
        val o = api.get(query("/feed/replies", "root" to root, "cursor" to cursor))
        val a = o.getJSONArray("replies")
        return FeedPage((0 until a.length()).map { FeedComment.from(a.getJSONObject(it)) }, o.optString("cursor"))
    }

    // 带图评论：先把图片压缩上传到自己的文件区，再提交评论。返回新评论与帖子的评论总数
    suspend fun comment(
        postId: String,
        text: String,
        images: List<Bitmap>,
        replyTo: Long,
        onProgress: (Float) -> Unit = {},
    ): Pair<FeedComment, Int> {
        val names = mutableListOf<String>()
        images.forEachIndexed { i, bmp ->
            val bytes = withContext(Dispatchers.Default) { jpeg(bmp, 1600, 85) }
            val name = "fc_" + newId().replace("-", "").take(20) + ".jpg"
            api.upload(
                "/upload",
                JSONObject().put("name", name).put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)),
            ) { f ->
                onProgress((i + f) / images.size.coerceAtLeast(1))
            }
            // 自己的图片直接放进缓存，评论发出后不必再下载
            withContext(Dispatchers.IO) { cacheFile(prefsUid(), name).writeBytes(bytes) }
            names += name
        }
        val o =
            api.post(
                "/feed/comment",
                JSONObject()
                    .put("post", postId)
                    .put("text", text)
                    .put("images", JSONArray(names))
                    .apply { if (replyTo != 0L) put("replyTo", replyTo) },
            )
        return FeedComment.from(o.getJSONObject("comment")) to o.optInt("total")
    }

    /** 举报日记（post）、评论（comment）或用户（user），由后台处理。 */
    suspend fun report(kind: String, target: String, reason: String, detail: String) {
        api.post("/feed/report", JSONObject().put("kind", kind).put("target", target).put("reason", reason).put("detail", detail))
    }

    suspend fun deleteComment(id: Long): Int =
        api.post("/feed/comment/delete", JSONObject().put("id", id)).optInt("total")

    suspend fun likeComment(id: Long, on: Boolean): Int =
        api.post("/feed/comment/like", JSONObject().put("id", id).put("on", on)).getInt("count")

    // ---------- 消息 ----------

    suspend fun notices(cursor: String = ""): FeedPage<FeedNotice> {
        val o = api.get(query("/feed/notices", "cursor" to cursor))
        _unread.value = o.optInt("unread")
        val a = o.getJSONArray("notices")
        return FeedPage((0 until a.length()).map { FeedNotice.from(a.getJSONObject(it)) }, o.optString("cursor"))
    }

    suspend fun refreshUnread() {
        if (!signedIn) {
            _unread.value = 0
            return
        }
        _unread.value = api.get("/feed/unread").optInt("unread")
    }

    suspend fun readAll() {
        api.post("/feed/notices/read")
        _unread.value = 0
    }

    // ---------- 发布 ----------

    suspend fun refreshMine() {
        if (!signedIn) return
        val a = api.get("/feed/mine").getJSONArray("posts")
        val m = (0 until a.length()).associate { a.getJSONObject(it).let { o -> o.getString("noteId") to o.getString("id") } }
        savePublished(m)
        schedulePush(0)
    }

    suspend fun publish(note: Note, topics: List<String>, commentsOn: Boolean? = null): FeedPost {
        sync.uploadImages(listOf(note))
        val body = publishBody(note, topics)
        // 不带开关时服务端保持原设置（自动重新发布走这条）
        if (commentsOn != null) body.put("commentsOn", commentsOn)
        val o = api.post("/feed/publish", body)
        val p = FeedPost.from(o.getJSONObject("post"))
        savePublished(_published.value + (note.id to p.id))
        sp.edit().putLong(KEY_PUSHED + note.id, note.updated).putString(KEY_TOPICS + note.id, JSONArray(topics).toString()).putBoolean(KEY_COMMENTS + note.id, p.commentsOn).apply()
        _removed.value = _removed.value - p.id
        log(if (o.optBoolean("new")) "分享到喵见" else "更新喵见日记")
        return p
    }

    suspend fun unpublish(noteId: String?, postId: String) {
        api.post("/feed/unpublish", JSONObject().put("id", postId))
        if (noteId != null) savePublished(_published.value - noteId)
        else savePublished(_published.value.filterValues { it != postId })
        _removed.value = _removed.value + postId
        log("从喵见撤下")
    }

    /** 这篇日记在喵见上是否开放评论；没有记录时按开放处理 */
    fun commentsOf(noteId: String): Boolean = sp.getBoolean(KEY_COMMENTS + noteId, true)

    fun topicsOf(noteId: String): List<String>? =
        sp.getString(KEY_TOPICS + noteId, null)?.let { s ->
            runCatching { JSONArray(s).strings() }.getOrNull()
        }

    private suspend fun publishBody(note: Note, topics: List<String>): JSONObject {
        val imgs = note.images.distinct()
        val ratio =
            imgs.firstOrNull()?.let { name ->
                withContext(Dispatchers.IO) {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(media.file(name).path, o)
                    if (o.outWidth > 0 && o.outHeight > 0) o.outWidth.toFloat() / o.outHeight else 0f
                }
            } ?: 0f
        return JSONObject()
            .put("noteId", note.id)
            .put("title", note.title)
            .put("body", note.body)
            .put("excerpt", note.plain.replace(Regex("\\s+"), " ").trim().take(200))
            .put("images", JSONArray(imgs.filter { media.file(it).exists() }))
            .put("coverRatio", ratio.toDouble())
            .put("topics", JSONArray(topics))
            .put("noteCreated", note.created)
    }

    // 已发布的日记有改动时稍后重新发布；删除、移入回收站或设为私密时撤下
    fun schedulePush(delayMs: Long = PUSH_DELAY) {
        if (!signedIn || _published.value.isEmpty()) return
        pushJob?.cancel()
        pushJob = scope.launch {
            delay(delayMs)
            pushLock.withLock { pushChanged() }
        }
    }

    private suspend fun pushChanged() {
        val notes = store.notes.value.associateBy { it.id }
        for ((noteId, postId) in _published.value) {
            val n = notes[noteId]
            val gone = n == null || n.trashedAt != 0L || n.secret
            try {
                if (gone) {
                    // 本机还没加载到这条日记时不撤下，免得首次同步前误删
                    if (n == null && !store.loaded.value) continue
                    unpublish(noteId, postId)
                    continue
                }
                if (sp.getLong(KEY_PUSHED + noteId, 0) == n!!.updated) continue
                publish(n, topicsOf(noteId) ?: n.tags.take(5).toList())
            } catch (e: ApiException) {
                log("喵见内容推送失败：${e.code} ${e.message}")
                if (e.code == "post_missing") savePublished(_published.value - noteId)
                return
            }
        }
    }

    fun clear() {
        pushJob?.cancel()
        sp.edit().clear().apply()
        _published.value = emptyMap()
        _unread.value = 0
        _patches.value = emptyMap()
        _follows.value = emptyMap()
    }

    // ---------- 图片 ----------

    private fun prefsUid(): Long =
        runCatching { JSONObject(prefs.userJson).optLong("id") }.getOrDefault(0L)

    private fun cacheFile(uid: Long, name: String) = File(imageDir, "${uid}_$name")

    // 帖子与评论里的图片：先看本机日记图库（自己的日记），再看缓存，最后下载
    suspend fun image(uid: Long, name: String, maxSide: Int): Bitmap? {
        if (name.isEmpty()) return null
        val key = "$uid/$name@$maxSide"
        memory.get(key)?.let { return it }
        if (uid == prefsUid() && media.file(name).exists()) return media.load(name, maxSide)
        return withContext(Dispatchers.IO) {
            val f = cacheFile(uid, name)
            if (!f.exists()) {
                val bytes = runCatching { api.bytes("/feed/img/$uid/$name") }.getOrNull() ?: return@withContext null
                f.writeBytes(bytes)
                trimCache()
            }
            decode(f, maxSide)?.also { memory.put(key, it) }
        }
    }

    suspend fun avatar(a: FeedAuthor): Bitmap? = avatar(a.id, a.avatarVer)

    suspend fun avatar(uid: Long, ver: Int): Bitmap? {
        if (ver == 0 || uid == 0L) return null
        return remote("avatar_${uid}_$ver", "/avatar/$uid?v=$ver", 256)
    }

    suspend fun cover(uid: Long, ver: Int): Bitmap? {
        if (ver == 0 || uid == 0L) return null
        return remote("cover_${uid}_$ver", "/feed/cover/$uid?v=$ver", 1440)
    }

    fun dropCover(uid: Long) {
        imageDir.listFiles { f -> f.name.startsWith("cover_${uid}_") }?.forEach { it.delete() }
        memory.snapshot().keys.filter { it.startsWith("cover_${uid}_") }.forEach { memory.remove(it) }
    }

    fun putCover(uid: Long, ver: Int, bytes: ByteArray) {
        dropCover(uid)
        File(imageDir, "cover_${uid}_$ver").writeBytes(bytes)
    }

    private suspend fun remote(file: String, path: String, maxSide: Int): Bitmap? {
        val key = "$file@$maxSide"
        memory.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            val f = File(imageDir, file)
            if (!f.exists()) {
                val bytes = runCatching { api.bytes(path) }.getOrNull() ?: return@withContext null
                f.writeBytes(bytes)
            }
            decode(f, maxSide)?.also { memory.put(key, it) }
        }
    }

    private fun decode(f: File, maxSide: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) {
            f.delete()
            return null
        }
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
        return BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s })
    }

    private fun trimCache() {
        val files = imageDir.listFiles() ?: return
        var total = files.sumOf { it.length() }
        if (total < CACHE_LIMIT) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total < CACHE_LIMIT * 3 / 4) return
            total -= f.length()
            f.delete()
        }
    }

    companion object {
        private const val KEY_PUBLISHED = "published"
        private const val KEY_PUSHED = "pushed_"
        private const val KEY_TOPICS = "topics_"
        private const val KEY_COMMENTS = "comments_"
        private const val PUSH_DELAY = 2500L
        private const val CACHE_LIMIT = 80L * 1024 * 1024

        fun jpeg(src: Bitmap, maxSide: Int, quality: Int): ByteArray {
            val side = maxOf(src.width, src.height)
            val bmp =
                if (side > maxSide) {
                    val k = maxSide.toFloat() / side
                    Bitmap.createScaledBitmap(src, (src.width * k).toInt().coerceAtLeast(1), (src.height * k).toInt().coerceAtLeast(1), true)
                } else src
            return ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        }
    }
}
