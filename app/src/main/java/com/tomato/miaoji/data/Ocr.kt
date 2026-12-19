package com.tomato.miaoji.data

import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.tomato.miaoji.BuildConfig
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject

// 拍照识字：联网时先把压缩后的照片交给云端识字服务（PP-OCR，识别完即丢弃，不保存），
// 云端繁忙、超时或没网时改用手机里的 ML Kit 离线识别。两条路都按文字的位置重排版面。
object Ocr {
    enum class Source {
        Cloud,
        Device,
    }

    data class Result(val text: String, val source: Source)

    private val client by lazy {
        TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    }

    suspend fun recognize(
        ctx: Context,
        bmp: Bitmap,
        cloud: Boolean,
        log: (String) -> Unit = {},
    ): Result {
        if (cloud && online(ctx)) {
            val t0 = System.currentTimeMillis()
            val r = runCatching { cloud(bmp) }
            r.onSuccess { text ->
                    log("云端识字 ${System.currentTimeMillis() - t0}ms，${text.length} 字")
                    if (text.isNotBlank()) return Result(text, Source.Cloud)
                }
                .onFailure {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    log("云端识字失败，改用本机：${it.javaClass.simpleName} ${it.message}")
                }
        }
        return Result(device(bmp), Source.Device)
    }

    private fun online(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    // 上传前压缩：长边不超过 UPLOAD_SIDE，JPEG 逐级降质直到不超过 UPLOAD_LIMIT，一般 200 到 500 KB
    fun jpeg(src: Bitmap): ByteArray {
        val side = max(src.width, src.height)
        val bmp =
            if (side > UPLOAD_SIDE)
                Bitmap.createScaledBitmap(
                    src,
                    src.width * UPLOAD_SIDE / side,
                    src.height * UPLOAD_SIDE / side,
                    true,
                )
            else src
        var q = 84
        var bytes: ByteArray
        do {
            bytes =
                ByteArrayOutputStream()
                    .also { bmp.compress(Bitmap.CompressFormat.JPEG, q, it) }
                    .toByteArray()
            q -= 8
        } while (bytes.size > UPLOAD_LIMIT && q >= 52)
        if (bmp !== src) bmp.recycle()
        return bytes
    }

    private suspend fun cloud(bmp: Bitmap): String =
        withContext(Dispatchers.IO) {
            val body = jpeg(bmp)
            val c =
                (URL(BuildConfig.API_BASE.trimEnd('/') + "/ocr").openConnection()
                        as HttpURLConnection)
                    .apply {
                        requestMethod = "POST"
                        connectTimeout = CONNECT_MS
                        readTimeout = READ_MS
                        doOutput = true
                        setFixedLengthStreamingMode(body.size)
                        setRequestProperty("Content-Type", "image/jpeg")
                        setRequestProperty("Accept", "application/json")
                    }
            try {
                c.outputStream.use { it.write(body) }
                val code = c.responseCode
                val text =
                    (if (code < 400) c.inputStream else c.errorStream)
                        ?.use { it.readBytes().decodeToString() }
                        .orEmpty()
                val json = JSONObject(text)
                if (code != 200 || !json.optBoolean("ok"))
                    error("http_$code ${json.optString("code")}")
                json.optString("text")
            } finally {
                c.disconnect()
            }
        }

    suspend fun device(bmp: Bitmap): String {
        val lines: List<Item> = suspendCancellableCoroutine { cont ->
            client
                .process(InputImage.fromBitmap(bmp, 0))
                .addOnSuccessListener { r ->
                    cont.resume(
                        r.textBlocks
                            .flatMap { b -> b.lines }
                            .mapNotNull { l ->
                                val box = l.boundingBox ?: return@mapNotNull null
                                Item(
                                    l.text.trim(),
                                    box.left.toFloat(),
                                    box.top.toFloat(),
                                    box.right.toFloat(),
                                    box.bottom.toFloat(),
                                )
                            }
                            .filter { it.text.isNotEmpty() }
                    )
                }
                .addOnFailureListener { cont.resumeWithException(it) }
        }
        return withContext(Dispatchers.Default) { layout(rows(lines)) }
    }

    // ---------- 版面重排（与云端 server/ocr/server.py 同一套规则） ----------

    data class Item(val text: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

    data class Row(
        val text: String,
        val x0: Float,
        val x1: Float,
        val cy: Float,
        val cs: Float,
        val first: String,
    )

    private fun isCjk(c: Char): Boolean {
        val s = Character.UnicodeScript.of(c.code)
        return s == Character.UnicodeScript.HAN ||
            s == Character.UnicodeScript.HIRAGANA ||
            s == Character.UnicodeScript.KATAKANA ||
            c in "，。！？；：、“”‘’（）《》【】…—「」『』"
    }

    private fun weighted(t: String): Float =
        max(0.5f, t.sumOf { c -> if (isCjk(c)) 1.0 else if (c == ' ') 0.3 else 0.55 }.toFloat())

    private fun join(a: String, b: String): String =
        when {
            a.isEmpty() -> b
            b.isEmpty() -> a
            a.endsWith("-") && a.length > 1 && a[a.length - 2].isLetter() && b.first().isLetter() ->
                a.dropLast(1) + b
            isCjk(a.last()) || isCjk(b.first()) -> a + b
            else -> "$a $b"
        }

    private fun pct(v: List<Float>, p: Float): Float {
        if (v.isEmpty()) return 0f
        val s = v.sorted()
        return s[((s.size - 1) * p).toInt().coerceIn(0, s.size - 1)]
    }

    // 文字框按纵向重叠合成一行，同一行按横向排，隔得远的留两个空格
    fun rows(items: List<Item>): List<Row> {
        data class R(val items: MutableList<Item>, var y0: Float, var y1: Float)
        val rs = mutableListOf<R>()
        for (it in items.sortedBy { (it.y0 + it.y1) / 2 }) {
            val h = it.y1 - it.y0
            val hit =
                rs.takeLast(3).firstOrNull { r ->
                    min(r.y1, it.y1) - max(r.y0, it.y0) > 0.6f * min(h, r.y1 - r.y0)
                }
            if (hit != null) {
                hit.items += it
                hit.y0 = min(hit.y0, it.y0)
                hit.y1 = max(hit.y1, it.y1)
            } else rs += R(mutableListOf(it), it.y0, it.y1)
        }
        return rs.map { r ->
                val parts = r.items.sortedBy { it.x0 }
                val first = parts.first()
                val cs0 = (first.x1 - first.x0) / weighted(first.text)
                val sb = StringBuilder(first.text)
                parts.zipWithNext().forEach { (p, c) ->
                    val gap = c.x0 - p.x1
                    sb.append(
                        when {
                            gap > 2.5f * cs0 -> "  "
                            sb.isNotEmpty() &&
                                isCjk(sb.last()) &&
                                c.text.isNotEmpty() &&
                                isCjk(c.text.first()) -> ""
                            else -> " "
                        }
                    )
                    sb.append(c.text)
                }
                val width = parts.sumOf { (it.x1 - it.x0).toDouble() }.toFloat()
                Row(
                    sb.toString().trim(),
                    first.x0,
                    parts.last().x1,
                    (r.y0 + r.y1) / 2,
                    width / weighted(parts.joinToString("") { it.text }),
                    first.text,
                )
            }
            .sortedBy { it.cy }
    }

    private val listRe =
        Regex(
            """^(\d{1,3}[.、)）]|[（(]\d{1,3}[)）]|[•·●○◦▪■\-*]|[□☐☑✓√✔]|[（(]?[一二三四五六七八九十]{1,3}[、.）)])\s*"""
        )
    private const val END = "。！？!?；;」』”\"…"

    private fun normalize(t: String, m: MatchResult): String {
        val mark = m.groupValues[1].trim()
        val rest = t.substring(m.range.last + 1).trim()
        return when {
            mark in listOf("□", "☐") -> "- [ ] $rest"
            mark in listOf("☑", "✓", "√", "✔") -> "- [x] $rest"
            mark in listOf("•", "·", "●", "○", "◦", "▪", "■", "-", "*") -> "- $rest"
            else -> "$mark $rest"
        }
    }

    // “□”常被认成“口”：行首是口、行很短、上下有左对齐的短行时，当作复选框
    private fun checkbox(rows: List<Row>, i: Int, right: Float, cs: Float): Boolean {
        val r = rows[i]
        val t = r.text
        if (t.startsWith("□") || t.startsWith("☐")) return true
        if (!t.startsWith("口") || t.length > 24 || t.length < 3 || r.x1 > right - 3 * cs)
            return false
        if (r.first == "口") return true
        return listOf(i - 1, i + 1).any { j ->
            j in rows.indices &&
                kotlin.math.abs(rows[j].x0 - r.x0) < 0.8f * cs &&
                rows[j].x1 < right - 3 * cs
        }
    }

    // 行 → 段落：看行距、缩进、行尾有没有写到右边界、序号与标题字号
    fun layout(rows: List<Row>): String {
        if (rows.isEmpty()) return ""
        val cs =
            pct(
                    rows
                        .filter { weighted(it.text) >= 4 }
                        .map { it.cs }
                        .ifEmpty { rows.map { it.cs } },
                    0.5f,
                )
                .takeIf { it > 0 } ?: 1f
        val left = pct(rows.map { it.x0 }, 0.1f)
        val right = pct(rows.map { it.x1 }, 0.9f)
        val pitches = rows.zipWithNext().map { (a, b) -> b.cy - a.cy }.filter { it > 0 }
        val pitch = if (pitches.isEmpty()) cs * 1.6f else pct(pitches, 0.25f)

        data class Block(val kind: Int, var text: String, val x0: Float)
        val blocks = mutableListOf<Block>()
        var cur: Block? = null
        rows.forEachIndexed { i, r ->
            val t = r.text
            val prev = rows.getOrNull(i - 1)
            val far = prev != null && r.cy - prev.cy > 1.38f * pitch
            val heading = r.cs > 1.3f * cs && weighted(t) <= 30 && t.last() !in END && rows.size > 2
            val box = checkbox(rows, i, right, cs)
            val m = if (box) null else listRe.find(t)
            val indent = r.x0 - left > 1.2f * cs
            val prevShort = prev != null && prev.x1 < right - 2.5f * cs
            val item = if (box) "- [ ] " + t.drop(1).trim() else m?.let { normalize(t, it) }
            val c = cur
            val new =
                when {
                    c == null || heading || c.kind == HEADING || item != null || far -> true
                    c.kind == LIST -> !(r.x0 > c.x0 + 0.8f * cs && !prevShort)
                    indent -> true
                    prevShort ->
                        if (c.text.lastOrNull()?.let { it in END } == true) true
                        else {
                            c.text += "\n" + t
                            return@forEachIndexed
                        }
                    else -> false
                }
            if (new) {
                cur =
                    when {
                        heading && item == null -> Block(HEADING, t, r.x0)
                        item != null -> Block(LIST, item, r.x0)
                        else -> Block(PARA, t, r.x0)
                    }.also { blocks += it }
            } else c!!.text = join(c.text, t)
        }
        val sb = StringBuilder()
        blocks.forEachIndexed { i, b ->
            if (i > 0) sb.append(if (blocks[i - 1].kind == LIST && b.kind == LIST) "\n" else "\n\n")
            sb.append(if (b.kind == HEADING) "## " + b.text else b.text)
        }
        return sb.toString().trim()
    }

    private const val PARA = 0
    private const val LIST = 1
    private const val HEADING = 2

    // 识字请求令牌：上传照片的长边与大小上限、连接与读取超时（超时就改用本机，不让人干等）
    private const val UPLOAD_SIDE = 1600
    private const val UPLOAD_LIMIT = 600_000
    private const val CONNECT_MS = 5_000
    private const val READ_MS = 25_000
}
