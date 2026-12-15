package com.tomato.miaoji.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import com.tomato.miaoji.R
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.CookieImage
import com.tomato.miaoji.ui.kit.Group
import com.tomato.miaoji.ui.kit.ListRow
import com.tomato.miaoji.ui.kit.PageScaffold
import com.tomato.miaoji.ui.kit.SectionLabel
import com.tomato.miaoji.ui.kit.Tag
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.rememberBuzz
import com.tomato.miaoji.ui.kit.rise
import com.tomato.miaoji.ui.theme.Brand
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space

private const val REPO = "https://github.com/tomato-loan/Meow-Note"
private const val LICENSE = "$REPO/blob/main/LICENSE"
private const val STUDIO = "https://yiyigf.cn/"

private data class Dev(val name: String, val role: String, val avatar: Int, val qq: String, val bili: String, val badge: String? = null)

private val androidDev = Dev("番茄酱诶", "喵记的设计与开发者", R.drawable.dev_avatar, "3758208070", "https://b23.tv/s2fNWzc")

private val harmonyDevs = listOf(
    Dev("奕奕", "HarmonyOS 版本的移植开发者", R.drawable.dev_yiyi, "1450788363", "https://bili2233.cn/r0liAAU", badge = "开发中"),
    Dev("無限進步∞）", "提供机型测试与 UI 改进", R.drawable.dev_wuxianjinbu, "2392979412", "https://b23.tv/Lg0VCAK"),
)

// 开发者页：大头像居中，品牌色联系卡片与深色仓库卡片形成层次，其余成员和致谢放在下方
@Composable
fun DeveloperScreen() {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val buzz = rememberBuzz()
    val open: (String) -> Unit = { url -> buzz(Buzz.Open); if (!openUrl(ctx, url)) nav.toast("没有可打开链接的应用") }
    val qq: (String) -> Unit = { uin ->
        buzz(Buzz.Open)
        if (!openUrl(ctx, "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$uin&card_type=person&source=qrcode")) {
            ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("QQ", uin))
            nav.toast("未安装 QQ，号码已复制")
        }
    }
    PageScaffold("开发者") {
        Column(Modifier.fillMaxWidth().padding(horizontal = Space.page), horizontalAlignment = Alignment.CenterHorizontally) {
            CookieImage(painterResource(androidDev.avatar), "${androidDev.name}的头像", Dim.avatarL + Space.l)
            Spacer(Modifier.size(Space.l))
            Text(androidDev.name, style = MaterialTheme.typography.headlineMedium)
            Text(androidDev.role, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.xs))
            Spacer(Modifier.size(Space.xxl))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                Contact(R.drawable.ic_qq, "QQ", androidDev.qq, Brand.qq, Modifier.weight(1f)) { qq(androidDev.qq) }
                Contact(R.drawable.ic_bilibili, "哔哩哔哩", androidDev.name, Brand.bilibili, Modifier.weight(1f)) { open(androidDev.bili) }
            }
            Spacer(Modifier.size(Space.m))
            RepoCard { open(REPO) }
        }

        SectionLabel("HarmonyOS 版本")
        Column(Modifier.padding(horizontal = Space.page), verticalArrangement = Arrangement.spacedBy(Space.m)) {
            harmonyDevs.forEach { d -> MemberCard(d, onQq = qq, onBili = open) }
            StudioCard { open(STUDIO) }
        }

        SectionLabel("开源许可")
        Group {
            ListRow("MIT 许可证", value = null, feedback = Buzz.Open, subtitle = "可自由使用、修改和分发，保留版权声明即可") { open(LICENSE) }
        }

        SectionLabel("参考与致谢")
        Group {
            credits.forEachIndexed { i, c ->
                ListRow(c.name, value = null, feedback = Buzz.Open, modifier = Modifier.rise(i, "credit-$i"), subtitle = c.use) { open(c.url) }
            }
        }
    }
}

// 开源仓库入口：反色深底卡片
@Composable
private fun RepoCard(onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().pressScale(source, PressedCard).clip(RoundedCornerShape(Radius.xl)).background(scheme.inverseSurface)
            .clickable(interactionSource = source, indication = ripple(), onClick = onClick)
            .heightIn(min = CardMin).padding(horizontal = Space.xl, vertical = Space.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Dim.touch).clip(CircleShape).background(scheme.inverseOnSurface), contentAlignment = Alignment.Center) {
            Icon(painterResource(R.drawable.ic_github), null, tint = scheme.inverseSurface, modifier = Modifier.size(Dim.icon + Space.xs))
        }
        Spacer(Modifier.size(Space.l))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("开源仓库", style = MaterialTheme.typography.titleMedium, color = scheme.inverseOnSurface)
                Spacer(Modifier.size(Space.s))
                Tag("MIT", tint = scheme.inverseOnSurface)
            }
            Text("tomato-loan/Meow-Note", style = MaterialTheme.typography.bodyMedium, color = scheme.inverseOnSurface.copy(alpha = SubAlpha), maxLines = 1)
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "打开仓库", tint = scheme.inverseOnSurface)
    }
}

// 联系卡片：品牌色浅底，图标在上，名称与账号在下
@Composable
private fun Contact(icon: Int, title: String, sub: String, brand: Color, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.pressScale(source, PressedTile).clip(RoundedCornerShape(Radius.xl)).background(brand.copy(alpha = BrandTint))
            .clickable(interactionSource = source, indication = ripple(), onClick = onClick)
            .heightIn(min = TileMin).padding(Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Icon(painterResource(icon), null, tint = brand, modifier = Modifier.size(Dim.icon + Space.m))
        Spacer(Modifier.weight(1f))
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

// 成员卡片：头像、昵称与分工，右侧两枚品牌色圆形按钮
@Composable
private fun MemberCard(dev: Dev, onQq: (String) -> Unit, onBili: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.xl)).background(scheme.surfaceContainerLow)
            .heightIn(min = CardMin).padding(start = Space.l, end = Space.m, top = Space.m, bottom = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CookieImage(painterResource(dev.avatar), "${dev.name}的头像", Dim.avatarS + Space.m)
        Column(Modifier.weight(1f).padding(horizontal = Space.l)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(dev.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                dev.badge?.let {
                    Spacer(Modifier.size(Space.s))
                    Tag(it, tint = scheme.tertiary)
                }
            }
            Text(dev.role, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        BrandDot(R.drawable.ic_qq, "QQ", Brand.qq) { onQq(dev.qq) }
        Spacer(Modifier.size(Space.s))
        BrandDot(R.drawable.ic_bilibili, "哔哩哔哩", Brand.bilibili) { onBili(dev.bili) }
    }
}

@Composable
private fun BrandDot(icon: Int, label: String, brand: Color, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(Dim.touch).pressScale(source, PressedTile).clip(CircleShape).background(brand.copy(alpha = BrandTint))
            .clickable(interactionSource = source, indication = ripple(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(icon), label, tint = brand, modifier = Modifier.size(Dim.iconS + Space.xxs)) }
}

// 奕奕工坊：品牌字标固定放在白底小块上，深色模式下也能看清
@Composable
private fun StudioCard(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().pressScale(source, PressedCard).clip(RoundedCornerShape(Radius.xl)).background(scheme.surfaceContainerLow)
            .clickable(interactionSource = source, indication = ripple(), onClick = onClick)
            .heightIn(min = CardMin).padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Dim.avatarS + Space.m).clip(RoundedCornerShape(Radius.m)).background(Color.White).padding(Space.xs), contentAlignment = Alignment.Center) {
            Image(painterResource(R.drawable.yiyigf_wordmark), "奕奕工坊标志", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
        }
        Column(Modifier.weight(1f).padding(horizontal = Space.l)) {
            Text("奕奕工坊", style = MaterialTheme.typography.titleMedium)
            Text("专注 HarmonyOS 原生应用开发的团队", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2)
        }
        Icon(Icons.AutoMirrored.Rounded.OpenInNew, "访问官网", tint = scheme.outline)
    }
}

private data class Credit(val name: String, val url: String, val use: String)

private val credits = listOf(
    Credit("Material Design 3", "https://m3.material.io", "色彩角色、字号层级、圆角刻度、缓动与弹簧参数"),
    Credit("material-components-android", "https://github.com/material-components/material-components-android", "弹簧数值与容器变换转场"),
    Credit("android/compose-samples", "https://github.com/android/compose-samples", "共享元素转场与自适应布局写法"),
    Credit("android/nowinandroid", "https://github.com/android/nowinandroid", "离线优先的数据分层与推荐频道"),
    Credit("Fossify Notes", "https://github.com/FossifyOrg/Notes", "自动保存与桌面小组件"),
    Credit("Joplin", "https://github.com/laurent22/joplin", "Markdown 存储与备份导出"),
    Credit("Notesnook", "https://github.com/streetwriters/notesnook", "私密笔记的隐私边界"),
    Credit("中文文案排版指北", "https://github.com/sparanoid/chinese-copywriting-guidelines", "中英文间距与标点规则"),
    Credit("中文技术文档的写作规范", "https://github.com/ruanyf/document-style-guide", "短句与主动语态"),
    Credit("Simple Icons", "https://github.com/simple-icons/simple-icons", "QQ 与哔哩哔哩图标，CC0 许可"),
)

private val CardMin = Dim.row + Space.x3
private val TileMin = Dim.avatarL + Space.xs
private const val BrandTint = 0.14f
private const val SubAlpha = 0.72f
private const val PressedCard = 0.97f
private const val PressedTile = 0.96f

fun openUrl(ctx: Context, url: String): Boolean = try {
    ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
} catch (_: ActivityNotFoundException) { false }
