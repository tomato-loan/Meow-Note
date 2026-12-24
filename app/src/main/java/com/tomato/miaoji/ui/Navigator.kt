package com.tomato.miaoji.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface Route : java.io.Serializable {
    val depth: Int
        get() = 1

    data object Home : Route {
        override val depth = 0
    }

    data class Editor(
        val id: String,
        val origin: String,
        val folder: String = "",
        val secret: Boolean = false,
        val text: String = "",
        val image: String = "",
        val title: String = "",
    ) : Route

    data class Search(val query: String = "") : Route

    data object Stats : Route

    data object Folders : Route

    data object Trash : Route

    data object Settings : Route

    data class Auth(val mode: AuthMode = AuthMode.Login) : Route

    data object Profile : Route

    data object Shares : Route

    data object Developer : Route

    data object History : Route

    data class Logs(val crash: Boolean) : Route

    data class Revisions(val id: String) : Route

    data object Calendar : Route

    data object Tags : Route

    data object Attachments : Route

    data object DevOptions : Route

    data object Data : Route

    // auto：从悬浮球、快捷方式进入时直接打开相机
    data class Scan(val auto: Boolean = false) : Route

    // 喵见
    data class FeedPost(val id: String, val comment: Boolean = false, val origin: String = "") : Route

    data class FeedUser(val uid: Long) : Route

    data class FeedTopic(val name: String) : Route

    data class FeedPeople(val uid: Long, val followers: Boolean) : Route

    data object FeedNotices : Route

    data class FeedSearch(val query: String = "") : Route
}

enum class AuthMode {
    Login,
    Register,
    Reset,
}

class Navigator(private val scope: CoroutineScope, restored: List<Route> = listOf(Route.Home)) {
    val stack = mutableStateListOf<Route>().apply { addAll(restored) }
    val forward = mutableStateOf(true)
    val snack = SnackbarHostState()
    // 由宿主注入的震动入口，撤销等 Snackbar 操作用
    var buzz: (com.tomato.miaoji.ui.kit.Buzz) -> Unit = {}
    // 宿主可以接管提示（悬浮写作面板收起时改用系统 Toast，免得提示随面板一起消失），返回 true 表示已处理
    var onToast: ((String) -> Boolean)? = null
    // 当前打开的独立窗口（底部弹窗、对话框、全屏层），提示条只画在最上面一层，免得被弹窗盖住
    val toastLayers = mutableStateListOf<Any>()
    val current: Route
        get() = stack.last()

    fun go(r: Route) {
        if (stack.last() == r) return
        forward.value = true
        stack.add(r)
    }

    fun replace(r: Route) {
        forward.value = true
        stack[stack.lastIndex] = r
    }

    fun back(): Boolean {
        if (stack.size <= 1) return false
        forward.value = false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun home() {
        forward.value = false
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun toast(msg: String, action: String? = null, onAction: () -> Unit = {}) {
        if (onToast?.invoke(msg) == true) return
        scope.launch {
            snack.currentSnackbarData?.dismiss()
            val r =
                snack.showSnackbar(
                    msg,
                    action,
                    duration =
                        if (action != null) SnackbarDuration.Long else SnackbarDuration.Short,
                )
            if (r == SnackbarResult.ActionPerformed) {
                if (action == "撤销") buzz(com.tomato.miaoji.ui.kit.Buzz.Undo)
                onAction()
            }
        }
    }
}

// 保存页面路径，不把分享来的长文或笔记正文塞进系统状态。未落盘的短模板只保留种子。
@androidx.compose.runtime.Composable
fun rememberNavigator(scope: CoroutineScope): Navigator =
    androidx.compose.runtime.saveable.rememberSaveable(
        saver =
            androidx.compose.runtime.saveable.listSaver<Navigator, Route>(
                save = { nav ->
                    nav.stack.map { route ->
                        if (route is Route.Editor)
                            route.copy(
                                text =
                                    if (route.origin in listOf("tag", "daily")) route.text else "",
                                title = route.title.take(120),
                            )
                        else route
                    }
                },
                restore = { Navigator(scope, it) },
            )
    ) {
        Navigator(scope)
    }

val LocalNav = staticCompositionLocalOf<Navigator> { error("Navigator missing") }
