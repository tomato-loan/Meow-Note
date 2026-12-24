package com.tomato.miaoji.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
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

data class SyncState(
    val running: Boolean = false,
    val lastSync: Long = 0,
    val error: String? = null,
    val pushed: Int = 0,
    val pulled: Int = 0,
)

class Sync(
    private val ctx: Context,
    private val store: Store,
    private val prefs: Prefs,
    private val api: Api,
    private val media: Media,
    private val log: (String) -> Unit,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var pending: Job? = null
    private val _state = MutableStateFlow(SyncState(lastSync = prefs.lastSync))
    val state: StateFlow<SyncState> = _state.asStateFlow()

    fun schedule(delayMs: Long = 2500) {
        val s = prefs.settings.value
        if (prefs.token.isEmpty() || !s.autoSync) return
        pending?.cancel()
        pending = scope.launch {
            delay(delayMs)
            if (s.wifiOnly && !onWifi()) return@launch
            run()
        }
    }

    fun now() {
        scope.launch { run() }
    }

    suspend fun run(): Boolean = lock.withLock {
        if (prefs.token.isEmpty()) return false
        _state.value = _state.value.copy(running = true, error = null)
        try {
            val (pushed, pulled) = exchange()
            prefs.lastSync = System.currentTimeMillis()
            _state.value = SyncState(false, prefs.lastSync, null, pushed, pulled)
            log("同步完成：上传 $pushed 条，下载 $pulled 条")
            true
        } catch (e: ApiException) {
            _state.value = _state.value.copy(running = false, error = e.message)
            log("同步失败：${e.code} ${e.message}")
            false
        } catch (e: Exception) {
            _state.value = _state.value.copy(running = false, error = "同步失败，请稍后再试")
            log("同步异常：${e.javaClass.simpleName} ${e.message}")
            false
        }
    }

    private suspend fun exchange(): Pair<Int, Int> {
        val (notes, folders, todos) = store.dirty()
        uploadImages(notes)
        val changes = JSONArray()
        notes.forEach {
            changes.put(item("note", it.id, it.updated, it.trashedAt < 0, it.toJson()))
        }
        folders.forEach { changes.put(item("folder", it.id, it.updated, it.deleted, it.toJson())) }
        todos.forEach { changes.put(item("todo", it.id, it.updated, it.deleted, it.toJson())) }

        val sentIds =
            (notes.map { it.id } + folders.map { it.id } + todos.map { it.id }).toHashSet()
        var cursor = prefs.cursor
        var first = true
        var pulled = 0
        do {
            val body =
                JSONObject()
                    .put("since", cursor)
                    .put("changes", if (first) changes else JSONArray())
            val res = api.post("/sync", body)
            if (first) {
                store.markClean(
                    notes.associate { it.id to it.updated },
                    folders.associate { it.id to it.updated },
                    todos.associate { it.id to it.updated },
                )
                first = false
            }
            val arr = res.getJSONArray("changes")
            val rn = ArrayList<Note>()
            val rf = ArrayList<Folder>()
            val rt = ArrayList<Todo>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val id = o.getString("id")
                val upd = o.getLong("updated")
                val del = o.optBoolean("deleted")
                val data = o.getJSONObject("data")
                when (o.getString("kind")) {
                    "note" ->
                        rn +=
                            Note.fromJson(id, upd, data).let {
                                if (del) it.copy(trashedAt = -1, title = "", body = "") else it
                            }
                    "folder" -> rf += Folder.fromJson(id, upd, del, data)
                    "todo" -> rt += Todo.fromJson(id, upd, del, data)
                }
            }
            store.applyRemote(rn, rf, rt)
            downloadImages(rn)
            pulled +=
                (0 until arr.length()).count { k ->
                    arr.getJSONObject(k).getString("id") !in sentIds
                }
            cursor = res.getLong("cursor")
            prefs.cursor = cursor
        } while (res.optBoolean("more"))
        return changes.length() to pulled
    }

    private fun item(kind: String, id: String, updated: Long, deleted: Boolean, data: JSONObject) =
        JSONObject()
            .put("kind", kind)
            .put("id", id)
            .put("updated", updated)
            .put("deleted", deleted)
            .put("data", data)

    // 分享推送内容前也用它把正文插图传到云端
    internal suspend fun uploadImages(notes: List<Note>) =
        withContext(Dispatchers.IO) {
            val sent = ctx.getSharedPreferences("uploaded", Context.MODE_PRIVATE)
            notes
                .flatMap { it.files }
                .distinct()
                .forEach { name ->
                    if (sent.getBoolean(name, false)) return@forEach
                    val f = media.file(name)
                    if (!f.exists() || f.length() > 5_000_000) return@forEach
                    api.post(
                        "/upload",
                        JSONObject()
                            .put("name", name)
                            .put("data", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP)),
                    )
                    sent.edit().putBoolean(name, true).apply()
                }
        }

    private suspend fun downloadImages(notes: List<Note>) =
        withContext(Dispatchers.IO) {
            notes
                .flatMap { it.files }
                .distinct()
                .forEach { name ->
                    val f = media.file(name)
                    if (f.exists()) return@forEach
                    runCatching { f.writeBytes(api.bytes("/file/$name")) }
                        .onSuccess { media.arrived() }
                        .onFailure { log("图片下载失败：$name") }
                }
        }

    private fun onWifi(): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }
}
