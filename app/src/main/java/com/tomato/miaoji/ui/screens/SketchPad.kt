package com.tomato.miaoji.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.ConfirmDialog
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space

private class Stroke2(
    val points: List<Offset>,
    val color: Color,
    val width: Float,
    val eraser: Boolean,
)

private val inkColors =
    listOf(
        Color(0xFF1B2430),
        Color(0xFF3A6EA5),
        Color(0xFF7B6CD9),
        Color(0xFF2E9E83),
        Color(0xFFE2557A),
        Color(0xFFF29D38),
    )
private val widths = listOf(3f, 6f, 12f)

private fun smoothPath(pts: List<Offset>): Path =
    Path().apply {
        if (pts.isEmpty()) return@apply
        moveTo(pts[0].x, pts[0].y)
        if (pts.size == 1) {
            lineTo(pts[0].x + 0.1f, pts[0].y)
            return@apply
        }
        for (i in 1 until pts.size) {
            val p = pts[i - 1]
            val c = pts[i]
            quadraticTo(p.x, p.y, (p.x + c.x) / 2, (p.y + c.y) / 2)
        }
        lineTo(pts.last().x, pts.last().y)
    }

@Composable
fun SketchPad(onClose: () -> Unit, onSave: (Bitmap) -> Unit) {
    val strokes = remember { mutableStateListOf<Stroke2>() }
    val redo = remember { mutableStateListOf<Stroke2>() }
    val live = remember { mutableStateListOf<Offset>() }
    var color by remember { mutableIntStateOf(1) }
    var width by remember { mutableIntStateOf(1) }
    var eraser by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var confirmExit by remember { mutableStateOf(false) }
    val paper = Color.White

    BackHandler { if (strokes.isEmpty()) onClose() else confirmExit = true }

    fun render(): Bitmap {
        val bmp =
            Bitmap.createBitmap(
                size.width.coerceAtLeast(1),
                size.height.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
        val c = android.graphics.Canvas(bmp)
        c.drawColor(paper.toArgb())
        val paint =
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
            }
        strokes.forEach { s ->
            paint.color = if (s.eraser) paper.toArgb() else s.color.toArgb()
            paint.strokeWidth = s.width
            val p = android.graphics.Path()
            s.points.forEachIndexed { i, o ->
                if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y)
            }
            if (s.points.size == 1) p.lineTo(s.points[0].x + 0.1f, s.points[0].y)
            c.drawPath(p, paint)
        }
        // 裁掉四周空白，保留 48px 边距
        val pts = strokes.filterNot { it.eraser }.flatMap { it.points }
        if (pts.isEmpty()) return bmp
        val m = 48f + (strokes.maxOfOrNull { it.width } ?: 0f)
        val l = (pts.minOf { it.x } - m).toInt().coerceAtLeast(0)
        val t = (pts.minOf { it.y } - m).toInt().coerceAtLeast(0)
        val r = (pts.maxOf { it.x } + m).toInt().coerceAtMost(bmp.width)
        val b = (pts.maxOf { it.y } + m).toInt().coerceAtMost(bmp.height)
        return if (r - l > 8 && b - t > 8) Bitmap.createBitmap(bmp, l, t, r - l, b - t) else bmp
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(
                Modifier.fillMaxWidth().height(64.dp).padding(horizontal = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick =
                        tapped(Buzz.Back) {
                            if (strokes.isEmpty()) onClose() else confirmExit = true
                        }
                ) {
                    Icon(Icons.Rounded.Close, "关闭")
                }
                Text(
                    "涂鸦",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    enabled = strokes.isNotEmpty(),
                    onClick = tapped { redo.add(strokes.removeAt(strokes.lastIndex)) },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Undo, "撤销")
                }
                IconButton(
                    enabled = redo.isNotEmpty(),
                    onClick = tapped { strokes.add(redo.removeAt(redo.lastIndex)) },
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Redo, "重做")
                }
                IconButton(
                    enabled = strokes.isNotEmpty(),
                    onClick =
                        tapped {
                            strokes.clear()
                            redo.clear()
                        },
                ) {
                    Icon(Icons.Rounded.DeleteSweep, "清空")
                }
                Spacer(Modifier.size(Space.xs))
                Button(enabled = strokes.isNotEmpty(), onClick = tapped { onSave(render()) }) {
                    Text("插入")
                }
                Spacer(Modifier.size(Space.s))
            }
            Box(
                Modifier.weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = Space.l)
                    .clip(RoundedCornerShape(Radius.xl))
                    .background(paper)
                    .onSizeChanged { size = it }
                    .pointerInput(color, width, eraser) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            live.clear()
                            live.add(down.position)
                            redo.clear()
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                if (ch.positionChange() != Offset.Zero) {
                                    live.add(ch.position)
                                    ch.consume()
                                }
                            }
                            strokes.add(
                                Stroke2(
                                    live.toList(),
                                    inkColors[color],
                                    widths[width] * density,
                                    eraser,
                                )
                            )
                            live.clear()
                        }
                    }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    strokes.forEach { s ->
                        drawPath(
                            smoothPath(s.points),
                            if (s.eraser) paper else s.color,
                            style = Stroke(s.width, cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    if (live.isNotEmpty()) {
                        drawPath(
                            smoothPath(live),
                            if (eraser) paper else inkColors[color],
                            style =
                                Stroke(
                                    widths[width] * density,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                ),
                        )
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Space.l, vertical = Space.s),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                inkColors.forEachIndexed { i, c ->
                    val sel = i == color && !eraser
                    val ring by
                        animateDpAsState(
                            if (sel) 3.dp else 0.dp,
                            Motion.fastSpatial(),
                            label = "ring",
                        )
                    Box(
                        Modifier.size(44.dp)
                            .clip(CircleShape)
                            .border(ring, MaterialTheme.colorScheme.primary, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(c)
                            .clickable {
                                color = i
                                eraser = false
                            }
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = Space.l, end = Space.l, bottom = Space.s),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                widths.forEachIndexed { i, w ->
                    val bg by
                        animateColorAsState(
                            if (i == width && !eraser) MaterialTheme.colorScheme.secondaryContainer
                            else Color.Transparent,
                            Motion.fastEffects(),
                            label = "w",
                        )
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(bg).clickable {
                            width = i
                            eraser = false
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size((w * 1.6f).dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface)
                        )
                    }
                    Spacer(Modifier.size(Space.s))
                }
                val ebg by
                    animateColorAsState(
                        if (eraser) MaterialTheme.colorScheme.secondaryContainer
                        else Color.Transparent,
                        Motion.fastEffects(),
                        label = "e",
                    )
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(ebg).clickable {
                        eraser = !eraser
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.AutoFixNormal, "橡皮擦")
                }
            }
        }
    }
    if (confirmExit) {
        ConfirmDialog(
            "放弃涂鸦",
            "当前涂鸦尚未插入笔记，关闭后将丢失。",
            "放弃",
            danger = true,
            dismiss = "继续画",
            onDismiss = { confirmExit = false },
        ) {
            onClose()
        }
    }
}
