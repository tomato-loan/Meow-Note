@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.kit

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Space

/**
 * 一组互斥选项（筛选、分区）：M3 Expressive 连体按钮组。
 * 两端是整圆、相邻处是小圆角；按住的那颗圆角收紧并把邻居挤开一点，选中的那颗变成整颗胶囊并换主色，
 * 图标只在选中时从侧面长出来。fill 为真时各项等分整行宽度，否则按内容宽度排开。
 */
@Composable
fun ConnectedChoice(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    icons: List<ImageVector?>? = null,
    counts: List<Int?>? = null,
    fill: Boolean = true,
    tagPrefix: String? = null,
) {
    val buzz = rememberBuzz()
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            val shapes = connectedShapes(i, options.size, compact = false)
            val src = rememberHeldSource()
            ToggleButton(
                checked = on,
                onCheckedChange = {
                    buzz(if (on) Buzz.Tap else Buzz.Segment)
                    onSelect(i)
                },
                shapes = shapes,
                interactionSource = src,
                colors =
                    ToggleButtonDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = MaterialTheme.colorScheme.primary,
                        checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                contentPadding =
                    androidx.compose.foundation.layout.PaddingValues(horizontal = if (fill) Space.s else Space.l),
                modifier =
                    (if (fill) Modifier.weight(1f) else Modifier)
                        .pressScale(src, 0.92f)
                        .pickDip(on)
                        .heightIn(min = ChoiceHeight)
                        .semantics { role = Role.RadioButton }
                        .let { m -> tagPrefix?.let { m.testTag("${it}_$label") } ?: m },
            ) {
                val icon = icons?.getOrNull(i)
                if (icon != null)
                    AnimatedVisibility(
                        on,
                        enter = expandHorizontally(Motion.fastSpatial()) + fadeIn(Motion.fastEffects()),
                        exit = shrinkHorizontally(Motion.fastSpatial()) + fadeOut(Motion.fastEffects()),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, modifier = Modifier.size(Dim.iconS))
                            Spacer(Modifier.width(Space.xs))
                        }
                    }
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val n = counts?.getOrNull(i)
                if (n != null)
                    RollingNumber(
                        n.toLong(),
                        Modifier.padding(start = Space.xs),
                        style = MaterialTheme.typography.labelLarge,
                    )
            }
        }
    }
}

private val ChoiceHeight = 40.dp
