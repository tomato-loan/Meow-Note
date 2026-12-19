package com.tomato.miaoji.data

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// 开发者测试内容：清空本机笔记、文件夹、待办与图片，换成 assets/testdata 里的博客文章和待办。
// 写入时不标记待同步，测试内容不会上传到账号
object TestContent {
    private const val DIR = "testdata"
    private const val HOUR = 3_600_000L
    private const val DAY = 24 * HOUR

    suspend fun install(ctx: Context, store: Store, media: Media) {
        val json =
            withContext(Dispatchers.IO) {
                JSONObject(
                    ctx.assets.open("$DIR/content.json").bufferedReader().use { it.readText() }
                )
            }
        store.wipe()
        withContext(Dispatchers.IO) {
            media.dir.listFiles()?.forEach { it.delete() }
            ctx.assets.list("$DIR/img")?.forEach { name ->
                ctx.assets.open("$DIR/img/$name").use { input ->
                    File(media.dir, name).outputStream().use { input.copyTo(it) }
                }
            }
        }
        val now = System.currentTimeMillis()
        val today =
            java.util.Calendar.getInstance()
                .apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 20)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }
                .timeInMillis

        val fa = json.getJSONArray("folders")
        val folders =
            (0 until fa.length()).map { Folder(name = fa.getString(it), order = it, dirty = false) }
        val byName = folders.associateBy { it.name }

        val na = json.getJSONArray("notes")
        val notes =
            (0 until na.length()).map { i ->
                val o = na.getJSONObject(i)
                val at = now - o.optLong("hoursAgo") * HOUR
                Note(
                    title = o.getString("title"),
                    body = o.getString("body"),
                    folderId = byName[o.optString("folder")]?.id,
                    pinned = o.optBoolean("pinned"),
                    starred = o.optBoolean("starred"),
                    created = at,
                    updated = at,
                    dirty = false,
                )
            }

        val ta = json.getJSONArray("todos")
        val todos =
            (0 until ta.length()).map { i ->
                val o = ta.getJSONObject(i)
                val done = o.optBoolean("done")
                val steps =
                    o.optJSONArray("steps")
                        ?.let { s ->
                            (0 until s.length()).map { j ->
                                s.getJSONArray(j).let { Step(it.getString(0), it.getBoolean(1)) }
                            }
                        }
                        .orEmpty()
                val created = now - (ta.length() - i) * HOUR
                Todo(
                    text = o.getString("text"),
                    done = done,
                    important = o.optBoolean("important"),
                    dueAt = if (o.has("due")) today + o.getLong("due") * DAY else 0,
                    created = created,
                    doneAt = if (done) now - DAY else 0,
                    updated = created,
                    dirty = false,
                    steps = steps,
                )
            }
        store.importAll(notes, folders, todos, dirty = false)
    }
}
