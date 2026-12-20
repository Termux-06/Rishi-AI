import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from rishi.assistant import RishiAssistant
from rishi.calls import SimulatedCallTransport


class _StubLLM:
    def __init__(self, responses):
        self.responses = list(responses)
        self.calls = []

    def chat(self, messages, max_tokens=None, temperature=None):
        self.calls.append(messages)
        return self.responses.pop(0)


def test_assistant_end_to_end_schedule_and_run_call(tmp_path):
    stub_llm = _StubLLM(
        [
            (
                '{"action": "schedule_call", "params": {'
                '"recipient": "Ravi", '
                '"scheduled_at": "2026-12-18T18:00:00+05:30", '
                '"objective": "Meeting moved to 10 AM tomorrow", '
                '"language": "thanglish", "voice_profile": "male"}, '
                '"spoken_reply": "Sari, 6 PM-ku Ravi-ku call panni solren."}'
            ),
            '{"reply": "Okay Ravi, naalaiku 10 AM confirm panniduren. Bye!", "end_call": true}',
        ]
    )
    transport = SimulatedCallTransport(remote_utterances=["Sari, naalaiku 10 AM-ku varen."])
    assistant = RishiAssistant(
        gguf_model_path="unused.gguf",
        db_path=tmp_path / "rishi.db",
        call_transport=transport,
        llm_client=stub_llm,
    )
    try:
        assistant.memory.upsert_contact("Ravi", "Ravi Kumar", "+919000011111")

        # Without confirmation -> prompts user first
        pending = assistant.handle_user_message(
            "Evening 6 PM-ku Ravi-ku call panni meeting 10 AM-nu sollu",
            confirmed=False,
        )
        assert pending.action_status == "confirmation_required"

        # Confirmed -> queued in SQLite
        stub_llm.responses.insert(
            0,
            (
                '{"action": "schedule_call", "params": {'
                '"recipient": "Ravi", '
                '"scheduled_at": "2026-12-18T18:00:00+05:30", '
                '"objective": "Meeting moved to 10 AM tomorrow", '
                '"language": "thanglish", "voice_profile": "male"}, '
                '"spoken_reply": "Sari, 6 PM-ku Ravi-ku call panni solren."}'
            ),
        )
        confirmed = assistant.handle_user_message(
            "Evening 6 PM-ku Ravi-ku call panni meeting 10 AM-nu sollu",
            confirmed=True,
        )
        assert confirmed.action_status == "executed"
        assert "6 PM-ku Ravi-ku" in confirmed.reply_text

        # Trigger due scheduled call
        results = assistant.run_due_calls(now_iso="2026-12-18T12:35:00Z")
        assert len(results) == 1
        assert results[0].status == "completed"
        assert "10 AM confirm panniduren" in results[0].transcript
    finally:
        assistant.close()
