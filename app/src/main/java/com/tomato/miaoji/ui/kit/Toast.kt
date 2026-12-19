package com.tomato.miaoji.ui.kit

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.tomato.miaoji.ui.LocalNav
import com.tomato.miaoji.ui.theme.Radius
import com.tomato.miaoji.ui.theme.Space

// 提示条的统一样式：主界面和各个弹窗窗口共用
@Composable
fun ToastHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) {
        Snackbar(
            it,
            shape = RoundedCornerShape(Radius.l),
            containerColor = MaterialTheme.colorScheme.inverseSurface,
        )
    }
}

// 弹窗是独立窗口，会盖住主界面的提示条：每个弹窗窗口登记一层，只有最上面那层画提示条
@Composable
fun ToastLayer(modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val token = remember { Any() }
    DisposableEffect(nav) {
        nav.toastLayers.add(token)
        onDispose { nav.toastLayers.remove(token) }
    }
    if (nav.toastLayers.lastOrNull() === token)
        ToastHost(
            nav.snack,
            modifier.windowInsetsPadding(WindowInsets.navigationBars).imePadding().padding(Space.l),
        )
}
