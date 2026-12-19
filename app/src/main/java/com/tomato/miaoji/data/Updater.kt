package com.tomato.miaoji.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tomato.miaoji.BuildConfig
import com.tomato.miaoji.MiaojiApp
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Release(
    val versionCode: Int,
    val versionName: String,
    val time: String,
    val content: String,
    val apkUrl: String,
) {
    val isNewer: Boolean
        get() = versionCode > BuildConfig.VERSION_CODE
}

sealed interface DownloadState {
    data object Idle : DownloadState

    data class Running(val progress: Float, val bytes: Long, val total: Long) : DownloadState

    data class Ready(val file: File) : DownloadState

    data class Failed(val message: String) : DownloadState
}

// 远程更新：读取站点上的 update.json，下载 apk/ 目录中的安装包并交给系统安装器
class Updater(private val app: MiaojiApp) {
    private val _latest = MutableStateFlow<Release?>(null)
    val latest: StateFlow<Release?> = _latest.asStateFlow()
    private val _history = MutableStateFlow<List<Release>>(emptyList())
    val history: StateFlow<List<Release>> = _history.asStateFlow()
    private val _download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    val download: StateFlow<DownloadState> = _download.asStateFlow()

    private val dir
        get() = File(app.cacheDir, "update").apply { mkdirs() }

    private fun apkUrl(name: String): String =
        when {
            name.startsWith("http://") || name.startsWith("https://") -> name
            else ->
                BuildConfig.SITE_BASE +
                    "/apk/" +
                    URLEncoder.encode(name.removePrefix("apk/").trim(), "UTF-8").replace("+", "%20")
        }

    private fun parse(o: JSONObject): Release =
        Release(
            versionCode = o.optInt("versionCode", 0),
            versionName = o.optString("versionName").ifBlank { "未知版本" },
            time = o.optString("time"),
            content =
                when (val c = o.opt("content")) {
                    is JSONArray -> (0 until c.length()).joinToString("\n") { c.optString(it) }
                    else -> o.optString("content")
                }.trim(),
            apkUrl = o.optString("apk").takeIf { it.isNotBlank() }?.let(::apkUrl).orEmpty(),
        )

    suspend fun check(): Release? =
        withContext(Dispatchers.IO) {
            val c =
                URL(BuildConfig.SITE_BASE + "/update.json?t=" + System.currentTimeMillis())
                    .openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.setRequestProperty("Cache-Control", "no-cache")
                if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
                val o = JSONObject(c.inputStream.use { it.readBytes().decodeToString() })
                val latest = parse(o)
                val list =
                    o.optJSONArray("history")
                        ?.let { a ->
                            (0 until a.length()).mapNotNull { a.optJSONObject(it)?.let(::parse) }
                        }
                        .orEmpty()
                _history.value =
                    (listOf(latest) + list)
                        .distinctBy { it.versionCode }
                        .sortedByDescending { it.versionCode }
                _latest.value = latest
                app.log(
                    "检查更新：服务器 ${latest.versionName}（${latest.versionCode}），本机 ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）"
                )
                latest.takeIf { it.isNewer && it.apkUrl.isNotEmpty() }
            } catch (e: Exception) {
                app.log("检查更新失败：${e.javaClass.simpleName} ${e.message}")
                throw e
            } finally {
                c.disconnect()
            }
        }

    suspend fun fetch(r: Release) =
        withContext(Dispatchers.IO) {
            val target = File(dir, "miaoji-${r.versionCode}.apk")
            if (target.exists() && problem(target, r) == null) {
                _download.value = DownloadState.Ready(target)
                return@withContext
            }
            val part = File(dir, "miaoji-${r.versionCode}.part")
            _download.value = DownloadState.Running(0f, 0, 0)
            try {
                var url = URL(r.apkUrl)
                var c: HttpURLConnection
                var hops = 0
                while (true) {
                    c = url.openConnection() as HttpURLConnection
                    c.connectTimeout = 12_000
                    c.readTimeout = 30_000
                    c.instanceFollowRedirects = false
                    val code = c.responseCode
                    if (code in 300..399 && hops++ < 5) {
                        url = URL(url, c.getHeaderField("Location"))
                        c.disconnect()
                        continue
                    }
                    if (code != 200) throw IOException("服务器返回 $code")
                    break
                }
                val total = c.contentLengthLong
                var read = 0L
                var tick = 0L
                c.inputStream.use { input ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            read += n
                            val now = System.nanoTime()
                            if (now - tick > 50_000_000) {
                                tick = now
                                _download.value =
                                    DownloadState.Running(
                                        if (total > 0) read.toFloat() / total else 0f,
                                        read,
                                        total,
                                    )
                            }
                        }
                    }
                }
                c.disconnect()
                if (total > 0 && read != total) throw IOException("下载不完整")
                target.delete()
                part.renameTo(target)
                problem(target, r)?.let {
                    target.delete()
                    throw IOException(it)
                }
                app.log("更新包下载完成：${target.length()} 字节")
                _download.value = DownloadState.Ready(target)
            } catch (e: Exception) {
                part.delete()
                app.log("更新包下载失败：${e.message}")
                _download.value = DownloadState.Failed(e.message ?: "下载失败")
            }
        }

    // 校验包名与版本号，返回可读的失败原因
    private fun problem(f: File, r: Release): String? {
        val info = app.packageManager.getPackageArchiveInfo(f.path, 0) ?: return "安装包已损坏，请重新下载"
        @Suppress("DEPRECATION")
        val code =
            if (Build.VERSION.SDK_INT >= 28) info.longVersionCode.toInt() else info.versionCode
        return when {
            info.packageName != app.packageName -> "下载到的文件不是喵记安装包"
            r.versionCode != 0 && code < r.versionCode ->
                "服务器上的安装包是 ${info.versionName}（$code），低于公告的版本号 ${r.versionCode}，请等待开发者更新安装包"
            code <= BuildConfig.VERSION_CODE -> "服务器上的安装包与当前版本相同，无需更新"
            else -> null
        }
    }

    fun reset() {
        if (_download.value !is DownloadState.Running) _download.value = DownloadState.Idle
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 26) {
            activity.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + activity.packageName),
                )
            )
        }
    }

    fun install(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    // 上传崩溃记录或运行日志到站点 logs 目录，返回服务器保存的文件名
    suspend fun uploadLog(kind: String, text: String): String =
        withContext(Dispatchers.IO) {
            val body =
                JSONObject()
                    .put("kind", kind)
                    .put("version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                    .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                    .put("android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    .put("user", app.account.user.value?.email ?: "")
                    .put("text", text.takeLast(400_000))
            app.api.post("/log", body).optString("file")
        }
}
