package com.tomato.miaoji.data

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class WrongPasswordException : Exception("密码不正确，或文件已损坏")

// 加密备份：PBKDF2-HMAC-SHA256 派生密钥，AES-256-GCM 加密；文件头 MJENC1 + 迭代次数 + 盐 + 随机数
object Crypto {
    private val MAGIC = "MJENC1".toByteArray()
    const val ITERATIONS = 120_000

    fun isEncrypted(head: ByteArray) =
        head.size >= MAGIC.size && head.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)

    // PBKDF2WithHmacSHA256 在 Android 8.0 以下不可用，这里按 RFC 8018 自行实现，输出 32 字节
    fun pbkdf2(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(
            SecretKeySpec(
                String(password).toByteArray(Charsets.UTF_8).let {
                    if (it.isEmpty()) byteArrayOf(0) else it
                },
                "HmacSHA256",
            )
        )
        mac.update(salt)
        mac.update(byteArrayOf(0, 0, 0, 1))
        var u = mac.doFinal()
        val out = u.copyOf()
        repeat(iterations - 1) {
            u = mac.doFinal(u)
            for (i in out.indices) out[i] = (out[i].toInt() xor u[i].toInt()).toByte()
        }
        return out
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int) =
        SecretKeySpec(pbkdf2(password, salt, iterations), "AES")

    fun encrypt(plain: ByteArray, password: CharArray, iterations: Int = ITERATIONS): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        val body = c.doFinal(plain)
        return ByteArrayOutputStream()
            .apply {
                write(MAGIC)
                write(
                    byteArrayOf(
                        (iterations ushr 24).toByte(),
                        (iterations ushr 16).toByte(),
                        (iterations ushr 8).toByte(),
                        iterations.toByte(),
                    )
                )
                write(salt)
                write(iv)
                write(body)
            }
            .toByteArray()
    }

    fun decrypt(data: ByteArray, password: CharArray): ByteArray {
        if (!isEncrypted(data) || data.size < MAGIC.size + 4 + 16 + 12 + 16)
            throw IllegalArgumentException("不是喵记加密备份")
        var p = MAGIC.size
        val it =
            ((data[p].toInt() and 0xff) shl 24) or
                ((data[p + 1].toInt() and 0xff) shl 16) or
                ((data[p + 2].toInt() and 0xff) shl 8) or
                (data[p + 3].toInt() and 0xff)
        p += 4
        if (it !in 1_000..10_000_000) throw IllegalArgumentException("不是喵记加密备份")
        val salt = data.copyOfRange(p, p + 16)
        p += 16
        val iv = data.copyOfRange(p, p + 12)
        p += 12
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt, it), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        return try {
            c.doFinal(data, p, data.size - p)
        } catch (_: AEADBadTagException) {
            throw WrongPasswordException()
        }
    }

    // 流式加解密，用于含图片的大备份
    fun encryptingStream(
        os: java.io.OutputStream,
        password: CharArray,
        iterations: Int = ITERATIONS,
    ): java.io.OutputStream {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also(rnd::nextBytes)
        val iv = ByteArray(12).also(rnd::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        os.write(MAGIC)
        os.write(
            byteArrayOf(
                (iterations ushr 24).toByte(),
                (iterations ushr 16).toByte(),
                (iterations ushr 8).toByte(),
                iterations.toByte(),
            )
        )
        os.write(salt)
        os.write(iv)
        return javax.crypto.CipherOutputStream(os, c)
    }

    fun decryptingStream(ins: java.io.InputStream, password: CharArray): java.io.InputStream {
        val head = ByteArray(MAGIC.size + 4 + 16 + 12)
        var r = 0
        while (r < head.size) {
            val k = ins.read(head, r, head.size - r)
            if (k < 0) break
            r += k
        }
        if (r < head.size || !isEncrypted(head)) throw IllegalArgumentException("不是喵记加密备份")
        var p = MAGIC.size
        val it =
            ((head[p].toInt() and 0xff) shl 24) or
                ((head[p + 1].toInt() and 0xff) shl 16) or
                ((head[p + 2].toInt() and 0xff) shl 8) or
                (head[p + 3].toInt() and 0xff)
        p += 4
        if (it !in 1_000..10_000_000) throw IllegalArgumentException("不是喵记加密备份")
        val salt = head.copyOfRange(p, p + 16)
        p += 16
        val iv = head.copyOfRange(p, p + 12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(password, salt, it), GCMParameterSpec(128, iv))
        c.updateAAD(MAGIC)
        return javax.crypto.CipherInputStream(ins, c)
    }

    fun isAuthFailure(e: Throwable): Boolean {
        var t: Throwable? = e
        while (t != null) {
            if (
                t is AEADBadTagException ||
                    t is javax.crypto.BadPaddingException ||
                    t.message?.contains("BAD_DECRYPT") == true ||
                    t.message?.contains("mac check", true) == true ||
                    t.message?.contains("Tag mismatch", true) == true
            )
                return true
            t = t.cause
        }
        return false
    }
}
