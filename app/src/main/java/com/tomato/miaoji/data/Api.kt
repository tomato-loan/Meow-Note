package com.tomato.miaoji.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

class ApiException(val code: String, message: String) : Exception(message)

class Api(private val base: () -> String, private val token: () -> String) {

    suspend fun get(path: String): JSONObject = call("GET", path, null)

    suspend fun post(path: String, body: JSONObject = JSONObject()): JSONObject =
        call("POST", path, body)

    suspend fun delete(path: String): JSONObject = call("DELETE", path, null)

    // 大请求体上传：定长流式写出，按已写字节回报进度（0..1）
    suspend fun upload(path: String, body: JSONObject, onProgress: (Float) -> Unit): JSONObject =
        withContext(Dispatchers.IO) {
            val bytes = seal(body)
            val c = open("POST", path)
            try {
                c.doOutput = true
                c.setFixedLengthStreamingMode(bytes.size)
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { out ->
                    var sent = 0
                    while (sent < bytes.size) {
                        val n = minOf(UPLOAD_CHUNK, bytes.size - sent)
                        out.write(bytes, sent, n)
                        sent += n
                        onProgress(sent.toFloat() / bytes.size)
                    }
                }
                read(c)
            } catch (e: IOException) {
                throw netError(e)
            } finally {
                c.disconnect()
            }
        }

    suspend fun bytes(path: String): ByteArray =
        withContext(Dispatchers.IO) {
            val c = open("GET", path)
            try {
                if (c.responseCode != 200) throw ApiException("http_${c.responseCode}", "下载失败")
                c.inputStream.use { it.readBytes() }
            } catch (e: IOException) {
                throw netError(e)
            } finally {
                c.disconnect()
            }
        }

    private fun open(method: String, path: String): HttpURLConnection =
        (URL(base().trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 12_000
            readTimeout = 30_000
            setRequestProperty("Accept", "application/json")
            token()
                .takeIf { it.isNotEmpty() }
                ?.let { setRequestProperty("Authorization", "Bearer $it") }
        }

    private suspend fun call(method: String, path: String, body: JSONObject?): JSONObject =
        withContext(Dispatchers.IO) {
            val c = open(method, path)
            try {
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.outputStream.use { it.write(seal(body)) }
                }
                read(c)
            } catch (e: IOException) {
                throw netError(e)
            } finally {
                c.disconnect()
            }
        }

    private fun read(c: HttpURLConnection): JSONObject {
        val code = c.responseCode
        val text =
            (if (code < 400) c.inputStream else c.errorStream)
                ?.use { it.readBytes().decodeToString() }
                .orEmpty()
        val json =
            runCatching { JSONObject(text) }.getOrNull()
                ?: throw ApiException(
                    "http_$code",
                    when {
                        code >= 500 -> "服务暂时不可用，请稍后再试"
                        // 站点防火墙拦下请求时回的是一整页网页而不是接口的 JSON
                        code == 403 || text.contains("防火墙") -> "请求被服务器拦截，请稍后再试"
                        else -> "服务返回了无法识别的内容"
                    },
                )
        if (!json.optBoolean("ok"))
            throw ApiException(json.optString("code"), json.optString("message", "请求失败"))
        return json
    }

    private fun netError(e: IOException) =
        when (e) {
            is UnknownHostException -> ApiException("offline", "网络不可用，请检查网络连接")
            is SocketTimeoutException -> ApiException("timeout", "连接超时，请稍后再试")
            else -> ApiException("network", "网络连接失败，请稍后再试")
        }
}

private const val UPLOAD_CHUNK = 16 * 1024

/**
 * 请求体换一层皮：{"_mj": "<UTF-8 JSON 逐字节异或 0x5A 后的 Base64>"}。
 * 站点前面的宝塔防火墙会扫描请求体（连 Base64 也会先解开再扫），日记里常见的命令行片段（find … -exec、/etc/passwd、rm 等）
 * 会被当成攻击整条拦下，回一页“网站防火墙”网页，App 就只能报“服务返回了无法识别的内容”。
 * 异或只为让防火墙认不出原文，不是加密；服务端解析 JSON 时识别这一层并还原，没有这一层的旧请求照常解析。
 */
internal fun seal(body: JSONObject): ByteArray {
    val raw = body.toString().toByteArray(Charsets.UTF_8)
    for (i in raw.indices) raw[i] = (raw[i].toInt() xor SEAL_MASK).toByte()
    val b64 = android.util.Base64.encodeToString(raw, android.util.Base64.NO_WRAP)
    return JSONObject().put(SEALED_KEY, b64).toString().toByteArray(Charsets.UTF_8)
}

internal const val SEALED_KEY = "_mj"
private const val SEAL_MASK = 0x5A

// 拼接查询串：跳过空值，参数值按 UTF-8 编码
fun query(path: String, vararg params: Pair<String, Any?>): String {
    val q =
        params
            .filter { (_, v) -> v != null && v.toString().isNotEmpty() }
            .joinToString("&") { (k, v) ->
                k + "=" + java.net.URLEncoder.encode(v.toString(), "UTF-8")
            }
    return if (q.isEmpty()) path else "$path?$q"
}
