package com.tomato.miaoji.data

import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Clipping(val url: String, val title: String, val site: String, val summary: String) {
    fun toMarkdown(note: String): String = buildString {
        if (note.isNotBlank()) append(note.trim()).append("\n\n")
        append("[").append(title.ifBlank { url }).append("](").append(url).append(")\n")
        if (summary.isNotBlank()) append("\n> ").append(summary.replace("\n", " ")).append("\n")
        append("\n#剪藏")
        if (site.isNotBlank()) append("  来源：").append(site)
    }
}

// 网页剪藏：分享链接时读取页面标题、站点名和摘要
object Clip {
    private val urlRe = Regex("""https?://[^\s<>"'，。！？）]+""")

    fun firstUrl(text: String): String? = urlRe.find(text)?.value?.trimEnd('.', ',', ')', '】')

    suspend fun fetch(url: String): Clipping =
        withContext(Dispatchers.IO) {
            var target = url
            var conn: HttpURLConnection
            var hops = 0
            while (true) {
                conn =
                    (URL(target).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8000
                        readTimeout = 8000
                        instanceFollowRedirects = false
                        setRequestProperty(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131 Mobile Safari/537.36",
                        )
                        setRequestProperty("Accept", "text/html,application/xhtml+xml")
                    }
                val code = conn.responseCode
                if (code in 300..399 && hops < 5) {
                    val loc = conn.getHeaderField("Location") ?: break
                    target = URL(URL(target), loc).toString()
                    hops++
                    conn.disconnect()
                    continue
                }
                if (code !in 200..299) {
                    conn.disconnect()
                    throw IllegalStateException("网页返回 $code")
                }
                break
            }
            val type = conn.contentType.orEmpty()
            if (type.isNotEmpty() && !type.contains("html")) {
                conn.disconnect()
                throw IllegalStateException("链接不是网页")
            }
            val bytes =
                conn.inputStream.use { s ->
                    val buf = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (buf.size() < 512 * 1024) {
                        val r = s.read(chunk)
                        if (r < 0) break
                        buf.write(chunk, 0, r)
                    }
                    buf.toByteArray()
                }
            conn.disconnect()
            val charset =
                Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(type)?.groupValues?.get(1)
                    ?: Regex("""<meta[^>]+charset=["']?([\w-]+)""", RegexOption.IGNORE_CASE)
                        .find(String(bytes, Charsets.ISO_8859_1))
                        ?.groupValues
                        ?.get(1)
                    ?: "UTF-8"
            val html =
                String(bytes, runCatching { Charset.forName(charset) }.getOrDefault(Charsets.UTF_8))
            parse(target, html)
        }

    fun parse(url: String, html: String): Clipping {
        fun meta(vararg keys: String): String? {
            for (k in keys) {
                val a =
                    Regex(
                            """<meta[^>]+(?:property|name)=["']$k["'][^>]*content=["']([^"']*)["']""",
                            RegexOption.IGNORE_CASE,
                        )
                        .find(html)
                        ?: Regex(
                                """<meta[^>]+content=["']([^"']*)["'][^>]*(?:property|name)=["']$k["']""",
                                RegexOption.IGNORE_CASE,
                            )
                            .find(html)
                val v = a?.groupValues?.get(1)?.let(::decode)?.trim()
                if (!v.isNullOrEmpty()) return v
            }
            return null
        }
        val title =
            meta("og:title", "twitter:title")
                ?: Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
                    .find(html)
                    ?.groupValues
                    ?.get(1)
                    ?.let(::decode)
                    ?.trim()
                    ?.replace(Regex("\\s+"), " ")
                ?: ""
        val site =
            meta("og:site_name")
                ?: runCatching { URL(url).host.removePrefix("www.") }.getOrDefault("")
        val summary =
            meta("og:description", "description", "twitter:description").orEmpty().take(200)
        return Clipping(url, title.take(120), site, summary)
    }

    private fun decode(s: String): String =
        s.replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("&#(\\d+);")) { m ->
                m.groupValues[1].toIntOrNull()?.let { String(Character.toChars(it)) } ?: m.value
            }
}
