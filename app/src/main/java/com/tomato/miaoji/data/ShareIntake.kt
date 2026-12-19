package com.tomato.miaoji.data

import android.content.Intent
import android.net.Uri
import android.os.Build

// 从别的应用分享进来的内容：链接、纯文字或图片（可多张）
sealed interface SharePayload {
    data class Link(val url: String, val note: String, val subject: String) : SharePayload

    data class Text(val text: String) : SharePayload

    data class Images(val uris: List<Uri>, val text: String) : SharePayload
}

object ShareIntake {
    // 一次分享最多收 9 张图，与微信多选上限一致
    const val MAX_IMAGES = 9

    fun parse(intent: Intent): SharePayload? {
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().trim()
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().trim()
        val type = intent.type.orEmpty()
        val streams: List<Uri> =
            when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(stream(intent))
                Intent.ACTION_SEND_MULTIPLE -> streams(intent)
                else -> return null
            }
        if (
            streams.isNotEmpty() && (type.startsWith("image/") || type == "*/*" || type.isEmpty())
        ) {
            return SharePayload.Images(
                streams.take(MAX_IMAGES),
                listOf(subject, text).filter { it.isNotEmpty() }.distinct().joinToString("\n"),
            )
        }
        return fromText(subject, text)
    }

    // 文字里带链接按剪藏处理；浏览器常把网页标题放在主题里，可先用作标题
    fun fromText(subject: String, text: String): SharePayload? {
        val all = listOf(subject, text).filter { it.isNotEmpty() }.distinct().joinToString("\n")
        if (all.isEmpty()) return null
        val url = Clip.firstUrl(text) ?: Clip.firstUrl(subject) ?: return SharePayload.Text(all)
        val note = text.replace(url, "").trim().let { if (it == subject) "" else it }
        return SharePayload.Link(url, note, subject.takeIf { Clip.firstUrl(it) == null }.orEmpty())
    }

    // 链接笔记的初稿：先按链接存下，读到网页标题后再补全
    fun linkDraft(p: SharePayload.Link): Note =
        Note(
            title = p.subject.take(80),
            body = Clipping(p.url, p.subject, "", "").toMarkdown(p.note),
        )

    fun textNote(p: SharePayload.Text): Note {
        val first = p.text.lineSequence().first().trim()
        val short = p.text.length <= 24 && '\n' !in p.text
        return Note(title = if (short) first else "", body = if (short) "" else p.text)
    }

    fun imageNote(names: List<String>, text: String): Note =
        Note(
            body =
                buildString {
                    if (text.isNotBlank()) append(text.trim()).append('\n')
                    append(names.joinToString("\n") { "![img]($it)" })
                }
        )

    @Suppress("DEPRECATION")
    private fun stream(i: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else i.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streams(i: Intent): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33)
                i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else i.getParcelableArrayListExtra(Intent.EXTRA_STREAM))
            .orEmpty()
}
