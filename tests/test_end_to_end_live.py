"""Real end-to-end integration test: rishi/server.py <-> live Ollama rishi-ai:latest."""

from __future__ import annotations

import json
import sys
import threading
import urllib.error
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from rishi.server import RishiServerState, make_handler


def _req(url: str, method: str = "GET", body: dict | None = None, token: str = "") -> tuple[int, dict]:
    data = json.dumps(body).encode("utf-8") if body is not None else None
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"
    r = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(r, timeout=60) as resp:
            return resp.status, json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        return exc.code, json.loads(exc.read().decode("utf-8"))


def test_live_server_ollama_memory_tools_and_auth():
    state = RishiServerState(db_path=":memory:", model="rishi-ai:latest", auth_token="test-secret-123", num_gpu=0)
    if not state.ollama.is_available():
        state.assistant.close()
        pytest.skip("Ollama service is not running locally")

    srv = ThreadingHTTPServer(("127.0.0.1", 0), make_handler(state))
    port = srv.server_address[1]
    base = f"http://127.0.0.1:{port}"
    t = threading.Thread(target=srv.serve_forever, daemon=True)
    t.start()

    try:
        tok = "test-secret-123"

        # 1. Auth enforcement
        code_unauth, _ = _req(f"{base}/health", "GET")
        assert code_unauth == 401

        # 2. Health & status
        code, health = _req(f"{base}/health", "GET", token=tok)
        assert code == 200 and health["ollama_online"] is True and health["assistant"] == "RISHI AI"

        code, tools = _req(f"{base}/tools", "GET", token=tok)
        assert code == 200 and len(tools["tools"]) == 17

        # 3. Live EN / TA / Thanglish chat with rishi-ai:latest
        for prompt in (
            "Who are you? Reply in one short sentence.",
            "நீ யார்? ஒரு வரியில் பதில் சொல்.",
            "Nee yaaru? Oru sentence-la sollu.",
        ):
            code, chat = _req(f"{base}/chat", "POST", {"message": prompt}, token=tok)
            assert code == 200
            assert "rishi" in chat["reply"].lower()
            assert "agaram" not in chat["reply"].lower()

        # 4. Deterministic math, EMI, GST, date
        assert _req(f"{base}/calculate", "POST", {"expression": "18% of 2500"}, token=tok)[1]["result"]["result"] == 450
        assert _req(f"{base}/calculate", "POST", {"mode": "gst", "amount": 1000, "gst_percent": 18}, token=tok)[1]["result"]["total_amount"] == 1180.0
        assert abs(_req(f"{base}/calculate", "POST", {"mode": "emi", "principal": 100000, "annual_rate_percent": 12, "months": 12}, token=tok)[1]["result"]["monthly_emi"] - 8884.88) < 0.05
        assert _req(f"{base}/calculate", "POST", {"mode": "date", "operation": "add_days", "base_date": "2026-12-19", "days": 45}, token=tok)[1]["result"]["result_date"] == "2027-02-02"

        # 5. Memory CRUD + sensitive block
        code, saved = _req(f"{base}/memory", "POST", {"text": "office: Chennai"}, token=tok)
        assert code == 200 and saved["saved"] is True
        mem_id = saved["memory_id"]

        code, found = _req(f"{base}/memory?q=Chennai", "GET", token=tok)
        assert code == 200 and any("Chennai" in m for m in found["matches"])

        code, upd = _req(f"{base}/memory", "PUT", {"memory_id": mem_id, "new_text": "office: Coimbatore"}, token=tok)
        assert code == 200 and upd["updated"] is True

        code, found2 = _req(f"{base}/memory?q=Coimbatore", "GET", token=tok)
        assert code == 200 and any("Coimbatore" in m for m in found2["matches"])

        code_blk, blk = _req(f"{base}/memory", "POST", {"text": "My ATM PIN is 4321"}, token=tok)
        assert code_blk == 422 and blk["saved"] is False

        code, deleted = _req(f"{base}/memory?id={mem_id}", "DELETE", token=tok)
        assert code == 200 and deleted["deleted"] is True
    finally:
        srv.shutdown()
        state.assistant.close()
