"""Local Ollama HTTP client for RISHI AI (reliable Windows inference with CPU fallback)."""

from __future__ import annotations

import json
import time
from dataclasses import dataclass
from typing import Any
from urllib import error as urllib_error
from urllib import request as urllib_request


@dataclass(slots=True)
class OllamaConfig:
    base_url: str = "http://127.0.0.1:11434"
    model: str = "rishi-ai:latest"
    num_ctx: int = 2048
    num_gpu: int = 0
    temperature: float = 0.25
    top_p: float = 0.85
    max_tokens: int = 256
    timeout_sec: int = 90
    auto_cpu_fallback: bool = True


class OllamaClientError(RuntimeError):
    """Raised when local Ollama inference fails or is unreachable."""


class RishiOllamaClient:
    """Zero-dependency HTTP client for the local Ollama runtime (never contacts cloud APIs)."""

    def __init__(self, config: OllamaConfig | None = None) -> None:
        self.config = config or OllamaConfig()
        self.last_stats: dict[str, Any] = {}

    def is_available(self) -> bool:
        url = f"{self.config.base_url.rstrip('/')}/api/tags"
        try:
            with urllib_request.urlopen(url, timeout=3) as resp:
                return resp.status == 200
        except Exception:
            return False

    def list_models(self) -> list[str]:
        url = f"{self.config.base_url.rstrip('/')}/api/tags"
        with urllib_request.urlopen(url, timeout=5) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        return [str(m.get("name", "")) for m in data.get("models", [])]

    def _call_chat(
        self,
        messages: list[dict[str, str]],
        max_tokens: int,
        temperature: float,
        num_gpu: int,
        model: str,
    ) -> dict[str, Any]:
        url = f"{self.config.base_url.rstrip('/')}/api/chat"
        payload = {
            "model": model,
            "messages": messages,
            "stream": False,
            "options": {
                "num_ctx": self.config.num_ctx,
                "num_predict": max_tokens,
                "temperature": temperature,
                "top_p": self.config.top_p,
                "num_gpu": num_gpu,
                "repeat_penalty": 1.12,
            },
        }
        req = urllib_request.Request(
            url,
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        started = time.perf_counter()
        with urllib_request.urlopen(req, timeout=self.config.timeout_sec) as resp:
            body = json.loads(resp.read().decode("utf-8"))
        elapsed = time.perf_counter() - started
        eval_count = int(body.get("eval_count", 0) or 0)
        eval_dur_s = float(body.get("eval_duration", 0) or 0) / 1e9
        self.last_stats = {
            "model": model,
            "num_gpu": num_gpu,
            "latency_sec": round(elapsed, 3),
            "eval_count": eval_count,
            "tokens_per_sec": round(eval_count / eval_dur_s, 2) if eval_dur_s > 0 else 0.0,
        }
        return body

    def chat(
        self,
        messages: list[dict[str, str]],
        max_tokens: int | None = None,
        temperature: float | None = None,
        model: str | None = None,
    ) -> str:
        tokens = max_tokens if max_tokens is not None else self.config.max_tokens
        temp = temperature if temperature is not None else self.config.temperature
        target_model = model or self.config.model
        try:
            body = self._call_chat(messages, tokens, temp, self.config.num_gpu, target_model)
            return str(body.get("message", {}).get("content", "")).strip()
        except urllib_error.HTTPError as exc:
            err_body = exc.read().decode("utf-8", errors="replace")
            # Retry on CPU if CUDA allocation failed (e.g., tight Windows virtual commit)
            if (
                self.config.auto_cpu_fallback
                and self.config.num_gpu != 0
                and ("out of memory" in err_body.lower() or "cudamalloc" in err_body.lower())
            ):
                body = self._call_chat(messages, tokens, temp, 0, target_model)
                return str(body.get("message", {}).get("content", "")).strip()
            raise OllamaClientError(f"Ollama HTTP {exc.code}: {err_body}") from exc
        except Exception as exc:
            raise OllamaClientError(f"Ollama request failed: {exc}") from exc
