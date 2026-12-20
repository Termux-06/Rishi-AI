import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from rishi.speech import (
    PiperTTSConfig,
    RishiSpeechEngine,
    RishiTTS,
    STTConfig,
    SpeechBackendError,
    TTSConfig,
    WhisperSTT,
)


def test_stt_missing_file_and_missing_backend(tmp_path):
    stt = WhisperSTT(STTConfig(backend="whisper_cpp", whisper_cpp_model=""))
    with pytest.raises(FileNotFoundError):
        stt.transcribe(str(tmp_path / "does_not_exist.wav"))

    dummy_wav = tmp_path / "sample.wav"
    dummy_wav.write_bytes(b"RIFF")
    with pytest.raises(SpeechBackendError):
        stt.transcribe(str(dummy_wav))


def test_tts_voice_resolution_and_auto_fallback(tmp_path, monkeypatch):
    tts = RishiTTS(
        TTSConfig(
            mode="auto",
            voice_profile="male",
            language="ta",
            piper=PiperTTSConfig(male_model_path=str(tmp_path / "ta_male.onnx")),
        )
    )
    assert tts.resolve_edge_voice("male", "ta") == "ta-IN-ValluvarNeural"
    assert tts.resolve_edge_voice("female", "en") == "en-IN-NeerjaNeural"
    assert tts.resolve_edge_voice("male", "thanglish") == "en-IN-PrabhatNeural"

    # Simulate online TTS failure -> falls back to Piper if model + binary exist
    custom_model = tmp_path / "custom_voice.onnx"
    custom_model.write_bytes(b"onnx")
    tts.config.piper.custom_model_path = str(custom_model)

    def fail_edge(*args, **kwargs):
        raise SpeechBackendError("offline")

    called_piper = []

    def fake_piper(text, out_path, profile):
        called_piper.append((text, profile))
        out_path.write_bytes(b"WAV")

    monkeypatch.setattr(tts, "_synthesize_edge_tts", fail_edge)
    monkeypatch.setattr(tts, "_synthesize_piper", fake_piper)

    out_file = tmp_path / "out.wav"
    backend = tts.synthesize("Vanakkam", str(out_file), voice_profile="custom")
    assert backend == "piper"
    assert out_file.exists()
    assert called_piper == [("Vanakkam", "custom")]


def test_unified_speech_engine_empty_text_rejected(tmp_path):
    engine = RishiSpeechEngine()
    with pytest.raises(ValueError):
        engine.synthesize("   ", str(tmp_path / "empty.wav"))
