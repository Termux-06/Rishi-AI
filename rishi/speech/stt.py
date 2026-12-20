"""Speech-to-Text wrapper supporting faster-whisper (PC) and whisper.cpp (mobile/edge)."""

from __future__ import annotations

import shutil
import subprocess
from dataclasses import dataclass
from pathlib import Path
from typing import Literal


class SpeechBackendError(RuntimeError):
    """Raised when a configured STT/TTS backend is unavailable or fails."""


@dataclass(slots=True)
class STTConfig:
    backend: Literal["auto", "faster_whisper", "whisper_cpp"] = "auto"
    model_size: str = "small"
    language: str | None = None  # None = auto-detect (recommended for Thanglish/Tamil/English)
    device: str = "auto"
    compute_type: str = "int8"
    vad_filter: bool = True
    whisper_cpp_bin: str = "whisper-cli"
    whisper_cpp_model: str = ""


class WhisperSTT:
    """Offline-capable STT wrapper for RISHI AI."""

    def __init__(self, config: STTConfig | None = None) -> None:
        self.config = config or STTConfig()
        self._faster_model = None

    def available_backends(self) -> list[str]:
        backends: list[str] = []
        try:
            import faster_whisper  # noqa: F401

            backends.append("faster_whisper")
        except ImportError:
            pass
        if shutil.which(self.config.whisper_cpp_bin) and self.config.whisper_cpp_model:
            backends.append("whisper_cpp")
        return backends

    def _resolve_backend(self) -> str:
        if self.config.backend != "auto":
            return self.config.backend
        available = self.available_backends()
        if not available:
            raise SpeechBackendError(
                "No STT backend available. Install `faster-whisper` for PC or configure "
                "`whisper_cpp_bin` + `whisper_cpp_model` for whisper.cpp."
            )
        return available[0]

    def _get_faster_whisper_model(self):
        if self._faster_model is None:
            try:
                from faster_whisper import WhisperModel
            except ImportError as exc:
                raise SpeechBackendError(
                    "faster-whisper is not installed. Run: pip install faster-whisper"
                ) from exc
            self._faster_model = WhisperModel(
                self.config.model_size,
                device=self.config.device,
                compute_type=self.config.compute_type,
            )
        return self._faster_model

    def transcribe(self, audio_path: str, language: str | None = None) -> str:
        """Transcribe an audio file (WAV/MP3/OGG/PCM) into text."""
        audio = Path(audio_path)
        if not audio.exists():
            raise FileNotFoundError(f"Audio file not found: {audio}")

        target_lang = language if language is not None else self.config.language
        backend = self._resolve_backend()

        if backend == "faster_whisper":
            model = self._get_faster_whisper_model()
            segments, _ = model.transcribe(
                str(audio),
                language=target_lang,
                vad_filter=self.config.vad_filter,
            )
            return " ".join(seg.text.strip() for seg in segments if seg.text.strip()).strip()

        if backend == "whisper_cpp":
            if not self.config.whisper_cpp_model or not Path(self.config.whisper_cpp_model).exists():
                raise SpeechBackendError(
                    f"whisper.cpp model file not found: {self.config.whisper_cpp_model!r}"
                )
            cmd = [
                self.config.whisper_cpp_bin,
                "-m",
                self.config.whisper_cpp_model,
                "-f",
                str(audio),
                "--no-timestamps",
            ]
            if target_lang:
                cmd.extend(["-l", target_lang])
            proc = subprocess.run(cmd, capture_output=True, text=True, check=False)
            if proc.returncode != 0:
                raise SpeechBackendError(f"whisper.cpp failed: {proc.stderr.strip()}")
            return proc.stdout.strip()

        raise SpeechBackendError(f"Unsupported STT backend: {backend}")
