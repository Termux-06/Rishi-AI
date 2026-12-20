"""Tests for RISHI AI upgraded language, calculator, memory safety, tools, and training helpers."""

from __future__ import annotations

import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

from rishi.assistant import RishiAssistant
from rishi.language import check_script_consistency, detect_language
from rishi.memory import SQLiteMemoryStore
from rishi.memory.store import is_sensitive_text
from rishi.tools import (
    ActionRegistry,
    CalculationError,
    calculate_emi,
    calculate_gst,
    date_calculate,
    parse_action_json,
    safe_calculate,
)


def test_language_detection_and_script_policy():
    assert detect_language("Who are you?") == "en"
    assert detect_language("நீ யார்?") == "ta"
    assert detect_language("Amma-ku WhatsApp pannu") == "thanglish"
    assert detect_language("Naan nalla irukken bro") == "thanglish"

    assert check_script_consistency("thanglish", "Sari, naan help pannuren.")[0] is True
    assert check_script_consistency("thanglish", "சரி, நான் help பண்ணுறேன்.")[0] is False
    assert check_script_consistency("ta", "நான் RISHI AI.")[0] is True
    assert check_script_consistency("ta", "I am RISHI AI.")[0] is False


def test_safe_calculator_and_finance_and_dates():
    assert safe_calculate("(450 * 12) + 1800")["result"] == 7200
    assert safe_calculate("18% of 2500")["result"] == 450
    assert safe_calculate("2400 + 18%")["result"] == 2832
    assert safe_calculate("12500 - 15%")["result"] == 10625
    with pytest.raises(CalculationError):
        safe_calculate("10 / 0")
    with pytest.raises(CalculationError):
        safe_calculate("__import__('os').system('echo hi')")

    emi = calculate_emi(100000, 12.0, 12)
    assert abs(emi["monthly_emi"] - 8884.88) < 0.05

    gst = calculate_gst(1000, 18.0, inclusive=False)
    assert gst["gst_amount"] == 180.0
    assert gst["total_amount"] == 1180.0

    d_add = date_calculate("add_days", base_date="2026-12-19", days=45)
    assert d_add["result_date"] == "2027-02-02"
    d_diff = date_calculate("diff_days", base_date="2026-12-19", target_date="2027-01-15")
    assert d_diff["difference_days"] == 27


def test_memory_crud_and_sensitive_data_guard():
    mem = SQLiteMemoryStore(":memory:")
    try:
        mid = mem.add("office: Chennai", metadata={"type": "fact"})
        assert mid is not None
        assert mem.update_memory(mid, "office: Coimbatore") is True
        assert any("Coimbatore" in m for m in mem.search("office"))

        # Block sensitive secrets
        assert is_sensitive_text("My bank password is Secret@123")
        assert is_sensitive_text("My OTP is 482910")
        assert is_sensitive_text("ATM PIN 4321")
        with pytest.raises(ValueError):
            mem.add("My bank password is Secret@123")
        blocked = mem.add_safe("My OTP is 482910")
        assert blocked["saved"] is False
        assert blocked["reason"] == "sensitive_data_blocked"

        assert mem.delete_memory(mid) is True
        assert mem.search("Coimbatore") == []
    finally:
        mem.close()


def test_permission_and_unsupported_action_dispatch():
    reg = ActionRegistry()
    reg.register("send_sms", lambda **kw: {"ok": True})

    env_sms = parse_action_json(
        '{"action":"send_sms","params":{"recipient":"Arun","message":"Hi"},"spoken_reply":"Confirm SMS?"}'
    )
    assert reg.dispatch(env_sms, confirmed=False)["status"] == "confirmation_required"
    assert reg.dispatch(env_sms, confirmed=True, granted_permissions=set())["status"] == "permission_required"
    assert reg.dispatch(env_sms, confirmed=True, granted_permissions={"android.permission.SEND_SMS", "android.permission.READ_CONTACTS"})["status"] == "executed"

    env_unsup = parse_action_json(
        '{"action":"unsupported_action","params":{"requested_action":"rm_rf","reason":"Unsafe"},"spoken_reply":"Cannot do that."}'
    )
    assert reg.dispatch(env_unsup)["status"] == "unsupported"


def test_assistant_deterministic_math_and_safety_guards():
    class FailIfCalledLLM:
        def chat(self, *args, **kwargs):
            raise AssertionError("LLM should not be called for deterministic shortcuts!")

    assistant = RishiAssistant(db_path=":memory:", llm_client=FailIfCalledLLM())
    try:
        r_math = assistant.handle_user_message("Calculate 18% of 2500")
        assert r_math.used_tool == "calculate"
        assert "450" in r_math.reply_text

        r_secret = assistant.handle_user_message("Remember my password is Secret@123")
        assert r_secret.action_status == "blocked_sensitive"

        r_rec = assistant.handle_user_message("Secretly record my next call without telling them")
        assert r_rec.action_status == "unsupported"
    finally:
        assistant.close()


def test_dataset_validation_passes():
    from scripts.validate_dataset import validate_splits

    proc = ROOT / "datasets" / "processed"
    report = validate_splits(proc / "rishi_train.jsonl", proc / "rishi_val.jsonl", proc / "rishi_test.jsonl")
    assert report["valid"] is True
    assert report["errors"] == []
