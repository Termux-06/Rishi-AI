import sys
from pathlib import Path

import pytest

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from rishi.tools import (
    ActionEnvelope,
    ActionRegistry,
    ActionValidationError,
    parse_action_json,
)


def test_parse_schedule_call_from_fenced_output():
    raw = """Sure, I will schedule that call.
```json
{
  "action": "schedule_call",
  "params": {
    "recipient": "Ravi",
    "scheduled_at": "2026-12-18T18:00:00+05:30",
    "objective": "Inform him that the meeting is postponed to tomorrow morning.",
    "language": "thanglish",
    "voice_profile": "male"
  },
  "spoken_reply": "Sari, evening 6 PM-ku Ravi-ku call panni solren."
}
```
"""
    env = parse_action_json(raw)
    assert env.action == "schedule_call"
    assert env.requires_confirmation is True
    assert env.params["transport"] == "voip_sip"
    assert env.params["record_call"] is False  # Consent-only default
    assert env.params["voice_profile"] == "male"


def test_make_call_requires_objective_when_autonomous():
    with pytest.raises(ActionValidationError):
        parse_action_json(
            '{"action": "make_call", "params": {"recipient": "Amma", "mode": "ai_autonomous"}}'
        )

    env = parse_action_json(
        '{"action": "make_call", "params": {"recipient": "Amma", "mode": "user_dial"}}'
    )
    assert env.params["mode"] == "user_dial"
    assert env.requires_confirmation is True


def test_schedule_call_rejects_bad_datetime():
    with pytest.raises(ActionValidationError):
        parse_action_json(
            '{"action": "schedule_call", "params": {"recipient": "Ravi", "scheduled_at": "evening 6pm", "objective": "Say hello"}}'
        )


def test_email_draft_vs_send_confirmation():
    draft_env = parse_action_json(
        '{"action": "send_email", "params": {"to": "ravi@example.com", "subject": "Update", "body": "Running late", "mode": "draft"}}'
    )
    assert draft_env.requires_confirmation is False

    send_env = parse_action_json(
        '{"action": "send_email", "params": {"to": "ravi@example.com", "subject": "Update", "body": "Running late", "mode": "send"}}'
    )
    assert send_env.requires_confirmation is True

    with pytest.raises(ActionValidationError):
        parse_action_json(
            '{"action": "send_email", "params": {"to": "not-an-email", "subject": "Hi", "body": "Test"}}'
        )


def test_device_setting_and_drive_validation():
    wifi_env = parse_action_json(
        '{"action": "device_setting", "params": {"setting": "wifi", "action": "off"}}'
    )
    assert wifi_env.requires_confirmation is False

    with pytest.raises(ActionValidationError):
        parse_action_json(
            '{"action": "device_setting", "params": {"setting": "brightness", "action": "set", "value": 150}}'
        )

    with pytest.raises(ActionValidationError):
        parse_action_json(
            '{"action": "drive_action", "params": {"operation": "search"}}'
        )


def test_extra_fields_and_empty_text_rejected():
    with pytest.raises(ActionValidationError):
        parse_action_json("")
    with pytest.raises(ActionValidationError):
        parse_action_json(
            '{"action": "send_whatsapp", "params": {"recipient": "Amma", "message": "Vanakkam", "unknown_field": 1}}'
        )


def test_registry_dispatch_and_confirmation_gate():
    registry = ActionRegistry()
    called = []

    def handle_schedule(**kwargs):
        called.append(kwargs)
        return {"queued": True, "recipient": kwargs["recipient"]}

    registry.register("schedule_call", handle_schedule)
    env = ActionEnvelope(
        action="schedule_call",
        params={
            "recipient": "Karthik",
            "scheduled_at": "2026-12-18T19:30:00+05:30",
            "objective": "Confirm dinner plan at 8 PM",
        },
        spoken_reply="7:30 PM-ku Karthik-ku call schedule pannirukken.",
    )

    pending = registry.dispatch(env, confirmed=False)
    assert pending["status"] == "confirmation_required"
    assert called == []

    executed = registry.dispatch(env, confirmed=True)
    assert executed["status"] == "executed"
    assert executed["result"]["queued"] is True
    assert len(called) == 1


def test_export_json_schemas_contains_all_actions():
    schemas = ActionRegistry.export_json_schemas()
    assert {
        "make_call",
        "schedule_call",
        "screen_incoming_call",
        "send_whatsapp",
        "send_sms",
        "send_email",
        "calendar_create",
        "set_reminder",
        "drive_action",
        "device_setting",
        "calculate",
        "date_calc",
        "memory_save",
        "memory_search",
        "memory_update",
        "memory_delete",
        "unsupported_action",
    }.issubset(set(schemas.keys()))
