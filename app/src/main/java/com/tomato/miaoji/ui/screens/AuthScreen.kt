package com.tomato.miaoji.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.tomato.miaoji.MiaojiApp
import com.tomato.miaoji.R
import com.tomato.miaoji.data.ApiException
import com.tomato.miaoji.ui.AuthMode
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.Route
import com.tomato.miaoji.ui.kit.Busy
import com.tomato.miaoji.ui.kit.Buzz
import com.tomato.miaoji.ui.kit.CookieImage
import com.tomato.miaoji.ui.kit.pressScale
import com.tomato.miaoji.ui.kit.tapped
import com.tomato.miaoji.ui.theme.Dim
import com.tomato.miaoji.ui.theme.Motion
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val emailRe = Regex("""^[^@\s]+@[^@\s]+\.[A-Za-z]{2,}$""")

fun pwProblem(p: String): String? =
    when {
        p.length < 8 -> "密码至少 8 位"
        p.first().isWhitespace() || p.last().isWhitespace() -> "密码首尾不能有空格"
        !p.any { it.isLetter() } || !p.any { it.isDigit() } -> "密码需同时包含字母和数字"
        else -> null
    }

// 常见邮箱域名，用来发现 qq.con、gmial.com 这类手误
private val knownDomains =
    listOf(
        "qq.com",
        "foxmail.com",
        "163.com",
        "126.com",
        "yeah.net",
        "139.com",
        "sina.com",
        "sohu.com",
        "gmail.com",
        "outlook.com",
        "hotmail.com",
        "icloud.com",
        "yahoo.com",
    )

private fun editDistance(a: String, b: String): Int {
    val d = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        var prev = d[0]
        d[0] = i
        for (j in 1..b.length) {
            val cur = d[j]
            d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
    }
    return d[b.length]
}

// 域名与常见邮箱只差一两个字母时，给出建议的完整邮箱；否则返回 null
fun domainSuggestion(email: String): String? {
    val at = email.lastIndexOf('@')
    if (at <= 0 || at == email.lastIndex) return null
    val domain = email.substring(at + 1).lowercase()
    if (domain in knownDomains) return null
    val best = knownDomains.minBy { editDistance(domain, it) }
    val limit = if (best.length >= 9) 2 else 1
    return if (editDistance(domain, best) <= limit) email.substring(0, at + 1) + best else null
}

// 0 到 3：长度、字母数字混合、含符号或超过 12 位
private fun strength(p: String): Int {
    if (p.isEmpty()) return 0
    var s = 0
    if (p.length >= 8) s++
    if (p.any { it.isLetter() } && p.any { it.isDigit() }) s++
    if (p.length >= 12 || p.any { !it.isLetterOrDigit() }) s++
    return s
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AuthScreen(start: AuthMode) {
    val app = MiaojiApp.instance
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    var mode by rememberSaveable { mutableStateOf(start) }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var code by rememberSaveable { mutableStateOf("") }
    var nickname by rememberSaveable { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf(false) }
    var cooldown by rememberSaveable { mutableIntStateOf(0) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    // 报错旁的快捷操作：register 去注册，reset 找回密码
    var errorAction by rememberSaveable { mutableStateOf<String?>(null) }
    // 验证码实际发往的邮箱，显示在验证码输入框下方，填错时一眼能看出来
    var sentTo by rememberSaveable { mutableStateOf("") }
    var emailChecked by rememberSaveable { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val dens = LocalDensity.current
    // 键盘高度只增不减（切换邮箱与密码键盘时高度会变），收起时才归零，避免两框来回跳动
    val ime = WindowInsets.ime.getBottom(dens)
    val imeTarget = WindowInsets.imeAnimationTarget.getBottom(dens)
    var imeHeld by remember { mutableIntStateOf(0) }
    LaunchedEffect(ime, imeTarget) { imeHeld = if (imeTarget == 0) ime else maxOf(imeHeld, ime) }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown--
        }
    }

    // 每次读取都按当前输入重新判断；不要缓存成普通变量，否则按钮回调会拿到页面打开时的旧结果
    fun emailValid() = emailRe.matches(email.trim())
    val emailOk = emailValid()
    val scheme = MaterialTheme.colorScheme

    fun fail(msg: String, action: String? = null) {
        error = msg
        errorAction = action
        haptic.performHapticFeedback(HapticFeedbackType.Reject)
        scope.launch {
            for (x in listOf(14f, -10f, 6f, -3f, 0f)) shake.animateTo(x, Motion.fastSpatial())
        }
    }

    fun switch(m: AuthMode) {
        mode = m
        error = null
        errorAction = null
        password = ""
        code = ""
        emailChecked = false
        sentTo = ""
        cooldown = 0
    }

    fun apiFail(e: ApiException) =
        when (e.code) {
            "no_user" -> fail("这个邮箱还没有注册，请检查是否输错", if (mode == AuthMode.Login) "register" else null)
            "wrong_password" -> fail("密码不正确", "reset")
            "email_taken" -> fail(e.message ?: "该邮箱已注册", "login")
            else -> fail(e.message ?: "操作失败")
        }

    fun run(block: suspend () -> Unit) {
        error = null
        errorAction = null
        busy = true
        scope.launch {
            try {
                block()
            } catch (e: ApiException) {
                apiFail(e)
            } catch (_: Exception) {
                fail("操作失败，请稍后再试")
            }
            busy = false
        }
    }

    fun sendCode() {
        if (!emailValid()) {
            fail("邮箱格式不正确，请检查后再获取验证码")
            return
        }
        error = null
        errorAction = null
        sending = true
        scope.launch {
            try {
                cooldown =
                    app.account.sendCode(email, if (mode == AuthMode.Reset) "reset" else "register")
                sentTo = email.trim().lowercase()
                nav.toast("验证码已发送")
            } catch (e: ApiException) {
                apiFail(e)
            }
            sending = false
        }
    }

    fun submit() {
        focus.clearFocus()
        emailChecked = true
        if (!emailValid()) {
            fail("邮箱格式不正确，请检查 @ 后的域名")
            return
        }
        when (mode) {
            AuthMode.Login -> {
                if (password.isEmpty()) {
                    fail("请输入密码")
                    return
                }
                run {
                    app.account.login(email, password)
                    nav.toast("已登录，正在同步")
                    nav.replace(Route.Profile)
                }
            }
            AuthMode.Register -> {
                if (code.length != 6) {
                    fail("请输入 6 位验证码")
                    return
                }
                pwProblem(password)?.let {
                    fail(it)
                    return
                }
                run {
                    app.account.register(email, code, password, nickname)
                    nav.toast("注册成功")
                    nav.replace(Route.Profile)
                }
            }
            AuthMode.Reset -> {
                if (code.length != 6) {
                    fail("请输入 6 位验证码")
                    return
                }
                pwProblem(password)?.let {
                    fail(it)
                    return
                }
                run {
                    app.account.reset(email, code, password)
                    nav.toast("密码已重置，请登录")
                    switch(AuthMode.Login)
                }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(com.tomato.miaoji.ui.kit.pageColor())) {
        Column(
            Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(
                    bottom =
                        with(dens) {
                            maxOf(imeHeld, WindowInsets.navigationBars.getBottom(dens)).toDp()
                        }
                )
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().height(Dim.bar).padding(horizontal = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = tapped(Buzz.Back) { nav.back() }) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回")
                }
                Spacer(Modifier.weight(1f))
                CookieImage(
                    painterResource(R.drawable.miaoji_mark),
                    null,
                    Dim.avatarS + Space.s,
                    Modifier.padding(end = Space.l),
                )
            }
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = Space.xxl)) {
                Spacer(Modifier.height(Space.s))
                AnimatedContent(
                    mode,
                    transitionSpec = {
                        (slideInVertically(Motion.defaultSpatial()) { it / 3 } +
                                fadeIn(Motion.defaultEffects()))
                            .togetherWith(
                                slideOutVertically(Motion.fastSpatial()) { -it / 3 } +
                                    fadeOut(Motion.fastEffects())
                            )
                    },
                    label = "headline",
                ) { m ->
                    Column {
                        Text(
                            when (m) {
                                AuthMode.Login -> "欢迎回来"
                                AuthMode.Register -> "创建喵记账号"
                                AuthMode.Reset -> "找回密码"
                            },
                            style = MaterialTheme.typography.displaySmall,
                        )
                        Text(
                            when (m) {
                                AuthMode.Login -> "多设备同步笔记与待办"
                                AuthMode.Register -> "验证码 10 分钟内有效"
                                AuthMode.Reset -> "验证邮箱后设置新密码"
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                            minLines = 2,
                            maxLines = 2,
                            modifier = Modifier.padding(top = Space.s),
                        )
                    }
                }
                Spacer(Modifier.height(Space.xxl))
                AnimatedContent(
                    mode == AuthMode.Reset,
                    transitionSpec = {
                        fadeIn(Motion.defaultEffects()).togetherWith(fadeOut(Motion.fastEffects()))
                    },
                    label = "seg",
                ) { reset ->
                    if (!reset)
                        ModeSwitch(
                            register = mode == AuthMode.Register,
                            onLogin = { switch(AuthMode.Login) },
                            onRegister = { switch(AuthMode.Register) },
                        )
                    else
                        Row(
                            Modifier.fillMaxWidth().height(Dim.touch + Space.s),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Key, null, tint = scheme.primary)
                            Spacer(Modifier.width(Space.m))
                            Text(
                                "通过邮箱验证码重置密码",
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.primary,
                            )
                        }
                }
                Spacer(Modifier.height(Space.xl))

                // 间距放进各自的显隐块里，随高度一起收放，切换模式时下方输入框不再跳动
                val fold =
                    androidx.compose.animation.core.spring<androidx.compose.ui.unit.IntSize>(
                        dampingRatio = 1f,
                        stiffness = 520f,
                        visibilityThreshold = androidx.compose.ui.unit.IntSize(1, 1),
                    )
                val grow =
                    expandVertically(fold, expandFrom = Alignment.Top) +
                        fadeIn(Motion.defaultEffects())
                val shrink =
                    shrinkVertically(fold, shrinkTowards = Alignment.Top) +
                        fadeOut(Motion.fastEffects())
                Column {
                    val suggestion = if (emailOk) domainSuggestion(email.trim()) else null
                    val emailSupport: (@Composable () -> Unit)? =
                        when {
                            suggestion != null -> {
                                {
                                    Text(
                                        "是不是 $suggestion？点按改正",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.primary,
                                        modifier =
                                            Modifier.clickable {
                                                email = suggestion
                                                error = null
                                                errorAction = null
                                            },
                                    )
                                }
                            }
                            emailChecked && email.isNotEmpty() && !emailOk -> {
                                { Text("邮箱格式不正确", style = MaterialTheme.typography.bodyMedium) }
                            }
                            else -> null
                        }
                    val codeSupport: (@Composable () -> Unit)? =
                        when {
                            sentTo.isEmpty() -> null
                            sentTo == email.trim().lowercase() -> {
                                {
                                    Text(
                                        "验证码已发送至 $sentTo",
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                            else -> {
                                {
                                    Text(
                                        "邮箱已修改，请重新获取验证码",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.error,
                                    )
                                }
                            }
                        }
                    Field(
                        email,
                        {
                            email =
                                it.filterNot { c ->
                                        c.isWhitespace() || c in "\u200b\u200c\u200d\u2060\ufeff"
                                    }
                                    .take(120)
                            error = null
                            errorAction = null
                        },
                        "邮箱",
                        Icons.Rounded.AlternateEmail,
                        KeyboardType.Email,
                        isError = emailChecked && email.isNotEmpty() && !emailOk,
                        supporting = emailSupport,
                        modifier =
                            Modifier.onFocusChanged {
                                if (it.isFocused) emailChecked = false
                                else if (email.isNotEmpty()) emailChecked = true
                            },
                    )
                    AnimatedVisibility(mode != AuthMode.Login, enter = grow, exit = shrink) {
                        Field(
                            code,
                            { v -> code = v.filter { it.isDigit() }.take(6) },
                            "6 位验证码",
                            Icons.Rounded.Key,
                            KeyboardType.NumberPassword,
                            modifier = Modifier.padding(top = Space.m),
                            supporting = codeSupport,
                            trailing = {
                                TextButton(
                                    onClick = tapped { sendCode() },
                                    enabled = cooldown == 0 && !sending,
                                    modifier = Modifier.padding(end = Space.xs),
                                ) {
                                    AnimatedContent(
                                        when {
                                            sending -> "发送中"
                                            cooldown > 0 -> "$cooldown 秒后重发"
                                            else -> "获取验证码"
                                        },
                                        transitionSpec = {
                                            fadeIn(Motion.fastEffects())
                                                .togetherWith(fadeOut(Motion.fastEffects()))
                                        },
                                        label = "code",
                                    ) {
                                        Text(it)
                                    }
                                }
                            },
                        )
                    }
                    AnimatedVisibility(mode == AuthMode.Register, enter = grow, exit = shrink) {
                        Field(
                            nickname,
                            { nickname = it.replace("\n", "").take(20) },
                            "昵称（选填）",
                            Icons.Rounded.Person,
                            KeyboardType.Text,
                            modifier = Modifier.padding(top = Space.m),
                        )
                    }
                    OutlinedTextField(
                        password,
                        {
                            password = it.take(64)
                            error = null
                            errorAction = null
                        },
                        label = { Text(if (mode == AuthMode.Login) "密码" else "新密码") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(Radius.l),
                        visualTransformation =
                            if (showPw) VisualTransformation.None
                            else PasswordVisualTransformation(),
                        keyboardOptions =
                            KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        trailingIcon = {
                            IconButton(onClick = tapped { showPw = !showPw }) {
                                Icon(
                                    if (showPw) Icons.Rounded.VisibilityOff
                                    else Icons.Rounded.Visibility,
                                    if (showPw) "隐藏密码" else "显示密码",
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = Space.m),
                    )
                    AnimatedVisibility(
                        mode != AuthMode.Login && password.isNotEmpty(),
                        enter = grow,
                        exit = shrink,
                    ) {
                        Box(Modifier.padding(top = Space.m)) {
                            StrengthBar(strength(password), pwProblem(password))
                        }
                    }
                }

                AnimatedVisibility(error != null, enter = grow, exit = shrink) {
                    var last by remember { mutableStateOf("") }
                    error?.let { last = it }
                    Row(
                        Modifier.padding(top = Space.l)
                            .fillMaxWidth()
                            .graphicsLayer { translationX = shake.value * density }
                            .clip(RoundedCornerShape(Radius.l))
                            .background(scheme.errorContainer)
                            .padding(Space.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, null, tint = scheme.onErrorContainer)
                        Spacer(Modifier.width(Space.m))
                        Text(
                            last,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        val act = errorAction
                        if (act != null) {
                            Spacer(Modifier.width(Space.s))
                            TextButton(
                                onClick =
                                    tapped {
                                        when (act) {
                                            "register" -> switch(AuthMode.Register)
                                            "reset" -> switch(AuthMode.Reset)
                                            else -> switch(AuthMode.Login)
                                        }
                                    }
                            ) {
                                Text(
                                    when (act) {
                                        "register" -> "去注册"
                                        "reset" -> "找回密码"
                                        else -> "去登录"
                                    },
                                    color = scheme.onErrorContainer,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Space.xxl))
                Button(
                    onClick = tapped { submit() },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) {
                    AnimatedContent(
                        busy,
                        transitionSpec = {
                            fadeIn(Motion.fastEffects()).togetherWith(fadeOut(Motion.fastEffects()))
                        },
                        label = "busy",
                    ) { b ->
                        if (b) Busy(color = scheme.onPrimary)
                        else
                            Text(
                                when (mode) {
                                    AuthMode.Login -> "登录"
                                    AuthMode.Register -> "注册并登录"
                                    AuthMode.Reset -> "重置密码"
                                },
                                style = MaterialTheme.typography.titleMedium,
                            )
                    }
                }
                Box(
                    Modifier.fillMaxWidth().padding(vertical = Space.m),
                    contentAlignment = Alignment.Center,
                ) {
                    when (mode) {
                        AuthMode.Login ->
                            TextButton(onClick = tapped { switch(AuthMode.Reset) }) { Text("忘记密码") }
                        AuthMode.Reset ->
                            TextButton(onClick = tapped { switch(AuthMode.Login) }) { Text("返回登录") }
                        AuthMode.Register -> Unit
                    }
                }
                Spacer(Modifier.height(Space.x4))
            }
        }
    }
}

@Composable
private fun ModeSwitch(register: Boolean, onLogin: () -> Unit, onRegister: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val buzz = com.tomato.miaoji.ui.kit.rememberBuzz()
    Surface(
        shape = CircleShape,
        color = scheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        BoxWithConstraints(Modifier.padding(Space.xs)) {
            val half = maxWidth / 2
            val x by
                animateDpAsState(
                    if (register) half else 0.dp,
                    Motion.defaultSpatial(),
                    label = "seg",
                )
            Box(
                Modifier.offset(x = x)
                    .width(half)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(scheme.primary)
            )
            Row {
                listOf("登录" to !register, "注册" to register).forEachIndexed { i, (label, on) ->
                    val fg by
                        animateColorAsState(
                            if (on) scheme.onPrimary else scheme.onSurfaceVariant,
                            Motion.defaultEffects(),
                            label = "segf",
                        )
                    val source = remember {
                        androidx.compose.foundation.interaction.MutableInteractionSource()
                    }
                    Box(
                        Modifier.width(half)
                            .height(48.dp)
                            .pressScale(source, 0.95f)
                            .clip(CircleShape)
                            .clickable(interactionSource = source, indication = null) {
                                if (!on) buzz(com.tomato.miaoji.ui.kit.Buzz.Segment)
                                if (i == 0) onLogin() else onRegister()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = MaterialTheme.typography.titleMedium, color = fg)
                    }
                }
            }
        }
    }
}

@Composable
private fun StrengthBar(level: Int, problem: String?) {
    val scheme = MaterialTheme.colorScheme
    val tint =
        when (level) {
            0,
            1 -> scheme.error
            2 -> scheme.tertiary
            else -> scheme.primary
        }
    Column(Modifier.fillMaxWidth().padding(horizontal = Space.xs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            repeat(3) { i ->
                val c by
                    animateColorAsState(
                        if (i < level) tint else scheme.surfaceContainerHighest,
                        Motion.defaultEffects(),
                        label = "bar$i",
                    )
                Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(c))
            }
        }
        Text(
            problem
                ?: when (level) {
                    3 -> "密码强度高"
                    else -> "密码强度中等，可加入符号或增加长度"
                },
            style = MaterialTheme.typography.bodyMedium,
            color = if (problem != null) scheme.error else scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Space.s),
        )
    }
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    icon: ImageVector,
    type: KeyboardType,
    isError: Boolean = false,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    supporting: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value,
        onChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(Radius.l),
        leadingIcon = { Icon(icon, null) },
        trailingIcon = trailing,
        isError = isError,
        supportingText = supporting,
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ImeAction.Next),
        modifier = modifier.fillMaxWidth(),
    )
}
