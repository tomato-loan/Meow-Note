package com.tomato.miaoji.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ImportReport(val notes: Int, val images: Int, val folders: Int, val skipped: Int)

// 从系统文件选择器选中的目录或文件导入 Markdown；子目录名作为文件夹，图片按文件名匹配
class Importer(private val ctx: Context, private val store: Store, private val media: Media) {
    private data class Doc(
        val uri: Uri,
        val name: String,
        val path: List<String>,
        val modified: Long,
    )

    private fun walk(tree: Uri): List<Doc> {
        val out = ArrayList<Doc>()
        fun visit(docId: String, path: List<String>, depth: Int) {
            if (depth > 8 || out.size > 5000) return
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
            ctx.contentResolver
                .query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    ),
                    null,
                    null,
                    null,
                )
                ?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0)
                        val name = c.getString(1) ?: continue
                        val mime = c.getString(2) ?: ""
                        if (name.startsWith(".")) continue
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR)
                            visit(id, path + name, depth + 1)
                        else
                            out +=
                                Doc(
                                    DocumentsContract.buildDocumentUriUsingTree(tree, id),
                                    name,
                                    path,
                                    c.getLong(3),
                                )
                    }
                }
        }
        visit(DocumentsContract.getTreeDocumentId(tree), emptyList(), 0)
        return out
    }

    private fun nameOf(uri: Uri): String =
        ctx.contentResolver
            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "笔记.md"

    suspend fun fromTree(tree: Uri): ImportReport =
        withContext(Dispatchers.IO) {
            run(walk(tree))
        }

    suspend fun fromFiles(uris: List<Uri>): ImportReport =
        withContext(Dispatchers.IO) {
            run(uris.map { Doc(it, nameOf(it), emptyList(), 0) })
        }

    private suspend fun run(docs: List<Doc>): ImportReport {
        val md = docs.filter {
            it.name.endsWith(".md", true) ||
                it.name.endsWith(".markdown", true) ||
                it.name.endsWith(".txt", true)
        }
        if (md.isEmpty()) throw IllegalStateException("所选位置没有 .md 或 .txt 文件")
        val images = docs.filter { MdImport.isImage(it.name) }.associateBy { it.name.lowercase() }
        val copied = HashMap<String, String>()
        val folders = store.folders.value.associateBy { it.name }.toMutableMap()
        var newFolders = 0
        var skipped = 0
        val notes = ArrayList<Note>()
        val existing =
            store.notes.value
                .filter { it.trashedAt == 0L }
                .map { it.title to it.body.length }
                .toHashSet()
        for (d in md) {
            val raw = runCatching {
                ctx.contentResolver.openInputStream(d.uri)?.use { it.readBytes().decodeToString() }
            }.getOrNull()
            if (raw == null || raw.length > 2_000_000) {
                skipped++
                continue
            }
            val p =
                MdImport.parse(d.name, raw) { ref ->
                    copied[ref.lowercase()]
                        ?: images[ref.lowercase()]?.let { doc ->
                            runCatching { media.importSync(doc.uri) }
                                .getOrNull()
                                ?.also { copied[ref.lowercase()] = it }
                        }
                }
            if (p.title to p.body.length in existing) {
                skipped++
                continue
            }
            val folderName = d.path.firstOrNull()
            val folderId = folderName?.let { name ->
                folders[name]?.id
                    ?: Folder(name = name.take(20), order = folders.size)
                        .also { f ->
                            store.saveFolder(f)
                            folders[name] = f
                            newFolders++
                        }
                        .id
            }
            val t = p.created ?: d.modified.takeIf { it > 0 } ?: System.currentTimeMillis()
            notes +=
                Note(
                    title = p.title.take(80),
                    body = p.body,
                    folderId = folderId,
                    created = t,
                    updated = maxOf(t, d.modified),
                )
        }
        store.importAll(notes, emptyList(), emptyList())
        return ImportReport(notes.size, copied.size, newFolders, skipped)
    }
}
