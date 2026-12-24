package com.tomato.miaoji.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class User(
    val id: Long,
    val email: String,
    val nickname: String,
    val bio: String,
    val avatarVer: Int,
    val created: Long,
    // 个人主页头图的版本，0 表示未设置
    val coverVer: Int = 0,
) {
    companion object {
        fun from(o: JSONObject) =
            User(
                o.getLong("id"),
                o.getString("email"),
                o.getString("nickname"),
                o.optString("bio"),
                o.optInt("avatarVer"),
                o.optLong("created"),
                o.optInt("coverVer"),
            )
    }

    fun toJson(): JSONObject =
        JSONObject()
            .put("id", id)
            .put("email", email)
            .put("nickname", nickname)
            .put("bio", bio)
            .put("avatarVer", avatarVer)
            .put("created", created)
            .put("coverVer", coverVer)
}

class Account(private val prefs: Prefs, private val api: Api, private val cacheDir: File) {
    private val _user =
        MutableStateFlow(
            prefs.userJson
                .takeIf { it.isNotEmpty() && prefs.token.isNotEmpty() }
                ?.let {
                    runCatching { User.from(JSONObject(it)) }.getOrNull()
                }
        )
    val user: StateFlow<User?> = _user.asStateFlow()

    private val _avatar = MutableStateFlow<Bitmap?>(null)
    val avatar: StateFlow<Bitmap?> = _avatar.asStateFlow()

    var onSignedIn: (() -> Unit)? = null

    private val device = "${Build.MANUFACTURER} ${Build.MODEL}".take(60)

    private fun store(o: JSONObject) {
        val u = User.from(o.getJSONObject("user"))
        o.optString("token").takeIf { it.isNotEmpty() }?.let { prefs.token = it }
        prefs.userJson = u.toJson().toString()
        _user.value = u
    }

    suspend fun sendCode(email: String, purpose: String): Int =
        api.post("/code", JSONObject().put("email", email.trim()).put("purpose", purpose))
            .optInt("cooldown", 60)

    suspend fun register(email: String, code: String, password: String, nickname: String) {
        store(
            api.post(
                "/register",
                JSONObject()
                    .put("email", email.trim())
                    .put("code", code.trim())
                    .put("password", password)
                    .put("nickname", nickname.trim())
                    .put("device", device),
            )
        )
        onSignedIn?.invoke()
    }

    suspend fun login(email: String, password: String) {
        store(
            api.post(
                "/login",
                JSONObject()
                    .put("email", email.trim())
                    .put("password", password)
                    .put("device", device),
            )
        )
        loadAvatar()
        onSignedIn?.invoke()
    }

    suspend fun reset(email: String, code: String, password: String) {
        api.post(
            "/reset",
            JSONObject()
                .put("email", email.trim())
                .put("code", code.trim())
                .put("password", password),
        )
    }

    suspend fun refresh() {
        if (prefs.token.isEmpty()) return
        try {
            store(api.get("/me"))
            loadAvatar()
        } catch (e: ApiException) {
            if (e.code == "unauthorized") clear()
        }
    }

    suspend fun updateProfile(nickname: String, bio: String) =
        store(
            api.post(
                "/profile",
                JSONObject().put("nickname", nickname.trim()).put("bio", bio.trim()),
            )
        )

    suspend fun changePassword(old: String, new: String) {
        api.post("/password", JSONObject().put("old", old).put("password", new))
    }

    suspend fun uploadAvatar(bmp: Bitmap) {
        val bytes =
            withContext(Dispatchers.Default) {
                val side = minOf(bmp.width, bmp.height)
                val square =
                    Bitmap.createBitmap(
                        bmp,
                        (bmp.width - side) / 2,
                        (bmp.height - side) / 2,
                        side,
                        side,
                    )
                val scaled = Bitmap.createScaledBitmap(square, 384, 384, true)
                ByteArrayOutputStream()
                    .also { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
                    .toByteArray()
            }
        store(
            api.post(
                "/avatar",
                JSONObject().put("image", Base64.encodeToString(bytes, Base64.NO_WRAP)),
            )
        )
        withContext(Dispatchers.IO) { avatarFile().writeBytes(bytes) }
        _avatar.value = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    // 个人主页头图：按 16:9 居中裁切压缩后上传，返回上传的字节供缓存
    suspend fun uploadCover(bmp: Bitmap): Pair<Int, ByteArray> {
        val bytes =
            withContext(Dispatchers.Default) {
                val w = bmp.width
                val h = minOf(bmp.height, w * 9 / 16).coerceAtLeast(1)
                val cropped = Bitmap.createBitmap(bmp, 0, (bmp.height - h) / 2, w, h)
                Feed.jpeg(cropped, 1600, 86)
            }
        val ver =
            api.post(
                    "/feed/cover",
                    JSONObject().put("image", Base64.encodeToString(bytes, Base64.NO_WRAP)),
                )
                .getInt("coverVer")
        _user.value?.let { u ->
            val n = u.copy(coverVer = ver)
            prefs.userJson = n.toJson().toString()
            _user.value = n
        }
        return ver to bytes
    }

    suspend fun removeCover() {
        api.post("/feed/cover/delete")
        _user.value?.let { u ->
            val n = u.copy(coverVer = 0)
            prefs.userJson = n.toJson().toString()
            _user.value = n
        }
    }

    suspend fun loadAvatar() {
        val u = _user.value ?: return
        if (u.avatarVer == 0) {
            _avatar.value = null
            return
        }
        val f = avatarFile()
        withContext(Dispatchers.IO) {
            val bytes =
                if (f.exists()) f.readBytes()
                else
                    runCatching { api.bytes("/avatar/${u.id}?v=${u.avatarVer}") }
                        .getOrNull()
                        ?.also {
                            cacheDir
                                .listFiles { x -> x.name.startsWith("avatar_") }
                                ?.forEach { it.delete() }
                            f.writeBytes(it)
                        }
            _avatar.value = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        }
    }

    suspend fun logout() {
        runCatching { api.post("/logout") }
        clear()
    }

    suspend fun deleteAccount(password: String) {
        api.post("/delete", JSONObject().put("password", password))
        clear()
    }

    private fun clear() {
        prefs.token = ""
        prefs.userJson = ""
        prefs.cursor = 0
        _user.value = null
        _avatar.value = null
    }

    private fun avatarFile(): File {
        val u = _user.value
        return File(cacheDir, "avatar_${u?.id}_${u?.avatarVer}.img")
    }
}
