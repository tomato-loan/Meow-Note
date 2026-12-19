import base64
import hmac
import io
import json
import os
import threading
import time
import wave
from concurrent.futures import ThreadPoolExecutor
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

import numpy as np
import sherpa_onnx

ROOT = os.path.dirname(os.path.abspath(__file__))
HOST = os.environ.get("ASR_HOST", "0.0.0.0")
PORT = int(os.environ.get("ASR_PORT", "30001"))
KEY = os.environ.get("ASR_KEY", "")
THREADS = int(os.environ.get("ASR_THREADS", "4"))
WORKERS = int(os.environ.get("ASR_WORKERS", "4"))
SEG_THREADS = int(os.environ.get("ASR_SEG_THREADS", "8"))
MODELS = os.path.join(ROOT, "models")
MAX_SECONDS = 120
MAX_BODY = 8 * 1024 * 1024
RATE_LIMIT = 20

recognizer = sherpa_onnx.OfflineRecognizer.from_paraformer(
    paraformer=os.path.join(MODELS, "paraformer", "model.int8.onnx"),
    tokens=os.path.join(MODELS, "paraformer", "tokens.txt"),
    num_threads=THREADS,
)

punctuator = sherpa_onnx.OfflinePunctuation(
    sherpa_onnx.OfflinePunctuationConfig(
        model=sherpa_onnx.OfflinePunctuationModelConfig(
            ct_transformer=os.path.join(MODELS, "punct", "model.int8.onnx"),
            num_threads=2,
        )
    )
)
punct_lock = threading.Lock()

vad_config = sherpa_onnx.VadModelConfig()
vad_config.silero_vad.model = os.path.join(MODELS, "vad.onnx")
vad_config.silero_vad.min_silence_duration = 0.4
vad_config.silero_vad.max_speech_duration = 20
vad_config.sample_rate = 16000

slots = threading.Semaphore(WORKERS)
pool = ThreadPoolExecutor(SEG_THREADS)
hits = {}
hits_lock = threading.Lock()


class AsrError(Exception):
    def __init__(self, status, code, message):
        super().__init__(message)
        self.status = status
        self.code = code
        self.message = message


def read_wav(data):
    with wave.open(io.BytesIO(data)) as w:
        if w.getsampwidth() != 2:
            raise ValueError("unsupported sample width")
        rate = w.getframerate()
        channels = w.getnchannels()
        pcm = np.frombuffer(w.readframes(w.getnframes()), dtype=np.int16)
    if channels > 1:
        pcm = pcm.reshape(-1, channels)[:, 0]
    return rate, pcm.astype(np.float32) / 32768.0


def decode(samples, rate):
    pad = np.zeros(int(rate * 0.3), dtype=np.float32)
    stream = recognizer.create_stream()
    stream.accept_waveform(rate, np.concatenate([pad, samples, pad]))
    recognizer.decode_stream(stream)
    return stream.result.text.strip()


def split_speech(samples):
    vad = sherpa_onnx.VoiceActivityDetector(
        vad_config, buffer_size_in_seconds=MAX_SECONDS + 10
    )
    win = vad_config.silero_vad.window_size
    for i in range(0, len(samples), win):
        vad.accept_waveform(samples[i : i + win])
        while not vad.empty():
            yield np.array(vad.front.samples, dtype=np.float32)
            vad.pop()
    vad.flush()
    while not vad.empty():
        yield np.array(vad.front.samples, dtype=np.float32)
        vad.pop()


# 超过 25 秒的 16k 录音先按 VAD 切句再识别
def recognize(rate, samples):
    if len(samples) <= rate * 25 or rate != 16000:
        return decode(samples, rate)
    jobs = [pool.submit(decode, s, rate) for s in split_speech(samples)]
    return " ".join(t for t in (j.result() for j in jobs) if t)


def transcribe(rate, samples):
    if len(samples) < rate * 0.3:
        return ""
    text = recognize(rate, samples)
    if not text:
        return ""
    with punct_lock:
        return punctuator.add_punctuation(text)


def allow(ip):
    now = time.time()
    with hits_lock:
        if len(hits) > 5000:
            hits.clear()
        recent = [t for t in hits.get(ip, ()) if now - t < 60]
        if len(recent) >= RATE_LIMIT:
            hits[ip] = recent
            return False
        recent.append(now)
        hits[ip] = recent
        return True


class Handler(BaseHTTPRequestHandler):
    server_version = "MiaojiASR/3"
    protocol_version = "HTTP/1.1"

    def log_message(self, fmt, *args):
        pass

    def send_json(self, status, obj):
        body = json.dumps(obj, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(body)

    def authorized(self):
        return not KEY or hmac.compare_digest(self.headers.get("X-Asr-Key", ""), KEY)

    def client_ip(self):
        return self.headers.get("X-Real-IP") or self.client_address[0]

    def do_GET(self):
        if self.path.split("?")[0].rstrip("/").endswith("/asr/ping"):
            return self.send_json(200, {"ok": True, "engine": "Paraformer"})
        self.send_json(404, {"ok": False, "code": "not_found", "message": "接口不存在"})

    def do_POST(self):
        try:
            self.send_json(200, self.handle_asr())
        except AsrError as e:
            self.send_json(
                e.status, {"ok": False, "code": e.code, "message": e.message}
            )

    def handle_asr(self):
        size = int(self.headers.get("Content-Length") or 0)
        if size <= 0 or size > MAX_BODY:
            self.close_connection = True
            raise AsrError(413, "too_large", "录音过长，请控制在 2 分钟内")
        body = self.rfile.read(size)
        if not self.authorized():
            raise AsrError(403, "forbidden", "无权访问")
        if not allow(self.client_ip()):
            raise AsrError(429, "too_fast", "识别过于频繁，请稍后再试")
        try:
            payload = json.loads(body)
            rate, samples = read_wav(base64.b64decode(payload.get("audio") or ""))
        except Exception:
            raise AsrError(400, "bad_audio", "录音格式无法识别")
        if len(samples) > rate * MAX_SECONDS:
            raise AsrError(413, "too_long", "录音过长，请控制在 2 分钟内")
        if not slots.acquire(timeout=20):
            raise AsrError(503, "busy", "识别服务繁忙，请稍后再试")
        try:
            start = time.time()
            text = transcribe(rate, samples)
        except Exception:
            raise AsrError(500, "asr_failed", "识别失败，请重试")
        finally:
            slots.release()
        return {
            "ok": True,
            "text": text,
            "seconds": round(len(samples) / rate, 1),
            "cost": round(time.time() - start, 2),
        }


def main():
    ThreadingHTTPServer.daemon_threads = True
    ThreadingHTTPServer((HOST, PORT), Handler).serve_forever()


if __name__ == "__main__":
    main()
