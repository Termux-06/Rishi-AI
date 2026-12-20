"""Controlled, validated tool schemas and registry for RISHI AI."""

from __future__ import annotations

import json
import re
from datetime import datetime
from typing import Any, Callable, Literal, Union

from pydantic import BaseModel, ConfigDict, Field, ValidationError, field_validator, model_validator

from rishi.future import Tool

LanguageCode = Literal["en", "ta", "thanglish"]
VoiceProfile = Literal["male", "female", "custom"]
CallTransport = Literal["voip_sip", "sim_fallback"]

CONFIRMATION_REQUIRED_ACTIONS = frozenset(
    {
        "make_call",
        "schedule_call",
        "send_whatsapp",
        "send_sms",
        "send_email",
        "memory_delete",
    }
)

ACTION_PERMISSIONS: dict[str, list[str]] = {
    "make_call": ["android.permission.CALL_PHONE", "android.permission.READ_CONTACTS"],
    "schedule_call": ["android.permission.POST_NOTIFICATIONS", "android.permission.READ_CONTACTS"],
    "screen_incoming_call": ["android.permission.READ_PHONE_STATE", "android.permission.ANSWER_PHONE_CALLS"],
    "send_whatsapp": ["user_handoff:whatsapp_intent"],
    "send_sms": ["android.permission.SEND_SMS", "android.permission.READ_CONTACTS"],
    "send_email": ["user_handoff:mailto_intent"],
    "calendar_create": ["android.permission.WRITE_CALENDAR"],
    "set_reminder": ["android.permission.POST_NOTIFICATIONS"],
    "drive_action": ["android_saf:document_access"],
    "device_setting": ["android_settings_panel"],
    "calculate": [],
    "date_calc": [],
    "memory_save": [],
    "memory_search": [],
    "memory_update": [],
    "memory_delete": [],
    "unsupported_action": [],
}


class ActionValidationError(ValueError):
    """Raised when model output cannot be parsed into a valid RISHI action."""


class StrictModel(BaseModel):
    model_config = ConfigDict(extra="forbid", str_strip_whitespace=True)


class MakeCallParams(StrictModel):
    """Immediate call request (user-dialed or autonomous AI VoIP/SIP call)."""

    recipient: str = Field(..., min_length=1, description="Contact name or label.")
    phone_number: str | None = Field(default=None, description="Optional E.164 or local phone number.")
    mode: Literal["ai_autonomous", "user_dial"] = "ai_autonomous"
    objective: str | None = Field(
        default=None,
        description="Message or goal for RISHI when mode is ai_autonomous.",
    )
    transport: CallTransport = "voip_sip"
    language: LanguageCode = "thanglish"
    voice_profile: VoiceProfile = "female"
    max_duration_sec: int = Field(default=180, ge=15, le=900)
    record_call: bool = False  # Consent-only: never silently record calls

    @model_validator(mode="after")
    def _validate_autonomous_objective(self) -> "MakeCallParams":
        if self.mode == "ai_autonomous" and not self.objective:
            raise ValueError("objective is required when mode is 'ai_autonomous'")
        return self


class ScheduleCallParams(StrictModel):
    """Scheduled autonomous AI voice call via VoIP/SIP bridge or reminder."""

    recipient: str = Field(..., min_length=1, description="Contact name or label.")
    phone_number: str | None = Field(default=None, description="Optional phone number.")
    scheduled_at: str = Field(..., min_length=1, description="ISO-8601 timestamp for the scheduled call.")
    objective: str = Field(..., min_length=1, description="What RISHI must communicate/handle on the call.")
    transport: CallTransport = "voip_sip"
    language: LanguageCode = "thanglish"
    voice_profile: VoiceProfile = "female"
    max_duration_sec: int = Field(default=180, ge=15, le=900)
    record_call: bool = False  # Consent-only: never silently record calls

    @field_validator("scheduled_at")
    @classmethod
    def _validate_iso_datetime(cls, value: str) -> str:
        normalized = value[:-1] + "+00:00" if value.endswith("Z") else value
        try:
            datetime.fromisoformat(normalized)
        except ValueError as exc:
            raise ValueError("scheduled_at must be a valid ISO-8601 datetime string") from exc
        return value


class ScreenIncomingCallParams(StrictModel):
    """Incoming call screening & takeover decision (requires explicit user consent for recording)."""

    caller: str = Field(..., min_length=1, description="Caller number or contact name.")
    decision: Literal["ai_screen", "take_over", "reject", "voicemail"] = "ai_screen"
    language: LanguageCode = "thanglish"
    voice_profile: VoiceProfile = "female"
    record_call: bool = False  # Consent-only: never silently record calls


class SendWhatsAppParams(StrictModel):
    """Prepare/request sending a WhatsApp message to a contact."""

    recipient: str = Field(..., min_length=1)
    message: str = Field(..., min_length=1)
    media_path: str | None = None


class SendSmsParams(StrictModel):
    """Prepare/request sending an SMS message via Android API."""

    recipient: str = Field(..., min_length=1)
    message: str = Field(..., min_length=1)
    phone_number: str | None = None


class SendEmailParams(StrictModel):
    """Compose, draft, or send an email."""

    to: str = Field(..., min_length=3)
    subject: str = Field(..., min_length=1)
    body: str = Field(..., min_length=1)
    mode: Literal["draft", "send"] = "draft"

    @field_validator("to")
    @classmethod
    def _validate_email_shape(cls, value: str) -> str:
        if "@" not in value or "." not in value.split("@", 1)[-1]:
            raise ValueError("to must be a valid email address")
        return value


class CalendarCreateParams(StrictModel):
    """Create a calendar event."""

    title: str = Field(..., min_length=1)
    start_time: str = Field(..., min_length=1, description="ISO-8601 datetime.")
    description: str = ""
    duration_minutes: int = Field(default=60, ge=5, le=1440)

    @field_validator("start_time")
    @classmethod
    def _validate_iso_datetime(cls, value: str) -> str:
        normalized = value[:-1] + "+00:00" if value.endswith("Z") else value
        try:
            datetime.fromisoformat(normalized)
        except ValueError as exc:
            raise ValueError("start_time must be a valid ISO-8601 datetime string") from exc
        return value


class SetReminderParams(StrictModel):
    """Schedule a local reminder notification."""

    title: str = Field(..., min_length=1)
    remind_at: str = Field(..., min_length=1, description="ISO-8601 datetime.")
    notes: str = ""

    @field_validator("remind_at")
    @classmethod
    def _validate_iso_datetime(cls, value: str) -> str:
        normalized = value[:-1] + "+00:00" if value.endswith("Z") else value
        try:
            datetime.fromisoformat(normalized)
        except ValueError as exc:
            raise ValueError("remind_at must be a valid ISO-8601 datetime string") from exc
        return value


class DriveActionParams(StrictModel):
    """File / SAF / Drive operation."""

    operation: Literal["search", "open", "list", "upload"]
    query: str | None = None
    file_id: str | None = None
    local_path: str | None = None

    @model_validator(mode="after")
    def _validate_operation_fields(self) -> "DriveActionParams":
        if self.operation == "search" and not self.query:
            raise ValueError("query is required for drive search")
        if self.operation == "open" and not (self.file_id or self.query):
            raise ValueError("file_id or query is required to open a drive file")
        if self.operation == "upload" and not self.local_path:
            raise ValueError("local_path is required for drive upload")
        return self


class DeviceSettingParams(StrictModel):
    """Local Android device setting / utility control (uses Settings panel on Android 14)."""

    setting: Literal[
        "wifi",
        "bluetooth",
        "dnd",
        "flashlight",
        "brightness",
        "volume",
        "alarm",
        "timer",
    ]
    action: Literal["on", "off", "toggle", "set"] = "set"
    value: Union[int, str, bool, None] = None

    @model_validator(mode="after")
    def _validate_value_for_set(self) -> "DeviceSettingParams":
        if self.setting in {"brightness", "volume"} and self.action == "set":
            if not isinstance(self.value, int) or not (0 <= self.value <= 100):
                raise ValueError(f"{self.setting} requires an integer value between 0 and 100")
        if self.setting in {"alarm", "timer"} and self.action == "set" and self.value is None:
            raise ValueError(f"{self.setting} requires a target value (time or duration)")
        return self


class CalculateParams(StrictModel):
    """Deterministic safe arithmetic / financial calculation."""

    expression: str = Field(..., min_length=1)


class DateCalcParams(StrictModel):
    """Deterministic date/time offset or difference calculation."""

    operation: Literal["add_days", "diff_days", "weekday", "current_time"] = "add_days"
    base_date: str | None = None
    target_date: str | None = None
    days: int = 0
    hours: int = 0
    minutes: int = 0


class MemorySaveParams(StrictModel):
    """Save user-approved non-sensitive information to local memory."""

    key: str = Field(..., min_length=1)
    value: str = Field(..., min_length=1)
    category: str = "fact"


class MemorySearchParams(StrictModel):
    """Retrieve matching items from local memory."""

    query: str = Field(..., min_length=1)
    k: int = Field(default=5, ge=1, le=20)


class MemoryUpdateParams(StrictModel):
    """Update an existing local memory item by ID."""

    memory_id: int = Field(..., ge=1)
    new_text: str = Field(..., min_length=1)


class MemoryDeleteParams(StrictModel):
    """Delete a user-selected local memory item by ID."""

    memory_id: int = Field(..., ge=1)


class UnsupportedActionParams(StrictModel):
    """Explicit structured signal when a requested action is unsafe or unsupported."""

    requested_action: str = Field(..., min_length=1)
    reason: str = Field(..., min_length=1)


ACTION_PARAM_MODELS: dict[str, type[StrictModel]] = {
    "make_call": MakeCallParams,
    "schedule_call": ScheduleCallParams,
    "screen_incoming_call": ScreenIncomingCallParams,
    "send_whatsapp": SendWhatsAppParams,
    "send_sms": SendSmsParams,
    "send_email": SendEmailParams,
    "calendar_create": CalendarCreateParams,
    "set_reminder": SetReminderParams,
    "drive_action": DriveActionParams,
    "device_setting": DeviceSettingParams,
    "calculate": CalculateParams,
    "date_calc": DateCalcParams,
    "memory_save": MemorySaveParams,
    "memory_search": MemorySearchParams,
    "memory_update": MemoryUpdateParams,
    "memory_delete": MemoryDeleteParams,
    "unsupported_action": UnsupportedActionParams,
}


class ActionEnvelope(StrictModel):
    """Validated wrapper returned by RISHI's tool-calling output."""

    action: str
    params: dict[str, Any]
    requires_confirmation: bool | None = None
    spoken_reply: str = Field(
        default="",
        description="Short Tamil/English/Thanglish proposal or confirmation request for TTS.",
    )

    @model_validator(mode="after")
    def _validate_and_normalize_params(self) -> "ActionEnvelope":
        if self.action not in ACTION_PARAM_MODELS:
            raise ValueError(f"Unsupported or unknown RISHI action: {self.action}")
        model_cls = ACTION_PARAM_MODELS[self.action]
        validated = model_cls.model_validate(self.params)
        self.params = validated.model_dump()
        if self.requires_confirmation is None:
            if self.action == "send_email" and self.params.get("mode") == "draft":
                self.requires_confirmation = False
            else:
                self.requires_confirmation = self.action in CONFIRMATION_REQUIRED_ACTIONS
        return self

    def typed_params(self) -> StrictModel:
        """Return the strongly-typed Pydantic model for this action's parameters."""
        return ACTION_PARAM_MODELS[self.action].model_validate(self.params)


_CODE_FENCE_RE = re.compile(r"```(?:json)?\s*(\{.*?\})\s*```", re.DOTALL | re.IGNORECASE)


def _extract_json_object(raw_text: str) -> str:
    text = raw_text.strip()
    fence_match = _CODE_FENCE_RE.search(text)
    if fence_match:
        return fence_match.group(1).strip()
    start = text.find("{")
    end = text.rfind("}")
    if start == -1 or end == -1 or end < start:
        raise ActionValidationError("No JSON object found in model output")
    return text[start : end + 1]


def parse_action_json(raw_text: str) -> ActionEnvelope:
    """Parse and validate an LLM tool-call output string into an ActionEnvelope."""
    if not raw_text or not raw_text.strip():
        raise ActionValidationError("Empty model output cannot be parsed as an action")
    json_blob = _extract_json_object(raw_text)
    try:
        payload = json.loads(json_blob)
    except json.JSONDecodeError as exc:
        raise ActionValidationError(f"Invalid JSON syntax: {exc}") from exc
    try:
        return ActionEnvelope.model_validate(payload)
    except ValidationError as exc:
        raise ActionValidationError(f"Action schema validation failed: {exc}") from exc


class RegisteredActionTool(Tool):
    """Concrete Tool wrapper binding an action schema to a handler function."""

    def __init__(self, action_name: str, handler: Callable[..., dict[str, Any]]):
        if action_name not in ACTION_PARAM_MODELS:
            raise ValueError(f"Unknown RISHI action: {action_name}")
        self._name = action_name
        self._handler = handler

    @property
    def name(self) -> str:
        return self._name

    def run(self, **kwargs: Any) -> dict[str, Any]:
        validated = ACTION_PARAM_MODELS[self._name].model_validate(kwargs)
        return self._handler(**validated.model_dump())


class ActionRegistry:
    """Controlled registry for validating, permission-checking, and dispatching RISHI actions."""

    def __init__(self) -> None:
        self._tools: dict[str, RegisteredActionTool] = {}

    def register(self, action_name: str, handler: Callable[..., dict[str, Any]]) -> None:
        self._tools[action_name] = RegisteredActionTool(action_name, handler)

    def has_handler(self, action_name: str) -> bool:
        return action_name in self._tools

    def required_permissions(self, action_name: str) -> list[str]:
        return list(ACTION_PERMISSIONS.get(action_name, []))

    def list_tools(self) -> list[dict[str, Any]]:
        return [
            {
                "name": name,
                "registered": name in self._tools,
                "requires_confirmation": name in CONFIRMATION_REQUIRED_ACTIONS,
                "permissions": self.required_permissions(name),
            }
            for name in ACTION_PARAM_MODELS
        ]

    def dispatch(
        self,
        envelope: ActionEnvelope,
        confirmed: bool = False,
        granted_permissions: set[str] | None = None,
    ) -> dict[str, Any]:
        if envelope.action == "unsupported_action":
            return {
                "status": "unsupported",
                "action": envelope.action,
                "params": envelope.params,
                "reason": envelope.params.get("reason", "Action is not supported."),
                "spoken_reply": envelope.spoken_reply,
            }
        if envelope.requires_confirmation and not confirmed:
            return {
                "status": "confirmation_required",
                "action": envelope.action,
                "params": envelope.params,
                "permissions": self.required_permissions(envelope.action),
                "spoken_reply": envelope.spoken_reply,
            }
        if granted_permissions is not None:
            needed = self.required_permissions(envelope.action)
            missing = [p for p in needed if p not in granted_permissions]
            if missing:
                return {
                    "status": "permission_required",
                    "action": envelope.action,
                    "missing_permissions": missing,
                    "spoken_reply": envelope.spoken_reply,
                }
        if envelope.action not in self._tools:
            return {
                "status": "unhandled",
                "action": envelope.action,
                "params": envelope.params,
                "spoken_reply": envelope.spoken_reply,
            }
        result = self._tools[envelope.action].run(**envelope.params)
        return {"status": "executed", "action": envelope.action, "result": result}

    @staticmethod
    def export_json_schemas() -> dict[str, dict[str, Any]]:
        """Export JSON schemas for prompting and dataset generation."""
        return {name: model.model_json_schema() for name, model in ACTION_PARAM_MODELS.items()}
