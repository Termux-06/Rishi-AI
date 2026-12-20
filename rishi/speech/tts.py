"""Text-to-Speech wrapper with Male/Female/Custom voices and offline/online routing."""

from __future__ import annotations

import asyncio
import shutil
import subprocess
from dataclasses import dataclass, field
from pathlib import Path
from typing import Literal

from rishi.future import SpeechEngine
from rishi.speech.stt import SpeechBackendError, WhisperSTT

VoiceProfile = Literal["male", "female", "custom"]
LanguageHint = Literal["en", "ta", "thanglish"]

# Natural Indian English & Tamil neural voices for online Edge-TTS
EDGE_VOICE_MAP: dict[str, dict[str, str]] = {
    "ta": {
        "female": "ta-IN-PallaviNeural",
        "male": "ta-IN-ValluvarNeural",
    },
    "en": {
        "female": "en-IN-NeerjaNeural",
        "male": "en-IN-PrabhatNeural",
    },
    "thanglish": {
        "female": "en-IN-NeerjaNeural",
        "male": "en-IN-PrabhatNeural",
    },
}


@dataclass(slots=True)
class PiperTTSConfig:
    piper_bin: str = "piper"
    male_model_path: str = ""
    female_model_path: str = ""
    custom_model_path: str = ""


@dataclass(slots=True)
class TTSConfig:
    mode: Literal["auto", "offline", "online"] = "auto"
    voice_profile: VoiceProfile = "female"
    language: LanguageHint = "thanglish"
    piper: PiperTTSConfig = field(default_factory=PiperTTSConfig)
    edge_rate: str = "+0%"


class RishiTTS:
    """Dual-mode TTS supporting Male, Female, and Custom trained voices."""

    def __init__(self, config: TTSConfig | None = None) -> None:
        self.config = config or TTSConfig()

    def resolve_edge_voice(
        self,
        voice_profile: VoiceProfile | None = None,
        language: LanguageHint | None = None,
    ) -> str:
        profile = voice_profile or self.config.voice_profile
        lang = language or self.config.language
        if profile == "custom":
            profile = "female"
        lang_voices = EDGE_VOICE_MAP.get(lang, EDGE_VOICE_MAP["en"])
        return lang_voices.get(profile, lang_voices["female"])

    def resolve_piper_model(self, voice_profile: VoiceProfile | None = None) -> str:
        profile = voice_profile or self.config.voice_profile
        mapping = {
            "male": self.config.piper.male_model_path,
            "female": self.config.piper.female_model_path,
            "custom": self.config.piper.custom_model_path,
        }
        return mapping.get(profile, "")

    def synthesize(
        self,
        text: str,
        output_path: str,
        voice_profile: VoiceProfile | None = None,
        language: LanguageHint | None = None,
    ) -> str:
        """Synthesize `text` to `output_path` and return the backend name used."""
        clean = text.strip()
        if not clean:
            raise ValueError("Cannot synthesize empty text")

        target = Path(output_path)
        target.parent.mkdir(parents=True, exist_ok=True)
        profile = voice_profile or self.config.voice_profile
        lang = language or self.config.language

        if self.config.mode == "offline":
            self._synthesize_piper(clean, target, profile)
            return "piper"

        if self.config.mode == "online":
            self._synthesize_edge_tts(clean, target, profile, lang)
            return "edge_tts"

        # Auto mode: prefer custom Piper voice if user configured one; otherwise try online natural voice then offline Piper.
        if profile == "custom" and self.resolve_piper_model("custom"):
            self._synthesize_piper(clean, target, "custom")
            return "piper"

        try:
            self._synthesize_edge_tts(clean, target, profile, lang)
            return "edge_tts"
        except Exception as online_exc:
            if self.resolve_piper_model(profile) and shutil.which(self.config.piper.piper_bin):
                self._synthesize_piper(clean, target, profile)
                return "piper"
            raise SpeechBackendError(
                f"TTS synthesis failed (online={online_exc}); offline Piper model/binary not configured."
            ) from online_exc

    def _synthesize_piper(self, text: str, output_path: Path, profile: VoiceProfile) -> None:
        model_path = self.resolve_piper_model(profile)
        if not model_path or not Path(model_path).exists():
            raise SpeechBackendError(
                f"Piper voice model for profile '{profile}' not found: {model_path!r}"
            )
        if not shutil.which(self.config.piper.piper_bin):
            raise SpeechBackendError(
                f"Piper binary '{self.config.piper.piper_bin}' not found in PATH."
            )
        proc = subprocess.run(
            [
                self.config.piper.piper_bin,
                "--model",
                model_path,
                "--output_file",
                str(output_path),
            ],
            input=text,
            text=True,
            capture_output=True,
            check=False,
        )
        if proc.returncode != 0:
            raise SpeechBackendError(f"Piper TTS failed: {proc.stderr.strip()}")

    def _synthesize_edge_tts(
        self,
        text: str,
        output_path: Path,
        profile: VoiceProfile,
        language: LanguageHint,
    ) -> None:
        try:
            import edge_tts
        except ImportError as exc:
            raise SpeechBackendError(
                "edge-tts is not installed. Run: pip install edge-tts"
            ) from exc

        voice = self.resolve_edge_voice(profile, language)

        async def _run() -> None:
            communicate = edge_tts.Communicate(text, voice=voice, rate=self.config.edge_rate)
            await communicate.save(str(output_path))

        try:
            loop = asyncio.get_running_loop()
        except RuntimeError:
            loop = None

        if loop and loop.is_running():
            # Allow safe sync invocation even when called inside an async context.
            import concurrent.futures

            with concurrent.futures.ThreadPoolExecutor(max_workers=1) as pool:
                pool.submit(lambda: asyncio.run(_run())).result()
        else:
            asyncio.run(_run())


class RishiSpeechEngine(SpeechEngine):
    """Concrete SpeechEngine combining WhisperSTT and RishiTTS."""

    def __init__(self, stt: WhisperSTT | None = None, tts: RishiTTS | None = None) -> None:
        self.stt = stt or WhisperSTT()
        self.tts = tts or RishiTTS()

    def transcribe(self, audio_path: str) -> str:
        return self.stt.transcribe(audio_path)

    def synthesize(self, text: str, output_path: str) -> None:
        self.tts.synthesize(text, output_path)
