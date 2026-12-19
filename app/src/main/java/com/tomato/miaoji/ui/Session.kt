package com.tomato.miaoji.ui

import android.app.Activity
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.runtime.mutableStateOf
import com.tomato.miaoji.MiaojiApp

enum class PinMode {
    Verify,
    Create,
}

class PinRequest(val mode: PinMode, val title: String, val onSuccess: () -> Unit)

// 进程内的解锁状态，退到后台超时后重置
object Session {
    val secretUnlocked = mutableStateOf(false)
    val appLocked = mutableStateOf(false)
    val pin = mutableStateOf<PinRequest?>(null)
    private var backgroundAt = 0L

    fun onStop() {
        backgroundAt = System.currentTimeMillis()
    }

    fun onStart() {
        val app = MiaojiApp.instance
        val away = backgroundAt > 0 && System.currentTimeMillis() - backgroundAt > 30_000
        if (away) secretUnlocked.value = false
        if (
            app.prefs.settings.value.appLock &&
                app.prefs.pinHash.isNotEmpty() &&
                (backgroundAt == 0L || away)
        )
            appLocked.value = true
    }

    fun unlockSecret(activity: Activity?, onOk: () -> Unit) {
        if (secretUnlocked.value) {
            onOk()
            return
        }
        verify(activity, "查看私密笔记") {
            secretUnlocked.value = true
            onOk()
        }
    }

    fun verify(activity: Activity?, title: String, onOk: () -> Unit) {
        val prefs = MiaojiApp.instance.prefs
        if (prefs.pinHash.isEmpty()) {
            pin.value = PinRequest(PinMode.Create, "设置 4 位数字密码") { onOk() }
            return
        }
        val fallback = { pin.value = PinRequest(PinMode.Verify, title, onOk) }
        if (activity != null && prefs.settings.value.biometric && biometricAvailable(activity)) {
            biometric(activity, title, onOk, fallback)
        } else fallback()
    }

    fun biometricAvailable(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val pm = activity.packageManager
        val hw =
            pm.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) ||
                pm.hasSystemFeature(PackageManager.FEATURE_FACE) ||
                pm.hasSystemFeature(PackageManager.FEATURE_IRIS)
        if (!hw) return false
        val bm =
            activity.getSystemService(android.hardware.biometrics.BiometricManager::class.java)
                ?: return false
        return bm.canAuthenticate() ==
            android.hardware.biometrics.BiometricManager.BIOMETRIC_SUCCESS
    }

    fun biometric(activity: Activity, title: String, onOk: () -> Unit, fallback: () -> Unit) {
        if (Build.VERSION.SDK_INT < 29) {
            fallback()
            return
        }
        val prompt =
            BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setNegativeButton("使用数字密码", activity.mainExecutor) { _, _ -> fallback() }
                .build()
        prompt.authenticate(
            CancellationSignal(),
            activity.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult?
                ) = onOk()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    if (
                        errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    )
                        fallback()
                }
            },
        )
    }
}
