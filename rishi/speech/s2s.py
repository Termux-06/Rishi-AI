"""Speech-to-Speech (S2S) pipeline & lightweight acoustic wake-word/VAD helpers for RISHI AI.

Architecture:
- Accepts raw 16kHz PCM16 WAV audio bytes directly (never stores continuous background audio).
- Checks VAD / speech energy before running inference so silence/noise is discarded immediately.
- Decodes multilingual Tamil / English / Thanglish speech via offline `faster-whisper` or `whisper.cpp`.
- Routes decoded intent through `RishiAssistant` (Ollama `rishi-ai:latest` + deterministic tools + memory + safety).
- Synthesizes natural spoken audio via local Piper TTS (offline) or Edge-TTS (online fallback),
  returning base64-encoded audio + optional transcript + action status.
"""

from __future__ import annotations

import base64
import io
import math
import os
import struct
import tempfile
import wave
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from rishi.assistant import AssistantTurnResult, RishiAssistant
from rishi.speech.stt import SpeechBackendError, STTConfig, WhisperSTT
from rishi.speech.tts import RishiTTS, TTSConfig


@dataclass(slots=True)
class S2STurnResult:
    audio_bytes: bytes
    audio_format: str
    tts_backend: str
    reply_text: str
    transcript: str
    detected_language: str
    action_status: str | None = None
    used_tool: str | None = None

    def to_json_dict(self) -> dict[str, Any]:
        return {
            "assistant": "RISHI AI",
            "audio_base64": base64.b64encode(self.audio_bytes).decode("ascii"),
            "audio_format": self.audio_format,
            "tts_backend": self.tts_backend,
            "reply_text": self.reply_text,
            "transcript": self.transcript,
            "language": self.detected_language,
            "action_status": self.action_status,
            "used_tool": self.used_tool,
        }


def analyze_pcm16_wav(wav_bytes: bytes) -> dict[str, Any]:
    """Inspect a PCM16 WAV buffer for duration, sample rate, RMS energy, and speech activity."""
    if not wav_bytes or len(wav_bytes) < 44:
        raise ValueError("WAV audio payload is empty or too short.")
    with wave.open(io.BytesIO(wav_bytes), "rb") as wf:
        channels = wf.getnchannels()
        sampwidth = wf.getsampwidth()
        framerate = wf.getframerate()
        nframes = wf.getnframes()
        raw = wf.readframes(nframes)

    if sampwidth != 2:
        raise ValueError(f"Expected 16-bit PCM WAV (sampwidth=2), got {sampwidth}.")
    total_samples = len(raw) // 2
    if total_samples == 0:
        raise ValueError("WAV contains 0 audio samples.")

    samples = struct.unpack(f"<{total_samples}h", raw)
    if channels > 1:
        samples = samples[::channels]

    sum_sq = sum(s * s for s in samples)
    rms = math.sqrt(sum_sq / len(samples)) / 32768.0
    duration_sec = nframes / float(framerate or 16000)
    return {
        "sample_rate": framerate,
        "channels": channels,
        "duration_sec": round(duration_sec, 3),
        "rms": round(rms, 5),
        "has_speech": rms >= 0.004 and duration_sec >= 0.15,
    }


def make_sine_wav(freq_hz: float = 440.0, duration_sec: float = 0.25, sample_rate: int = 16000, amp: float = 0.25) -> bytes:
    """Generate a clean PCM16 mono WAV buffer (used for subtle cues and deterministic audio tests)."""
    n = int(sample_rate * duration_sec)
    buf = io.BytesIO()
    with wave.open(buf, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        frames = bytearray()
        for i in range(n):
            val = int(max(-1.0, min(1.0, amp * math.sin(2 * math.pi * freq_hz * i / sample_rate))) * 32767)
            frames.extend(struct.pack("<h", val))
        wf.writeframes(bytes(frames))
    return buf.getvalue()


class SpeechToSpeechPipeline:
    """Coordinates raw audio -> multilingual understanding -> RISHI -> spoken audio response."""

    def __init__(
        self,
        assistant: RishiAssistant,
        stt: WhisperSTT | None = None,
        tts: RishiTTS | None = None,
    ) -> None:
        self.assistant = assistant
        self.stt = stt or WhisperSTT(STTConfig(model_size="tiny", compute_type="int8"))
        self.tts = tts or getattr(assistant, "tts", None) or RishiTTS(TTSConfig())

    def process_audio(
        self,
        wav_bytes: bytes,
        language_hint: str | None = None,
        confirmed: bool = False,
    ) -> S2STurnResult:
        stats = analyze_pcm16_wav(wav_bytes)
        if not stats["has_speech"]:
            raise ValueError("No audible speech detected in microphone buffer.")

        # Write to temporary file only for the duration of decoding, then immediately unlink
        tmp_in_fd, tmp_in_path = tempfile.mkstemp(suffix=".wav", prefix="rishi_in_")
        os.close(tmp_in_fd)
        try:
            Path(tmp_in_path).write_bytes(wav_bytes)
            transcript = self.stt.transcribe(tmp_in_path, language=language_hint)
        finally:
            try:
                Path(tmp_in_path).unlink(missing_ok=True)
            except OSError:
                pass

        if not transcript or not transcript.strip():
            raise SpeechBackendError("Speech could not be understood clearly. Please speak again.")

        turn: AssistantTurnResult = self.assistant.handle_user_message(
            transcript,
            confirmed=confirmed,
        )

        # Synthesize spoken reply to temporary audio file and return raw bytes
        suffix = ".wav" if self.tts.config.mode == "offline" else ".mp3"
        tmp_out_fd, tmp_out_path = tempfile.mkstemp(suffix=suffix, prefix="rishi_out_")
        os.close(tmp_out_fd)
        try:
            backend_used = self.tts.synthesize(
                turn.reply_text,
                tmp_out_path,
                language=turn.detected_language if turn.detected_language in ("en", "ta", "thanglish") else "thanglish",
            )
            audio_bytes = Path(tmp_out_path).read_bytes()
            audio_fmt = "wav" if backend_used == "piper" else "mp3"
        finally:
            try:
                Path(tmp_out_path).unlink(missing_ok=True)
            except OSError:
                pass

        return S2STurnResult(
            audio_bytes=audio_bytes,
            audio_format=audio_fmt,
            tts_backend=backend_used,
            reply_text=turn.reply_text,
            transcript=transcript,
            detected_language=turn.detected_language,
            action_status=turn.action_status,
            used_tool=turn.used_tool,
        )
