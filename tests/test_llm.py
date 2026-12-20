import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from rishi.calls import CallSessionConfig, CallTurn
from rishi.llm import (
    GGUFConfig,
    RishiGGUFClient,
    build_rishi_system_prompt,
    make_call_reply_generator,
)
from rishi.llm.gguf_client import _format_chatml


def test_build_system_prompt_and_chatml():
    prompt = build_rishi_system_prompt(
        language="thanglish",
        memories=["Ravi prefers morning meetings."],
        now_iso="2026-12-18T22:30:00+05:30",
    )
    assert "schedule_call" in prompt
    assert "Ravi prefers morning meetings." in prompt
    assert "2026-12-18T22:30:00+05:30" in prompt

    chatml = _format_chatml([{"role": "system", "content": "hi"}, {"role": "user", "content": "vanakkam"}])
    assert "<|im_start|>system\nhi<|im_end|>" in chatml
    assert chatml.endswith("<|im_start|>assistant\n")


def test_gguf_client_missing_file_raises(tmp_path):
    client = RishiGGUFClient(GGUFConfig(model_path=str(tmp_path / "missing.gguf")))
    with pytest.raises(FileNotFoundError):
        client.chat([{"role": "user", "content": "hello"}])


def test_make_call_reply_generator_parses_json_and_fallback():
    class _FakeClient:
        def __init__(self, out):
            self.out = out

        def chat(self, messages, max_tokens=None, temperature=None):
            return self.out

    cfg = CallSessionConfig(
        direction="outbound",
        contact_or_number="Ravi",
        objective="Move meeting to 10 AM",
    )
    history = [CallTurn(speaker="remote", text="Okay 10 AM fine.")]

    gen_ok = make_call_reply_generator(_FakeClient('{"reply": "Thanks Ravi, bye!", "end_call": true}'))
    reply, end = gen_ok(cfg, history, "Okay 10 AM fine.")
    assert reply == "Thanks Ravi, bye!"
    assert end is True

    gen_plain = make_call_reply_generator(_FakeClient("Sari naan solliduren."))
    reply2, end2 = gen_plain(cfg, history, "Okay")
    assert reply2 == "Sari naan solliduren."
    assert end2 is False
