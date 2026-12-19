package com.tomato.miaoji

import com.tomato.miaoji.data.Crypto
import com.tomato.miaoji.data.WrongPasswordException
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CryptoTest {
    @Test
    fun pbkdf2MatchesJdk() {
        val salt = "盐值salt".toByteArray()
        val jdk =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec("喵记密码".toCharArray(), salt, 2000, 256))
                .encoded
        assertArrayEquals(jdk, Crypto.pbkdf2("喵记密码".toCharArray(), salt, 2000))
    }

    @Test
    fun roundTripAndWrongPassword() {
        val data = "笔记内容".repeat(500).toByteArray()
        val enc = Crypto.encrypt(data, "abc123".toCharArray(), iterations = 2000)
        assertTrue(Crypto.isEncrypted(enc))
        assertArrayEquals(data, Crypto.decrypt(enc, "abc123".toCharArray()))
        try {
            Crypto.decrypt(enc, "wrong1".toCharArray())
            fail("应当拒绝错误密码")
        } catch (_: WrongPasswordException) {}
        val tampered = enc.copyOf().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        try {
            Crypto.decrypt(tampered, "abc123".toCharArray())
            fail("应当发现篡改")
        } catch (_: WrongPasswordException) {}
    }

    @Test
    fun streamingMatches() {
        val data = ByteArray(300_000) { (it % 251).toByte() }
        val out = ByteArrayOutputStream()
        Crypto.encryptingStream(out, "pw1234".toCharArray(), iterations = 2000).use {
            it.write(data)
        }
        val back =
            Crypto.decryptingStream(ByteArrayInputStream(out.toByteArray()), "pw1234".toCharArray())
                .use { it.readBytes() }
        assertArrayEquals(data, back)
        val wrong = runCatching {
            Crypto.decryptingStream(ByteArrayInputStream(out.toByteArray()), "nope00".toCharArray())
                .use { it.readBytes() }
        }
        assertTrue(wrong.isFailure && Crypto.isAuthFailure(wrong.exceptionOrNull()!!))
        assertNotEquals(0, out.size())
    }
}
