package com.tomato.miaoji.data

import android.util.Base64
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DavFile(val name: String, val size: Long, val modified: String)

class DavException(msg: String) : Exception(msg)

// 最小 WebDAV 客户端：系统 HttpURLConnection 不允许 PROPFIND、MKCOL，这里直接按 HTTP/1.1 收发
class WebDav(base: String, private val user: String, private val pass: String) {
    private val root: URI = URI(base.trim().let { if (it.endsWith("/")) it else "$it/" })

    init {
        if (root.scheme !in setOf("http", "https") || root.host.isNullOrEmpty())
            throw DavException("地址需以 http:// 或 https:// 开头")
    }

    val secure
        get() = root.scheme == "https"

    private class Res(val code: Int, val headers: Map<String, String>, val body: ByteArray)

    private fun request(
        method: String,
        path: String,
        headers: Map<String, String> = emptyMap(),
        body: (OutputStream) -> Unit = {},
        length: Long = 0,
        sink: OutputStream? = null,
    ): Res {
        val uri = root.resolve(path)
        val port = if (uri.port > 0) uri.port else if (uri.scheme == "https") 443 else 80
        val raw = Socket()
        raw.connect(InetSocketAddress(uri.host, port), 10_000)
        raw.soTimeout = 30_000
        val sock =
            if (uri.scheme == "https") {
                (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(raw, uri.host, port, true)
                    .also { s ->
                        (s as SSLSocket).startHandshake()
                        if (
                            !HttpsURLConnection.getDefaultHostnameVerifier()
                                .verify(uri.host, s.session)
                        ) {
                            s.close()
                            throw DavException("证书与域名不匹配")
                        }
                    }
            } else raw
        sock.use { s ->
            val out = s.getOutputStream().buffered()
            val target = (uri.rawPath ?: "/").ifEmpty { "/" } + (uri.rawQuery?.let { "?$it" } ?: "")
            val head =
                StringBuilder(
                    "$method $target HTTP/1.1\r\nHost: ${uri.host}${if (uri.port > 0) ":${uri.port}" else ""}\r\n"
                )
            head
                .append("Authorization: Basic ")
                .append(Base64.encodeToString("$user:$pass".toByteArray(), Base64.NO_WRAP))
                .append("\r\n")
            head.append("User-Agent: Miaoji\r\nConnection: close\r\nContent-Length: $length\r\n")
            headers.forEach { (k, v) -> head.append(k).append(": ").append(v).append("\r\n") }
            head.append("\r\n")
            out.write(head.toString().toByteArray())
            body(out)
            out.flush()
            val ins = BufferedInputStream(s.getInputStream())
            val status = line(ins) ?: throw DavException("服务器没有响应")
            val code =
                status.split(' ').getOrNull(1)?.toIntOrNull() ?: throw DavException("服务器响应格式不正确")
            val h = HashMap<String, String>()
            while (true) {
                val l = line(ins) ?: break
                if (l.isEmpty()) break
                val i = l.indexOf(':')
                if (i > 0) h[l.substring(0, i).trim().lowercase()] = l.substring(i + 1).trim()
            }
            val dest = if (sink != null && code in 200..299) sink else ByteArrayOutputStream()
            when {
                method == "HEAD" || code == 204 || code == 304 -> Unit
                h["transfer-encoding"]?.contains("chunked", true) == true -> chunked(ins, dest)
                h["content-length"] != null -> copy(ins, dest, h["content-length"]!!.toLong())
                else -> ins.copyTo(dest)
            }
            return Res(code, h, (dest as? ByteArrayOutputStream)?.toByteArray() ?: ByteArray(0))
        }
    }

    private fun line(ins: InputStream): String? {
        val b = ByteArrayOutputStream()
        while (true) {
            val c = ins.read()
            if (c < 0) return if (b.size() == 0) null else b.toString("UTF-8")
            if (c == '\n'.code) return b.toString("UTF-8").trimEnd('\r')
            b.write(c)
        }
    }

    private fun copy(ins: InputStream, out: OutputStream, n: Long) {
        val buf = ByteArray(16 * 1024)
        var left = n
        while (left > 0) {
            val r = ins.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            if (r < 0) break
            out.write(buf, 0, r)
            left -= r
        }
    }

    private fun chunked(ins: InputStream, out: OutputStream) {
        while (true) {
            val size = line(ins)?.substringBefore(';')?.trim()?.toLongOrNull(16) ?: return
            if (size == 0L) {
                line(ins)
                return
            }
            copy(ins, out, size)
            line(ins)
        }
    }

    private fun check(r: Res, what: String) {
        when (r.code) {
            in 200..299 -> return
            401 -> throw DavException("用户名或密码错误")
            403 -> throw DavException("没有$what 的权限")
            404 -> throw DavException("服务器上找不到该目录")
            405 -> throw DavException("服务器不支持此操作，请确认地址是 WebDAV 目录")
            507 -> throw DavException("服务器空间不足")
            else -> throw DavException("$what 失败，服务器返回 ${r.code}")
        }
    }

    // 连接测试：目录不存在时自动创建
    suspend fun connect() =
        withContext(Dispatchers.IO) {
            val r = request("PROPFIND", "", mapOf("Depth" to "0"))
            if (r.code == 404) check(request("MKCOL", ""), "创建目录") else check(r, "连接")
        }

    suspend fun upload(name: String, file: File) =
        withContext(Dispatchers.IO) {
            val r =
                request(
                    "PUT",
                    enc(name),
                    mapOf("Content-Type" to "application/octet-stream"),
                    body = { o -> file.inputStream().use { it.copyTo(o) } },
                    length = file.length(),
                )
            check(r, "上传")
        }

    suspend fun download(name: String, to: File) =
        withContext(Dispatchers.IO) {
            to.outputStream().use { o -> check(request("GET", enc(name), sink = o), "下载") }
        }

    suspend fun delete(name: String) =
        withContext(Dispatchers.IO) { check(request("DELETE", enc(name)), "删除") }

    suspend fun list(): List<DavFile> =
        withContext(Dispatchers.IO) {
            val body =
                """<?xml version="1.0" encoding="utf-8"?><d:propfind xmlns:d="DAV:"><d:prop><d:getcontentlength/><d:getlastmodified/></d:prop></d:propfind>"""
            val bytes = body.toByteArray()
            val r =
                request(
                    "PROPFIND",
                    "",
                    mapOf("Depth" to "1", "Content-Type" to "application/xml; charset=utf-8"),
                    body = { it.write(bytes) },
                    length = bytes.size.toLong(),
                )
            check(r, "读取目录")
            parse(r.body.decodeToString())
        }

    private fun enc(name: String) = URLEncoder.encode(name, "UTF-8").replace("+", "%20")

    companion object {
        fun parse(xml: String): List<DavFile> {
            val res = Regex("""<(?:\w+:)?response\b[\s\S]*?</(?:\w+:)?response>""").findAll(xml)
            return res.mapNotNull { m ->
                    val r = m.value
                    val href =
                        Regex("""<(?:\w+:)?href>([^<]+)</""").find(r)?.groupValues?.get(1)
                            ?: return@mapNotNull null
                    val name = URLDecoder.decode(href.trimEnd('/').substringAfterLast('/'), "UTF-8")
                    if (!name.endsWith(".zip") && !name.endsWith(".mjenc")) return@mapNotNull null
                    val size =
                        Regex("""<(?:\w+:)?getcontentlength>(\d+)</""")
                            .find(r)
                            ?.groupValues
                            ?.get(1)
                            ?.toLongOrNull() ?: 0
                    val mod =
                        Regex("""<(?:\w+:)?getlastmodified>([^<]+)</""")
                            .find(r)
                            ?.groupValues
                            ?.get(1) ?: ""
                    DavFile(name, size, mod)
                }
                .sortedByDescending { it.name }
                .toList()
        }
    }
}
