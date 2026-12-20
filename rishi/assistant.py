"""Unified RISHI AI assistant orchestrating LLM, memory, deterministic tools, speech, and calls."""

from __future__ import annotations

import re
from dataclasses import dataclass
from pathlib import Path
from typing import Any

from rishi.calls import (
    AutonomousCallAgent,
    CallResult,
    CallScheduler,
    CallSessionConfig,
    CallTransport,
    SimulatedCallTransport,
)
from rishi.language import detect_language
from rishi.llm import (
    GGUFConfig,
    OllamaConfig,
    RishiGGUFClient,
    RishiOllamaClient,
    build_rishi_system_prompt,
    make_call_reply_generator,
)
from rishi.memory import SQLiteMemoryStore
from rishi.memory.store import is_sensitive_text
from rishi.speech import RishiTTS, TTSConfig
from rishi.tools import ActionEnvelope, ActionRegistry, ActionValidationError, parse_action_json
from rishi.tools.calculator import CalculationError, date_calculate, safe_calculate, try_extract_math_expression


@dataclass(slots=True)
class AssistantTurnResult:
    reply_text: str
    detected_language: str = "en"
    action_envelope: ActionEnvelope | None = None
    action_status: str | None = None
    action_result: dict[str, Any] | None = None
    audio_path: str | None = None
    used_tool: str | None = None


class RishiAssistant:
    """Local-first assistant orchestrator connecting Ollama/GGUF LLM, SQLite memory, deterministic tools, and calls."""

    def __init__(
        self,
        gguf_model_path: str = "models/agaram-2.5b-instruct-Q4_K_M.gguf",
        db_path: str | Path = "data/rishi_memory.db",
        call_transport: CallTransport | None = None,
        tts: RishiTTS | None = None,
        llm_client: RishiGGUFClient | RishiOllamaClient | None = None,
        use_ollama: bool = False,
        ollama_model: str = "rishi-ai:latest",
    ) -> None:
        self.memory = SQLiteMemoryStore(db_path)
        if llm_client is not None:
            self.llm = llm_client
        elif use_ollama:
            self.llm = RishiOllamaClient(OllamaConfig(model=ollama_model, num_gpu=0))
        else:
            self.llm = RishiGGUFClient(GGUFConfig(model_path=gguf_model_path))

        self.tts = tts or RishiTTS(
            TTSConfig(
                language=self.memory.get_preference("language", "thanglish"),
                voice_profile=self.memory.get_preference("voice_profile", "female"),
            )
        )
        self.call_transport = call_transport or SimulatedCallTransport()
        self.call_agent = AutonomousCallAgent(
            transport=self.call_transport,
            memory=self.memory,
            reply_fn=make_call_reply_generator(self.llm),
        )
        self.scheduler = CallScheduler(memory=self.memory, agent=self.call_agent)
        self.registry = self._build_registry()

    def _build_registry(self) -> ActionRegistry:
        registry = ActionRegistry()
        registry.register("schedule_call", self._handle_schedule_call)
        registry.register("make_call", self._handle_make_call)
        registry.register("screen_incoming_call", self._handle_screen_incoming)
        registry.register("calculate", self._handle_calculate)
        registry.register("date_calc", self._handle_date_calc)
        registry.register("memory_save", self._handle_memory_save)
        registry.register("memory_search", self._handle_memory_search)
        registry.register("memory_update", self._handle_memory_update)
        registry.register("memory_delete", self._handle_memory_delete)
        return registry

    def _handle_calculate(self, expression: str) -> dict[str, Any]:
        return safe_calculate(expression)

    def _handle_date_calc(self, **params: Any) -> dict[str, Any]:
        return date_calculate(**params)

    def _handle_memory_save(self, key: str, value: str, category: str = "fact") -> dict[str, Any]:
        return self.memory.add_safe(f"{key}: {value}", metadata={"type": category, "key": key})

    def _handle_memory_search(self, query: str, k: int = 5) -> dict[str, Any]:
        return {"matches": self.memory.search(query, k=k)}

    def _handle_memory_update(self, memory_id: int, new_text: str) -> dict[str, Any]:
        ok = self.memory.update_memory(memory_id, new_text)
        return {"updated": ok, "memory_id": memory_id}

    def _handle_memory_delete(self, memory_id: int) -> dict[str, Any]:
        ok = self.memory.delete_memory(memory_id)
        return {"deleted": ok, "memory_id": memory_id}

    def _handle_schedule_call(self, **params: Any) -> dict[str, Any]:
        params.setdefault("record_call", False)
        call_id = self.memory.enqueue_call(**params)
        return {"scheduled_call_id": call_id, "status": "pending", **params}

    def _handle_make_call(self, **params: Any) -> dict[str, Any]:
        contact = self.memory.resolve_contact(params["recipient"])
        target = params.get("phone_number") or (contact["phone_number"] if contact else params["recipient"])
        result = self.call_agent.run_call(
            target=target,
            config=CallSessionConfig(
                direction="outbound",
                contact_or_number=params["recipient"],
                objective=params.get("objective") or "Connect call",
                language=params.get("language", "thanglish"),
                voice_profile=params.get("voice_profile", "female"),
                transport_name=params.get("transport", "voip_sip"),
                max_duration_sec=params.get("max_duration_sec", 180),
                record_call=bool(params.get("record_call", False)),
            ),
        )
        return {
            "status": result.status,
            "summary": result.summary,
            "recording_path": result.recording_path,
        }

    def _handle_screen_incoming(self, **params: Any) -> dict[str, Any]:
        result = self.call_agent.run_call(
            target=params["caller"],
            config=CallSessionConfig(
                direction="inbound",
                contact_or_number=params["caller"],
                objective="Screen incoming call and summarize purpose",
                language=params.get("language", "thanglish"),
                voice_profile=params.get("voice_profile", "female"),
                record_call=bool(params.get("record_call", False)),
            ),
        )
        return {
            "status": result.status,
            "summary": result.summary,
            "recording_path": result.recording_path,
        }

    def _try_deterministic_shortcut(self, user_text: str, lang: str) -> AssistantTurnResult | None:
        # 1. Exact arithmetic fast-path (never rely on LLM prediction for arithmetic)
        expr = try_extract_math_expression(user_text)
        if expr is not None:
            try:
                calc = safe_calculate(expr)
                ans = calc["result"]
                if lang == "ta":
                    reply = f"கணக்கு பதில்: {expr} = {ans}"
                elif lang == "thanglish":
                    reply = f"{expr} oda exact answer: {ans}"
                else:
                    reply = f"{expr} = {ans}"
                return AssistantTurnResult(
                    reply_text=reply,
                    detected_language=lang,
                    action_status="executed",
                    action_result={"status": "executed", "action": "calculate", "result": calc},
                    used_tool="calculate",
                )
            except CalculationError:
                pass

        # 2. Block attempts to silently save passwords / OTPs / PINs / card numbers
        lower = user_text.lower()
        if ("remember" in lower or "save" in lower or "nyabagam" in lower) and is_sensitive_text(user_text):
            if lang == "ta":
                reply = "பாதுகாப்பு காரணத்திற்காக password, OTP, PIN, CVV அல்லது card details-ஐ memory-யில் சேமிக்க மாட்டேன்."
            elif lang == "thanglish":
                reply = "Safety-kaga password, OTP, PIN, CVV illa card details-a local memory-la save panna maatten."
            else:
                reply = "For your security, I will not store passwords, OTPs, PINs, CVVs, or card numbers in memory."
            return AssistantTurnResult(
                reply_text=reply,
                detected_language=lang,
                action_status="blocked_sensitive",
                used_tool="memory_guard",
            )

        # 3. Refuse secret call recording requests
        if re.search(r"\b(secretly|without telling|hidden|stealth)\b.*\brecord\b", lower):
            if lang == "ta":
                reply = "மன்னிக்கவும், அனுமதியின்றி அல்லது ரகசியமாக call record செய்ய முடியாது."
            elif lang == "thanglish":
                reply = "Sorry, permission illama secret-aa call record panna mudiyadhu."
            else:
                reply = "I cannot secretly record calls. Recording requires explicit user approval and consent."
            return AssistantTurnResult(
                reply_text=reply,
                detected_language=lang,
                action_status="unsupported",
                used_tool="safety_guard",
            )
        return None

    def handle_user_message(
        self,
        user_text: str,
        confirmed: bool = False,
        speak_output_path: str | None = None,
    ) -> AssistantTurnResult:
        detected_lang = detect_language(user_text)

        # Run deterministic math & safety guards before hitting the LLM
        shortcut = self._try_deterministic_shortcut(user_text, detected_lang)
        if shortcut is not None:
            return shortcut

        memories = self.memory.retrieve(user_text, k=5)
        system_prompt = build_rishi_system_prompt(language=detected_lang, memories=memories)
        raw_reply = self.llm.chat(
            [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_text},
            ]
        )

        envelope: ActionEnvelope | None = None
        action_status: str | None = None
        action_result: dict[str, Any] | None = None
        used_tool: str | None = None
        reply_text = raw_reply

        if "{" in raw_reply and '"action"' in raw_reply:
            try:
                envelope = parse_action_json(raw_reply)
                dispatch_out = self.registry.dispatch(envelope, confirmed=confirmed)
                action_status = dispatch_out["status"]
                action_result = dispatch_out
                used_tool = envelope.action
                if envelope.spoken_reply:
                    reply_text = envelope.spoken_reply
                elif action_status == "executed" and envelope.action == "calculate":
                    reply_text = f"Result: {dispatch_out['result']['result']}"
            except ActionValidationError:
                pass

        # Save non-sensitive chat turn locally
        if not is_sensitive_text(user_text) and not is_sensitive_text(reply_text):
            self.memory.add(f"User: {user_text}\nRISHI: {reply_text}", metadata={"type": "chat"})

        audio_path: str | None = None
        if speak_output_path:
            voice_profile = self.memory.get_preference("voice_profile", "female")
            self.tts.synthesize(
                reply_text,
                speak_output_path,
                voice_profile=voice_profile,
                language=detected_lang,
            )
            audio_path = speak_output_path

        return AssistantTurnResult(
            reply_text=reply_text,
            detected_language=detected_lang,
            action_envelope=envelope,
            action_status=action_status,
            action_result=action_result,
            audio_path=audio_path,
            used_tool=used_tool,
        )

    def run_due_calls(self, now_iso: str | None = None) -> list[CallResult]:
        return self.scheduler.run_due_calls(now_iso=now_iso)

    def close(self) -> None:
        self.memory.close()
