package com.tomato.miaoji.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.R
import com.tomato.miaoji.ui.MainActivity

class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = ctx.applicationContext as MiaojiApp
        app.whenLoaded { ids.forEach { manager.updateAppWidget(it, views(ctx, app)) } }
    }

    companion object {
        fun refresh(ctx: Context) {
            val m = AppWidgetManager.getInstance(ctx)
            val ids = m.getAppWidgetIds(ComponentName(ctx, NoteWidget::class.java))
            if (ids.isEmpty()) return
            val app = ctx.applicationContext as MiaojiApp
            ids.forEach { m.updateAppWidget(it, views(ctx, app)) }
        }

        private fun action(ctx: Context, action: String, code: Int) =
            PendingIntent.getActivity(
                ctx,
                code,
                Intent(ctx, MainActivity::class.java)
                    .setAction(action)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        private fun views(ctx: Context, app: MiaojiApp): RemoteViews {
            val recent =
                app.store.notes.value
                    .filter { it.trashedAt == 0L && !it.secret }
                    .sortedByDescending { it.updated }
                    .take(3)
            val open = app.store.todos.value.count { !it.done }
            return RemoteViews(ctx.packageName, R.layout.widget_notes).apply {
                val lines = listOf(R.id.w_line1, R.id.w_line2, R.id.w_line3)
                lines.forEachIndexed { i, id ->
                    val n = recent.getOrNull(i)
                    setTextViewText(
                        id,
                        n?.let {
                            it.title
                                .ifBlank { it.plain.lineSequence().firstOrNull().orEmpty() }
                                .ifBlank { "空白笔记" }
                        } ?: "",
                    )
                }
                setTextViewText(R.id.w_sub, if (recent.isEmpty()) "还没有笔记" else "待办 $open 项")
                setOnClickPendingIntent(R.id.w_root, action(ctx, Intent.ACTION_MAIN, 1))
                setOnClickPendingIntent(R.id.w_new, action(ctx, "com.tomato.miaoji.NEW_NOTE", 2))
                setOnClickPendingIntent(R.id.w_todo, action(ctx, "com.tomato.miaoji.NEW_TODO", 3))
            }
        }
    }
}
