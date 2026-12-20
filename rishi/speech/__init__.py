"""Speech-to-text, text-to-speech, and Speech-to-Speech wrappers for RISHI AI."""

from rishi.speech.s2s import S2STurnResult, SpeechToSpeechPipeline, analyze_pcm16_wav, make_sine_wav
from rishi.speech.stt import SpeechBackendError, STTConfig, WhisperSTT
from rishi.speech.tts import (
    EDGE_VOICE_MAP,
    PiperTTSConfig,
    RishiSpeechEngine,
    RishiTTS,
    TTSConfig,
)

__all__ = [
    "EDGE_VOICE_MAP",
    "PiperTTSConfig",
    "RishiSpeechEngine",
    "RishiTTS",
    "S2STurnResult",
    "STTConfig",
    "SpeechBackendError",
    "SpeechToSpeechPipeline",
    "TTSConfig",
    "WhisperSTT",
    "analyze_pcm16_wav",
    "make_sine_wav",
]
