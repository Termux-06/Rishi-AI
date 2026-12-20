"""Local-first SQLite storage for RISHI AI memory, preferences, contacts, and call logs."""

from __future__ import annotations

import json
import re
import sqlite3
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

from rishi.future import MemoryStore, Retriever

DEFAULT_PREFERENCES: dict[str, Any] = {
    "language": "thanglish",
    "voice_profile": "female",
    "custom_voice_path": "",
    "offline_only": True,
    "call_transport": "voip_sip",
    "auto_screen_unknown": False,
    "record_calls_with_consent": False,
}

# Sensitive patterns that must NEVER be silently saved into local memory
_SENSITIVE_PATTERNS: list[re.Pattern[str]] = [
    re.compile(r"\b(?:password|passwd|pwd|passcode)\s*[:=is-]", re.IGNORECASE),
    re.compile(r"\b(?:otp|one[- ]?time[- ]?password)\s*(?:is|:|=)?\s*\d{4,8}\b", re.IGNORECASE),
    re.compile(r"\b(?:atm\s*)?pin\s*(?:is|:|=)?\s*\d{4,6}\b", re.IGNORECASE),
    re.compile(r"\bcvv\s*(?:is|:|=)?\s*\d{3,4}\b", re.IGNORECASE),
    re.compile(r"\b(?:api[_ -]?key|secret[_ -]?key|access[_ -]?token)\s*[:=is]", re.IGNORECASE),
    re.compile(r"\b(?:\d[ -]?){13,19}\b"),  # Payment card-like number
]


def is_sensitive_text(text: str) -> bool:
    """Detect whether text appears to contain passwords, OTPs, PINs, CVVs, or card numbers."""
    return any(pattern.search(text) for pattern in _SENSITIVE_PATTERNS)


def _utc_now_iso() -> str:
    return datetime.now(timezone.utc).isoformat()


def _normalize_iso(dt_str: str) -> str:
    normalized = dt_str[:-1] + "+00:00" if dt_str.endswith("Z") else dt_str
    parsed = datetime.fromisoformat(normalized)
    if parsed.tzinfo is None:
        parsed = parsed.replace(tzinfo=timezone.utc)
    return parsed.astimezone(timezone.utc).isoformat()


class SQLiteMemoryStore(MemoryStore, Retriever):
    """Thread-safe local SQLite store for mobile-first offline persistence."""

    def __init__(self, db_path: str | Path = "data/rishi_memory.db") -> None:
        self.db_path = Path(db_path)
        if str(self.db_path) != ":memory:":
            self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._conn = sqlite3.connect(str(self.db_path), check_same_thread=False)
        self._conn.row_factory = sqlite3.Row
        self._init_schema()

    def close(self) -> None:
        self._conn.close()

    def _init_schema(self) -> None:
        with self._conn:
            self._conn.executescript(
                """
                PRAGMA journal_mode=WAL;

                CREATE TABLE IF NOT EXISTS preferences (
                    key TEXT PRIMARY KEY,
                    value_json TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );

                CREATE TABLE IF NOT EXISTS contacts (
                    alias TEXT PRIMARY KEY COLLATE NOCASE,
                    display_name TEXT NOT NULL,
                    phone_number TEXT,
                    email TEXT,
                    notes TEXT DEFAULT '',
                    updated_at TEXT NOT NULL
                );

                CREATE TABLE IF NOT EXISTS memories (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    text TEXT NOT NULL,
                    metadata_json TEXT NOT NULL,
                    created_at TEXT NOT NULL
                );

                CREATE TABLE IF NOT EXISTS scheduled_calls (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    recipient TEXT NOT NULL,
                    phone_number TEXT,
                    scheduled_at_utc TEXT NOT NULL,
                    objective TEXT NOT NULL,
                    transport TEXT NOT NULL DEFAULT 'voip_sip',
                    language TEXT NOT NULL DEFAULT 'thanglish',
                    voice_profile TEXT NOT NULL DEFAULT 'female',
                    max_duration_sec INTEGER NOT NULL DEFAULT 180,
                    record_call INTEGER NOT NULL DEFAULT 0,
                    status TEXT NOT NULL DEFAULT 'pending',
                    summary TEXT DEFAULT '',
                    created_at TEXT NOT NULL,
                    updated_at TEXT NOT NULL
                );

                CREATE INDEX IF NOT EXISTS idx_scheduled_calls_status_time
                    ON scheduled_calls(status, scheduled_at_utc);

                CREATE TABLE IF NOT EXISTS call_logs (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    direction TEXT NOT NULL,
                    contact_or_number TEXT NOT NULL,
                    transport TEXT NOT NULL,
                    status TEXT NOT NULL,
                    duration_sec INTEGER NOT NULL DEFAULT 0,
                    transcript TEXT NOT NULL DEFAULT '',
                    summary TEXT NOT NULL DEFAULT '',
                    recording_path TEXT DEFAULT '',
                    created_at TEXT NOT NULL
                );
                """
            )
            now = _utc_now_iso()
            for key, value in DEFAULT_PREFERENCES.items():
                self._conn.execute(
                    "INSERT OR IGNORE INTO preferences (key, value_json, updated_at) VALUES (?, ?, ?)",
                    (key, json.dumps(value), now),
                )

    # ---- Preferences ----

    def set_preference(self, key: str, value: Any) -> None:
        with self._conn:
            self._conn.execute(
                """
                INSERT INTO preferences (key, value_json, updated_at)
                VALUES (?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET
                    value_json = excluded.value_json,
                    updated_at = excluded.updated_at
                """,
                (key, json.dumps(value), _utc_now_iso()),
            )

    def get_preference(self, key: str, default: Any = None) -> Any:
        row = self._conn.execute(
            "SELECT value_json FROM preferences WHERE key = ?",
            (key,),
        ).fetchone()
        if row is None:
            return default
        return json.loads(row["value_json"])

    def get_all_preferences(self) -> dict[str, Any]:
        rows = self._conn.execute("SELECT key, value_json FROM preferences").fetchall()
        return {row["key"]: json.loads(row["value_json"]) for row in rows}

    # ---- Contacts / Aliases ----

    def upsert_contact(
        self,
        alias: str,
        display_name: str,
        phone_number: str | None = None,
        email: str | None = None,
        notes: str = "",
    ) -> None:
        with self._conn:
            self._conn.execute(
                """
                INSERT INTO contacts (alias, display_name, phone_number, email, notes, updated_at)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT(alias) DO UPDATE SET
                    display_name = excluded.display_name,
                    phone_number = excluded.phone_number,
                    email = excluded.email,
                    notes = excluded.notes,
                    updated_at = excluded.updated_at
                """,
                (alias.strip(), display_name.strip(), phone_number, email, notes, _utc_now_iso()),
            )

    def resolve_contact(self, alias_or_name: str) -> dict[str, Any] | None:
        query = alias_or_name.strip()
        row = self._conn.execute(
            """
            SELECT alias, display_name, phone_number, email, notes
            FROM contacts
            WHERE alias = ? COLLATE NOCASE OR display_name = ? COLLATE NOCASE
            LIMIT 1
            """,
            (query, query),
        ).fetchone()
        return dict(row) if row else None

    # ---- MemoryStore & Retriever ----

    def add(self, text: str, metadata: dict | None = None) -> int | None:
        """Save a memory locally, rejecting sensitive secrets unless explicitly disabled."""
        clean = text.strip()
        if not clean:
            return None
        meta = dict(metadata or {})
        if not meta.get("allow_sensitive", False) and is_sensitive_text(clean):
            raise ValueError(
                "Refused to save sensitive information (password/OTP/PIN/CVV/card/key) to local memory."
            )
        with self._conn:
            cursor = self._conn.execute(
                "INSERT INTO memories (text, metadata_json, created_at) VALUES (?, ?, ?)",
                (clean, json.dumps(meta, ensure_ascii=False), _utc_now_iso()),
            )
            return int(cursor.lastrowid)

    def add_safe(self, text: str, metadata: dict | None = None) -> dict[str, Any]:
        """Save a memory and return a structured result instead of raising on sensitive data."""
        try:
            mem_id = self.add(text, metadata=metadata)
            if mem_id is None:
                return {"saved": False, "reason": "empty_text"}
            return {"saved": True, "memory_id": mem_id, "text": text.strip()}
        except ValueError as exc:
            return {"saved": False, "reason": "sensitive_data_blocked", "message": str(exc)}

    def update_memory(self, memory_id: int, new_text: str, metadata: dict | None = None) -> bool:
        """Update an existing memory entry by ID."""
        clean = new_text.strip()
        if not clean:
            return False
        if is_sensitive_text(clean):
            raise ValueError("Refused to update memory with sensitive information.")
        with self._conn:
            if metadata is not None:
                cur = self._conn.execute(
                    "UPDATE memories SET text = ?, metadata_json = ? WHERE id = ?",
                    (clean, json.dumps(metadata, ensure_ascii=False), memory_id),
                )
            else:
                cur = self._conn.execute(
                    "UPDATE memories SET text = ? WHERE id = ?",
                    (clean, memory_id),
                )
            return cur.rowcount > 0

    def delete_memory(self, memory_id: int) -> bool:
        """Delete a single user-selected memory entry by ID."""
        with self._conn:
            cur = self._conn.execute("DELETE FROM memories WHERE id = ?", (memory_id,))
            return cur.rowcount > 0

    def list_memories(self, limit: int = 50, memory_type: str | None = None) -> list[dict[str, Any]]:
        rows = self._conn.execute(
            "SELECT id, text, metadata_json, created_at FROM memories ORDER BY id DESC LIMIT ?",
            (limit,),
        ).fetchall()
        items: list[dict[str, Any]] = []
        for row in rows:
            meta = json.loads(row["metadata_json"])
            if memory_type and meta.get("type") != memory_type:
                continue
            items.append(
                {
                    "id": int(row["id"]),
                    "text": row["text"],
                    "metadata": meta,
                    "created_at": row["created_at"],
                }
            )
        return items

    def clear_chat_memories(self) -> int:
        """Delete only chat-history memory entries while keeping user-approved facts."""
        with self._conn:
            cur = self._conn.execute(
                "DELETE FROM memories WHERE json_extract(metadata_json, '$.type') = 'chat'"
            )
            return cur.rowcount

    def wipe_all_memories(self) -> int:
        """Delete every stored memory entry."""
        with self._conn:
            cur = self._conn.execute("DELETE FROM memories")
            return cur.rowcount

    def search(self, query: str, k: int = 5) -> list[str]:
        tokens = [tok.strip() for tok in query.split() if tok.strip()]
        rows = self._conn.execute(
            "SELECT text FROM memories ORDER BY id DESC LIMIT 500"
        ).fetchall()
        if not tokens:
            return [row["text"] for row in rows[:k]]

        scored: list[tuple[int, str]] = []
        lower_tokens = [tok.lower() for tok in tokens]
        for row in rows:
            text = row["text"]
            lowered = text.lower()
            hits = sum(1 for tok in lower_tokens if tok in lowered)
            if hits > 0:
                scored.append((hits, text))
        scored.sort(key=lambda item: item[0], reverse=True)
        return [text for _, text in scored[:k]]

    def retrieve(self, query: str, k: int = 5) -> list[str]:
        return self.search(query, k=k)

    # ---- Scheduled Autonomous Calls ----

    def enqueue_call(
        self,
        recipient: str,
        scheduled_at: str,
        objective: str,
        phone_number: str | None = None,
        transport: str = "voip_sip",
        language: str = "thanglish",
        voice_profile: str = "female",
        max_duration_sec: int = 180,
        record_call: bool = False,
    ) -> int:
        if not phone_number:
            contact = self.resolve_contact(recipient)
            if contact:
                phone_number = contact.get("phone_number")

        now = _utc_now_iso()
        scheduled_utc = _normalize_iso(scheduled_at)
        with self._conn:
            cursor = self._conn.execute(
                """
                INSERT INTO scheduled_calls (
                    recipient, phone_number, scheduled_at_utc, objective,
                    transport, language, voice_profile, max_duration_sec,
                    record_call, status, created_at, updated_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'pending', ?, ?)
                """,
                (
                    recipient,
                    phone_number,
                    scheduled_utc,
                    objective,
                    transport,
                    language,
                    voice_profile,
                    max_duration_sec,
                    1 if record_call else 0,
                    now,
                    now,
                ),
            )
            return int(cursor.lastrowid)

    def get_due_calls(self, now_iso: str | None = None) -> list[dict[str, Any]]:
        cutoff = _normalize_iso(now_iso) if now_iso else _utc_now_iso()
        rows = self._conn.execute(
            """
            SELECT * FROM scheduled_calls
            WHERE status = 'pending' AND scheduled_at_utc <= ?
            ORDER BY scheduled_at_utc ASC
            """,
            (cutoff,),
        ).fetchall()
        return [dict(row) for row in rows]

    def update_call_status(self, call_id: int, status: str, summary: str | None = None) -> None:
        with self._conn:
            self._conn.execute(
                """
                UPDATE scheduled_calls
                SET status = ?, summary = COALESCE(?, summary), updated_at = ?
                WHERE id = ?
                """,
                (status, summary, _utc_now_iso(), call_id),
            )

    def list_scheduled_calls(self, status: str | None = None) -> list[dict[str, Any]]:
        if status:
            rows = self._conn.execute(
                "SELECT * FROM scheduled_calls WHERE status = ? ORDER BY scheduled_at_utc ASC",
                (status,),
            ).fetchall()
        else:
            rows = self._conn.execute(
                "SELECT * FROM scheduled_calls ORDER BY scheduled_at_utc ASC"
            ).fetchall()
        return [dict(row) for row in rows]

    # ---- Call Logs, Transcripts & Summaries ----

    def log_call(
        self,
        direction: str,
        contact_or_number: str,
        transport: str,
        status: str,
        duration_sec: int = 0,
        transcript: str = "",
        summary: str = "",
        recording_path: str = "",
    ) -> int:
        now = _utc_now_iso()
        with self._conn:
            cursor = self._conn.execute(
                """
                INSERT INTO call_logs (
                    direction, contact_or_number, transport, status,
                    duration_sec, transcript, summary, recording_path, created_at
                )
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    direction,
                    contact_or_number,
                    transport,
                    status,
                    duration_sec,
                    transcript,
                    summary,
                    recording_path,
                    now,
                ),
            )
            log_id = int(cursor.lastrowid)

        if summary.strip() and not is_sensitive_text(summary):
            self.add(
                f"Call ({direction}) with {contact_or_number}: {summary.strip()}",
                metadata={"type": "call_summary", "call_log_id": log_id},
            )
        return log_id

    def list_call_logs(self, limit: int = 20) -> list[dict[str, Any]]:
        rows = self._conn.execute(
            "SELECT * FROM call_logs ORDER BY id DESC LIMIT ?",
            (limit,),
        ).fetchall()
        return [dict(row) for row in rows]
