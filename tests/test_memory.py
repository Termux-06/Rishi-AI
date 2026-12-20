import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from rishi.memory import SQLiteMemoryStore


def test_preferences_and_contacts(tmp_path):
    store = SQLiteMemoryStore(tmp_path / "rishi.db")
    try:
        prefs = store.get_all_preferences()
        assert prefs["language"] == "thanglish"
        assert prefs["voice_profile"] == "female"
        assert prefs["call_transport"] == "voip_sip"

        store.set_preference("voice_profile", "custom")
        store.set_preference("custom_voice_path", "voices/my_voice.onnx")
        assert store.get_preference("voice_profile") == "custom"

        store.upsert_contact("Amma", "Lakshmi", phone_number="+919876543210")
        resolved = store.resolve_contact("amma")
        assert resolved is not None
        assert resolved["display_name"] == "Lakshmi"
        assert resolved["phone_number"] == "+919876543210"
    finally:
        store.close()


def test_scheduled_calls_and_call_log_memory(tmp_path):
    store = SQLiteMemoryStore(tmp_path / "rishi.db")
    try:
        store.upsert_contact("Ravi", "Ravi Kumar", phone_number="+919000011111")
        call_id = store.enqueue_call(
            recipient="Ravi",
            scheduled_at="2026-12-18T18:00:00+05:30",
            objective="Tell him the meeting moved to 10 AM tomorrow.",
            voice_profile="male",
        )
        assert call_id > 0

        # Before 18:00 IST (12:30 UTC) -> not due
        assert store.get_due_calls("2026-12-18T12:00:00Z") == []

        # At/after 18:00 IST (12:30 UTC) -> due with resolved phone number
        due = store.get_due_calls("2026-12-18T12:35:00Z")
        assert len(due) == 1
        assert due[0]["phone_number"] == "+919000011111"
        assert due[0]["voice_profile"] == "male"

        store.update_call_status(call_id, "completed", summary="Ravi agreed to 10 AM.")
        assert store.get_due_calls("2026-12-18T12:35:00Z") == []

        log_id = store.log_call(
            direction="outbound",
            contact_or_number="Ravi",
            transport="voip_sip",
            status="completed",
            duration_sec=42,
            transcript="RISHI: Vanakkam Ravi, meeting naalaiku 10 AM...",
            summary="Ravi confirmed 10 AM meeting.",
            recording_path="recordings/call_1.wav",
        )
        assert log_id > 0
        logs = store.list_call_logs()
        assert len(logs) == 1
        assert logs[0]["recording_path"] == "recordings/call_1.wav"

        hits = store.retrieve("Ravi meeting")
        assert hits and "Ravi confirmed 10 AM meeting." in hits[0]
    finally:
        store.close()
