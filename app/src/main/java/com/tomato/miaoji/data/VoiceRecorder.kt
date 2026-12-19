package com.tomato.miaoji.data

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// 录音：16kHz 单声道 16 位，实时输出音量供波形使用，停止后封装为 WAV 交给服务器识别
class VoiceRecorder(private val scope: CoroutineScope) {
    private val rate = 16_000
    private val pcm = ByteArrayOutputStream()
    private var record: AudioRecord? = null
    private var job: Job? = null
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()
    private val _millis = MutableStateFlow(0L)
    val millis: StateFlow<Long> = _millis.asStateFlow()

    val maxMillis = 120_000L

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        stop()
        pcm.reset()
        val min =
            AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
        if (min <= 0) return false
        val r =
            runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    min * 4,
                )
            }
                .getOrNull() ?: return false
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            return false
        }
        runCatching { r.startRecording() }
            .onFailure {
                r.release()
                return false
            }
        record = r
        job =
            scope.launch(Dispatchers.IO) {
                val buf = ShortArray(rate / 20)
                val bytes = ByteBuffer.allocate(buf.size * 2).order(ByteOrder.LITTLE_ENDIAN)
                while (isActive) {
                    val n = r.read(buf, 0, buf.size)
                    if (n <= 0) continue
                    var sum = 0.0
                    bytes.clear()
                    for (i in 0 until n) {
                        val v = buf[i].toInt()
                        sum += v * v
                        bytes.putShort(buf[i])
                    }
                    synchronized(pcm) { pcm.write(bytes.array(), 0, n * 2) }
                    val rms = sqrt(sum / n) / 32768.0
                    _level.value = (rms * 9).coerceIn(0.0, 1.0).toFloat()
                    _millis.value = synchronized(pcm) { pcm.size() } * 1000L / (rate * 2)
                    if (_millis.value >= maxMillis) break
                }
            }
        return true
    }

    fun stop(): ByteArray? {
        job?.cancel()
        job = null
        record?.let {
            runCatching { it.stop() }
            it.release()
        }
        record = null
        _level.value = 0f
        val data = synchronized(pcm) { pcm.toByteArray() }
        return if (data.isEmpty()) null else wav(data)
    }

    fun cancel() {
        stop()
        pcm.reset()
        _millis.value = 0
    }

    private fun wav(data: ByteArray): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray())
            .putInt(16)
            .putShort(1)
            .putShort(1)
            .putInt(rate)
            .putInt(rate * 2)
            .putShort(2)
            .putShort(16)
        h.put("data".toByteArray()).putInt(data.size)
        return h.array() + data
    }

    companion object {
        suspend fun recognize(api: Api, wav: ByteArray): String =
            withContext(Dispatchers.IO) {
                val res =
                    api.post(
                        "/asr",
                        JSONObject().put("audio", Base64.encodeToString(wav, Base64.NO_WRAP)),
                    )
                res.optString("text").trim()
            }
    }
}
