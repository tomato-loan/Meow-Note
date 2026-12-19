package com.tomato.miaoji.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class Db(ctx: Context) : SQLiteOpenHelper(ctx, "miaoji.db", null, 3) {
    override fun onConfigure(db: SQLiteDatabase) {
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE notes(id TEXT PRIMARY KEY, title TEXT, body TEXT, folder TEXT, color INTEGER,
            pinned INTEGER, starred INTEGER, secret INTEGER, remind INTEGER, created INTEGER, updated INTEGER,
            trashed INTEGER, dirty INTEGER, bg TEXT DEFAULT '')"""
        )
        db.execSQL(
            """CREATE TABLE folders(id TEXT PRIMARY KEY, name TEXT, icon INTEGER, ord INTEGER, updated INTEGER,
            deleted INTEGER, dirty INTEGER)"""
        )
        db.execSQL(
            """CREATE TABLE todos(id TEXT PRIMARY KEY, text TEXT, done INTEGER, due INTEGER, important INTEGER,
            created INTEGER, done_at INTEGER, updated INTEGER, deleted INTEGER, dirty INTEGER, steps TEXT DEFAULT '')"""
        )
        revisions(db)
    }

    private fun revisions(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS revisions(id INTEGER PRIMARY KEY AUTOINCREMENT, note TEXT, at INTEGER, title TEXT, body TEXT)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS rev_note ON revisions(note, at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE todos ADD COLUMN steps TEXT DEFAULT ''")
            revisions(db)
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE notes ADD COLUMN bg TEXT DEFAULT ''")
    }
}

private fun Cursor.str(c: String) = getString(getColumnIndexOrThrow(c)) ?: ""

private fun Cursor.long(c: String) = getLong(getColumnIndexOrThrow(c))

private fun Cursor.int(c: String) = getInt(getColumnIndexOrThrow(c))

private fun Cursor.bool(c: String) = getInt(getColumnIndexOrThrow(c)) != 0

private fun Boolean.i() = if (this) 1 else 0

private const val REVISION_GAP = 10 * 60_000L

class Store(ctx: Context, private val trashDays: () -> Int = { 30 }) {
    private val db = Db(ctx)
    // 单线程串行读写，避免并发 reload 覆盖较新的快照
    private val dbThread = Dispatchers.IO.limitedParallelism(1)
    private val io = CoroutineScope(SupervisorJob() + dbThread)

    private val _notes = MutableStateFlow<List<Note>>(emptyList())
    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    private val _todos = MutableStateFlow<List<Todo>>(emptyList())
    private val _loaded = MutableStateFlow(false)
    val notes: StateFlow<List<Note>> = _notes.asStateFlow()
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()
    val todos: StateFlow<List<Todo>> = _todos.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    var onChange: (() -> Unit)? = null

    private val _loadFailed = MutableStateFlow(false)
    val loadFailed = _loadFailed.asStateFlow()

    init {
        load()
    }

    fun load() {
        _loadFailed.value = false
        io.launch {
            runCatching { purgeTrash() }
            try {
                reload()
                _loaded.value = true
            } catch (_: android.database.SQLException) {
                _loadFailed.value = true
            }
        }
    }

    private fun reload() {
        val r = db.readableDatabase
        _notes.value =
            r.rawQuery("SELECT * FROM notes", null).use { c ->
                buildList {
                    while (c.moveToNext()) add(
                        Note(
                            id = c.str("id"),
                            title = c.str("title"),
                            body = c.str("body"),
                            folderId = c.str("folder").ifEmpty { null },
                            color = c.int("color"),
                            bg = c.str("bg"),
                            pinned = c.bool("pinned"),
                            starred = c.bool("starred"),
                            secret = c.bool("secret"),
                            remindAt = c.long("remind"),
                            created = c.long("created"),
                            updated = c.long("updated"),
                            trashedAt = c.long("trashed"),
                            dirty = c.bool("dirty"),
                        )
                    )
                }
            }
        _folders.value =
            r.rawQuery("SELECT * FROM folders WHERE deleted=0 ORDER BY ord, name", null).use { c ->
                buildList {
                    while (c.moveToNext()) add(
                        Folder(
                            c.str("id"),
                            c.str("name"),
                            c.int("icon"),
                            c.int("ord"),
                            c.long("updated"),
                            false,
                            c.bool("dirty"),
                        )
                    )
                }
            }
        _todos.value =
            r.rawQuery("SELECT * FROM todos WHERE deleted=0", null).use { c ->
                buildList {
                    while (c.moveToNext()) add(
                        Todo(
                            c.str("id"),
                            c.str("text"),
                            c.bool("done"),
                            c.long("due"),
                            c.bool("important"),
                            c.long("created"),
                            c.long("done_at"),
                            c.long("updated"),
                            false,
                            c.bool("dirty"),
                            Todo.decodeSteps(c.str("steps")),
                        )
                    )
                }
            }
    }

    private fun noteValues(n: Note) =
        ContentValues().apply {
            put("id", n.id)
            put("title", n.title)
            put("body", n.body)
            put("folder", n.folderId ?: "")
            put("color", n.color)
            put("bg", n.bg)
            put("pinned", n.pinned.i())
            put("starred", n.starred.i())
            put("secret", n.secret.i())
            put("remind", n.remindAt)
            put("created", n.created)
            put("updated", n.updated)
            put("trashed", n.trashedAt)
            put("dirty", n.dirty.i())
        }

    private fun folderValues(f: Folder) =
        ContentValues().apply {
            put("id", f.id)
            put("name", f.name)
            put("icon", f.icon)
            put("ord", f.order)
            put("updated", f.updated)
            put("deleted", f.deleted.i())
            put("dirty", f.dirty.i())
        }

    private fun todoValues(t: Todo) =
        ContentValues().apply {
            put("id", t.id)
            put("text", t.text)
            put("done", t.done.i())
            put("due", t.dueAt)
            put("important", t.important.i())
            put("created", t.created)
            put("done_at", t.doneAt)
            put("updated", t.updated)
            put("deleted", t.deleted.i())
            put("dirty", t.dirty.i())
            put("steps", Todo.encodeSteps(t.steps))
        }

    private fun write(local: Boolean = true, block: SQLiteDatabase.() -> Unit) {
        io.launch {
            val w = db.writableDatabase
            w.beginTransaction()
            try {
                w.block()
                w.setTransactionSuccessful()
            } finally {
                w.endTransaction()
            }
            reload()
            if (local) onChange?.invoke()
        }
    }

    fun note(id: String): Note? = _notes.value.firstOrNull { it.id == id }

    fun saveNote(n: Note, keepTime: Boolean = false) {
        val prev = note(n.id)
        val stamped =
            n.copy(updated = if (keepTime) n.updated else System.currentTimeMillis(), dirty = true)
        _notes.value = _notes.value.filterNot { it.id == n.id } + stamped
        write {
            if (prev != null && (prev.title != n.title || prev.body != n.body))
                snapshot(this, prev, force = false)
            insertWithOnConflict(
                "notes",
                null,
                noteValues(stamped),
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
    }

    // 版本历史：内容变化且距上次快照超过 10 分钟时，保存修改前的版本；每条笔记最多 60 个
    private fun snapshot(w: SQLiteDatabase, n: Note, force: Boolean) {
        if (n.isEmpty) return
        val last =
            w.rawQuery(
                    "SELECT at, title, body FROM revisions WHERE note=? ORDER BY at DESC LIMIT 1",
                    arrayOf(n.id),
                )
                .use { c ->
                    if (c.moveToFirst())
                        Triple(c.getLong(0), c.getString(0 + 1) ?: "", c.getString(2) ?: "")
                    else null
                }
        if (last != null && last.second == n.title && last.third == n.body) return
        if (
            !force &&
                last != null &&
                n.updated - last.first < REVISION_GAP &&
                System.currentTimeMillis() - last.first < REVISION_GAP
        )
            return
        w.insert(
            "revisions",
            null,
            ContentValues().apply {
                put("note", n.id)
                put("at", n.updated)
                put("title", n.title)
                put("body", n.body)
            },
        )
        w.execSQL(
            "DELETE FROM revisions WHERE note=? AND id NOT IN (SELECT id FROM revisions WHERE note=? ORDER BY at DESC LIMIT 60)",
            arrayOf(n.id, n.id),
        )
    }

    // 在整体改写（整理、合并、恢复版本）之前强制留一个版本
    fun checkpoint(id: String) {
        val n = note(id) ?: return
        write(local = false) { snapshot(this, n, force = true) }
    }

    suspend fun revisions(id: String): List<Revision> =
        withContext(dbThread) {
            db.readableDatabase
                .rawQuery(
                    "SELECT id, at, title, body FROM revisions WHERE note=? ORDER BY at DESC",
                    arrayOf(id),
                )
                .use { c ->
                    buildList {
                        while (c.moveToNext()) add(
                            Revision(
                                c.getLong(0),
                                id,
                                c.getLong(1),
                                c.getString(2) ?: "",
                                c.getString(3) ?: "",
                            )
                        )
                    }
                }
        }

    suspend fun revisionCount(): Int =
        withContext(dbThread) {
            db.readableDatabase.rawQuery("SELECT COUNT(*) FROM revisions", null).use { c ->
                if (c.moveToFirst()) c.getInt(0) else 0
            }
        }

    // 所有相关正文与历史版本一起提交。同步或编辑抢先改了正文时整批取消，撤销也不能覆盖新内容。
    suspend fun editTags(edits: List<TagEdit>) =
        withContext(dbThread) {
            val w = db.writableDatabase
            val now = System.currentTimeMillis()
            w.beginTransaction()
            try {
                for ((note, body) in edits) {
                    val values =
                        ContentValues().apply {
                            put("body", body)
                            put("dirty", 1)
                            put("updated", now)
                        }
                    val changed =
                        w.update(
                            "notes",
                            values,
                            "id=? AND body=? AND secret=? AND trashed=0",
                            arrayOf(note.id, note.body, note.secret.i().toString()),
                        )
                    if (changed != 1) throw TagConflict()
                    snapshot(w, note, force = true)
                }
                w.setTransactionSuccessful()
            } finally {
                w.endTransaction()
            }
            reload()
            onChange?.invoke()
            Unit
        }

    fun updateNotes(ids: Collection<String>, change: (Note) -> Note) {
        val now = System.currentTimeMillis()
        val changed =
            _notes.value
                .filter { it.id in ids }
                .map { change(it).copy(updated = now, dirty = true) }
        if (changed.isEmpty()) return
        _notes.value = _notes.value.filterNot { it.id in ids } + changed
        write {
            changed.forEach {
                insertWithOnConflict("notes", null, noteValues(it), SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }

    fun trash(ids: Collection<String>) =
        updateNotes(ids) { it.copy(trashedAt = System.currentTimeMillis(), pinned = false) }

    fun restore(ids: Collection<String>) = updateNotes(ids) { it.copy(trashedAt = 0) }

    fun destroy(ids: Collection<String>) {
        // 永久删除保留墓碑，便于同步到其他设备
        updateNotes(ids) { it.copy(title = "", body = "", trashedAt = -1) }
        write(local = false) { ids.forEach { delete("revisions", "note=?", arrayOf(it)) } }
    }

    // 回收站按设置的天数自动清理，0 表示不自动清理
    private fun purgeTrash() {
        val days = trashDays()
        if (days <= 0) return
        val limit = System.currentTimeMillis() - days * 86_400_000L
        val w = db.writableDatabase
        w.execSQL(
            "UPDATE notes SET title='', body='', trashed=-1, dirty=1, updated=? WHERE trashed>0 AND trashed<?",
            arrayOf(System.currentTimeMillis(), limit),
        )
        w.execSQL("DELETE FROM revisions WHERE note IN (SELECT id FROM notes WHERE trashed=-1)")
    }

    fun purgeNow() = io.launch {
        purgeTrash()
        reload()
        onChange?.invoke()
    }

    fun dbBytes(): Long = runCatching {
        java.io.File(db.readableDatabase.path).length()
    }.getOrDefault(0)

    fun saveFolder(f: Folder) {
        val s = f.copy(updated = System.currentTimeMillis(), dirty = true)
        _folders.value =
            (_folders.value.filterNot { it.id == f.id } + s)
                .filterNot { it.deleted }
                .sortedBy { it.order }
        write {
            insertWithOnConflict("folders", null, folderValues(s), SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun deleteFolder(f: Folder) {
        updateNotes(_notes.value.filter { it.folderId == f.id }.map { it.id }) {
            it.copy(folderId = null)
        }
        saveFolder(f.copy(deleted = true))
    }

    fun saveTodo(t: Todo) {
        val s = t.copy(updated = System.currentTimeMillis(), dirty = true)
        _todos.value = (_todos.value.filterNot { it.id == t.id } + s).filterNot { it.deleted }
        write {
            insertWithOnConflict("todos", null, todoValues(s), SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun deleteTodos(ids: Collection<String>) {
        val now = System.currentTimeMillis()
        val gone =
            _todos.value
                .filter { it.id in ids }
                .map { it.copy(deleted = true, updated = now, dirty = true) }
        _todos.value = _todos.value.filterNot { it.id in ids }
        write {
            gone.forEach {
                insertWithOnConflict("todos", null, todoValues(it), SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }

    suspend fun dirty(): Triple<List<Note>, List<Folder>, List<Todo>> =
        withContext(dbThread) {
            val r = db.readableDatabase
            val folders =
                r.rawQuery("SELECT * FROM folders WHERE dirty=1", null).use { c ->
                    buildList {
                        while (c.moveToNext()) add(
                            Folder(
                                c.str("id"),
                                c.str("name"),
                                c.int("icon"),
                                c.int("ord"),
                                c.long("updated"),
                                c.bool("deleted"),
                                true,
                            )
                        )
                    }
                }
            val todos =
                r.rawQuery("SELECT * FROM todos WHERE dirty=1", null).use { c ->
                    buildList {
                        while (c.moveToNext()) add(
                            Todo(
                                c.str("id"),
                                c.str("text"),
                                c.bool("done"),
                                c.long("due"),
                                c.bool("important"),
                                c.long("created"),
                                c.long("done_at"),
                                c.long("updated"),
                                c.bool("deleted"),
                                true,
                                Todo.decodeSteps(c.str("steps")),
                            )
                        )
                    }
                }
            Triple(_notes.value.filter { it.dirty }, folders, todos)
        }

    suspend fun markClean(
        notes: Map<String, Long>,
        folders: Map<String, Long>,
        todos: Map<String, Long>,
    ) =
        withContext(dbThread) {
            val w = db.writableDatabase
            w.beginTransaction()
            try {
                notes.forEach { (id, u) ->
                    w.execSQL("UPDATE notes SET dirty=0 WHERE id=? AND updated=?", arrayOf(id, u))
                }
                folders.forEach { (id, u) ->
                    w.execSQL("UPDATE folders SET dirty=0 WHERE id=? AND updated=?", arrayOf(id, u))
                }
                todos.forEach { (id, u) ->
                    w.execSQL("UPDATE todos SET dirty=0 WHERE id=? AND updated=?", arrayOf(id, u))
                }
                w.execSQL("DELETE FROM folders WHERE deleted=1 AND dirty=0")
                w.execSQL("DELETE FROM todos WHERE deleted=1 AND dirty=0")
                w.setTransactionSuccessful()
            } finally {
                w.endTransaction()
            }
            reload()
        }

    suspend fun applyRemote(notes: List<Note>, folders: List<Folder>, todos: List<Todo>) =
        withContext(dbThread) {
            val w = db.writableDatabase
            w.beginTransaction()
            try {
                fun newer(table: String, id: String, updated: Long): Boolean =
                    w.rawQuery("SELECT updated, dirty FROM $table WHERE id=?", arrayOf(id)).use { c
                        ->
                        !c.moveToFirst() ||
                            c.getLong(0) < updated ||
                            (c.getLong(0) == updated && c.getInt(1) == 0)
                    }
                notes.forEach {
                    if (newer("notes", it.id, it.updated))
                        w.insertWithOnConflict(
                            "notes",
                            null,
                            noteValues(it),
                            SQLiteDatabase.CONFLICT_REPLACE,
                        )
                }
                folders.forEach {
                    if (newer("folders", it.id, it.updated)) {
                        if (it.deleted) w.delete("folders", "id=?", arrayOf(it.id))
                        else
                            w.insertWithOnConflict(
                                "folders",
                                null,
                                folderValues(it),
                                SQLiteDatabase.CONFLICT_REPLACE,
                            )
                    }
                }
                todos.forEach {
                    if (newer("todos", it.id, it.updated)) {
                        if (it.deleted) w.delete("todos", "id=?", arrayOf(it.id))
                        else
                            w.insertWithOnConflict(
                                "todos",
                                null,
                                todoValues(it),
                                SQLiteDatabase.CONFLICT_REPLACE,
                            )
                    }
                }
                w.setTransactionSuccessful()
            } finally {
                w.endTransaction()
            }
            reload()
        }

    suspend fun markAllDirty() =
        withContext(dbThread) {
            val w = db.writableDatabase
            w.execSQL("UPDATE notes SET dirty=1")
            w.execSQL("UPDATE folders SET dirty=1")
            w.execSQL("UPDATE todos SET dirty=1")
            reload()
        }

    suspend fun wipe() =
        withContext(dbThread) {
            val w = db.writableDatabase
            w.execSQL("DELETE FROM notes")
            w.execSQL("DELETE FROM folders")
            w.execSQL("DELETE FROM todos")
            w.execSQL("DELETE FROM revisions")
            reload()
        }

    suspend fun importAll(
        notes: List<Note>,
        folders: List<Folder>,
        todos: List<Todo>,
        dirty: Boolean = true,
    ) =
        withContext(dbThread) {
            val w = db.writableDatabase
            w.beginTransaction()
            try {
                folders.forEach {
                    w.insertWithOnConflict(
                        "folders",
                        null,
                        folderValues(it.copy(dirty = dirty)),
                        SQLiteDatabase.CONFLICT_REPLACE,
                    )
                }
                notes.forEach {
                    w.insertWithOnConflict(
                        "notes",
                        null,
                        noteValues(it.copy(dirty = dirty)),
                        SQLiteDatabase.CONFLICT_REPLACE,
                    )
                }
                todos.forEach {
                    w.insertWithOnConflict(
                        "todos",
                        null,
                        todoValues(it.copy(dirty = dirty)),
                        SQLiteDatabase.CONFLICT_REPLACE,
                    )
                }
                w.setTransactionSuccessful()
            } finally {
                w.endTransaction()
            }
            reload()
            onChange?.invoke()
        }
}
