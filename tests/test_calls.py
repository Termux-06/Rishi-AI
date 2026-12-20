import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT))

from rishi.calls import (
    AutonomousCallAgent,
    CallScheduler,
    CallSessionConfig,
    SimulatedCallTransport,
)
from rishi.memory import SQLiteMemoryStore
from rishi.tools import ActionRegistry, parse_action_json


def test_equal_ai_style_incoming_call_screening(tmp_path):
    memory = SQLiteMemoryStore(tmp_path / "rishi.db")
    try:
        transport = SimulatedCallTransport(
            remote_utterances=[
                "Hi, this is Amazon delivery. Parcel gate kitta irukku.",
                "Okay, security kitta kuduthuren. Thanks!",
            ]
        )
        agent = AutonomousCallAgent(transport=transport, memory=memory)
        result = agent.run_call(
            target="+919888877777",
            config=CallSessionConfig(
                direction="inbound",
                contact_or_number="+919888877777",
                objective="Screen unknown caller",
                language="thanglish",
                voice_profile="female",
                record_call=True,
            ),
        )

        assert result.status == "completed"
        assert result.recording_path.endswith(".wav")
        assert "Amazon delivery" in result.transcript
        assert "Amazon delivery" in result.summary

        logs = memory.list_call_logs()
        assert len(logs) == 1
        assert logs[0]["direction"] == "inbound"
        assert logs[0]["recording_path"] == result.recording_path
        assert memory.retrieve("Amazon delivery")
    finally:
        memory.close()


def test_scheduled_call_action_to_autonomous_execution(tmp_path):
    memory = SQLiteMemoryStore(tmp_path / "rishi.db")
    try:
        memory.upsert_contact("Ravi", "Ravi Kumar", phone_number="+919111122222")
        registry = ActionRegistry()
        registry.register(
            "schedule_call",
            lambda **kwargs: {
                "call_id": memory.enqueue_call(**kwargs),
                "status": "scheduled",
            },
        )

        env = parse_action_json(
            """
            {
              "action": "schedule_call",
              "params": {
                "recipient": "Ravi",
                "scheduled_at": "2026-12-18T18:00:00+05:30",
                "objective": "Evening 6 PM meeting naalaiku 10 AM-ku move aayiduchu",
                "language": "thanglish",
                "voice_profile": "male"
              },
              "spoken_reply": "Sari, 6 PM-ku Ravi-ku call panni solliduren."
            }
            """
        )
        dispatched = registry.dispatch(env, confirmed=True)
        assert dispatched["status"] == "executed"

        transport = SimulatedCallTransport(
            remote_utterances=[
                "Haan sollu RISHI, enna update?",
                "Okay sari, naalaiku 10 AM-ku varen. Thanks!",
            ]
        )
        agent = AutonomousCallAgent(transport=transport, memory=memory)
        scheduler = CallScheduler(memory=memory, agent=agent)

        # Before 18:00 IST (12:30 UTC) -> nothing runs
        assert scheduler.run_due_calls("2026-12-18T12:00:00Z") == []

        # At 18:01 IST (12:31 UTC) -> AI places and completes the call
        results = scheduler.run_due_calls("2026-12-18T12:31:00Z")
        assert len(results) == 1
        assert results[0].status == "completed"
        assert "10 AM-ku move aayiduchu" in results[0].transcript
        assert "10 AM-ku varen" in results[0].summary

        completed = memory.list_scheduled_calls(status="completed")
        assert len(completed) == 1
        assert "10 AM-ku varen" in completed[0]["summary"]
    finally:
        memory.close()
