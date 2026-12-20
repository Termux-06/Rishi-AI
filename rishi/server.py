"""Zero-dependency local LAN HTTP server bridging RISHI AI PC inference to the Android app.

Security guarantees:
- Strictly private/local network only (never contacts any external cloud AI API).
- Rejects non-private client IPs unless explicitly configured otherwise.
- Optional bearer token auth via `RISHI_LOCAL_TOKEN`.
- Controlled tool execution only — zero arbitrary shell or code execution.
"""

from __future__ import annotations

import argparse
import ipaddress
import json
import os
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from typing import Any
from urllib.parse import parse_qs, urlparse

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from rishi.assistant import RishiAssistant
from rishi.llm.ollama_client import OllamaClientError, OllamaConfig, RishiOllamaClient
from rishi.speech.s2s import SpeechToSpeechPipeline
from rishi.speech.stt import SpeechBackendError
from rishi.tools.calculator import CalculationError, calculate_emi, calculate_gst, date_calculate, safe_calculate


def _is_private_client(ip_str: str) -> bool:
    try:
        addr = ipaddress.ip_address(ip_str)
        return addr.is_loopback or addr.is_private
    except ValueError:
        return False


class RishiServerState:
    def __init__(
        self,
        model: str = "rishi-ai:latest",
        ollama_url: str = "http://127.0.0.1:11434",
        db_path: str = "data/rishi_memory.db",
        auth_token: str = "",
        num_gpu: int = 0,
    ) -> None:
        self.ollama = RishiOllamaClient(
            OllamaConfig(base_url=ollama_url, model=model, num_gpu=num_gpu)
        )
        self.assistant = RishiAssistant(
            db_path=db_path,
            llm_client=self.ollama,
            use_ollama=True,
            ollama_model=model,
        )
        self.s2s = SpeechToSpeechPipeline(assistant=self.assistant)
        self.auth_token = auth_token
        self.model = model


def make_handler(state: RishiServerState):
    class RishiHTTPHandler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *args: Any) -> None:
            # Keep logs concise without printing sensitive user chat content
            sys.stdout.write(f"[RISHI-SERVER] {self.client_address[0]} - {format % args}\n")

        def _send_json(self, code: int, payload: dict[str, Any]) -> None:
            raw = json.dumps(payload, ensure_ascii=False).encode("utf-8")
            self.send_response(code)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def _check_access(self) -> bool:
            if not _is_private_client(self.client_address[0]):
                self._send_json(403, {"error": "Access restricted to private local network only."})
                return False
            if state.auth_token:
                header = self.headers.get("Authorization", "")
                if header != f"Bearer {state.auth_token}":
                    self._send_json(401, {"error": "Invalid or missing bearer token."})
                    return False
            return True

        def _read_json(self) -> dict[str, Any]:
            length = int(self.headers.get("Content-Length", "0") or "0")
            if length > 4 * 1024 * 1024:
                raise ValueError("Payload too large (max 4 MB).")
            raw = self.rfile.read(length) if length > 0 else b"{}"
            return json.loads(raw.decode("utf-8"))

        def do_GET(self) -> None:
            if not self._check_access():
                return
            parsed = urlparse(self.path)
            path = parsed.path

            if path == "/health":
                self._send_json(
                    200,
                    {
                        "status": "ok",
                        "assistant": "RISHI AI",
                        "offline_local": True,
                        "model": state.model,
                        "ollama_online": state.ollama.is_available(),
                    },
                )
                return

            if path == "/status":
                self._send_json(
                    200,
                    {
                        "assistant": "RISHI AI",
                        "model": state.model,
                        "ollama_online": state.ollama.is_available(),
                        "last_stats": state.ollama.last_stats,
                        "memory_count": len(state.assistant.memory.list_memories(limit=500)),
                    },
                )
                return

            if path == "/tools":
                self._send_json(200, {"tools": state.assistant.registry.list_tools()})
                return

            if path == "/memory":
                qs = parse_qs(parsed.query)
                query = (qs.get("q") or [""])[0]
                if query:
                    matches = state.assistant.memory.search(query, k=10)
                    self._send_json(200, {"matches": matches})
                else:
                    items = state.assistant.memory.list_memories(limit=50)
                    self._send_json(200, {"items": items})
                return

            self._send_json(404, {"error": f"Unknown endpoint: {path}"})

        def do_POST(self) -> None:
            if not self._check_access():
                return
            parsed = urlparse(self.path)
            path = parsed.path
            try:
                body = self._read_json()
            except Exception as exc:
                self._send_json(400, {"error": f"Invalid JSON body: {exc}"})
                return

            if path == "/chat":
                message = str(body.get("message", "")).strip()
                confirmed = bool(body.get("confirmed", False))
                if not message:
                    self._send_json(400, {"error": "message is required"})
                    return
                try:
                    turn = state.assistant.handle_user_message(message, confirmed=confirmed)
                except OllamaClientError as exc:
                    self._send_json(503, {"error": str(exc)})
                    return
                self._send_json(
                    200,
                    {
                        "assistant": "RISHI AI",
                        "reply": turn.reply_text,
                        "language": turn.detected_language,
                        "action": turn.action_envelope.action if turn.action_envelope else None,
                        "action_status": turn.action_status,
                        "action_result": turn.action_result,
                        "used_tool": turn.used_tool,
                        "stats": state.ollama.last_stats,
                    },
                )
                return

            if path == "/calculate":
                try:
                    mode = str(body.get("mode", "expr")).lower()
                    if mode == "emi":
                        res = calculate_emi(
                            float(body["principal"]),
                            float(body["annual_rate_percent"]),
                            int(body["months"]),
                        )
                    elif mode == "gst":
                        res = calculate_gst(
                            float(body["amount"]),
                            float(body.get("gst_percent", 18.0)),
                            bool(body.get("inclusive", False)),
                        )
                    elif mode == "date":
                        res = date_calculate(**{k: v for k, v in body.items() if k != "mode"})
                    else:
                        res = safe_calculate(str(body.get("expression", "")))
                    self._send_json(200, {"status": "ok", "result": res})
                except (KeyError, ValueError, CalculationError) as exc:
                    self._send_json(400, {"error": str(exc)})
                return

            if path == "/memory":
                text = str(body.get("text", "")).strip()
                category = str(body.get("category", "fact")).strip()
                if not text:
                    self._send_json(400, {"error": "text is required"})
                    return
                res = state.assistant.memory.add_safe(text, metadata={"type": category})
                code = 200 if res.get("saved") else 422
                self._send_json(code, res)
                return

            if path == "/voice/s2s":
                import base64

                b64 = str(body.get("audio_base64", "")).strip()
                if not b64:
                    self._send_json(400, {"error": "audio_base64 is required"})
                    return
                try:
                    wav_bytes = base64.b64decode(b64, validate=True)
                    lang_hint = body.get("language_hint")
                    confirmed = bool(body.get("confirmed", False))
                    s2s_res = state.s2s.process_audio(wav_bytes, language_hint=lang_hint, confirmed=confirmed)
                    self._send_json(200, s2s_res.to_json_dict())
                except (ValueError, SpeechBackendError) as exc:
                    self._send_json(422, {"error": str(exc)})
                except OllamaClientError as exc:
                    self._send_json(503, {"error": str(exc)})
                return

            self._send_json(404, {"error": f"Unknown endpoint: {path}"})

        def do_DELETE(self) -> None:
            if not self._check_access():
                return
            parsed = urlparse(self.path)
            if parsed.path == "/memory":
                qs = parse_qs(parsed.query)
                if "id" in qs:
                    mem_id = int(qs["id"][0])
                    deleted = state.assistant.memory.delete_memory(mem_id)
                    self._send_json(200, {"deleted": deleted, "id": mem_id})
                    return
                if (qs.get("scope") or [""])[0] == "chat":
                    removed = state.assistant.memory.clear_chat_memories()
                    self._send_json(200, {"cleared_chat_entries": removed})
                    return
                self._send_json(400, {"error": "Provide ?id=<n> or ?scope=chat"})
                return
            self._send_json(404, {"error": f"Unknown endpoint: {parsed.path}"})

        def do_PUT(self) -> None:
            if not self._check_access():
                return
            parsed = urlparse(self.path)
            if parsed.path != "/memory":
                self._send_json(404, {"error": f"Unknown endpoint: {parsed.path}"})
                return
            try:
                body = self._read_json()
                mem_id = int(body["memory_id"])
                new_text = str(body["new_text"]).strip()
                updated = state.assistant.memory.update_memory(mem_id, new_text)
                self._send_json(200 if updated else 404, {"updated": updated, "memory_id": mem_id})
            except ValueError as exc:
                self._send_json(422, {"error": str(exc)})
            except Exception as exc:
                self._send_json(400, {"error": f"Invalid update request: {exc}"})

    return RishiHTTPHandler


def main() -> None:
    parser = argparse.ArgumentParser(description="RISHI AI Local LAN Server")
    parser.add_argument("--host", default="127.0.0.1", help="Bind IP (use 0.0.0.0 for LAN access from Android)")
    parser.add_argument("--port", type=int, default=8765)
    parser.add_argument("--model", default="rishi-ai:latest")
    parser.add_argument("--ollama-url", default="http://127.0.0.1:11434")
    parser.add_argument("--db", default="data/rishi_memory.db")
    parser.add_argument("--num-gpu", type=int, default=0)
    args = parser.parse_args()

    token = os.environ.get("RISHI_LOCAL_TOKEN", "")
    state = RishiServerState(
        model=args.model,
        ollama_url=args.ollama_url,
        db_path=args.db,
        auth_token=token,
        num_gpu=args.num_gpu,
    )
    server = ThreadingHTTPServer((args.host, args.port), make_handler(state))
    print(f"RISHI AI local server listening on http://{args.host}:{args.port} (model={args.model}, auth={'on' if token else 'off'})")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        print("\nShutting down RISHI AI server...")
    finally:
        server.server_close()
        state.assistant.close()


if __name__ == "__main__":
    main()
