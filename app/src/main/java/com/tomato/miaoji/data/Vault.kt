package com.tomato.miaoji.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// 本机敏感配置（如 WebDAV 密码）用 Android Keystore 中的 AES 密钥加密后再存入偏好设置
object Vault {
    private const val ALIAS = "miaoji_vault"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let {
            return it
        }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(
            KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return g.generateKey()
    }

    fun seal(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
                val c =
                    Cipher.getInstance("AES/GCM/NoPadding").apply {
                        init(Cipher.ENCRYPT_MODE, key())
                    }
                val out = c.iv + c.doFinal(plain.toByteArray())
                Base64.encodeToString(out, Base64.NO_WRAP)
            }
            .getOrDefault("")
    }

    fun open(sealed: String): String {
        if (sealed.isEmpty()) return ""
        return runCatching {
                val raw = Base64.decode(sealed, Base64.NO_WRAP)
                val c =
                    Cipher.getInstance("AES/GCM/NoPadding").apply {
                        init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
                    }
                String(c.doFinal(raw, 12, raw.size - 12))
            }
            .getOrDefault("")
    }
}
