@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.tomato.miaoji.ui.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.ui.LocalReduceMotion
import com.tomato.miaoji.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 菜单里的一项。group 相同的项放进同一块分组卡片，分组之间留出 M3 Expressive 的分组间隙；
 * danger 用错误色（删除、撤下这类不可轻易撤回的操作）；selected 用于单选类菜单（当前所选那项高亮并换成选中形状）。
 */
class MenuEntry(
    val label: String,
    val icon: ImageVector? = null,
    val danger: Boolean = false,
    val enabled: Boolean = true,
    val selected: Boolean = false,
    val group: Int = 0,
    val tag: String? = null,
    val onClick: () -> Unit,
)

/**
 * 全 App 统一的弹出菜单：M3 Expressive 分组菜单（DropdownMenuPopup + DropdownMenuGroup + 带形状的菜单项）。
 * 打开时整块按表达弹簧从锚点长出，菜单项依次自上而下浮入；按下某项时它的形状收紧、选中项换成选中形状。
 *
 * at 不为空时，菜单从这个位置（相对调用处所在的父布局左上角）弹出，用来让长按菜单跟着手指的触点出现；
 * 为空时贴着父布局弹出，above 为真则优先出现在锚点上方。
 */
@Composable
fun Menu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    entries: List<MenuEntry>,
    modifier: Modifier = Modifier,
    at: DpOffset? = null,
    above: Boolean = false,
) {
    val position =
        MenuDefaults.rememberDropdownMenuPopupPositionProvider(
            if (above) MenuAnchorPosition.Above else MenuAnchorPosition.Below
        )
    val popup: @Composable () -> Unit = {
        DropdownMenuPopup(expanded, onDismiss, modifier, position) {
            val groups = entries.groupBy { it.group }.values.toList()
            var order = 0
            groups.forEachIndexed { gi, group ->
                if (gi > 0) Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(gi, groups.size)) {
                    group.forEachIndexed { i, e ->
                        val index = order++
                        val scheme = MaterialTheme.colorScheme
                        val colors =
                            if (e.danger)
                                MenuDefaults.selectableItemColors(
                                    textColor = scheme.error,
                                    leadingIconColor = scheme.error,
                                    selectedTextColor = scheme.onErrorContainer,
                                    selectedContainerColor = scheme.errorContainer,
                                    selectedLeadingIconColor = scheme.onErrorContainer,
                                )
                            else MenuDefaults.selectableItemColors()
                        SelectableDropdownMenuItem(
                            selected = e.selected,
                            onClick = tapped { e.onClick() },
                            text = { Text(e.label) },
                            shapes = MenuDefaults.itemShape(i, group.size),
                            leadingIcon = e.icon?.let { ic -> { Icon(ic, null) } },
                            selectedLeadingIcon = { Icon(androidx.compose.material.icons.Icons.Rounded.Check, null) },
                            enabled = e.enabled,
                            colors = colors,
                            modifier =
                                Modifier.menuItemIn(index).let { m -> e.tag?.let { m.testTag(it) } ?: m },
                        )
                    }
                }
            }
        }
    }
    if (at != null) Box(Modifier.offset(at.x, at.y).size(0.dp)) { popup() } else popup()
}

// 菜单项依次浮入：每项比上一项晚一点，从上方几像素落到原位并淡入。菜单每次打开都会重新组合，所以每次都播
@Composable
private fun Modifier.menuItemIn(index: Int): Modifier {
    if (LocalReduceMotion.current) return this
    val a = remember { Animatable(0f) }
    val y = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        delay((index * MenuStagger).toLong())
        launch { y.animateTo(0f, Motion.fastSpatial()) }
        a.animateTo(1f, Motion.fastEffects())
    }
    return graphicsLayer {
        alpha = a.value
        translationY = -y.value * MenuRise.toPx()
    }
}

private const val MenuStagger = 24
private val MenuRise = 8.dp
