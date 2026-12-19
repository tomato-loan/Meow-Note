package com.tomato.miaoji.data

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

object Backup {
    fun fileName(encrypted: Boolean = false) =
        "喵记备份-" +
            SimpleDateFormat("yyyyMMdd-HHmm", Locale.CHINA).format(Date()) +
            if (encrypted) ".mjenc" else ".zip"

    class NeedPassword : Exception("这是加密备份，请输入密码")

    suspend fun export(
        ctx: Context,
        uri: Uri,
        store: Store,
        media: Media,
        password: CharArray? = null,
    ): Int =
        withContext(Dispatchers.IO) {
            ctx.contentResolver.openOutputStream(uri)?.use { os ->
                write(os, store, media, password)
            } ?: throw IllegalStateException("无法写入文件")
        }

    fun write(os: OutputStream, store: Store, media: Media, password: CharArray? = null): Int {
        val notes = store.notes.value.filter { it.trashedAt >= 0 }
        val root =
            JSONObject()
                .put("format", "miaoji")
                .put("version", 2)
                .put("exported", System.currentTimeMillis())
        root.put(
            "notes",
            JSONArray().apply {
                notes.forEach { put(it.toJson().put("id", it.id).put("updated", it.updated)) }
            },
        )
        root.put(
            "folders",
            JSONArray().apply {
                store.folders.value.forEach {
                    put(it.toJson().put("id", it.id).put("updated", it.updated))
                }
            },
        )
        root.put(
            "todos",
            JSONArray().apply {
                store.todos.value.forEach {
                    put(it.toJson().put("id", it.id).put("updated", it.updated))
                }
            },
        )
        val sink = if (password != null) Crypto.encryptingStream(os, password) else os
        ZipOutputStream(sink).use { zip ->
            zip.putNextEntry(ZipEntry("miaoji.json"))
            zip.write(root.toString().toByteArray())
            zip.closeEntry()
            notes
                .flatMap { it.files }
                .distinct()
                .forEach { name ->
                    val f = media.file(name)
                    if (f.exists()) {
                        zip.putNextEntry(ZipEntry("img/$name"))
                        f.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
        }
        return notes.size
    }

    suspend fun isEncrypted(ctx: Context, uri: Uri): Boolean =
        withContext(Dispatchers.IO) {
            ctx.contentResolver.openInputStream(uri)?.use {
                val h = ByteArray(6)
                it.read(h) == 6 && Crypto.isEncrypted(h)
            } ?: false
        }

    suspend fun import(
        ctx: Context,
        uri: Uri,
        store: Store,
        media: Media,
        password: CharArray? = null,
    ): Int =
        withContext(Dispatchers.IO) {
            ctx.contentResolver.openInputStream(uri)?.use { read(it, store, media, password) }
                ?: throw IllegalStateException("无法读取文件")
        }

    suspend fun read(
        input: InputStream,
        store: Store,
        media: Media,
        password: CharArray? = null,
    ): Int {
        val ins = BufferedInputStream(input)
        ins.mark(16)
        val head = ByteArray(6)
        val n = ins.read(head)
        ins.reset()
        val encrypted = n == 6 && Crypto.isEncrypted(head)
        if (encrypted && password == null) throw NeedPassword()
        val source = if (encrypted) Crypto.decryptingStream(ins, password!!) else ins
        var json: JSONObject? = null
        try {
            ZipInputStream(source).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    when {
                        e.name == "miaoji.json" ->
                            json = JSONObject(zip.readBytes().decodeToString())
                        e.name.startsWith("img/") && !e.name.contains("..") ->
                            media.file(java.io.File(e.name).name).outputStream().use {
                                zip.copyTo(it)
                            }
                    }
                }
            }
        } catch (e: java.io.IOException) {
            if (encrypted && Crypto.isAuthFailure(e)) throw WrongPasswordException()
            throw e
        }
        val root =
            json?.takeIf { it.optString("format") == "miaoji" }
                ?: throw IllegalStateException(if (encrypted) "密码不正确，或文件已损坏" else "不是喵记备份文件")
        fun arr(k: String) = root.optJSONArray(k) ?: JSONArray()
        val notes =
            (0 until arr("notes").length()).map {
                val o = arr("notes").getJSONObject(it)
                Note.fromJson(o.getString("id"), o.optLong("updated"), o)
            }
        val folders =
            (0 until arr("folders").length()).map {
                val o = arr("folders").getJSONObject(it)
                Folder.fromJson(o.getString("id"), o.optLong("updated"), false, o)
            }
        val todos =
            (0 until arr("todos").length()).map {
                val o = arr("todos").getJSONObject(it)
                Todo.fromJson(o.getString("id"), o.optLong("updated"), false, o)
            }
        store.importAll(notes, folders, todos)
        return notes.size
    }

    fun markdown(note: Note): String = buildString {
        if (note.title.isNotBlank()) append("# ").append(note.title).append("\n\n")
        append(note.body)
    }
}
