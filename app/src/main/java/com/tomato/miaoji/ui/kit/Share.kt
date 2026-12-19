package com.tomato.miaoji.ui.kit

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.FileProvider
import com.tomato.miaoji.data.Note
import com.tomato.miaoji.ui.theme.noteColor
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object Share {
    // 在不随界面销毁的作用域里执行，失败时给出原因
    suspend fun run(nav: com.tomato.miaoji.ui.Navigator, fail: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: android.content.ActivityNotFoundException) {
            nav.toast("没有可接收的应用")
        } catch (e: Throwable) {
            com.tomato.miaoji.MiaojiApp.instance.log("$fail：${e.javaClass.simpleName} ${e.message}")
            nav.toast(fail)
        }
    }

    private fun content(n: Note) = buildString {
        if (n.title.isNotBlank()) append(n.title).append("\n\n")
        append(n.plain)
    }
        .trim()

    fun text(ctx: Context, n: Note) {
        val i =
            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, content(n))
        if (n.title.isNotBlank()) i.putExtra(Intent.EXTRA_SUBJECT, n.title)
        ctx.startActivity(Intent.createChooser(i, "分享笔记").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun copy(ctx: Context, n: Note) {
        ctx.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("喵记", content(n)))
    }

    // 导出为 Markdown 文件：标题作一级标题，图片打包为同名附件说明
    suspend fun markdown(ctx: Context, n: Note) {
        val file =
            withContext(Dispatchers.IO) {
                val md = buildString {
                    if (n.title.isNotBlank()) append("# ").append(n.title).append("\n\n")
                    append(n.body.replace(Regex("""!\[(?:img|sketch)]\(([^)]+)\)"""), "![图片]($1)"))
                    append("\n")
                }
                val safe =
                    n.title.ifBlank { "喵记笔记" }.replace(Regex("""[\\/:*?"<>|\s]+"""), "_").take(40)
                val dir =
                    File(ctx.cacheDir, "share").apply {
                        mkdirs()
                        listFiles()?.forEach { it.delete() }
                    }
                File(dir, "$safe.md").also { it.writeText(md) }
            }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i =
            Intent(Intent.ACTION_SEND)
                .setType("text/markdown")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(
            Intent.createChooser(i, "导出为 Markdown").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun layout(text: String, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setLineSpacing(0f, 1.45f)
            .build()

    // 生成适合发送的长图：圆角卡片、标题、正文和落款
    suspend fun image(ctx: Context, n: Note, scheme: ColorScheme, dark: Boolean) {
        val file =
            withContext(Dispatchers.Default) {
                val w = 1080
                val pad = 96
                val inner = w - pad * 2 - 64
                val titlePaint =
                    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 64f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                        color = scheme.onSurface.toArgb()
                    }
                val bodyPaint =
                    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 42f
                        color = scheme.onSurface.toArgb()
                    }
                val footPaint =
                    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        textSize = 34f
                        color = scheme.onSurfaceVariant.toArgb()
                    }
                val t = n.title.takeIf { it.isNotBlank() }?.let { layout(it, titlePaint, inner) }
                val b = layout(n.plain.ifBlank { " " }.take(6000), bodyPaint, inner)
                val cardH = 64 + (t?.height?.plus(40) ?: 0) + b.height + 64
                val h = pad + cardH + 160
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                c.drawColor(scheme.surfaceContainer.toArgb())
                val card =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = noteColor(n.color, dark, scheme.surfaceContainerLowest).toArgb()
                    }
                c.drawRoundRect(
                    RectF(
                        pad.toFloat(),
                        pad.toFloat(),
                        (w - pad).toFloat(),
                        (pad + cardH).toFloat(),
                    ),
                    56f,
                    56f,
                    card,
                )
                c.save()
                c.translate(pad + 32f, pad + 64f)
                t?.let {
                    it.draw(c)
                    c.translate(0f, it.height + 40f)
                }
                b.draw(c)
                c.restore()
                val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = scheme.primary.toArgb() }
                c.drawCircle(pad + 18f, pad + cardH + 82f, 14f, accent)
                c.drawText("喵记  ${Fmt.full(n.updated)}", pad + 48f, pad + cardH + 94f, footPaint)
                val dir =
                    File(ctx.cacheDir, "share").apply {
                        mkdirs()
                        listFiles()?.forEach { it.delete() }
                    }
                File(dir, "miaoji-${System.currentTimeMillis()}.png").also { f ->
                    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i =
            Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "分享为图片").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
