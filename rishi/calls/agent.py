"""Autonomous full-duplex AI call conversation agent (outbound & Equal-AI-style screening)."""

from __future__ import annotations

import json
import time
from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable, Literal
from urllib import request as urllib_request

from rishi.memory.store import SQLiteMemoryStore


@dataclass(slots=True)
class CallSessionConfig:
    direction: Literal["outbound", "inbound"]
    contact_or_number: str
    objective: str
    language: Literal["en", "ta", "thanglish"] = "thanglish"
    voice_profile: Literal["male", "female", "custom"] = "female"
    transport_name: str = "voip_sip"
    max_turns: int = 8
    max_duration_sec: int = 180
    record_call: bool = False  # Consent-only: never secretly record calls
    recording_dir: str = "recordings"


@dataclass(slots=True)
class CallTurn:
    speaker: Literal["rishi", "remote"]
    text: str


@dataclass(slots=True)
class CallResult:
    status: Literal["completed", "failed", "takeover"]
    direction: Literal["outbound", "inbound"]
    contact_or_number: str
    duration_sec: int
    transcript: str
    summary: str
    recording_path: str
    turns: list[CallTurn] = field(default_factory=list)


class CallTransport(ABC):
    """Abstract telephony/VoIP transport for live or simulated autonomous calls."""

    @abstractmethod
    def start_call(self, target: str, config: CallSessionConfig) -> str:
        """Initiate or accept a call and return a session ID."""

    @abstractmethod
    def speak(self, session_id: str, text: str, config: CallSessionConfig) -> None:
        """Send RISHI's synthesized speech into the call audio stream."""

    @abstractmethod
    def listen(self, session_id: str, config: CallSessionConfig) -> str | None:
        """Capture and transcribe the remote caller's next utterance (None on hangup/silence)."""

    @abstractmethod
    def end_call(self, session_id: str, record_call: bool) -> str:
        """Hang up the call and return the saved recording file path (if recorded)."""


class SimulatedCallTransport(CallTransport):
    """Deterministic local simulator for testing multi-turn AI calls on PC."""

    def __init__(self, remote_utterances: list[str] | None = None) -> None:
        self._remote_utterances = list(remote_utterances or [])
        self._cursor = 0
        self.spoken_lines: list[str] = []

    def start_call(self, target: str, config: CallSessionConfig) -> str:
        self._cursor = 0
        self.spoken_lines.clear()
        return f"sim-{int(time.time())}"

    def speak(self, session_id: str, text: str, config: CallSessionConfig) -> None:
        self.spoken_lines.append(text)

    def listen(self, session_id: str, config: CallSessionConfig) -> str | None:
        if self._cursor >= len(self._remote_utterances):
            return None
        utterance = self._remote_utterances[self._cursor]
        self._cursor += 1
        return utterance

    def end_call(self, session_id: str, record_call: bool) -> str:
        if not record_call:
            return ""
        return f"recordings/{session_id}.wav"


@dataclass(slots=True)
class VoIPBridgeConfig:
    """Configuration for an external Equal-AI-style VoIP/SIP telephony bridge."""

    bridge_base_url: str
    api_token: str = ""
    timeout_sec: int = 15


class VoIPSIPBridgeTransport(CallTransport):
    """HTTP control client for a VoIP/SIP telephony bridge (Asterisk/FreeSWITCH/Twilio wrapper)."""

    def __init__(self, bridge_config: VoIPBridgeConfig) -> None:
        self.bridge = bridge_config

    def _post(self, path: str, payload: dict) -> dict:
        url = f"{self.bridge.bridge_base_url.rstrip('/')}/{path.lstrip('/')}"
        headers = {"Content-Type": "application/json"}
        if self.bridge.api_token:
            headers["Authorization"] = f"Bearer {self.bridge.api_token}"
        req = urllib_request.Request(
            url,
            data=json.dumps(payload).encode("utf-8"),
            headers=headers,
            method="POST",
        )
        with urllib_request.urlopen(req, timeout=self.bridge.timeout_sec) as resp:
            return json.loads(resp.read().decode("utf-8"))

    def start_call(self, target: str, config: CallSessionConfig) -> str:
        data = self._post(
            "/calls/start",
            {
                "target": target,
                "direction": config.direction,
                "language": config.language,
                "voice_profile": config.voice_profile,
                "record_call": config.record_call,
            },
        )
        return str(data["session_id"])

    def speak(self, session_id: str, text: str, config: CallSessionConfig) -> None:
        self._post(
            f"/calls/{session_id}/speak",
            {
                "text": text,
                "language": config.language,
                "voice_profile": config.voice_profile,
            },
        )

    def listen(self, session_id: str, config: CallSessionConfig) -> str | None:
        data = self._post(f"/calls/{session_id}/listen", {})
        text = data.get("transcript")
        return str(text).strip() if text else None

    def end_call(self, session_id: str, record_call: bool) -> str:
        data = self._post(
            f"/calls/{session_id}/end",
            {"save_recording": record_call},
        )
        return str(data.get("recording_path", ""))


ReplyGenerator = Callable[[CallSessionConfig, list[CallTurn], str], tuple[str, bool]]
SummaryGenerator = Callable[[CallSessionConfig, list[CallTurn]], str]


def _default_reply_generator(
    config: CallSessionConfig,
    history: list[CallTurn],
    remote_text: str,
) -> tuple[str, bool]:
    """Rule-assisted fallback responder when no LLM callback is attached."""
    lowered = remote_text.lower()
    closing_markers = ("ok", "okay", "sari", "thanks", "thank you", "bye", "done", "got it", "seri")
    should_end = any(marker in lowered for marker in closing_markers)
    if config.direction == "inbound":
        if should_end:
            return "Sari, naan idha user-kitta note panni solliduren. Thanks for calling!", True
        return "Puriyuthu. Vera edhavadhu mukkiyamana details sollanum-aa?", False
    if should_end:
        return "Sari, thanks! Naan update panniduren. Bye!", True
    return f"Idhudhaan mukkiyamana update: {config.objective}. Idhu okay-vaa?", False


def _default_summary_generator(config: CallSessionConfig, history: list[CallTurn]) -> str:
    remote_lines = [t.text for t in history if t.speaker == "remote"]
    if not remote_lines:
        return f"{config.direction.title()} call to {config.contact_or_number}: message delivered ({config.objective}); no verbal response captured."
    joined = " | ".join(remote_lines[-3:])
    return f"{config.direction.title()} call with {config.contact_or_number} ({config.objective}). Caller responses: {joined}"


class AutonomousCallAgent:
    """Runs full-duplex AI conversations and logs transcripts, recordings, and summaries."""

    def __init__(
        self,
        transport: CallTransport,
        memory: SQLiteMemoryStore | None = None,
        reply_fn: ReplyGenerator | None = None,
        summary_fn: SummaryGenerator | None = None,
    ) -> None:
        self.transport = transport
        self.memory = memory
        self.reply_fn = reply_fn or _default_reply_generator
        self.summary_fn = summary_fn or _default_summary_generator

    def _opening_line(self, config: CallSessionConfig) -> str:
        if config.direction == "inbound":
            if config.language == "ta":
                return "வணக்கம்! நான் RISHI AI பேசுறேன். யாரு பேசுறீங்க, என்ன விஷயமா call பண்ணீங்க?"
            if config.language == "en":
                return "Hello! I am RISHI AI answering on behalf of the user. May I ask who is calling and why?"
            return "Vanakkam! Naan RISHI AI pesuren. Yaaru pesureenga, enna vishayama call panneenga?"

        if config.language == "ta":
            return f"வணக்கம், நான் RISHI AI பேசுறேன். ஒரு முக்கியமான தகவல்: {config.objective}"
        if config.language == "en":
            return f"Hello, this is RISHI AI calling with an update: {config.objective}"
        return f"Vanakkam, naan RISHI AI pesuren. Oru message solla sonnanga: {config.objective}"

    def run_call(self, target: str, config: CallSessionConfig) -> CallResult:
        started = time.monotonic()
        turns: list[CallTurn] = []
        session_id = self.transport.start_call(target, config)
        recording_path = ""
        status: Literal["completed", "failed", "takeover"] = "completed"

        try:
            opening = self._opening_line(config)
            self.transport.speak(session_id, opening, config)
            turns.append(CallTurn(speaker="rishi", text=opening))

            for _ in range(config.max_turns):
                if time.monotonic() - started >= config.max_duration_sec:
                    break
                remote_text = self.transport.listen(session_id, config)
                if not remote_text:
                    break
                turns.append(CallTurn(speaker="remote", text=remote_text))

                reply_text, should_end = self.reply_fn(config, turns, remote_text)
                if reply_text.strip():
                    self.transport.speak(session_id, reply_text, config)
                    turns.append(CallTurn(speaker="rishi", text=reply_text))
                if should_end:
                    break
        except Exception:
            status = "failed"
            raise
        finally:
            recording_path = self.transport.end_call(session_id, config.record_call)

        duration_sec = max(1, int(round(time.monotonic() - started)))
        transcript = "\n".join(
            f"{'RISHI' if t.speaker == 'rishi' else 'CALLER'}: {t.text}" for t in turns
        )
        summary = self.summary_fn(config, turns)

        if self.memory is not None:
            self.memory.log_call(
                direction=config.direction,
                contact_or_number=config.contact_or_number,
                transport=config.transport_name,
                status=status,
                duration_sec=duration_sec,
                transcript=transcript,
                summary=summary,
                recording_path=recording_path,
            )

        return CallResult(
            status=status,
            direction=config.direction,
            contact_or_number=config.contact_or_number,
            duration_sec=duration_sec,
            transcript=transcript,
            summary=summary,
            recording_path=recording_path,
            turns=turns,
        )
