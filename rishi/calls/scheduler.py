"""Scheduler that triggers due autonomous calls from SQLiteMemoryStore."""

from __future__ import annotations

from rishi.calls.agent import AutonomousCallAgent, CallResult, CallSessionConfig
from rishi.memory.store import SQLiteMemoryStore


class CallScheduler:
    """Polls due scheduled calls and runs them through AutonomousCallAgent."""

    def __init__(self, memory: SQLiteMemoryStore, agent: AutonomousCallAgent) -> None:
        self.memory = memory
        self.agent = agent

    def run_due_calls(self, now_iso: str | None = None) -> list[CallResult]:
        due_rows = self.memory.get_due_calls(now_iso=now_iso)
        results: list[CallResult] = []

        for row in due_rows:
            call_id = int(row["id"])
            self.memory.update_call_status(call_id, "running")
            target = row["phone_number"] or row["recipient"]
            config = CallSessionConfig(
                direction="outbound",
                contact_or_number=row["recipient"],
                objective=row["objective"],
                language=row["language"],
                voice_profile=row["voice_profile"],
                transport_name=row["transport"],
                max_duration_sec=int(row["max_duration_sec"]),
                record_call=bool(row["record_call"]),
            )
            try:
                result = self.agent.run_call(target=target, config=config)
                self.memory.update_call_status(call_id, "completed", summary=result.summary)
                results.append(result)
            except Exception as exc:
                self.memory.update_call_status(call_id, "failed", summary=f"Call failed: {exc}")
        return results
